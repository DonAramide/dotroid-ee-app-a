package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.AdmissionRefusals
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane

/**
 * Protocol requirements of this Pay App build against the bound EE. Fail closed: an EE that is too
 * old is refused before anything is sent.
 */
object EeProtocolGate {
    /** Mandatory submission admission (EE v1.3). Below this the EE may accept a payment while obligations are open. */
    const val MIN_SUBMIT_PROTOCOL = 1003
    /** Reconciliation report and maker-checker synthetic attestation (EE v1.4). */
    const val MIN_RECONCILIATION_PROTOCOL = 1004
    /** Historical-evidence maker step (EE v1.5). */
    const val MIN_HISTORICAL_ATTESTATION_PROTOCOL = 1005
    /** Authenticated challenge + approval token (EE v1.6). */
    const val MIN_AUTHENTICATED_ATTESTATION_PROTOCOL = 1006

    fun submitRefusal(negotiatedProtocol: Int): GatewayError.ProtocolMismatch? =
        if (negotiatedProtocol >= MIN_SUBMIT_PROTOCOL) {
            null
        } else {
            GatewayError.ProtocolMismatch(
                Plane.PAYMENT,
                "EE negotiated protocol $negotiatedProtocol; this Pay App requires $MIN_SUBMIT_PROTOCOL " +
                    "(mandatory admission) or newer. Update the EE before taking payments.",
            )
        }

    private val ADMISSION_CODES = mapOf(
        2011 to AdmissionRefusals.UNRESOLVED_TRANSACTION_EXISTS,
        2012 to AdmissionRefusals.RECOVERY_REQUIRED,
        2013 to AdmissionRefusals.ADMISSION_CONFLICT,
        2014 to AdmissionRefusals.RECOVERY_AUTHORITY_UNAVAILABLE,
    )

    /** The v1.3 admission refusal a REJECTED submit carries, or null when it is another rejection. */
    fun admissionRefusal(resultCode: String?, errorCode: Int?, errorCategory: String?): String? {
        if (resultCode != "REJECTED") return null
        if (errorCategory != null && errorCategory in AdmissionRefusals.ALL) return errorCategory
        return errorCode?.let { ADMISSION_CODES[it] }
    }
}
