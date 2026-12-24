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
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.LedgerGate
import com.dotroid.ee.integrationlab.model.Money
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.ProcessorPresentation
import com.dotroid.ee.integrationlab.model.QuickMicBoundary
import com.dotroid.ee.integrationlab.model.StatusClassifier
import com.dotroid.ee.integrationlab.model.StatusVerdict
import com.dotroid.ee.integrationlab.model.SubmitDisposition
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

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentPayBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = binding ?: return
        screen.payNotice.text = "Processors below are identifiers only. App A does not route to a switch. QuickMic ${QuickMicBoundary.STATUS} / ${QuickMicBoundary.CLASSIFICATION}. Routing policy SAFE_ONLY is a preference for App B, not an App A router."
        bindSpinner(screen.currencySpinner, TransactionCatalogue.currencies)
        bindSpinner(screen.typeSpinner, TransactionCatalogue.types)
        val processors = listOf("NONE") + TransactionCatalogue.processors.map {
            val presentation = ProcessorPresentation(it)
            "$it · ${presentation.availability} · ${presentation.qualification}"
        }
        bindSpinner(screen.primarySpinner, processors)
        bindSpinner(screen.secondarySpinner, processors)
        screen.newIdButton.setOnClickListener { rotateManually() }
        screen.submitButton.setOnClickListener { submit() }
        screen.statusButton.setOnClickListener { query() }
        screen.cancelButton.setOnClickListener { cancel() }
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val payFlow = PayFlowHolder.obtain(requireActivity().application)
            flow = payFlow
            refresh()
            // Resolve anything that may have reached App B before allowing a new payment decision.
            payFlow.recover()?.let { showInquiry(it, "Recovery status inquiry") }
            busy = false
            refresh()
            gateway().connection.collect { onConnection(it) }
        }
    }

    private fun gateway() = (requireActivity().application as GatewayHost).gateway

    private fun bindSpinner(spinner: android.widget.Spinner, values: List<String>) {
        spinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, values)
    }

    private fun onConnection(snapshot: ConnectionSnapshot) {
        val screen = binding ?: return
        val link = snapshot.link(Plane.PAYMENT)
        screen.linkState.text = "Payment plane: ${label(link)} · configuration ${label(snapshot.link(Plane.CONFIGURATION))} · entry ${label(snapshot.link(Plane.ENTRY))}"
        val previous = paymentLink
        paymentLink = link
        if (previous != null && previous != PlaneLinkState.CONNECTED && link == PlaneLinkState.CONNECTED) {
            val payFlow = flow ?: return refresh()
            viewLifecycleOwner.lifecycleScope.launch {
                busy = true
                refresh()
                payFlow.onReconnected()?.let { showInquiry(it, "Reconnected. Status inquiry only; nothing was resubmitted.") }
                busy = false
                refresh()
            }
        }
        refresh()
    }

    private fun label(state: PlaneLinkState) = when (state) {
        PlaneLinkState.CONNECTED -> "Connected"
        PlaneLinkState.RECONNECTING -> "Reconnecting…"
        PlaneLinkState.DISCONNECTED -> "Disconnected (connects on demand)"
    }

    private fun refresh() {
        val screen = binding ?: return
        val payFlow = flow
        if (payFlow == null) {
            screen.requestState.text = "Loading durable request state…"
            listOf(screen.submitButton, screen.newIdButton, screen.statusButton, screen.cancelButton).forEach { it.isEnabled = false }
            return
        }
        val record = payFlow.coordinator.current()
        val inquiry = payFlow.coordinator.needsStatusInquiry()
        val awaitingDiscovery = payFlow.coordinator.isAwaitingDiscovery()
        val ledgerGate = payFlow.ledger.gate()
        screen.requestId.text = if (awaitingDiscovery) {
            "No request id yet: waiting for EE discovery of unresolved transactions."
        } else {
            "Request ${record.requestId}\n" + if (record.phase == com.dotroid.ee.integrationlab.model.RequestPhase.READY) {
                "Correlation ID: a new one is assigned when PAY is pressed"
            } else {
                "Correlation ID: ${record.correlationId}"
            }
        }
        screen.requestState.text = buildString {
            append("Request state ${record.phase} · attempts ${record.attempts}")
            record.lastVerdict?.let { append(" · last $it") }
            if (record.phase.mayHaveReachedService || inquiry) {
                append("\nOutcome not resolved. New payments are blocked until a status inquiry confirms a terminal outcome.")
            }
            append("\nEE discovery ${payFlow.ledger.discoveryState()}")
            if (ledgerGate is LedgerGate.Blocked) append(" · BLOCKED ${ledgerGate.reason}: ${ledgerGate.detail}")
            payFlow.ledger.obligations().forEach { o ->
                val tx = o.transaction
                append("\n· ${tx.requestId} ${tx.transactionType} ${com.dotroid.ee.integrationlab.model.Money.formatMinor(tx.amountMinor, tx.currency)} ${tx.merchantId}/${tx.terminalId} ${tx.status} → ${o.state}")
            }
            if (paymentLink == PlaneLinkState.RECONNECTING) append("\nPayment plane reconnecting… Submit is paused.")
        }
        val reconnecting = paymentLink == PlaneLinkState.RECONNECTING
        val ledgerClear = ledgerGate is LedgerGate.Clear && !awaitingDiscovery
        screen.submitButton.isEnabled = !busy && !reconnecting && !inquiry && ledgerClear && !record.phase.mayHaveReachedService
        screen.newIdButton.isEnabled = !busy && !inquiry && ledgerClear && record.phase.rotationAllowed
        screen.statusButton.isEnabled = !busy
        screen.cancelButton.isEnabled = !busy
    }

    private fun submit() {
        val screen = binding ?: return
        val payFlow = flow ?: return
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
                        SubmitDisposition.REJECTED_BY_SERVICE -> rotateAfterResolution(payFlow)
                        SubmitDisposition.ACCEPTED ->
                            if (outcome.result.sanitized[LabIntegrationGateway.LAUNCH_REQUIRED_KEY] == "true") {
                                val entry = gateway().beginCardEntry(outcome.record.requestId, outcome.record.correlationId)
                                binding?.payResult?.append("\n\nCard entry: ${entry.category} ${entry.errorCode}\n${entry.message}")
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
        val type = TransactionCatalogue.types[screen.typeSpinner.selectedItemPosition]
        val currency = TransactionCatalogue.currencies[screen.currencySpinner.selectedItemPosition]
        val parsed = Money.parseDisplayAmount(screen.amountInput.text.toString().ifBlank { "0" })
        val minor = Money.minorUnitsFor(type, parsed, currency)
        val merchant = screen.merchantInput.text.toString().trim()
        val terminal = screen.terminalInput.text.toString().trim()
        if (merchant.isEmpty() || terminal.isEmpty()) {
            throw GatewayError.InvalidArgument("Merchant id and terminal id are required.")
        }
        val original = screen.originalInput.text.toString().trim().ifEmpty { null }
        if (TransactionCatalogue.requiresOriginal(type) && original == null) {
            throw GatewayError.InvalidArgument("$type requires the original transaction reference.")
        }
        val primary = selectedProcessor(screen.primarySpinner)
        val secondary = selectedProcessor(screen.secondarySpinner)
        val description = screen.descriptionInput.text.toString().take(80).ifBlank { null }
        return { requestId, correlationId ->
            TransactionDraft(
                requestId = requestId,
                correlationId = correlationId,
                transactionType = type,
                amountMinor = minor,
                currency = currency,
                merchantId = merchant,
                terminalId = terminal,
                primaryProcessor = primary,
                secondaryProcessor = secondary,
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = original,
                clientReference = "app-a",
                description = description,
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
            SubmitDisposition.NOT_SENT -> "Nothing reached App B. The same request id is kept for the retry."
            SubmitDisposition.ACCEPTED, SubmitDisposition.DUPLICATE ->
                "Accepted by App B. Query status for the outcome; new payments stay blocked until it is terminal."
            SubmitDisposition.REJECTED_BY_SERVICE -> "App B rejected the request before accepting it."
            SubmitDisposition.CONFLICT -> "App B reports a conflicting payload for this request id. Outcome unresolved."
            SubmitDisposition.OUTCOME_UNKNOWN ->
                "Outcome unknown. The same request id is kept; a status inquiry is required before any new payment."
            SubmitDisposition.ADMISSION_REFUSED -> admissionText(result.sanitized[PaymentFlow.ADMISSION_KEY])
        }
        return listOfNotNull(
            result.sanitized["outcome"] ?: sent.disposition.name,
            "Correlation ID: ${sent.record.correlationId}",
            "Disposition: ${sent.disposition}",
            "Authoritative: ${result.authoritative}",
            "Category: ${result.category}",
            result.error?.let { describe(it) } ?: result.errorCode,
            result.message,
            guidance,
            "Request ${sent.record.requestId} · fingerprint ${sent.record.fingerprint}",
            "App A does not route processors; App B decides.",
            "PAY launch only via engine launch descriptor token when ACCEPTED.",
        ).joinToString("\n")
    }

    private fun admissionText(refusal: String?): String = "Refused by EE admission ($refusal). Nothing was journaled or executed; " +
        when (refusal) {
            AdmissionRefusals.UNRESOLVED_TRANSACTION_EXISTS ->
                "the EE holds an unresolved transaction for this app. Discovery was re-run; resolve it before any new payment."
            AdmissionRefusals.RECOVERY_REQUIRED ->
                "this terminal is blocked by an obligation only an authorised recovery can clear."
            AdmissionRefusals.ADMISSION_CONFLICT ->
                "another request holds the terminal. Try again once it has finished."
            AdmissionRefusals.RECOVERY_AUTHORITY_UNAVAILABLE ->
                "no recovery authority is configured at the EE."
            else -> "the EE journal is unavailable. Try again later."
        } + " The same request id is kept."

    private fun blockedText(blocked: FlowSubmitResult.Blocked): String = "BLOCKED (nothing was sent)\n" + when (blocked.reason) {
        BlockReason.OUTCOME_UNRESOLVED -> "Request ${blocked.requestId} may have reached App B and is unresolved. Query status first."
        BlockReason.STATUS_INQUIRY_REQUIRED -> "A status inquiry for ${blocked.requestId} is required after restart or reconnect."
        BlockReason.ROTATE_REQUIRED -> "Request ${blocked.requestId} is resolved. Use a new request id for a different payload."
        BlockReason.RECORD_UNREADABLE -> "The saved in-progress request could not be read. Payments stay blocked until an authorised operator reconciles it against EE discovery."
        BlockReason.EE_DISCOVERY_REQUIRED -> "App B has not yet reported this app's unresolved transactions. No request id is issued until it does."
        BlockReason.EE_DISCOVERY_FAILED -> "Discovery of unresolved transactions failed (${blocked.detail}). Payments stay blocked; use Status to retry."
        BlockReason.EE_UNRESOLVED_TRANSACTIONS ->
            "App B holds ${blocked.unresolvedRequestIds.size} unresolved transaction(s): ${blocked.unresolvedRequestIds.joinToString()}. Each must reach a terminal status or be released by an authorised operator."
    }

    private fun selectedProcessor(spinner: android.widget.Spinner): String? {
        val raw = spinner.selectedItem?.toString().orEmpty()
        if (raw.startsWith("NONE")) return null
        return raw.substringBefore(" ·")
    }

    private fun query() {
        val payFlow = flow ?: return
        busy = true
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            val report = payFlow.refreshObligations()
            if (payFlow.coordinator.isAwaitingDiscovery()) {
                binding?.payResult?.text = listOfNotNull(
                    "EE discovery",
                    when (val d = report.discovery) {
                        is EeDiscoveryOutcome.Complete -> "Complete · ${d.transactions.size} unresolved"
                        is EeDiscoveryOutcome.Failed -> "FAILED ${d.failure}: ${d.detail}"
                    },
                    (report.gate as? LedgerGate.Blocked)?.let { "BLOCKED ${it.reason}: ${it.requestIds.joinToString()}" },
                ).joinToString("\n")
            } else {
                showInquiry(payFlow.inquire(), "Status")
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
                "Terminal outcome confirmed by App B."
            }
            StatusVerdict.IN_PROGRESS -> "In progress at App B. New payments stay blocked."
            StatusVerdict.UNKNOWN -> "UNKNOWN outcome at App B. New payments stay blocked."
            StatusVerdict.NOT_FOUND -> if (inquiry.record.phase.mayHaveReachedService) {
                "NOT_FOUND is not proof the request was never submitted. It stays unresolved; new payments stay blocked."
            } else {
                "NOT_FOUND. Nothing was sent for this request id."
            }
            StatusVerdict.QUERY_REJECTED -> "App B refused the status query."
            null -> "No status received."
        }
        binding?.payResult?.text = listOfNotNull(
            title,
            "Request ${inquiry.requestId}",
            "Correlation ID: ${inquiry.record.correlationId}",
            "${result.category} ${result.errorCode}",
            result.error?.let { describe(it) },
            result.message,
            verdictText,
            "Request state ${inquiry.record.phase}",
            "Activity completion is never treated as financial completion.",
        ).joinToString("\n")
        if (inquiry.verdict == StatusVerdict.TERMINAL) {
            gateway().releaseCardEntry(inquiry.record.correlationId, "payment_terminal")
            rotateAfterResolution(payFlow)
        }
    }

    private suspend fun rotateAfterResolution(payFlow: PaymentFlow) {
        if (binding?.duplicateCheck?.isChecked == true) return
        payFlow.rotate()
    }

    private fun rotateManually() {
        val payFlow = flow ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            if (!payFlow.rotate()) {
                binding?.payResult?.text = "Request id kept. It can change only when nothing was sent or the outcome is resolved."
            }
            refresh()
        }
    }

    private fun cancel() {
        val payFlow = flow ?: return
        if (payFlow.coordinator.isAwaitingDiscovery()) {
            binding?.payResult?.text = "No request id to cancel until EE discovery completes."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = gateway().cancel(payFlow.coordinator.current().requestId)
            binding?.payResult?.text = listOfNotNull(
                "Cancel",
                "${result.category} ${result.errorCode}",
                result.error?.let { describe(it) },
                result.message,
                "Cancellation is confirmed only by a status inquiry.",
            ).joinToString("\n")
        }
    }

    private fun describe(error: GatewayError): String = when (error) {
        is GatewayError.PlaneNotConnected -> "PLANE_NOT_CONNECTED · ${error.plane}: the plane is down."
        is GatewayError.BindTimeout -> "BIND_TIMEOUT · ${error.plane}: binding timed out."
        is GatewayError.ServiceIdentityMismatch -> "SERVICE_IDENTITY_MISMATCH: App B identity was rejected. Do not proceed."
        is GatewayError.ProtocolMismatch -> "PROTOCOL_MISMATCH · ${error.plane}: ${error.detail}"
        is GatewayError.ServiceUnavailable -> "SERVICE_UNAVAILABLE: ${error.detail}"
        is GatewayError.RemoteFailure -> "REMOTE_FAILURE · ${error.plane}: ${error.detail}"
        is GatewayError.OutcomeUnknown -> "OUTCOME_UNKNOWN: ${error.detail}. Status inquiry required before any new payment."
        is GatewayError.InvalidArgument -> "INVALID_ARGUMENT: ${error.detail}"
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
