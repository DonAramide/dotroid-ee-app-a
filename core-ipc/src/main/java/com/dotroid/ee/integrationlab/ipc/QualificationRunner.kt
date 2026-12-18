package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.CaseKind
import com.dotroid.ee.integrationlab.model.ConfigLayers
import com.dotroid.ee.integrationlab.model.ConfigurationPrecedence
import com.dotroid.ee.integrationlab.model.ConnectionDecider
import com.dotroid.ee.integrationlab.model.ConnectionObservation
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.EventSequenceTracker
import com.dotroid.ee.integrationlab.model.IdempotencyDecision
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.QualificationCase
import com.dotroid.ee.integrationlab.model.RecoveryPolicy
import com.dotroid.ee.integrationlab.model.Redactor
import com.dotroid.ee.integrationlab.model.SdkArtifacts
import com.dotroid.ee.integrationlab.model.SequenceDecision
import com.dotroid.ee.integrationlab.model.SnapshotIsolation
import com.dotroid.ee.integrationlab.model.SubmissionLedger
import com.dotroid.ee.integrationlab.model.TestResultState
import com.dotroid.ee.integrationlab.security.PackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class ExecutedCase(
    val case: QualificationCase,
    val result: TestResultState,
    val actual: String,
    val durationMs: Long,
)

