package com.dotroid.ee.integrationlab.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class R7ModelTest {
    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }

    private fun readyCoordinator(store: InMemoryPendingRequestStore = InMemoryPendingRequestStore()) =
        DurableRequestCoordinator(store, ids).also { it.onEeDiscoveryClear() }

    @Test
    fun attestedSyntheticClosureIsTerminalEvenThoughTheOriginalCertaintyIsKept() {
        val closed = PaymentStatusObservation("CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT", "UNKNOWN", false, null)
        assertEquals(StatusVerdict.TERMINAL, StatusClassifier.classify(closed))
        val stillEnquiring = closed.copy(enquiryRequired = true)
        assertEquals(StatusVerdict.UNKNOWN, StatusClassifier.classify(stillEnquiring))
        assertEquals(StatusVerdict.QUERY_REJECTED, StatusClassifier.classify(closed.copy(errorCode = 2001)))
    }

    @Test
    fun beginPaymentMintsAFreshCorrelationIdOnlyWhileNothingWasSent() {
        val coordinator = readyCoordinator()
        val requestId = coordinator.current().requestId
        val first = coordinator.beginPayment { "c-1" }
        assertEquals("c-1", first.correlationId)
        assertEquals(requestId, first.requestId)

        assertNotNull(coordinator.markSubmitting("fp"))
        coordinator.onSubmitOutcome(SubmitDisposition.OUTCOME_UNKNOWN)
        assertEquals("c-1", coordinator.beginPayment { "c-2" }.correlationId)
    }

    @Test
    fun admissionRefusalReturnsToReadyUnderTheSameRequestId() {
        val coordinator = readyCoordinator()
        val requestId = coordinator.current().requestId
        coordinator.markSubmitting("fp")
        val after = coordinator.onSubmitOutcome(SubmitDisposition.ADMISSION_REFUSED)
        assertEquals(RequestPhase.READY, after.phase)
        assertEquals(requestId, after.requestId)
        assertFalse(coordinator.needsStatusInquiry())
    }

    @Test
    fun correlationIdsAreUuidV4() {
        repeat(20) { assertTrue(PaymentCorrelation.isUuidV4(PaymentCorrelation.newId())) }
        assertFalse(PaymentCorrelation.isUuidV4("3f0c2a1e-8b7d-1c6e-9a5f-1d2e3f4a5b6c"))
        assertFalse(PaymentCorrelation.isUuidV4("corr-1"))
        assertFalse(PaymentCorrelation.isUuidV4(null))
    }

    @Test
    fun makerAndCheckerInputIsCheckedLocallyAndCheckerMustDiffer() {
        val sha = "a".repeat(64)
        assertNull(AttestationInput.makerProblem(listOf("r1"), listOf(sha), "maker.a"))
        assertNotNull(AttestationInput.makerProblem(emptyList(), listOf(sha), "maker.a"))
        assertNotNull(AttestationInput.makerProblem(listOf("r1"), listOf("A".repeat(64)), "maker.a"))
        assertNotNull(AttestationInput.makerProblem(listOf("r1"), listOf(sha), "maker a"))
        assertNull(AttestationInput.checkerProblem("pending-1", "checker.b", "maker.a"))
        assertNotNull(AttestationInput.checkerProblem("pending-1", "maker.a", "maker.a"))
        assertNotNull(AttestationInput.checkerProblem("", "checker.b", null))
        assertEquals(listOf("r1", "r2"), AttestationInput.parseRequestIds(" r1, r2\nr1 "))
    }

    @Test
    fun challengeInputNeedsIdsAndHashesAndNoOperatorId() {
        val sha = "a".repeat(64)
        assertNull(AttestationInput.challengeProblem(listOf("r1"), listOf(sha, sha, sha)))
        assertNotNull(AttestationInput.challengeProblem(emptyList(), listOf(sha, sha, sha)))
        assertNotNull(AttestationInput.challengeProblem(listOf("r1"), listOf(sha, "nope", sha)))
    }
}
