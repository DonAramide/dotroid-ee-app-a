package com.dotroid.ee.integrationlab.ipc

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.RemoteException
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticSink
import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.ConnectionDecider
import com.dotroid.ee.integrationlab.model.ConnectionObservation
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ExternalLaunchResult
import com.dotroid.ee.integrationlab.model.IpcDiagnostic
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PublicMethodRecord
import com.dotroid.ee.integrationlab.model.Redactor
import com.dotroid.ee.integrationlab.model.SdkArtifacts
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.PackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

class LabIntegrationGateway(
    private val context: Context,
    private val inspector: PackageInspector,
    private val resolver: ServiceResolver,
    private val trustProvider: () -> LabTrustConfiguration,
    private val diagnostics: DiagnosticSink,
    private val executionMode: ExecutionMode = ExecutionMode.LAB_BINDER,
) : IntegrationGateway {
    override val mode: ExecutionMode = executionMode
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val mutableConnection = MutableStateFlow(baseSnapshot("Not connected."))
    private val mutablePreview = MutableStateFlow(false)
    private val mutableLast = MutableStateFlow<Map<String, InvocationResult>>(emptyMap())
    private val mutableEvents = MutableSharedFlow<IpcDiagnostic>(extraBufferCapacity = 32)
    override val connection: StateFlow<ConnectionSnapshot> = mutableConnection.asStateFlow()
    override val preview: StateFlow<Boolean> = mutablePreview.asStateFlow()
    override val lastInvocations: StateFlow<Map<String, InvocationResult>> = mutableLast.asStateFlow()
    val diagnosticsFlow: SharedFlow<IpcDiagnostic> = mutableEvents.asSharedFlow()

    private val entryPlane = PlaneBinding(context) { onPlaneDied() }
    private val paymentPlane = PlaneBinding(context) { onPlaneDied() }
    private val configurationPlane = PlaneBinding(context) { onPlaneDied() }

    override suspend fun connect() {
        mutex.withLock {
            publish(mutableConnection.value.copy(state = ConnectionState.DISCOVERING, detail = "Checking package installation."))
            val observed = withContext(Dispatchers.IO) { inspector.inspect(AppBIdentity.PACKAGE) }
            if (!observed.installed) {
                entryPlane.unbind()
                paymentPlane.unbind()
                configurationPlane.unbind()
                publish(
                    baseSnapshot("App B package ${AppBIdentity.PACKAGE} is not installed.").copy(
                        state = ConnectionState.NOT_INSTALLED,
                        installed = false,
                    ),
                )
                return
            }
            publish(
                mutableConnection.value.copy(
                    state = ConnectionState.VERIFYING_IDENTITY,
                    installed = true,
                    versionName = observed.versionName,
                    versionCode = observed.versionCode,
                    certificateSha256 = observed.certificateSha256,
                    detail = "Comparing the signer with the approved LAB pin set. An observed fingerprint is not trusted automatically.",
                ),
            )
            val trust = trustProvider()
            val trusted = trust.matches(observed.certificateSha256)
            if (!trust.provisioned || !trusted) {
                val state = if (!trust.provisioned) ConnectionState.UNAUTHORIZED else ConnectionState.CERTIFICATE_MISMATCH
                publish(
                    mutableConnection.value.copy(
                        state = state,
                        certificateTrusted = false,
                        callerAuthorization = "REJECTED",
                        detail = if (!trust.provisioned) {
                            "LAB trust has no approved App B certificate. Connection stopped before bind."
                        } else {
                            "Signer does not match the approved LAB pin. Connection stopped before bind."
                        },
                    ),
                )
                return
            }
            publish(mutableConnection.value.copy(state = ConnectionState.CONNECTING, certificateTrusted = true, detail = "Binding the three public planes."))
            val entry = entryPlane.bind(AppBIdentity.ACTION_BIND_ENTRY)
            val payment = paymentPlane.bind(AppBIdentity.ACTION_BIND_PAYMENT)
            val configuration = configurationPlane.bind(AppBIdentity.ACTION_BIND_CONFIGURATION)
            publish(mutableConnection.value.copy(state = ConnectionState.NEGOTIATING, detail = "Bind finished. Protocol negotiation needs the public SDK."))
            val timedOut = listOf(entry, payment, configuration).any { it is PlaneBindOutcome.Timeout }
            val unauthorized = listOf(entry, payment, configuration).any { it is PlaneBindOutcome.Unauthorized }
            val boundCount = listOf(entry, payment, configuration).count { it is PlaneBindOutcome.Up }
            val observation = ConnectionObservation(
                installed = true,
                trustProvisioned = true,
                identityMatchesApprovedPin = true,
                entryBound = entry is PlaneBindOutcome.Up,
                paymentBound = payment is PlaneBindOutcome.Up,
                configurationBound = configuration is PlaneBindOutcome.Up,
                protocolNegotiated = false,
                sdkPresent = SdkArtifacts.PRESENT,
                bindTimedOut = timedOut && boundCount == 0,
                unauthorizedByService = unauthorized,
            )
            val state = ConnectionDecider.decide(observation)
            publish(
                mutableConnection.value.copy(
                    state = state,
                    transportAuthentic = boundCount > 0 && state != ConnectionState.UNAUTHORIZED,
                    paymentConnected = payment is PlaneBindOutcome.Up,
                    configurationConnected = configuration is PlaneBindOutcome.Up,
                    entryConnected = entry is PlaneBindOutcome.Up,
                    paymentDescriptor = (payment as? PlaneBindOutcome.Up)?.descriptor,
                    configurationDescriptor = (configuration as? PlaneBindOutcome.Up)?.descriptor,
                    entryDescriptor = (entry as? PlaneBindOutcome.Up)?.descriptor,
                    clientTimeoutNotAuthoritative = timedOut,
                    callerAuthorization = "CERTIFICATE_MATCH_PROTOCOL_UNVERIFIED",
                    lastConnectionEpochMs = System.currentTimeMillis(),
                    sdkStatus = "ARTIFACT_MISSING",
                    detail = "Identity matched. Planes up: $boundCount of 3. ${SdkArtifacts.ABSENCE_REASON}",
                ),
            )
        }
    }

    override suspend fun disconnect() = note("Disconnected. No financial request was created.")

    suspend fun note(detail: String) {
        mutex.withLock {
            entryPlane.unbind()
            paymentPlane.unbind()
            configurationPlane.unbind()
            publish(baseSnapshot(detail))
        }
    }

    override suspend fun invoke(method: PublicMethodRecord, fields: Map<String, String>): InvocationResult =
        blocked(method.interfaceName, method.methodName, fields)

    override suspend fun submit(draft: TransactionDraft): InvocationResult = blocked(
        "IPaymentService",
        "submitTransaction",
        mapOf(
            "requestId" to draft.requestId,
            "correlationId" to draft.correlationId,
            "transactionType" to draft.transactionType,
            "amountMinor" to draft.amountMinor.toString(),
            "currency" to draft.currency,
            "merchantId" to draft.merchantId,
            "terminalId" to draft.terminalId,
        ),
    )

    override suspend fun queryStatus(requestId: String): InvocationResult =
        blocked("IPaymentService", "getTransactionStatus", mapOf("requestId" to requestId))

    override suspend fun cancel(requestId: String): InvocationResult =
        blocked("IPaymentService", "cancelTransaction", mapOf("requestId" to requestId))

    override suspend fun replay(afterSequenceExclusive: Long, maxEvents: Int): InvocationResult = blocked(
        "IPaymentService",
        "replayEvents",
        mapOf("sequence" to afterSequenceExclusive.toString(), "maxEvents" to maxEvents.toString()),
    )

    override fun openExternal(action: String?): ExternalLaunchResult = ExternalLauncher.open(context, action)

    override fun setPreview(enabled: Boolean) {
        mutablePreview.value = enabled
    }

    private suspend fun blocked(interfaceName: String, methodName: String, fields: Map<String, String>): InvocationResult {
        val started = System.currentTimeMillis()
        val safe = Redactor.sanitize(fields)
        val result = InvocationResult(
            authoritative = false,
            category = "BLOCKED",
            errorCode = "SDK_ARTIFACT_MISSING",
            message = SdkArtifacts.ABSENCE_REASON,
            durationMs = 0,
            sanitized = safe + mapOf("outcome" to "NOT_SUBMITTED", "resultCategory" to "BLOCKED"),
        )
        val finished = System.currentTimeMillis()
        val diagnostic = IpcDiagnostic(
            invocationId = UUID.randomUUID().toString(),
            interfaceName = interfaceName,
            methodName = methodName,
            requestId = safe["requestId"],
            correlationId = safe["correlationId"],
            startedEpochMs = started,
            finishedEpochMs = finished,
            durationMs = finished - started,
            connectionState = mutableConnection.value.state.name,
            resultCategory = "BLOCKED",
            errorCode = "SDK_ARTIFACT_MISSING",
            sanitizedRequest = safe,
            sanitizedResponse = result.sanitized,
            callbackSequence = null,
            serviceInstanceId = null,
        )
        diagnostics.record(diagnostic)
        mutableEvents.tryEmit(diagnostic)
        mutableLast.value = mutableLast.value + ("$interfaceName.$methodName" to result.copy(durationMs = diagnostic.durationMs))
        return result.copy(durationMs = diagnostic.durationMs)
    }

    private fun onPlaneDied() {
        scope.launch {
            mutex.withLock {
                publish(
                    mutableConnection.value.copy(
                        state = ConnectionState.DISCONNECTED,
                        transportAuthentic = false,
                        paymentConnected = false,
                        configurationConnected = false,
                        entryConnected = false,
                        detail = "Binder death or disconnect. No replacement financial request was created.",
                    ),
                )
            }
        }
    }

    private fun publish(snapshot: ConnectionSnapshot) {
        mutableConnection.value = snapshot
    }

    private fun baseSnapshot(detail: String) = ConnectionSnapshot(
        state = ConnectionState.DISCONNECTED,
        executionMode = mode,
        detail = detail,
        sdkStatus = "ARTIFACT_MISSING",
        productionQualified = false,
    )
}

