package com.dotroid.ee.integrationlab.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dotroid.ee.integrationlab.common.LabNavigator
import com.dotroid.ee.integrationlab.home.databinding.FragmentHomeBinding
import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.ConnectionSnapshot
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {
    private var binding: FragmentHomeBinding? = null
    private val viewModel by lazy { ViewModelProvider(this)[HomeViewModel::class.java] }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = binding ?: return
        screen.roleValue.text = "EE Integration Lab · ${viewModel.role}"
        screen.connectButton.setOnClickListener { viewModel.connect() }
        screen.disconnectButton.setOnClickListener { viewModel.disconnect() }
        screen.reconnectButton.setOnClickListener { viewModel.reconnect() }
        val navigator = requireActivity() as LabNavigator
        screen.settingsButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = viewModel.gateway.launchProductUi("SETTINGS")
                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
            }
        }
        screen.payButton.setOnClickListener { navigator.openPay() }
        screen.balanceButton.setOnClickListener { navigator.openBalance() }
        screen.recoveryButton.setOnClickListener { navigator.openRecovery() }
        screen.updatesButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = viewModel.gateway.launchProductUi("UPDATES")
                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
            }
        }
        screen.runnerButton.setOnClickListener { navigator.openRunner() }
        screen.explorerButton.setOnClickListener { navigator.openExplorer() }
        screen.securityButton.setOnClickListener { navigator.openSecurity() }
        screen.reportsButton.setOnClickListener { navigator.openReports() }
        screen.diagnosticsButton.setOnClickListener { navigator.openDiagnostics() }
        screen.entryButton.setOnClickListener { navigator.openEntry() }
        screen.guideButton.setOnClickListener { navigator.openGuide() }
        screen.openAppBButton.setOnClickListener {
            val result = viewModel.gateway.openExternal(null)
            Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.connection.collect { render(it) }
            }
        }
    }

    private fun render(snapshot: ConnectionSnapshot) {
        val screen = binding ?: return
        screen.modeBanner.text = viewModel.modeLabel(snapshot.executionMode)
        screen.stateValue.text = snapshot.state.name
        screen.stateValue.setTextColor(viewModel.stateColor(snapshot.state, snapshot.transportAuthentic))
        screen.detailValue.text = snapshot.detail
        screen.packageValue.text = "Package  ${snapshot.packageName}" + if (snapshot.installed) "" else "  · not installed"
        screen.versionValue.text = "Version  ${snapshot.versionName ?: "unknown"} (${snapshot.versionCode ?: "—"})"
        screen.protocolValue.text = "Protocol  ${snapshot.paymentProtocol ?: AppBIdentity.EXPECTED_PAYMENT_PROTOCOL + " expected, unverified"}"
        screen.modeValue.text = "Execution  ${snapshot.environment} · synthetic gate unknown · production qualified ${snapshot.productionQualified}"
        val fingerprint = snapshot.certificateSha256.firstOrNull() ?: "not observed"
        screen.certValue.text = "Certificate  $fingerprint · trusted ${snapshot.certificateTrusted}"
        screen.planesValue.text = "Planes  entry ${snapshot.entryConnected} · payment ${snapshot.paymentConnected} · configuration ${snapshot.configurationConnected}"
        screen.sdkValue.text = "SDK  ${snapshot.sdkStatus} · authorization ${snapshot.callerAuthorization}"
        screen.gateValue.text = "Gate  payment ${snapshot.paymentGateOpen ?: "unknown"} · processors ${snapshot.processorCount ?: "unknown"} · QuickMic NOT_AVAILABLE"
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
