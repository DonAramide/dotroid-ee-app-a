package com.dotroid.ee.integrationlab

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.dotroid.ee.integrationlab.diagnostics.MemoryDiagnosticSink
import com.dotroid.ee.integrationlab.ipc.LabIntegrationGateway
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.IpcDiagnostic
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.AndroidPackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.PaymentClientConfig
import com.dotroid.ee.payment.client.toPayIntent
import com.dotroid.ee.payment.client.toProductUiIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.UUID

/**
 * R2 final E2E qualification against the installed App B (0.5.1-e32-lab) on real hardware.
 * Each test logs sanitized `EE_R2` lines. Launch-token values are never logged.
 */
@RunWith(AndroidJUnit4::class)
class R2QualificationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val appBPin = "da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"

    private fun log(line: String) = Log.i(TAG, line)

    private fun fld(message: String, key: String): String =
        Regex("""(?:^|\s)$key=(\S+)""").find(message)?.groupValues?.get(1).orEmpty()

    private fun gateway() = LabIntegrationGateway(
        context = context,
        inspector = AndroidPackageInspector(context),
        resolver = ServiceResolver(context),
        trustProvider = { LabTrustConfiguration(setOf(appBPin)) },
        diagnostics = MemoryDiagnosticSink(),
    )

    private fun method(iface: String, name: String) =
        PublicContractCatalog.all.first { it.interfaceName == iface && it.methodName == name }

    private suspend fun LabIntegrationGateway.call(iface: String, name: String, fields: Map<String, String> = emptyMap()): InvocationResult {
        val r = runCatching { invoke(method(iface, name), fields) }.getOrElse {
            InvocationResult(false, "FAIL", it.javaClass.simpleName, it.message ?: "", 0)
        }
        log("$iface.$name category=${r.category} code=${r.errorCode} msg=${r.message}")
        return r
    }

    private fun draft(
        requestId: String = "r2-${UUID.randomUUID()}",
        amountMinor: Long = 500_000L,
        merchantId: String = "M1",
        terminalId: String = "T1",
        processor: String? = "MOCK_PROCESSOR",
        description: String? = "R2 lab synthetic",
    ) = TransactionDraft(
        requestId = requestId,
        correlationId = "corr-${UUID.randomUUID()}",
        transactionType = "PURCHASE",
        amountMinor = amountMinor,
        currency = "NGN",
        merchantId = merchantId,
        terminalId = terminalId,
        primaryProcessor = processor,
        secondaryProcessor = null,
        routingPolicy = "SAFE_ONLY",
        timeoutSeconds = 60,
        originalReference = null,
        clientReference = "app-a-r2",
        description = description,
    )

    private suspend fun awaitTerminal(gw: LabIntegrationGateway, requestId: String, timeoutMs: Long = 20_000L): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        var status = ""
        while (System.currentTimeMillis() < deadline) {
            status = fld(gw.queryStatus(requestId).message, "status")
            if (status in TERMINAL) return status
            delay(500)
        }
        return status
    }

    @Test
    fun t01_threePlaneBinder() = runBlocking {
        val gw = gateway()
        gw.connect()
        val s = gw.connection.value
        log("connect state=${s.state} entry=${s.entryConnected} payment=${s.paymentConnected} config=${s.configurationConnected} auth=${s.callerAuthorization} trusted=${s.certificateTrusted}")
        assertTrue(s.entryConnected && s.paymentConnected && s.configurationConnected)
        gw.call("IPaymentService", "getServiceInfo")
        gw.call("IPaymentService", "getProtocolVersion")
        gw.call("IPaymentService", "negotiateProtocol")
        val caps = gw.call("IPaymentService", "getCapabilities")
        assertEquals("true", fld(caps.message, "paymentsDisabled"))
        assertEquals("false", fld(caps.message, "productionQualified"))
        gw.call("IEEManager", "getServiceInfo")
        gw.call("IEEManager", "getSupportedIpcCapabilities")
        gw.call("IEEManager", "getServiceHealth")
        gw.disconnect()
    }

    @Test
    fun t02_configurationPlane() = runBlocking {
        val gw = gateway()
        gw.connect()
        val schema = gw.call("IConfigurationService", "getConfigurationSchema")
        assertEquals("PASS", schema.category)
        gw.call("IConfigurationService", "getEffectiveConfiguration", mapOf("scope" to "ADMIN_DEFAULTS"))
        gw.call("IConfigurationService", "validateConfiguration")
        val apply = gw.call("IConfigurationService", "applyConfiguration")
        val reset = gw.call("IConfigurationService", "resetConfiguration", mapOf("scope" to "ADMIN_DEFAULTS", "reason" to "R2 reset probe"))
        log("CONFIG_WRITE not granted: applyApplied=${fld(apply.message, "applied")} resetApplied=${fld(reset.message, "applied")}")
        assertFalse(fld(apply.message, "applied") == "true")
        assertFalse(fld(reset.message, "applied") == "true")
        gw.disconnect()
    }

    @Test
    fun t03_syntheticPurchaseLifecycle() = runBlocking {
        val gw = gateway()
        gw.connect()
        val events = Collections.synchronizedList(mutableListOf<IpcDiagnostic>())
        val collector = CoroutineScope(Dispatchers.IO)
        collector.launch { gw.diagnosticsFlow.collect { if (it.interfaceName == "IPaymentCallback") events += it } }

        val d = draft()
        val submit = gw.submit(d)
        log("submit requestId=${d.requestId} category=${submit.category} code=${submit.errorCode} msg=${submit.message}")
        assertEquals("ACCEPTED", fld(submit.message, "resultCode"))
        val status = awaitTerminal(gw, d.requestId)
        delay(1_000)
        log("terminal status=$status events=${events.size} sequence=${events.map { "${it.callbackSequence}:${it.errorCode}" }}")
        log("R2_REQUEST_ID=${d.requestId}")
        assertTrue(status in TERMINAL)

        val dup = gw.submit(d)
        log("duplicate msg=${dup.message}")
        assertEquals("DUPLICATE", fld(dup.message, "resultCode"))

        val conflict = gw.submit(d.copy(amountMinor = 600_000L))
        log("conflicting-duplicate msg=${conflict.message} code=${conflict.errorCode}")

        val replay = gw.replay(0, 50)
        log("replay from 0 msg=${replay.message}")
        val replayEnd = gw.call("IPaymentService", "replayEvents", mapOf("requestId" to d.requestId, "afterSequenceExclusive" to "1000"))
        log("replay past end msg=${replayEnd.message}")

        val cancel = gw.cancel(d.requestId)
        log("cancel-after-terminal category=${cancel.category} code=${cancel.errorCode} msg=${cancel.message}")
        collector.cancel()
        gw.disconnect()
    }

    @Test
    fun t04_payLaunchAndTokenReplay() = runBlocking {
        val device = UiDevice.getInstance(instrumentation)
        val client = PaymentClient(context.applicationContext, PaymentClientConfig(
            expectedPackage = "com.dotroid.ee",
            expectedCertSha256Pins = setOf(appBPin),
            clientInstanceId = "app-a-r2-${UUID.randomUUID()}",
        ))
        assertTrue(client.connect())
        val requestId = "r2-pay-${UUID.randomUUID()}"
        val delivered = Collections.synchronizedList(mutableListOf<String>())
        val listenerId = "r2-listener-${UUID.randomUUID()}"
        val reg = client.registerListener(listenerId, null) { e ->
            if (e.requestId == requestId) delivered += "${e.eventSequence}:${e.eventType}:${e.status}"
        }
        log("registerListener success=${reg.success} code=${reg.errorCode}")
        val submitted = client.submit(
            PaymentTransactionRequest(
                requestId = requestId,
                correlationId = "corr-${UUID.randomUUID()}",
                transactionReference = requestId,
                transactionType = "PURCHASE",
                amountMinor = 500_000L,
                currency = "NGN",
                primaryProcessor = "MOCK_PROCESSOR",
                secondaryProcessor = null,
                fallbackPolicy = "SAFE_ONLY",
                timeoutMs = 60_000L,
                merchantId = "M1",
                terminalId = "T1",
            ),
        ) { }
        log("pay submit resultCode=${submitted.resultCode} launchRequired=${submitted.launchRequired} descriptorTokenPresent=${submitted.launchDescriptor?.launchToken?.isNotBlank() == true}")
        delay(3_000)
        val replayed = client.replayEvents(requestId, 0L).events.map { "${it.eventSequence}:${it.eventType}:${it.status}" }
        log("listener delivered=$delivered replay=$replayed match=${delivered.toList() == replayed}")
        log("status=${client.getStatus(requestId).status}")
        client.unregisterListener(listenerId)
        val descriptor = client.createLaunchDescriptor(requestId)
        log("createLaunchDescriptor tokenPresent=${descriptor.launchToken.isNotBlank()} expiresInMs=${descriptor.expiresAtEpochMs - System.currentTimeMillis()}")
        val intent = descriptor.toPayIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        context.startActivity(intent)
        device.wait(Until.hasObject(By.pkg("com.dotroid.ee").depth(0)), 5_000)
        delay(1_500)
        val firstDenied = device.hasObject(By.textContains("one-shot payment token"))
        val firstText = device.findObjects(By.pkg("com.dotroid.ee")).mapNotNull { it.text }.filter { it.isNotBlank() }.take(6)
        log("PAY first launch pkg=${device.currentPackageName} denied=$firstDenied visible=${firstText.map { it.take(60) }}")
        device.pressBack()
        delay(1_000)

        context.startActivity(intent)
        device.wait(Until.hasObject(By.pkg("com.dotroid.ee").depth(0)), 5_000)
        delay(1_500)
        val replayDenied = device.hasObject(By.textContains("one-shot payment token"))
        log("PAY token replay denied=$replayDenied")
        device.pressBack()

        val tampered = descriptor.copy(launchToken = UUID.randomUUID().toString())
        context.startActivity(tampered.toPayIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        device.wait(Until.hasObject(By.pkg("com.dotroid.ee").depth(0)), 5_000)
        delay(1_500)
        log("PAY forged token denied=${device.hasObject(By.textContains("one-shot payment token"))}")
        device.pressBack()

        val settings = client.createProductUiLaunchDescriptor("SETTINGS")
        val settingsIntent = settings.toProductUiIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(settingsIntent)
        val settingsShown = device.wait(Until.hasObject(By.res("com.dotroid.ee", "sectionTerminal")), 5_000) == true
        log("SETTINGS first launch shown=$settingsShown")
        device.pressBack()
        delay(1_000)
        context.startActivity(settingsIntent)
        val settingsReplayShown = device.wait(Until.hasObject(By.res("com.dotroid.ee", "sectionTerminal")), 4_000) == true
        log("SETTINGS token replay shown=$settingsReplayShown")
        if (settingsReplayShown) device.pressBack()

        val updates = client.createProductUiLaunchDescriptor("UPDATES")
        context.startActivity(updates.toProductUiIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        device.wait(Until.hasObject(By.pkg("com.dotroid.ee").depth(0)), 5_000)
        delay(1_500)
        val updatesText = device.findObjects(By.pkg("com.dotroid.ee")).mapNotNull { it.text }.filter { it.isNotBlank() }
        log("UPDATES launch pkg=${device.currentPackageName} denied=${updatesText.any { it.contains("denied") }} lines=${updatesText.size} mentionsPayRequest=${updatesText.any { it.contains(requestId.take(12)) }}")
        device.pressBack()
        client.disconnect()
        assertFalse(replayDenied.not())
        assertFalse(settingsReplayShown)
    }

    @Test
    fun t05_scopeAndSafetyRejections() = runBlocking {
        val gw = gateway()
        gw.connect()
        val cases = listOf(
            "foreign-merchant" to draft(merchantId = "M9"),
            "foreign-terminal" to draft(terminalId = "T9"),
            "live-processor" to draft(processor = "NIBSS"),
            "zero-amount" to draft(amountMinor = 0L),
        )
        for ((label, d) in cases) {
            val r = gw.submit(d)
            val status = if (fld(r.message, "resultCode") == "ACCEPTED") awaitTerminal(gw, d.requestId, 8_000L) else ""
            log("reject-case $label msg=${r.message} code=${r.errorCode} status=$status")
        }
        gw.disconnect()
    }

    @Test
    fun t06_recoveryAfterProcessDeath() = runBlocking {
        val requestId = args.getString("requestId").orEmpty()
        assertTrue("pass -e requestId", requestId.isNotBlank())
        val gw = gateway()
        gw.connect()
        log("post-death connect state=${gw.connection.value.state} instance=${gw.connection.value.serviceInstanceId}")
        val status = gw.queryStatus(requestId)
        log("post-death status requestId=$requestId msg=${status.message}")
        val replay = gw.call("IPaymentService", "replayEvents", mapOf("requestId" to requestId, "afterSequenceExclusive" to "0"))
        val dup = gw.submit(draft(requestId = requestId))
        log("post-death duplicate msg=${dup.message}")
        assertTrue(fld(status.message, "status") in TERMINAL)
        assertTrue(replay.category == "PASS")
        gw.disconnect()
    }

    @Test
    fun t07_adapterAndEntrySession() = runBlocking {
        val detect = args.getString("detect") == "true"
        val gw = gateway()
        gw.connect()
        val disc = gw.call("IEEManager", "discoverAdapters")
        val adapterId = args.getString("adapterId") ?: "topwise-mp45p-lab"
        if (adapterId.isNotBlank()) gw.call("IEEManager", "getAdapterInfo", mapOf("adapterId" to adapterId))
        val tech = mapOf("technologies" to (args.getString("technologies") ?: "CONTACT"), "timeoutMs" to "60000")
        val open = gw.call("IEEManager", "openEntrySession", tech)
        if (open.category == "PASS") {
            gw.call("IEntrySession", "getSupportedEntryTechnologies")
            gw.call("IEntrySession", "readNonFinancialStatus")
            if (detect) {
                gw.call("IEntrySession", "startDetection", tech)
                log("DETECTION_WINDOW_OPEN present LAB test card now")
                delay(args.getString("detectWaitMs")?.toLongOrNull() ?: 20_000L)
                gw.call("IEntrySession", "readNonFinancialStatus")
                gw.call("IEntrySession", "cancelDetection")
            }
            gw.call("IEntrySession", "requestSafeCleanup")
            gw.call("IEntrySession", "releaseSession")
        }
        gw.disconnect()
    }

    @Test
    fun t08_untrustedCallerRejected() = runBlocking {
        log("role=${BuildConfig.CLIENT_ROLE} package=${context.packageName}")
        val gw = gateway()
        gw.connect()
        val s = gw.connection.value
        log("untrusted connect state=${s.state} entry=${s.entryConnected} payment=${s.paymentConnected} config=${s.configurationConnected} auth=${s.callerAuthorization}")
        val submit = gw.submit(draft())
        log("untrusted submit category=${submit.category} code=${submit.errorCode} msg=${submit.message}")
        val settings = gw.launchProductUi("SETTINGS")
        log("untrusted SETTINGS launched=${settings.launched}")
        val foreign = args.getString("foreignRequestId")
        if (!foreign.isNullOrBlank()) {
            val st = gw.queryStatus(foreign)
            log("untrusted read foreign request category=${st.category} msg=${st.message}")
        }
        gw.disconnect()
        assertFalse(fld(submit.message, "resultCode") == "ACCEPTED")
        assertFalse(settings.launched)
    }

    private companion object {
        const val TAG = "EE_R2"
        val TERMINAL = setOf("APPROVED", "DECLINED", "FAILED", "CANCELLED", "REVERSED", "UNKNOWN_OUTCOME")
    }
}
