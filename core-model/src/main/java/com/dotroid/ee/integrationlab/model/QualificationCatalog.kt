package com.dotroid.ee.integrationlab.model

enum class CaseKind {
    PACKAGE_INSTALLED,
    PACKAGE_ABSENT,
    WRONG_PACKAGE_ABSENT,
    CERTIFICATE_GATE,
    SERVICE_AVAILABLE,
    SERVICE_UNAVAILABLE,
    BLOCKED_NO_SDK,
    BLOCKED_NO_DEVICE,
    NOT_APPLICABLE_FUTURE,
    LOCAL_PRECEDENCE,
    LOCAL_IDEMPOTENCY,
    LOCAL_RECOVERY,
    LOCAL_REDACTION,
    LOCAL_SEQUENCE,
    LOCAL_SNAPSHOT,
    LOCAL_TRUST,
}

data class QualificationCase(
    val id: String,
    val group: String,
    val title: String,
    val requirement: String,
    val kind: CaseKind,
    val expected: String,
    val evidenceClass: String,
)

object QualificationCatalog {
    val cases: List<QualificationCase> = buildList {
        discovery()
        configuration()
        payment()
        idempotency()
        routing()
        events()
        launch()
        recovery()
        entry()
        ui()
        security()
        contracts()
    }

    private fun MutableList<QualificationCase>.addCase(
        id: String,
        group: String,
        title: String,
        requirement: String,
        kind: CaseKind,
        expected: String,
        evidenceClass: String = if (kind.name.startsWith("LOCAL")) "APP_A_POLICY" else "APP_B_RUNTIME",
    ) = add(QualificationCase(id, group, title, requirement, kind, expected, evidenceClass))

    private fun MutableList<QualificationCase>.discovery() {
        addCase("A-01", "A Discovery", "App B installed", "AC-02", CaseKind.PACKAGE_INSTALLED, "com.dotroid.ee is installed")
        addCase("A-02", "A Discovery", "App B absent", "AC-02", CaseKind.PACKAGE_ABSENT, "Package manager reports absence")
        addCase("A-03", "A Discovery", "Correct package identity", "AC-02", CaseKind.PACKAGE_INSTALLED, "Observed package is com.dotroid.ee")
        addCase("A-04", "A Discovery", "Incorrect package is not treated as App B", "AC-02", CaseKind.WRONG_PACKAGE_ABSENT, "com.dotroid.ee.incorrect is absent", "APP_A_RUNTIME")
        addCase("A-05", "A Discovery", "Approved certificate required before trust", "AC-02", CaseKind.CERTIFICATE_GATE, "Trust requires an approved pin")
        addCase("A-06", "A Discovery", "Observed certificate is not auto-trusted", "AC-16", CaseKind.LOCAL_TRUST, "Empty or non-matching pin does not connect", "APP_A_POLICY")
        addCase("A-07", "A Discovery", "Payment service available", "AC-04", CaseKind.SERVICE_AVAILABLE, "BIND_PAYMENT_SERVICE resolves")
        addCase("A-08", "A Discovery", "Service unavailable is reported", "AC-04", CaseKind.SERVICE_UNAVAILABLE, "Missing service is not shown as connected")
        addCase("A-09", "A Discovery", "Supported protocol negotiation", "AC-03", CaseKind.BLOCKED_NO_SDK, "Protocol negotiated through the public SDK")
        addCase("A-10", "A Discovery", "Unsupported protocol rejected", "AC-03", CaseKind.BLOCKED_NO_SDK, "Unsupported protocol is rejected by App B")
    }

