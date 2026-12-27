package com.dotroid.ee.integrationlab.model

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/** One request the EE reports as unresolved for this app. Identifiers, state and amount only; no card data. */
data class EeUnresolvedTransaction(
    val requestId: String,
    val transactionId: String,
    val status: String,
    val submissionCertainty: String,
    val reasonCodes: List<String>,
    val transactionType: String,
    val amountMinor: Long,
    val currency: String,
    val merchantId: String,
    val terminalId: String,
    val contextBound: Boolean,
    val createdEpochMs: Long,
    val updatedEpochMs: Long,
) {
    /** The EE's own view of this request, classified the same way as a status query. */
    fun asObservation() = PaymentStatusObservation(
        status = status,
        submissionCertainty = submissionCertainty,
        enquiryRequired = ENQUIRY_REQUIRED in reasonCodes,
        errorCode = null,
    )

    companion object {
        const val ENQUIRY_REQUIRED = "ENQUIRY_REQUIRED"
    }
}

enum class DiscoveryFailure {
    /** The payment plane could not be reached (EE not installed, not running, bind failed). */
    EE_UNAVAILABLE,
    /** The bound EE predates protocol 1002 and cannot answer discovery. */
    PROTOCOL_UNSUPPORTED,
    UNAUTHORIZED,
    ENTITLEMENT_DENIED,
    /** The EE could not read its journal. */
    JOURNAL_UNAVAILABLE,
    /** The EE answered but did not list every unresolved request. */
    INCOMPLETE,
    REMOTE_ERROR,
}

sealed class EeDiscoveryOutcome {
    data class Complete(
        val transactions: List<EeUnresolvedTransaction>,
        val discoveredAtMs: Long,
        val serviceInstanceId: String,
    ) : EeDiscoveryOutcome()

    /** Never means "nothing unresolved". [partial] lists whatever the EE did report. */
    data class Failed(
        val failure: DiscoveryFailure,
        val detail: String,
        val partial: List<EeUnresolvedTransaction> = emptyList(),
    ) : EeDiscoveryOutcome()
}

enum class ObligationState {
    /** The EE reports the request unresolved and no terminal outcome has been observed since. */
    OPEN,
    /** An authoritative EE status query returned a terminal outcome. */
    RESOLVED_TERMINAL,
    /** Released by an authorised operator against verified reconciliation evidence. */
    RELEASED,
}

data class Obligation(
    val transaction: EeUnresolvedTransaction,
    val state: ObligationState,
    val lastVerdict: StatusVerdict?,
) {
    val blocking: Boolean get() = state == ObligationState.OPEN
}

sealed class LedgerGate {
    object Clear : LedgerGate()
    data class Blocked(val reason: BlockReason, val requestIds: List<String>, val detail: String) : LedgerGate()
}

// ---- operator release: authorisation + evidence ------------------------------------------------

/** Who asks for the release. [credentialProof] is opaque to App A and checked by an [OperatorAuthorizer]. */
data class OperatorAuthorization(
    val operatorId: String,
    val role: String,
    val credentialProof: String,
)

fun interface OperatorAuthorizer {
    fun authorize(authorization: OperatorAuthorization, action: String): Boolean

    companion object {
        const val ACTION_RELEASE_UNRESOLVED = "RELEASE_UNRESOLVED"
        const val ACTION_RELEASE_UNREADABLE = "RELEASE_UNREADABLE_RECORD"

        /** LAB default: no operator credential store exists, so nothing can be released. */
        val DENY_ALL = OperatorAuthorizer { _, _ -> false }

        /** Grants only [allowedRoles] whose credential passes [verifyCredential]. */
        fun roleBased(allowedRoles: Set<String>, verifyCredential: (OperatorAuthorization) -> Boolean) =
            OperatorAuthorizer { auth, _ ->
                auth.operatorId.isNotBlank() && auth.role in allowedRoles && verifyCredential(auth)
            }
    }
}

/**
 * Evidence that a specific request is financially settled. A free-text reconciliation reference
 * is never evidence on its own: every variant is bound to the request and its context.
 */
sealed class ReconciliationEvidence {
    abstract val reference: String