class QualificationRunner(
    private val inspector: PackageInspector,
    private val resolver: ServiceResolver,
    private val trust: LabTrustConfiguration,
) {
    suspend fun run(cases: List<QualificationCase>): List<ExecutedCase> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ExecutedCase>()
        for (case in cases) {
            if (!coroutineContext.isActive) break
            val started = System.nanoTime()
            val (state, actual) = execute(case)
            val duration = (System.nanoTime() - started) / 1_000_000
            results += ExecutedCase(case, state, actual, duration)
        }
        results
    }

    private fun execute(case: QualificationCase): Pair<TestResultState, String> = when (case.kind) {
        CaseKind.PACKAGE_INSTALLED -> {
            val observed = inspector.inspect(AppBIdentity.PACKAGE)
            if (observed.installed) {
                TestResultState.PASS to "Installed ${observed.versionName} (${observed.versionCode})."
            } else {
                TestResultState.BLOCKED to "Precondition failed: ${AppBIdentity.PACKAGE} is not installed."
            }
        }
        CaseKind.PACKAGE_ABSENT -> {
            val observed = inspector.inspect(AppBIdentity.PACKAGE)
            if (!observed.installed) {
                TestResultState.PASS to "Package manager reports that ${AppBIdentity.PACKAGE} is absent."
            } else {
                TestResultState.BLOCKED to "Absence fixture is not applicable because App B is installed."
            }
        }
        CaseKind.WRONG_PACKAGE_ABSENT -> {
            val observed = inspector.inspect("com.dotroid.ee.incorrect")
            if (!observed.installed) {
                TestResultState.PASS to "The incorrect package was not treated as App B."
            } else {
                TestResultState.FAIL to "An unexpected package com.dotroid.ee.incorrect is installed."
            }
        }
        CaseKind.CERTIFICATE_GATE -> {
            val observed = inspector.inspect(AppBIdentity.PACKAGE)
            when {
                !observed.installed -> TestResultState.BLOCKED to "App B is not installed, so its signer was not read."
                !trust.provisioned -> TestResultState.BLOCKED to "No approved pin is configured. Observed fingerprint was not stored as trusted."
                trust.matches(observed.certificateSha256) -> TestResultState.PASS to "Observed signer matches an approved LAB pin."
                else -> TestResultState.FAIL to "Observed signer does not match the approved LAB pin."
            }
        }
        CaseKind.SERVICE_AVAILABLE -> serviceCase(expectAvailable = true)
        CaseKind.SERVICE_UNAVAILABLE -> serviceCase(expectAvailable = false)
        CaseKind.BLOCKED_NO_SDK -> if (SdkArtifacts.PRESENT) {
            TestResultState.PASS to "Public SDK artifacts resolved (${SdkArtifacts.MAVEN_GROUP}:${SdkArtifacts.MAVEN_VERSION})."
        } else {
            TestResultState.BLOCKED to "Public SDK artifacts are not resolved."
        }
        CaseKind.BLOCKED_NO_DEVICE -> TestResultState.BLOCKED to
            "No authorized device observation was recorded. UI Automator evidence is not claimed."
        CaseKind.NOT_APPLICABLE_FUTURE -> TestResultState.NOT_APPLICABLE to
            "QuickMic has no public contract. No PIN cryptography was added."
        CaseKind.LOCAL_PRECEDENCE -> localPrecedence()
        CaseKind.LOCAL_IDEMPOTENCY -> localIdempotency()
        CaseKind.LOCAL_RECOVERY -> {
            val allowed = listOf("process-death", "timeout", "callback-loss", "countdown").any {
                RecoveryPolicy.mayCreateFinancialRequest(it)
            }
            if (allowed) TestResultState.FAIL to "Recovery policy allowed a new financial request."
            else TestResultState.PASS to "Local recovery policy refuses every automatic financial resubmit. This is not App B proof."
        }
        CaseKind.LOCAL_REDACTION -> {
            val clean = Redactor.sanitize(mapOf("requestId" to "r", "pin" to "1234", "pan" to "4111111111111111"))
            if (clean["requestId"] == "r" && clean.size == 1) {
                TestResultState.PASS to "Sensitive keys were dropped. This is client redaction, not App B proof."
            } else {
                TestResultState.FAIL to "Redaction retained unexpected fields: ${clean.keys}."
            }
        }
        CaseKind.LOCAL_SEQUENCE -> {
            val tracker = EventSequenceTracker()
            tracker.observe("a", 1)
            tracker.observe("c", 3)
            val held = tracker.highestContiguous == 1L && tracker.gapDetected
            val filled = tracker.observe("b", 2) == SequenceDecision.ACCEPTED && tracker.highestContiguous == 3L
            if (held && filled) TestResultState.PASS to "Gap held the cursor until sequence 2 arrived."
            else TestResultState.FAIL to "Sequence tracker advanced across a gap."
        }
        CaseKind.LOCAL_SNAPSHOT -> {
            val draft = mutableMapOf<String, String?>("processingText" to "Original")
            val frozen = SnapshotIsolation.freeze(draft).readOnly()
            draft["processingText"] = "Changed"
            if (frozen["processingText"] == "Original") {
                TestResultState.PASS to "Local frozen copy stayed unchanged. App B snapshot behaviour is still blocked."
            } else TestResultState.FAIL to "Frozen copy changed with the draft."
        }
        CaseKind.LOCAL_TRUST -> {
            val rejected = ConnectionDecider.decide(trustedObservation().copy(trustProvisioned = false))
            val mismatch = ConnectionDecider.decide(trustedObservation().copy(identityMatchesApprovedPin = false))
            if (rejected == ConnectionState.UNAUTHORIZED && mismatch == ConnectionState.CERTIFICATE_MISMATCH) {
                TestResultState.PASS to "Unprovisioned trust and a pin mismatch both stop before CONNECTED."
            } else TestResultState.FAIL to "Connection decider trusted an unapproved signer."
        }
    }

    private fun serviceCase(expectAvailable: Boolean): Pair<TestResultState, String> {
        val observed = inspector.inspect(AppBIdentity.PACKAGE)
        if (!observed.installed) {
            return TestResultState.BLOCKED to "App B is not installed, so service availability was not observed."
        }
        val resolved = AppBIdentity.expectedBindActions.count { resolver.resolves(it, AppBIdentity.PACKAGE) }
        return if (expectAvailable) {
            if (resolved == AppBIdentity.expectedBindActions.size) {
                TestResultState.PASS to "All three expected bind actions resolve. Actions are still unverified against AIDL."
            } else {
                TestResultState.FAIL to "$resolved of 3 expected bind actions resolved."
            }
        } else if (resolved == 0) {
            TestResultState.PASS to "None of the expected bind actions resolved."
        } else {
            TestResultState.BLOCKED to "Services resolved, so the unavailable fixture does not apply."
        }
    }

    private fun localPrecedence(): Pair<TestResultState, String> {
        val resolved = ConfigurationPrecedence.resolve(
            "showAmount",
            ConfigLayers(
                builtin = mapOf("showAmount" to "false"),
                application = mapOf("showAmount" to "false"),
                transaction = mapOf("showAmount" to "false"),
                locks = setOf("showAmount"),
                mandatory = mapOf("showAmount" to "true"),
            ),
        )
        return if (resolved.value == "true" && resolved.source == "MANDATORY_POLICY") {
            TestResultState.PASS to "Local model kept mandatory disclosure. App B enforcement is still blocked."
        } else {
            TestResultState.FAIL to "Precedence returned ${resolved.value} from ${resolved.source}."
        }
    }

    private fun localIdempotency(): Pair<TestResultState, String> {
        val ledger = SubmissionLedger()
        val first = ledger.evaluate("same", "fp")
        val replay = ledger.evaluate("same", "fp")
        val conflict = ledger.evaluate("same", "other")
        return if (first is IdempotencyDecision.AcceptNew && replay is IdempotencyDecision.ReplayOriginal && conflict is IdempotencyDecision.Conflict) {
            TestResultState.PASS to "Local ledger replays an identical fingerprint and conflicts on a change. App B idempotency is still blocked."
        } else {
            TestResultState.FAIL to "Local ledger did not distinguish replay from conflict."
        }
    }

    private fun trustedObservation() = ConnectionObservation(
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
}
