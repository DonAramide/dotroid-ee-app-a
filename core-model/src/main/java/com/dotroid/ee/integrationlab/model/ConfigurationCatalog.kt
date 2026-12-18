package com.dotroid.ee.integrationlab.model

enum class PropertyType {
    BOOLEAN,
    TEXT,
    COLOR,
    NUMBER,
    ENUM,
    IMAGE_URI,
}

data class ConfigProperty(
    val name: String,
    val type: PropertyType,
    val group: String,
    val defaultValue: String,
    val privilege: String,
    val minNumber: Int? = null,
    val maxNumber: Int? = null,
    val mandatoryDisclosure: Boolean = false,
)

data class UnsupportedLegacyProperty(
    val name: String,
    val status: String = "NOT_SUPPORTED",
)

object ConfigurationCatalog {
    const val SOURCE = "APP_B_CONFIGURATION_SCHEMA_v1_46"

    val UNSUPPORTED_LEGACY_APP_A_PROPERTIES: List<UnsupportedLegacyProperty> = listOf(
        UnsupportedLegacyProperty("logoUri"),
        UnsupportedLegacyProperty("amountTextColor"),
        UnsupportedLegacyProperty("insertCardImageUri"),
        UnsupportedLegacyProperty("successImageUri"),
        UnsupportedLegacyProperty("failureImageUri"),
        UnsupportedLegacyProperty("showTransactionProcessingImage"),
        UnsupportedLegacyProperty("transactionProcessingImageUri"),
    )

    val properties: List<ConfigProperty> = listOf(
        color("backgroundColor", "Branding", "#FFFFFFFF"),
        color("primaryColor", "Branding", "#FF0B57D0"),
        color("secondaryColor", "Branding", "#FF5F6368"),
        color("textColor", "Branding", "#FF202124"),
        bool("showAmount", "Amount", "true", mandatory = true),
        bool("showCurrency", "Amount", "true", mandatory = true),
        bool("showAmountBeforeCardAccepted", "Amount", "true"),
        bool("showAmountAfterCardAccepted", "Amount", "true"),
        bool("showAmountAfterAuthorization", "Amount", "true"),
        number("amountTextSize", "Amount", "28", 12, 48),
        bool("showTransactionType", "Transaction", "true"),
        bool("showProcessorName", "Transaction", "false"),
        bool("showCardholderName", "Transaction", "false"),
        bool("showCardImage", "Card", "true"),
        bool("showCardScheme", "Card", "true"),
        bool("showMaskedCardNumber", "Card", "false"),
        bool("showInsertCardImage", "Card", "true"),
        bool("showInsertCardText", "Card", "true"),
        text("insertCardText", "Card", "Insert card"),
        text("tapCardText", "Card", "Tap card"),
        text("swipeCardText", "Card", "Swipe card"),
        bool("showCardAcceptedText", "Card", "true"),
        text("cardAcceptedText", "Card", "Card accepted"),
        bool("showRemoveCardText", "Card", "true"),
        text("removeCardText", "Card", "Remove card"),
        bool("showProcessingText", "Processing", "true"),
        text("processingText", "Processing", "Processing…"),
        bool("showProcessingAnimation", "Processing", "true"),
        bool("maskTransactionText", "Processing", "false"),
        text("maskedTransactionText", "Processing", "Processing payment"),
        bool("showCountdown", "Processing", "false"),
        number("countdownSeconds", "Processing", "60", 0, 180),
        bool("showCountdownAfterCardAccepted", "Processing", "false"),
        bool("showCancelButton", "Processing", "true"),
        bool("showResultScreen", "Result", "true", mandatory = true),
        text("successText", "Result", "Approved"),
        text("failureText", "Result", "Declined"),
        bool("showSuccessImage", "Result", "false"),
        bool("showFailureImage", "Result", "false"),
        bool("showResponseCode", "Result", "true", mandatory = true),
        bool("showTransactionReference", "Result", "true"),
        bool("autoReturnToCaller", "Result", "false"),
        bool("returnToCallerOnSuccess", "Result", "false"),
        bool("returnToCallerOnFailure", "Result", "false"),
        number("resultDisplayDurationSeconds", "Result", "3", 0, 120),
        bool("allowManualPay", "Policy", "false"),
    )

    fun defaults(): Map<String, String> = properties.associate { it.name to it.defaultValue }

    private fun bool(name: String, group: String, default: String, mandatory: Boolean = false) =
        ConfigProperty(name, PropertyType.BOOLEAN, group, default, "CONFIG_WRITE", mandatoryDisclosure = mandatory)

    private fun text(name: String, group: String, default: String) =
        ConfigProperty(name, PropertyType.TEXT, group, default, "CONFIG_WRITE")

    private fun color(name: String, group: String, default: String) =
        ConfigProperty(name, PropertyType.COLOR, group, default, "CONFIG_WRITE")

