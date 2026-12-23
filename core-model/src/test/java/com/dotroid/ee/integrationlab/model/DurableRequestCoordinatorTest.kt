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

    @Test
    fun freshRequestIsPersistedBeforeAnySubmit() {
        val store = InMemoryPendingRequestStore()
        val coordinator = DurableRequestCoordinator(store, ids)
        assertEquals(coordinator.current(), store.load())
        assertEquals(RequestPhase.READY, coordinator.current().phase)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
    }

    @Test
    fun submittingStateIsPersistedBeforeTheCall() {
        val store = InMemoryPendingRequestStore()
        val coordinator = DurableRequestCoordinator(store, ids)
        val marked = coordinator.markSubmitting("fp")
        assertNotNull(marked)
        assertEquals(RequestPhase.SUBMITTING, store.load()!!.phase)
        assertEquals(coordinator.current().requestId, store.load()!!.requestId)
    }

    @Test
    fun requestIdSurvivesSimulatedRestartMidSubmit() {
        val file = File(tmp.root, "nobackup/pay_pending_request.properties")
        val first = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        val requestId = first.current().requestId
        first.markSubmitting("fp-1")
        // Process dies here: no response was recorded.

        val restarted = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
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
        val first = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        val restarted = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertEquals(first.current().requestId, restarted.current().requestId)
        assertEquals(first.current().correlationId, restarted.current().correlationId)
        assertFalse(restarted.needsStatusInquiry())
    }

    @Test
    fun outcomeUnknownKeepsSameRequestIdAndBlocks() {
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
            val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
            val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
        DurableRequestCoordinator(store, ids).markSubmitting("fp")
        val restarted = DurableRequestCoordinator(store, ids)
        restarted.onStatus(notFound)
        assertEquals(RequestPhase.UNRESOLVED, restarted.current().phase)
        assertTrue(restarted.submitGate("fp") is SubmitGate.Blocked)
        assertFalse(restarted.rotate())
    }

    @Test
    fun notFoundWhenNothingWasSentIsHarmless() {
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
        coordinator.onStatus(notFound)
        assertEquals(RequestPhase.READY, coordinator.current().phase)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
    }

    @Test
    fun terminalStatusResolvesAndAllowsRotation() {
        for (terminal in listOf("APPROVED", "DECLINED", "CANCELLED", "FAILED")) {
            val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.REJECTED_BY_SERVICE)
        assertEquals(RequestPhase.CONFIRMED_NOT_SUBMITTED, coordinator.current().phase)
        assertTrue(coordinator.rotate())
    }

    @Test
    fun resolvedRequestAllowsOnlyIdenticalDuplicate() {
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
        val requestId = coordinator.current().requestId
        coordinator.markSubmitting("fp")
        coordinator.onSubmitOutcome(SubmitDisposition.ACCEPTED)
        coordinator.onStatus(status("APPROVED"))
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
        assertEquals(SubmitGate.Blocked(BlockReason.ROTATE_REQUIRED, requestId), coordinator.submitGate("changed"))
    }

    @Test
    fun reconnectRequiresStatusInquiryOnlyWhenRequestMayBeInFlight() {
        val idle = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
        assertFalse(idle.onReconnected())
        assertTrue(idle.submitGate("fp") is SubmitGate.Allowed)

        val inFlight = DurableRequestCoordinator(InMemoryPendingRequestStore(), ids)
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
        DurableRequestCoordinator(store, ids).markSubmitting("fp")
        val restarted = DurableRequestCoordinator(store, ids)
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
        val coordinator = DurableRequestCoordinator(InMemoryPendingRequestStore(restored), ids)
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Blocked)
    }

    @Test
    fun unreadableRecordWithoutRequestIdBlocksAndNeverMintsANewId() {
        val file = File(tmp.root, "nobackup/pending.properties")
        val first = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        first.markSubmitting("fp")
        val idsBefore = counter
        file.writeText("garbage without identifiers\n")

        val restarted = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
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

        val again = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertEquals(BlockReason.RECORD_UNREADABLE, (again.submitGate("fp") as SubmitGate.Blocked).reason)
    }

    @Test
    fun unreadableRecordIsReleasedOnlyByExplicitOperatorReconciliation() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("\\u00zz broken escape")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
        assertTrue(coordinator.isRecordUnreadable())
        assertFalse(coordinator.releaseUnreadableAfterReconciliation("  "))
        assertTrue(coordinator.releaseUnreadableAfterReconciliation("RECON-42"))
        assertTrue(coordinator.submitGate("fp") is SubmitGate.Allowed)
        assertEquals("RELEASED:RECON-42", FilePendingRequestStore(file).load()!!.lastVerdict)
        assertFalse(coordinator.releaseUnreadableAfterReconciliation("RECON-43"))
    }

    @Test
    fun partiallyReadableRecordKeepsItsRequestIdAndRequiresStatusInquiry() {
        val file = File(tmp.root, "pending.properties")
        file.writeText("requestId=req-keep\nphase=ACCEPTED\n")
        val coordinator = DurableRequestCoordinator(FilePendingRequestStore(file), ids)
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
