package com.dotroid.ee.integrationlab

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotroid.ee.payment.ConfigDocument
import com.dotroid.ee.payment.IPaymentService
import com.dotroid.ee.payment.PaymentContract
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.ConfigurationClient
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.PaymentClientConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Phase 8C.7 negative control. Runs from a package that is not in App B's caller trust and is signed
 * with a dedicated LAB negative-control key, while App B's LAB synthetic window is open, so a rejection
 * cannot be explained by PAYMENTS_DISABLED alone. Logs `EE_8C_NC` lines.
 */
@RunWith(AndroidJUnit4::class)
class Phase8cNegativeControlTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val appBPin = "da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"
    private fun log(line: String) = Log.i(TAG, line)

    private fun client() = PaymentClient(
        context.applicationContext,
        PaymentClientConfig(expectedPackage = "com.dotroid.ee", expectedCertSha256Pins = setOf(appBPin)),
    ).also { assertTrue(it.connect()) }

    private fun eligible(scenario: String? = null) = PaymentTransactionRequest(
        requestId = "nc-${UUID.randomUUID()}",
        correlationId = "corr-${UUID.randomUUID()}",
        transactionReference = "nc-ref",
        transactionType = "PURCHASE",
        amountMinor = 500_000L,
        currency = "NGN",
        primaryProcessor = "MOCK_PROCESSOR",
        merchantId = "M1",
        terminalId = "T1",
        extensionsJson = scenario?.let { """{"labScenario":"$it"}""" },
    )

    @Test
    fun n01_identityAndWindow() {
        val c = client()
        val info = c.getServiceInfo()
        val caps = c.getCapabilities()
        log("n01 package=${context.packageName} role=${BuildConfig.CLIENT_ROLE} service=${info.serviceVersion} paymentsDisabled=${caps.paymentsDisabled} mockAvailable=${caps.processors.any { it.processorId == "MOCK_PROCESSOR" && it.available }}")
        c.disconnect()
    }

    @Test
    fun n02_eligibleSubmitRejectedAsUnauthorized() {
        val c = client()
        val plain = c.submit(eligible())
        val withCb = c.submit(eligible()) { }
        val scenario = c.submit(eligible("APPROVED"))
        log("n02 plain=${plain.resultCode}/${plain.error?.code}/${plain.error?.message} callback=${withCb.resultCode}/${withCb.error?.code} scenario=${scenario.resultCode}/${scenario.error?.code}/${scenario.error?.message}")
        listOf(plain, withCb, scenario).forEach {
            assertEquals("REJECTED", it.resultCode)
            assertEquals(2001, it.error?.code)
            assertTrue(it.launchDescriptor == null || it.launchDescriptor!!.launchToken.isBlank())
        }
        // Untrusted callers are refused before any lookup, so even their own rejected requestId is not resolvable.
        assertEquals(2001, c.getStatus(plain.requestId).error?.code)
        c.disconnect()
    }

    @Test
    fun n03_foreignRequestNotReadable() {
        val foreign = args.getString("foreignRequestId").orEmpty()
        assertTrue("pass -e foreignRequestId", foreign.isNotBlank())
        val c = client()
        val st = c.getStatus(foreign)
        val cancel = c.cancel(foreign, "nc cancel foreign")
        val rp = c.replayEvents(foreign, 0L)
        val reg = c.registerListener("nc-l-${UUID.randomUUID()}", foreign) { }
        val launch = c.createLaunchDescriptor(foreign)
        log("n03 foreign=$foreign status=${st.status}/${st.error?.code} cancel=${cancel.success}/${cancel.errorCode} replayEvents=${rp.events.size}/${rp.error?.code} listener=${reg.success}/${reg.errorCode} launchTokenPresent=${launch.launchToken.isNotBlank()}")
        assertTrue(st.status.isBlank())
        assertFalse(cancel.success)
        assertTrue(rp.events.isEmpty())
        assertFalse(reg.success)
        assertTrue(launch.launchToken.isBlank())
        c.disconnect()
    }

    @Test
    fun n04_globalListenerReceivesNothing() {
        val waitMs = args.getString("waitMs")?.toLongOrNull() ?: 15_000L
        val c = client()
        val got = Collections.synchronizedList(mutableListOf<String>())
        val reg = c.registerListener("nc-global-${UUID.randomUUID()}", null) { e -> got += "${e.requestId}:${e.eventSequence}" }
        log("n04 register global success=${reg.success} code=${reg.errorCode} msg=${reg.errorMessage} waitingMs=$waitMs")
        Thread.sleep(waitMs)
        log("n04 events received by negative control=${got.size}")
        assertTrue(got.isEmpty())
        c.disconnect()
    }

    @Test
    fun n05_configurationPlaneRejected() {
        val cfg = ConfigurationClient(
            context.applicationContext,
            PaymentClientConfig(expectedPackage = "com.dotroid.ee", expectedCertSha256Pins = setOf(appBPin)),
        )
        val connected = runCatching { cfg.connect() }.getOrDefault(false)
        val schema = runCatching { cfg.getSchema() }
        val effective = runCatching { cfg.getEffective("ADMIN_DEFAULTS") }
        val doc = ConfigDocument(scope = "ADMIN_DEFAULTS", documentId = "nc-${UUID.randomUUID()}", expectedConfigurationVersion = 0L, payloadJson = """{"allowManualPay":true}""")
        val validate = runCatching { cfg.validate(doc) }
        val apply = runCatching { cfg.apply(doc) }
        val reset = runCatching { cfg.resetConfiguration("ADMIN_DEFAULTS", "nc reset", 0L) }
        log("n05 connected=$connected schema=${schema.getOrNull()?.take(120)} schemaErr=${schema.exceptionOrNull()?.javaClass?.simpleName} effective=${effective.getOrNull()?.take(120)} validate=${validate.getOrNull()?.valid}/${validate.getOrNull()?.errorsJson?.take(80)} apply=${apply.getOrNull()?.applied}/${apply.getOrNull()?.error?.code} reset=${reset.getOrNull()?.applied}/${reset.getOrNull()?.error?.code}")
        assertFalse(apply.getOrNull()?.applied == true)
        assertFalse(reset.getOrNull()?.applied == true)
        assertFalse(effective.getOrNull().orEmpty().contains("allowManualPay"))
        assertTrue(schema.getOrNull().orEmpty().contains("\"errorCode\":2001"))
        assertTrue(effective.getOrNull().orEmpty().contains("\"errorCode\":2001"))
        cfg.disconnect()
    }

    @Test
    fun n06_productUiAndRawBinder() {
        val c = client()
        val settings = c.createProductUiLaunchDescriptor("SETTINGS")
        val updates = c.createProductUiLaunchDescriptor("UPDATES")
        log("n06 settingsTokenPresent=${settings.launchToken.isNotBlank()} updatesTokenPresent=${updates.launchToken.isNotBlank()}")
        assertTrue(settings.launchToken.isBlank() && updates.launchToken.isBlank())
        c.disconnect()

        // The raw service handle (identical to one forwarded by a trusted app) confers no authority:
        // App B resolves Binder.getCallingUid() on every transaction.
        val latch = CountDownLatch(1)
        var svc: IPaymentService? = null
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) { svc = IPaymentService.Stub.asInterface(service); latch.countDown() }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        context.bindService(Intent(PaymentContract.ACTION_BIND_PAYMENT_SERVICE).setPackage("com.dotroid.ee"), conn, Context.BIND_AUTO_CREATE)
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        val raw = svc!!.submitTransaction(eligible(), null)
        log("n06 raw-binder submit=${raw.resultCode}/${raw.error?.code} binderClass=${svc!!.asBinder().javaClass.simpleName}")
        assertEquals(2001, raw.error?.code)
        context.unbindService(conn)
    }

    private companion object {
        const val TAG = "EE_8C_NC"
    }
}