    private fun number(name: String, group: String, default: String, min: Int, max: Int) =
        ConfigProperty(name, PropertyType.NUMBER, group, default, "CONFIG_WRITE", min, max)
}

object ConfigurationPresets {
    val builtIn: Map<String, Map<String, String>> = mapOf(
        "Default Dotroid" to emptyMap(),
        "Minimal Payment" to mapOf(
            "showCardholderName" to "false",
            "showProcessorName" to "false",
            "showCardImage" to "false",
            "maskTransactionText" to "true",
        ),
        "Full Payment Information" to mapOf(
            "showAmount" to "true",
            "showCurrency" to "true",
            "showTransactionType" to "true",
            "showProcessorName" to "true",
            "showMaskedCardNumber" to "true",
            "showResponseCode" to "true",
            "showTransactionReference" to "true",
        ),
        "Dark Theme" to mapOf(
            "backgroundColor" to "#FF0B1220",
            "primaryColor" to "#FF3B82F6",
            "secondaryColor" to "#FF14B8A6",
            "textColor" to "#FFF8FAFC",
        ),
        "Light Theme" to mapOf(
            "backgroundColor" to "#FFF8FAFC",
            "primaryColor" to "#FF1D4ED8",
            "secondaryColor" to "#FF0F766E",
            "textColor" to "#FF0F172A",
        ),
        "Custom Merchant Branding" to mapOf(
            "primaryColor" to "#7C3AED",
            "secondaryColor" to "#F59E0B",
        ),
        "Countdown Enabled" to mapOf(
            "showCountdown" to "true",
            "countdownSeconds" to "45",
            "showCountdownAfterCardAccepted" to "true",
        ),
        "Processing Text Masked" to mapOf(
            "maskTransactionText" to "true",
            "maskedTransactionText" to "Please wait",
        ),
        "Auto Return" to mapOf(
            "autoReturnToCaller" to "true",
            "returnToCallerOnSuccess" to "true",
            "returnToCallerOnFailure" to "true",
            "resultDisplayDurationSeconds" to "2",
        ),
        "Card Image Enabled" to mapOf(
            "showCardImage" to "true",
            "showInsertCardImage" to "true",
        ),
        "Amount Visibility Test" to mapOf(
            "showAmountBeforeCardAccepted" to "true",
            "showAmountAfterCardAccepted" to "false",
            "showAmountAfterAuthorization" to "true",
        ),
        "Configuration Precedence Test" to mapOf(
            "processingText" to "Application processing",
        ),
    )
}

object ConfigurationValidator {
    private val colorPattern = Regex("""#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})""")
    private val allowedSchemes = setOf("content", "android.resource")

    fun validate(values: Map<String, String>): List<String> {
        val schema = ConfigurationCatalog.properties.associateBy { it.name }
        val problems = mutableListOf<String>()
        values.keys.filter { it !in schema }.forEach { problems += "Unknown key $it." }
        for (property in ConfigurationCatalog.properties) {
            val value = values[property.name] ?: continue
            when (property.type) {
                PropertyType.BOOLEAN -> if (value != "true" && value != "false") {
                    problems += "${property.name} must be true or false."
                }
                PropertyType.COLOR -> if (!colorPattern.matches(value)) {
                    problems += "${property.name} must be #RRGGBB or #AARRGGBB."
                }
                PropertyType.NUMBER -> {
                    val number = value.toIntOrNull()
                    if (number == null || (property.minNumber != null && number < property.minNumber) ||
                        (property.maxNumber != null && number > property.maxNumber)
                    ) {
                        problems += "${property.name} is outside ${property.minNumber}..${property.maxNumber}."
                    }
                }
                PropertyType.IMAGE_URI -> problems += uriProblems(property.name, value)
                PropertyType.TEXT, PropertyType.ENUM -> {
                    if (value.length > 80) problems += "${property.name} is longer than 80 characters."
                }
            }
        }
        if (values["showAmount"] == "false" || values["showCurrency"] == "false") {
            problems += "Mandatory amount and currency disclosure cannot be hidden."
        }
        if (values["showResultScreen"] == "false" || values["showResponseCode"] == "false") {
            problems += "Mandatory result status cannot be hidden."
        }
        val success = values["successText"].orEmpty().lowercase()
        val failure = values["failureText"].orEmpty().lowercase()
        if (failure.contains("approved") || success.contains("declined")) {
            problems += "Result text must not contradict the financial outcome."
        }
        return problems
    }

    private fun uriProblems(name: String, value: String): List<String> {
        if (value.isBlank()) return emptyList()
        val scheme = value.substringBefore(":", missingDelimiterValue = "")
        if (scheme !in allowedSchemes) {
            return listOf("$name must use a content or android.resource URI.")
        }
        return emptyList()
    }
}
