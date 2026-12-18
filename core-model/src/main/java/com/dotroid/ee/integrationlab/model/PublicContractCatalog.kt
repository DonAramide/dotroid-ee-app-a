package com.dotroid.ee.integrationlab.model

object PublicContractCatalog {
    private const val NOTE =
        "Reconciled against PUBLIC_API_INVENTORY.json / SDK 0.5.1-e32-lab / commit 1423f8b."

    val all: List<PublicMethodRecord> = buildList {
        payment("getServiceInfo", "PaymentServiceInfo getServiceInfo()", "NONE", "none", "PaymentServiceInfo")
        payment("getProtocolVersion", "int getProtocolVersion()", "NONE", "none", "int")
        payment("getCapabilities", "PaymentCapabilities getCapabilities()", "NONE", "none", "PaymentCapabilities")
        payment(
            "negotiateProtocol",
            "PaymentProtocolNegotiation negotiateProtocol(int clientProtocolVersion, String clientInstanceId)",
            "NONE",
            "int clientProtocolVersion, String clientInstanceId",
            "PaymentProtocolNegotiation",
        )
        payment(
            "submitTransaction",
            "PaymentSubmitResult submitTransaction(PaymentTransactionRequest request, IPaymentCallback callback)",
            "PAYMENT_SUBMIT",
            "PaymentTransactionRequest request, IPaymentCallback callback",
            "PaymentSubmitResult",
            availability = ContractAvailability.IMPLEMENTED_BUT_GATED,
            notes = "$NOTE Payment submit may be gated (PAYMENTS_DISABLED).",
        )
        payment(
            "getTransactionStatus",
            "PaymentStatusSnapshot getTransactionStatus(String requestId)",
            "PAYMENT_STATUS_READ",
            "String requestId",
            "PaymentStatusSnapshot",
        )
        payment(
            "cancelTransaction",
            "PaymentOperationResult cancelTransaction(String requestId, String reason)",
            "PAYMENT_CANCEL",
            "String requestId, String reason",
            "PaymentOperationResult",
        )
        payment(
            "registerTransactionListener",
            "PaymentOperationResult registerTransactionListener(String listenerId, String requestIdOrNull, IPaymentCallback callback)",
            "PAYMENT_EVENT_LISTEN",
            "String listenerId, String requestIdOrNull, IPaymentCallback callback",
            "PaymentOperationResult",
        )
        payment(
            "unregisterTransactionListener",
            "PaymentOperationResult unregisterTransactionListener(String listenerId)",
            "NONE",
            "String listenerId",
            "PaymentOperationResult",
        )
        payment(
            "replayEvents",
            "PaymentEventReplayPage replayEvents(String requestId, long afterSequenceExclusive, int maxEvents)",
            "PAYMENT_STATUS_READ",
            "String requestId, long afterSequenceExclusive, int maxEvents",
            "PaymentEventReplayPage",
        )
        payment(
            "createPaymentLaunchDescriptor",
            "PaymentLaunchDescriptor createPaymentLaunchDescriptor(String requestId)",
            "NONE",
            "String requestId",
            "PaymentLaunchDescriptor",
        )
        payment(
            "createProductUiLaunchDescriptor",
            "PaymentLaunchDescriptor createProductUiLaunchDescriptor(String surface)",
            "PRODUCT_UI_LAUNCH",
            "String surface",
            "PaymentLaunchDescriptor",
            ui = "SETTINGS|UPDATES",
            notes = "$NOTE surface=SETTINGS|UPDATES.",
        )
        add(callback("IPaymentCallback", "onPaymentEvent", "void onPaymentEvent(PaymentEvent event)", "PaymentEvent event"))
        config(
            "getConfigurationSchema",
            "String getConfigurationSchema()",
            "CONFIG_SCHEMA_READ",
            "none",
            "String",
        )
        config(
            "getEffectiveConfiguration",
            "String getEffectiveConfiguration(String scope)",
            "CONFIG_READ",
            "String scope",
            "String",
        )
        config(
            "validateConfiguration",
            "ConfigValidationResult validateConfiguration(ConfigDocument document)",
            "CONFIG_VALIDATE",
            "ConfigDocument document",
            "ConfigValidationResult",
        )
        config(
            "applyConfiguration",
            "ConfigApplyResult applyConfiguration(ConfigDocument document)",
            "CONFIG_WRITE",
            "ConfigDocument document",
            "ConfigApplyResult",
        )
        config(
            "resetConfiguration",
            "ConfigApplyResult resetConfiguration(String scope, String reason, long expectedConfigurationVersion)",
            "CONFIG_WRITE",
            "String scope, String reason, long expectedConfigurationVersion",
            "ConfigApplyResult",
        )
        entry("IEEManager", "getServiceInfo", "EeServiceInfoDto getServiceInfo()", "none", "EeServiceInfoDto")
        entry("IEEManager", "getProtocolVersion", "int getProtocolVersion()", "none", "int")
        entry("IEEManager", "getServiceInstanceId", "String getServiceInstanceId()", "none", "String")
        entry("IEEManager", "getSupportedIpcCapabilities", "List<String> getSupportedIpcCapabilities()", "none", "List<String>")
        entry("IEEManager", "getHealthService", "IEEHealth getHealthService()", "none", "IEEHealth")
        entry("IEEManager", "getServiceHealth", "EeHealthDto getServiceHealth()", "none", "EeHealthDto")
        entry(
            "IEEManager",
            "negotiateProtocol",
            "IpcOperationResultDto negotiateProtocol(int clientProtocolVersion, String clientId)",
            "int clientProtocolVersion, String clientId",
            "IpcOperationResultDto",
        )
        entry(
            "IEEManager",
            "discoverAdapters",
            "List<AdapterMetadataDto> discoverAdapters(String requestId)",
            "String requestId",
            "List<AdapterMetadataDto>",
        )
        entry("IEEManager", "getAdapterInfo", "IAdapterInfo getAdapterInfo(String adapterId)", "String adapterId", "IAdapterInfo")
        entry(
            "IEEManager",
            "openEntrySession",
            "OpenEntrySessionResponseDto openEntrySession(OpenEntrySessionRequestDto request)",
            "OpenEntrySessionRequestDto request",
            "OpenEntrySessionResponseDto",
        )
        entry(
            "IEEManager",
            "querySession",
            "EntrySessionSnapshotDto querySession(String sessionId, String expectedServiceInstanceId)",
            "String sessionId, String expectedServiceInstanceId",
            "EntrySessionSnapshotDto",
        )
        entry(
            "IEEManager",
            "closeEntrySession",
            "IpcOperationResultDto closeEntrySession(String requestId, String sessionId, String expectedServiceInstanceId, String reason)",
            "String requestId, String sessionId, String expectedServiceInstanceId, String reason",
            "IpcOperationResultDto",
        )
        entry(
            "IEEManager",
            "registerClientCallback",
            "IpcOperationResultDto registerClientCallback(String clientId, IEntryCallback callback)",
            "String clientId, IEntryCallback callback",
            "IpcOperationResultDto",
        )
        entry(
            "IEEManager",
            "unregisterClientCallback",
            "IpcOperationResultDto unregisterClientCallback(String clientId)",
            "String clientId",
            "IpcOperationResultDto",
        )
        entry(
            "IEEManager",
            "resolveUnknownOutcome",
            "IpcOperationResultDto resolveUnknownOutcome(String requestId, String sessionId, String resolutionNote)",
            "String requestId, String sessionId, String resolutionNote",
            "IpcOperationResultDto",
        )
        session("getSessionId", "String getSessionId()", "none", "String")
        session("getOperationId", "String getOperationId()", "none", "String")
        session("getServiceInstanceId", "String getServiceInstanceId()", "none", "String")
        session("getState", "String getState()", "none", "String")
        session("getSupportedEntryTechnologies", "List<String> getSupportedEntryTechnologies()", "none", "List<String>")
        session("readNonFinancialStatus", "EntrySessionSnapshotDto readNonFinancialStatus()", "none", "EntrySessionSnapshotDto")
        session(
            "startDetection",
            "IpcOperationResultDto startDetection(StartDetectionRequestDto request, IEntryCallback callback)",
            "StartDetectionRequestDto request, IEntryCallback callback",
            "IpcOperationResultDto",
            availability = ContractAvailability.IMPLEMENTED_BUT_GATED,
            notes = "$NOTE Card-present hardware may be gated (CARD_PRESENT_ENABLED).",
        )
        session(
            "cancelDetection",
            "IpcOperationResultDto cancelDetection(String requestId, String reason)",
            "String requestId, String reason",
            "IpcOperationResultDto",
        )
        session(
            "requestSafeCleanup",
            "IpcOperationResultDto requestSafeCleanup(String requestId, String reason)",
            "String requestId, String reason",
            "IpcOperationResultDto",
        )
        session(
            "releaseSession",
            "IpcOperationResultDto releaseSession(String requestId, String reason)",
            "String requestId, String reason",
            "IpcOperationResultDto",
        )
        add(callback("IEntryCallback", "onEntryEvent", "void onEntryEvent(EntryEventDto event)", "EntryEventDto event"))
        entry("IEEHealth", "getHealth", "EeHealthDto getHealth()", "none", "EeHealthDto")
        entry("IAdapterInfo", "getMetadata", "AdapterMetadataDto getMetadata()", "none", "AdapterMetadataDto")
        add(
            PublicMethodRecord(
                interfaceName = "QuickMic",
                methodName = "capabilityStatus",
                signature = "No public method is defined.",
                plane = "Future",
                requestType = "none",
                responseType = "none",
                privilege = "NONE",
                ownership = "Not applicable",
                protocol = "None",
                environment = "FUTURE_INTEGRATION",
                availability = ContractAvailability.NOT_APPLICABLE,
                positiveTestId = "NA-QUICKMIC",
                negativeTestId = "NA-QUICKMIC",
                recoveryTestId = "NA-QUICKMIC",
                uiLocation = "PAY",
                automatedTestId = "AUTO-QUICKMIC",
                notes = "QuickMic has no authoritative public contract. App A does not implement PIN cryptography.",
            ),
        )
    }

