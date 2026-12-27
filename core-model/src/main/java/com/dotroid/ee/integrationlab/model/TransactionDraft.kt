package com.dotroid.ee.integrationlab.model

data class TransactionDraft(
    val requestId: String,
    val correlationId: String,
    val transactionType: String,
    val amountMinor: Long,
    val currency: String,
    val merchantId: String,
    val terminalId: String,
    val primaryProcessor: String?,
    val secondaryProcessor: String?,
    val routingPolicy: String,
    val timeoutSeconds: Int,
    val originalReference: String?,
    val clientReference: String?,
    val description: String?,
) {
    fun fingerprint(): String {
        val canonical = listOf(
            requestId,
            correlationId,
            transactionType,
            amountMinor.toString(),
            currency,
            merchantId,
            terminalId,
            primaryProcessor.orEmpty(),
            secondaryProcessor.orEmpty(),
            routingPolicy,
            originalReference.orEmpty(),
            clientReference.orEmpty(),
            description.orEmpty(),
        ).joinToString("|")
        return sha256Hex(canonical)
    }
}

object TransactionCatalogue {
    val types = listOf(
        "PURCHASE",
        "BALANCE_INQUIRY",
        "CASH_WITHDRAWAL",
        "REFUND",
        "TRANSFER",
        "REVERSAL",
        "TRANSACTION_STATUS",
        "ENGINEERING_TEST",
    )

    val currencies = listOf("NGN", "USD", "GBP", "EUR", "GHS", "KES", "ZAR", "JPY")

    val processors = listOf(
        "NIBSS",
        "INTERSWITCH",
        "KIMONO",
        "REXCONNECT",
        "TRANSFER_PROCESSOR",
        "MOCK_PROCESSOR",
    )

    fun requiresOriginal(type: String): Boolean = type == "REFUND" || type == "REVERSAL" || type == "TRANSACTION_STATUS"
}

data class ProcessorPresentation(
    val code: String,
    val availability: String = "NOT_DISCOVERED",
    val qualification: String = "UNQUALIFIED",
    val classification: String = "IDENTIFIER_ONLY",
    val health: String = "UNKNOWN",
)
