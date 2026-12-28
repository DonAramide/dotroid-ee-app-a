package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.FilePendingRequestStore
import com.dotroid.ee.integrationlab.model.InMemoryPendingRequestStore
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.PendingRequestStore
import com.dotroid.ee.integrationlab.model.RequestPhase
import com.dotroid.ee.integrationlab.model.StatusVerdict
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.payment.client.PaymentClientException
import com.dotroid.ee.payment.client.PaymentNotConnectedException
import android.os.DeadObjectException
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PaymentFlowTest {
    @get:Rule val tmp = TemporaryFolder()

    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }

    /** Cold start as the app performs it: EE discovery (empty unless the port says otherwise) before anything else. */
    private fun flow(port: FakePaymentPort, store: PendingRequestStore = InMemoryPendingRequestStore()) =
        PaymentFlow(DurableRequestCoordinator(store, ids), port, Dispatchers.Unconfined)
            .also { runBlocking { it.discover() } }

    private fun draft(amount: Long = 100L): (String, String) -> TransactionDraft = { requestId, correlationId ->
        TransactionDraft(
            requestId = requestId,
            correlationId = correlationId,
            transactionType = "PURCHASE",
            amountMinor = amount,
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

    /** Builds the InvocationResult the gateway produces for a submit-call exception. */
    private fun thrownBySubmit(error: Throwable): InvocationResult {
        val (disposition, typed) = SdkErrorMapper.mapSubmitFailure("ignored", error)
        return InvocationResult(false, "TEST", typed.code, typed.code, 0, error = typed, submitDisposition = disposition)
    }

    @Test
    fun sameRequestIdAfterBinderFailureLostResponseAndDeadObject() = runBlocking {
        for (failure in listOf(
            PaymentClientException("remote_submit_failed", cause = RemoteException()),
            DeadObjectException(),
            RuntimeException("response lost"),
        )) {
            val port = FakePaymentPort().apply { submitOutcome = { thrownBySubmit(failure) } }
            val flow = flow(port)
            val requestId = flow.coordinator.current().requestId
            val sent = flow.submit(draft()) as FlowSubmitResult.Sent
            assertEquals(SubmitDisposition.OUTCOME_UNKNOWN, sent.disposition)
            assertEquals(requestId, flow.coordinator.current().requestId)
            assertFalse(flow.rotate())
            assertEquals(requestId, flow.coordinator.current().requestId)
            val retry = flow.submit(draft())
            assertTrue(retry is FlowSubmitResult.Blocked)
            assertEquals(1, port.submitCount)
            assertEquals(listOf(requestId), port.submittedRequestIds.toList())
        }
    }

    @Test
    fun clientTimeoutKeepsSameRequestIdAndBlocks() = runBlocking {
        val port = FakePaymentPort().apply { hangSubmit = CompletableDeferred() }
        val flow = flow(port)
        val requestId = flow.coordinator.current().requestId
        val timedOut = withTimeoutOrNull(100) { flow.submit(draft()) }
        assertNull(timedOut)
        assertEquals(requestId, flow.coordinator.current().requestId)
        assertEquals(RequestPhase.SUBMITTING, flow.coordinator.current().phase)
        assertFalse(flow.rotate())
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        assertEquals(1, port.submitCount)
    }

    @Test
    fun notConnectedBeforeSendAllowsRetryWithSameRequestId() = runBlocking {
        val port = FakePaymentPort().apply { submitOutcome = { thrownBySubmit(PaymentNotConnectedException()) } }
        val flow = flow(port)
        val requestId = flow.coordinator.current().requestId
        val first = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.NOT_SENT, first.disposition)
        port.submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.ACCEPTED) }
        flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(listOf(requestId, requestId), port.submittedRequestIds.toList())
    }

    @Test
    fun restartPerformsStatusInquiryBeforeAnyNewDecision() = runBlocking {
        val file = File(tmp.root, "pay_pending_request.properties")
        val hanging = FakePaymentPort().apply { hangSubmit = CompletableDeferred() }
        val before = flow(hanging, FilePendingRequestStore(file))
        val requestId = before.coordinator.current().requestId
        withTimeoutOrNull(100) { before.submit(draft()) }

        val port = FakePaymentPort().apply { statusOutcome = { FakePaymentPort.statusResult("APPROVED", "CONFIRMED_PROCESSED") } }
        val after = flow(port, FilePendingRequestStore(file))
        assertEquals(requestId, after.coordinator.current().requestId)
        val blocked = after.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.STATUS_INQUIRY_REQUIRED, blocked.reason)
        assertEquals(0, port.submitCount)

        val recovered = after.recover()!!
        assertEquals(StatusVerdict.TERMINAL, recovered.verdict)
        assertEquals(requestId, recovered.requestId)
        assertTrue(after.rotate())
        assertNotEquals(requestId, after.coordinator.current().requestId)
        after.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(listOf("status", "submit"), port.calls.toList())
    }

    @Test
    fun unknownOutcomeBlocksNewSubmission() = runBlocking {
        val port = FakePaymentPort().apply {
            statusOutcome = { FakePaymentPort.statusResult("UNKNOWN_OUTCOME", "UNKNOWN", enquiry = true) }
        }
        val flow = flow(port)
        flow.submit(draft())
        assertEquals(StatusVerdict.UNKNOWN, flow.inquire().verdict)
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        assertTrue(flow.submit(draft(amount = 999L)) is FlowSubmitResult.Blocked)
        assertFalse(flow.rotate())
        assertEquals(1, port.submitCount)
    }

    @Test
    fun continueAfterRejectedEngineeringTestStartsANewPurchase() = runBlocking {
        val port = FakePaymentPort().apply {
            submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.REJECTED_BY_SERVICE) }
        }
        val flow = flow(port)
        val engineering: (String, String) -> TransactionDraft = { requestId, correlationId ->
            TransactionDraft(
                requestId = requestId,
                correlationId = correlationId,
                transactionType = "ENGINEERING_TEST",
                amountMinor = 2200,
                currency = "NGN",
                merchantId = "",
                terminalId = "",
                primaryProcessor = null,
                secondaryProcessor = null,
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = null,
                clientReference = "engineering-test",
                description = "ENGINEERING TEST NGN 22.00",
            )
        }
        val rejected = flow.submitEngineering(engineering) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.REJECTED_BY_SERVICE, rejected.disposition)
        assertEquals(RequestPhase.CONFIRMED_NOT_SUBMITTED, flow.coordinator.current().phase)
        val rejectedId = rejected.record.requestId

        port.submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.ACCEPTED) }
        val purchase = flow.submit(draft(amount = 1800)) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.ACCEPTED, purchase.disposition)
        assertNotEquals(rejectedId, purchase.record.requestId)
        assertEquals(2, port.submitCount)
    }

    @Test
    fun identicalRetryAfterConfirmedRejectionKeepsTheSameRequestId() = runBlocking {
        val port = FakePaymentPort().apply {
            submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.REJECTED_BY_SERVICE) }
        }
        val flow = flow(port)
        val requestId = flow.coordinator.current().requestId
        flow.submit(draft()) as FlowSubmitResult.Sent
        port.submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.ACCEPTED) }
        val retry = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.ACCEPTED, retry.disposition)
        assertEquals(requestId, retry.record.requestId)
        assertEquals(listOf(requestId, requestId), port.submittedRequestIds.toList())
    }

    @Test
    fun missingDispositionIsTreatedAsUnknown() = runBlocking {
        val port = FakePaymentPort().apply {
            submitOutcome = { InvocationResult(false, "FAIL", "X", "no disposition", 0) }
        }
        val flow = flow(port)
        val sent = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.OUTCOME_UNKNOWN, sent.disposition)
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
    }

    @Test
    fun notFoundAfterPossibleSubmitStaysUnresolved() = runBlocking {
        val port = FakePaymentPort().apply {
            submitOutcome = { thrownBySubmit(DeadObjectException()) }
            statusOutcome = { FakePaymentPort.notFound }
        }
        val flow = flow(port)
        val requestId = flow.coordinator.current().requestId
        flow.submit(draft())
        val inquiry = flow.inquire()
        assertEquals(StatusVerdict.NOT_FOUND, inquiry.verdict)
        assertEquals(RequestPhase.UNRESOLVED, inquiry.record.phase)
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        assertFalse(flow.rotate())
        assertEquals(requestId, flow.coordinator.current().requestId)
        assertEquals(1, port.submitCount)
    }

    @Test
    fun reconnectionQueriesStatusButNeverResubmits() = runBlocking {
        val port = FakePaymentPort().apply {
            submitOutcome = { thrownBySubmit(DeadObjectException()) }
            statusOutcome = { FakePaymentPort.notFound }
        }
        val flow = flow(port)
        flow.submit(draft())
        repeat(3) { flow.onReconnected() }
        assertEquals(1, port.submitCount)
        assertEquals(3, port.statusCount)
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        assertEquals(1, port.submitCount)
    }

    @Test
    fun reconnectionWithNothingInFlightMakesNoCalls() = runBlocking {
        val port = FakePaymentPort()
        val flow = flow(port)
        assertNull(flow.onReconnected())
        assertTrue(port.calls.isEmpty())
    }

    @Test
    fun reconnectAfterSupervisorRestoresPlaneTriggersInquiryOnly() = runBlocking {
        val io = namedDispatcher("plane-io")
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + io)
        try {
            val sup = PlaneSupervisor(scope, io, { false }, 10L, 300L, 20L, 10L, 40L)
            val link = FakeLink(com.dotroid.ee.integrationlab.model.Plane.PAYMENT).also(sup::register)
            sup.connect(listOf(com.dotroid.ee.integrationlab.model.Plane.PAYMENT))
            val port = FakePaymentPort()
            val flow = flow(port)
            flow.submit(draft())
            link.die()
            link.connected = true
            sup.states.awaitLink(
                com.dotroid.ee.integrationlab.model.Plane.PAYMENT,
                com.dotroid.ee.integrationlab.model.PlaneLinkState.CONNECTED,
            )
            flow.onReconnected()
            assertEquals(listOf("submit", "status"), port.calls.toList())
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            io.close()
        }
    }
}