    fun byPlane(plane: String): List<PublicMethodRecord> = all.filter { it.plane == plane }

    private fun MutableList<PublicMethodRecord>.entry(
        iface: String,
        name: String,
        signature: String,
        request: String,
        response: String,
    ) = add(
        method(
            plane = "Entry",
            iface = iface,
            name = name,
            signature = signature,
            privilege = "ENTRY_ACCESS",
            request = request,
            response = response,
            ui = "Entry console",
            protocol = AppBIdentity.EXPECTED_ENTRY_PROTOCOL,
        ),
    )

    private fun MutableList<PublicMethodRecord>.session(
        name: String,
        signature: String,
        request: String,
        response: String,
        availability: ContractAvailability = ContractAvailability.IMPLEMENTED_AND_AVAILABLE,
        notes: String = NOTE,
    ) = add(
        method(
            plane = "Entry",
            iface = "IEntrySession",
            name = name,
            signature = signature,
            privilege = "ENTRY_ACCESS",
            request = request,
            response = response,
            ui = "Entry console",
            availability = availability,
            protocol = AppBIdentity.EXPECTED_ENTRY_PROTOCOL,
            notes = notes,
        ),
    )

    private fun MutableList<PublicMethodRecord>.payment(
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
        availability: ContractAvailability = ContractAvailability.IMPLEMENTED_AND_AVAILABLE,
        ui: String = "PAY",
        notes: String = NOTE,
    ) = add(
        method(
            plane = "Payment",
            iface = "IPaymentService",
            name = name,
            signature = signature,
            privilege = privilege,
            request = request,
            response = response,
            ui = ui,
            availability = availability,
            protocol = AppBIdentity.EXPECTED_PAYMENT_PROTOCOL,
            notes = notes,
        ),
    )

