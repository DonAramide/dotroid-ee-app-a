package com.dotroid.ee.integrationlab.model

enum class Plane {
    ENTRY,
    CONFIGURATION,
    PAYMENT,
}

enum class PlaneLinkState {
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
}

/**
 * Typed gateway failures. Messages carry plane names and SDK error codes only — never request
 * payloads, card data, keys or tokens.
 */
sealed class GatewayError(
    val code: String,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class PlaneNotConnected(val plane: Plane) :
        GatewayError("PLANE_NOT_CONNECTED", "$plane plane is not connected.")

    class BindTimeout(val plane: Plane) :
        GatewayError("BIND_TIMEOUT", "$plane plane bind timed out. This is not proof that App B did nothing.")

    class ServiceIdentityMismatch(val plane: Plane?, val detail: String) :
        GatewayError("SERVICE_IDENTITY_MISMATCH", "App B identity rejected${plane?.let { " on $it plane" } ?: ""}: $detail")

    class ProtocolMismatch(val plane: Plane, val detail: String) :
        GatewayError("PROTOCOL_MISMATCH", "$plane plane protocol rejected: $detail")

    class ServiceUnavailable(val plane: Plane?, val detail: String) :
        GatewayError("SERVICE_UNAVAILABLE", detail)

    class RemoteFailure(val plane: Plane, val detail: String, cause: Throwable? = null) :
        GatewayError("REMOTE_FAILURE", "$plane plane call failed: $detail", cause)

    /** A financial call may have reached App B but no definitive answer was received. */
    class OutcomeUnknown(val requestId: String, val detail: String, cause: Throwable? = null) :
        GatewayError("OUTCOME_UNKNOWN", "Outcome of $requestId is unknown ($detail). Query status before any new payment.", cause)

    class InvalidArgument(val detail: String) :
        GatewayError("INVALID_ARGUMENT", detail)
}
