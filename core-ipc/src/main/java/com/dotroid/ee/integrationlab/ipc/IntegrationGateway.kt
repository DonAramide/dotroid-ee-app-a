package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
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
    fun openExternal(action: String?): ExternalLaunchResult
    fun setPreview(enabled: Boolean)
}

interface GatewayHost {
    val gateway: IntegrationGateway
    val clientRole: String
    val appVersionName: String
    val trust: LabTrustConfiguration
}
