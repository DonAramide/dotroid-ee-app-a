package com.dotroid.ee.integrationlab.model

import java.math.BigDecimal

class AmountException(message: String) : IllegalArgumentException(message)

object Money {
    fun parseDisplayAmount(raw: String): BigDecimal {
        val text = raw.trim().replace(",", "")
        if (text.isEmpty()) throw AmountException("Amount is required.")
        if (!text.matches(Regex("""\d+(\.\d+)?"""))) {
            throw AmountException("Enter a decimal amount using digits only.")
        }
        return BigDecimal(text)
    }

    fun exponentOf(currencyCode: String): Int = when (currencyCode.trim().uppercase()) {
        "JPY", "XOF", "XAF", "KRW" -> 0
        "NGN", "USD", "GBP", "EUR", "GHS", "KES", "ZAR" -> 2
        else -> throw AmountException("Currency $currencyCode is not in the LAB catalogue.")
    }

    fun toMinorUnits(displayAmount: BigDecimal, currencyCode: String): Long {
        if (displayAmount.signum() < 0) throw AmountException("Amount must not be negative.")
        val scaled = displayAmount.movePointRight(exponentOf(currencyCode))
        if (scaled.stripTrailingZeros().scale() > 0) {
            throw AmountException("Amount has more decimal places than $currencyCode allows.")
        }
        return try {
            scaled.longValueExact()
        } catch (overflow: ArithmeticException) {
            throw AmountException("Amount overflows minor units.")
        }
    }

    fun minorUnitsFor(type: String, displayAmount: BigDecimal, currencyCode: String): Long {
        if (type == "BALANCE_INQUIRY") {
            if (displayAmount.compareTo(BigDecimal.ZERO) != 0) {
                throw AmountException("BALANCE_INQUIRY must use amountMinor = 0.")
            }
            return 0L
        }
        if (type == "TRANSACTION_STATUS" && displayAmount.compareTo(BigDecimal.ZERO) != 0) {
            throw AmountException("TRANSACTION_STATUS must not carry a new financial amount.")
        }
        val minor = toMinorUnits(displayAmount, currencyCode)
        if (type != "TRANSACTION_STATUS" && type != "BALANCE_INQUIRY" && minor == 0L) {
            throw AmountException("Amount must be greater than zero for $type.")
        }
        return minor
    }

    /** Display text for a stored minor-unit amount, for example 500000 NGN -> 5000.00 NGN. */
    fun formatMinor(amountMinor: Long, currencyCode: String): String {
        val digits = exponentOf(currencyCode)
        val major = BigDecimal.valueOf(amountMinor).movePointLeft(digits).setScale(digits).toPlainString()
        return "$major ${currencyCode.trim().uppercase()}"
    }
}
