package com.dotroid.ee.integrationlab.testing

import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PackageObservation
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.PackageInspector

class FakePackageInspector(
    private val installed: Set<String> = emptySet(),
) : PackageInspector {
    override fun inspect(packageName: String): PackageObservation {
        return if (packageName in installed) {
            PackageObservation(packageName, installed = true, versionName = "test", versionCode = 1)
        } else {
            PackageObservation(packageName, installed = false)
        }
    }
}

object LabFixtures {
    val emptyTrust = LabTrustConfiguration()

    fun purchase() = TransactionDraft(
        requestId = "fixture-request",
        correlationId = "fixture-correlation",
        transactionType = "PURCHASE",
        amountMinor = 500000,
        currency = "NGN",
        merchantId = "lab-merchant",
        terminalId = "lab-terminal",
        primaryProcessor = null,
        secondaryProcessor = null,
        routingPolicy = "SAFE_ONLY",
        timeoutSeconds = 60,
        originalReference = null,
        clientReference = "fixture",
        description = "synthetic fixture",
    )
}
