from pathlib import Path

p = Path(r"D:\iips\dotroidEeApp\core-ipc\src\main\java\com\dotroid\ee\integrationlab\ipc\LabIntegrationGateway.kt")
t = p.read_text(encoding="utf-8")

if "import com.dotroid.ee.payment.PaymentErrorCodes" not in t:
    t = t.replace(
        "import com.dotroid.ee.payment.PaymentContract\n",
        "import com.dotroid.ee.payment.PaymentContract\nimport com.dotroid.ee.payment.PaymentErrorCodes\n",
    )

repls = [
    ("PaymentContract.ERROR_PAYMENTS_DISABLED", "PaymentErrorCodes.PAYMENTS_DISABLED"),
    ("caps.supportedProcessors.size", "caps.processors.size"),
    ("caps.syntheticExecutionAvailable", "caps.syntheticTestCapabilities.isNotEmpty()"),
    ("info.packageName", "info.servicePackage"),
    ("info.versionName", "info.serviceVersion"),
    ("neg.selectedProtocolVersion", "neg.negotiatedProtocolVersion"),
    ("submitted.error?.name", "submitted.error?.category"),
    ("snapshot.terminal", "snapshot.submissionCertainty"),
    ("op.error?.name ?: if (op.success) \"OK\" else \"CANCEL_FAILED\"", "if (op.success) \"OK\" else op.errorCode.toString()"),
    ("op.error?.message ?: \"cancel success=${op.success}\"", "op.errorMessage.ifBlank { \"cancel success=${op.success}\" }"),
    ("applied.error?.name", "applied.error?.category"),
    ("descriptor.launchToken.isNullOrBlank()", "descriptor.launchToken.isBlank()"),
    ("!descriptor.launchToken.isNullOrBlank()", "descriptor.launchToken.isNotBlank()"),
    ("event.correlationId", "event.transactionReference"),
    ("event.sequence", "event.eventSequence"),
    ("entry.currentServiceInfo()?.supportedCapabilities.orEmpty()", "entry.currentServiceInfo()?.supportedIpcCapabilities.orEmpty()"),
    ("health.health?.status", "health.health?.toString()"),
    ("match.adapterVersion ?: \"\"", "match.adapterVersion"),
    ("queried.session == null", "queried.snapshot == null"),
    ("queried.session!!", "queried.snapshot!!"),
    (
        "val started = session.startDetection(listOf(\"CONTACT\", \"CONTACTLESS\"))",
        "val started = session.startDetection(listOf(\"CONTACT\", \"CONTACTLESS\"), 10_000L)",
    ),
    (
        "@Volatile private var activeEntrySessionId: String? = null\n    @Volatile private var activeEntryServiceInstanceId: String? = null",
        "@Volatile private var activeEntrySessionId: String? = null\n    @Volatile private var activeEntryServiceInstanceId: String? = null\n    @Volatile private var activeEntrySession: com.dotroid.ee.ipc.client.EeClientSession? = null",
    ),
    (
        "activeEntrySessionId = opened.session!!.sessionId\n                    activeEntryServiceInstanceId = entry.currentServiceInstanceId()",
        "activeEntrySession = opened.session\n                    activeEntrySessionId = opened.session!!.sessionId\n                    activeEntryServiceInstanceId = entry.currentServiceInstanceId()",
    ),
    (
        "activeEntrySessionId = null\n                ok(\"success=${closed.success}\"",
        "activeEntrySession = null\n                activeEntrySessionId = null\n                ok(\"success=${closed.success}\"",
    ),
    (
        "interfaceName == \"IEntrySession\" -> {\n                val sessionId = activeEntrySessionId\n                    ?: error(\"No active entry session. Execute IEEManager.openEntrySession first.\")\n                val queried = entry.querySession(sessionId, activeEntryServiceInstanceId)\n                if (!queried.success || queried.snapshot == null) {\n                    return InvocationResult(true, \"FAIL\", \"NO_SESSION\", \"Active session handle unavailable\", 0)\n                }\n                val session = queried.snapshot!!",
        "interfaceName == \"IEntrySession\" -> {\n                val session = activeEntrySession\n                    ?: error(\"No active entry session. Execute IEEManager.openEntrySession first.\")",
    ),
    (
        "activeEntrySessionId = null\n                        ok(\"success=${released.success}\"",
        "activeEntrySession = null\n                        activeEntrySessionId = null\n                        ok(\"success=${released.success}\"",
    ),
    (
        "activeEntrySessionId = null\n        activeEntryServiceInstanceId = null\n    }",
        "activeEntrySessionId = null\n        activeEntryServiceInstanceId = null\n        activeEntrySession = null\n    }",
    ),
]

for a, b in repls:
    if a not in t:
        print("MISSING:", a[:80])
    else:
        t = t.replace(a, b)
        print("OK:", a[:60])

# Fix PAYMENTS_DISABLED dual check leftovers
t = t.replace(
    'submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED ||\n                    submitted.error?.category == "PAYMENTS_DISABLED"',
    "submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED",
)
t = t.replace(
    'submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED ||\n                        submitted.error?.category == "PAYMENTS_DISABLED"',
    "submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED",
)

p.write_text(t, encoding="utf-8")
print("written", p)