    private fun MutableList<QualificationCase>.configuration() {
        listOf(
            "B-01" to "Schema discovery",
            "B-02" to "Effective configuration",
            "B-03" to "Valid configuration",
            "B-04" to "Invalid configuration",
            "B-05" to "Apply configuration",
            "B-06" to "Reset configuration",
            "B-07" to "Locked property",
            "B-08" to "Mandatory policy override",
            "B-09" to "Stale configuration version",
            "B-10" to "Configuration persistence",
            "B-11" to "Immutable transaction snapshot on App B",
        ).forEach { (id, title) ->
            addCase(id, "B Configuration", title, "AC-05", CaseKind.BLOCKED_NO_SDK, "App B configuration method returns an authoritative result")
        }
        addCase("B-12", "B Configuration", "Local precedence model", "AC-12", CaseKind.LOCAL_PRECEDENCE, "Mandatory policy outranks locks, overrides, and defaults")
        addCase("B-13", "B Configuration", "Local snapshot copy is immutable", "AC-13", CaseKind.LOCAL_SNAPSHOT, "A frozen copy does not follow later draft edits")
    }

    private fun MutableList<QualificationCase>.payment() {
        listOf(
            "C-01" to "Synthetic purchase approved",
            "C-02" to "Synthetic purchase declined",
            "C-03" to "Synthetic balance enquiry",
            "C-04" to "Synthetic cash withdrawal",
            "C-05" to "Synthetic refund",
            "C-06" to "Synthetic transfer",
            "C-07" to "Invalid amount",
            "C-08" to "Invalid currency",
            "C-09" to "Unsupported transaction type",
            "C-10" to "Missing required field",
            "C-11" to "Unauthorized merchant",
            "C-12" to "Unauthorized terminal",
            "C-13" to "Disabled payment gate",
        ).forEach { (id, title) ->
            addCase(id, "C Payment", title, "AC-06", CaseKind.BLOCKED_NO_SDK, "Authoritative synthetic result from App B")
        }
    }

    private fun MutableList<QualificationCase>.idempotency() {
        listOf(
            "D-01" to "Identical request submitted twice",
            "D-02" to "Same request ID with different amount",
            "D-03" to "Same request ID with different transaction type",
            "D-04" to "Same request ID with different merchant",
            "D-05" to "Concurrent duplicate submission",
            "D-06" to "Duplicate after configuration change",
            "D-07" to "Duplicate after reconnect",
            "D-08" to "Duplicate after App A recreation",
        ).forEach { (id, title) ->
            addCase(id, "D Idempotency", title, "AC-14", CaseKind.BLOCKED_NO_SDK, "App B returns the original transaction or a conflict")
        }
        addCase("D-00", "D Idempotency", "Local ledger blocks a changed replay", "AC-14", CaseKind.LOCAL_IDEMPOTENCY, "Same fingerprint replays; a changed fingerprint conflicts")
    }

    private fun MutableList<QualificationCase>.routing() {
        listOf(
            "E-01" to "Primary available",
            "E-02" to "Primary unavailable before submission",
            "E-03" to "Secondary eligible",
            "E-04" to "Secondary unavailable",
            "E-05" to "Primary definitively not submitted",
            "E-06" to "Primary definitively not processed",
            "E-07" to "Primary declined",
            "E-08" to "Primary approved",
            "E-09" to "Primary outcome unknown",
            "E-10" to "Unsafe fallback blocked",
            "E-11" to "EMV context reuse prohibited",
            "E-12" to "Fresh card interaction required",
        ).forEach { (id, title) ->
            addCase(id, "E Routing", title, "AC-20", CaseKind.BLOCKED_NO_SDK, "App B SAFE_ONLY decision is visible and App A does not route")
        }
    }

    private fun MutableList<QualificationCase>.events() {
        listOf(
            "F-01" to "Callback attached",
            "F-02" to "Callback registration denied",
            "F-03" to "Callback removed",
            "F-04" to "Duplicate event",
            "F-05" to "Event sequence gap",
            "F-06" to "Paginated replay",
            "F-07" to "Listener disconnect",
            "F-08" to "Slow listener",
            "F-09" to "Callback recovery",
            "F-10" to "Status recovery",
        ).forEach { (id, title) ->
            addCase(id, "F Events", title, "AC-08", CaseKind.BLOCKED_NO_SDK, "Authoritative callback or replay from App B")
        }
        addCase("F-00", "F Events", "Local sequence tracker holds gaps", "AC-09", CaseKind.LOCAL_SEQUENCE, "Cursor does not advance across a gap")
    }

