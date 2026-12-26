package com.dotroid.ee.integrationlab.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.ipc.FlowSubmitResult
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.LedgerGate
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import com.dotroid.ee.integrationlab.model.TerminalPaymentConfiguration
import com.dotroid.ee.integrationlab.model.TransactionDraft
import com.dotroid.ee.integrationlab.pay.databinding.FragmentBalanceBinding
import kotlinx.coroutines.launch

class BalanceFragment : Fragment() {
    private var binding: FragmentBalanceBinding? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentBalanceBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding?.balanceButton?.setOnClickListener { inquire() }
        viewLifecycleOwner.lifecycleScope.launch { refresh() }
    }

    private fun gateway() = (requireActivity().application as GatewayHost).gateway

    private suspend fun refresh() {
        val configuration = TerminalPaymentConfiguration.parse(gateway().effectiveConfiguration("terminal_payment"))
        val supported = configuration.available && "BALANCE_INQUIRY" in configuration.allowedTransactionTypes
        binding?.balanceStatus?.text = when {
            !configuration.available -> configuration.reason ?: "Terminal configuration is unavailable."
            !supported -> "Balance inquiry is not authorized for this terminal."
            else -> "Authorized balance inquiry is available."
        }
        binding?.balanceButton?.isEnabled = supported
    }

    private fun inquire() {
        viewLifecycleOwner.lifecycleScope.launch {
            val payFlow = PayFlowHolder.obtain(requireActivity().application)
            val configuration = TerminalPaymentConfiguration.parse(gateway().effectiveConfiguration("terminal_payment"))
            val snapshot = gateway().connection.value
            val reason = configuration.readinessReason(
                eeConnected = snapshot.link(Plane.PAYMENT) == PlaneLinkState.CONNECTED,
                paymentsDisabled = snapshot.paymentGateOpen != true,
                discoveryComplete = !payFlow.coordinator.isAwaitingDiscovery(),
                obligationBlocked = payFlow.ledger.gate() is LedgerGate.Blocked,
            )
            if (!configuration.available || "BALANCE_INQUIRY" !in configuration.allowedTransactionTypes) {
                binding?.balanceResult?.text = "Balance inquiry is not authorized."
                return@launch
            }
            if (reason != null) {
                binding?.balanceResult?.text = reason
                return@launch
            }
            val outcome = payFlow.submit { requestId, correlationId ->
                TransactionDraft(
                    requestId = requestId,
                    correlationId = correlationId,
                    transactionType = "BALANCE_INQUIRY",
                    amountMinor = 0L,
                    currency = configuration.defaultCurrency,
                    merchantId = configuration.merchantId,
                    terminalId = configuration.terminalId,
                    primaryProcessor = null,
                    secondaryProcessor = null,
                    routingPolicy = "SAFE_ONLY",
                    timeoutSeconds = 60,
                    originalReference = null,
                    clientReference = "app-a",
                    description = null,
                )
            }
            binding?.balanceResult?.text = when (outcome) {
                is FlowSubmitResult.Blocked -> "Balance inquiry blocked. Resolve outstanding payments first."
                is FlowSubmitResult.Sent -> outcome.result.message ?: outcome.disposition.name
            }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
