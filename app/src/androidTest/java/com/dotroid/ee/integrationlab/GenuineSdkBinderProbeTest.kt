package com.dotroid.ee.integrationlab

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotroid.ee.integrationlab.diagnostics.MemoryDiagnosticSink
import com.dotroid.ee.integrationlab.ipc.LabIntegrationGateway
import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.model.SdkArtifacts
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.AndroidPackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class GenuineSdkBinderProbeTest {
    @Test
    fun sdkArtifactsArePresent() {
        assertTrue(SdkArtifacts.PRESENT)
        assertTrue(SdkArtifacts.STATUS.contains("0.5.12-r8r2-lab"))
    }

    @Test
    fun connectAndExercisePublicPlanes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val trust = LabTrustConfiguration(
            setOf("da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"),
        )
        val gateway = LabIntegrationGateway(
            context = context,
            inspector = AndroidPackageInspector(context),
            resolver = ServiceResolver(context),
            trustProvider = { trust },
            diagnostics = MemoryDiagnosticSink(),
        )
        gateway.connect()
        val snap = gateway.connection.value
        android.util.Log.i(
            "EE_E2E",
            "connect state=${snap.state} entry=${snap.entryConnected} payment=${snap.paymentConnected} " +
                "config=${snap.configurationConnected} auth=${snap.callerAuthorization} detail=${snap.detail}",
        )
        assertTrue(
            "App B must be installed for Binder probe",
            snap.state != ConnectionState.NOT_INSTALLED,
        )
        assertTrue(snap.certificateTrusted)
        assertTrue(snap.sdkStatus.contains("0.5.12-r8r2-lab"))

        val paymentInfo = PublicContractCatalog.all.first {
            it.interfaceName == "IPaymentService" && it.methodName == "getServiceInfo"
        }
        val infoResult = gateway.invoke(paymentInfo, emptyMap())
        android.util.Log.i("EE_E2E", "getServiceInfo category=${infoResult.category} code=${infoResult.errorCode} msg=${infoResult.message}")

        val schemaMethod = PublicContractCatalog.all.first {
            it.interfaceName == "IConfigurationService" && it.methodName == "getConfigurationSchema"
        }
        val schemaResult = gateway.invoke(schemaMethod, emptyMap())
        android.util.Log.i("EE_E2E", "getConfigurationSchema category=${schemaResult.category} code=${schemaResult.errorCode} msg=${schemaResult.message}")

        val discover = PublicContractCatalog.all.first {
            it.interfaceName == "IEEManager" && it.methodName == "discoverAdapters"
        }
        val adapters = gateway.invoke(discover, emptyMap())
        android.util.Log.i("EE_E2E", "discoverAdapters category=${adapters.category} code=${adapters.errorCode} msg=${adapters.message}")

        val requestId = "e2e-${UUID.randomUUID()}"
        val submit = gateway.submit(
            TransactionDraft(
                requestId = requestId,
                correlationId = "corr-${UUID.randomUUID()}",
                transactionType = "PURCHASE",
                amountMinor = 500_000L,
                currency = "NGN",
                merchantId = "M1",
                terminalId = "T1",
                primaryProcessor = null,
                secondaryProcessor = null,
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = null,
                clientReference = "app-a-e2e",
                description = "lab synthetic",
            ),
        )
        android.util.Log.i(
            "EE_E2E",
            "submit category=${submit.category} code=${submit.errorCode} msg=${submit.message} auth=${submit.authoritative}",
        )

        val settings = gateway.launchProductUi("SETTINGS")
        android.util.Log.i("EE_E2E", "SETTINGS launched=${settings.launched} msg=${settings.message}")

        val updates = gateway.launchProductUi("UPDATES")
        android.util.Log.i("EE_E2E", "UPDATES launched=${updates.launched} msg=${updates.message}")

        gateway.disconnect()
        assertEquals(AppBIdentity.PACKAGE, snap.packageName)
    }
}