    private fun MutableList<QualificationCase>.launch() {
        listOf(
            "G-01" to "Valid secure launch",
            "G-02" to "Expired capability",
            "G-03" to "Replayed capability",
            "G-04" to "Invalid ownership",
            "G-05" to "App B PAY Activity recreation",
            "G-06" to "Return to App A",
            "G-07" to "App A recreation while App B is visible",
            "G-08" to "Activity result without financial completion",
            "G-09" to "Capability delegation limits",
        ).forEach { (id, title) ->
            addCase(id, "G Launch", title, "AC-07", CaseKind.BLOCKED_NO_SDK, "Launch uses an App B issued descriptor")
        }
    }

    private fun MutableList<QualificationCase>.recovery() {
        listOf(
            "H-01" to "App A process death",
            "H-02" to "App B process death",
            "H-03" to "Binder disconnect",
            "H-04" to "App B service restart",
            "H-05" to "Callback loss",
            "H-06" to "Processor response loss",
            "H-07" to "Unknown financial outcome",
            "H-08" to "Recovery without duplicate execution",
        ).forEach { (id, title) ->
            addCase(id, "H Recovery", title, "AC-15", CaseKind.BLOCKED_NO_SDK, "Status is queried and no second financial request is created")
        }
        addCase("H-09", "H Recovery", "Device restart", "AC-18", CaseKind.BLOCKED_NO_DEVICE, "Authorized LAB device restart evidence")
        addCase("H-00", "H Recovery", "Local recovery never creates a financial request", "AC-15", CaseKind.LOCAL_RECOVERY, "mayCreateFinancialRequest is false for every trigger")
    }

    private fun MutableList<QualificationCase>.entry() {
        listOf(
            "I-01" to "Entry service discovery",
            "I-02" to "Entry protocol negotiation",
            "I-03" to "Synthetic session open",
            "I-04" to "Synthetic detection",
            "I-05" to "Cancellation",
            "I-06" to "Status",
            "I-07" to "Cleanup",
            "I-08" to "Session release",
            "I-09" to "Entry and payment privilege isolation",
            "I-10" to "Shared hardware arbitration",
        ).forEach { (id, title) ->
            addCase(id, "I Entry", title, "AC-04", CaseKind.BLOCKED_NO_SDK, "Entry plane responds through the public entry SDK")
        }
    }

    private fun MutableList<QualificationCase>.ui() {
        listOf(
            "J-01" to "App B SETTINGS opens",
            "J-02" to "App B PAY opens through secure launch",
            "J-03" to "App B UPDATES opens",
            "J-04" to "Background color changes",
            "J-05" to "Amount visibility changes",
            "J-06" to "Currency visibility changes",
            "J-07" to "Card image changes",
            "J-08" to "Insert card image changes",
            "J-09" to "Processing text changes",
            "J-10" to "Masked processing text",
            "J-11" to "Countdown visibility",
            "J-12" to "Result image visibility",
            "J-13" to "Return-to-caller behavior",
            "J-14" to "Mandatory status chrome",
            "J-15" to "Unknown outcome presentation",
            "J-16" to "Configuration snapshot consistency",
        ).forEach { (id, title) ->
            addCase(id, "J UI", title, "AC-21", CaseKind.BLOCKED_NO_DEVICE, "Cross-application observation of the real App B UI")
        }
    }

    private fun MutableList<QualificationCase>.security() {
        listOf(
            "S-01" to "ENTRY_ACCESS only",
            "S-02" to "PAYMENT_SUBMIT only",
            "S-03" to "PAYMENT_STATUS_READ only",
            "S-04" to "PAYMENT_EVENT_LISTEN only",
            "S-05" to "CONFIG_READ only",
            "S-06" to "CONFIG_WRITE",
            "S-07" to "Combined payment privileges",
            "S-08" to "Unauthorized caller",
            "S-09" to "Wrong signing identity",
            "S-10" to "Revoked identity",
            "S-11" to "Expired trust",
            "S-12" to "Cross-application transaction access",
            "S-13" to "Cross-application callback access",
            "S-14" to "Unauthorized configuration scope",
        ).forEach { (id, title) ->
            addCase(id, "S Security", title, "AC-16", CaseKind.BLOCKED_NO_SDK, "App B rejects the unauthorized combination")
        }
        addCase("S-00", "S Security", "Redaction drops sensitive keys", "AC-19", CaseKind.LOCAL_REDACTION, "PIN, PAN and secrets are absent from sanitized maps")
        addCase("S-15", "S Security", "QuickMic remains future", "AC-19", CaseKind.NOT_APPLICABLE_FUTURE, "No QuickMic cryptography is implemented", "NOT_APPLICABLE")
    }

