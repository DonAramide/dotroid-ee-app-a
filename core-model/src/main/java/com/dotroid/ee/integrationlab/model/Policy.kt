package com.dotroid.ee.integrationlab.model

import java.security.MessageDigest

object Redactor {
    private val allow = setOf(
        "requestId",
        "correlationId",
        "transactionType",
        "amountMinor",
        "currency",
        "merchantId",
        "terminalId",
        "processorPreference",
        "secondaryProcessor",
        "outcome",
        "responseCode",
        "safeMessage",
        "eventId",
        "sequence",
        "maxEvents",
        "interfaceName",
        "methodName",
        "durationMs",
        "connectionState",
        "errorCode",
        "serviceInstanceId",
        "submissionCertainty",
        "reconciliationStatus",
        "cardLast4",
        "resultCategory",
        "routingDecision",
        "fallbackReason",
    )

    private val denyFragments = listOf(
        "pin", "pan", "track", "cvv", "cvc", "icvv", "pinblock", "cryptogram",
        "secret", "password", "credential", "launchtoken", "emv", "iccdata",
        "privatekey", "certificatepem",
    )

    fun sanitize(input: Map<String, String?>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for ((rawKey, rawValue) in input) {
            if (rawValue == null) continue
            val key = rawKey.trim()
            val lower = key.lowercase()
            if (denyFragments.any { lower.contains(it) }) continue
            if (key !in allow) continue
            out[key] = rawValue.take(256)
        }
        return out
    }
}

class EventSequenceTracker {
    private val seenIds = mutableSetOf<String>()
    private val buffered = sortedMapOf<Long, String>()
    var highestContiguous: Long = 0L
        private set
    var gapDetected: Boolean = false
        private set

    fun observe(eventId: String, sequence: Long): SequenceDecision {
        if (sequence <= 0L || eventId.isBlank()) return SequenceDecision.INVALID
        if (!seenIds.add(eventId)) return SequenceDecision.DUPLICATE
        if (sequence <= highestContiguous) return SequenceDecision.DUPLICATE_SEQUENCE
        buffered[sequence] = eventId
        var advanced = false
        while (buffered.containsKey(highestContiguous + 1L)) {
            buffered.remove(highestContiguous + 1L)
            highestContiguous += 1L
            advanced = true
        }
        gapDetected = buffered.isNotEmpty()
        return when {
            sequence > highestContiguous && !advanced -> SequenceDecision.HELD_FOR_GAP
            gapDetected -> SequenceDecision.ACCEPTED_WITH_GAP
            else -> SequenceDecision.ACCEPTED
        }
    }
}

enum class SequenceDecision {
    ACCEPTED,
    ACCEPTED_WITH_GAP,
    HELD_FOR_GAP,
    DUPLICATE,
    DUPLICATE_SEQUENCE,
    INVALID,
}

data class SequencedEvent(val eventId: String, val sequence: Long, val stage: String)

data class ReplayPage(
    val events: List<SequencedEvent>,
    val nextSequenceCursor: Long,
    val hasMore: Boolean,
    val earliestAvailableSequence: Long,
    val latestSequence: Long,
    val replayGap: Boolean,
)

object ReplayPager {
    fun page(events: List<SequencedEvent>, afterSequenceExclusive: Long, maxEvents: Int): ReplayPage {
        require(maxEvents > 0) { "maxEvents must be positive" }
        val ordered = events.sortedBy { it.sequence }
        val earliest = ordered.firstOrNull()?.sequence ?: 0L
        val latest = ordered.lastOrNull()?.sequence ?: 0L
        val filtered = ordered.filter { it.sequence > afterSequenceExclusive }
        val slice = filtered.take(maxEvents)
        val hasMore = filtered.size > slice.size
        val next = slice.lastOrNull()?.sequence ?: afterSequenceExclusive
        var expected = afterSequenceExclusive + 1L
        var gap = false
        for (event in slice) {
            if (event.sequence != expected) gap = true
            expected = event.sequence + 1L
        }
        return ReplayPage(slice, next, hasMore, earliest, latest, gap)
    }
}

data class ConfigLayers(
    val builtin: Map<String, String?> = emptyMap(),
    val adminDefaults: Map<String, String?> = emptyMap(),
    val application: Map<String, String?> = emptyMap(),
    val transaction: Map<String, String?> = emptyMap(),
    val locks: Set<String> = emptySet(),
    val mandatory: Map<String, String?> = emptyMap(),
)

