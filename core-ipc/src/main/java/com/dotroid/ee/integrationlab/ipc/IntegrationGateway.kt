package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.AttestationStepResult
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ExternalLaunchResult
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PublicMethodRecord
import com.dotroid.ee.integrationlab.model.TransactionDraft
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface IntegrationGateway {
    val mode: ExecutionMode
    val connection: StateFlow<ConnectionSnapshot>
    val preview: StateFlow<Boolean>
    val lastInvocations: StateFlow<Map<String, InvocationResult>>
    suspend fun connect()
    suspend fun disconnect()
    suspend fun invoke(method: PublicMethodRecord, fields: Map<String, String>): InvocationResult
    suspend fun submit(draft: TransactionDraft): InvocationResult
    suspend fun queryStatus(requestId: String): InvocationResult
    /** EE protocol 1002 discovery of this app's unresolved transactions. Returns Failed, never empty, when unsure. */
    suspend fun discoverUnresolved(): EeDiscoveryOutcome
    suspend fun cancel(requestId: String): InvocationResult
    suspend fun replay(afterSequenceExclusive: Long, maxEvents: Int): InvocationResult
    suspend fun launchProductUi(surface: String): ExternalLaunchResult
    /** Retrieves the authoritative non-financial action result for the last launched request. */
    suspend fun recoverProductUiResult(): ExternalLaunchResult? = null
    fun openExternal(action: String?): ExternalLaunchResult
    fun setPreview(enabled: Boolean)

    /**
     * Operator Reconnect. Keeps live planes; when any plane's binder is dead or missing it falls back
     * to a full unbind and bind (trust re-verified). Never issues a financial call.
     */
    suspend fun reconnect() {
        disconnect()
        connect()
    }

    /**
     * After an ACCEPTED submit: opens the card-entry session with operationId = [correlationId] so the
     * EE PAY screen binds to it, starts detection and launches the EE PAY screen through the engine
     * launch descriptor. Non-financial; a failure never changes the payment's recorded state.
     */
    suspend fun beginCardEntry(requestId: String, correlationId: String): InvocationResult =
        InvocationResult(false, "NOT_APPLICABLE", "CARD_ENTRY_UNAVAILABLE", "No card entry in this mode.", 0)

    /** Releases the card-entry session opened for [correlationId], if it is still open. */
    suspend fun releaseCardEntry(correlationId: String, reason: String) = Unit

    /** EE protocol 1004 read-only reconciliation report of this app's unresolved records. */
    suspend fun reconciliationReport(): ReconciliationOutcome =
        ReconciliationOutcome.Failed("UNSUPPORTED", "No EE reconciliation in this mode.")

    /** Maker step (journal-proven synthetic attestation). Records a pending request at the EE only. */
    suspend fun requestSyntheticAttestation(requestIds: List<String>, evidenceRef: String, makerId: String): AttestationStepResult =
        AttestationStepResult(false, null, "UNSUPPORTED", "No EE attestation in this mode.")

    /** Maker step (R6 historical evidence, EE protocol 1005). Records a pending request at the EE only. */
    suspend fun requestHistoricalEvidenceAttestation(
        requestIds: List<String>,
        creatingApkSha256: String,
        assessmentSha256: String,
        perRequestEvidenceSha256: String,
        makerId: String,
    ): AttestationStepResult = AttestationStepResult(false, null, "UNSUPPORTED", "No EE attestation in this mode.")

    /** Checker step; the EE requires a checker different from the maker. */
    suspend fun approveSyntheticAttestation(pendingRequestId: String, checkerId: String): AttestationStepResult =
        AttestationStepResult(false, null, "UNSUPPORTED", "No EE attestation in this mode.")

    /** Protocol 1006: ask the EE for a challenge. [AttestationStepResult.detail] is the challenge JSON. */
    suspend fun requestAttestationChallenge(
        requestIds: List<String>,
        reason: String,
        creatingApkSha256: String,
        assessmentSha256: String,
        perRequestEvidenceSha256: String,
    ): AttestationStepResult = AttestationStepResult(false, null, "UNSUPPORTED", "No EE attestation in this mode.")

    /** Protocol 1006: submit a Quasar-signed approval token. */
    suspend fun submitAttestationApprovalToken(token: String): AttestationStepResult =
        AttestationStepResult(false, null, "UNSUPPORTED", "No EE attestation in this mode.")

    /** Read-only EE configuration. Pay App never writes financial assignment fields. */
    suspend fun effectiveConfiguration(scope: String): String? = null
}

interface GatewayHost {
    val gateway: IntegrationGateway
    val clientRole: String
    val appVersionName: String
    val trust: LabTrustConfiguration
}
