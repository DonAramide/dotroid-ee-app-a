package com.dotroid.ee.integrationlab.common

import android.content.Context

/** Operator choice for printing a receipt after a payment returns to the Pay app. */
object ReceiptPrintPreference {
    private const val PREFS = "pay_receipt"
    private const val KEY = "printReceiptAfterTransaction"

    fun enabled(context: Context): Boolean = runCatching {
        prefs(context).getBoolean(KEY, false)
    }.getOrDefault(false)

    fun setEnabled(context: Context, enabled: Boolean) {
        runCatching { prefs(context).edit().putBoolean(KEY, enabled).apply() }
    }

    private fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
