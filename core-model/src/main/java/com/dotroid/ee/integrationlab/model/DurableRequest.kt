package com.dotroid.ee.integrationlab.model

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/** How a typed submit call ended, from App A's point of view. */
enum class SubmitDisposition {
    /** The Binder submit call was never issued (plane down before send). Nothing reached App B. */
    NOT_SENT,
    ACCEPTED,
    DUPLICATE,
    /** App B answered REJECTED before accepting the request. */
    REJECTED_BY_SERVICE,
    CONFLICT,
    /** The call may have reached App B but no definitive answer arrived (Binder failure, timeout, lost response). */
    OUTCOME_UNKNOWN,
    /**
     * EE protocol 1003 admission refused the request before journaling it: nothing was executed and
     * the requestId stays unused. Typed reason in [AdmissionRefusals].
     */
    ADMISSION_REFUSED,
}

/** EE v1.3 admission outcomes (PaymentError.category on a REJECTED submit). */
object AdmissionRefusals {
    const val UNRESOLVED_TRANSACTION_EXISTS = "UNRESOLVED_TRANSACTION_EXISTS"
    const val RECOVERY_REQUIRED = "RECOVERY_REQUIRED"
    const val ADMISSION_CONFLICT = "ADMISSION_CONFLICT"
    const val RECOVERY_AUTHORITY_UNAVAILABLE = "RECOVERY_AUTHORITY_UNAVAILABLE"
    const val JOURNAL_UNAVAILABLE = "JOURNAL_UNAVAILABLE"

    val ALL = setOf(
        UNRESOLVED_TRANSACTION_EXISTS,
        RECOVERY_REQUIRED,
        ADMISSION_CONFLICT,
        RECOVERY_AUTHORITY_UNAVAILABLE,
        JOURNAL_UNAVAILABLE,
    )

    /** Refusals that mean the EE holds an obligation App A must rediscover before anything else. */
    val REQUIRE_REDISCOVERY = setOf(UNRESOLVED_TRANSACTION_EXISTS, RECOVERY_REQUIRED)
}

/** Per-payment lifecycle correlation ids (UUID v4), shared with the EE PAY screen and dashboards. */
object PaymentCorrelation {
    private val UUID_V4 = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    fun newId(): String = java.util.UUID.randomUUID().toString()

    fun isUuidV4(value: String?): Boolean = value != null && UUID_V4.matches(value)
}

/** Payment-plane status fields relevant to resolution. No card data. */
data class PaymentStatusObservation(
    val status: String,
    val submissionCertainty: String,
    val enquiryRequired: Boolean,
    val errorCode: Int?,
)

enum class StatusVerdict {
    TERMINAL,
    IN_PROGRESS,
    UNKNOWN,
    NOT_FOUND,
    QUERY_REJECTED,
}

object StatusClassifier {
    const val ERROR_NOT_FOUND = 2006
    /**
     * EE v1.4: a maker and a different checker attested the record as a LAB synthetic run with no
     * financial effect. Terminal and resolved, never an approval. The EE keeps the original
     * submission certainty on the record, so this status is checked before certainty.
     */
    const val CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT = "CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT"
    private val terminalStatuses = setOf("APPROVED", "DECLINED", "CANCELLED", "FAILED", "TEST_REQUEST_ACCEPTED")
    private val inProgressStatuses = setOf("RECEIVED", "ACCEPTED", "WAITING_FOR_CARD", "PROCESSING")
    private val uncertainCertainties = setOf("UNKNOWN", "SUBMISSION_IN_PROGRESS")

    fun classify(observation: PaymentStatusObservation): StatusVerdict {
        val error = observation.errorCode
        if (error == ERROR_NOT_FOUND) return StatusVerdict.NOT_FOUND
        if (error != null && error != 0) return StatusVerdict.QUERY_REJECTED
        if (observation.status == CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT && !observation.enquiryRequired) {
            return StatusVerdict.TERMINAL
        }
        if (observation.enquiryRequired ||
            observation.status == "UNKNOWN_OUTCOME" ||
            observation.submissionCertainty in uncertainCertainties
        ) {
            return StatusVerdict.UNKNOWN
        }
        if (observation.status in terminalStatuses) return StatusVerdict.TERMINAL
        if (observation.status in inProgressStatuses) return StatusVerdict.IN_PROGRESS
        return StatusVerdict.UNKNOWN
    }
}

