package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.ReconciliationRecordView
import com.dotroid.ee.integrationlab.model.ReconciliationReportView

/**
 * Parses the EE `getReconciliationReport` JSON. Only allow-listed identifier / enum / count fields
 * are read. Anything unreadable is a failure, never an empty report.
 */
object ReconciliationReportParser {
    fun parse(json: String?): ReconciliationOutcome {
        if (json.isNullOrBlank()) return ReconciliationOutcome.Failed("EMPTY_REPORT", "EE returned no report.")
        val root = try {
            MiniJson.parse(json) as? Map<*, *>
        } catch (e: IllegalArgumentException) {
            null
        } ?: return ReconciliationOutcome.Failed("UNREADABLE_REPORT", "not a JSON object")
        root.string("error")?.let { code -> return ReconciliationOutcome.Failed(code, root.string("message").orEmpty()) }
        val records = root["records"] as? List<*>
            ?: return ReconciliationOutcome.Failed("UNREADABLE_REPORT", "records missing")
        val views = ArrayList<ReconciliationRecordView>(records.size)
        for ((i, item) in records.withIndex()) {
            val r = item as? Map<*, *> ?: return ReconciliationOutcome.Failed("UNREADABLE_REPORT", "record $i")
            val requestId = r.string("requestId")
                ?: return ReconciliationOutcome.Failed("UNREADABLE_REPORT", "record $i has no requestId")
            views += ReconciliationRecordView(
                requestId = requestId,
                transactionId = r.string("transactionId"),
                status = r.string("status"),
                submissionCertainty = r.string("submissionCertainty"),
                createdAtEpochMs = (r["createdAtEpochMs"] as? Number)?.toLong(),
                createdByServiceVersion = r.string("createdByServiceVersion"),
                eligibility = r.string("eligibility") ?: "UNKNOWN",
                reasons = r.strings("reasons"),
                missingProvenance = r.strings("missingProvenance"),
                historicalEligibility = r.string("historicalEligibility"),
                historicalReasons = r.strings("historicalReasons"),
            )
        }
        return ReconciliationOutcome.Report(
            ReconciliationReportView(
                serviceVersion = root.string("serviceVersion"),
                releaseChannel = root.string("releaseChannel"),
                attestationAvailable = root["attestationAvailable"] == true,
                totalUnresolved = root.int("totalUnresolved") ?: views.size,
                eligibleCount = root.int("eligibleCount") ?: 0,
                notEligibleCount = root.int("notEligibleCount") ?: 0,
                attestedClosedCount = root.int("attestedClosedCount") ?: 0,
                complete = root["complete"] == true,
                records = views,
            ),
        )
    }

    private fun Map<*, *>.string(key: String): String? = (this[key] as? String)?.takeIf { it.isNotEmpty() }

    private fun Map<*, *>.int(key: String): Int? = (this[key] as? Number)?.toInt()

    private fun Map<*, *>.strings(key: String): List<String> =
        (this[key] as? List<*>).orEmpty().mapNotNull { (it as? String)?.takeIf { s -> s.isNotEmpty() } }
}
