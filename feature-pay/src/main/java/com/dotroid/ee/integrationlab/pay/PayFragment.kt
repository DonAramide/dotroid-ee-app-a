package com.dotroid.ee.integrationlab.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.ipc.FlowSubmitResult
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.ipc.InquiryResult
import com.dotroid.ee.integrationlab.ipc.LabIntegrationGateway
import com.dotroid.ee.integrationlab.ipc.PaymentFlow
import com.dotroid.ee.integrationlab.model.AdmissionRefusals
import com.dotroid.ee.integrationlab.model.BlockReason
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.LedgerGate
import com.dotroid.ee.integrationlab.model.Money
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.StatusClassifier
import com.dotroid.ee.integrationlab.model.StatusVerdict
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.integrationlab.model.RequestPhase
import com.dotroid.ee.integrationlab.model.RestrictedTerminalConfiguration
import com.dotroid.ee.integrationlab.model.TerminalPaymentConfiguration
import com.dotroid.ee.integrationlab.model.TransactionCatalogue
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.pay.databinding.FragmentPayBinding
import com.dotroid.ee.integrationlab.storage.LocalRequestReferenceEntity
import com.dotroid.ee.integrationlab.storage.StorageHost
import kotlinx.coroutines.launch

class PayFragment : Fragment() {
    private var binding: FragmentPayBinding? = null
    private var flow: PaymentFlow? = null
    private var paymentLink: PlaneLinkState? = null
    private var busy = true
    private var configuration = TerminalPaymentConfiguration.unavailable("Loading terminal configuration…")
    private var restricted = RestrictedTerminalConfiguration.unavailable("Loading restricted configuration…")
    private var lastSnapshot: ConnectionSnapshot? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentPayBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = binding ?: return
        screen.payNotice.text = "Amount and authorized transaction type only. Merchant, terminal, currency and processor routing come from the institution assignment."
        screen.submitButton.setOnClickListener { submit() }
        screen.engineeringTestButton.setOnClickListener { submitEngineeringTest() }
        screen.statusButton.setOnClickListener { query() }
        screen.cancelButton.setOnClickListener { cancel() }
        screen.typeSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateOriginalVisibility()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val payFlow = PayFlowHolder.obtain(requireActivity().application)
            flow = payFlow
            refresh()
            payFlow.recover()?.let { showInquiry(it, "Recovery status inquiry") }
            loadConfiguration()
            busy = false
            refresh()
            gateway().connection.collect { onConnection(it) }
        }
    }

    private fun gateway() = (requireActivity().application as GatewayHost).gateway

    private suspend fun loadConfiguration() {
        configuration = TerminalPaymentConfiguration.parse(gateway().effectiveConfiguration("terminal_payment"))
        restricted = RestrictedTerminalConfiguration.parse(gateway().effectiveConfiguration("terminal_payment_restricted"))
        val screen = binding ?: return
        val types = configuration.allowedTransactionTypes.filter { it != "BALANCE_INQUIRY" }.ifEmpty { listOf("PURCHASE") }
        screen.typeSpinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, types)
        val currencies = configuration.allowedCurrencies.ifEmpty {
            listOf(configuration.defaultCurrency, restricted.displayCurrency).filter { it.isNotBlank() }
        }
        if (currencies.size > 1) {
            screen.currencySpinner.visibility = View.VISIBLE
            screen.currencySpinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, currencies)
            screen.authorizedCurrency.text = "Authorized currencies: ${currencies.joinToString()}"
        } else {
            screen.currencySpinner.visibility = View.GONE
            screen.authorizedCurrency.text = "Currency: ${currencies.firstOrNull() ?: "unavailable"}"
        }
        updateOriginalVisibility()
    }

    private fun updateOriginalVisibility() {
        val screen = binding ?: return
        val type = screen.typeSpinner.selectedItem?.toString().orEmpty()
        screen.originalInput.visibility = if (TransactionCatalogue.requiresOriginal(type)) View.VISIBLE else View.GONE
    }

    private fun onConnection(snapshot: ConnectionSnapshot) {
        lastSnapshot = snapshot
        val link = snapshot.link(Plane.PAYMENT)
        val previous = paymentLink
        paymentLink = link
        if ((previous == null || previous != PlaneLinkState.CONNECTED) && link == PlaneLinkState.CONNECTED) {
            val payFlow = flow ?: return refresh()
            viewLifecycleOwner.lifecycleScope.launch {
                busy = true
                refresh()
                payFlow.onReconnected()?.let { showInquiry(it, "Reconnected. Status inquiry only; nothing was resubmitted.") }
                loadConfiguration()
                busy = false
                refresh()
            }
        }
        refresh()
    }

    private fun selectedCurrency(): String {
        val screen = binding
        val currencies = configuration.allowedCurrencies
        if (currencies.size > 1 && screen != null) {
            return currencies.getOrNull(screen.currencySpinner.selectedItemPosition) ?: configuration.defaultCurrency
        }
        return configuration.defaultCurrency.ifBlank { currencies.firstOrNull().orEmpty() }
    }

    private fun refresh() {
        val screen = binding ?: return
        val payFlow = flow
        if (payFlow == null) {
            screen.readiness.text = "Loading durable request state…"
            listOf(screen.submitButton, screen.engineeringTestButton, screen.statusButton, screen.cancelButton).forEach { it.isEnabled = false }
            return
        }
        val inquiry = payFlow.coordinator.needsStatusInquiry()
        val awaitingDiscovery = payFlow.coordinator.isAwaitingDiscovery()
        val ledgerGate = payFlow.ledger.gate()
        val snapshot = lastSnapshot ?: gateway().connection.value
        val financialReason = configuration.readinessReason(
            eeConnected = snapshot.link(Plane.PAYMENT) == PlaneLinkState.CONNECTED,
            paymentsDisabled = snapshot.paymentGateOpen != true,
            discoveryComplete = !awaitingDiscovery &&
                payFlow.ledger.discoveryState() == com.dotroid.ee.integrationlab.model.UnresolvedObligationLedger.DiscoveryState.COMPLETE,
            obligationBlocked = ledgerGate is LedgerGate.Blocked || inquiry || payFlow.coordinator.current().phase.mayHaveReachedService,
            // An expired configuration is reloaded by submit() before anything is sent.
            nowMs = if (configuration.expiresAtEpochMs > 0) minOf(System.currentTimeMillis(), configuration.expiresAtEpochMs - 1) else System.currentTimeMillis(),
        )
        val reason = if (!configuration.available && restricted.available) {
            restricted.readinessText()
        } else {
            financialReason
        }
        val reconnecting = paymentLink == PlaneLinkState.RECONNECTING
        val ledgerClear = ledgerGate is LedgerGate.Clear && !awaitingDiscovery
        val ready = reason == null && !busy && !reconnecting && ledgerClear
        screen.readiness.text = reason ?: "Terminal ready for an authorized payment."
        screen.submitButton.isEnabled = ready
        screen.engineeringTestButton.isEnabled = !busy && !reconnecting &&
            snapshot.link(Plane.PAYMENT) == PlaneLinkState.CONNECTED
        screen.statusButton.isEnabled = !busy
        screen.cancelButton.isEnabled = !busy
    }

    private fun submitEngineeringTest() {
        val screen = binding ?: return
        val payFlow = flow ?: return
        if ((lastSnapshot ?: gateway().connection.value).link(Plane.PAYMENT) != PlaneLinkState.CONNECTED) {
            screen.payResult.text = "NOT_SUBMITTED\nEE is disconnected."
            return
        }
        val build: (String, String) -> TransactionDraft = { requestId, correlationId ->
            TransactionDraft(
                requestId = requestId,
                correlationId = correlationId,
                transactionType = "ENGINEERING_TEST",
                amountMinor = 2200,
                currency = "NGN",
                merchantId = "",
                terminalId = "",
                primaryProcessor = null,
                secondaryProcessor = null,
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = null,
                clientReference = "engineering-test",
                description = "ENGINEERING TEST NGN 22.00",
            )
        }
        busy = true
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val outcome = payFlow.submitEngineering(build)
            when (outcome) {
                is FlowSubmitResult.Blocked -> binding?.payResult?.text = blockedText(outcome)
                is FlowSubmitResult.Sent -> {
                    recordEvidence(outcome)
                    binding?.payResult?.text = "ENGINEERING TEST\n" + sentText(outcome)
                    if (outcome.disposition == SubmitDisposition.ACCEPTED) {
                        showInquiry(payFlow.inquire(), "Engineering TEST status inquiry")
                    } else if (outcome.disposition == SubmitDisposition.REJECTED_BY_SERVICE) {
                        payFlow.rotate()
                    }
                }
            }
            busy = false
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        if (flow != null && !busy && configurationStale()) reloadConfiguration()
        val payFlow = flow ?: return
        if (busy || payFlow.coordinator.isAwaitingDiscovery()) return
        val phase = payFlow.coordinator.current().phase
        if (phase != RequestPhase.READY) query()
    }

    private fun configurationStale(): Boolean =
        !configuration.available ||
            (configuration.expiresAtEpochMs > 0 && System.currentTimeMillis() >= configuration.expiresAtEpochMs - 30_000L)

    private fun reloadConfiguration(then: () -> Unit = {}) {
        viewLifecycleOwner.lifecycleScope.launch {
            busy = true
            refresh()
            loadConfiguration()
            busy = false
            refresh()
            then()
        }
    }

    private fun submit(reloaded: Boolean = false) {
        val screen = binding ?: return
        val payFlow = flow ?: return
        if (!reloaded && configurationStale()) {
            reloadConfiguration { submit(reloaded = true) }
            return
        }
        val blocked = configuration.readinessReason(
            eeConnected = (lastSnapshot ?: gateway().connection.value).link(Plane.PAYMENT) == PlaneLinkState.CONNECTED,
            paymentsDisabled = (lastSnapshot ?: gateway().connection.value).paymentGateOpen != true,
            discoveryComplete = !payFlow.coordinator.isAwaitingDiscovery(),
            obligationBlocked = payFlow.ledger.gate() is LedgerGate.Blocked,
        )
        if (blocked != null) {
            screen.payResult.text = "NOT_SUBMITTED\n$blocked"
            return
        }
        val build = try {
            draftBuilder(screen)
        } catch (error: GatewayError) {
            screen.payResult.text = "NOT_SUBMITTED\n${describe(error)}"
            return
        } catch (error: RuntimeException) {
            screen.payResult.text = "NOT_SUBMITTED\n${error.message}"
            return
        }
        busy = true
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val outcome = payFlow.submit(build)
            when (outcome) {
                is FlowSubmitResult.Blocked -> binding?.payResult?.text = blockedText(outcome)
                is FlowSubmitResult.Sent -> {
                    recordEvidence(outcome)
                    binding?.payResult?.text = sentText(outcome)
                    when (outcome.disposition) {
                        SubmitDisposition.OUTCOME_UNKNOWN, SubmitDisposition.CONFLICT ->
                            showInquiry(payFlow.inquire(), "Automatic status inquiry after uncertain submit")
                        SubmitDisposition.REJECTED_BY_SERVICE -> payFlow.rotate()
                        SubmitDisposition.ACCEPTED ->
                            if (outcome.result.sanitized[LabIntegrationGateway.LAUNCH_REQUIRED_KEY] == "true") {
                                val entry = gateway().beginCardEntry(outcome.record.requestId, outcome.record.correlationId)
                                binding?.payResult?.append("\n\nCard entry: ${entry.category} ${entry.message}")
                            }
                        else -> Unit
                    }
                }
            }
            busy = false
            refresh()
        }
    }

    private fun draftBuilder(screen: FragmentPayBinding): (String, String) -> TransactionDraft {
        val type = screen.typeSpinner.selectedItem?.toString().orEmpty()
        if (type !in configuration.allowedTransactionTypes) {
            throw GatewayError.InvalidArgument("Transaction type is not authorized.")
        }
        val currency = selectedCurrency()
        if (currency !in configuration.allowedCurrencies && currency != configuration.defaultCurrency) {
            throw GatewayError.InvalidArgument("Currency is not authorized.")
        }
        val parsed = Money.parseDisplayAmount(screen.amountInput.text.toString().ifBlank { "0" })
        val minor = Money.minorUnitsFor(type, parsed, currency)
        if (configuration.transactionLimitMinor > 0 && minor > configuration.transactionLimitMinor) {
            throw GatewayError.InvalidArgument("Amount exceeds the authorized terminal limit.")
        }
        val original = screen.originalInput.text.toString().trim().ifEmpty { null }
        if (TransactionCatalogue.requiresOriginal(type) && original == null) {
            throw GatewayError.InvalidArgument("$type requires the original transaction reference.")
        }
        return { requestId, correlationId ->
            TransactionDraft(
                requestId = requestId,
                correlationId = correlationId,
                transactionType = type,
                amountMinor = minor,
                currency = currency,
                merchantId = "",
                terminalId = "",
                primaryProcessor = null,
                secondaryProcessor = null,
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = original,
                clientReference = "app-a",
                description = null,
            )
        }
    }

    private suspend fun recordEvidence(sent: FlowSubmitResult.Sent) {
        val draft = sent.result.sanitized
        (requireActivity().application as StorageHost).database.evidence().insertRequest(
            LocalRequestReferenceEntity(
                requestId = sent.record.requestId,
                correlationId = sent.record.correlationId,
                transactionType = draft["transactionType"].orEmpty(),
                amountMinor = draft["amountMinor"]?.toLongOrNull() ?: 0L,
                currency = draft["currency"].orEmpty(),
                merchantId = draft["merchantId"].orEmpty(),
                terminalId = draft["terminalId"].orEmpty(),
                fingerprint = sent.record.fingerprint.orEmpty(),
                engineTransactionId = null,
                lastSequence = 0,
                lastStatus = sent.disposition.name,
                authoritative = sent.result.authoritative,
                createdEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun sentText(sent: FlowSubmitResult.Sent): String {
        val result = sent.result
        val guidance = when (sent.disposition) {
            SubmitDisposition.NOT_SENT -> "Nothing reached the payment engine. The same request is kept for the retry."
            SubmitDisposition.ACCEPTED, SubmitDisposition.DUPLICATE ->
                "Accepted. Check status for the outcome; new payments stay blocked until it is terminal."
            SubmitDisposition.REJECTED_BY_SERVICE -> "The payment engine rejected the request before accepting it."
            SubmitDisposition.CONFLICT -> "A conflicting payload was reported. Outcome unresolved."
            SubmitDisposition.OUTCOME_UNKNOWN ->
                "Outcome unknown. A status inquiry is required before any new payment."
            SubmitDisposition.ADMISSION_REFUSED -> admissionText(result.sanitized[PaymentFlow.ADMISSION_KEY])
        }
        return listOfNotNull(
            result.sanitized["outcome"] ?: sent.disposition.name,
            guidance,
            result.message,
        ).joinToString("\n")
    }

    private fun admissionText(refusal: String?): String = "Refused by payment admission ($refusal). " +
        when (refusal) {
            AdmissionRefusals.UNRESOLVED_TRANSACTION_EXISTS ->
                "an unresolved transaction is held. Resolve it before any new payment."
            AdmissionRefusals.RECOVERY_REQUIRED ->
                "this terminal is blocked by an obligation only an authorised recovery can clear."
            AdmissionRefusals.ADMISSION_CONFLICT ->
                "another request holds the terminal."
            AdmissionRefusals.RECOVERY_AUTHORITY_UNAVAILABLE ->
                "no recovery authority is configured."
            else -> "the payment journal is unavailable."
        }

    private fun blockedText(blocked: FlowSubmitResult.Blocked): String = "BLOCKED (nothing was sent)\n" + when (blocked.reason) {
        BlockReason.OUTCOME_UNRESOLVED -> "The previous payment may have been submitted and is unresolved. Check status first."
        BlockReason.STATUS_INQUIRY_REQUIRED -> "A status inquiry is required after restart or reconnect."
        BlockReason.ROTATE_REQUIRED -> "The previous payment is resolved. A new payment can start after rotation."
        BlockReason.RECORD_UNREADABLE -> "The saved in-progress request could not be read. Payments stay blocked."
        BlockReason.EE_DISCOVERY_REQUIRED -> "Unresolved-obligation discovery has not completed."
        BlockReason.EE_DISCOVERY_FAILED -> "Discovery of unresolved transactions failed. Payments stay blocked."
        BlockReason.EE_UNRESOLVED_TRANSACTIONS ->
            "Unresolved transactions must reach a terminal status before a new payment."
    }

    private fun query() {
        val payFlow = flow ?: return
        busy = true
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val report = payFlow.refreshObligations()
            if (!payFlow.coordinator.isAwaitingDiscovery()) {
                showInquiry(payFlow.inquire(), "Status")
            } else if (report.discovery is com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome.Complete) {
                binding?.payResult?.text =
                    "Discovery complete. ${report.obligations.size} unresolved obligation(s) remain. Recovery is required before a new payment."
            } else {
                binding?.payResult?.text = "Unresolved-obligation discovery is still required."
            }
            busy = false
            refresh()
        }
    }

    private suspend fun showInquiry(inquiry: InquiryResult, title: String) {
        val payFlow = flow ?: return
        val result = inquiry.result
        val attestedClosure = result.paymentStatus?.status == StatusClassifier.CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT
        val verdictText = when (inquiry.verdict) {
            StatusVerdict.TERMINAL -> if (attestedClosure) {
                "Closed with no financial effect. This is NOT an approval."
            } else {
                "Terminal outcome confirmed."
            }
            StatusVerdict.IN_PROGRESS -> "In progress. New payments stay blocked."
            StatusVerdict.UNKNOWN -> "UNKNOWN outcome. New payments stay blocked."
            StatusVerdict.NOT_FOUND -> if (inquiry.record.phase.mayHaveReachedService) {
                "NOT_FOUND is not proof the request was never submitted. New payments stay blocked."
            } else {
                "NOT_FOUND. Nothing was sent."
            }
            StatusVerdict.QUERY_REJECTED -> "The status query was refused."
            null -> "No status received."
        }
        binding?.payResult?.text = listOfNotNull(title, verdictText, result.message).joinToString("\n")
        if (inquiry.verdict == StatusVerdict.TERMINAL) {
            gateway().releaseCardEntry(inquiry.record.correlationId, "payment_terminal")
            payFlow.rotate()
        }
    }

    private fun cancel() {
        val payFlow = flow ?: return
        if (payFlow.coordinator.isAwaitingDiscovery()) {
            binding?.payResult?.text = "No payment to cancel until discovery completes."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = gateway().cancel(payFlow.coordinator.current().requestId)
            binding?.payResult?.text = listOfNotNull("Cancel", result.message, "Cancellation is confirmed only by a status inquiry.").joinToString("\n")
        }
    }

    private fun describe(error: GatewayError): String = when (error) {
        is GatewayError.PlaneNotConnected -> "The payment plane is down."
        is GatewayError.BindTimeout -> "Binding timed out."
        is GatewayError.ServiceIdentityMismatch -> "Payment engine identity was rejected. Do not proceed."
        is GatewayError.ProtocolMismatch -> "Protocol mismatch: ${error.detail}"
        is GatewayError.ServiceUnavailable -> "Service unavailable: ${error.detail}"
        is GatewayError.RemoteFailure -> "Remote failure: ${error.detail}"
        is GatewayError.OutcomeUnknown -> "Outcome unknown. Status inquiry required."
        is GatewayError.InvalidArgument -> error.detail
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
