package com.dotroid.ee.integrationlab.ipc

import android.content.ContextWrapper
import com.dotroid.ee.integrationlab.diagnostics.MemoryDiagnosticSink
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PackageObservation
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.PackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import com.dotroid.ee.payment.client.PaymentBindTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LabIntegrationGatewayPlaneTest {
    private val pin = "da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"
    private val io = namedDispatcher("plane-io")
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val factory = FakeLinkFactory()
    private var inspections = 0
    private val inspector = object : PackageInspector {
        override fun inspect(packageName: String): PackageObservation {
            inspections++
            return PackageObservation(packageName, installed = true, certificateSha256 = listOf(pin))
        }
    }

    private fun gateway(
        trust: LabTrustConfiguration = LabTrustConfiguration(setOf(pin)),
        isMain: () -> Boolean = { false },
    ): LabIntegrationGateway {
        val context = ContextWrapper(null)
        return LabIntegrationGateway(
            context = context,
            inspector = inspector,
            resolver = ServiceResolver(context),
            trustProvider = { trust },
            diagnostics = MemoryDiagnosticSink(),
            linkFactory = factory,
            ioDispatcher = io,
            planeSupervisor = PlaneSupervisor(scope, io, isMain, 10L, 300L, 20L, 10L, 40L),
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        io.close()
    }

    @Test
    fun configurationUpDoesNotCauseFalseEarlyReturnForPayment() = runBlocking {
        val gw = gateway()
        gw.ensurePlanes(setOf(Plane.CONFIGURATION))
        assertEquals(setOf(Plane.CONFIGURATION), factory.links.keys)
        assertTrue(factory.links.getValue(Plane.CONFIGURATION).connected)

        gw.ensurePlanes(setOf(Plane.PAYMENT))
        val payment = factory.links.getValue(Plane.PAYMENT)
        assertEquals(1, payment.connectCalls.get())
        assertTrue(payment.connected)
        assertEquals(1, factory.links.getValue(Plane.CONFIGURATION).connectCalls.get())
        assertFalse("entry plane must not be bound for a payment operation", Plane.ENTRY in factory.links)
    }

    @Test
    fun entryConnectedButPaymentDownStillConnectsPayment() = runBlocking {
        val gw = gateway()
        gw.ensurePlanes(setOf(Plane.ENTRY))
        gw.ensurePlanes(setOf(Plane.PAYMENT))
        assertEquals(1, factory.links.getValue(Plane.PAYMENT).connectCalls.get())
    }

    @Test
    fun paymentBindFailureIsTypedAndOthersStayUp() = runBlocking {
        val gw = gateway()
        gw.ensurePlanes(setOf(Plane.CONFIGURATION))
        factory.configure = { if (it.plane == Plane.PAYMENT) it.onConnect = { throw PaymentBindTimeoutException() } }
        try {
            gw.ensurePlanes(setOf(Plane.PAYMENT))
            fail("expected BindTimeout")
        } catch (error: GatewayError.BindTimeout) {
            assertEquals(Plane.PAYMENT, error.plane)
        }
        assertTrue(factory.links.getValue(Plane.CONFIGURATION).connected)
        assertTrue(gw.connection.value.configurationConnected)
        assertFalse(gw.connection.value.paymentConnected)
    }

    @Test
    fun submitWithPaymentPlaneDownIsTypedNotSentAfterRealConnectAttempt() = runBlocking {
        val gw = gateway()
        gw.ensurePlanes(setOf(Plane.CONFIGURATION))
        factory.configure = { if (it.plane == Plane.PAYMENT) it.onConnect = { false } }
        val result = gw.submit(draft("req-a1"))
        assertEquals(SubmitDisposition.NOT_SENT, result.submitDisposition)
        assertTrue(result.error is GatewayError.PlaneNotConnected)
        assertEquals("PLANE_NOT_CONNECTED", result.errorCode)
        // D2: a failed bind starts the same bounded reconnect watch; submit still stays NOT_SENT.
        assertTrue(factory.links.getValue(Plane.PAYMENT).connectCalls.get() >= 1)
    }

    @Test
    fun invokeUsesOnlyTheOperationsPlane() = runBlocking {
        val gw = gateway()
        val schema = PublicContractCatalog.all.first {
            it.interfaceName == "IConfigurationService" && it.methodName == "getConfigurationSchema"
        }
        gw.invoke(schema, emptyMap())
        assertEquals(setOf(Plane.CONFIGURATION), factory.links.keys)
    }

    @Test
    fun bindingNeverRunsOnTheMainThread() {
        lateinit var main: Thread
        val gw = gateway(isMain = { Thread.currentThread() === main })
        main = Thread({ runBlocking { gw.ensurePlanes(setOf(Plane.PAYMENT)) } }, "fake-main")
        main.start()
        main.join(5_000)
        val threads = factory.links.getValue(Plane.PAYMENT).connectThreads.toList()
        assertEquals(1, threads.size)
        assertTrue(threads.single().startsWith("plane-io"))
        assertTrue(factory.links.getValue(Plane.PAYMENT).connected)
    }

    @Test
    fun untrustedServiceIsRejectedBeforeAnyBind() = runBlocking {
        val gw = gateway(trust = LabTrustConfiguration(setOf("00".repeat(32))))
        try {
            gw.ensurePlanes(setOf(Plane.PAYMENT))
            fail("expected identity mismatch")
        } catch (error: GatewayError.ServiceIdentityMismatch) {
            assertEquals(ConnectionState.CERTIFICATE_MISMATCH, gw.connection.value.state)
        }
        assertTrue(factory.links.isEmpty())
    }

    @Test
    fun planeLossIsPublishedAsReconnectingThenConnected() = runBlocking {
        val gw = gateway()
        gw.connect()
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
        val payment = factory.links.getValue(Plane.PAYMENT)
        payment.die()
        withTimeout(3_000) { gw.connection.first { it.link(Plane.PAYMENT) == PlaneLinkState.RECONNECTING } }
        assertEquals(PlaneLinkState.CONNECTED, gw.connection.value.link(Plane.CONFIGURATION))
        payment.connected = true
        val restored = withTimeout(3_000) { gw.connection.first { it.link(Plane.PAYMENT) == PlaneLinkState.CONNECTED } }
        assertTrue(restored.paymentConnected)
    }

    @Test
    fun reconnectWithDeadBinderFallsBackToAFullBind() = runBlocking {
        val gw = gateway()
        gw.connect()
        assertEquals(3, factory.created.get())
        val stalePayment = factory.links.getValue(Plane.PAYMENT)
        // The EE process was reclaimed: the SDK still reports connected but nothing answers.
        stalePayment.alive = false
        gw.reconnect()
        assertEquals("every plane is rebuilt", 6, factory.created.get())
        assertTrue(stalePayment.disconnectCalls.get() >= 1)
        val fresh = factory.links.getValue(Plane.PAYMENT)
        assertTrue(fresh !== stalePayment && fresh.connected)
        assertEquals(2, inspections)
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
    }

    @Test
    fun reconnectClearsStaleReconnectingDetailWhenPlanesAreAlive() = runBlocking {
        val gw = gateway()
        gw.connect()
        val entry = factory.links.getValue(Plane.ENTRY)
        // Hold the entry plane down so the supervisor stays RECONNECTING; otherwise FakeLink
        // reconnects immediately and the published state never lingers on RECONNECTING.
        entry.onConnect = { false }
        entry.die()
        withTimeout(3_000) { gw.connection.first { it.link(Plane.ENTRY) == PlaneLinkState.RECONNECTING } }
        entry.onConnect = { true }
        entry.connected = true
        entry.alive = true
        gw.reconnect()
        assertEquals(PlaneLinkState.CONNECTED, gw.connection.value.link(Plane.ENTRY))
        assertFalse(gw.connection.value.detail.startsWith("Reconnecting"))
        assertTrue(gw.connection.value.detail.contains("all planes answered") || gw.connection.value.entryConnected)
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
    }

    @Test
    fun initialEntryConnectIsRetriedAndDoesNotSubmitAPayment() = runBlocking {
        var attempts = 0
        factory.configure = {
            if (it.plane == Plane.ENTRY) it.onConnect = { ++attempts >= 3 }
        }
        val gw = gateway()
        gw.connect()
        withTimeout(3_000) { gw.connection.first { it.entryConnected } }
        assertTrue(attempts >= 3)
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
        assertTrue(factory.links.getValue(Plane.PAYMENT).connected)
    }

    @Test
    fun reconnectWithLiveBindersRebindsNothing() = runBlocking {
        val gw = gateway()
        gw.connect()
        gw.reconnect()
        assertEquals(3, factory.created.get())
        assertEquals(1, factory.links.getValue(Plane.PAYMENT).connectCalls.get())
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
    }

    @Test
    fun reconnectAfterEveryPlaneWasDroppedBindsFromScratch() = runBlocking {
        val gw = gateway()
        gw.reconnect()
        assertEquals(3, factory.created.get())
        assertEquals(ConnectionState.CONNECTED, gw.connection.value.state)
    }

    @Test
    fun submitRefusesANonUuidCorrelationIdBeforeAnyBind() = runBlocking {
        val gw = gateway()
        val result = gw.submit(draft("req-c1").copy(correlationId = "not-a-uuid"))
        assertEquals(SubmitDisposition.NOT_SENT, result.submitDisposition)
        assertEquals("INVALID_ARGUMENT", result.errorCode)
        assertTrue(factory.links.isEmpty())
    }

    private fun draft(requestId: String) = TransactionDraft(
        requestId = requestId,
        correlationId = "3f0c2a1e-8b7d-4c6e-9a5f-1d2e3f4a5b6c",
        transactionType = "PURCHASE",
        amountMinor = 100L,
        currency = "NGN",
        merchantId = "M1",
        terminalId = "T1",
        primaryProcessor = null,
        secondaryProcessor = null,
        routingPolicy = "SAFE_ONLY",
        timeoutSeconds = 60,
        originalReference = null,
        clientReference = "app-a",
        description = null,
    )
}
