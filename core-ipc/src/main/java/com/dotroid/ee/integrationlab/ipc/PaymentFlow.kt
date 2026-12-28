package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.AdmissionRefusals
import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LedgerGate
import com.dotroid.ee.integrationlab.model.Obligation
import com.dotroid.ee.integrationlab.model.OperatorAuthorization
import com.dotroid.ee.integrationlab.model.OperatorAuthorizer
import com.dotroid.ee.integrationlab.model.PaymentCorrelation
import com.dotroid.ee.integrationlab.model.PendingRequestRecord
import com.dotroid.ee.integrationlab.model.RequestPhase
import com.dotroid.ee.integrationlab.model.ReconciliationEvidence
import com.dotroid.ee.integrationlab.model.ReconciliationRecordVerifier
import com.dotroid.ee.integrationlab.model.ReleaseDecision
import com.dotroid.ee.integrationlab.model.ReleaseRejection
import com.dotroid.ee.integrationlab.model.StatusVerdict
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.SubmitGate
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.model.UnresolvedObligationLedger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The payment-plane calls the durable flow needs. All but [submit] are read-only at the EE. */
interface PaymentPort {
    suspend fun submit(draft: TransactionDraft): InvocationResult
    suspend fun queryStatus(requestId: String): InvocationResult
    /** Unresolved requests the EE holds for this app. Must report failure, never an empty list, when unsure. */
    suspend fun discoverUnresolved(): EeDiscoveryOutcome
}

class GatewayPaymentPort(private val gateway: IntegrationGateway) : PaymentPort {
    override suspend fun submit(draft: TransactionDraft) = gateway.submit(draft)
    override suspend fun queryStatus(requestId: String) = gateway.queryStatus(requestId)
    override suspend fun discoverUnresolved() = gateway.discoverUnresolved()
}

sealed class FlowSubmitResult {
    data class Blocked(
        val reason: BlockReason,
        val requestId: String,
        val unresolvedRequestIds: List<String> = emptyList(),
        val detail: String = "",
    ) : FlowSubmitResult()

    data class Sent(
        val record: PendingRequestRecord,
        val disposition: SubmitDisposition,
        val result: InvocationResult,
    ) : FlowSubmitResult()
}

data class InquiryResult(
    val requestId: String,
    val verdict: StatusVerdict?,
    val result: InvocationResult,
    val record: PendingRequestRecord,
)

/** Result of one discovery + status-first pass over every obligation the EE reported. */
data class ObligationReport(
    val discovery: EeDiscoveryOutcome,
    val inquiries: List<InquiryResult>,
    val obligations: List<Obligation>,
    val gate: LedgerGate,
)

/**
 * Serializes discovery / submit / status / rotation for the durable payment request.
 *
 * - The EE is asked for this app's unresolved transactions on cold start and after any loss of
 *   local state, before a new payment is allowed. A missing, unreadable or fresh local record never
 *   means "nothing unresolved"; failed discovery blocks (fail closed).
 * - Every unresolved obligation is recovered status-first; nothing is ever resubmitted.
 * - New requestIds are minted only when the ledger is clear.
 */
