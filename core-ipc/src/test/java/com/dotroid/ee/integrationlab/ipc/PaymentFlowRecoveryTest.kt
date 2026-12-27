package com.dotroid.ee.integrationlab.ipc

import android.os.DeadObjectException
import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.DiscoveryFailure
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.EeUnresolvedTransaction
import com.dotroid.ee.integrationlab.model.FilePendingRequestStore
import com.dotroid.ee.integrationlab.model.InMemoryPendingRequestStore
import com.dotroid.ee.integrationlab.model.InMemoryReleasedObligationStore
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LedgerGate
import com.dotroid.ee.integrationlab.model.OperatorAuthorization
import com.dotroid.ee.integrationlab.model.OperatorAuthorizer
import com.dotroid.ee.integrationlab.model.PendingRequestStore
import com.dotroid.ee.integrationlab.model.ReconciliationEvidence
import com.dotroid.ee.integrationlab.model.ReconciliationRecordVerifier
import com.dotroid.ee.integrationlab.model.ReleaseDecision
import com.dotroid.ee.integrationlab.model.ReleaseRejection
import com.dotroid.ee.integrationlab.model.RequestPhase
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.model.UnresolvedObligationLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** WS5-F1: cold-start / lost-state discovery, multiple obligations, fail-closed and status-first recovery. */
class PaymentFlowRecoveryTest {
    @get:Rule val tmp = TemporaryFolder()

    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }
    private val operator = OperatorAuthorization("op-1", "SUPERVISOR", "proof")
    private val allowAll = OperatorAuthorizer { _, _ -> true }

    /** Cold start exactly as the app does it: no discovery has run yet. */
    private fun coldStart(
        port: FakePaymentPort,
        store: PendingRequestStore = InMemoryPendingRequestStore(),
        ledger: UnresolvedObligationLedger = UnresolvedObligationLedger(),
    ) = PaymentFlow(DurableRequestCoordinator(store, ids), port, Dispatchers.Unconfined, ledger)

    private fun draft(): (String, String) -> TransactionDraft = { requestId, correlationId ->
        TransactionDraft(
            requestId = requestId,
            correlationId = correlationId,
            transactionType = "PURCHASE",
            amountMinor = 500L,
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

    private fun unresolved(requestId: String, merchant: String = "M1", terminal: String = "T1") = EeUnresolvedTransaction(
        requestId = requestId,
        transactionId = "tx-$requestId",
        status = "UNKNOWN_OUTCOME",
        submissionCertainty = "UNKNOWN",
        reasonCodes = listOf("UNKNOWN_OUTCOME", "ENQUIRY_REQUIRED"),
        transactionType = "PURCHASE",
        amountMinor = 500L,
        currency = "NGN",
        merchantId = merchant,
        terminalId = terminal,
        contextBound = true,
        createdEpochMs = 1L,
        updatedEpochMs = 2L,
    )

    private fun eeHolds(vararg items: EeUnresolvedTransaction): () -> EeDiscoveryOutcome =
        { EeDiscoveryOutcome.Complete(items.toList(), System.currentTimeMillis(), "svc-1") }

    private val approved = FakePaymentPort.statusResult("APPROVED", "CONFIRMED_PROCESSED")
    private val stillUnknown = FakePaymentPort.statusResult("UNKNOWN_OUTCOME", "UNKNOWN", enquiry = true)

    private fun thrownBySubmit(error: Throwable): InvocationResult {
        val (disposition, typed) = SdkErrorMapper.mapSubmitFailure("ignored", error)
        return InvocationResult(false, "TEST", typed.code, typed.code, 0, error = typed, submitDisposition = disposition)
    }

    @Test
    fun coldStartSubmitRunsDiscoveryBeforeAnythingElse() = runBlocking {
        val port = FakePaymentPort()
        val flow = coldStart(port)
        assertTrue(flow.coordinator.isAwaitingDiscovery())
        val sent = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(1, port.discoveryCount.get())
        assertEquals(listOf(sent.record.requestId), port.submittedRequestIds.toList())
        assertNotEquals(DurableRequestCoordinator.AWAITING_DISCOVERY_ID, sent.record.requestId)
    }

    @Test
    fun engineeringTestMintsAfterDiscoveryWithoutClearingUnresolvedObligations() = runBlocking {
        val port = FakePaymentPort().apply {
            discoveryOutcome = eeHolds(unresolved("old-a"))
            statusOutcome = { stillUnknown }
            submitOutcome = { draft ->
                assertEquals("ENGINEERING_TEST", draft.transactionType)
                assertEquals(2200L, draft.amountMinor)
                FakePaymentPort.submitResult(SubmitDisposition.ACCEPTED)
            }
        }
        val flow = coldStart(port)
        val blockedPurchase = flow.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, blockedPurchase.reason)
        assertEquals(0, port.submitCount)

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
        val sent = flow.submitEngineering(engineering) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.ACCEPTED, sent.disposition)
        assertEquals(1, port.submitCount)
        assertNotEquals(DurableRequestCoordinator.AWAITING_DISCOVERY_ID, sent.record.requestId)
        assertEquals(listOf("old-a"), flow.ledger.blocking().map { it.transaction.requestId })
        val stillBlocked = flow.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, stillBlocked.reason)
        assertEquals(1, port.submitCount)
    }

    @Test
    fun freshInstallWhileEeHoldsUnresolvedBlocksUntilEachIsRecovered() = runBlocking {
        val port = FakePaymentPort().apply {
            discoveryOutcome = eeHolds(unresolved("old-a"), unresolved("old-b"))
            statusOutcome = { stillUnknown }
        }
        val flow = coldStart(port)
        val blocked = flow.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, blocked.reason)
        assertEquals(listOf("old-a", "old-b"), blocked.unresolvedRequestIds)
        assertEquals(0, counter)
        assertEquals(0, port.submitCount)
        assertFalse(flow.rotate())

        // Status-first recovery of every obligation; still unknown ⇒ still blocked, nothing minted.
        flow.recover()
        assertEquals(listOf("old-a", "old-b"), port.statusRequestIds.toList())
        assertTrue(flow.ledger.gate() is LedgerGate.Blocked)
        assertEquals(0, counter)

        // One resolves, the other does not: still blocked on the remaining one.
        port.statusOutcome = { if (it == "old-a") approved else stillUnknown }
        val report = flow.refreshObligations()
        assertEquals(listOf("old-b"), (report.gate as LedgerGate.Blocked).requestIds)
        assertEquals(0, counter)

        port.statusOutcome = { approved }
        flow.recover()
        assertEquals(LedgerGate.Clear, flow.ledger.gate())
        val sent = flow.submit(draft()) as FlowSubmitResult.Sent
        assertFalse(sent.record.requestId in setOf("old-a", "old-b"))
        assertEquals(listOf(sent.record.requestId), port.submittedRequestIds.toList())
    }

    @Test
    fun eeUnavailableFailsClosedAndMintsNothing() = runBlocking {
        for (failure in DiscoveryFailure.values()) {
            counter = 0
            val port = FakePaymentPort().apply { discoveryOutcome = { EeDiscoveryOutcome.Failed(failure, "x") } }
            val flow = coldStart(port)
            val blocked = flow.submit(draft()) as FlowSubmitResult.Blocked
            assertEquals("$failure", BlockReason.EE_DISCOVERY_FAILED, blocked.reason)
            assertNull(flow.recover())
            assertNull(flow.onReconnected())
            assertFalse(flow.rotate())
            assertEquals("$failure", 0, counter)
            assertTrue(port.calls.isEmpty())
            assertTrue(flow.coordinator.isAwaitingDiscovery())
        }
    }

    @Test
    fun eeComingBackAfterFailureUnblocks() = runBlocking {
        val port = FakePaymentPort().apply { discoveryOutcome = { EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, "down") } }
        val flow = coldStart(port)
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        port.discoveryOutcome = eeHolds()
        flow.recover()
        flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(1, port.submitCount)
    }

    @Test
    fun failedDiscoveryAfterSuccessStillBlocksOnRetry() = runBlocking {
        val port = FakePaymentPort().apply { discoveryOutcome = eeHolds(unresolved("a")); statusOutcome = { stillUnknown } }
        val flow = coldStart(port)
        flow.recover()
        port.discoveryOutcome = { EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, "down") }
        port.statusOutcome = { approved }
        val report = flow.refreshObligations()
        // "a" resolved by status, but discovery itself failed: still fail closed.
        assertEquals(BlockReason.EE_DISCOVERY_FAILED, (report.gate as LedgerGate.Blocked).reason)
        assertEquals(0, counter)
    }

    @Test
    fun deletedLocalFileRediscoversTheLostRequestAndNeverResubmits() = runBlocking {
        val file = File(tmp.root, "nobackup/pay_pending_request.properties")
        val firstPort = FakePaymentPort().apply { submitOutcome = { thrownBySubmit(DeadObjectException()) } }
        val first = coldStart(firstPort, FilePendingRequestStore(file))
        val lost = (first.submit(draft()) as FlowSubmitResult.Sent).record.requestId
        assertEquals(RequestPhase.UNRESOLVED, first.coordinator.current().phase)
        assertTrue(file.delete())

        val port = FakePaymentPort().apply { discoveryOutcome = eeHolds(unresolved(lost)); statusOutcome = { stillUnknown } }
        val after = coldStart(port, FilePendingRequestStore(file))
        val minted = counter
        val blocked = after.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, blocked.reason)
        assertEquals(listOf(lost), blocked.unresolvedRequestIds)
        assertEquals(minted, counter)

        port.statusOutcome = { approved }
        after.recover()
        assertEquals(listOf(lost), port.statusRequestIds.toList())
        assertEquals(0, port.submitCount)
        val sent = after.submit(draft()) as FlowSubmitResult.Sent
        assertNotEquals(lost, sent.record.requestId)
        assertEquals(listOf("status", "submit"), port.calls.toList())
    }

    @Test
    fun unreadableFileIsReleasedOnlyAfterAuthorisedCleanDiscovery() = runBlocking {
        val file = File(tmp.root, "pay_pending_request.properties")
        file.writeText("\\u00zz broken")
        val port = FakePaymentPort().apply { discoveryOutcome = eeHolds(unresolved("lost")); statusOutcome = { stillUnknown } }
        val flow = coldStart(port, FilePendingRequestStore(file))
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, (flow.submit(draft()) as FlowSubmitResult.Blocked).reason)

        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED),
            flow.releaseUnreadableRecord(operator, "RECON-1", OperatorAuthorizer.DENY_ALL),
        )
        // EE still lists the lost request as unresolved: no evidence of clearance.
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_NOT_TERMINAL),
            flow.releaseUnreadableRecord(operator, "RECON-1", allowAll),
        )
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.BARE_REFERENCE),
            run {
                port.statusOutcome = { approved }
                flow.releaseUnreadableRecord(operator, " ", allowAll)
            },
        )
        assertTrue(flow.coordinator.isRecordUnreadable())
        assertTrue(flow.releaseUnreadableRecord(operator, "RECON-1", allowAll) is ReleaseDecision.Released)
        assertFalse(flow.coordinator.isRecordUnreadable())
        flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(1, port.submitCount)
    }

    @Test
    fun unreadableFileWithFailedDiscoveryCannotBeReleased() = runBlocking {
        val file = File(tmp.root, "pay_pending_request.properties")
        file.writeText("\\u00zz broken")
        val port = FakePaymentPort().apply { discoveryOutcome = { EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, "down") } }
        val flow = coldStart(port, FilePendingRequestStore(file))
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_NOT_TERMINAL),
            flow.releaseUnreadableRecord(operator, "RECON-1", allowAll),
        )
        assertTrue(flow.coordinator.isRecordUnreadable())
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
    }

    @Test
    fun reconnectIsStatusFirstForEveryObligationAndNeverResubmits() = runBlocking {
        val port = FakePaymentPort().apply {
            discoveryOutcome = eeHolds(unresolved("a"), unresolved("b", merchant = "M2", terminal = "T7"))
            statusOutcome = { stillUnknown }
        }
        val flow = coldStart(port)
        repeat(2) { flow.onReconnected() }
        assertEquals(listOf("a", "b", "a", "b"), port.statusRequestIds.toList())
        assertEquals(0, port.submitCount)
        assertEquals(2, port.discoveryCount.get())
        assertTrue(flow.submit(draft()) is FlowSubmitResult.Blocked)
        assertEquals(0, port.submitCount)
    }

    @Test
    fun operatorReleaseNeedsAuthorisationAndBoundEvidence() = runBlocking {
        val item = unresolved("a")
        val port = FakePaymentPort().apply { discoveryOutcome = eeHolds(item); statusOutcome = { stillUnknown } }
        val flow = coldStart(port, ledger = UnresolvedObligationLedger(InMemoryReleasedObligationStore()))
        flow.recover()
        val evidence = ReconciliationEvidence.AuthoritativeReconciliationRecord(
            reference = "RECON-9",
            requestId = "a",
            transactionId = item.transactionId,
            amountMinor = 500L,
            currency = "NGN",
            merchantId = "M1",
            terminalId = "T1",
            finalOutcome = "DECLINED",
            issuer = "back-office",
            signature = "sig",
        )
        // LAB defaults: nobody is authorised and no record verifies.
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED),
            flow.releaseObligation("a", operator, evidence, OperatorAuthorizer.DENY_ALL, ReconciliationRecordVerifier.REJECT_ALL),
        )
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_UNVERIFIED),
            flow.releaseObligation("a", operator, evidence, allowAll, ReconciliationRecordVerifier.REJECT_ALL),
        )
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_MISMATCH),
            flow.releaseObligation("a", operator, ReconciliationEvidence.EeDiscoveryClear("RECON-9", 1L, "svc-1", 0), allowAll) { true },
        )
        assertEquals(0, counter)
        assertEquals(
            ReleaseDecision.Released("a", "RECON-9"),
            flow.releaseObligation("a", operator, evidence, allowAll) { true },
        )
        assertTrue(counter > 0)
        flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(1, port.submitCount)
        assertFalse(port.submittedRequestIds.contains("a"))
    }
}
