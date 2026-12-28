package com.dotroid.ee.integrationlab.model

data class TerminalPaymentConfiguration(
    val available: Boolean,
    val reason: String? = null,
    val terminalId: String = "",
    val merchantId: String = "",
    val defaultCurrency: String = "",
    val allowedCurrencies: List<String> = emptyList(),
    val allowedTransactionTypes: List<String> = emptyList(),
    val processorRoutingProfile: String = "",
    val transactionLimitMinor: Long = 0L,
    val paymentEnablementStatus: String = "DISABLED",
    val configurationVersion: Long = 0L,
    val environment: String = "",
    val deviceTrustEligibility: String = "",
    val financialExecution: Boolean = false,
    val expiresAtEpochMs: Long = 0L,
) {
    fun readinessReason(
        eeConnected: Boolean,
        paymentsDisabled: Boolean,
        discoveryComplete: Boolean,
        obligationBlocked: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): String? {
        if (!available) return reason ?: "Terminal configuration is unavailable."
        if (expiresAtEpochMs > 0 && nowMs >= expiresAtEpochMs) return "Terminal assignment has expired."
        val eligible = deviceTrustEligibility in setOf("hardware", "hardware_relaxed") ||
            (environment == "TEST" && deviceTrustEligibility == "software")
        if (!financialExecution || !eligible) {
            return "This device is not financially eligible."
        }
        if (paymentEnablementStatus != "ENABLED") return "Payment execution is disabled."
        if (!eeConnected) return "EE is disconnected."
        if (!discoveryComplete) return "Unresolved-obligation discovery has not completed."
        if (obligationBlocked) return "An unresolved obligation blocks payment admission."
        if (paymentsDisabled) return "Payment execution is disabled."
        return null
    }

    companion object {
        fun unavailable(reason: String) = TerminalPaymentConfiguration(available = false, reason = reason)

        fun parse(json: String?): TerminalPaymentConfiguration {
            if (json.isNullOrBlank()) return unavailable("Terminal configuration is unavailable.")
            val fields = flatJson(json) ?: return unavailable("Terminal configuration could not be read.")
            if (fields["available"] == "false") {
                return unavailable(fields["reason"] ?: "Terminal configuration is unavailable.")
            }
            val currencies = fields["allowed_currencies"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val types = fields["allowed_transaction_types"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val terminal = fields["terminal_id"].orEmpty()
            val merchant = fields["merchant_id"].orEmpty()
            if (terminal.isBlank() || merchant.isBlank() || currencies.isEmpty()) {
                return unavailable("Terminal assignment is invalid.")
            }
            return TerminalPaymentConfiguration(
                available = true,
                terminalId = terminal,
                merchantId = merchant,
                defaultCurrency = fields["default_currency"].orEmpty().ifBlank { currencies.first() },
                allowedCurrencies = currencies,
                allowedTransactionTypes = types.ifEmpty { listOf("PURCHASE") },
                processorRoutingProfile = fields["processor_routing_profile"].orEmpty(),
                transactionLimitMinor = fields["transaction_limit_minor"]?.toLongOrNull() ?: 0L,
                paymentEnablementStatus = fields["payment_enablement_status"] ?: "DISABLED",
                configurationVersion = fields["configuration_version"]?.toLongOrNull() ?: 0L,
                environment = fields["environment"].orEmpty(),
                deviceTrustEligibility = fields["device_trust_eligibility"].orEmpty(),
                financialExecution = fields["financial_execution"] == "true",
                expiresAtEpochMs = fields["expires_at_epoch_ms"]?.toLongOrNull() ?: 0L,
            )
        }

        internal fun parseFlat(raw: String): Map<String, String>? = flatJson(raw)

        private fun flatJson(raw: String): Map<String, String>? {
            val text = raw.trim()
            if (!text.startsWith("{") || !text.endsWith("}")) return null
            val out = linkedMapOf<String, String>()
            val body = text.substring(1, text.length - 1).trim()
            if (body.isEmpty()) return out
            var i = 0
            fun skip() { while (i < body.length && body[i].isWhitespace()) i++ }
            while (i < body.length) {
                skip()
                if (i >= body.length || body[i] != '"') return null
                val keyEnd = body.indexOf('"', i + 1)
                if (keyEnd < 0) return null
                val key = body.substring(i + 1, keyEnd)
                i = keyEnd + 1
                skip()
                if (i >= body.length || body[i] != ':') return null
                i++
                skip()
                if (i >= body.length) return null
                val value = if (body[i] == '"') {
                    val end = body.indexOf('"', i + 1)
                    if (end < 0) return null
                    val v = body.substring(i + 1, end)
                    i = end + 1
                    v
                } else {
                    val start = i
                    while (i < body.length && body[i] != ',' && !body[i].isWhitespace()) i++
                    body.substring(start, i)
                }
                out[key] = value
                skip()
                if (i < body.length) {
                    if (body[i] != ',') return null
                    i++
                }
            }
            return out
        }
    }
}
