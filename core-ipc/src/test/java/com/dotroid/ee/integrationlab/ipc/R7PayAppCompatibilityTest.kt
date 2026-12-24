package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.AdmissionRefusals
import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.EeUnresolvedTransaction
import com.dotroid.ee.integrationlab.model.InMemoryPendingRequestStore
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.PaymentCorrelation
import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.RequestPhase
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** R7: correlationId per payment, EE v1.3 admission refusals, protocol floor and the reconciliation report. */
class R7PayAppCompatibilityTest {
    private var counter = 0
    private val ids: () -> String = { "id-${++counter}" }
    private val drafts = mutableListOf<TransactionDraft>()

    private fun flow(port: FakePaymentPort, store: InMemoryPendingRequestStore = InMemoryPendingRequestStore()) =
        PaymentFlow(DurableRequestCoordinator(store, ids), port, Dispatchers.Unconfined)

    private fun draft(amount: Long = 500L): (String, String) -> TransactionDraft = { requestId, correlationId ->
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
        ).also { drafts += it }
    }

    private fun admissionRefused(category: String) = InvocationResult(
        authoritative = true,
        category = "BLOCKED",
        errorCode = category,
        message = category,
        durationMs = 0,
        sanitized = mapOf(PaymentFlow.ADMISSION_KEY to category, "outcome" to "NOT_SUBMITTED"),
        submitDisposition = SubmitDisposition.ADMISSION_REFUSED,
    )

    private fun unresolved(requestId: String) = EeUnresolvedTransaction(
        requestId = requestId,
        transactionId = "tx-$requestId",
        status = "UNKNOWN_OUTCOME",
        submissionCertainty = "UNKNOWN",
        reasonCodes = listOf("UNKNOWN_OUTCOME"),
        transactionType = "PURCHASE",
        amountMinor = 500L,
        currency = "NGN",
        merchantId = "M1",
        terminalId = "T1",
        contextBound = true,
        createdEpochMs = 1L,
        updatedEpochMs = 2L,
    )

    @Test
    fun everyPaymentGetsAFreshUuidV4CorrelationIdThatTheRecordKeeps() = runBlocking {
        val port = FakePaymentPort().apply { statusOutcome = { FakePaymentPort.statusResult("APPROVED", "CONFIRMED_PROCESSED") } }
        val flow = flow(port)
        val first = flow.submit(draft()) as FlowSubmitResult.Sent
        assertTrue(PaymentCorrelation.isUuidV4(drafts[0].correlationId))
        assertEquals(drafts[0].correlationId, first.record.correlationId)

        flow.inquire()
        assertTrue(flow.rotate())
        val second = flow.submit(draft(amount = 700L)) as FlowSubmitResult.Sent
        assertTrue(PaymentCorrelation.isUuidV4(drafts[1].correlationId))
        assertNotEquals(drafts[0].correlationId, drafts[1].correlationId)
        assertEquals(drafts[1].correlationId, second.record.correlationId)
    }

    @Test
    fun correlationIdSurvivesRestartAndIsNeverResubmitted() = runBlocking {
        val store = InMemoryPendingRequestStore()
        val port = FakePaymentPort().apply { submitOutcome = { FakePaymentPort.submitResult(SubmitDisposition.OUTCOME_UNKNOWN) } }
        val sent = flow(port, store).submit(draft()) as FlowSubmitResult.Sent
        val correlation = sent.record.correlationId

        val restartedPort = FakePaymentPort().apply {
            statusOutcome = { FakePaymentPort.statusResult("UNKNOWN_OUTCOME", "UNKNOWN", enquiry = true) }
        }
        val restarted = flow(restartedPort, store)
        restarted.recover()
        assertEquals(correlation, restarted.coordinator.current().correlationId)
        val blocked = restarted.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.OUTCOME_UNRESOLVED, blocked.reason)
        assertEquals(0, restartedPort.submitCount)
        assertEquals(listOf(sent.record.requestId), restartedPort.statusRequestIds.distinct())
    }

    @Test
    fun admissionRefusalKeepsTheRequestIdAndRediscoversWhenTheEeHoldsAnObligation() = runBlocking {
        var eeHolds = emptyList<EeUnresolvedTransaction>()
        val port = FakePaymentPort().apply {
            discoveryOutcome = { EeDiscoveryOutcome.Complete(eeHolds, 1L, "svc-1") }
            submitOutcome = {
                eeHolds = listOf(unresolved("other-app-run"))
                admissionRefused(AdmissionRefusals.UNRESOLVED_TRANSACTION_EXISTS)
            }
        }
        val flow = flow(port)
        val sent = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.ADMISSION_REFUSED, sent.disposition)
        assertEquals(RequestPhase.READY, sent.record.phase)
        assertEquals(2, port.discoveryCount.get())

        val blocked = flow.submit(draft()) as FlowSubmitResult.Blocked
        assertEquals(BlockReason.EE_UNRESOLVED_TRANSACTIONS, blocked.reason)
        assertEquals(sent.record.requestId, blocked.requestId)
        assertEquals(1, port.submitCount)
    }

    @Test
    fun admissionConflictDoesNotRediscoverAndAllowsALaterRetryUnderTheSameRequestId() = runBlocking {
        var refuse = true
        val port = FakePaymentPort().apply {
            submitOutcome = {
                if (refuse) admissionRefused(AdmissionRefusals.ADMISSION_CONFLICT) else FakePaymentPort.submitResult(SubmitDisposition.ACCEPTED)
            }
        }
        val flow = flow(port)
        val refused = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(1, port.discoveryCount.get())
        refuse = false
        val accepted = flow.submit(draft()) as FlowSubmitResult.Sent
        assertEquals(SubmitDisposition.ACCEPTED, accepted.disposition)
        assertEquals(refused.record.requestId, accepted.record.requestId)
    }

    @Test
    fun eeOlderThanMandatoryAdmissionIsRefusedBeforeSubmit() {
        val refusal = EeProtocolGate.submitRefusal(1002)
        assertTrue(refusal != null && refusal.detail.contains("1003"))
        assertNull(EeProtocolGate.submitRefusal(1003))
        assertNull(EeProtocolGate.submitRefusal(1005))
    }

    @Test
    fun admissionRefusalsAreRecognisedByCategoryOrCode() {
        assertEquals(AdmissionRefusals.UNRESOLVED_TRANSACTION_EXISTS, EeProtocolGate.admissionRefusal("REJECTED", 2011, null))
        assertEquals(AdmissionRefusals.JOURNAL_UNAVAILABLE, EeProtocolGate.admissionRefusal("REJECTED", 2099, "JOURNAL_UNAVAILABLE"))
        assertEquals(AdmissionRefusals.ADMISSION_CONFLICT, EeProtocolGate.admissionRefusal("REJECTED", 2013, "ADMISSION_CONFLICT"))
        assertNull(EeProtocolGate.admissionRefusal("REJECTED", 2004, "PAYMENTS_DISABLED"))
        assertNull(EeProtocolGate.admissionRefusal("CONFLICT", 2005, null))
        assertNull(EeProtocolGate.admissionRefusal("ACCEPTED", 0, null))
    }

    @Test
    fun correlationExtensionCarriesOnlyAValidatedUuid() {
        val id = "3f0c2a1e-8b7d-4c6e-9a5f-1d2e3f4a5b6c"
        assertEquals("{\"correlationId\":\"$id\"}", LabIntegrationGateway.correlationExtensions(id))
        assertNull(LabIntegrationGateway.correlationExtensions("corr-req-1"))
        assertNull(LabIntegrationGateway.correlationExtensions("$id\",\"labScenario\":\"APPROVED"))
    }

    @Test
    fun reconciliationReportIsParsedFromAllowListedFieldsOnly() {
        val json = """
            {"schemaVersion":1,"generatedAtEpochMs":5,"serviceVersion":"0.5.9-r7-lab","releaseChannel":"LAB",
             "attestationAvailable":true,"totalUnresolved":2,"eligibleCount":1,"notEligibleCount":1,
             "attestedClosedCount":3,"complete":true,"records":[
              {"requestId":"r1","transactionId":"t1","status":"UNKNOWN_OUTCOME","submissionCertainty":"UNKNOWN",
               "createdAtEpochMs":100,"createdByServiceVersion":"0.5.9-r7-lab","eligibility":"ELIGIBLE","reasons":[],
               "missingProvenance":[]},
              {"requestId":"r2","status":"UNKNOWN_OUTCOME","eligibility":"NOT_ELIGIBLE",
               "reasons":["PROVENANCE_NOT_RECORDED"],"missingProvenance":["createdByServiceVersion"],
               "historicalEligibility":"NOT_ELIGIBLE","historicalReasons":["NOT_ALLOW_LISTED"]}]}
        """.trimIndent()
        val report = (ReconciliationReportParser.parse(json) as ReconciliationOutcome.Report).report
        assertEquals("0.5.9-r7-lab", report.serviceVersion)
        assertTrue(report.attestationAvailable)
        assertEquals(3, report.attestedClosedCount)
        assertEquals(listOf("r1", "r2"), report.records.map { it.requestId })
        assertEquals("ELIGIBLE", report.records[0].eligibility)
        assertEquals(listOf("PROVENANCE_NOT_RECORDED"), report.records[1].reasons)
        assertEquals(listOf("NOT_ALLOW_LISTED"), report.records[1].historicalReasons)
    }

    @Test
    fun miniJsonReadsWhatTheEeWritesAndRejectsMalformedInput() {
        val parsed = MiniJson.parse("{\"a\":[1,-2.5,true,null,\"x\\\"y\\u0041\"],\"b\":{}}") as Map<*, *>
        assertEquals(listOf(1L, -2.5, true, null, "x\"yA"), parsed["a"])
        assertEquals(emptyMap<String, Any?>(), parsed["b"])
        for (bad in listOf("{", "{\"a\":}", "[1,]", "{\"a\":1} x", "\"\u0001\"", "[".repeat(40) + "]".repeat(40))) {
            try {
                MiniJson.parse(bad)
                org.junit.Assert.fail("accepted $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun attestationChallengeParserReadsDisplayFields() {
        val json = """{"typ":"dotroid.ee.attestation-challenge/1","pendingRequestId":"0b0c8f5e-2d0a-4b7e-9d43-3f5c1b6a7e10","challengeNonce":"${"ab".repeat(32)}","deviceSerial":"HE8558H000567","reason":"HISTORICAL_EVIDENCE_ATTESTED","requestIds":["a"],"requestIdsSha256":"${"cd".repeat(32)}","requestCount":1,"creatingApkSha256":"${"11".repeat(32)}","assessmentSha256":"${"22".repeat(32)}","perRequestEvidenceSha256":"${"33".repeat(32)}","keyIds":["lab-attest-1-test"],"eeServiceVersion":"0.5.11-r7-lab","createdAt":"2026-12-24T12:00:00Z","expiresAt":"2026-12-24T12:30:00Z"}"""
        val c = AttestationChallengeParser.parse(json)!!
        assertEquals("0b0c8f5e-2d0a-4b7e-9d43-3f5c1b6a7e10", c.pendingRequestId)
        assertEquals("HE8558H000567", c.deviceSerial)
        assertEquals(1, c.requestCount)
        assertNull(AttestationChallengeParser.parse("{}"))
        assertEquals(1006, EeProtocolGate.MIN_AUTHENTICATED_ATTESTATION_PROTOCOL)
    }

    @Test
    fun reconciliationErrorsAndGarbageAreFailuresNeverAnEmptyReport() {
        val error = ReconciliationReportParser.parse("{\"schemaVersion\":1,\"error\":\"UNAUTHORIZED\",\"message\":\"missing PAYMENT_STATUS_READ\"}")
        assertEquals("UNAUTHORIZED", (error as ReconciliationOutcome.Failed).code)
        assertTrue(ReconciliationReportParser.parse("not json") is ReconciliationOutcome.Failed)
        assertTrue(ReconciliationReportParser.parse("") is ReconciliationOutcome.Failed)
        assertTrue(ReconciliationReportParser.parse("{\"records\":[{\"status\":\"X\"}]}") is ReconciliationOutcome.Failed)
    }
}
