package com.dotroid.ee.integrationlab.model

object AppBIdentity {
    const val PACKAGE = "com.dotroid.ee"
    const val EXPECTED_PAYMENT_PROTOCOL = "DOTROID_PAYMENT_IPC v1.1"
    const val EXPECTED_ENTRY_PROTOCOL = "DOTROID_EE_ENTRY_IPC v1"
    const val ACTION_BIND_ENTRY = "com.dotroid.ee.action.BIND_EE_SERVICE"
    const val ACTION_BIND_PAYMENT = "com.dotroid.ee.action.BIND_PAYMENT_SERVICE"
    const val ACTION_BIND_CONFIGURATION = "com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE"
    const val ACTION_SETTINGS = "com.dotroid.ee.action.SETTINGS"
    const val ACTION_UPDATES = "com.dotroid.ee.action.UPDATES"

    val expectedBindActions = listOf(
        ACTION_BIND_ENTRY,
        ACTION_BIND_PAYMENT,
        ACTION_BIND_CONFIGURATION,
    )
}

enum class ExecutionMode {
    DEMO_SIMULATION,
    LAB_BINDER,
}

enum class ConnectionState {
    NOT_INSTALLED,
    DISCOVERING,
    VERIFYING_IDENTITY,
    CONNECTING,
    NEGOTIATING,
    CONNECTED,
    PARTIALLY_CONNECTED,
    DISCONNECTED,
    UNAUTHORIZED,
    CERTIFICATE_MISMATCH,
    UNSUPPORTED_PROTOCOL,
    SERVICE_UNAVAILABLE,
}

enum class ContractAvailability {
    IMPLEMENTED_AND_AVAILABLE,
    IMPLEMENTED_BUT_GATED,
    IMPLEMENTED_BUT_UNAUTHORIZED,
    IMPLEMENTED_BUT_UNQUALIFIED,
    DOCUMENTED_NOT_IMPLEMENTED,
    CONTRACT_MISMATCH,
    NOT_APPLICABLE,
}

enum class TestResultState {
    PASS,
    FAIL,
    BLOCKED,
    NOT_RUN,
    NOT_APPLICABLE,
}

enum class FinancialOutcome {
    APPROVED,
    DECLINED,
    CANCELLED,
    FAILED,
    PENDING,
    UNKNOWN_OUTCOME,
    NOT_SUBMITTED,
}

object SdkArtifacts {
    const val PAYMENT_API = "ee-payment-api"
    const val PAYMENT_CLIENT = "ee-payment-client"
    const val ENTRY_API = "ee-ipc-api"
    const val ENTRY_CLIENT = "ee-ipc-client"
    const val MAVEN_GROUP = "com.dotroid.ee"
    const val MAVEN_VERSION = "0.5.10-r7-lab"
    const val PRESENT = true
    const val ABSENCE_REASON = ""
    const val STATUS =
        "RESOLVED com.dotroid.ee:ee-payment-api/ee-payment-client/ee-ipc-api/ee-ipc-client:0.5.10-r7-lab " +
            "from dist/e2e-handover-r7/maven (payment-client AAR SHA-256 eeb03f80…)."
}