    /** An authoritative EE status query for this request returned a terminal outcome. */
    data class EeTerminalStatus(
        override val reference: String,
        val requestId: String,
        val transactionId: String,
        val observation: PaymentStatusObservation,
        val observedAtMs: Long,
    ) : ReconciliationEvidence()

    /**
     * Built from a live, complete EE discovery that listed nothing blocking for this app.
     * Only proof for an unreadable local record whose requestId is lost.
     */
    data class EeDiscoveryClear(
        override val reference: String,
        val discoveredAtMs: Long,
        val serviceInstanceId: String,
        val unresolvedCount: Int,
    ) : ReconciliationEvidence()

    /** Back-office / Quasar reconciliation record bound to request, amount and context. */
    data class AuthoritativeReconciliationRecord(
        override val reference: String,
        val requestId: String,
        val transactionId: String,
        val amountMinor: Long,
        val currency: String,
        val merchantId: String,
        val terminalId: String,
        val finalOutcome: String,
        val issuer: String,
        val signature: String,
    ) : ReconciliationEvidence()
}

/** Verifies the integrity (signature) of an [ReconciliationEvidence.AuthoritativeReconciliationRecord]. */
fun interface ReconciliationRecordVerifier {
    fun verify(record: ReconciliationEvidence.AuthoritativeReconciliationRecord): Boolean

    companion object {
        /** LAB default: there is no reconciliation authority key, so no record verifies. */
        val REJECT_ALL = ReconciliationRecordVerifier { false }
    }
}

enum class ReleaseRejection {
    NOTHING_TO_RELEASE,
    NOT_AUTHORIZED,
    /** Only a reference string (or blank evidence) was supplied. */
    BARE_REFERENCE,
    EVIDENCE_MISMATCH,
    EVIDENCE_NOT_TERMINAL,
    EVIDENCE_UNVERIFIED,
    EVIDENCE_STALE,
}

sealed class ReleaseDecision {
    data class Released(val requestId: String, val reference: String) : ReleaseDecision()
    data class Rejected(val reason: ReleaseRejection) : ReleaseDecision()
}

data class ReleasedObligation(
    val requestId: String,
    val transactionId: String,
    val reference: String,
    val operatorId: String,
    val evidenceKind: String,
    val releasedAtMs: Long,
)

interface ReleasedObligationStore {
    fun load(): List<ReleasedObligation>
    fun add(release: ReleasedObligation)
}

class InMemoryReleasedObligationStore : ReleasedObligationStore {
    private val items = mutableListOf<ReleasedObligation>()
    @Synchronized override fun load(): List<ReleasedObligation> = items.toList()
    @Synchronized override fun add(release: ReleasedObligation) { items += release }
}

/**
 * Operator releases in noBackupFilesDir. A missing or unreadable file loads as empty, which re-blocks
 * the released requests: losing this file can only make App A stricter.
 */
