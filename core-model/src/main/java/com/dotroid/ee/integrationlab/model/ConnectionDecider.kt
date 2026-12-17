package com.dotroid.ee.integrationlab.model

data class ConnectionObservation(
    val installed: Boolean,
    val trustProvisioned: Boolean,
    val identityMatchesApprovedPin: Boolean,
    val entryBound: Boolean,
    val paymentBound: Boolean,
    val configurationBound: Boolean,
    val protocolNegotiated: Boolean,
    val sdkPresent: Boolean,
    val bindTimedOut: Boolean,
    val unauthorizedByService: Boolean,
)

object ConnectionDecider {
    fun decide(observation: ConnectionObservation): ConnectionState {
        if (!observation.installed) return ConnectionState.NOT_INSTALLED
        if (!observation.trustProvisioned || observation.unauthorizedByService) {
            return ConnectionState.UNAUTHORIZED
        }
        if (!observation.identityMatchesApprovedPin) return ConnectionState.CERTIFICATE_MISMATCH
        if (observation.bindTimedOut) return ConnectionState.DISCONNECTED
        val bound = listOf(
            observation.entryBound,
            observation.paymentBound,
            observation.configurationBound,
        ).count { it }
        if (bound == 0) return ConnectionState.SERVICE_UNAVAILABLE
        if (bound < 3 || !observation.sdkPresent || !observation.protocolNegotiated) {
            return ConnectionState.PARTIALLY_CONNECTED
        }
        return ConnectionState.CONNECTED
    }
}
