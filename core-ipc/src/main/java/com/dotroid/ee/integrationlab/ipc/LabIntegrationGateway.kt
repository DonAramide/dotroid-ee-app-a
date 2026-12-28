package com.dotroid.ee.integrationlab.ipc

import android.content.Context
import android.content.Intent
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticSink
import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.AttestationStepResult
import com.dotroid.ee.integrationlab.model.ConnectionDecider
import com.dotroid.ee.integrationlab.model.ConnectionObservation
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.DiscoveryFailure
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ExternalLaunchResult
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.IpcDiagnostic
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PaymentCorrelation
import com.dotroid.ee.integrationlab.model.PaymentStatusObservation
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.PublicMethodRecord
import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.Redactor
import com.dotroid.ee.integrationlab.model.SdkArtifacts
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.security.PackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import com.dotroid.ee.ipc.client.EeIpcClient
import com.dotroid.ee.payment.ConfigDocument
import com.dotroid.ee.payment.PaymentErrorCodes
import com.dotroid.ee.payment.PaymentOperationResult
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.ConfigurationClient
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.toPayIntent
import com.dotroid.ee.payment.client.toProductUiIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    linkFactory: PlaneLinkFactory? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    planeSupervisor: PlaneSupervisor? = null,
) : IntegrationGateway {
    override val mode: ExecutionMode = executionMode
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()
    private val factory: PlaneLinkFactory = linkFactory ?: SdkPlaneLinkFactory(context)
    private val supervisor: PlaneSupervisor = planeSupervisor ?: PlaneSupervisor(scope, ioDispatcher)
    private val mutableConnection = MutableStateFlow(baseSnapshot("Not connected."))
    private val mutablePreview = MutableStateFlow(false)
    private val mutableLast = MutableStateFlow<Map<String, InvocationResult>>(emptyMap())
    private val mutableEvents = MutableSharedFlow<IpcDiagnostic>(extraBufferCapacity = 32)
    override val connection: StateFlow<ConnectionSnapshot> = mutableConnection.asStateFlow()
    override val preview: StateFlow<Boolean> = mutablePreview.asStateFlow()
    override val lastInvocations: StateFlow<Map<String, InvocationResult>> = mutableLast.asStateFlow()
    val diagnosticsFlow: SharedFlow<IpcDiagnostic> = mutableEvents.asSharedFlow()

    @Volatile private var trustVerified = false
    @Volatile private var approvedPins: Set<String> = emptySet()
    @Volatile private var activeEntrySessionId: String? = null
    @Volatile private var activeEntryServiceInstanceId: String? = null
    @Volatile private var activeEntrySession: com.dotroid.ee.ipc.client.EeClientSession? = null

    init {
        scope.launch {
            supervisor.states.collect { links -> mutableConnection.update { applyLinks(it, links) } }
        }
    }

    override suspend fun connect() {
        if (mode == ExecutionMode.DEMO_SIMULATION) {
            publish(baseSnapshot("DEMO SIMULATION. No Binder connection was opened."))
            return
        }
        trustVerified = false
        try {
            connectPlanes(Plane.entries.toSet())
        } catch (_: GatewayError) {
            // State and reason are already published on the connection snapshot.
        }
    }

    override suspend fun disconnect() = note("Disconnected. No financial request was created.")

    suspend fun note(detail: String) {
        mutex.withLock {
            tearDownClients()
            publish(baseSnapshot(detail).copy(sdkStatus = SdkArtifacts.STATUS))
        }
    }

    /**
     * Makes sure every plane in [required] is connected, checking each plane on its own and binding
     * only the missing ones (off the main thread). Throws the typed reason when a plane stays down.
     */
    internal suspend fun ensurePlanes(required: Set<Plane>) {
        if (mode == ExecutionMode.DEMO_SIMULATION || required.isEmpty()) return
        if (required.all { supervisor.isConnected(it) }) return
        try {
            connectPlanes(required)
        } catch (error: GatewayError) {
            throw error
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SdkErrorMapper.map(required.first(), error)
        }
        val down = required.firstOrNull { !supervisor.isConnected(it) } ?: return
        throw supervisor.lastError(down) ?: GatewayError.PlaneNotConnected(down)
    }

    private suspend fun connectPlanes(planes: Set<Plane>) {
        mutex.withLock {
            if (!trustVerified) verifyTrustLocked()
            val missing = planes.filterNot { supervisor.isConnected(it) }
            if (missing.isEmpty()) return
            publish(
                mutableConnection.value.copy(
                    state = ConnectionState.CONNECTING,
                    certificateTrusted = true,
                    detail = "Binding ${missing.joinToString()} through the genuine SDK.",
                    sdkStatus = SdkArtifacts.STATUS,
                ),
            )
            for (plane in missing) {
                if (supervisor.link(plane) == null) supervisor.register(factory.create(plane, approvedPins))
            }
            publish(mutableConnection.value.copy(state = ConnectionState.NEGOTIATING, detail = "Negotiating protocols on typed clients."))
            val failures = supervisor.connect(missing)
            publishPlaneSummaryLocked(failures)
        }
    }

    private suspend fun verifyTrustLocked() {
        publish(mutableConnection.value.copy(state = ConnectionState.DISCOVERING, detail = "Checking package installation."))
        val observed = withContext(ioDispatcher) { inspector.inspect(AppBIdentity.PACKAGE) }
        if (!observed.installed) {
            tearDownClients()
            publish(
                baseSnapshot("App B package ${AppBIdentity.PACKAGE} is not installed.").copy(
                    state = ConnectionState.NOT_INSTALLED,
                    installed = false,
                ),
            )
            throw GatewayError.ServiceUnavailable(null, "App B package ${AppBIdentity.PACKAGE} is not installed.")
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
            val detail = if (!trust.provisioned) {
                "LAB trust has no approved App B certificate. Connection stopped before bind."
            } else {
                "Signer does not match the approved LAB pin. Connection stopped before bind."
            }
            publish(
                mutableConnection.value.copy(
                    state = state,
                    certificateTrusted = false,
                    callerAuthorization = "REJECTED",
                    sdkStatus = SdkArtifacts.STATUS,
                    detail = detail,
                ),
            )
            throw GatewayError.ServiceIdentityMismatch(null, detail)
        }
        approvedPins = trust.approvedCertificateSha256
        trustVerified = true
    }

    private suspend fun publishPlaneSummaryLocked(failures: Map<Plane, GatewayError>) {
        val paymentUp = supervisor.isConnected(Plane.PAYMENT)
        val configurationUp = supervisor.isConnected(Plane.CONFIGURATION)
        val entryUp = supervisor.isConnected(Plane.ENTRY)
        var unauthorized = false
        var protocolRejected = false
        var callerAuthorization = "CERTIFICATE_MATCH"
        for ((plane, error) in failures) {
            if (supervisor.isConnected(plane)) continue
            when (error) {
                is GatewayError.ServiceIdentityMismatch -> {
                    unauthorized = true
                    callerAuthorization = if (plane == Plane.ENTRY) "ENTRY_AUTH_REJECTED" else "SERVICE_IDENTITY_MISMATCH"
                }
                is GatewayError.ProtocolMismatch -> {
                    protocolRejected = true
                    if (!unauthorized) callerAuthorization = "PROTOCOL_REJECTED"
                }
                else -> Unit
            }
        }
        val timedOut = failures.any { (plane, error) -> error is GatewayError.BindTimeout && !supervisor.isConnected(plane) }
        var snapshot = mutableConnection.value
        val payment = (supervisor.link(Plane.PAYMENT) as? SdkPaymentLink)?.client
        if (paymentUp && payment != null) {
            withContext(ioDispatcher) {
                runCatching { payment.getServiceInfo() }.getOrNull()?.let { info ->
                    snapshot = snapshot.copy(
                        paymentProtocol = "DOTROID_PAYMENT_IPC ${info.protocolVersion} (negotiated ${payment.negotiatedProtocolVersion}" +
                            if (payment.negotiatedProtocolVersion < EeProtocolGate.MIN_SUBMIT_PROTOCOL) ", payments refused: EE too old)" else ")",
                        paymentDescriptor = "IPaymentService",
                    )
                }
                runCatching { payment.getCapabilities() }.getOrNull()?.let { caps ->
                    snapshot = snapshot.copy(
                        paymentGateOpen = !caps.paymentsDisabled,
                        processorCount = caps.processors.size,
                        syntheticAvailable = caps.syntheticTestCapabilities.isNotEmpty(),
                        productionQualified = caps.productionQualified,
                    )
                }
            }
        }
        val entryLink = supervisor.link(Plane.ENTRY) as? SdkEntryLink
        if (entryUp && entryLink != null) {
            snapshot = snapshot.copy(
                entryDescriptor = "IEEManager",
                serviceInstanceId = entryLink.client.currentServiceInstanceId(),
                entryProtocol = "DOTROID_EE_ENTRY_IPC ${entryLink.lastConnectResult?.serviceInfo?.protocolVersion ?: 1}",
            )
        }
        if (configurationUp) snapshot = snapshot.copy(configurationDescriptor = "IConfigurationService")
        val observation = ConnectionObservation(
            installed = true,
            trustProvisioned = true,
            identityMatchesApprovedPin = true,
            entryBound = entryUp,
            paymentBound = paymentUp,
            configurationBound = configurationUp,
            protocolNegotiated = !protocolRejected && (paymentUp || entryUp),
            sdkPresent = SdkArtifacts.PRESENT,
            bindTimedOut = timedOut && !paymentUp && !configurationUp && !entryUp,
            unauthorizedByService = unauthorized,
        )
        val state = ConnectionDecider.decide(observation)
        val boundCount = listOf(paymentUp, configurationUp, entryUp).count { it }
        // A plane that is connected now must not keep an earlier connect failure in the diagnostic.
        val failureText = failures.entries
            .filter { (plane, _) -> !supervisor.isConnected(plane) }
            .joinToString { "${it.key}=${it.value.code}" }
        publish(
            snapshot.copy(
                state = state,
                transportAuthentic = boundCount > 0 && state != ConnectionState.UNAUTHORIZED,
                paymentConnected = paymentUp,
                configurationConnected = configurationUp,
                entryConnected = entryUp,
                clientTimeoutNotAuthoritative = timedOut,
                callerAuthorization = callerAuthorization,
                lastConnectionEpochMs = System.currentTimeMillis(),
                sdkStatus = SdkArtifacts.STATUS,
                detail = "SDK present. Planes up: $boundCount of 3. payment=$paymentUp configuration=$configurationUp entry=$entryUp." +
                    if (failureText.isNotEmpty()) " Failures: $failureText." else "",
            ),
        )
    }

    override suspend fun effectiveConfiguration(scope: String): String? = withContext(ioDispatcher) {
        runCatching { requireConfiguration().getEffective(scope) }.getOrNull()
    }

    override suspend fun invoke(method: PublicMethodRecord, fields: Map<String, String>): InvocationResult =
        withContext(ioDispatcher) {
            val started = System.currentTimeMillis()
            val safe = Redactor.sanitize(fields)
            val plane = planeFor(method.interfaceName)
            val result = try {
                plane?.let { ensurePlanes(setOf(it)) }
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
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure(SdkErrorMapper.map(plane ?: Plane.PAYMENT, error), safe)
            }
            finish(method.interfaceName, method.methodName, safe, result, started)
        }

    override suspend fun submit(draft: TransactionDraft): InvocationResult = withContext(ioDispatcher) {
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
            extensionsJson = correlationExtensions(draft.correlationId),
            presentationConfigJson = if (com.dotroid.ee.integrationlab.common.ReceiptPrintPreference.enabled(context)) {
                "{\"printReceiptAfterTransaction\":\"true\"}"
            } else {
                null
            },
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
            if (!PaymentCorrelation.isUuidV4(draft.correlationId)) {
                throw GatewayError.InvalidArgument("correlationId must be a UUID v4.")
            }
            ensurePlanes(setOf(Plane.PAYMENT))
            val payment = requirePayment()
            EeProtocolGate.submitRefusal(payment.negotiatedProtocolVersion)?.let { throw it }
            sendSubmit(payment, request, safe)
        } catch (error: GatewayError) {
            // Raised before the Binder submit transaction was issued.
            notSent(error, safe)
        }
        finish("IPaymentService", "submitTransaction", safe, result, started)
    }

    private fun sendSubmit(
        payment: PaymentClient,
        request: PaymentTransactionRequest,
        safe: Map<String, String>,
    ): InvocationResult {
        val submitted = try {
            payment.submit(request) { event ->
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
                        sanitizedRequest = mapOf("requestId" to event.requestId),
                        sanitizedResponse = Redactor.sanitize(
                            mapOf(
                                "eventType" to event.eventType,
                                "status" to event.status,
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
        } catch (error: Exception) {
            val (disposition, typed) = SdkErrorMapper.mapSubmitFailure(request.requestId, error)
            if (disposition == SubmitDisposition.NOT_SENT) return notSent(typed, safe)
            return InvocationResult(
                authoritative = false,
                category = "UNKNOWN",
                errorCode = typed.code,
                message = typed.message ?: typed.code,
                durationMs = 0,
                sanitized = safe + mapOf("resultCategory" to "UNKNOWN", "outcome" to "UNKNOWN_OUTCOME", "errorCode" to typed.code),
                error = typed,
                submitDisposition = SubmitDisposition.OUTCOME_UNKNOWN,
            )
        }
        val admission = EeProtocolGate.admissionRefusal(submitted.resultCode, submitted.error?.code, submitted.error?.category)
        val disposition = when {
            admission != null -> SubmitDisposition.ADMISSION_REFUSED
            submitted.resultCode == "ACCEPTED" -> SubmitDisposition.ACCEPTED
            submitted.resultCode == "DUPLICATE" -> SubmitDisposition.DUPLICATE
            submitted.resultCode == "REJECTED" -> SubmitDisposition.REJECTED_BY_SERVICE
            submitted.resultCode == "CONFLICT" -> SubmitDisposition.CONFLICT
            else -> SubmitDisposition.OUTCOME_UNKNOWN
        }
        val category = when (disposition) {
            SubmitDisposition.ACCEPTED, SubmitDisposition.DUPLICATE -> "PASS"
            SubmitDisposition.REJECTED_BY_SERVICE ->
                if (submitted.error?.code == PaymentErrorCodes.PAYMENTS_DISABLED) "BLOCKED" else "FAIL"
            SubmitDisposition.ADMISSION_REFUSED -> "BLOCKED"
            SubmitDisposition.OUTCOME_UNKNOWN -> "UNKNOWN"
            else -> "FAIL"
        }
        val outcome = when (disposition) {
            SubmitDisposition.REJECTED_BY_SERVICE, SubmitDisposition.ADMISSION_REFUSED -> "NOT_SUBMITTED"
            SubmitDisposition.OUTCOME_UNKNOWN -> "UNKNOWN_OUTCOME"
            SubmitDisposition.CONFLICT -> "CONFLICT"
            else -> submitted.status ?: submitted.resultCode
        }
        val errorCode = submitted.error?.category
            ?: submitted.error?.code?.toString()
            ?: submitted.resultCode
        return InvocationResult(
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
                    "outcome" to outcome,
                    "resultCategory" to category,
                ),
            ) + listOfNotNull(
                admission?.let { PaymentFlow.ADMISSION_KEY to it },
                submitted.correlationId.takeIf { PaymentCorrelation.isUuidV4(it) }?.let { EE_CORRELATION_KEY to it },
                LAUNCH_REQUIRED_KEY to submitted.launchRequired.toString(),
            ),
            submitDisposition = disposition,
        )
    }

    private fun notSent(error: GatewayError, safe: Map<String, String>) = InvocationResult(
        authoritative = false,
        category = "FAIL",
        errorCode = error.code,
        message = "${error.message} Nothing was sent to App B.",
        durationMs = 0,
        sanitized = safe + mapOf("resultCategory" to "FAIL", "outcome" to "NOT_SUBMITTED", "errorCode" to error.code),
        error = error,
        submitDisposition = SubmitDisposition.NOT_SENT,
    )

    private fun failure(error: GatewayError, safe: Map<String, String>) = InvocationResult(
        authoritative = false,
        category = "FAIL",
        errorCode = error.code,
        message = error.message ?: error.code,
        durationMs = 0,
        sanitized = safe + mapOf("resultCategory" to "FAIL", "errorCode" to error.code),
        error = error,
    )

    override suspend fun queryStatus(requestId: String): InvocationResult = withContext(ioDispatcher) {
        val started = System.currentTimeMillis()
        val safe = mapOf("requestId" to requestId)
        val result = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val snapshot = requirePayment().getStatus(requestId)
            val observation = PaymentStatusObservation(
                status = snapshot.status,
                submissionCertainty = snapshot.submissionCertainty,
                enquiryRequired = snapshot.enquiryRequired,
                errorCode = snapshot.error?.code,
            )
            val category = if (snapshot.error == null) "PASS" else "FAIL"
            val outcome = runCatching { requirePayment().replayEvents(requestId, 0, 50).events }
                .getOrNull()
                ?.lastOrNull { !it.responseCode.isNullOrBlank() || it.safeDisplayMessage.isNotBlank() }
            val timedOut = outcome?.safeDisplayMessage == "pin_timeout" ||
                outcome?.safeDisplayMessage == "PIN entry timed out"
            val responseCode = outcome?.responseCode?.takeIf { it.isNotBlank() }
                ?: "TO".takeIf { timedOut }
            val outcomeMessage = if (timedOut) "PIN entry timed out" else outcome?.safeDisplayMessage?.takeIf { it.isNotBlank() }
            InvocationResult(
                authoritative = true,
                category = category,
                errorCode = snapshot.error?.category ?: snapshot.status,
                message = listOfNotNull(
                    responseCode?.let { "Response code $it" },
                    outcomeMessage,
                    receiptText(snapshot.receiptPayloadJson),
                    "status=${snapshot.status} certainty=${snapshot.submissionCertainty} " +
                        "enquiryRequired=${snapshot.enquiryRequired}" +
                        (snapshot.error?.let { " error=${it.category}" } ?: ""),
                ).joinToString("\n"),
                durationMs = 0,
                sanitized = Redactor.sanitize(
                    mapOf(
                        "requestId" to requestId,
                        "status" to snapshot.status,
                        "transactionId" to snapshot.transactionId,
                        "submissionCertainty" to snapshot.submissionCertainty,
                        "resultCategory" to category,
                    ),
                ) + receiptFields(snapshot.receiptPayloadJson),
                paymentStatus = observation,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failure(SdkErrorMapper.map(Plane.PAYMENT, error), safe)
        }
        finish("IPaymentService", "getTransactionStatus", safe, result, started)
    }

    override suspend fun discoverUnresolved(): EeDiscoveryOutcome = withContext(ioDispatcher) {
        val started = System.currentTimeMillis()
        val outcome = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val payment = requirePayment()
            if (!payment.supportsUnresolvedDiscovery()) {
                EeDiscoveryOutcome.Failed(
                    DiscoveryFailure.PROTOCOL_UNSUPPORTED,
                    "EE negotiated protocol ${payment.negotiatedProtocolVersion}; discovery needs 1002",
                )
            } else {
                EeDiscoveryMapper.map(payment.listUnresolvedTransactions(), System.currentTimeMillis())
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            EeDiscoveryMapper.mapFailure(error)
        }
        val safe = when (outcome) {
            is EeDiscoveryOutcome.Complete -> mapOf("unresolved" to outcome.transactions.size.toString())
            is EeDiscoveryOutcome.Failed -> mapOf("failure" to outcome.failure.name, "listed" to outcome.partial.size.toString())
        }
        val result = InvocationResult(
            authoritative = outcome is EeDiscoveryOutcome.Complete,
            category = if (outcome is EeDiscoveryOutcome.Complete) "PASS" else "FAIL",
            errorCode = (outcome as? EeDiscoveryOutcome.Failed)?.failure?.name,
            message = when (outcome) {
                is EeDiscoveryOutcome.Complete -> "EE reports ${outcome.transactions.size} unresolved transaction(s)."
                is EeDiscoveryOutcome.Failed -> "EE discovery failed: ${outcome.failure} ${outcome.detail}"
            },
            durationMs = 0,
            sanitized = safe,
        )
        finish("IPaymentService", "listUnresolvedTransactions", safe, result, started)
        outcome
    }

    override suspend fun cancel(requestId: String): InvocationResult = withContext(ioDispatcher) {
        val started = System.currentTimeMillis()
        val safe = mapOf("requestId" to requestId)
        val result = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val op = requirePayment().cancel(requestId, "lab_cancel")
            InvocationResult(
                authoritative = true,
                category = if (op.success) "PASS" else "FAIL",
                errorCode = if (op.success) "OK" else op.errorCode.toString(),
                message = op.errorMessage.ifBlank { "cancel success=${op.success}" },
                durationMs = 0,
                sanitized = safe + mapOf("success" to op.success.toString(), "resultCategory" to if (op.success) "PASS" else "FAIL"),
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failure(SdkErrorMapper.map(Plane.PAYMENT, error), safe)
        }
        finish("IPaymentService", "cancelTransaction", safe, result, started)
    }

    override suspend fun replay(afterSequenceExclusive: Long, maxEvents: Int): InvocationResult =
        withContext(ioDispatcher) {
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
                ensurePlanes(setOf(Plane.PAYMENT))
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
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure(SdkErrorMapper.map(Plane.PAYMENT, error), safe)
            }
            finish("IPaymentService", "replayEvents", safe, result, started)
        }

    override suspend fun launchProductUi(surface: String): ExternalLaunchResult = withContext(ioDispatcher) {
        try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val descriptor = requirePayment().createProductUiLaunchDescriptor(surface)
            if (descriptor.launchToken.isBlank()) {
                val busy = descriptor.requestId.isNotBlank() &&
                    requirePayment().getStatus(descriptor.requestId).status == "BUSY"
                return@withContext ExternalLaunchResult(
                    false,
                    if (busy) {
                        "$surface BUSY. Another caller holds the reader. requestId=${descriptor.requestId}"
                    } else {
                        "$surface launch denied or unauthorized. launchToken blank. Mutual trust / PRODUCT_UI_LAUNCH privilege required."
                    },
                )
            }
            context.getSharedPreferences("product_ui_results", Context.MODE_PRIVATE)
                .edit()
                .putString("requestId", descriptor.requestId)
                .putString("surface", surface)
                .apply()
            val intent = descriptor.toProductUiIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ExternalLaunchResult(
                true,
                "$surface launch accepted. requestId=${descriptor.requestId}. Launch is not the action result.",
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val typed = SdkErrorMapper.map(Plane.PAYMENT, error)
            ExternalLaunchResult(false, "$surface launch failed: ${typed.code} ${typed.message}")
        }
    }

    override suspend fun recoverProductUiResult(): ExternalLaunchResult? = withContext(ioDispatcher) {
        val prefs = context.getSharedPreferences("product_ui_results", Context.MODE_PRIVATE)
        val requestId = prefs.getString("requestId", null) ?: return@withContext null
        val surface = prefs.getString("surface", "ACTION") ?: "ACTION"
        val status = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            requirePayment().getStatus(requestId)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val typed = SdkErrorMapper.map(Plane.PAYMENT, error)
            return@withContext ExternalLaunchResult(false, "$surface result unavailable: ${typed.code}")
        }
        if (status.error?.code == PaymentErrorCodes.NOT_FOUND ||
            (status.status.isBlank() && status.error != null)
        ) {
            val message = "$surface action result=NOT_FOUND requestId=$requestId certainty=${status.submissionCertainty}"
            prefs.edit().putString("lastResult", message).apply()
            return@withContext ExternalLaunchResult(false, message)
        }
        val terminal = status.status in setOf("COMPLETED", "CANCELLED", "TIMEOUT", "FAILED", "UNSUPPORTED_ACTION", "BUSY")
        if (!terminal) {
            return@withContext ExternalLaunchResult(
                true,
                "$surface action still ${status.status.ifBlank { "PENDING" }}. requestId=$requestId. Launch is not the action result.",
            )
        }
        val message = productUiResultMessage(surface, status.status, requestId, status.submissionCertainty, status.receiptPayloadJson)
        prefs.edit().putString("lastResult", message).apply()
        ExternalLaunchResult(
            status.error == null && status.status != "BUSY",
            message,
        )
    }

    override fun openExternal(action: String?): ExternalLaunchResult = ExternalLauncher.open(context, action)

    override fun setPreview(enabled: Boolean) {
        mutablePreview.value = enabled
    }

    override suspend fun reconnect() {
        if (mode == ExecutionMode.DEMO_SIMULATION) return connect()
        val allAlive = withContext(ioDispatcher) {
            trustVerified && Plane.entries.all { supervisor.link(it) != null && supervisor.isAlive(it) }
        }
        if (allAlive) {
            supervisor.acknowledgeLivePlanes()
            mutex.withLock { publishPlaneSummaryLocked(emptyMap()) }
            publish(
                mutableConnection.value.copy(
                    detail = "Reconnect: all planes answered. Nothing was rebound.",
                ),
            )
            return
        }
        // A dead or missing binder: drop every client and bind from scratch, re-verifying trust.
        note("Reconnect: a plane binder is dead or missing. Full unbind and bind. No financial request is sent.")
        connect()
    }

    override suspend fun beginCardEntry(requestId: String, correlationId: String): InvocationResult =
        withContext(ioDispatcher) {
            val started = System.currentTimeMillis()
            val safe = mapOf("requestId" to requestId, "correlationId" to correlationId)
            val result = try {
                if (!PaymentCorrelation.isUuidV4(correlationId)) {
                    throw GatewayError.InvalidArgument("correlationId must be a UUID v4.")
                }
                ensurePlanes(setOf(Plane.PAYMENT, Plane.ENTRY))
                val entry = requireEntry()
                activeEntrySession?.takeIf { it.operationId != correlationId }?.let { stale ->
                    runCatching { stale.release("superseded_by_new_payment") }
                    activeEntrySession = null
                    activeEntrySessionId = null
                }
                val adapterId = entry.discoverAdapters().adapters.firstOrNull { it.available }?.adapterId
                    ?: throw GatewayError.ServiceUnavailable(Plane.ENTRY, "No available card-entry adapter.")
                val opened = entry.openEntrySession(
                    adapterId = adapterId,
                    preferredTechnologies = CARD_ENTRY_TECHNOLOGIES,
                    timeoutMs = CARD_ENTRY_TIMEOUT_MS,
                    operationId = correlationId,
                )
                val session = opened.session
                if (!opened.success || session == null) {
                    InvocationResult(
                        authoritative = true,
                        category = "FAIL",
                        errorCode = opened.error?.name ?: "OPEN_FAILED",
                        message = opened.error?.message ?: "openEntrySession failed",
                        durationMs = 0,
                        sanitized = safe + mapOf("resultCategory" to "FAIL"),
                    )
                } else {
                    activeEntrySession = session
                    activeEntrySessionId = session.sessionId
                    activeEntryServiceInstanceId = entry.currentServiceInstanceId()
                    val detection = session.startDetection(CARD_ENTRY_TECHNOLOGIES, CARD_ENTRY_TIMEOUT_MS)
                    val descriptor = requirePayment().createLaunchDescriptor(requestId)
                    val launched = if (descriptor.launchToken.isBlank()) {
                        false
                    } else {
                        context.startActivity(descriptor.toPayIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        true
                    }
                    val category = if (detection.success && launched) "PASS" else "PARTIAL"
                    InvocationResult(
                        authoritative = true,
                        category = category,
                        errorCode = if (category == "PASS") "OK" else "CARD_ENTRY_INCOMPLETE",
                        message = "entrySession=opened operationId=correlationId detection=${detection.success} " +
                            "payScreen=${if (launched) "launched" else "launch token denied"}",
                        durationMs = 0,
                        sanitized = safe + mapOf("resultCategory" to category),
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure(error as? GatewayError ?: SdkErrorMapper.map(Plane.ENTRY, error), safe)
            }
            finish("IEEManager", "openEntrySession", safe, result, started)
        }

    override suspend fun releaseCardEntry(correlationId: String, reason: String) = withContext(ioDispatcher) {
        val session = activeEntrySession?.takeIf { it.operationId == correlationId } ?: return@withContext
        runCatching { session.release(reason) }
        activeEntrySession = null
        activeEntrySessionId = null
    }

    override suspend fun reconciliationReport(): ReconciliationOutcome = withContext(ioDispatcher) {
        val started = System.currentTimeMillis()
        val outcome = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val payment = requirePayment()
            if (payment.negotiatedProtocolVersion < EeProtocolGate.MIN_RECONCILIATION_PROTOCOL) {
                ReconciliationOutcome.Failed(
                    "PROTOCOL_UNSUPPORTED",
                    "EE negotiated protocol ${payment.negotiatedProtocolVersion}; the reconciliation report needs " +
                        "${EeProtocolGate.MIN_RECONCILIATION_PROTOCOL}.",
                )
            } else {
                ReconciliationReportParser.parse(payment.getReconciliationReport())
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val typed = error as? GatewayError ?: SdkErrorMapper.map(Plane.PAYMENT, error)
            ReconciliationOutcome.Failed(typed.code, typed.message ?: typed.code)
        }
        val result = when (outcome) {
            is ReconciliationOutcome.Report -> InvocationResult(
                authoritative = true,
                category = "PASS",
                errorCode = "OK",
                message = "records=${outcome.report.records.size} eligible=${outcome.report.eligibleCount}",
                durationMs = 0,
            )
            is ReconciliationOutcome.Failed -> InvocationResult(false, "FAIL", outcome.code, outcome.detail, 0)
        }
        finish("IPaymentService", "getReconciliationReport", emptyMap(), result, started)
        outcome
    }

    override suspend fun requestSyntheticAttestation(
        requestIds: List<String>,
        evidenceRef: String,
        makerId: String,
    ): AttestationStepResult = attestationStep("requestSyntheticAttestation", EeProtocolGate.MIN_RECONCILIATION_PROTOCOL) {
        it.requestSyntheticAttestation(requestIds, evidenceRef, makerId)
    }

    override suspend fun requestHistoricalEvidenceAttestation(
        requestIds: List<String>,
        creatingApkSha256: String,
        assessmentSha256: String,
        perRequestEvidenceSha256: String,
        makerId: String,
    ): AttestationStepResult =
        attestationStep("requestHistoricalEvidenceAttestation", EeProtocolGate.MIN_HISTORICAL_ATTESTATION_PROTOCOL) {
            it.requestHistoricalEvidenceAttestation(requestIds, creatingApkSha256, assessmentSha256, perRequestEvidenceSha256, makerId)
        }

    override suspend fun approveSyntheticAttestation(pendingRequestId: String, checkerId: String): AttestationStepResult =
        attestationStep("approveSyntheticAttestation", EeProtocolGate.MIN_RECONCILIATION_PROTOCOL) {
            it.approveSyntheticAttestation(pendingRequestId, checkerId)
        }

    override suspend fun requestAttestationChallenge(
        requestIds: List<String>,
        reason: String,
        creatingApkSha256: String,
        assessmentSha256: String,
        perRequestEvidenceSha256: String,
    ): AttestationStepResult = attestationStep("requestAttestationChallenge", EeProtocolGate.MIN_AUTHENTICATED_ATTESTATION_PROTOCOL) {
        it.requestAttestationChallenge(requestIds, reason, creatingApkSha256, assessmentSha256, perRequestEvidenceSha256)
    }.let { step ->
        if (!step.success) step
        else {
            val pending = AttestationChallengeParser.pendingRequestId(step.detail)
            step.copy(pendingRequestId = pending, detail = step.detail)
        }
    }

    override suspend fun submitAttestationApprovalToken(token: String): AttestationStepResult =
        attestationStep("submitAttestationApprovalToken", EeProtocolGate.MIN_AUTHENTICATED_ATTESTATION_PROTOCOL) {
            it.submitAttestationApprovalToken(token)
        }

    private suspend fun attestationStep(
        methodName: String,
        minProtocol: Int,
        call: (PaymentClient) -> PaymentOperationResult,
    ): AttestationStepResult = withContext(ioDispatcher) {
        val started = System.currentTimeMillis()
        val step = try {
            ensurePlanes(setOf(Plane.PAYMENT))
            val payment = requirePayment()
            if (payment.negotiatedProtocolVersion < minProtocol) {
                AttestationStepResult(
                    false,
                    null,
                    "PROTOCOL_UNSUPPORTED",
                    "EE negotiated protocol ${payment.negotiatedProtocolVersion}; $methodName needs $minProtocol.",
                )
            } else {
                val op = call(payment)
                val challenge = methodName == "requestAttestationChallenge"
                AttestationStepResult(
                    success = op.success,
                    pendingRequestId = when {
                        !op.success || op.state.isNullOrBlank() -> null
                        challenge -> AttestationChallengeParser.pendingRequestId(op.state)
                        methodName.startsWith("request") -> op.state
                        else -> null
                    },
                    errorCode = if (op.success) "OK" else op.errorCode.toString(),
                    detail = when {
                        op.success && challenge -> op.state.orEmpty()
                        else -> op.errorMessage.ifBlank { "state=${op.state}" }
                    },
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val typed = error as? GatewayError ?: SdkErrorMapper.map(Plane.PAYMENT, error)
            AttestationStepResult(false, null, typed.code, typed.message ?: typed.code)
        }
        val result = InvocationResult(
            authoritative = step.errorCode != "PROTOCOL_UNSUPPORTED",
            category = if (step.success) "PASS" else "FAIL",
            errorCode = step.errorCode,
            message = step.detail,
            durationMs = 0,
        )
        finish("IPaymentService", methodName, emptyMap(), result, started)
        step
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
            "submitTransaction" -> throw GatewayError.InvalidArgument("Use gateway.submit(TransactionDraft) for typed submit.")
            "getTransactionStatus" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) throw GatewayError.InvalidArgument("requestId required")
                val snapshot = payment.getStatus(requestId)
                ok(snapshot.status ?: "UNKNOWN", mapOf("status" to (snapshot.status ?: ""), "terminal" to snapshot.submissionCertainty.toString()))
            }
            "cancelTransaction" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) throw GatewayError.InvalidArgument("requestId required")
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
                if (listenerId.isBlank()) throw GatewayError.InvalidArgument("listenerId required")
                val op = payment.unregisterListener(listenerId)
                ok("success=${op.success}", mapOf("success" to op.success.toString()))
            }
            "replayEvents" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) throw GatewayError.InvalidArgument("requestId required")
                val after = fields["afterSequenceExclusive"]?.toLongOrNull() ?: 0L
                val max = fields["maxEvents"]?.toIntOrNull() ?: 50
                val page = payment.replayEvents(requestId, after, max)
                ok("events=${page.events.size}", mapOf("eventCount" to page.events.size.toString()))
            }
            "createPaymentLaunchDescriptor" -> {
                val requestId = fields["requestId"].orEmpty()
                if (requestId.isBlank()) throw GatewayError.InvalidArgument("requestId required")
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
                ok(
                    "scope=$scope chars=${effective.length}",
                    mapOf("scope" to scope, "chars" to effective.length.toString(), "effective" to effective.take(4000)),
                )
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
                if (adapterId.isBlank()) throw GatewayError.InvalidArgument("adapterId required")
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
                    ?: throw GatewayError.InvalidArgument("No available adapter")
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
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: throw GatewayError.InvalidArgument("sessionId required")
                val queried = entry.querySession(sessionId, fields["expectedServiceInstanceId"] ?: activeEntryServiceInstanceId)
                ok("success=${queried.success}", mapOf("success" to queried.success.toString()))
            }
            interfaceName == "IEEManager" && methodName == "closeEntrySession" -> {
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: throw GatewayError.InvalidArgument("sessionId required")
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
                val sessionId = fields["sessionId"] ?: activeEntrySessionId ?: throw GatewayError.InvalidArgument("sessionId required")
                val outcome = entry.resolveUnknownOutcome(sessionId, fields["resolutionNote"] ?: "lab_resolve")
                ok("success=${outcome.success}", mapOf("success" to outcome.success.toString()))
            }
            interfaceName == "IEntrySession" -> {
                val session = activeEntrySession
                    ?: throw GatewayError.InvalidArgument("No active entry session. Execute IEEManager.openEntrySession first.")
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

    private fun planeFor(interfaceName: String): Plane? = when (interfaceName) {
        "IPaymentService" -> Plane.PAYMENT
        "IConfigurationService" -> Plane.CONFIGURATION
        "IEEManager", "IEntrySession" -> Plane.ENTRY
        else -> null
    }

    private fun requirePayment(): PaymentClient =
        (supervisor.link(Plane.PAYMENT) as? SdkPaymentLink)?.client?.takeIf { it.isConnected() }
            ?: throw GatewayError.PlaneNotConnected(Plane.PAYMENT)

    private fun requireConfiguration(): ConfigurationClient =
        (supervisor.link(Plane.CONFIGURATION) as? SdkConfigurationLink)?.client?.takeIf { it.isConnected() }
            ?: throw GatewayError.PlaneNotConnected(Plane.CONFIGURATION)

    private fun requireEntry(): EeIpcClient =
        (supervisor.link(Plane.ENTRY) as? SdkEntryLink)?.client?.takeIf { supervisor.isConnected(Plane.ENTRY) }
            ?: throw GatewayError.PlaneNotConnected(Plane.ENTRY)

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
            mutableConnection.update { it.copy(lastSuccessfulCallEpochMs = finished) }
        }
        return timed
    }

    private fun applyLinks(
        snapshot: ConnectionSnapshot,
        links: Map<Plane, PlaneLinkState>,
        driveState: Boolean = true,
    ): ConnectionSnapshot {
        if (snapshot.planeLinks == links) return snapshot
        val paymentUp = links[Plane.PAYMENT] == PlaneLinkState.CONNECTED
        val configurationUp = links[Plane.CONFIGURATION] == PlaneLinkState.CONNECTED
        val entryUp = links[Plane.ENTRY] == PlaneLinkState.CONNECTED
        val reconnecting = links.filterValues { it == PlaneLinkState.RECONNECTING }.keys
        val linkDriven = driveState && trustVerified && snapshot.state in LINK_DRIVEN_STATES
        val upCount = listOf(paymentUp, configurationUp, entryUp).count { it }
        return snapshot.copy(
            planeLinks = links,
            paymentConnected = paymentUp,
            configurationConnected = configurationUp,
            entryConnected = entryUp,
            transportAuthentic = if (linkDriven) upCount > 0 else snapshot.transportAuthentic,
            state = if (!linkDriven) {
                snapshot.state
            } else {
                when (upCount) {
                    3 -> ConnectionState.CONNECTED
                    0 -> ConnectionState.DISCONNECTED
                    else -> ConnectionState.PARTIALLY_CONNECTED
                }
            },
            detail = when {
                linkDriven && reconnecting.isNotEmpty() ->
                    "Reconnecting ${reconnecting.joinToString()}. No financial request is resent on reconnect."
                linkDriven && snapshot.detail.startsWith("Reconnecting ") ->
                    "Planes up: $upCount of 3. payment=$paymentUp configuration=$configurationUp entry=$entryUp."
                else -> snapshot.detail
            },
        )
    }

    private fun tearDownClients() {
        trustVerified = false
        supervisor.disconnectAll()
        activeEntrySessionId = null
        activeEntryServiceInstanceId = null
        activeEntrySession = null
    }

    private fun publish(snapshot: ConnectionSnapshot) {
        mutableConnection.value = applyLinks(snapshot.copy(planeLinks = emptyMap()), supervisor.states.value, driveState = false)
    }

    private fun baseSnapshot(detail: String) = ConnectionSnapshot(
        state = ConnectionState.DISCONNECTED,
        executionMode = mode,
        detail = detail,
        sdkStatus = if (SdkArtifacts.PRESENT) SdkArtifacts.STATUS else "ARTIFACT_MISSING",
        productionQualified = false,
    )

    companion object {
        /** Sanitized submit-result key: the correlationId the EE echoed (UUID v4 only). */
        const val EE_CORRELATION_KEY = "eeCorrelationId"
        /** Sanitized submit-result key: whether the EE requires its PAY screen for this payment. */
        const val LAUNCH_REQUIRED_KEY = "launchRequired"
        private const val CARD_ENTRY_TIMEOUT_MS = 60_000L
        // The Topwise MP45P adapter exposes contact entry only and rejects CONTACTLESS.
        private val CARD_ENTRY_TECHNOLOGIES = listOf("CONTACT")

        /** extensionsJson for the EE lifecycle contract. Only a validated UUID v4 is written, so no escaping is needed. */
        internal fun correlationExtensions(correlationId: String): String? =
            if (PaymentCorrelation.isUuidV4(correlationId)) "{\"correlationId\":\"$correlationId\"}" else null

        private fun receiptText(json: String?): String? {
            if (json.isNullOrBlank()) return null
            val receipt = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return null
            fun field(key: String) = receipt.optString(key).ifBlank { "unavailable" }
            val amount = if (receipt.optString("currency").isBlank()) {
                "unavailable"
            } else {
                val minor = receipt.optLong("amountMinor")
                "${receipt.optString("currency")} ${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"
            }
            return listOf(
                "Masked PAN: ${field("maskedPan")}",
                "Card scheme: ${field("cardScheme")}",
                "Cardholder: ${field("cardholderName")}",
                "STAN: ${field("stan")}",
                "RRN: ${field("rrn")}",
                "Amount: $amount",
                "Date: ${field("date")}",
                "Time: ${field("time")}",
                "AID: ${field("aid")}",
                "Processor: ${field("processor")}",
                "Response message: ${field("responseMessage")}",
                "Response code: ${field("responseCode")}",
            ).joinToString("\n")
        }

        private fun receiptFields(json: String?): Map<String, String> {
            if (json.isNullOrBlank()) return emptyMap()
            return mapOf("receiptPayload" to json.take(2000))
        }

        private val LINK_DRIVEN_STATES = setOf(
            ConnectionState.CONNECTED,
            ConnectionState.PARTIALLY_CONNECTED,
            ConnectionState.DISCONNECTED,
            ConnectionState.SERVICE_UNAVAILABLE,
        )
    }
}

internal fun productUiResultMessage(
    surface: String,
    status: String,
    requestId: String,
    certainty: String,
    detail: String?,
): String {
    if (surface.equals("SETTINGS", ignoreCase = true) &&
        status == "COMPLETED" &&
        detail == "settings_saved"
    ) {
        return "Settings saved successfully"
    }
    return "$surface action result=$status requestId=$requestId certainty=$certainty"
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