class FileReleasedObligationStore(private val file: File) : ReleasedObligationStore {
    @Synchronized override fun load(): List<ReleasedObligation> {
        if (!file.exists()) return emptyList()
        val props = Properties()
        try {
            file.inputStream().use { props.load(it) }
        } catch (_: IOException) {
            return emptyList()
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        val count = props.getProperty("count")?.toIntOrNull() ?: return emptyList()
        return (0 until count).mapNotNull { i ->
            val requestId = props.getProperty("$i.requestId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val transactionId = props.getProperty("$i.transactionId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ReleasedObligation(
                requestId = requestId,
                transactionId = transactionId,
                reference = props.getProperty("$i.reference").orEmpty(),
                operatorId = props.getProperty("$i.operatorId").orEmpty(),
                evidenceKind = props.getProperty("$i.evidenceKind").orEmpty(),
                releasedAtMs = props.getProperty("$i.releasedAtMs")?.toLongOrNull() ?: 0L,
            )
        }
    }

    @Synchronized override fun add(release: ReleasedObligation) {
        val all = load() + release
        val props = Properties()
        props.setProperty("count", all.size.toString())
        all.forEachIndexed { i, r ->
            props.setProperty("$i.requestId", r.requestId)
            props.setProperty("$i.transactionId", r.transactionId)
            props.setProperty("$i.reference", r.reference)
            props.setProperty("$i.operatorId", r.operatorId)
            props.setProperty("$i.evidenceKind", r.evidenceKind)
            props.setProperty("$i.releasedAtMs", r.releasedAtMs.toString())
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.outputStream().use { out ->
            props.store(out, null)
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/**
 * App A's view of the unresolved obligations the EE holds for it. The EE is authoritative: this
 * ledger is rebuilt from every discovery and never invents a "nothing unresolved" answer.
 *
 * Gate rules:
 * - before a discovery has completed in this process, new payments are blocked;
 * - a failed or incomplete discovery blocks (fail closed);
 * - any OPEN obligation blocks; obligations leave OPEN only through an authoritative terminal
 *   status or an authorised operator release backed by verified evidence.
 */
class UnresolvedObligationLedger(
    private val releases: ReleasedObligationStore = InMemoryReleasedObligationStore(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    enum class DiscoveryState { NOT_RUN, FAILED, COMPLETE }

    private val lock = Any()
    private var state = DiscoveryState.NOT_RUN
    private var lastFailure: EeDiscoveryOutcome.Failed? = null
    private var lastComplete: EeDiscoveryOutcome.Complete? = null
    private val obligations = LinkedHashMap<String, Obligation>()

    fun discoveryState(): DiscoveryState = synchronized(lock) { state }

    fun lastFailure(): EeDiscoveryOutcome.Failed? = synchronized(lock) { lastFailure }

    fun obligations(): List<Obligation> = synchronized(lock) { obligations.values.toList() }

    fun blocking(): List<Obligation> = synchronized(lock) { obligations.values.filter { it.blocking } }

    fun onDiscovery(outcome: EeDiscoveryOutcome) = synchronized(lock) {
        val listed = when (outcome) {
            is EeDiscoveryOutcome.Complete -> outcome.transactions
            is EeDiscoveryOutcome.Failed -> outcome.partial
        }
        val released = releases.load().map { it.requestId to it.transactionId }.toSet()
        val next = LinkedHashMap<String, Obligation>()
        for (tx in listed) {
            val previous = obligations[tx.requestId]?.takeIf { it.transaction.transactionId == tx.transactionId }
            val ownVerdict = StatusClassifier.classify(tx.asObservation())
            val obligationState = when {
                (tx.requestId to tx.transactionId) in released -> ObligationState.RELEASED
                ownVerdict == StatusVerdict.TERMINAL -> ObligationState.RESOLVED_TERMINAL
                else -> ObligationState.OPEN
            }
            next[tx.requestId] = Obligation(tx, obligationState, previous?.lastVerdict ?: ownVerdict)
        }
        when (outcome) {
            is EeDiscoveryOutcome.Complete -> {
                // Only a complete answer may drop obligations the EE no longer lists.
                obligations.clear()
                obligations.putAll(next)
                state = DiscoveryState.COMPLETE
                lastComplete = outcome
                lastFailure = null
            }
            is EeDiscoveryOutcome.Failed -> {
                // Keep everything already known; add whatever the partial answer listed.
                for ((id, o) in next) if (obligations[id]?.blocking != false) obligations[id] = o
                state = DiscoveryState.FAILED
                lastFailure = outcome
            }
        }
    }

    /** Applies an authoritative status answer. NOT_FOUND and rejected queries never resolve an obligation. */
    fun onStatus(requestId: String, observation: PaymentStatusObservation): StatusVerdict? = synchronized(lock) {
        val current = obligations[requestId] ?: return null
        val verdict = StatusClassifier.classify(observation)
        val nextState = when {
            current.state == ObligationState.RELEASED -> ObligationState.RELEASED
            verdict == StatusVerdict.TERMINAL -> ObligationState.RESOLVED_TERMINAL
            verdict == StatusVerdict.IN_PROGRESS || verdict == StatusVerdict.UNKNOWN -> ObligationState.OPEN
            else -> current.state
        }
        obligations[requestId] = current.copy(state = nextState, lastVerdict = verdict)
        verdict
    }

    fun gate(): LedgerGate = synchronized(lock) {
        when (state) {
            DiscoveryState.NOT_RUN -> LedgerGate.Blocked(
                BlockReason.EE_DISCOVERY_REQUIRED,
                emptyList(),
                "EE unresolved-transaction discovery has not completed since start.",
            )
            DiscoveryState.FAILED -> LedgerGate.Blocked(
                BlockReason.EE_DISCOVERY_FAILED,
                obligations.values.filter { it.blocking }.map { it.transaction.requestId },
                "EE discovery failed: ${lastFailure?.failure} ${lastFailure?.detail.orEmpty()}".trim(),
            )
            DiscoveryState.COMPLETE -> {
                val open = obligations.values.filter { it.blocking }
                if (open.isEmpty()) {
                    LedgerGate.Clear
                } else {
                    LedgerGate.Blocked(
                        BlockReason.EE_UNRESOLVED_TRANSACTIONS,
                        open.map { it.transaction.requestId },
                        "${open.size} unresolved transaction(s) at the EE.",
                    )
                }
            }
        }
    }

    /**
     * Evidence for releasing an unreadable local record: only when the latest discovery is complete
     * and nothing is blocking. Null otherwise.
     */
    fun clearanceEvidence(reference: String): ReconciliationEvidence.EeDiscoveryClear? = synchronized(lock) {
        val complete = lastComplete ?: return null
        if (state != DiscoveryState.COMPLETE || obligations.values.any { it.blocking }) return null
        ReconciliationEvidence.EeDiscoveryClear(
            reference = reference,
            discoveredAtMs = complete.discoveredAtMs,
            serviceInstanceId = complete.serviceInstanceId,
            unresolvedCount = 0,
        )
    }

    /** Operator release of one OPEN obligation. Requires authorisation and evidence bound to it. */
    fun release(
        requestId: String,
        authorization: OperatorAuthorization,
        evidence: ReconciliationEvidence,
        authorizer: OperatorAuthorizer,
        verifier: ReconciliationRecordVerifier,
    ): ReleaseDecision = synchronized(lock) {
        val current = obligations[requestId]?.takeIf { it.blocking }
            ?: return ReleaseDecision.Rejected(ReleaseRejection.NOTHING_TO_RELEASE)
        if (!authorizer.authorize(authorization, OperatorAuthorizer.ACTION_RELEASE_UNRESOLVED)) {
            return ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED)
        }
        if (evidence.reference.isBlank()) return ReleaseDecision.Rejected(ReleaseRejection.BARE_REFERENCE)
        val tx = current.transaction
        val rejection: ReleaseRejection? = when (evidence) {
            is ReconciliationEvidence.EeTerminalStatus -> when {
                evidence.requestId != tx.requestId || evidence.transactionId != tx.transactionId ->
                    ReleaseRejection.EVIDENCE_MISMATCH
                StatusClassifier.classify(evidence.observation) != StatusVerdict.TERMINAL ->
                    ReleaseRejection.EVIDENCE_NOT_TERMINAL
                else -> null
            }
            is ReconciliationEvidence.AuthoritativeReconciliationRecord -> when {
                evidence.requestId != tx.requestId ||
                    evidence.transactionId != tx.transactionId ||
                    evidence.amountMinor != tx.amountMinor ||
                    evidence.currency != tx.currency ||
                    evidence.merchantId != tx.merchantId ||
                    evidence.terminalId != tx.terminalId -> ReleaseRejection.EVIDENCE_MISMATCH
                evidence.finalOutcome !in TERMINAL_OUTCOMES -> ReleaseRejection.EVIDENCE_NOT_TERMINAL
                evidence.signature.isBlank() || !verifier.verify(evidence) -> ReleaseRejection.EVIDENCE_UNVERIFIED
                else -> null
            }
            // A discovery that still lists this request cannot prove it settled.
            is ReconciliationEvidence.EeDiscoveryClear -> ReleaseRejection.EVIDENCE_MISMATCH
        }
        if (rejection != null) return ReleaseDecision.Rejected(rejection)
        releases.add(
            ReleasedObligation(
                requestId = tx.requestId,
                transactionId = tx.transactionId,
                reference = evidence.reference.trim(),
                operatorId = authorization.operatorId,
                evidenceKind = evidence::class.java.simpleName,
                releasedAtMs = clock(),
            ),
        )
        obligations[requestId] = current.copy(state = ObligationState.RELEASED)
        ReleaseDecision.Released(requestId, evidence.reference.trim())
    }

    companion object {
        val TERMINAL_OUTCOMES = setOf("APPROVED", "DECLINED", "CANCELLED", "FAILED", "REVERSED", "TEST_REQUEST_ACCEPTED")
    }
}
