package com.dotroid.ee.integrationlab.model

data class ConnectionSnapshot(
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val executionMode: ExecutionMode,
    val transportAuthentic: Boolean = false,
    val detail: String = "Not connected.",
    val packageName: String = AppBIdentity.PACKAGE,
    val installed: Boolean = false,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val certificateSha256: List<String> = emptyList(),
    val certificateTrusted: Boolean = false,
    val paymentProtocol: String? = null,
    val entryProtocol: String? = null,
    val paymentConnected: Boolean = false,
    val configurationConnected: Boolean = false,
    val entryConnected: Boolean = false,
    val paymentDescriptor: String? = null,
    val configurationDescriptor: String? = null,
    val entryDescriptor: String? = null,
    val serviceInstanceId: String? = null,
    val environment: String = "LAB",
    val syntheticAvailable: Boolean? = null,
    val productionQualified: Boolean = false,
    val paymentGateOpen: Boolean? = null,
    val processorCount: Int? = null,
    val lastConnectionEpochMs: Long? = null,
    val lastSuccessfulCallEpochMs: Long? = null,
    val callerAuthorization: String = "NOT_EVALUATED",
    val sdkStatus: String = "ARTIFACT_MISSING",
    val clientTimeoutNotAuthoritative: Boolean = false,
    val planeLinks: Map<Plane, PlaneLinkState> = emptyMap(),
) {
    fun link(plane: Plane): PlaneLinkState = planeLinks[plane] ?: PlaneLinkState.DISCONNECTED
}

data class PublicMethodRecord(
    val interfaceName: String,
    val methodName: String,
    val signature: String,
    val plane: String,
    val requestType: String,
    val responseType: String,
    val privilege: String,
    val ownership: String,
    val protocol: String,
    val environment: String,
    val availability: ContractAvailability,
    val positiveTestId: String,
    val negativeTestId: String,
    val recoveryTestId: String,
    val uiLocation: String,
    val automatedTestId: String,
    val notes: String,
) {
    val key: String = "$interfaceName.$methodName"
}

data class InvocationResult(
    val authoritative: Boolean,
    val category: String,
    val errorCode: String?,
    val message: String,
    val durationMs: Long,
    val sanitized: Map<String, String> = emptyMap(),
    val error: GatewayError? = null,
    val submitDisposition: SubmitDisposition? = null,
    val paymentStatus: PaymentStatusObservation? = null,
)

data class IpcDiagnostic(
    val invocationId: String,
    val interfaceName: String,
    val methodName: String,
    val requestId: String?,
    val correlationId: String?,
    val startedEpochMs: Long,
    val finishedEpochMs: Long,
    val durationMs: Long,
    val connectionState: String,
    val resultCategory: String,
    val errorCode: String?,
    val sanitizedRequest: Map<String, String>,
    val sanitizedResponse: Map<String, String>,
    val callbackSequence: Long?,
    val serviceInstanceId: String?,
)

data class ExternalLaunchResult(
    val launched: Boolean,
    val message: String,
)

data class PackageObservation(
    val packageName: String,
    val installed: Boolean,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val certificateSha256: List<String> = emptyList(),
)

data class LabTrustConfiguration(
    val approvedCertificateSha256: Set<String> = emptySet(),
) {
    val provisioned: Boolean = approvedCertificateSha256.isNotEmpty()

    fun matches(observed: List<String>): Boolean {
        if (!provisioned) return false
        val approved = approvedCertificateSha256.map { normalizeFingerprint(it) }.toSet()
        return observed.any { fingerprint -> normalizeFingerprint(fingerprint) in approved }
    }

    companion object {
        fun normalizeFingerprint(value: String): String =
            value.trim().lowercase().replace(":", "").replace(" ", "")
    }
}
