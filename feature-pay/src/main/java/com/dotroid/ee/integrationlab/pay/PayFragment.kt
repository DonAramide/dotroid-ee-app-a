package com.dotroid.ee.integrationlab.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.FinancialOutcome
import com.dotroid.ee.integrationlab.model.IdempotencyDecision
import com.dotroid.ee.integrationlab.model.Money
import com.dotroid.ee.integrationlab.model.ProcessorPresentation
import com.dotroid.ee.integrationlab.model.QuickMicBoundary
import com.dotroid.ee.integrationlab.model.SubmissionLedger
import com.dotroid.ee.integrationlab.model.TransactionCatalogue
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.pay.databinding.FragmentPayBinding
import com.dotroid.ee.integrationlab.storage.LocalRequestReferenceEntity
import com.dotroid.ee.integrationlab.storage.StorageHost
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

class PayFragment : Fragment() {
    private var binding: FragmentPayBinding? = null
    private val ledger = SubmissionLedger()
    private var requestId = UUID.randomUUID().toString()
    private var correlationId = UUID.randomUUID().toString()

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
        showIdentity()
        screen.newIdButton.setOnClickListener {
            if (screen.duplicateCheck.isChecked) return@setOnClickListener
            requestId = UUID.randomUUID().toString()
            correlationId = UUID.randomUUID().toString()
            showIdentity()
        }
        screen.submitButton.setOnClickListener { submit() }
        screen.statusButton.setOnClickListener { query() }
        screen.cancelButton.setOnClickListener { cancel() }
    }

    private fun bindSpinner(spinner: android.widget.Spinner, values: List<String>) {
        spinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, values)
    }

    private fun showIdentity() {
        binding?.requestId?.text = "Request $requestId\nCorrelation $correlationId"
    }

    private fun submit() {
        val screen = binding ?: return
        val type = TransactionCatalogue.types[screen.typeSpinner.selectedItemPosition]
        val currency = TransactionCatalogue.currencies[screen.currencySpinner.selectedItemPosition]
        val draft = try {
            val parsed = Money.parseDisplayAmount(screen.amountInput.text.toString().ifBlank { "0" })
            val minor = Money.minorUnitsFor(type, parsed, currency)
            val merchant = screen.merchantInput.text.toString().trim()
            val terminal = screen.terminalInput.text.toString().trim()
            if (merchant.isEmpty() || terminal.isEmpty()) error("Merchant id and terminal id are required.")
            val original = screen.originalInput.text.toString().trim().ifEmpty { null }
            if (TransactionCatalogue.requiresOriginal(type) && original == null) {
                error("$type requires the original transaction reference.")
            }
            TransactionDraft(
                requestId = requestId,
                correlationId = correlationId,
                transactionType = type,
                amountMinor = minor,
                currency = currency,
                merchantId = merchant,
                terminalId = terminal,
                primaryProcessor = selectedProcessor(screen.primarySpinner),
                secondaryProcessor = selectedProcessor(screen.secondarySpinner),
                routingPolicy = "SAFE_ONLY",
                timeoutSeconds = 60,
                originalReference = original,
                clientReference = "app-a",
                description = screen.descriptionInput.text.toString().take(80).ifBlank { null },
            )
        } catch (error: RuntimeException) {
            screen.payResult.text = "NOT_SUBMITTED\n${error.message}"
            return
        }
        val decision = ledger.evaluate(draft.requestId, draft.fingerprint())
        if (decision is IdempotencyDecision.Conflict) {
            screen.payResult.text = "CONFLICT\nLocal ledger refused a changed payload for ${draft.requestId}. No second financial request was created. This is not App B idempotency proof."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val now = System.currentTimeMillis()
            (requireActivity().application as StorageHost).database.evidence().insertRequest(
                LocalRequestReferenceEntity(
                    requestId = draft.requestId,
                    correlationId = draft.correlationId,
                    transactionType = draft.transactionType,
                    amountMinor = draft.amountMinor,
                    currency = draft.currency,
                    merchantId = draft.merchantId,
                    terminalId = draft.terminalId,
                    fingerprint = draft.fingerprint(),
                    engineTransactionId = null,
                    lastSequence = 0,
                    lastStatus = FinancialOutcome.NOT_SUBMITTED.name,
                    authoritative = false,
                    createdEpochMs = now,
                ),
            )
            val result = (requireActivity().application as GatewayHost).gateway.submit(draft)
            val localNote = if (decision is IdempotencyDecision.ReplayOriginal) {
                "Local ledger replayed the identical fingerprint."
            } else {
                "Local reference stored before typed submit."
            }
            val outcome = result.sanitized["outcome"] ?: result.errorCode ?: FinancialOutcome.NOT_SUBMITTED.name
            screen.payResult.text = listOf(
                outcome,
                "Authoritative: ${result.authoritative}",
                "Category: ${result.category}",
                result.errorCode,
                result.message,
                localNote,
                "Minor units ${draft.amountMinor} ${draft.currency}",
                "Fingerprint ${draft.fingerprint()}",
                "Requested primary ${draft.primaryProcessor ?: "none"} · secondary ${draft.secondaryProcessor ?: "none"}",
                "App A does not route processors; App B decides.",
                "PAY launch only via engine launch descriptor token when ACCEPTED.",
            ).joinToString("\n")
            if (!screen.duplicateCheck.isChecked) {
                requestId = UUID.randomUUID().toString()
                correlationId = UUID.randomUUID().toString()
                showIdentity()
            }
        }
    }

    private fun selectedProcessor(spinner: android.widget.Spinner): String? {
        val raw = spinner.selectedItem?.toString().orEmpty()
        if (raw.startsWith("NONE")) return null
        return raw.substringBefore(" ·")
    }

    private fun query() {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.queryStatus(requestId)
            binding?.payResult?.text = "Status\n${result.category} ${result.errorCode}\n${result.message}\nActivity completion is never treated as financial completion."
        }
    }

    private fun cancel() {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.cancel(requestId)
            binding?.payResult?.text = "Cancel\n${result.category} ${result.errorCode}\n${result.message}"
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