data class ResolvedProperty(val value: String?, val source: String)

object ConfigurationPrecedence {
    fun resolve(key: String, layers: ConfigLayers): ResolvedProperty {
        if (layers.mandatory.containsKey(key)) {
            return ResolvedProperty(layers.mandatory[key], "MANDATORY_POLICY")
        }
        if (key in layers.locks) {
            val locked = when {
                layers.adminDefaults.containsKey(key) -> layers.adminDefaults[key]
                else -> layers.builtin[key]
            }
            return ResolvedProperty(locked, "LOCK")
        }
        if (layers.transaction.containsKey(key)) {
            return ResolvedProperty(layers.transaction[key], "TRANSACTION_OVERRIDE")
        }
        if (layers.application.containsKey(key)) {
            return ResolvedProperty(layers.application[key], "APPLICATION")
        }
        if (layers.adminDefaults.containsKey(key)) {
            return ResolvedProperty(layers.adminDefaults[key], "ADMIN_DEFAULT")
        }
        if (layers.builtin.containsKey(key)) {
            return ResolvedProperty(layers.builtin[key], "BUILTIN_DEFAULT")
        }
        return ResolvedProperty(null, "MISSING")
    }
}

data class FrozenSnapshot(val values: Map<String, String?>) {
    fun readOnly(): Map<String, String?> = values.toMap()
}

object SnapshotIsolation {
    fun freeze(current: Map<String, String?>): FrozenSnapshot = FrozenSnapshot(current.toMap())
}

data class StoredSubmission(
    val requestId: String,
    val fingerprint: String,
    val localReference: String,
)

sealed class IdempotencyDecision {
    data class AcceptNew(val stored: StoredSubmission) : IdempotencyDecision()
    data class ReplayOriginal(val stored: StoredSubmission) : IdempotencyDecision()
    data class Conflict(val stored: StoredSubmission) : IdempotencyDecision()
}

class SubmissionLedger {
    private val lock = Any()
    private val byId = HashMap<String, StoredSubmission>()

    fun evaluate(requestId: String, fingerprint: String): IdempotencyDecision = synchronized(lock) {
        val existing = byId[requestId]
        when {
            existing == null -> {
                val stored = StoredSubmission(requestId, fingerprint, "LOCAL-$requestId")
                byId[requestId] = stored
                IdempotencyDecision.AcceptNew(stored)
            }
            existing.fingerprint == fingerprint -> IdempotencyDecision.ReplayOriginal(existing)
            else -> IdempotencyDecision.Conflict(existing)
        }
    }
}

enum class RecoveryStep {
    RESTORE_REFERENCE,
    REVERIFY_IDENTITY,
    RECONNECT,
    NEGOTIATE,
    REGISTER_LISTENER,
    REPLAY_EVENTS,
    QUERY_STATUS,
    UPDATE_PRESENTATION,
}

object RecoveryPolicy {
    fun steps(): List<RecoveryStep> = RecoveryStep.entries

    fun mayCreateFinancialRequest(trigger: String): Boolean = false
}

data class SafeError(val code: String, val authoritative: Boolean, val message: String)

object IpcErrorNormalizer {
    fun fromThrowable(error: Throwable): SafeError = fromClassName(error.javaClass.name)

    fun fromClassName(className: String): SafeError = when {
        className.endsWith("TimeoutCancellationException") -> SafeError(
            code = "CLIENT_TIMEOUT_NOT_AUTHORITATIVE",
            authoritative = false,
            message = "The client timed out. This does not prove App B did not execute the operation.",
        )
        className.endsWith("DeadObjectException") -> SafeError(
            code = "BINDER_DEAD",
            authoritative = true,
            message = "The remote Binder died.",
        )
        className.endsWith("RemoteException") -> SafeError(
            code = "REMOTE_EXCEPTION",
            authoritative = true,
            message = "The remote call failed.",
        )
        className.endsWith("SecurityException") -> SafeError(
            code = "UNAUTHORIZED",
            authoritative = true,
            message = "Android denied the call.",
        )
        else -> SafeError(
            code = "UNEXPECTED",
            authoritative = false,
            message = "The client hit an unexpected error.",
        )
    }
}

fun sha256Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}
