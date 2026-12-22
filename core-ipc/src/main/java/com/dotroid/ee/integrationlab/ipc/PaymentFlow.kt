package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.PendingRequestRecord
import com.dotroid.ee.integrationlab.model.StatusVerdict
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.SubmitGate
import com.dotroid.ee.integrationlab.model.TransactionDraft
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The two payment-plane calls the durable flow needs. */
interface PaymentPort {
    suspend fun submit(draft: TransactionDraft): InvocationResult
    suspend fun queryStatus(requestId: String): InvocationResult
}

class GatewayPaymentPort(private val gateway: IntegrationGateway) : PaymentPort {
    override suspend fun submit(draft: TransactionDraft) = gateway.submit(draft)
    override suspend fun queryStatus(requestId: String) = gateway.queryStatus(requestId)
}

sealed class FlowSubmitResult {
    data class Blocked(val reason: BlockReason, val requestId: String) : FlowSubmitResult()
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

/**
 * Serializes submit / status / rotation for the durable payment request. Submits only through the
 * coordinator gate; recovery and reconnection only ever query status.
 */
class PaymentFlow(
    val coordinator: DurableRequestCoordinator,
    private val port: PaymentPort,
    private val storeDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()

    suspend fun submit(build: (requestId: String, correlationId: String) -> TransactionDraft): FlowSubmitResult =
        mutex.withLock {
            val current = coordinator.current()
            val draft = build(current.requestId, current.correlationId)
            val fingerprint = draft.fingerprint()
            val marked = withContext(storeDispatcher) { coordinator.markSubmitting(fingerprint) }
            if (marked == null || marked.requestId != draft.requestId) {
                val gate = coordinator.submitGate(fingerprint)
                val reason = (gate as? SubmitGate.Blocked)?.reason ?: BlockReason.OUTCOME_UNRESOLVED
                return@withLock FlowSubmitResult.Blocked(reason, current.requestId)
            }
            val result = port.submit(draft)
            // Missing disposition means App A cannot prove what happened: treat as unknown.
            val disposition = result.submitDisposition ?: SubmitDisposition.OUTCOME_UNKNOWN
            val record = withContext(storeDispatcher) { coordinator.onSubmitOutcome(disposition) }
            FlowSubmitResult.Sent(record, disposition, result)
        }

    suspend fun inquire(): InquiryResult = mutex.withLock { inquireLocked() }

    /** After a plane is restored: status inquiry only, never a resubmission. */
    suspend fun onReconnected(): InquiryResult? = mutex.withLock {
        if (coordinator.onReconnected()) inquireLocked() else null
    }

    /** On start: resolve any request that may have reached App B before allowing a decision. */
    suspend fun recover(): InquiryResult? = mutex.withLock {
        if (coordinator.needsStatusInquiry()) inquireLocked() else null
    }

    suspend fun rotate(): Boolean = mutex.withLock { withContext(storeDispatcher) { coordinator.rotate() } }

    private suspend fun inquireLocked(): InquiryResult {
        val requestId = coordinator.current().requestId
        val result = port.queryStatus(requestId)
        val verdict = result.paymentStatus?.let { observation ->
            withContext(storeDispatcher) { coordinator.onStatus(observation) }
        }
        return InquiryResult(requestId, verdict, result, coordinator.current())
    }
}