    private fun MutableList<PublicMethodRecord>.config(
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
    ) = add(
        method(
            plane = "Configuration",
            iface = "IConfigurationService",
            name = name,
            signature = signature,
            privilege = privilege,
            request = request,
            response = response,
            ui = "SETTINGS",
            protocol = AppBIdentity.EXPECTED_PAYMENT_PROTOCOL,
        ),
    )

    private fun callback(iface: String, name: String, signature: String, request: String): PublicMethodRecord =
        method(
            plane = "Callback",
            iface = iface,
            name = name,
            signature = signature,
            privilege = "CALLBACK",
            request = request,
            response = "void",
            ui = "UPDATES",
            protocol = if (iface == "IEntryCallback") {
                AppBIdentity.EXPECTED_ENTRY_PROTOCOL
            } else {
                AppBIdentity.EXPECTED_PAYMENT_PROTOCOL
            },
        )

    private fun method(
        plane: String,
        iface: String,
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
        ui: String,
        availability: ContractAvailability = ContractAvailability.IMPLEMENTED_AND_AVAILABLE,
        protocol: String = AppBIdentity.EXPECTED_PAYMENT_PROTOCOL,
        notes: String = NOTE,
    ) = PublicMethodRecord(
        interfaceName = iface,
        methodName = name,
        signature = "SDK_0.5.1-e32-lab $signature",
        plane = plane,
        requestType = request,
        responseType = response,
        privilege = privilege,
        ownership = "Caller owns request parcels and callback binders defined by the AIDL.",
        protocol = protocol,
        environment = "LAB",
        availability = availability,
        positiveTestId = "POS-$iface-$name",
        negativeTestId = "NEG-$iface-$name",
        recoveryTestId = "REC-$iface-$name",
        uiLocation = ui,
        automatedTestId = "AUTO-$iface-$name",
        notes = notes,
    )
}
