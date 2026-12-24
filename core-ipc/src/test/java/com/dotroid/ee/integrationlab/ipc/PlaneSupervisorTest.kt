package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.payment.client.PaymentBindTimeoutException
import com.dotroid.ee.payment.client.PaymentProtocolException
import com.dotroid.ee.payment.client.PaymentServiceIdentityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaneSupervisorTest {
    private val io = namedDispatcher("plane-io")
    private val scope = CoroutineScope(SupervisorJob() + io)

    private fun supervisor(isMain: () -> Boolean = { false }, windowMs: Long = 300L) = PlaneSupervisor(
        scope = scope,
        ioDispatcher = io,
        isMainThread = isMain,
        pollMs = 10L,
        reconnectWindowMs = windowMs,
        slowPollMs = 20L,
        initialBackoffMs = 10L,
        maxBackoffMs = 40L,
    )

    @After
    fun tearDown() {
        scope.cancel()
        io.close()
    }

    @Test
    fun configurationConnectedDoesNotStopPaymentConnect() = runBlocking {
        val sup = supervisor()
        val configuration = FakeLink(Plane.CONFIGURATION).also(sup::register)
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        sup.connect(listOf(Plane.CONFIGURATION))
        assertTrue(sup.isConnected(Plane.CONFIGURATION))
        assertEquals(0, payment.connectCalls.get())

        val failures = sup.connect(listOf(Plane.PAYMENT))
        assertTrue(failures.isEmpty())
        assertEquals(1, payment.connectCalls.get())
        assertEquals(1, configuration.connectCalls.get())
        assertEquals(PlaneLinkState.CONNECTED, sup.states.value[Plane.PAYMENT])
    }

    @Test
    fun connectedPlanesAreNotRebound() = runBlocking {
        val sup = supervisor()
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        sup.connect(listOf(Plane.PAYMENT))
        sup.connect(listOf(Plane.PAYMENT))
        assertEquals(1, payment.connectCalls.get())
    }

    @Test
    fun bindingRunsOffTheCallingMainThread() {
        lateinit var main: Thread
        val sup = supervisor(isMain = { Thread.currentThread() === main })
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        main = Thread({ runBlocking { sup.connect(listOf(Plane.PAYMENT)) } }, "fake-main")
        main.start()
        main.join(5_000)
        assertEquals(1, payment.connectThreads.size)
        assertTrue(payment.connectThreads.single().startsWith("plane-io"))
        assertTrue(sup.isConnected(Plane.PAYMENT))
    }

    @Test
    fun bindingRefusesToRunOnMainThread() = runBlocking {
        val sup = PlaneSupervisor(scope, kotlinx.coroutines.Dispatchers.Unconfined, isMainThread = { true })
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        try {
            sup.connect(listOf(Plane.PAYMENT))
            org.junit.Assert.fail("expected main-thread guard")
        } catch (_: IllegalStateException) {
        }
        assertEquals(0, payment.connectCalls.get())
    }

    @Test
    fun sdkReconnectMovesThroughReconnectingToConnected() = runBlocking {
        val sup = supervisor()
        val payment = FakeLink(Plane.PAYMENT, selfReconnecting = true).also(sup::register)
        sup.connect(listOf(Plane.PAYMENT))
        assertEquals(PlaneLinkState.CONNECTED, sup.states.value[Plane.PAYMENT])

        payment.die()
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.PAYMENT])
        delay(50)
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.PAYMENT])
        // The SDK owns the rebind for self-reconnecting planes; the supervisor only observes it.
        assertEquals(1, payment.connectCalls.get())

        payment.connected = true
        sup.states.awaitLink(Plane.PAYMENT, PlaneLinkState.CONNECTED)
        assertEquals(1, payment.connectCalls.get())
    }

    @Test
    fun reconnectWindowExpiryReportsDisconnectedThenRecovers() = runBlocking {
        val sup = supervisor(windowMs = 60L)
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        sup.connect(listOf(Plane.PAYMENT))
        payment.die()
        sup.states.awaitLink(Plane.PAYMENT, PlaneLinkState.DISCONNECTED)
        payment.connected = true
        sup.states.awaitLink(Plane.PAYMENT, PlaneLinkState.CONNECTED)
    }

    @Test
    fun entryPlaneIsRebuiltBySupervisorWithBackoff() = runBlocking {
        val sup = supervisor()
        val entry = FakeLink(Plane.ENTRY, selfReconnecting = false).also(sup::register)
        sup.connect(listOf(Plane.ENTRY))
        var attempts = 0
        entry.onConnect = { ++attempts >= 3 }
        entry.die()
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.ENTRY])
        sup.states.awaitLink(Plane.ENTRY, PlaneLinkState.CONNECTED)
        assertEquals(3, attempts)
    }

    @Test
    fun lossOfOnePlaneLeavesOthersConnected() = runBlocking {
        val sup = supervisor()
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        FakeLink(Plane.CONFIGURATION).also(sup::register)
        sup.connect(listOf(Plane.PAYMENT, Plane.CONFIGURATION))
        payment.die()
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.PAYMENT])
        assertEquals(PlaneLinkState.CONNECTED, sup.states.value[Plane.CONFIGURATION])
    }

    @Test
    fun noReconnectAfterExplicitDisconnect() = runBlocking {
        val sup = supervisor()
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        sup.connect(listOf(Plane.PAYMENT))
        sup.disconnectAll()
        payment.die()
        delay(50)
        assertEquals(PlaneLinkState.DISCONNECTED, sup.states.value[Plane.PAYMENT])
    }

    @Test
    fun connectFailuresAreTyped() = runBlocking {
        val sup = supervisor()
        val payment = FakeLink(Plane.PAYMENT).also(sup::register)
        val configuration = FakeLink(Plane.CONFIGURATION).also(sup::register)
        val entry = FakeLink(Plane.ENTRY).also(sup::register)
        payment.onConnect = { throw PaymentBindTimeoutException() }
        configuration.onConnect = { throw PaymentServiceIdentityException() }
        entry.onConnect = { throw PaymentProtocolException("UNSUPPORTED_PROTOCOL") }
        val failures = sup.connect(Plane.entries)
        assertTrue(failures[Plane.PAYMENT] is GatewayError.BindTimeout)
        assertTrue(failures[Plane.CONFIGURATION] is GatewayError.ServiceIdentityMismatch)
        assertTrue(failures[Plane.ENTRY] is GatewayError.ProtocolMismatch)
        assertTrue(sup.lastError(Plane.PAYMENT) is GatewayError.BindTimeout)
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.PAYMENT])
    }

    @Test
    fun initialConnectFailureIsRetriedWithBackoffWithoutAFinancialCall() = runBlocking {
        val sup = supervisor()
        val entry = FakeLink(Plane.ENTRY, selfReconnecting = false).also(sup::register)
        var attempts = 0
        entry.onConnect = { ++attempts >= 3 }
        val failures = sup.connect(listOf(Plane.ENTRY))
        assertTrue(failures.containsKey(Plane.ENTRY))
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.ENTRY])
        sup.states.awaitLink(Plane.ENTRY, PlaneLinkState.CONNECTED)
        assertTrue(attempts >= 3)
        assertTrue(entry.connectCalls.get() >= 3)
    }

    @Test
    fun acknowledgeLivePlanesClearsAStaleReconnectingState() = runBlocking {
        val sup = supervisor()
        val entry = FakeLink(Plane.ENTRY, selfReconnecting = false).also(sup::register)
        sup.connect(listOf(Plane.ENTRY))
        entry.die()
        assertEquals(PlaneLinkState.RECONNECTING, sup.states.value[Plane.ENTRY])
        entry.connected = true
        entry.alive = true
        sup.acknowledgeLivePlanes()
        assertEquals(PlaneLinkState.CONNECTED, sup.states.value[Plane.ENTRY])
    }

    @Test
    fun unregisteredPlaneReportsNotConnected() = runBlocking {
        val failures = supervisor().connect(listOf(Plane.PAYMENT))
        assertTrue(failures[Plane.PAYMENT] is GatewayError.PlaneNotConnected)
    }
}