enum class RequestPhase {
    /** Nothing that could have reached App B has been sent for this requestId. */
    READY,
    /** Persisted immediately before the Binder submit call. Found on restart ⇒ outcome unknown. */
    SUBMITTING,
    ACCEPTED,
    UNRESOLVED,
    RESOLVED_TERMINAL,
    CONFIRMED_NOT_SUBMITTED,
    ;

    val rotationAllowed: Boolean get() = this == READY || this == RESOLVED_TERMINAL || this == CONFIRMED_NOT_SUBMITTED
    val mayHaveReachedService: Boolean get() = this == SUBMITTING || this == ACCEPTED || this == UNRESOLVED
}

/** Durable in-progress request reference. Identifiers and a payload fingerprint only. */
data class PendingRequestRecord(
    val requestId: String,
    val correlationId: String,
    val phase: RequestPhase,
    val fingerprint: String? = null,
    val phaseBeforeSubmit: RequestPhase? = null,
    val attempts: Int = 0,
    val lastVerdict: String? = null,
    val updatedEpochMs: Long = 0L,
) {
    fun toProperties(): Properties = Properties().apply {
        setProperty("requestId", requestId)
        setProperty("correlationId", correlationId)
        setProperty("phase", phase.name)
        fingerprint?.let { setProperty("fingerprint", it) }
        phaseBeforeSubmit?.let { setProperty("phaseBeforeSubmit", it.name) }
        setProperty("attempts", attempts.toString())
        lastVerdict?.let { setProperty("lastVerdict", it) }
        setProperty("updatedEpochMs", updatedEpochMs.toString())
    }

    companion object {
        fun fromProperties(props: Properties): PendingRequestRecord? {
            val requestId = props.getProperty("requestId")?.takeIf { it.isNotBlank() } ?: return null
            val correlationId = props.getProperty("correlationId")?.takeIf { it.isNotBlank() } ?: return null
            // An unreadable phase is treated as unresolved: never assume a request was not sent.
            val phase = props.getProperty("phase")
                ?.let { runCatching { RequestPhase.valueOf(it) }.getOrNull() }
                ?: RequestPhase.UNRESOLVED
            return PendingRequestRecord(
                requestId = requestId,
                correlationId = correlationId,
                phase = phase,
                fingerprint = props.getProperty("fingerprint"),
                phaseBeforeSubmit = props.getProperty("phaseBeforeSubmit")
                    ?.let { runCatching { RequestPhase.valueOf(it) }.getOrNull() },
                attempts = props.getProperty("attempts")?.toIntOrNull() ?: 0,
                lastVerdict = props.getProperty("lastVerdict"),
                updatedEpochMs = props.getProperty("updatedEpochMs")?.toLongOrNull() ?: 0L,
            )
        }
    }
}

/**
 * The stored record exists but cannot be fully read. [recoveredRequestId] is the requestId when it is still
 * legible. The caller must treat the request as possibly sent and must not mint a replacement requestId.
 */
class UnreadablePendingRequestException(
    val recoveredRequestId: String?,
    cause: Throwable? = null,
) : IOException("Pending request record is unreadable", cause)

interface PendingRequestStore {
    /** Returns null only when no record has ever been stored. Throws [UnreadablePendingRequestException] otherwise. */
    fun load(): PendingRequestRecord?
    fun save(record: PendingRequestRecord)
    /** Keeps the unreadable record for investigation before it is replaced. */
    fun preserveUnreadable() {}
}

class InMemoryPendingRequestStore(initial: PendingRequestRecord? = null) : PendingRequestStore {
    @Volatile private var record: PendingRequestRecord? = initial
    var saves: Int = 0
        private set

    override fun load(): PendingRequestRecord? = record

    override fun save(record: PendingRequestRecord) {
        this.record = record
        saves++
    }
}

/** Atomic properties-file store. On Android, place [file] under noBackupFilesDir. */
class FilePendingRequestStore(private val file: File) : PendingRequestStore {
    override fun load(): PendingRequestRecord? {
        if (!file.exists()) return null
        val props = Properties()
        try {
            file.inputStream().use { props.load(it) }
        } catch (e: IOException) {
            throw UnreadablePendingRequestException(null, e)
        } catch (e: IllegalArgumentException) {
            throw UnreadablePendingRequestException(null, e)
        }
        return PendingRequestRecord.fromProperties(props)
            ?: throw UnreadablePendingRequestException(props.getProperty("requestId")?.trim()?.takeIf { it.isNotEmpty() })
    }

