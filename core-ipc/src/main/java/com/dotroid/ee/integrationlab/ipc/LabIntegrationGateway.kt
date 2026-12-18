package com.dotroid.ee.integrationlab.ipc

import android.content.Context
import android.content.Intent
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
import com.dotroid.ee.ipc.client.AndroidEeServiceConnector
import com.dotroid.ee.ipc.client.EeConnectionState
import com.dotroid.ee.ipc.client.EeIpcClient
import com.dotroid.ee.payment.ConfigDocument
import com.dotroid.ee.payment.PaymentContract
import com.dotroid.ee.payment.PaymentErrorCodes
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.ConfigurationClient
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.PaymentClientConfig
import com.dotroid.ee.payment.client.PaymentClientException
import com.dotroid.ee.payment.client.toProductUiIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import org.json.JSONObject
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

    @Volatile private var paymentClient: PaymentClient? = null
    @Volatile private var configurationClient: ConfigurationClient? = null
    @Volatile private var entryClient: EeIpcClient? = null
    @Volatile private var activeEntrySessionId: String? = null
    @Volatile private var activeEntryServiceInstanceId: String? = null
    @Volatile private var activeEntrySession: com.dotroid.ee.ipc.client.EeClientSession? = null

    override suspend fun connect() {
        mutex.withLock {
            if (mode == ExecutionMode.DEMO_SIMULATION) {
                publish(baseSnapshot("DEMO SIMULATION. No Binder connection was opened."))
                return
            }
            publish(mutableConnection.value.copy(state = ConnectionState.DISCOVERING, detail = "Checking package installation."))
            val observed = withContext(Dispatchers.IO) { inspector.inspect(AppBIdentity.PACKAGE) }
            if (!observed.installed) {
                tearDownClients()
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
                    detail = "Comparing the signer with the approved LAB pin set.",
                ),
            )
            val trust = trustProvider()
            val trusted = trust.matches(observed.certificateSha256)
            if (!trust.provisioned || !trusted) {
                tearDownClients()
                val state = if (!trust.provisioned) ConnectionState.UNAUTHORIZED else ConnectionState.CERTIFICATE_MISMATCH
                publish(
                    mutableConnection.value.copy(
                        state = state,
                        certificateTrusted = false,
                        callerAuthorization = "REJECTED",
                        sdkStatus = SdkArtifacts.STATUS,
                        detail = if (!trust.provisioned) {
                            "LAB trust has no approved App B certificate. Connection stopped before bind."
                        } else {
                            "Signer does not match the approved LAB pin. Connection stopped before bind."
                        },
                    ),
                )
                return
            }
            publish(
                mutableConnection.value.copy(
                    state = ConnectionState.CONNECTING,
                    certificateTrusted = true,
                    detail = "Binding payment, configuration and entry planes through the genuine SDK.",
                    sdkStatus = SdkArtifacts.STATUS,
                ),
            )
            tearDownClients()
            val pins = trust.approvedCertificateSha256
            val payConfig = PaymentClientConfig(
                expectedPackage = AppBIdentity.PACKAGE,
                expectedCertSha256Pins = pins,
                clientInstanceId = "app-a-${UUID.randomUUID()}",
            )
            val payment = PaymentClient(context.applicationContext, payConfig)
            val configuration = ConfigurationClient(context.applicationContext, payConfig)
            val entry = EeIpcClient(AndroidEeServiceConnector(context.applicationContext))
            payment.addDeathListener { onPlaneDied() }

            var paymentUp = false
            var configurationUp = false
            var entryUp = false
            var protocolOk = false
            var unauthorized = false
            var timedOut = false
            var paymentDescriptor: String? = null
            var configurationDescriptor: String? = null
            var entryDescriptor: String? = null
            var serviceInstanceId: String? = null
            var paymentProtocol: String? = null
            var entryProtocol: String? = null
            var paymentGateOpen: Boolean? = null
            var processorCount: Int? = null
            var syntheticAvailable: Boolean? = null
            var productionQualified = false
            var callerAuthorization = "CERTIFICATE_MATCH"

            publish(mutableConnection.value.copy(state = ConnectionState.NEGOTIATING, detail = "Negotiating protocols on typed clients."))
            withContext(Dispatchers.IO) {
                try {
                    paymentUp = payment.connect()
                    if (paymentUp) {
                        paymentClient = payment
                        val info = payment.getServiceInfo()
                        paymentProtocol = "DOTROID_PAYMENT_IPC ${info.protocolVersion}"
                        paymentDescriptor = "IPaymentService"
                        protocolOk = true
                        val caps = runCatching { payment.getCapabilities() }.getOrNull()
                        if (caps != null) {
                            paymentGateOpen = !caps.paymentsDisabled
                            processorCount = caps.processors.size
                            syntheticAvailable = caps.syntheticTestCapabilities.isNotEmpty()
                            productionQualified = caps.productionQualified
                        }
                    }
                } catch (error: PaymentClientException) {
                    payment.disconnect()
                    when {
                        error.message?.contains("IDENTITY", ignoreCase = true) == true ||
                            error.javaClass.simpleName.contains("Identity") -> {
                            unauthorized = true
                            callerAuthorization = "SERVICE_IDENTITY_MISMATCH"
                        }
                        error.javaClass.simpleName.contains("Timeout") -> timedOut = true
                        error.javaClass.simpleName.contains("Protocol") -> {
                            protocolOk = false
                            callerAuthorization = "PROTOCOL_REJECTED"
                        }
                        else -> callerAuthorization = error.javaClass.simpleName
                    }
                } catch (error: Exception) {
                    payment.disconnect()
                    callerAuthorization = error.javaClass.simpleName
                }

                try {
                    configurationUp = configuration.connect()
                    if (configurationUp) {
                        configurationClient = configuration
                        configurationDescriptor = "IConfigurationService"
                    }
                } catch (error: PaymentClientException) {
                    configuration.disconnect()
                    if (error.javaClass.simpleName.contains("Timeout")) timedOut = true
                } catch (_: Exception) {
                    configuration.disconnect()
                }

                try {
                    val entryResult = entry.connect()
                    entryUp = entryResult.connected
                    when (entryResult.state) {
                        EeConnectionState.AUTH_REJECTED -> {
                            unauthorized = true
                            callerAuthorization = "ENTRY_AUTH_REJECTED"
                        }
                        EeConnectionState.PROTOCOL_MISMATCH -> protocolOk = false
                        else -> Unit
                    }
                    if (entryUp) {
                        entryClient = entry
                        entryDescriptor = "IEEManager"
                        serviceInstanceId = entry.currentServiceInstanceId()
                        entryProtocol = "DOTROID_EE_ENTRY_IPC ${entryResult.serviceInfo?.protocolVersion ?: 1}"
                        protocolOk = protocolOk || entryResult.connected
                    }
                } catch (_: Exception) {
                    entry.disconnect()
                }
            }

            val observation = ConnectionObservation(
                installed = true,
                trustProvisioned = true,
                identityMatchesApprovedPin = true,
                entryBound = entryUp,
                paymentBound = paymentUp,
                configurationBound = configurationUp,
                protocolNegotiated = protocolOk && (paymentUp || entryUp),
                sdkPresent = SdkArtifacts.PRESENT,
                bindTimedOut = timedOut && !paymentUp && !configurationUp && !entryUp,
                unauthorizedByService = unauthorized,
            )
            val state = ConnectionDecider.decide(observation)
            val boundCount = listOf(paymentUp, configurationUp, entryUp).count { it }
            publish(
                mutableConnection.value.copy(
                    state = state,
                    transportAuthentic = boundCount > 0 && state != ConnectionState.UNAUTHORIZED,
                    paymentConnected = paymentUp,
                    configurationConnected = configurationUp,
                    entryConnected = entryUp,
                    paymentDescriptor = paymentDescriptor,
                    configurationDescriptor = configurationDescriptor,
                    entryDescriptor = entryDescriptor,
                    paymentProtocol = paymentProtocol,
                    entryProtocol = entryProtocol,
                    serviceInstanceId = serviceInstanceId,
                    paymentGateOpen = paymentGateOpen,
                    processorCount = processorCount,
                    syntheticAvailable = syntheticAvailable,
                    productionQualified = productionQualified,
                    clientTimeoutNotAuthoritative = timedOut,
                    callerAuthorization = callerAuthorization,
                    lastConnectionEpochMs = System.currentTimeMillis(),
                    sdkStatus = SdkArtifacts.STATUS,
                    detail = "SDK present. Planes up: $boundCount of 3. payment=$paymentUp configuration=$configurationUp entry=$entryUp.",
                ),
            )
        }
    }

    override suspend fun disconnect() = note("Disconnected. No financial request was created.")

    suspend fun note(detail: String) {
        mutex.withLock {
            tearDownClients()
            publish(baseSnapshot(detail).copy(sdkStatus = SdkArtifacts.STATUS))
        }
    }

    override suspend fun invoke(method: PublicMethodRecord, fields: Map<String, String>): InvocationResult =
        withContext(Dispatchers.IO) {
            ensureConnectedForInvoke()
            val started = System.currentTimeMillis()
            val safe = Redactor.sanitize(fields)
            val result = try {
                when {
                    method.interfaceName == "IPaymentService" -> invokePayment(method.methodName, fields)
                    method.interfaceName == "IConfigurationService" -> invokeConfiguration(method.methodName, fields)
                    method.interfaceName == "IEEManager" || method.interfaceName == "IEntrySession" ->
                        invokeEntry(method.interfaceName, method.methodName, fields)
                    method.interfaceName == "IPaymentCallback" || method.interfaceName == "IEntryCallback" ->
                        InvocationResult(
                            authoritative = false,
                            category = "NOT_APPLICABLE",
                            errorCode = "CALLBACK_INTERFACE",
                            message = "Callbacks are registered through submit/registerListener/registerClientCallback, not invoked as requests.",
                            durationMs = 0,
                            sanitized = safe + mapOf("resultCategory" to "NOT_APPLICABLE"),
                        )
                    method.interfaceName == "QuickMic" ->
                        InvocationResult(
                            authoritative = false,
                            category = "NOT_APPLICABLE",
                            errorCode = "FUTURE_INTEGRATION",
                            message = "QuickMic has no public contract.",
                            durationMs = 0,
                            sanitized = safe + mapOf("resultCategory" to "NOT_APPLICABLE"),
                        )
                    else ->
                        InvocationResult(
                            authoritative = false,
                            category = "BLOCKED",
                            errorCode = "UNKNOWN_INTERFACE",
                            message = "No typed adapter for ${method.interfaceName}.${method.methodName}",
                            durationMs = 0,
                            sanitized = safe,
                        )
                }
            } catch (error: PaymentClientException) {
                InvocationResult(
                    authoritative = true,
                    category = "FAIL",
                    errorCode = error.javaClass.simpleName,
                    message = error.message ?: error.toString(),
                    durationMs = 0,
                    sanitized = safe + mapOf("resultCategory" to "FAIL"),
                )
            } catch (error: Exception) {
                InvocationResult(
                    authoritative = false,
                    category = "FAIL",
                    errorCode = error.javaClass.simpleName,
                    message = error.message ?: error.toString(),
                    durationMs = 0,
                    sanitized = safe + mapOf("resultCategory" to "FAIL"),
                )
            }
            finish(method.interfaceName, method.methodName, safe, result, started)
        }

    override suspend fun submit(draft: TransactionDraft): InvocationResult = withContext(Dispatchers.IO) {
        ensureConnectedForInvoke()
        val started = System.currentTimeMillis()
        val request = PaymentTransactionRequest(
            requestId = draft.requestId,
            correlationId = draft.correlationId,
            transactionReference = draft.clientReference ?: draft.requestId,
            transactionType = draft.transactionType,
            amountMinor = draft.amountMinor,
            currency = draft.currency,
            primaryProcessor = draft.primaryProcessor,
            secondaryProcessor = draft.secondaryProcessor,
            fallbackPolicy = draft.routingPolicy,
            timeoutMs = draft.timeoutSeconds * 1_000L,
            merchantId = draft.merchantId,
            terminalId = draft.terminalId,
            originalRequestId = draft.originalReference,
            businessMetadataJson = draft.description?.let { JSONObject().put("notes", it).toString() },
        )
        val safe = Redactor.sanitize(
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
        val result = try {
            val payment = requirePayment()
            val submitted = payment.submit(request) { event ->
                scope.launch {
                    val diagnostic = IpcDiagnostic(
                        invocationId = UUID.randomUUID().toString(),
                        interfaceName = "IPaymentCallback",
                        methodName = "onPaymentEvent",
                        requestId = event.requestId,
                        correlationId = event.transactionReference,
                        startedEpochMs = System.currentTimeMillis(),
                        finishedEpochMs = System.currentTimeMillis(),
                        durationMs = 0,
                        connectionState = mutableConnection.value.state.name,
                        resultCategory = "EVENT",
                        errorCode = event.eventType,
                        sanitizedRequest = mapOf("requestId" to (event.requestId ?: "")),
                        sanitizedResponse = Redactor.sanitize(
                            mapOf(
                                "eventType" to event.eventType,
                                "status" to (event.status ?: ""),
                                "sequence" to event.eventSequence.toString(),
                            ),
                        ),
                        callbackSequence = event.eventSequence,
                        serviceInstanceId = mutableConnection.value.serviceInstanceId,
                    )
                    diagnostics.record(diagnostic)
                    mutableEvents.tryEmit(diagnostic)
                }
            }
            val category = when (submitted.resultCode) {
                "ACCEPTED", "DUPLICATE" -> "PASS"
                "REJECTED" -> if (submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED) {
                    "BLOCKED"
                } else {
                    "FAIL"
                }
                "CONFLICT" -> "FAIL"
                else -> "FAIL"
            }
            val errorCode = submitted.error?.category
                ?: submitted.error?.code?.toString()
                ?: submitted.resultCode
            InvocationResult(
                authoritative = true,
                category = category,
                errorCode = errorCode,
                message = buildString {
                    append("resultCode=${submitted.resultCode}")
                    append(" status=${submitted.status}")
                    append(" launchRequired=${submitted.launchRequired}")
                    submitted.error?.message?.let { append(" error=$it") }
                    if (submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED) {
                        append(" APP_B_EXTERNAL_LAB_EXECUTION_REQUIRED")
                    }
                },
                durationMs = 0,
                sanitized = safe + Redactor.sanitize(
                    mapOf(
                        "resultCode" to submitted.resultCode,
                        "status" to (submitted.status ?: ""),
                        "transactionId" to (submitted.transactionId ?: ""),
                        "launchRequired" to submitted.launchRequired.toString(),
                        "idempotentReplay" to submitted.idempotentReplay.toString(),
                        "outcome" to (submitted.status ?: submitted.resultCode),
                        "resultCategory" to category,
                    ),
                ),
            )
        } catch (error: PaymentClientException) {
            InvocationResult(
                authoritative = true,
                category = "FAIL",
                errorCode = error.javaClass.simpleName,
                message = error.message ?: error.toString(),
                durationMs = 0,
                sanitized = safe + mapOf("resultCategory" to "FAIL", "outcome" to "NOT_SUBMITTED"),
            )
        } catch (error: Exception) {
            InvocationResult(
                authoritative = false,
                category = "FAIL",
                errorCode = error.javaClass.simpleName,
                message = error.message ?: error.toString(),
                durationMs = 0,
                sanitized = safe + mapOf("resultCategory" to "FAIL", "outcome" to "NOT_SUBMITTED"),
            )
        }
        finish("IPaymentService", "submitTransaction", safe, result, started)
    }

    override suspend fun queryStatus(requestId: String): InvocationResult = withContext(Dispatchers.IO) {
        ensureConnectedForInvoke()
        val started = System.currentTimeMillis()
        val safe = mapOf("requestId" to requestId)
        val result = try {
            val snapshot = requirePayment().getStatus(requestId)
            InvocationResult(
                authoritative = true,
                category = "PASS",
                errorCode = snapshot.status,
                message = "status=${snapshot.status} terminal=${snapshot.submissionCertainty}",
                durationMs = 0,
                sanitized = Redactor.sanitize(
                    mapOf(
                        "requestId" to requestId,
                        "status" to (snapshot.status ?: ""),
                        "transactionId" to (snapshot.transactionId ?: ""),
                        "resultCategory" to "PASS",
                    ),
                ),
            )
        } catch (error: Exception) {
            InvocationResult(
                authoritative = true,
                category = "FAIL",
                errorCode = error.javaClass.simpleName,
                message = error.message ?: error.toString(),
                durationMs = 0,
                sanitized = safe + mapOf("resultCategory" to "FAIL"),
            )
        }
        finish("IPaymentService", "getTransactionStatus", safe, result, started)
    }

    override suspend fun cancel(requestId: String): InvocationResult = withContext(Dispatchers.IO) {
        ensureConnectedForInvoke()
        val started = System.currentTimeMillis()
        val safe = mapOf("requestId" to requestId)
        val result = try {
            val op = requirePayment().cancel(requestId, "lab_cancel")
            InvocationResult(
                authoritative = true,
                category = if (op.success) "PASS" else "FAIL",
                errorCode = if (op.success) "OK" else op.errorCode.toString(),
                message = op.errorMessage.ifBlank { "cancel success=${op.success}" },
                durationMs = 0,
                sanitized = safe + mapOf("success" to op.success.toString(), "resultCategory" to if (op.success) "PASS" else "FAIL"),
            )
        } catch (error: Exception) {
            InvocationResult(
                authoritative = true,
                category = "FAIL",
                errorCode = error.javaClass.simpleName,
                message = error.message ?: error.toString(),
                durationMs = 0,
                sanitized = safe + mapOf("resultCategory" to "FAIL"),
            )
        }
        finish("IPaymentService", "cancelTransaction", safe, result, started)
    }

    override suspend fun replay(afterSequenceExclusive: Long, maxEvents: Int): InvocationResult =
        withContext(Dispatchers.IO) {
            ensureConnectedForInvoke()
            val started = System.currentTimeMillis()
            val requestId = mutableLast.value["IPaymentService.submitTransaction"]?.sanitized?.get("requestId")
                ?: ""
            val safe = mapOf(
                "requestId" to requestId,
                "sequence" to afterSequenceExclusive.toString(),
                "maxEvents" to maxEvents.toString(),
            )
            if (requestId.isBlank()) {
                return@withContext finish(
                    "IPaymentService",
                    "replayEvents",
                    safe,
                    InvocationResult(
                        authoritative = false,
                        category = "BLOCKED",
                        errorCode = "REQUEST_ID_REQUIRED",
                        message = "replayEvents requires a requestId. Provide one via explorer fields or submit first.",
                        durationMs = 0,
                        sanitized = safe,
                    ),
                    started,
                )
            }
            val result = try {
                val page = requirePayment().replayEvents(requestId, afterSequenceExclusive, maxEvents)
                InvocationResult(
                    authoritative = true,
                    category = "PASS",
                    errorCode = "OK",
                    message = "events=${page.events.size} hasMore=${page.hasMore} next=${page.nextSequenceCursor}",
                    durationMs = 0,
                    sanitized = safe + mapOf(
                        "eventCount" to page.events.size.toString(),
                        "hasMore" to page.hasMore.toString(),
                        "resultCategory" to "PASS",
                    ),
                )
            } catch (error: Exception) {
                InvocationResult(
                    authoritative = true,
                    category = "FAIL",
                    errorCode = error.javaClass.simpleName,
                    message = error.message ?: error.toString(),
                    durationMs = 0,
                    sanitized = safe + mapOf("resultCategory" to "FAIL"),
                )
            }
            finish("IPaymentService", "replayEvents", safe, result, started)
        }

    override suspend fun launchProductUi(surface: String): ExternalLaunchResult = withContext(Dispatchers.IO) {
        try {
            ensureConnectedForInvoke()
            val descriptor = requirePayment().createProductUiLaunchDescriptor(surface)
            if (descriptor.launchToken.isBlank()) {
                return@withContext ExternalLaunchResult(
                    false,
                    "$surface launch denied or unauthorized. launchToken blank. Mutual trust / PRODUCT_UI_LAUNCH privilege required.",
                )
            }
            val intent = descriptor.toProductUiIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ExternalLaunchResult(true, "$surface launched with engine-issued token. Token value not logged.")
        } catch (error: Exception) {
            ExternalLaunchResult(false, "$surface launch failed: ${error.message}")
        }
    }

    override fun openExternal(action: String?): ExternalLaunchResult = ExternalLauncher.open(context, action)

    override fun setPreview(enabled: Boolean) {
        mutablePreview.value = enabled
    }

    private fun invokePayment(methodName: String, fields: Map<String, String>): InvocationResult {
        val payment = requirePayment()
        return when (methodName) {
            "getServiceInfo" -> {
                val info = payment.getServiceInfo()
                ok(
                    "protocol=${info.protocolVersion} package=${info.servicePackage} version=${info.serviceVersion}",
                    mapOf(
                        "protocolVersion" to info.protocolVersion.toString(),
                        "versionName" to info.serviceVersion,
                    ),
                )
            }
            "getProtocolVersion" -> ok(payment.getProtocolVersion().toString(), mapOf("protocolVersion" to payment.getProtocolVersion().toString()))
            "getCapabilities" -> {
                val caps = payment.getCapabilities()
                ok(
                    "paymentsDisabled=${caps.paymentsDisabled} productionQualified=${caps.productionQualified} processors=${caps.processors.size}",
                    mapOf(
                        "paymentsDisabled" to caps.paymentsDisabled.toString(),
                        "productionQualified" to caps.productionQualified.toString(),
                        "syntheticExecutionAvailable" to caps.syntheticTestCapabilities.isNotEmpty().toString(),
                        "processorCount" to caps.processors.size.toString(),
                    ),
                )
            }
            "negotiateProtocol" -> {
                val neg = payment.negotiateProtocol()
                ok(
                    "success=${neg.success} selected=${neg.negotiatedProtocolVersion}",
                    mapOf("success" to neg.success.toString(), "selected" to neg.negotiatedProtocolVersion.toString()),
                )
            }
            "submitTransaction" -> error("Use gateway.submit(TransactionDraft) for typed submit.")
            "getTransactionStatus" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) error("requestId required")
                val snapshot = payment.getStatus(requestId)
                ok(snapshot.status ?: "UNKNOWN", mapOf("status" to (snapshot.status ?: ""), "terminal" to snapshot.submissionCertainty.toString()))
            }
            "cancelTransaction" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) error("requestId required")
                val op = payment.cancel(requestId, fields["reason"] ?: "lab_cancel")
                ok("success=${op.success}", mapOf("success" to op.success.toString()))
            }
            "registerTransactionListener" -> {
                val listenerId = fields["listenerId"] ?: "lab-listener-${UUID.randomUUID()}"
                val op = payment.registerListener(listenerId, fields["requestId"], {})
                ok("success=${op.success} listenerId=$listenerId", mapOf("success" to op.success.toString(), "listenerId" to listenerId))
            }
            "unregisterTransactionListener" -> {
                val listenerId = fields["listenerId"].orEmpty()
                if (listenerId.isBlank()) error("listenerId required")
                val op = payment.unregisterListener(listenerId)
                ok("success=${op.success}", mapOf("success" to op.success.toString()))
            }
            "replayEvents" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) error("requestId required")
                val after = fields["afterSequenceExclusive"]?.toLongOrNull() ?: 0L
                val max = fields["maxEvents"]?.toIntOrNull() ?: 50
                val page = payment.replayEvents(requestId, after, max)
                ok("events=${page.events.size}", mapOf("eventCount" to page.events.size.toString()))
            }
            "createPaymentLaunchDescriptor" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) error("requestId required")
                val descriptor = payment.createLaunchDescriptor(requestId)
                ok(
                    "tokenBlank=${descriptor.launchToken.isBlank()} action=${descriptor.activityAction}",
                    mapOf(
                        "tokenPresent" to (!descriptor.launchToken.isBlank()).toString(),
                        "action" to (descriptor.activityAction ?: ""),
                    ),
                )
            }
            "createProductUiLaunchDescriptor" -> {
                val surface = fields["surface"] ?: "SETTINGS"
                val descriptor = payment.createProductUiLaunchDescriptor(surface)
                ok(
                    "surface=$surface tokenBlank=${descriptor.launchToken.isBlank()}",
                    mapOf(
                        "surface" to surface,
                        "tokenPresent" to (!descriptor.launchToken.isBlank()).toString(),
                        "action" to (descriptor.activityAction ?: ""),
                    ),
                )
            }
            else -> InvocationResult(
                authoritative = false,
                category = "BLOCKED",
                errorCode = "METHOD_NOT_WIRED",
                message = "No typed adapter for IPaymentService.$methodName",
                durationMs = 0,
            )
        }
    }

    private fun invokeConfiguration(methodName: String, fields: Map<String, String>): InvocationResult {
        val configuration = requireConfiguration()
        return when (methodName) {
            "getConfigurationSchema" -> {
                val schema = configuration.getSchema()
                ok("schemaChars=${schema.length}", mapOf("schemaChars" to schema.length.toString(), "schemaPrefix" to schema.take(120)))
            }
            "getEffectiveConfiguration" -> {
                val scope = fields["scope"] ?: "ADMIN_DEFAULTS"
                val effective = configuration.getEffective(scope)
                ok("scope=$scope chars=${effective.length}", mapOf("scope" to scope, "chars" to effective.length.toString()))
            }
            "validateConfiguration" -> {
                val document = configDocumentFromFields(fields)
                val validation = configuration.validate(document)
                ok("valid=${validation.valid}", mapOf("valid" to validation.valid.toString(), "errors" to validation.errorsJson.take(200)))
            }
            "applyConfiguration" -> {
                val document = configDocumentFromFields(fields)
                val applied = configuration.apply(document)
                val category = if (applied.applied) "PASS" else "FAIL"
                InvocationResult(
                    authoritative = true,
                    category = category,
                    errorCode = applied.error?.category ?: if (applied.applied) "OK" else "APPLY_FAILED",
                    message = "applied=${applied.applied} version=${applied.effectiveVersion}",
                    durationMs = 0,
                    sanitized = mapOf(
                        "applied" to applied.applied.toString(),
                        "effectiveVersion" to applied.effectiveVersion.toString(),
                        "resultCategory" to category,
                    ),
                )
            }
            "resetConfiguration" -> {
                val scope = fields["scope"] ?: "ADMIN_DEFAULTS"
                val reason = fields["reason"] ?: "integration-lab reset probe"
                val expected = fields["expectedConfigurationVersion"]?.toLongOrNull() ?: 0L
                val reset = configuration.resetConfiguration(scope, reason, expected)
                val category = if (reset.applied) "PASS" else "REJECTED"
                InvocationResult(
                    authoritative = true,
                    category = category,
                    errorCode = reset.error?.category ?: if (reset.applied) "OK" else "RESET_REJECTED",
                    message = "applied=${reset.applied} version=${reset.effectiveVersion}",
                    durationMs = 0,
                    sanitized = mapOf(
                        "scope" to scope,
                        "applied" to reset.applied.toString(),
                        "effectiveVersion" to reset.effectiveVersion.toString(),
                        "resultCategory" to category,
                    ),
                )
            }
            else -> InvocationResult(
                authoritative = false,
                category = "BLOCKED",
                errorCode = "METHOD_NOT_WIRED",
                message = "No typed adapter for IConfigurationService.$methodName",
                durationMs = 0,
            )
        }
    }

    private fun invokeEntry(interfaceName: String, methodName: String, fields: Map<String, String>): InvocationResult {
        val entry = requireEntry()
        return when {
            interfaceName == "IEEManager" && methodName == "getServiceInfo" -> {
                val info = entry.currentServiceInfo()
                ok(
                    "instance=${info?.serviceInstanceId} protocol=${info?.protocolVersion}",
                    mapOf(
                        "serviceInstanceId" to (info?.serviceInstanceId ?: ""),
                        "protocolVersion" to (info?.protocolVersion?.toString() ?: ""),
                    ),
                )
            }
            interfaceName == "IEEManager" && methodName == "getProtocolVersion" ->
                ok((entry.currentServiceInfo()?.protocolVersion ?: 1).toString())
            interfaceName == "IEEManager" && methodName == "getServiceInstanceId" ->
                ok(entry.currentServiceInstanceId().orEmpty())
            interfaceName == "IEEManager" && methodName == "getSupportedIpcCapabilities" -> {
                val caps = entry.currentServiceInfo()?.supportedIpcCapabilities.orEmpty()
                ok("count=${caps.size}", mapOf("capabilities" to caps.joinToString(",")))
            }
            interfaceName == "IEEManager" && methodName == "getServiceHealth" -> {
                val health = entry.getHealth()
                ok(
                    "success=${health.success} status=${health.health?.toString()}",
                    mapOf("success" to health.success.toString()),
                )
            }
            interfaceName == "IEEManager" && methodName == "getHealthService" ->
                ok("Use getServiceHealth via EeIpcClient.getHealth(). Binder sub-object is not re-exported by the public client.")
            interfaceName == "IEEManager" && methodName == "negotiateProtocol" ->
                ok("Protocol negotiation runs inside EeIpcClient.connect(). state=${entry.state()}")
            interfaceName == "IEEManager" && methodName == "discoverAdapters" -> {
                val discovery = entry.discoverAdapters(fields["requestId"] ?: "req-disc-${UUID.randomUUID()}")
                ok(
                    "success=${discovery.success} adapters=${discovery.adapters.size}",
                    mapOf(
                        "success" to discovery.success.toString(),
                        "adapterCount" to discovery.adapters.size.toString(),
                        "adapters" to discovery.adapters.joinToString("|") { "${it.adapterId}:${it.adapterPackageName}:${it.available}" },
                    ),
                )
            }
            interfaceName == "IEEManager" && methodName == "getAdapterInfo" -> {
                val adapterId = fields["adapterId"].orEmpty()
                if (adapterId.isBlank()) error("adapterId required")
                val discovery = entry.discoverAdapters()
                val match = discovery.adapters.firstOrNull { it.adapterId == adapterId }
                if (match == null) {
                    InvocationResult(true, "FAIL", "NOT_FOUND", "adapter $adapterId not found", 0)
                } else {
                    ok(match.adapterPackageName, mapOf("adapterId" to match.adapterId, "version" to (match.adapterVersion)))
                }
            }
            interfaceName == "IEEManager" && methodName == "openEntrySession" -> {
                val adapterId = fields["adapterId"]
                    ?: entry.discoverAdapters().adapters.firstOrNull { it.available }?.adapterId
                    ?: error("No available adapter")
                val opened = entry.openEntrySession(
                    adapterId = adapterId,
                    preferredTechnologies = technologiesFrom(fields),
                    timeoutMs = fields["timeoutMs"]?.toLongOrNull() ?: 10_000L,
                )
                if (opened.success && opened.session != null) {
                    activeEntrySession = opened.session
                    activeEntrySessionId = opened.session!!.sessionId
                    activeEntryServiceInstanceId = entry.currentServiceInstanceId()
                    ok(
                        "session=${opened.session!!.sessionId}",
                        mapOf("sessionId" to opened.session!!.sessionId, "adapterId" to adapterId),
                    )
                } else {
                    InvocationResult(
                        true,
                        "FAIL",
                        opened.error?.name ?: "OPEN_FAILED",
                        opened.error?.message ?: "openEntrySession failed",
                        0,
                    )
                }
            }
            interfaceName == "IEEManager" && methodName == "querySession" -> {
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: error("sessionId required")
                val queried = entry.querySession(sessionId, fields["expectedServiceInstanceId"] ?: activeEntryServiceInstanceId)
                ok("success=${queried.success}", mapOf("success" to queried.success.toString()))
            }
            interfaceName == "IEEManager" && methodName == "closeEntrySession" -> {
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: error("sessionId required")
                val closed = entry.closeSession(sessionId, fields["reason"] ?: "lab_close")
                activeEntrySession = null
                activeEntrySessionId = null
                ok("success=${closed.success}", mapOf("success" to closed.success.toString()))
            }
            interfaceName == "IEEManager" && methodName == "registerClientCallback" -> {
                val outcome = entry.registerClientCallback(object : com.dotroid.ee.ipc.client.EeEntryEventListener {})
                ok("success=${outcome.success}", mapOf("success" to outcome.success.toString()))
            }
            interfaceName == "IEEManager" && methodName == "unregisterClientCallback" -> {
                val outcome = entry.unregisterClientCallback()
                ok("success=${outcome.success}", mapOf("success" to outcome.success.toString()))
            }
            interfaceName == "IEEManager" && methodName == "resolveUnknownOutcome" -> {
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: error("sessionId required")
                val outcome = entry.resolveUnknownOutcome(sessionId, fields["resolutionNote"] ?: "lab_resolve")
                ok("success=${outcome.success}", mapOf("success" to outcome.success.toString()))
            }
            interfaceName == "IEntrySession" -> {
                val session = activeEntrySession
                    ?: error("No active entry session. Execute IEEManager.openEntrySession first.")
                when (methodName) {
                    "getSessionId" -> ok(session.sessionId)
                    "getOperationId" -> ok(session.operationId)
                    "getServiceInstanceId" -> ok(session.serviceInstanceId)
                    "getState", "getSupportedEntryTechnologies", "readNonFinancialStatus" -> {
                        val status = session.readStatus()
                        ok(
                            "success=${status.success} method=$methodName",
                            mapOf("success" to status.success.toString()),
                        )
                    }
                    "startDetection" -> {
                        val started = session.startDetection(technologiesFrom(fields), fields["timeoutMs"]?.toLongOrNull() ?: 10_000L)
                        ok("success=${started.success}", mapOf("success" to started.success.toString()))
                    }
                    "cancelDetection" -> {
                        val cancelled = session.cancel(fields["reason"] ?: "lab_cancel_detection")
                        ok("success=${cancelled.success}", mapOf("success" to cancelled.success.toString()))
                    }
                    "requestSafeCleanup" -> {
                        val cleaned = session.requestSafeCleanup(fields["reason"] ?: "lab_cleanup")
                        ok("success=${cleaned.success}", mapOf("success" to cleaned.success.toString()))
                    }
                    "releaseSession" -> {
                        val released = session.release(fields["reason"] ?: "lab_release")
                        activeEntrySession = null
                        activeEntrySessionId = null
                        ok("success=${released.success}", mapOf("success" to released.success.toString()))
                    }
                    else -> InvocationResult(false, "BLOCKED", "METHOD_NOT_WIRED", "No typed adapter for IEntrySession.$methodName", 0)
                }
            }
            else -> InvocationResult(false, "BLOCKED", "METHOD_NOT_WIRED", "No typed adapter for $interfaceName.$methodName", 0)
        }
    }

    private fun technologiesFrom(fields: Map<String, String>): List<String> =
        fields["technologies"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }
            ?: listOf("CONTACT", "CONTACTLESS")

    private fun configDocumentFromFields(fields: Map<String, String>): ConfigDocument {
        val payload = fields["payloadJson"]
            ?: JSONObject().put("processingText", fields["processingText"] ?: "LAB processing").toString()
        return ConfigDocument(
            schemaVersion = fields["schemaVersion"]?.toIntOrNull() ?: 1,
            scope = fields["scope"] ?: "ADMIN_DEFAULTS",
            documentId = fields["documentId"] ?: "lab-${UUID.randomUUID()}",
            expectedConfigurationVersion = fields["expectedConfigurationVersion"]?.toLongOrNull() ?: 0L,
            payloadJson = payload,
            configRequestId = fields["configRequestId"] ?: "cfg-${UUID.randomUUID()}",
        )
    }

    private fun ok(message: String, sanitized: Map<String, String> = emptyMap()) = InvocationResult(
        authoritative = true,
        category = "PASS",
        errorCode = "OK",
        message = message,
        durationMs = 0,
        sanitized = Redactor.sanitize(sanitized + mapOf("resultCategory" to "PASS")),
    )

    private suspend fun ensureConnectedForInvoke() {
        if (mode == ExecutionMode.DEMO_SIMULATION) return
        if (paymentClient?.isConnected() == true || configurationClient != null || entryClient?.state() == EeConnectionState.CONNECTED) {
            return
        }
        connect()
    }

    private fun requirePayment(): PaymentClient =
        paymentClient?.takeIf { it.isConnected() } ?: error("Payment plane is not connected.")

    private fun requireConfiguration(): ConfigurationClient =
        configurationClient ?: error("Configuration plane is not connected.")

    private fun requireEntry(): EeIpcClient =
        entryClient ?: error("Entry plane is not connected.")

    private suspend fun finish(
        interfaceName: String,
        methodName: String,
        request: Map<String, String>,
        result: InvocationResult,
        started: Long,
    ): InvocationResult {
        val finished = System.currentTimeMillis()
        val timed = result.copy(durationMs = finished - started)
        val diagnostic = IpcDiagnostic(
            invocationId = UUID.randomUUID().toString(),
            interfaceName = interfaceName,
            methodName = methodName,
            requestId = request["requestId"],
            correlationId = request["correlationId"],
            startedEpochMs = started,
            finishedEpochMs = finished,
            durationMs = timed.durationMs,
            connectionState = mutableConnection.value.state.name,
            resultCategory = timed.category,
            errorCode = timed.errorCode,
            sanitizedRequest = Redactor.sanitize(request),
            sanitizedResponse = timed.sanitized,
            callbackSequence = timed.sanitized["sequence"]?.toLongOrNull(),
            serviceInstanceId = mutableConnection.value.serviceInstanceId,
        )
        diagnostics.record(diagnostic)
        mutableEvents.tryEmit(diagnostic)
        mutableLast.value = mutableLast.value + ("$interfaceName.$methodName" to timed)
        if (timed.authoritative) {
            publish(mutableConnection.value.copy(lastSuccessfulCallEpochMs = finished))
        }
        return timed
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

    private fun tearDownClients() {
        runCatching { paymentClient?.disconnect() }
        runCatching { configurationClient?.disconnect() }
        runCatching { entryClient?.disconnect() }
        paymentClient = null
        configurationClient = null
        entryClient = null
        activeEntrySessionId = null
        activeEntryServiceInstanceId = null
        activeEntrySession = null
    }

    private fun publish(snapshot: ConnectionSnapshot) {
        mutableConnection.value = snapshot
    }

    private fun baseSnapshot(detail: String) = ConnectionSnapshot(
        state = ConnectionState.DISCONNECTED,
        executionMode = mode,
        detail = detail,
        sdkStatus = if (SdkArtifacts.PRESENT) SdkArtifacts.STATUS else "ARTIFACT_MISSING",
        productionQualified = false,
    )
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
        return ExternalLaunchResult(
            true,
            "Launch requested through the public action without an engine token. Prefer launchProductUi for SETTINGS/UPDATES and tokenized PAY.",
        )
    }
}