class PaymentFlow(
    val coordinator: DurableRequestCoordinator,
    private val port: PaymentPort,
    private val storeDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val ledger: UnresolvedObligationLedger = UnresolvedObligationLedger(),
    private val newCorrelationId: () -> String = PaymentCorrelation::newId,
) {
    private val mutex = Mutex()

    /**
     * Isolated engineering TEST submit. Does not admit a financial purchase and does not
     * clear historical unresolved obligations. Financial [submit] remains gated.
     */
    suspend fun submitEngineering(build: (requestId: String, correlationId: String) -> TransactionDraft): FlowSubmitResult =
        mutex.withLock {
            if (ledger.discoveryState() != UnresolvedObligationLedger.DiscoveryState.COMPLETE) discoverLocked()
            if (ledger.discoveryState() != UnresolvedObligationLedger.DiscoveryState.COMPLETE) {
                return@withLock FlowSubmitResult.Blocked(
                    BlockReason.EE_DISCOVERY_FAILED,
                    coordinator.current().requestId,
                    detail = "Engineering TEST waits for a complete EE discovery.",
                )
            }
            if (coordinator.isAwaitingDiscovery()) {
                withContext(storeDispatcher) { coordinator.mintAfterCompleteDiscoveryForEngineering() }
            }
            val current = prepareSubmitLocked(build)
            val draft = build(current.requestId, current.correlationId)
            if (draft.transactionType != "ENGINEERING_TEST") {
                return@withLock FlowSubmitResult.Blocked(BlockReason.OUTCOME_UNRESOLVED, current.requestId)
            }
            val fingerprint = draft.fingerprint()
            val marked = withContext(storeDispatcher) { coordinator.markSubmitting(fingerprint) }
            if (marked == null || marked.requestId != draft.requestId) {
                val coordinatorGate = coordinator.submitGate(fingerprint)
                val reason = (coordinatorGate as? SubmitGate.Blocked)?.reason ?: BlockReason.OUTCOME_UNRESOLVED
                return@withLock FlowSubmitResult.Blocked(reason, current.requestId)
            }
            val result = port.submit(draft)
            val disposition = result.submitDisposition ?: SubmitDisposition.OUTCOME_UNKNOWN
            val record = withContext(storeDispatcher) { coordinator.onSubmitOutcome(disposition) }
            FlowSubmitResult.Sent(record, disposition, result)
        }

    suspend fun submit(build: (requestId: String, correlationId: String) -> TransactionDraft): FlowSubmitResult =
        mutex.withLock {
            if (ledger.discoveryState() != UnresolvedObligationLedger.DiscoveryState.COMPLETE) discoverLocked()
            val gate = ledger.gate()
            if (gate is LedgerGate.Blocked) {
                return@withLock FlowSubmitResult.Blocked(gate.reason, coordinator.current().requestId, gate.requestIds, gate.detail)
            }
            val current = prepareSubmitLocked(build)
            val draft = build(current.requestId, current.correlationId)
            val fingerprint = draft.fingerprint()
            val marked = withContext(storeDispatcher) { coordinator.markSubmitting(fingerprint) }
            if (marked == null || marked.requestId != draft.requestId) {
                val coordinatorGate = coordinator.submitGate(fingerprint)
                val reason = (coordinatorGate as? SubmitGate.Blocked)?.reason ?: BlockReason.OUTCOME_UNRESOLVED
                return@withLock FlowSubmitResult.Blocked(reason, current.requestId)
            }
            val result = port.submit(draft)
            // Missing disposition means App A cannot prove what happened: treat as unknown.
            val disposition = result.submitDisposition ?: SubmitDisposition.OUTCOME_UNKNOWN
            val record = withContext(storeDispatcher) { coordinator.onSubmitOutcome(disposition) }
            if (disposition == SubmitDisposition.ADMISSION_REFUSED &&
                result.sanitized[ADMISSION_KEY] in AdmissionRefusals.REQUIRE_REDISCOVERY
            ) {
                // The EE holds an obligation this app has not seen yet: rediscover (read-only) so the gate closes.
                discoverLocked()
            }
            FlowSubmitResult.Sent(record, disposition, result)
        }

    suspend fun inquire(): InquiryResult = mutex.withLock { inquireLocked() }

    /** Discovery only (read-only at the EE). */
    suspend fun discover(): EeDiscoveryOutcome = mutex.withLock { discoverLocked() }

    /** Discovery, then a status query for every blocking obligation. Never submits. */
    suspend fun refreshObligations(): ObligationReport = mutex.withLock { refreshObligationsLocked() }

    /** After a plane is restored: discovery and status inquiries only, never a resubmission. */
    suspend fun onReconnected(): InquiryResult? = mutex.withLock {
        refreshObligationsLocked()
        if (coordinator.onReconnected()) inquireLocked() else null
    }

    /** On start: discover, resolve every obligation status-first, then the local request. */
    suspend fun recover(): InquiryResult? = mutex.withLock {
        refreshObligationsLocked()
        if (coordinator.needsStatusInquiry()) inquireLocked() else null
    }

    suspend fun rotate(): Boolean = mutex.withLock {
        if (ledger.gate() !is LedgerGate.Clear) return@withLock false
        withContext(storeDispatcher) { coordinator.rotate() }
    }

    /** Operator release of one EE obligation; see [UnresolvedObligationLedger.release]. */
    suspend fun releaseObligation(
        requestId: String,
        authorization: OperatorAuthorization,
        evidence: ReconciliationEvidence,
        authorizer: OperatorAuthorizer,
        verifier: ReconciliationRecordVerifier,
    ): ReleaseDecision = mutex.withLock {
        val decision = withContext(storeDispatcher) { ledger.release(requestId, authorization, evidence, authorizer, verifier) }
        mintIfClearLocked()
        decision
    }

    /**
     * Operator release of an unreadable local record. Runs a fresh discovery and status pass first;
     * the only accepted evidence is a complete discovery that leaves nothing blocking.
     */
    suspend fun releaseUnreadableRecord(
        authorization: OperatorAuthorization,
        reference: String,
        authorizer: OperatorAuthorizer,
    ): ReleaseDecision = mutex.withLock {
        if (!coordinator.isRecordUnreadable()) return@withLock ReleaseDecision.Rejected(ReleaseRejection.NOTHING_TO_RELEASE)
        if (!authorizer.authorize(authorization, OperatorAuthorizer.ACTION_RELEASE_UNREADABLE)) {
            return@withLock ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED)
        }
        refreshObligationsLocked()
        val evidence = ledger.clearanceEvidence(reference)
            ?: return@withLock ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_NOT_TERMINAL)
        withContext(storeDispatcher) { coordinator.releaseUnreadableAfterReconciliation(authorization, evidence, authorizer) }
    }

    /**
     * Continue after a resolved request must mint a new requestId. The Pay screen has no separate
     * rotation action, so a confirmed non-submission or a terminal outcome rotates here when the
     * new payment is not an identical replay of a request the engine never accepted.
     */
    private suspend fun prepareSubmitLocked(
        build: (requestId: String, correlationId: String) -> TransactionDraft,
    ): PendingRequestRecord {
        val current = coordinator.current()
        if (current.phase.rotationAllowed && current.phase != RequestPhase.READY && ledger.gate() is LedgerGate.Clear) {
            val probe = build(current.requestId, current.correlationId)
            val identicalRejectedReplay = current.phase == RequestPhase.CONFIRMED_NOT_SUBMITTED &&
                current.fingerprint == probe.fingerprint()
            if (!identicalRejectedReplay) {
                withContext(storeDispatcher) { coordinator.rotate() }
            }
        }
        return withContext(storeDispatcher) { coordinator.beginPayment(newCorrelationId) }
    }

    private suspend fun discoverLocked(): EeDiscoveryOutcome {
        val outcome = port.discoverUnresolved()
        ledger.onDiscovery(outcome)
        mintIfClearLocked()
        return outcome
    }

    private suspend fun refreshObligationsLocked(): ObligationReport {
        val outcome = discoverLocked()
        val inquiries = ArrayList<InquiryResult>()
        for (obligation in ledger.blocking()) {
            val requestId = obligation.transaction.requestId
            val result = port.queryStatus(requestId)
            val verdict = result.paymentStatus?.let { ledger.onStatus(requestId, it) }
            inquiries += InquiryResult(requestId, verdict, result, coordinator.current())
        }
        mintIfClearLocked()
        return ObligationReport(outcome, inquiries, ledger.obligations(), ledger.gate())
    }

    private suspend fun mintIfClearLocked() {
        if (coordinator.isAwaitingDiscovery() && ledger.gate() is LedgerGate.Clear) {
            withContext(storeDispatcher) { coordinator.onEeDiscoveryClear() }
        }
    }

    private suspend fun inquireLocked(): InquiryResult {
        val current = coordinator.current()
        if (coordinator.isAwaitingDiscovery()) {
            // No requestId exists yet; there is nothing to query.
            val result = InvocationResult(false, "BLOCKED", BlockReason.EE_DISCOVERY_REQUIRED.name, "No request id until EE discovery completes.", 0)
            return InquiryResult(current.requestId, null, result, current)
        }
        val requestId = current.requestId
        val result = port.queryStatus(requestId)
        val verdict = result.paymentStatus?.let { observation ->
            ledger.onStatus(requestId, observation)
            withContext(storeDispatcher) { coordinator.onStatus(observation) }
        }
        mintIfClearLocked()
        return InquiryResult(requestId, verdict, result, coordinator.current())
    }

    companion object {
        /** Sanitized result key carrying the EE v1.3 admission refusal category. */
        const val ADMISSION_KEY = "admission"
    }
}
