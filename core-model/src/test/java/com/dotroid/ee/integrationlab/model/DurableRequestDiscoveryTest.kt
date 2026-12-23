package com.dotroid.ee.integrationlab.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** WS5-F1: loss of local state never means "nothing unresolved". */
class DurableRequestDiscoveryTest {
    @get:Rule val tmp = TemporaryFolder()

    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }
    private val operator = OperatorAuthorization("op-1", "SUPERVISOR", "proof")
    private val allowAll = OperatorAuthorizer { _, _ -> true }

    private fun clear(reference: String = "RECON-1", at: Long = 5_000L, count: Int = 0) =
        ReconciliationEvidence.EeDiscoveryClear(reference, at, "svc-1", count)

    @Test
    fun deletedLocalFileDoesNotMintUntilDiscoveryClears() {
        val file = File(tmp.root, "nobackup/pending.properties")
        DurableRequestCoordinator(FilePendingRequestStore(file), ids).apply {
            onEeDiscoveryClear()
            markSubmitting("fp")
            onSubmitOutcome(SubmitDisposition.ACCEPTED)
        }
        val mintedBefore = counter
        assertTrue(file.delete())

        val restarted = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertEquals(mintedBefore, counter)
        assertFalse(file.exists())
        assertTrue(restarted.isAwaitingDiscovery())
        assertEquals(DurableRequestCoordinator.AWAITING_DISCOVERY_ID, restarted.current().requestId)
        assertEquals(BlockReason.EE_DISCOVERY_REQUIRED, (restarted.submitGate("fp") as SubmitGate.Blocked).reason)
        assertNull(restarted.markSubmitting("fp"))
        assertFalse(restarted.rotate())
        assertFalse(restarted.needsStatusInquiry())
        assertFalse(restarted.onReconnected())
        // A status answer cannot stand in for discovery.
        restarted.onStatus(PaymentStatusObservation("APPROVED", "CONFIRMED_PROCESSED", false, null))
        assertTrue(restarted.isAwaitingDiscovery())
        assertFalse(file.exists())
    }

    @Test
    fun freshInstallMintsExactlyOnceAfterDiscovery() {
        val file = File(tmp.root, "pending.properties")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertTrue(coordinator.onEeDiscoveryClear())
        val minted = coordinator.current().requestId
        assertFalse(coordinator.onEeDiscoveryClear())
        assertEquals(minted, coordinator.current().requestId)
        assertEquals(minted, FilePendingRequestStore(file).load()!!.requestId)
    }

    @Test
    fun unreadableFileBlocksAndIsNotTreatedAsAbsent() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertTrue(coordinator.isRecordUnreadable())
        assertFalse(coordinator.isAwaitingDiscovery())
        assertFalse(coordinator.onEeDiscoveryClear())
        assertEquals(0, counter)
        assertEquals(BlockReason.RECORD_UNREADABLE, (coordinator.submitGate("fp") as SubmitGate.Blocked).reason)
    }

    @Test
    fun unreadableReleaseRejectsBareReferenceAndUnauthorisedOperator() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids, clock = { 1_000L })
        @Suppress("DEPRECATION")
        assertFalse(coordinator.releaseUnreadableAfterReconciliation("RECON-1"))
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOT_AUTHORIZED),
            coordinator.releaseUnreadableAfterReconciliation(operator, clear(), OperatorAuthorizer.DENY_ALL),
        )
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.BARE_REFERENCE),
            coordinator.releaseUnreadableAfterReconciliation(operator, clear(reference = "  "), allowAll),
        )
        assertTrue(coordinator.isRecordUnreadable())
        assertEquals(0, counter)
    }

    @Test
    fun unreadableReleaseRejectsWrongStaleOrNonEmptyEvidence() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids, clock = { 1_000L })
        fun reject(e: ReconciliationEvidence) =
            (coordinator.releaseUnreadableAfterReconciliation(operator, e, allowAll) as ReleaseDecision.Rejected).reason

        assertEquals(ReleaseRejection.EVIDENCE_NOT_TERMINAL, reject(clear(count = 2)))
        assertEquals(ReleaseRejection.EVIDENCE_STALE, reject(clear(at = 999L)))
        assertEquals(
            ReleaseRejection.EVIDENCE_MISMATCH,
            reject(ReconciliationEvidence.EeTerminalStatus("R", "x", "tx", PaymentStatusObservation("APPROVED", "CONFIRMED_PROCESSED", false, null), 1L)),
        )
        assertTrue(coordinator.isRecordUnreadable())
    }

    @Test
    fun unreadableReleaseAcceptsAuthorisedFreshClearDiscovery() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids, clock = { 1_000L })
        val roleBased = OperatorAuthorizer.roleBased(setOf("SUPERVISOR")) { it.credentialProof == "proof" }
        val decision = coordinator.releaseUnreadableAfterReconciliation(operator, clear(at = 1_000L), roleBased)
        assertEquals(ReleaseDecision.Released(DurableRequestCoordinator.UNKNOWN_REQUEST_ID, "RECON-1"), decision)
        assertFalse(coordinator.isRecordUnreadable())
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
        assertEquals("RELEASED:RECON-1:by=op-1", FilePendingRequestStore(file).load()!!.lastVerdict)
    }
}
