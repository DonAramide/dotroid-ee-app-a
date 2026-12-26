package com.dotroid.ee.integrationlab.model

data class RestrictedTerminalConfiguration(
    val available: Boolean,
    val reason: String? = null,
    val institutionDisplayName: String = "",
    val deviceId: String = "",
    val enrollmentIdentity: String = "",
    val lifecycleState: String = "",
    val attestationTrustTier: String = "",
    val configurationSyncStatus: String = "",
    val displayCurrency: String = "",
    val supportedNonFinancialCapabilities: String = "",
    val financialReadinessReason: String = "",
    val configurationVersion: Long = 0L,
    val financialExecution: Boolean = false,
) {
    fun readinessText(): String {
        if (!available) return reason ?: "Restricted configuration is unavailable."
        return financialReadinessReason.ifBlank { "This device is not financially eligible." }
    }

    companion object {
        fun unavailable(reason: String) = RestrictedTerminalConfiguration(available = false, reason = reason)

        fun parse(json: String?): RestrictedTerminalConfiguration {
            if (json.isNullOrBlank()) return unavailable("Restricted configuration is unavailable.")
            val fields = TerminalPaymentConfiguration.parseFlat(json)
                ?: return unavailable("Restricted configuration could not be read.")
            if (fields["available"] == "false") {
                return unavailable(fields["reason"] ?: "Restricted configuration is unavailable.")
            }
            if (fields["capability"] != "read_only_restricted_terminal_configuration") {
                return unavailable("Restricted configuration capability is invalid.")
            }
            if (fields["financial_execution"] == "true") {
                return unavailable("Restricted configuration refused a financial execution claim.")
            }
            if (!fields["terminal_id"].isNullOrBlank() || !fields["merchant_id"].isNullOrBlank()) {
                return unavailable("Restricted configuration contained a financial terminal binding.")
            }
            return RestrictedTerminalConfiguration(
                available = true,
                institutionDisplayName = fields["institution_display_name"].orEmpty(),
                deviceId = fields["device_id"].orEmpty(),
                enrollmentIdentity = fields["enrollment_identity"].orEmpty(),
                lifecycleState = fields["lifecycle_state"].orEmpty(),
                attestationTrustTier = fields["attestation_trust_tier"].orEmpty(),
                configurationSyncStatus = fields["configuration_sync_status"].orEmpty(),
                displayCurrency = fields["display_currency"].orEmpty(),
                supportedNonFinancialCapabilities = fields["supported_non_financial_capabilities"].orEmpty(),
                financialReadinessReason = fields["financial_readiness_reason"].orEmpty(),
                configurationVersion = fields["configuration_version"]?.toLongOrNull() ?: 0L,
                financialExecution = false,
            )
        }
    }
}
