package com.dotroid.ee.integrationlab.ipc

/** Reads the display fields of an EE v1.6 attestation challenge. Never logs the JSON. */
object AttestationChallengeParser {
    data class Challenge(
        val pendingRequestId: String,
        val challengeNonce: String,
        val requestIdsSha256: String,
        val deviceSerial: String,
        val reason: String,
        val requestCount: Int,
        val rawJson: String,
    )

    fun parse(json: String?): Challenge? {
        if (json.isNullOrBlank()) return null
        val root = try {
            MiniJson.parse(json) as? Map<*, *>
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        if (root.string("typ") != "dotroid.ee.attestation-challenge/1") return null
        val pending = root.string("pendingRequestId") ?: return null
        val nonce = root.string("challengeNonce") ?: return null
        val ids = root.string("requestIdsSha256") ?: return null
        val serial = root.string("deviceSerial") ?: return null
        val reason = root.string("reason") ?: return null
        val count = (root["requestCount"] as? Number)?.toInt() ?: return null
        return Challenge(pending, nonce, ids, serial, reason, count, json)
    }

    fun pendingRequestId(json: String?): String? = parse(json)?.pendingRequestId
}

private fun Map<*, *>.string(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }
