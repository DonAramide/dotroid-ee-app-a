package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.PaymentStatusObservation
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class FakeLink(
    override val plane: Plane,
    override val selfReconnecting: Boolean = true,
) : PlaneLink {
    @Volatile var connected = false
    /** False simulates a binder that still looks connected but whose host process is gone. */
    @Volatile var alive = true
    @Volatile var onConnect: () -> Boolean = { true }
    val connectCalls = AtomicInteger()
    val disconnectCalls = AtomicInteger()
    val connectThreads = CopyOnWriteArrayList<String>()
    private val lossListeners = CopyOnWriteArrayList<() -> Unit>()

    override fun isConnected() = connected

    override fun isAlive() = connected && alive

    override fun connect(): Boolean {
        connectCalls.incrementAndGet()
        connectThreads += Thread.currentThread().name
        val ok = onConnect()
        connected = ok
        return ok
    }

    override fun disconnect() {
        disconnectCalls.incrementAndGet()
        connected = false
    }

    override fun onLoss(listener: () -> Unit) {
        lossListeners += listener
    }

    /** Simulates Binder death / service disconnect as reported by the SDK. */
    fun die() {
        connected = false
        lossListeners.forEach { it() }
    }
}

class FakeLinkFactory(private val selfReconnecting: (Plane) -> Boolean = { it != Plane.ENTRY }) : PlaneLinkFactory {
    val links = linkedMapOf<Plane, FakeLink>()
    val created = AtomicInteger()
    var configure: (FakeLink) -> Unit = {}

    override fun create(plane: Plane, approvedCertificateSha256: Set<String>): PlaneLink =
        FakeLink(plane, selfReconnecting(plane)).also {
            created.incrementAndGet()
            configure(it)
            links[plane] = it
        }
}

fun namedDispatcher(name: String): ExecutorCoroutineDispatcher =
    Executors.newSingleThreadExecutor { r -> Thread(r, name).apply { isDaemon = true } }.asCoroutineDispatcher()

suspend fun StateFlow<Map<Plane, PlaneLinkState>>.awaitLink(plane: Plane, state: PlaneLinkState, timeoutMs: Long = 3_000L) {
    withTimeout(timeoutMs) { first { it[plane] == state } }
}

/** Scripted payment plane: records every call so tests can prove what was (not) sent. */
class FakePaymentPort : PaymentPort {
    val calls = CopyOnWriteArrayList<String>()
    val submittedRequestIds = CopyOnWriteArrayList<String>()
    var submitOutcome: (TransactionDraft) -> InvocationResult = { submitResult(SubmitDisposition.ACCEPTED) }
    var statusOutcome: (String) -> InvocationResult = { statusResult("PROCESSING", "SUBMITTED") }
    var hangSubmit: CompletableDeferred<Unit>? = null
    /** Discovery is read-only and tracked apart from [calls] so submit/status ordering stays provable. */
    var discoveryOutcome: () -> EeDiscoveryOutcome = { EeDiscoveryOutcome.Complete(emptyList(), 1L, "svc-1") }
    val discoveryCount = AtomicInteger()
    val statusRequestIds = CopyOnWriteArrayList<String>()

    val submitCount get() = calls.count { it == "submit" }
    val statusCount get() = calls.count { it == "status" }

    override suspend fun discoverUnresolved(): EeDiscoveryOutcome {
        discoveryCount.incrementAndGet()
        return discoveryOutcome()
    }

    override suspend fun submit(draft: TransactionDraft): InvocationResult {
        calls += "submit"
        submittedRequestIds += draft.requestId
        hangSubmit?.await()
        return submitOutcome(draft)
    }

    override suspend fun queryStatus(requestId: String): InvocationResult {
        calls += "status"
        statusRequestIds += requestId
        return statusOutcome(requestId)
    }

    companion object {
        fun submitResult(disposition: SubmitDisposition) = InvocationResult(
            authoritative = disposition != SubmitDisposition.OUTCOME_UNKNOWN,
            category = "TEST",
            errorCode = disposition.name,
            message = disposition.name,
            durationMs = 0,
            submitDisposition = disposition,
        )

        fun statusResult(status: String, certainty: String, enquiry: Boolean = false, error: Int? = null) = InvocationResult(
            authoritative = true,
            category = "TEST",
            errorCode = status,
            message = status,
            durationMs = 0,
            paymentStatus = PaymentStatusObservation(status, certainty, enquiry, error),
        )

        val notFound = statusResult("", "NOT_SUBMITTED", error = 2006)
    }
}
