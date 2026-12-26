package com.dotroid.ee.integrationlab.ipc

import android.content.Context
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticSink
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.DiscoveryFailure
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ExternalLaunchResult
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.PublicMethodRecord
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DemoIntegrationGateway(
    private val context: Context,
    private val diagnostics: DiagnosticSink,
) : IntegrationGateway {
    private val lab = LabIntegrationGateway(
        context = context,
        inspector = com.dotroid.ee.integrationlab.security.AndroidPackageInspector(context),
        resolver = com.dotroid.ee.integrationlab.security.ServiceResolver(context),
        trustProvider = { com.dotroid.ee.integrationlab.model.LabTrustConfiguration() },
        diagnostics = diagnostics,
        executionMode = ExecutionMode.DEMO_SIMULATION,
    )
    override val mode: ExecutionMode = ExecutionMode.DEMO_SIMULATION
    override val connection: StateFlow<ConnectionSnapshot> = lab.connection
    override val preview: StateFlow<Boolean> = lab.preview
    override val lastInvocations: StateFlow<Map<String, InvocationResult>> = lab.lastInvocations

    override suspend fun connect() {
        lab.note("DEMO SIMULATION. No Binder connection was opened and no financial request was sent.")
    }

    override suspend fun disconnect() {
        lab.note("DEMO SIMULATION disconnected. No financial request was sent.")
    }

    override suspend fun invoke(method: PublicMethodRecord, fields: Map<String, String>): InvocationResult =
        illustrative(method.interfaceName, method.methodName)

    override suspend fun submit(draft: TransactionDraft): InvocationResult =
        illustrative("IPaymentService", "submitTransaction").copy(submitDisposition = SubmitDisposition.NOT_SENT)

    override suspend fun queryStatus(requestId: String): InvocationResult = illustrative("IPaymentService", "getTransactionStatus")

    override suspend fun discoverUnresolved(): EeDiscoveryOutcome =
        EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, "DEMO_NO_BINDER")

    override suspend fun cancel(requestId: String): InvocationResult = illustrative("IPaymentService", "cancelTransaction")

    override suspend fun replay(afterSequenceExclusive: Long, maxEvents: Int): InvocationResult =
        illustrative("IPaymentService", "replayEvents")

    override suspend fun launchProductUi(surface: String): ExternalLaunchResult = ExternalLaunchResult(
        launched = false,
        message = "DEMO SIMULATION does not open Binder connections. $surface was not launched (DEMO_NO_BINDER).",
    )

    override fun openExternal(action: String?): ExternalLaunchResult = ExternalLauncher.open(context, action)

    override fun setPreview(enabled: Boolean) = lab.setPreview(enabled)

    override suspend fun effectiveConfiguration(scope: String): String? = null

    private fun illustrative(interfaceName: String, methodName: String): InvocationResult = InvocationResult(
        authoritative = false,
        category = "BLOCKED",
        errorCode = "DEMO_NO_BINDER",
        message = "DEMO SIMULATION does not open Binder connections. Public SDK artifacts are present, but the demo flavor must not bind. $interfaceName.$methodName was not sent.",
        durationMs = 0,
        sanitized = mapOf(
            "interfaceName" to interfaceName,
            "methodName" to methodName,
            "outcome" to "NOT_SUBMITTED",
            "resultCategory" to "BLOCKED",
            "connectionState" to ConnectionState.DISCONNECTED.name,
        ),
    )
}
