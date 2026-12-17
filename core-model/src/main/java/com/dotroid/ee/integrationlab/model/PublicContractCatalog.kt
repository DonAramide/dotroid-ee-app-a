package com.dotroid.ee.integrationlab.model

object PublicContractCatalog {
    private const val NOTE =
        "App B repository and checked-in AIDL were not on this machine. " +
            "The signature is the directive expectation and is not a verified Binder contract."

    val all: List<PublicMethodRecord> = buildList {
        entry("IEEManager", "getServiceInfo", "ServiceInfo getServiceInfo()", "ENTRY_ACCESS", "none", "ServiceInfo")
        entry("IEEManager", "getProtocolVersion", "String getProtocolVersion()", "ENTRY_ACCESS", "none", "String")
        entry("IEEManager", "getServiceInstanceId", "String getServiceInstanceId()", "ENTRY_ACCESS", "none", "String")
        entry("IEEManager", "getSupportedIpcCapabilities", "List getSupportedIpcCapabilities()", "ENTRY_ACCESS", "none", "List")
        entry("IEEManager", "getHealthService", "IBinder getHealthService()", "ENTRY_ACCESS", "none", "IBinder")
        entry("IEEManager", "getServiceHealth", "Health getServiceHealth()", "ENTRY_ACCESS", "none", "Health")
        entry("IEEManager", "negotiateProtocol", "Negotiation negotiateProtocol(int requested)", "ENTRY_ACCESS", "int", "Negotiation")
        entry("IEEManager", "discoverAdapters", "List discoverAdapters()", "ENTRY_ACCESS", "none", "List")
        entry("IEEManager", "getAdapterInfo", "AdapterInfo getAdapterInfo(String adapterId)", "ENTRY_ACCESS", "String", "AdapterInfo")
        entry("IEEManager", "openEntrySession", "Session openEntrySession(OpenRequest request)", "ENTRY_ACCESS", "OpenRequest", "Session")
        entry("IEEManager", "querySession", "Session querySession(String sessionId)", "ENTRY_ACCESS", "String", "Session")
        entry("IEEManager", "closeEntrySession", "void closeEntrySession(String sessionId)", "ENTRY_ACCESS", "String", "void")
        entry("IEEManager", "registerClientCallback", "void registerClientCallback(IEntryCallback callback)", "ENTRY_ACCESS", "IEntryCallback", "void")
        entry("IEEManager", "unregisterClientCallback", "void unregisterClientCallback(IEntryCallback callback)", "ENTRY_ACCESS", "IEntryCallback", "void")
        entry("IEEManager", "resolveUnknownOutcome", "Outcome resolveUnknownOutcome(String reference)", "ENTRY_ACCESS", "String", "Outcome")
        session("startDetection", "void startDetection()", "none", "void")
        session("cancelDetection", "void cancelDetection()", "none", "void")
        session("readNonFinancialStatus", "Status readNonFinancialStatus()", "none", "Status")
        session("requestSafeCleanup", "void requestSafeCleanup()", "none", "void")
        session("releaseSession", "void releaseSession()", "none", "void")
        add(callback("IEntryCallback", "onEntryEvent", "void onEntryEvent(EntryEvent event)"))
        payment("getServiceInfo", "ServiceInfo getServiceInfo()", "PAYMENT_STATUS_READ", "none", "ServiceInfo")
        payment("getProtocolVersion", "String getProtocolVersion()", "PAYMENT_STATUS_READ", "none", "String")
        payment("getCapabilities", "Capabilities getCapabilities()", "PAYMENT_STATUS_READ", "none", "Capabilities")
        payment("negotiateProtocol", "Negotiation negotiateProtocol(int requested)", "PAYMENT_SUBMIT", "int", "Negotiation")
        payment("submitTransaction", "Acceptance submitTransaction(PaymentTransactionRequest request)", "PAYMENT_SUBMIT", "PaymentTransactionRequest", "Acceptance")
        payment("getTransactionStatus", "Status getTransactionStatus(String requestId)", "PAYMENT_STATUS_READ", "String", "Status")
        payment("cancelTransaction", "CancelResult cancelTransaction(String requestId)", "PAYMENT_SUBMIT", "String", "CancelResult")
        payment("registerTransactionListener", "void registerTransactionListener(IPaymentCallback callback)", "PAYMENT_EVENT_LISTEN", "IPaymentCallback", "void")
        payment("unregisterTransactionListener", "void unregisterTransactionListener(IPaymentCallback callback)", "PAYMENT_EVENT_LISTEN", "IPaymentCallback", "void")
        payment("replayEvents", "PaymentEventReplayPage replayEvents(ReplayRequest request)", "PAYMENT_EVENT_LISTEN", "ReplayRequest", "PaymentEventReplayPage")
        payment("createPaymentLaunchDescriptor", "LaunchDescriptor createPaymentLaunchDescriptor(String transactionId)", "PAYMENT_SUBMIT", "String", "LaunchDescriptor")
        add(callback("IPaymentCallback", "onPaymentEvent", "void onPaymentEvent(PaymentEvent event)"))
        config("getConfigurationSchema", "Schema getConfigurationSchema()", "CONFIG_READ", "none", "Schema")
        config("getEffectiveConfiguration", "Configuration getEffectiveConfiguration()", "CONFIG_READ", "none", "Configuration")
        config("validateConfiguration", "Validation validateConfiguration(Configuration candidate)", "CONFIG_READ", "Configuration", "Validation")
        config("applyConfiguration", "ApplyResult applyConfiguration(Configuration candidate)", "CONFIG_WRITE", "Configuration", "ApplyResult")
        config("resetConfiguration", "ApplyResult resetConfiguration()", "CONFIG_WRITE", "none", "ApplyResult")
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
        privilege: String,
        request: String,
        response: String,
    ) = add(method("Entry", iface, name, signature, privilege, request, response, "Entry console"))

    private fun MutableList<PublicMethodRecord>.session(
        name: String,
        signature: String,
        request: String,
        response: String,
    ) = add(method("Entry", "IEntrySession", name, signature, "ENTRY_ACCESS", request, response, "Entry console"))

    private fun MutableList<PublicMethodRecord>.payment(
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
    ) = add(method("Payment", "IPaymentService", name, signature, privilege, request, response, "PAY"))

    private fun MutableList<PublicMethodRecord>.config(
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
    ) = add(method("Configuration", "IConfigurationService", name, signature, privilege, request, response, "SETTINGS"))

    private fun callback(iface: String, name: String, signature: String): PublicMethodRecord =
        method("Callback", iface, name, signature, "CALLBACK", "event", "void", "UPDATES")

    private fun method(
        plane: String,
        iface: String,
        name: String,
        signature: String,
        privilege: String,
        request: String,
        response: String,
        ui: String,
    ) = PublicMethodRecord(
        interfaceName = iface,
        methodName = name,
        signature = "EXPECTED_UNVERIFIED $signature",
        plane = plane,
        requestType = request,
        responseType = response,
        privilege = privilege,
        ownership = "Caller ownership is required where the real contract defines it. Unverified.",
        protocol = AppBIdentity.EXPECTED_PAYMENT_PROTOCOL + " expected, unverified",
        environment = "LAB / Synthetic",
        availability = ContractAvailability.DOCUMENTED_NOT_IMPLEMENTED,
        positiveTestId = "POS-$iface-$name",
        negativeTestId = "NEG-$iface-$name",
        recoveryTestId = "REC-$iface-$name",
        uiLocation = ui,
        automatedTestId = "AUTO-$iface-$name",
        notes = NOTE,
    )
}