    private fun MutableList<QualificationCase>.contracts() {
        PublicContractCatalog.all.filter { it.availability != ContractAvailability.NOT_APPLICABLE }.forEach { method ->
            addCase(
                method.automatedTestId,
                "Contract",
                "${method.interfaceName}.${method.methodName}",
                "AC-11",
                CaseKind.BLOCKED_NO_SDK,
                "Typed public SDK invocation",
            )
        }
        addCase("AUTO-QUICKMIC", "Contract", "QuickMic.capabilityStatus", "AC-19", CaseKind.NOT_APPLICABLE_FUTURE, "No contract to invoke", "NOT_APPLICABLE")
    }
}

data class CoverageSummary(
    val total: Int,
    val passed: Int,
    val failed: Int,
    val blocked: Int,
    val notRun: Int,
    val notApplicable: Int,
) {
    val executed: Int = passed + failed
}

object CoverageCalculator {
    fun summarize(results: List<String>): CoverageSummary {
        fun count(state: String) = results.count { it == state }
        return CoverageSummary(
            total = results.size,
            passed = count(TestResultState.PASS.name),
            failed = count(TestResultState.FAIL.name),
            blocked = count(TestResultState.BLOCKED.name),
            notRun = count(TestResultState.NOT_RUN.name),
            notApplicable = count(TestResultState.NOT_APPLICABLE.name),
        )
    }
}

data class PrivilegeRow(
    val id: String,
    val privileges: String,
    val expected: String,
    val status: String,
)

object PrivilegeMatrix {
    val rows: List<PrivilegeRow> = listOf(
        PrivilegeRow("S-01", "ENTRY_ACCESS", "Entry plane only. No payment submit.", "BLOCKED"),
        PrivilegeRow("S-02", "PAYMENT_SUBMIT", "Submit without implied event listen.", "BLOCKED"),
        PrivilegeRow("S-03", "PAYMENT_STATUS_READ", "Status without submit.", "BLOCKED"),
        PrivilegeRow("S-04", "PAYMENT_EVENT_LISTEN", "Events without submit.", "BLOCKED"),
        PrivilegeRow("S-05", "CONFIG_READ", "Read without write.", "BLOCKED"),
        PrivilegeRow("S-06", "CONFIG_WRITE", "Write still cannot pass locks or mandatory policy.", "BLOCKED"),
        PrivilegeRow("S-07", "PAYMENT_SUBMIT + PAYMENT_EVENT_LISTEN", "Callback submit requires both.", "BLOCKED"),
        PrivilegeRow("S-08", "none / untrusted package", "Rejected.", "BLOCKED"),
        PrivilegeRow("S-09", "valid package, wrong signer", "Rejected.", "BLOCKED"),
        PrivilegeRow("S-10", "revoked identity", "Rejected.", "BLOCKED"),
        PrivilegeRow("S-11", "expired trust", "Rejected.", "BLOCKED"),
        PrivilegeRow("S-12", "other LAB app transaction", "Isolated.", "BLOCKED"),
        PrivilegeRow("S-13", "other LAB app callback", "Isolated.", "BLOCKED"),
        PrivilegeRow("S-14", "unauthorized configuration scope", "Rejected.", "BLOCKED"),
    )
}

object QuickMicBoundary {
    const val STATUS = "NOT_AVAILABLE"
    const val CLASSIFICATION = "FUTURE_INTEGRATION"
    const val DETAIL = "No public QuickMic contract is linked. App A does not capture or reconstruct PINs."
}