    override fun preserveUnreadable() {
        if (!file.exists()) return
        val kept = File(file.parentFile, "${file.name}.unreadable-${System.currentTimeMillis()}")
        Files.copy(file.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun save(record: PendingRequestRecord) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.outputStream().use { out ->
            record.toProperties().store(out, null)
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

sealed class SubmitGate {
    data class Allowed(val requestId: String, val correlationId: String) : SubmitGate()
    data class Blocked(val reason: BlockReason, val requestId: String) : SubmitGate()
}

enum class BlockReason {
    /** A previous submit may have reached App B; its outcome is not known. */
    OUTCOME_UNRESOLVED,
    /** Restart or reconnect happened while a request may be in flight; query status first. */
    STATUS_INQUIRY_REQUIRED,
    /** The current requestId already has a definitive outcome; a different payload needs a new requestId. */
    ROTATE_REQUIRED,
    /** The durable record could not be read and no requestId was recoverable; manual reconciliation required. */
    RECORD_UNREADABLE,
    /** EE unresolved-transaction discovery has not completed since start (or local state was lost). */
    EE_DISCOVERY_REQUIRED,
    /** EE discovery failed or was incomplete (EE unavailable, too old, unauthorised). Fail closed. */
    EE_DISCOVERY_FAILED,
    /** The EE holds one or more unresolved transactions for this app. */
    EE_UNRESOLVED_TRANSACTIONS,
}

/**
 * Durable requestId state machine for one in-progress payment.
 *
 * Financial rules enforced here:
 * - An unresolved (unknown) outcome never authorizes a new submission.
 * - NOT_FOUND alone never resolves a request that may have reached App B.
 * - The requestId changes only through [rotate], which requires a definitive outcome.
 * - [onReconnected] / restart only demand a status inquiry; nothing is resubmitted.
 * - A missing record (fresh install, cleared data, deleted file) does not mean "nothing unresolved":
 *   no requestId is minted until [onEeDiscoveryClear] is called after a complete EE discovery.
 */
class DurableRequestCoordinator(
    private val store: PendingRequestStore,
    private val newId: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private var record: PendingRequestRecord
    private var statusInquiryRequired: Boolean
    /** True while the stored record is unreadable and no requestId could be recovered. Nothing is persisted. */
    private var recordUnreadable = false
    private var unreadableSinceMs = 0L
    /** True while no local record exists and EE discovery has not yet cleared minting. Nothing is persisted. */
    private var awaitingDiscovery = false

    init {
        val loaded = try {
            store.load()
        } catch (e: UnreadablePendingRequestException) {
            store.preserveUnreadable()
            val recovered = e.recoveredRequestId
            if (recovered != null) {
                PendingRequestRecord(recovered, recovered, RequestPhase.UNRESOLVED, lastVerdict = UNREADABLE_VERDICT, updatedEpochMs = clock())
                    .also(store::save)
            } else {
                recordUnreadable = true
                unreadableSinceMs = clock()
                PendingRequestRecord(UNKNOWN_REQUEST_ID, UNKNOWN_REQUEST_ID, RequestPhase.UNRESOLVED, lastVerdict = UNREADABLE_VERDICT, updatedEpochMs = clock())
            }
        }
        record = when {
            loaded == null -> {
                awaitingDiscovery = true
                PendingRequestRecord(AWAITING_DISCOVERY_ID, AWAITING_DISCOVERY_ID, RequestPhase.READY, lastVerdict = AWAITING_DISCOVERY_VERDICT, updatedEpochMs = clock())
            }
            // A crash between persisting SUBMITTING and recording the result: the call may have been sent.
            loaded.phase == RequestPhase.SUBMITTING -> loaded.copy(phase = RequestPhase.UNRESOLVED, updatedEpochMs = clock())
                .also(store::save)
            else -> loaded
        }
        statusInquiryRequired = record.phase.mayHaveReachedService && !recordUnreadable
    }

    fun current(): PendingRequestRecord = synchronized(lock) { record }

    fun isRecordUnreadable(): Boolean = synchronized(lock) { recordUnreadable }

    fun isAwaitingDiscovery(): Boolean = synchronized(lock) { awaitingDiscovery }

    /**
     * Called only after a complete EE discovery left nothing blocking. Mints the first requestId
     * when no local record existed. Returns true when a requestId was minted.
     */
    fun onEeDiscoveryClear(): Boolean = synchronized(lock) {
        if (!awaitingDiscovery) return false
        awaitingDiscovery = false
        persist(PendingRequestRecord(newId(), newId(), RequestPhase.READY, updatedEpochMs = clock()))
        true
    }

    /**
     * Mints the first requestId after a complete EE discovery so an isolated engineering TEST
     * can be submitted. Unresolved financial obligations stay in the ledger; this does not
     * authorize a new purchase.
     */
    fun mintAfterCompleteDiscoveryForEngineering(): Boolean = synchronized(lock) {
        if (!awaitingDiscovery) return false
        awaitingDiscovery = false
        persist(PendingRequestRecord(newId(), newId(), RequestPhase.READY, updatedEpochMs = clock()))
        true
    }

    /** False while the record is unreadable or absent: there is no requestId to query. */
    fun needsStatusInquiry(): Boolean = synchronized(lock) {
        !recordUnreadable && !awaitingDiscovery && (statusInquiryRequired || record.phase.mayHaveReachedService)
    }

    fun submitGate(fingerprint: String): SubmitGate = synchronized(lock) {
        val r = record
        when {
            recordUnreadable -> SubmitGate.Blocked(BlockReason.RECORD_UNREADABLE, r.requestId)
            awaitingDiscovery -> SubmitGate.Blocked(BlockReason.EE_DISCOVERY_REQUIRED, r.requestId)
            statusInquiryRequired -> SubmitGate.Blocked(BlockReason.STATUS_INQUIRY_REQUIRED, r.requestId)
            r.phase.mayHaveReachedService -> SubmitGate.Blocked(BlockReason.OUTCOME_UNRESOLVED, r.requestId)
            r.phase == RequestPhase.READY -> SubmitGate.Allowed(r.requestId, r.correlationId)
            // Resolved: only an intentional identical duplicate may reuse the requestId.
            r.fingerprint == fingerprint -> SubmitGate.Allowed(r.requestId, r.correlationId)
            else -> SubmitGate.Blocked(BlockReason.ROTATE_REQUIRED, r.requestId)
        }
    }

    /**
     * PAY press: gives the payment a fresh correlationId, but only while nothing that could have
     * reached App B was sent under the current requestId (phase READY). Any other phase keeps the
     * stored correlationId so an idempotent replay sends exactly the same payload.
     */
    fun beginPayment(newCorrelationId: () -> String): PendingRequestRecord = synchronized(lock) {
        if (recordUnreadable || awaitingDiscovery || statusInquiryRequired || record.phase != RequestPhase.READY) {
            return record
        }
        persist(record.copy(correlationId = newCorrelationId(), updatedEpochMs = clock()))
        record
    }

    /** Persists SUBMITTING before the Binder call. Returns null when the gate is closed. */
    fun markSubmitting(fingerprint: String): PendingRequestRecord? = synchronized(lock) {
        if (submitGate(fingerprint) !is SubmitGate.Allowed) return null
        val next = record.copy(
            phase = RequestPhase.SUBMITTING,
            phaseBeforeSubmit = record.phase,
            fingerprint = fingerprint,
            attempts = record.attempts + 1,
            updatedEpochMs = clock(),
        )
        persist(next)
        next
    }

    fun onSubmitOutcome(disposition: SubmitDisposition): PendingRequestRecord = synchronized(lock) {
        if (record.phase != RequestPhase.SUBMITTING) return record
        val phase = when (disposition) {
            SubmitDisposition.NOT_SENT, SubmitDisposition.ADMISSION_REFUSED -> record.phaseBeforeSubmit ?: RequestPhase.UNRESOLVED
            SubmitDisposition.ACCEPTED, SubmitDisposition.DUPLICATE -> RequestPhase.ACCEPTED
            SubmitDisposition.REJECTED_BY_SERVICE -> RequestPhase.CONFIRMED_NOT_SUBMITTED
            SubmitDisposition.CONFLICT, SubmitDisposition.OUTCOME_UNKNOWN -> RequestPhase.UNRESOLVED
        }
        persist(record.copy(phase = phase, lastVerdict = disposition.name, updatedEpochMs = clock()))
        record
    }

    fun onStatus(observation: PaymentStatusObservation): StatusVerdict = synchronized(lock) {
        val verdict = StatusClassifier.classify(observation)
        if (recordUnreadable || awaitingDiscovery) return verdict
        val phase = record.phase
        val nextPhase = when (verdict) {
            StatusVerdict.TERMINAL -> RequestPhase.RESOLVED_TERMINAL
            StatusVerdict.IN_PROGRESS -> if (phase == RequestPhase.ACCEPTED) phase else RequestPhase.UNRESOLVED
            StatusVerdict.UNKNOWN -> RequestPhase.UNRESOLVED
            // NOT_FOUND is not proof of non-submission: whatever was unresolved stays unresolved.
            StatusVerdict.NOT_FOUND -> phase
            StatusVerdict.QUERY_REJECTED -> phase
        }
        if (verdict != StatusVerdict.QUERY_REJECTED) statusInquiryRequired = false
        persist(record.copy(phase = nextPhase, lastVerdict = verdict.name, updatedEpochMs = clock()))
        verdict
    }

    /** Called when a plane is restored. Requires a status inquiry; never resubmits. */
    fun onReconnected(): Boolean = synchronized(lock) {
        if (recordUnreadable || awaitingDiscovery) return false
        if (record.phase.mayHaveReachedService) statusInquiryRequired = true
        statusInquiryRequired
    }

    /** New requestId only after a definitive outcome (or when nothing was ever sent). */
    fun rotate(): Boolean = synchronized(lock) {
        if (recordUnreadable || awaitingDiscovery || !record.phase.rotationAllowed || statusInquiryRequired) return false
        persist(PendingRequestRecord(newId(), newId(), RequestPhase.READY, updatedEpochMs = clock()))
        true
    }

    /** A bare reconciliation reference is not evidence. Always refused; kept so old call sites fail closed. */
    @Deprecated("A reference alone cannot release an unreadable record; pass authorization and evidence.")
    fun releaseUnreadableAfterReconciliation(@Suppress("UNUSED_PARAMETER") operatorReference: String): Boolean = false

    /**
     * Operator action after the unreadable request has been reconciled. Never called automatically.
     * Requires an authorised operator and [ReconciliationEvidence.EeDiscoveryClear] from a complete EE
     * discovery taken after the record became unreadable that listed nothing blocking.
     */
    fun releaseUnreadableAfterReconciliation(
        authorization: OperatorAuthorization,
        evidence: ReconciliationEvidence,
        authorizer: OperatorAuthorizer,
    ): ReleaseDecision = synchronized(lock) {
        if (!recordUnreadable) return ReleaseDecision.Rejected(ReleaseRejection.NOTHING_TO_RELEASE)
        if (!authorizer.authorize(authorization, OperatorAuthorizer.ACTION_RELEASE_UNREADABLE)) {
            return ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED)
        }
        if (evidence.reference.isBlank()) return ReleaseDecision.Rejected(ReleaseRejection.BARE_REFERENCE)
        val clear = evidence as? ReconciliationEvidence.EeDiscoveryClear
            ?: return ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_MISMATCH)
        if (clear.unresolvedCount != 0) return ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_NOT_TERMINAL)
        if (clear.discoveredAtMs < unreadableSinceMs) return ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_STALE)
        recordUnreadable = false
        val reference = clear.reference.trim()
        persist(
            PendingRequestRecord(
                newId(),
                newId(),
                RequestPhase.READY,
                lastVerdict = "RELEASED:$reference:by=${authorization.operatorId}",
                updatedEpochMs = clock(),
            ),
        )
        ReleaseDecision.Released(UNKNOWN_REQUEST_ID, reference)
    }

    companion object {
        const val UNKNOWN_REQUEST_ID = "unreadable"
        const val UNREADABLE_VERDICT = "RECORD_UNREADABLE"
        const val AWAITING_DISCOVERY_ID = "awaiting-ee-discovery"
        const val AWAITING_DISCOVERY_VERDICT = "AWAITING_EE_DISCOVERY"
    }

    private fun persist(next: PendingRequestRecord) {
        store.save(next)
        record = next
    }
}
