package com.dotroid.ee.integrationlab.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UnresolvedObligationLedgerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val operator = OperatorAuthorization("op-1", "SUPERVISOR", "proof")
    private val allowAll = OperatorAuthorizer { _, _ -> true }
    private val verifyAll = ReconciliationRecordVerifier { true }

    private fun tx(
        requestId: String,
        status: String = "UNKNOWN_OUTCOME",
        certainty: String = "UNKNOWN",
        reasons: List<String> = listOf("UNKNOWN_OUTCOME"),
        merchant: String = "M1",
        terminal: String = "T1",
    ) = EeUnresolvedTransaction(
        requestId = requestId,
        transactionId = "tx-$requestId",
        status = status,
        submissionCertainty = certainty,
        reasonCodes = reasons,
        transactionType = "PURCHASE",
        amountMinor = 500L,
        currency = "NGN",
        merchantId = merchant,
        terminalId = terminal,
        contextBound = true,
        createdEpochMs = 1L,
        updatedEpochMs = 2L,
    )

    private fun complete(vararg items: EeUnresolvedTransaction) = EeDiscoveryOutcome.Complete(items.toList(), 100L, "svc-1")

    private fun approved() = PaymentStatusObservation("APPROVED", "CONFIRMED_PROCESSED", false, null)

    private fun record(t: EeUnresolvedTransaction, outcome: String = "APPROVED", signature: String = "sig") =
        ReconciliationEvidence.AuthoritativeReconciliationRecord(
            reference = "RECON-1",
            requestId = t.requestId,
            transactionId = t.transactionId,
            amountMinor = t.amountMinor,
            currency = t.currency,
            merchantId = t.merchantId,
            terminalId = t.terminalId,
            finalOutcome = outcome,
            issuer = "back-office",
            signature = signature,
        )

    @Test
    fun blocksUntilDiscoveryHasCompleted() {
        val ledger = UnresolvedObligationLedger()
        assertEquals(UnresolvedObligationLedger.DiscoveryState.NOT_RUN, ledger.discoveryState())
        assertEquals(BlockReason.EE_DISCOVERY_REQUIRED, (ledger.gate() as LedgerGate.Blocked).reason)
        ledger.onDiscovery(complete())
        assertEquals(LedgerGate.Clear, ledger.gate())
    }

    @Test
    fun everyDiscoveryFailureFailsClosed() {
        for (failure in DiscoveryFailure.values()) {
            val ledger = UnresolvedObligationLedger()
            ledger.onDiscovery(EeDiscoveryOutcome.Failed(failure, "x"))
            val gate = ledger.gate() as LedgerGate.Blocked
            assertEquals("$failure", BlockReason.EE_DISCOVERY_FAILED, gate.reason)
            assertTrue(ledger.clearanceEvidence("R") == null)
        }
    }

    @Test
    fun failureAfterSuccessKeepsKnownObligationsAndBlocks() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(complete(tx("a")))
        ledger.onDiscovery(EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, "down"))
        val gate = ledger.gate() as LedgerGate.Blocked
        assertEquals(BlockReason.EE_DISCOVERY_FAILED, gate.reason)
        assertEquals(listOf("a"), gate.requestIds)
    }

    @Test
    fun incompleteDiscoveryListsPartialItemsButStaysBlockedAfterTheyResolve() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(EeDiscoveryOutcome.Failed(DiscoveryFailure.INCOMPLETE, "listed=1 total=60", listOf(tx("a"))))
        ledger.onStatus("a", approved())
        assertEquals(BlockReason.EE_DISCOVERY_FAILED, (ledger.gate() as LedgerGate.Blocked).reason)
    }

    @Test
    fun multipleUnresolvedAreListedAndBlockUntilEachIsTerminal() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(complete(tx("a"), tx("b", status = "PROCESSING", certainty = "SUBMITTED", reasons = listOf("IN_FLIGHT")), tx("c")))
        var gate = ledger.gate() as LedgerGate.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, gate.reason)
        assertEquals(listOf("a", "b", "c"), gate.requestIds)

        assertEquals(StatusVerdict.TERMINAL, ledger.onStatus("a", approved()))
        gate = ledger.gate() as LedgerGate.Blocked
        assertEquals(listOf("b", "c"), gate.requestIds)
        ledger.onStatus("b", PaymentStatusObservation("DECLINED", "CONFIRMED_PROCESSED", false, null))
        assertEquals(listOf("c"), (ledger.gate() as LedgerGate.Blocked).requestIds)
        ledger.onStatus("c", PaymentStatusObservation("FAILED", "CONFIRMED_PROCESSED", false, null))
        assertEquals(LedgerGate.Clear, ledger.gate())
    }

    @Test
    fun notFoundOrRejectedStatusNeverResolvesAnObligation() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(complete(tx("a")))
        ledger.onStatus("a", PaymentStatusObservation("", "NOT_SUBMITTED", false, StatusClassifier.ERROR_NOT_FOUND))
        ledger.onStatus("a", PaymentStatusObservation("", "NOT_SUBMITTED", false, 2001))
        ledger.onStatus("a", PaymentStatusObservation("APPROVED", "UNKNOWN", false, null))
        assertEquals(listOf("a"), (ledger.gate() as LedgerGate.Blocked).requestIds)
    }

    @Test
    fun enquiryRequiredReasonCodeIsNeverTerminal() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(complete(tx("a", status = "APPROVED", certainty = "CONFIRMED_PROCESSED", reasons = listOf("ENQUIRY_REQUIRED"))))
        assertEquals(listOf("a"), (ledger.gate() as LedgerGate.Blocked).requestIds)
    }

    @Test
    fun obligationsAcrossMerchantsAndTerminalsAllBlock() {
        val ledger = UnresolvedObligationLedger()
        ledger.onDiscovery(complete(tx("a", merchant = "M1", terminal = "T1"), tx("b", merchant = "M2", terminal = "T9")))
        assertEquals(listOf("a", "b"), (ledger.gate() as LedgerGate.Blocked).requestIds)
    }

    @Test
    fun bareReferenceIsRejected() {
        val ledger = UnresolvedObligationLedger()
        val t = tx("a")
        ledger.onDiscovery(complete(t))
        // A reference wrapped in discovery evidence is not bound to the request.
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.EVIDENCE_MISMATCH),
            ledger.release("a", operator, ReconciliationEvidence.EeDiscoveryClear("RECON-1", 100L, "svc-1", 0), allowAll, verifyAll),
        )
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.BARE_REFERENCE),
            ledger.release("a", operator, record(t).copy(reference = " "), allowAll, verifyAll),
        )
        assertTrue(ledger.gate() is LedgerGate.Blocked)
    }

    @Test
    fun releaseRequiresAuthorisation() {
        val ledger = UnresolvedObligationLedger()
        val t = tx("a")
        ledger.onDiscovery(complete(t))
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED),
            ledger.release("a", operator, record(t), OperatorAuthorizer.DENY_ALL, verifyAll),
        )
        val roleBased = OperatorAuthorizer.roleBased(setOf("SUPERVISOR")) { it.credentialProof == "good" }
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED),
            ledger.release("a", operator, record(t), roleBased, verifyAll),
        )
        assertTrue(ledger.gate() is LedgerGate.Blocked)
    }

    @Test
    fun evidenceMustBeBoundTerminalAndVerified() {
        val ledger = UnresolvedObligationLedger()
        val t = tx("a")
        ledger.onDiscovery(complete(t))
        fun reject(evidence: ReconciliationEvidence, verifier: ReconciliationRecordVerifier = verifyAll) =
            (ledger.release("a", operator, evidence, allowAll, verifier) as ReleaseDecision.Rejected).reason

        assertEquals(ReleaseRejection.EVIDENCE_MISMATCH, reject(record(t).copy(amountMinor = 501L)))
        assertEquals(ReleaseRejection.EVIDENCE_MISMATCH, reject(record(t).copy(merchantId = "M2")))
        assertEquals(ReleaseRejection.EVIDENCE_MISMATCH, reject(record(t).copy(terminalId = "T2")))
        assertEquals(ReleaseRejection.EVIDENCE_MISMATCH, reject(record(t).copy(transactionId = "other")))
        assertEquals(ReleaseRejection.EVIDENCE_NOT_TERMINAL, reject(record(t, outcome = "PENDING")))
        assertEquals(ReleaseRejection.EVIDENCE_UNVERIFIED, reject(record(t, signature = "")))
        assertEquals(ReleaseRejection.EVIDENCE_UNVERIFIED, reject(record(t), ReconciliationRecordVerifier.REJECT_ALL))
        val nonTerminal = ReconciliationEvidence.EeTerminalStatus("R", "a", t.transactionId, PaymentStatusObservation("PROCESSING", "SUBMITTED", false, null), 1L)
        assertEquals(ReleaseRejection.EVIDENCE_NOT_TERMINAL, reject(nonTerminal))
        assertEquals(ReleaseRejection.EVIDENCE_MISMATCH, reject(nonTerminal.copy(requestId = "b", observation = approved())))
        assertTrue(ledger.gate() is LedgerGate.Blocked)
    }

    @Test
    fun authorisedEvidenceReleasesAndPersists() {
        val file = File(tmp.root, "released.properties")
        val a = tx("a")
        val b = tx("b")
        val ledger = UnresolvedObligationLedger(FileReleasedObligationStore(file)) { 42L }
        ledger.onDiscovery(complete(a, b))
        assertEquals(ReleaseDecision.Released("a", "RECON-1"), ledger.release("a", operator, record(a), allowAll, verifyAll))
        val terminal = ReconciliationEvidence.EeTerminalStatus("RECON-2", "b", b.transactionId, approved(), 1L)
        assertEquals(ReleaseDecision.Released("b", "RECON-2"), ledger.release("b", operator, terminal, allowAll, verifyAll))
        assertEquals(LedgerGate.Clear, ledger.gate())

        // Cold start with the same release file: the EE still lists both, but they stay released.
        val restarted = UnresolvedObligationLedger(FileReleasedObligationStore(file))
        restarted.onDiscovery(complete(a, b))
        assertEquals(LedgerGate.Clear, restarted.gate())
        assertEquals(listOf(ObligationState.RELEASED, ObligationState.RELEASED), restarted.obligations().map { it.state })
        assertEquals("op-1", FileReleasedObligationStore(file).load().first().operatorId)
    }

    @Test
    fun lostOrCorruptReleaseStoreReblocks() {
        val file = File(tmp.root, "released.properties")
        val a = tx("a")
        UnresolvedObligationLedger(FileReleasedObligationStore(file)).apply {
            onDiscovery(complete(a))
            release("a", operator, record(a), allowAll, verifyAll)
        }
        file.writeText("\\u00zz broken")
        val corrupt = UnresolvedObligationLedger(FileReleasedObligationStore(file))
        corrupt.onDiscovery(complete(a))
        assertEquals(listOf("a"), (corrupt.gate() as LedgerGate.Blocked).requestIds)

        assertTrue(file.delete())
        val deleted = UnresolvedObligationLedger(FileReleasedObligationStore(file))
        deleted.onDiscovery(complete(a))
        assertEquals(listOf("a"), (deleted.gate() as LedgerGate.Blocked).requestIds)
    }

    @Test
    fun releaseIsBoundToTransactionIdNotJustRequestId() {
        val store = InMemoryReleasedObligationStore()
        val a = tx("a")
        UnresolvedObligationLedger(store).apply {
            onDiscovery(complete(a))
            release("a", operator, record(a), allowAll, verifyAll)
        }
        val reused = UnresolvedObligationLedger(store)
        reused.onDiscovery(complete(a.copy(transactionId = "tx-other")))
        assertEquals(listOf("a"), (reused.gate() as LedgerGate.Blocked).requestIds)
    }

    @Test
    fun clearanceEvidenceOnlyFromCompleteDiscoveryWithNothingBlocking() {
        val ledger = UnresolvedObligationLedger()
        assertTrue(ledger.clearanceEvidence("R") == null)
        ledger.onDiscovery(complete(tx("a")))
        assertTrue(ledger.clearanceEvidence("R") == null)
        ledger.onStatus("a", approved())
        val evidence = ledger.clearanceEvidence("R")!!
        assertEquals(0, evidence.unresolvedCount)
        assertEquals(100L, evidence.discoveredAtMs)
        assertFalse(ledger.gate() is LedgerGate.Blocked)
    }
}