private sealed class PlaneBindOutcome {
    data class Up(val component: String?, val descriptor: String?) : PlaneBindOutcome()
    data object Unavailable : PlaneBindOutcome()
    data object Unauthorized : PlaneBindOutcome()
    data object Timeout : PlaneBindOutcome()
    data object Dead : PlaneBindOutcome()
}

private class PlaneBinding(
    private val context: Context,
    private val onDeath: () -> Unit,
) {
    private val lock = Any()
    private var connection: ServiceConnection? = null
    private var binder: IBinder? = null
    private var deathRecipient: IBinder.DeathRecipient? = null

    suspend fun bind(action: String): PlaneBindOutcome = withContext(Dispatchers.IO) {
        unbind()
        val deferred = CompletableDeferred<Pair<IBinder?, ComponentName?>>()
        val created = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (!deferred.isCompleted) deferred.complete(service to name)
            }

            override fun onServiceDisconnected(name: ComponentName?) = onDeath()

            override fun onBindingDied(name: ComponentName?) = onDeath()

            override fun onNullBinding(name: ComponentName?) {
                if (!deferred.isCompleted) deferred.complete(null to name)
            }
        }
        val intent = Intent(action).setPackage(AppBIdentity.PACKAGE)
        val accepted = try {
            context.bindService(intent, created, Context.BIND_AUTO_CREATE)
        } catch (_: SecurityException) {
            return@withContext PlaneBindOutcome.Unauthorized
        }
        if (!accepted) return@withContext PlaneBindOutcome.Unavailable
        synchronized(lock) { connection = created }
        val outcome = try {
            val (service, name) = withTimeout(8_000) { deferred.await() }
            if (service == null) {
                PlaneBindOutcome.Unavailable
            } else {
                val descriptor = try {
                    service.interfaceDescriptor
                } catch (_: RemoteException) {
                    null
                }
                val recipient = IBinder.DeathRecipient { onDeath() }
                val linked = try {
                    service.linkToDeath(recipient, 0)
                    true
                } catch (_: RemoteException) {
                    false
                }
                if (!linked) {
                    PlaneBindOutcome.Dead
                } else {
                    synchronized(lock) {
                        binder = service
                        deathRecipient = recipient
                    }
                    PlaneBindOutcome.Up(name?.flattenToString(), descriptor)
                }
            }
        } catch (_: TimeoutCancellationException) {
            PlaneBindOutcome.Timeout
        }
        if (outcome !is PlaneBindOutcome.Up) unbind()
        outcome
    }

    fun unbind() {
        val current: ServiceConnection?
        val currentBinder: IBinder?
        val currentDeath: IBinder.DeathRecipient?
        synchronized(lock) {
            current = connection
            currentBinder = binder
            currentDeath = deathRecipient
            connection = null
            binder = null
            deathRecipient = null
        }
        if (currentBinder != null && currentDeath != null) {
            try {
                currentBinder.unlinkToDeath(currentDeath, 0)
            } catch (_: Exception) {
            }
        }
        if (current != null) {
            try {
                context.unbindService(current)
            } catch (_: Exception) {
            }
        }
    }
}

object ExternalLauncher {
    fun open(context: Context, action: String?): ExternalLaunchResult {
        val launch = if (action == null) {
            context.packageManager.getLaunchIntentForPackage(AppBIdentity.PACKAGE)
        } else {
            Intent(action).setPackage(AppBIdentity.PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launch == null) {
            return ExternalLaunchResult(false, "App B is not installed. Open App B is unavailable.")
        }
        val resolved = launch.resolveActivity(context.packageManager) != null
        if (!resolved) {
            val name = action ?: "LAUNCHER"
            return ExternalLaunchResult(false, "$name does not resolve to an exported component. Marked unavailable.")
        }
        context.startActivity(launch)
        return ExternalLaunchResult(true, "Launch requested through the public action. App B still enforces its own checks.")
    }
}
