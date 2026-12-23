package com.dotroid.ee.integrationlab.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties

class DurableRequestCoordinatorTest {
    @get:Rule val tmp = TemporaryFolder()

    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }

    private fun status(
        status: String,
        certainty: String = "CONFIRMED_PROCESSED",
        enquiry: Boolean = false,
        error: Int? = null,
    ) = PaymentStatusObservation(status, certainty, enquiry, error)

    private val notFound = PaymentStatusObservation("", "NOT_SUBMITTED", false, StatusClassifier.ERROR_NOT_FOUND)

    /** Coordinator after a cold start whose EE discovery came back complete and clear (no-op when a record exists). */
    private fun started(store: PendingRequestStore, newId: () -> String) =
        DurableRequestCoordinator(store, newId).also { it.onEeDiscoveryClear() }

    private val operator = OperatorAuthorization("op-1", "SUPERVISOR", "proof")
    private val allowAll = OperatorAuthorizer { _, _ -> true }

    @Test
    fun freshRequestIsPersistedBeforeAnySubmit() {
        // WS5-F1: a fresh store is not "nothing unresolved"; the id is minted and persisted only after EE discovery.
        val store = InMemoryPendingRequestStore()
        val coordinator = DurableRequestCoordinator(store, ids)
        assertNull(store.load())
        assertEquals(0, counter)
        assertTrue(coordinator.isAwaitingDiscovery())
        assertEquals(BlockReason.EE_DISCOVERY_REQUIRED, (coordinator.submitGate("fp") as SubmitGate.Blocked).reason)
        assertNull(coordinator.markSubmitting("fp"))

        assertTrue(coordinator.onEeDiscoveryClear())
        assertEquals(coordinator.current(), store.load())
        assertEquals(RequestPhase.READY, coordinator.current().phase)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
    }

    @Test
    fun submittingStateIsPersistedBeforeTheCall() {
        val store = InMemoryPendingRequestStore()
        val coordinator = started(store, ids)
        val marked = coordinator.markSubmitting("fp")
        assertNotNull(marked)
        assertEquals(RequestPhase.SUBMITTING, store.load()!!.phase)
        assertEquals(coordinator.current().requestId, store.load()!!.requestId)
    }

    @Test
    fun requestIdSurvivesSimulatedRestartMidSubmit() {
        val file = File(tmp.root, "nobackup/pay_pending_request.properties")
        val first = started(FilePendingRequestStore(file), ids)
        val requestId = first.current().requestId
        first.markSubmitting("fp-1")
        // Process dies here: no response was recorded.

        val restarted = started(FilePendingRequestStore(file), ids)
        assertEquals(requestId, restarted.current().requestId)
        assertEquals(RequestPhase.UNRESOLVED, restarted.current().phase)
        assertTrue(restarted.needsStatusInquiry())
        assertEquals(
            SubmitGate.Blocked(BlockReason.STATUS_INQUIRY_REQUIRED, requestId),
            restarted.submitGate("fp-1"),
        )
        assertFalse(restarted.rotate())
        assertEquals(requestId, restarted.current().requestId)
    }

    @Test
    fun readyRequestKeepsItsIdAcrossRestart() {
        val file = File(tmp.root, "pending.properties")
        val first = started(FilePendingRequestStore(file), ids)
        val restarted = started(FilePendingRequestStore(file), ids)
        assertEquals(first.current().requestId, restarted.current().requestId)
        assertEquals(first.current().correlationId, restarted.current().correlationId)
        assertFalse(restarted.needsStatusInquiry())
    }

    @Test
    fun outcomeUnknownKeepsSameRequestIdAndBlocks() {
        val coordinator = started(InMemoryPendingRequestStore(), ids)
        val requestId = coordinator.current().requestId
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.OUTCOME_UNKNOWN)
        assertEquals(requestId, coordinator.current().requestId)
        assertEquals(RequestPhase.UNRESOLVED, coordinator.current().phase)
        assertEquals(SubmitGate.Blocked(BlockReason.OUTCOME_UNRESOLVED, requestId), coordinator.submitGate("fp"))
        assertEquals(SubmitGate.Blocked(BlockReason.OUTCOME_UNRESOLVED, requestId), coordinator.submitGate("other"))
        assertNull(coordinator.markSubmitting("fp"))
        assertFalse(coordinator.rotate())
        assertEquals(requestId, coordinator.current().requestId)
    }

    @Test
    fun notSentKeepsSameRequestIdForRetry() {
        val coordinator = started(InMemoryPendingRequestStore(), ids)
        val requestId = coordinator.current().requestId
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.NOT_SENT)
        assertEquals(RequestPhase.READY, coordinator.current().phase)
        assertEquals(requestId, coordinator.current().requestId)
        assertEquals(SubmitGate.Allowed(requestId, coordinator.current().correlationId), coordinator.submitGate("fp"))
    }

    @Test
    fun unknownStatusBlocksNewSubmission() {
        listOf(
            status("UNKNOWN_OUTCOME", certainty = "UNKNOWN"),
            status("APPROVED", certainty = "UNKNOWN"),
            status("APPROVED", enquiry = true),
            status("FAILED", certainty = "SUBMISSION_IN_PROGRESS"),
            status("PROCESSING", certainty = "SUBMITTED"),
        ).forEach { observation ->
            val coordinator = started(InMemoryPendingRequestStore(), ids)
            coordinator.markSubmitting("fp")
            coordinator.onSubmitOutcome(SubmitDisposition.ACCEPTED)
            coordinator.onStatus(observation)
            assertTrue("$observation must block", coordinator.submitGate("fp") is SubmitGate.Blocked)
            assertTrue("$observation must block", coordinator.submitGate("new-payload") is SubmitGate.Blocked)
            assertFalse("$observation must not rotate", coordinator.rotate())
        }
    }

    @Test
    fun notFoundAfterPossibleSubmitStaysUnresolved() {
        for (disposition in listOf(SubmitDisposition.OUTCOME_UNKNOWN, SubmitDisposition.ACCEPTED, SubmitDisposition.CONFLICT)) {
            val coordinator = started(InMemoryPendingRequestStore(), ids)
            val requestId = coordinator.current().requestId
            coordinator.markSubmitting("fp")
            coordinator.onSubmitOutcome(disposition)
            assertEquals(StatusVerdict.NOT_FOUND, coordinator.onStatus(notFound))
            assertTrue(coordinator.current().phase.mayHaveReachedService)
            assertTrue(coordinator.submitGate("fp") is SubmitGate.Blocked)
            assertFalse(coordinator.rotate())
            assertEquals(requestId, coordinator.current().requestId)
        }
    }

    @Test
    fun notFoundAfterRestartMidSubmitStaysUnresolved() {
        val store = InMemoryPendingRequestStore()
        started(store, ids).markSubmitting("fp")
        val restarted = started(store, ids)
        restarted.onStatus(notFound)
        assertEquals(RequestPhase.UNRESOLVED, restarted.current().phase)
        assertTrue(restarted.submitGate("fp") is SubmitGate.Blocked)
        assertFalse(restarted.rotate())
    }

    @Test
    fun notFoundWhenNothingWasSentIsHarmless() {
        val coordinator = started(InMemoryPendingRequestStore(), ids)
        coordinator.onStatus(notFound)
        assertEquals(RequestPhase.READY, coordinator.current().phase)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
    }

    @Test
    fun terminalStatusResolvesAndAllowsRotation() {
        for (terminal in listOf("APPROVED", "DECLINED", "CANCELLED", "FAILED")) {
            val coordinator = started(InMemoryPendingRequestStore(), ids)
            val requestId = coordinator.current().requestId
            coordinator.markSubmitting("fp")
            coordinator.onSubmitOutcome(SubmitDisposition.ACCEPTED)
            assertEquals(StatusVerdict.TERMINAL, coordinator.onStatus(status(terminal)))
            assertEquals(RequestPhase.RESOLVED_TERMINAL, coordinator.current().phase)
            assertTrue(coordinator.rotate())
            assertNotEquals(requestId, coordinator.current().requestId)
            assertEquals(RequestPhase.READY, coordinator.current().phase)
        }
    }

    @Test
    fun serviceRejectionBeforeAcceptanceIsConfirmedNotSubmitted() {
        val coordinator = started(InMemoryPendingRequestStore(), ids)
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.REJECTED_BY_SERVICE)
        assertEquals(RequestPhase.CONFIRMED_NOT_SUBMITTED, coordinator.current().phase)
        assertTrue(coordinator.rotate())
    }

    @Test
    fun resolvedRequestAllowsOnlyIdenticalDuplicate() {
        val coordinator = started(InMemoryPendingRequestStore(), ids)
        val requestId = coordinator.current().requestId
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.ACCEPTED)
        coordinator.onStatus(status("APPROVED"))
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
        assertEquals(SubmitGate.Blocked(BlockReason.ROTATE_REQUIRED, requestId), coordinator.submitGate("changed"))
    }

    @Test
    fun reconnectRequiresStatusInquiryOnlyWhenRequestMayBeInFlight() {
        val idle = started(InMemoryPendingRequestStore(), ids)
        assertFalse(idle.onReconnected())
        assertTrue(idle.submitGate("fp") is SubmitGate.Allowed)

        val inFlight = started(InMemoryPendingRequestStore(), ids)
        inFlight.markSubmitting("fp")
        inFlight.onSubmitOutcome(SubmitDisposition.ACCEPTED)
        assertTrue(inFlight.onReconnected())
        assertEquals(BlockReason.STATUS_INQUIRY_REQUIRED, (inFlight.submitGate("fp") as SubmitGate.Blocked).reason)
        inFlight.onStatus(status("PROCESSING", certainty = "SUBMITTED"))
        assertEquals(BlockReason.OUTCOME_UNRESOLVED, (inFlight.submitGate("fp") as SubmitGate.Blocked).reason)
    }

    @Test
    fun rejectedStatusQueryDoesNotSatisfyInquiry() {
        val store = InMemoryPendingRequestStore()
        started(store, ids).markSubmitting("fp")
        val restarted = started(store, ids)
        assertEquals(StatusVerdict.QUERY_REJECTED, restarted.onStatus(PaymentStatusObservation("", "NOT_SUBMITTED", false, 2001)))
        assertTrue(restarted.needsStatusInquiry())
        assertEquals(BlockReason.STATUS_INQUIRY_REQUIRED, (restarted.submitGate("fp") as SubmitGate.Blocked).reason)
    }

    @Test
    fun unreadablePhaseIsTreatedAsUnresolved() {
        val props = PendingRequestRecord("req-x", "corr-x", RequestPhase.READY).toProperties()
        props.setProperty("phase", "GARBLED")
        val restored = PendingRequestRecord.fromProperties(props)!!
        assertEquals(RequestPhase.UNRESOLVED, restored.phase)
        val coordinator = started(InMemoryPendingRequestStore(restored), ids)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Blocked)
    }

    @Test
    fun unreadableRecordWithoutRequestIdBlocksAndNeverMintsANewId() {
        val file = File(tmp.root, "nobackup/pending.properties")
        val first = started(FilePendingRequestStore(file), ids)
        first.markSubmitting("fp")
        val idsBefore = counter
        file.writeText("garbage without identifiers\n")

        val restarted = started(FilePendingRequestStore(file), ids)
        assertEquals(idsBefore, counter)
        assertTrue(restarted.isRecordUnreadable())
        assertEquals(BlockReason.RECORD_UNREADABLE, (restarted.submitGate("fp") as SubmitGate.Blocked).reason)
        assertNull(restarted.markSubmitting("fp"))
        assertFalse(restarted.rotate())
        assertFalse(restarted.needsStatusInquiry())
        assertFalse(restarted.onReconnected())
        restarted.onStatus(notFound)
        restarted.onStatus(status("APPROVED"))
        assertTrue(restarted.isRecordUnreadable())
        assertEquals("garbage without identifiers\n", file.readText())
        assertEquals(1, file.parentFile!!.listFiles()!!.count { it.name.startsWith("pending.properties.unreadable-") })

        val again = started(FilePendingRequestStore(file), ids)
        assertEquals(BlockReason.RECORD_UNREADABLE, (again.submitGate("fp") as SubmitGate.Blocked).reason)
    }

    @Test
    fun unreadableRecordIsReleasedOnlyByExplicitOperatorReconciliation() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken escape")
        var now = 1_000L
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids, clock = { now })
        assertTrue(coordinator.isRecordUnreadable())
        // WS5-F1: a bare reference is no longer sufficient; the legacy entry point always refuses.
        @Suppress("DEPRECATION")
        assertFalse(coordinator.releaseUnreadableAfterReconciliation("  "))
        @Suppress("DEPRECATION")
        assertFalse(coordinator.releaseUnreadableAfterReconciliation("RECON-42"))
        assertTrue(coordinator.isRecordUnreadable())

        now = 2_000L
        val evidence = ReconciliationEvidence.EeDiscoveryClear("RECON-42", discoveredAtMs = 2_000L, serviceInstanceId = "svc", unresolvedCount = 0)
        assertEquals(ReleaseDecision.Released(DurableRequestCoordinator.UNKNOWN_REQUEST_ID, "RECON-42"), coordinator.releaseUnreadableAfterReconciliation(operator, evidence, allowAll))
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
        assertEquals("RELEASED:RECON-42:by=op-1", FilePendingRequestStore(file).load()!!.lastVerdict)
        assertEquals(
            ReleaseDecision.Rejected(ReleaseRejection.NOTHING_TO_RELEASE),
            coordinator.releaseUnreadableAfterReconciliation(operator, evidence.copy(reference = "RECON-43"), allowAll),
        )
    }

    @Test
    fun partiallyReadableRecordKeepsItsRequestIdAndRequiresStatusInquiry() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("requestId=req-keep\nphase=ACCEPTED\n")
        val coordinator = started(FilePendingRequestStore(file), ids)
        assertEquals(0, counter)
        assertFalse(coordinator.isRecordUnreadable())
        assertEquals("req-keep", coordinator.current().requestId)
        assertEquals(RequestPhase.UNRESOLVED, coordinator.current().phase)
        assertEquals(SubmitGate.Blocked(BlockReason.STATUS_INQUIRY_REQUIRED, "req-keep"), coordinator.submitGate("fp"))
        assertEquals("req-keep", FilePendingRequestStore(file).load()!!.requestId)
        coordinator.onStatus(notFound)
        assertEquals(SubmitGate.Blocked(BlockReason.OUTCOME_UNRESOLVED, "req-keep"), coordinator.submitGate("fp"))
        coordinator.onStatus(status("DECLINED"))
        assertTrue(coordinator.rotate())
        assertNotEquals("req-keep", coordinator.current().requestId)
    }

    @Test
    fun persistedRecordHoldsIdentifiersOnly() {
        val record = PendingRequestRecord(
            requestId = "req-1",
            correlationId = "corr-1",
            phase = RequestPhase.UNRESOLVED,
            fingerprint = sha256Hex("payload"),
            phaseBeforeSubmit = RequestPhase.READY,
            attempts = 2,
            lastVerdict = "NOT_FOUND",
            updatedEpochMs = 1L,
        )
        val keys = record.toProperties().stringPropertyNames()
        assertEquals(
            setOf("requestId", "correlationId", "phase", "fingerprint", "phaseBeforeSubmit", "attempts", "lastVerdict", "updatedEpochMs"),
            keys,
        )
        val roundTrip = PendingRequestRecord.fromProperties(Properties().apply { putAll(record.toProperties()) })
        assertEquals(record, roundTrip)
    }

    @Test
    fun statusClassifierNeverTreatsNotFoundAsTerminal() {
        assertEquals(StatusVerdict.NOT_FOUND, StatusClassifier.classify(notFound))
        assertEquals(StatusVerdict.TERMINAL, StatusClassifier.classify(status("DECLINED")))
        assertEquals(StatusVerdict.IN_PROGRESS, StatusClassifier.classify(status("WAITING_FOR_CARD", certainty = "NOT_SUBMITTED")))
        assertEquals(StatusVerdict.UNKNOWN, StatusClassifier.classify(status("", certainty = "NOT_SUBMITTED")))
        assertEquals(StatusVerdict.QUERY_REJECTED, StatusClassifier.classify(status("", error = 2001)))
    }
}
