package com.dotroid.ee.integrationlab.model

/**
 * EE v1.4 read-only reconciliation report, reduced to what the LAB Reconciliation screen shows:
 * identifiers, enums, counts and timestamps. The EE report carries no card data; nothing else is kept.
 */
data class ReconciliationRecordView(
    val requestId: String,
    val transactionId: String?,
    val status: String?,
    val submissionCertainty: String?,
    val createdAtEpochMs: Long?,
    val createdByServiceVersion: String?,
    val eligibility: String,
    val reasons: List<String>,
    val missingProvenance: List<String>,
    val historicalEligibility: String?,
    val historicalReasons: List<String>,
)

data class ReconciliationReportView(
    val serviceVersion: String?,
    val releaseChannel: String?,
    val attestationAvailable: Boolean,
    val totalUnresolved: Int,
    val eligibleCount: Int,
    val notEligibleCount: Int,
    val attestedClosedCount: Int,
    val complete: Boolean,
    val records: List<ReconciliationRecordView>,
)

sealed class ReconciliationOutcome {
    data class Report(val report: ReconciliationReportView) : ReconciliationOutcome()

    /** The EE answered with a typed error, the call failed, or the EE is too old. Never "nothing to show". */
    data class Failed(val code: String, val detail: String) : ReconciliationOutcome()
}

/** One maker or checker call. The pending request id comes back only from the maker step. */
data class AttestationStepResult(
    val success: Boolean,
    val pendingRequestId: String?,
    val errorCode: String,
    val detail: String,
)

/**
 * Local checks before a maker or checker call. The EE re-checks everything; these only stop
 * obviously wrong input from leaving the app. The app never fills in or approves on its own.
 */
object AttestationInput {
    const val MAX_ACTOR_ID_LENGTH = 64
    const val MAX_RECORDS_PER_REQUEST = 100
    private val SHA256_HEX = Regex("^[0-9a-f]{64}$")
    private val ACTOR_ID = Regex("^[A-Za-z0-9._@:-]{1,$MAX_ACTOR_ID_LENGTH}$")

    fun isSha256Hex(value: String): Boolean = SHA256_HEX.matches(value)

    fun isActorId(value: String): Boolean = ACTOR_ID.matches(value)

    fun parseRequestIds(raw: String): List<String> =
        raw.split(',', '\n', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Null when the maker input is acceptable, otherwise the reason it is not sent. */
    /** Challenge input: ids and the three evidence hashes. No operator id is typed on the device. */
    fun challengeProblem(requestIds: List<String>, evidenceRefs: List<String>): String? = when {
        requestIds.isEmpty() -> "At least one request id is required."
        requestIds.size > MAX_RECORDS_PER_REQUEST -> "At most $MAX_RECORDS_PER_REQUEST request ids per attestation."
        evidenceRefs.any { !isSha256Hex(it) } -> "Evidence references must be lowercase sha256 hex (64 characters)."
        else -> null
    }

    fun makerProblem(requestIds: List<String>, evidenceRefs: List<String>, makerId: String): String? = when {
        requestIds.isEmpty() -> "At least one request id is required."
        requestIds.size > MAX_RECORDS_PER_REQUEST -> "At most $MAX_RECORDS_PER_REQUEST request ids per attestation."
        evidenceRefs.any { !isSha256Hex(it) } -> "Evidence references must be lowercase sha256 hex (64 characters)."
        !isActorId(makerId) -> "Maker id must be 1-$MAX_ACTOR_ID_LENGTH characters of A-Z a-z 0-9 . _ @ : -"
        else -> null
    }

    fun checkerProblem(pendingRequestId: String, checkerId: String, makerId: String?): String? = when {
        pendingRequestId.isBlank() -> "The pending request id from the maker step is required."
        !isActorId(checkerId) -> "Checker id must be 1-$MAX_ACTOR_ID_LENGTH characters of A-Z a-z 0-9 . _ @ : -"
        makerId != null && makerId == checkerId -> "Checker must be a different operator from the maker."
        else -> null
    }
}
