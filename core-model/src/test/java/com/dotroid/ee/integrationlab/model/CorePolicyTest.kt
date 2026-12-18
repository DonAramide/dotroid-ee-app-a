package com.dotroid.ee.integrationlab.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CorePolicyTest {
    @Test
    fun labTrustMatchesColonSeparatedObservedFingerprint() {
        val trust = LabTrustConfiguration(
            setOf("da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"),
        )
        assertTrue(
            trust.matches(
                listOf("DA:2F:ED:50:EB:64:05:6E:4A:54:B2:00:5B:5F:AB:6E:63:1F:FB:E7:D7:21:A6:65:F5:7E:95:D0:66:A9:BB:1C"),
            ),
        )
    }

    @Test
    fun ngnFiveThousandIsFiveHundredThousandMinorUnits() {
        val minor = Money.toMinorUnits(BigDecimal("5000.00"), "NGN")
        assertEquals(500000L, minor)
    }

    @Test
    fun balanceInquiryMustBeZero() {
        assertEquals(0L, Money.minorUnitsFor("BALANCE_INQUIRY", BigDecimal.ZERO, "NGN"))
    }

    @Test(expected = AmountException::class)
    fun floatStylePrecisionIsRejected() {
        Money.toMinorUnits(BigDecimal("10.999"), "NGN")
    }

    @Test(expected = AmountException::class)
    fun negativeAmountIsRejected() {
        Money.toMinorUnits(BigDecimal("-1"), "NGN")
    }

    @Test
    fun redactorDropsPinAndPan() {
        val clean = Redactor.sanitize(
            mapOf(
                "requestId" to "req-1",
                "pin" to "1234",
                "pan" to "4111111111111111",
                "track2" to "secret",
                "cvv" to "123",
                "launchtoken" to "tok",
                "outcome" to "NOT_SUBMITTED",
                "notes" to "free text",
            ),
        )
        assertEquals("req-1", clean["requestId"])
        assertEquals("NOT_SUBMITTED", clean["outcome"])
        assertFalse(clean.values.any { it.contains("1234") || it.contains("4111") })
        assertFalse(clean.keys.any { it.contains("pin") || it.contains("pan") })
    }

    @Test
    fun sequenceCursorDoesNotCrossAGap() {
        val tracker = EventSequenceTracker()
        assertEquals(SequenceDecision.ACCEPTED, tracker.observe("a", 1))
        assertEquals(SequenceDecision.HELD_FOR_GAP, tracker.observe("c", 3))
        assertEquals(1L, tracker.highestContiguous)
        assertTrue(tracker.gapDetected)
        assertEquals(SequenceDecision.ACCEPTED, tracker.observe("b", 2))
        assertEquals(3L, tracker.highestContiguous)
        assertFalse(tracker.gapDetected)
        assertEquals(SequenceDecision.DUPLICATE, tracker.observe("a", 4))
    }

    @Test
    fun replayPageReportsGapAndCursor() {
        val events = listOf(
            SequencedEvent("a", 1, "REQUEST_SUBMITTED"),
            SequencedEvent("c", 3, "TRANSACTION_PROCESSING"),
        )
        val page = ReplayPager.page(events, 0, 10)
        assertTrue(page.replayGap)
        assertEquals(3L, page.nextSequenceCursor)
        assertFalse(page.hasMore)
        val limited = ReplayPager.page(events, 0, 1)
        assertTrue(limited.hasMore)
        assertEquals(1, limited.events.size)
    }

    @Test
    fun mandatoryPolicyOutranksEverything() {
        val resolved = ConfigurationPrecedence.resolve(
            "showAmount",
            ConfigLayers(
                builtin = mapOf("showAmount" to "true"),
                adminDefaults = mapOf("showAmount" to "true"),
                application = mapOf("showAmount" to "false"),
                transaction = mapOf("showAmount" to "false"),
                locks = setOf("showAmount"),
                mandatory = mapOf("showAmount" to "true"),
            ),
        )
        assertEquals("true", resolved.value)
        assertEquals("MANDATORY_POLICY", resolved.source)
    }

    @Test
    fun lockBlocksTransactionOverride() {
        val resolved = ConfigurationPrecedence.resolve(
            "processingText",
            ConfigLayers(
                builtin = mapOf("processingText" to "Processing"),
                adminDefaults = mapOf("processingText" to "Admin"),
                transaction = mapOf("processingText" to "Override"),
                locks = setOf("processingText"),
            ),
        )
        assertEquals("Admin", resolved.value)
        assertEquals("LOCK", resolved.source)
    }

    @Test
    fun missingPropertyStaysMissing() {
        val resolved = ConfigurationPrecedence.resolve("unknown", ConfigLayers())
        assertEquals(null, resolved.value)
        assertEquals("MISSING", resolved.source)
    }

    @Test
    fun explicitNullIsNotReplacedByALowerLayer() {
        val resolved = ConfigurationPrecedence.resolve(
            "logoUri",
            ConfigLayers(
                builtin = mapOf("logoUri" to "content://builtin"),
                application = mapOf("logoUri" to null),
            ),
        )
        assertEquals(null, resolved.value)
        assertEquals("APPLICATION", resolved.source)
    }

    @Test
    fun frozenSnapshotIgnoresLaterEdits() {
        val draft = mutableMapOf<String, String?>("processingText" to "Original")
        val frozen = SnapshotIsolation.freeze(draft).readOnly()
        draft["processingText"] = "Changed"
        assertEquals("Original", frozen["processingText"])
    }

    @Test
    fun ledgerReplaysIdenticalFingerprintAndConflictsOnChange() {
        val ledger = SubmissionLedger()
        val first = ledger.evaluate("req", "fp-a")
        val second = ledger.evaluate("req", "fp-a")
        val third = ledger.evaluate("req", "fp-b")
        assertTrue(first is IdempotencyDecision.AcceptNew)
        assertTrue(second is IdempotencyDecision.ReplayOriginal)
        assertTrue(third is IdempotencyDecision.Conflict)
    }

    @Test
    fun recoveryNeverAuthorizesAnotherFinancialRequest() {
        listOf("process-death", "callback-loss", "timeout", "countdown", "activity-closed").forEach { trigger ->
            assertFalse(RecoveryPolicy.mayCreateFinancialRequest(trigger))
        }
        assertEquals(8, RecoveryPolicy.steps().size)
    }

    @Test
    fun timeoutIsNotAuthoritative() {
        val error = IpcErrorNormalizer.fromClassName("kotlinx.coroutines.TimeoutCancellationException")
        assertEquals("CLIENT_TIMEOUT_NOT_AUTHORITATIVE", error.code)
        assertFalse(error.authoritative)
    }

    @Test
    fun connectedRequiresTrustSdkAndAllPlanes() {
        val ready = ConnectionObservation(
            installed = true,
            trustProvisioned = true,
            identityMatchesApprovedPin = true,
            entryBound = true,
            paymentBound = true,
            configurationBound = true,
            protocolNegotiated = true,
            sdkPresent = true,
            bindTimedOut = false,
            unauthorizedByService = false,
        )
        assertEquals(ConnectionState.CONNECTED, ConnectionDecider.decide(ready))
        assertEquals(ConnectionState.UNAUTHORIZED, ConnectionDecider.decide(ready.copy(trustProvisioned = false)))
        assertEquals(ConnectionState.CERTIFICATE_MISMATCH, ConnectionDecider.decide(ready.copy(identityMatchesApprovedPin = false)))
        assertEquals(ConnectionState.PARTIALLY_CONNECTED, ConnectionDecider.decide(ready.copy(sdkPresent = false, protocolNegotiated = false)))
        assertEquals(ConnectionState.NOT_INSTALLED, ConnectionDecider.decide(ready.copy(installed = false)))
        assertEquals(ConnectionState.DISCONNECTED, ConnectionDecider.decide(ready.copy(bindTimedOut = true)))
        assertEquals(ConnectionState.SERVICE_UNAVAILABLE, ConnectionDecider.decide(ready.copy(entryBound = false, paymentBound = false, configurationBound = false)))
    }

    @Test
    fun unsafePresentationIsRejectedLocally() {
        val problems = ConfigurationValidator.validate(
            ConfigurationCatalog.defaults() + mapOf(
                "showAmount" to "false",
                "failureText" to "Approved",
                "backgroundColor" to "not-a-color",
                "unknownKey" to "x",
            ),
        )
        assertTrue(problems.any { it.contains("Mandatory amount") })
        assertTrue(problems.any { it.contains("contradict") })
        assertTrue(problems.any { it.contains("#RRGGBB") })
        assertTrue(problems.any { it.contains("Unknown key") })
    }

    @Test
    fun blockedResultsAreNotPasses() {
        val summary = CoverageCalculator.summarize(listOf("PASS", "BLOCKED", "NOT_RUN", "FAIL"))
        assertEquals(1, summary.passed)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.blocked)
        assertEquals(2, summary.executed)
    }

    @Test
    fun reconciledContractMatchesSdkInventory() {
        val live = PublicContractCatalog.all.filter { it.availability != ContractAvailability.NOT_APPLICABLE }
        assertTrue(live.size >= 38)
        assertTrue(live.all {
            it.availability == ContractAvailability.IMPLEMENTED_AND_AVAILABLE ||
                it.availability == ContractAvailability.IMPLEMENTED_BUT_GATED
        })
        assertTrue(live.all { it.signature.startsWith("SDK_0.5.1-e32-lab ") })
        assertTrue(live.none { it.signature.contains("EXPECTED_UNVERIFIED") })
        assertTrue(live.all { QualificationCatalog.cases.any { case -> case.id == it.automatedTestId } })
        assertTrue(PublicContractCatalog.all.any {
            it.interfaceName == "QuickMic" &&
                it.availability == ContractAvailability.NOT_APPLICABLE &&
                it.environment == "FUTURE_INTEGRATION"
        })
        val paymentVersion = live.first { it.interfaceName == "IPaymentService" && it.methodName == "getProtocolVersion" }
        assertTrue(paymentVersion.signature.contains("int getProtocolVersion()"))
        assertEquals(AppBIdentity.EXPECTED_PAYMENT_PROTOCOL, paymentVersion.protocol)
        val entryVersion = live.first { it.interfaceName == "IEEManager" && it.methodName == "getProtocolVersion" }
        assertEquals("DOTROID_EE_ENTRY_IPC v1", entryVersion.protocol)
        val submit = live.first { it.methodName == "submitTransaction" }
        assertEquals(ContractAvailability.IMPLEMENTED_BUT_GATED, submit.availability)
        assertTrue(submit.signature.contains("submitTransaction(PaymentTransactionRequest request, IPaymentCallback callback)"))
        val replay = live.first { it.methodName == "replayEvents" }
        assertTrue(replay.signature.contains("replayEvents(String requestId, long afterSequenceExclusive, int maxEvents)"))
        val launch = live.first { it.methodName == "createPaymentLaunchDescriptor" }
        assertTrue(launch.signature.contains("createPaymentLaunchDescriptor(String requestId)"))
        val product = live.first { it.methodName == "createProductUiLaunchDescriptor" }
        assertTrue(product.signature.contains("createProductUiLaunchDescriptor(String surface)"))
        assertTrue(product.uiLocation.contains("SETTINGS") && product.uiLocation.contains("UPDATES"))
        assertEquals(46, ConfigurationCatalog.properties.size)
        assertEquals("APP_B_CONFIGURATION_SCHEMA_v1_46", ConfigurationCatalog.SOURCE)
        assertEquals(7, ConfigurationCatalog.UNSUPPORTED_LEGACY_APP_A_PROPERTIES.size)
        assertTrue(ConfigurationCatalog.UNSUPPORTED_LEGACY_APP_A_PROPERTIES.all { it.status == "NOT_SUPPORTED" })
        assertTrue(ConfigurationCatalog.properties.none { it.name == "logoUri" || it.name == "amountTextColor" })
        assertTrue(SdkArtifacts.PRESENT)
    }

    @Test
    fun requestFingerprintChangesWhenAmountChanges() {
        val base = sample()
        val changed = base.copy(amountMinor = base.amountMinor + 1)
        assertTrue(base.fingerprint() != changed.fingerprint())
    }

    private fun sample() = TransactionDraft(
        requestId = "req-1",
        correlationId = "cor-1",
        transactionType = "PURCHASE",
        amountMinor = 500000,
        currency = "NGN",
        merchantId = "m-1",
        terminalId = "t-1",
        primaryProcessor = "MOCK_PROCESSOR",
        secondaryProcessor = null,
        routingPolicy = "SAFE_ONLY",
        timeoutSeconds = 60,
        originalReference = null,
        clientReference = "client",
        description = "synthetic",
    )
}
