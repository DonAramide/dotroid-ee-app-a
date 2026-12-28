package com.dotroid.ee.integrationlab.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.common.LabNavigator
import com.dotroid.ee.integrationlab.common.SimpleWatcher
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.ConfigurationCatalog
import com.dotroid.ee.integrationlab.model.ConfigurationPresets
import com.dotroid.ee.integrationlab.model.ConfigurationValidator
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.PropertyType
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {
    private val draft = ConfigurationCatalog.defaults().toMutableMap()
    private var screen: ConsoleScreen? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        screen = console
        console.title.text = "SETTINGS"
        console.body.text = "Terminal information is read-only. Processor secrets are not shown. LAB configuration editing remains below."
        viewLifecycleOwner.lifecycleScope.launch { showTerminalInformation() }
        console.input.hint = "Filter properties"
        console.primary.text = "Validate"
        console.secondary.text = "Apply"
        console.tertiary.text = "Reset"
        console.extra.text = "Presets"
        console.primary.setOnClickListener { showText(validationText()) }
        console.secondary.setOnClickListener { applyDraft() }
        console.tertiary.setOnClickListener { resetDraft() }
        console.extra.setOnClickListener { showPresets() }
        console.adapter.onClick = { line -> edit(line.id) }
        console.input.addTextChangedListener(SimpleWatcher { render() })
        render()
        return console.root
    }

    private suspend fun showTerminalInformation() {
        val gateway = (requireActivity().application as GatewayHost).gateway
        val configuration = com.dotroid.ee.integrationlab.model.TerminalPaymentConfiguration.parse(
            gateway.effectiveConfiguration("terminal_payment"),
        )
        val restricted = com.dotroid.ee.integrationlab.model.RestrictedTerminalConfiguration.parse(
            gateway.effectiveConfiguration("terminal_payment_restricted"),
        )
        val snapshot = gateway.connection.value
        val host = requireActivity().application as GatewayHost
        screen?.body?.text = buildString {
            appendLine("TERMINAL")
            if (!configuration.available) {
                appendLine(configuration.reason ?: "Terminal configuration is unavailable.")
                if (restricted.available) {
                    appendLine("Institution: ${restricted.institutionDisplayName.ifBlank { "unavailable" }}")
                    appendLine("Device: ${restricted.deviceId}")
                    appendLine("Enrollment: ${restricted.lifecycleState}")
                    appendLine("Synchronization: ${restricted.configurationSyncStatus}")
                    appendLine("Display currency: ${restricted.displayCurrency.ifBlank { "unavailable" }}")
                    appendLine("Trust tier: ${restricted.attestationTrustTier}")
                    appendLine("Financial readiness: ${restricted.financialReadinessReason}")
                }
            } else {
                appendLine("Terminal ID: ${configuration.terminalId}")
                appendLine("Merchant ID: ${configuration.merchantId}")
                appendLine("Currency: ${configuration.defaultCurrency}")
                appendLine("Configuration version: ${configuration.configurationVersion}")
                appendLine("Environment: ${configuration.environment}")
                appendLine("Payment eligibility: ${if (configuration.financialExecution) "eligible" else "not eligible"}")
            }
            appendLine("EE connection: ${snapshot.state}")
            appendLine("Application: ${host.appVersionName}")
            appendLine()
            append("LAB · Schema ${ConfigurationCatalog.SOURCE}. Local draft editors mirror App B keys. Apply/validate call the genuine ConfigurationClient.")
        }
    }

    private fun render() {
        val console = screen ?: return
        val query = console.input.text?.toString().orEmpty()
        val lab = (requireActivity().application as GatewayHost).gateway.mode == ExecutionMode.LAB_BINDER
        val reconciliation = if (lab) {
            listOf(
                ConsoleLine(
                    id = RECONCILIATION_ROW,
                    title = "LAB · Reconciliation",
                    subtitle = "Read-only EE reconciliation report and authenticated attestation.",
                    tone = ConsoleLine.Tone.WARNING,
                ),
            )
        } else {
            emptyList()
        }
        val receipt = listOf(
            ConsoleLine(
                id = RECEIPT_ROW,
                title = "Print receipt after transaction",
                subtitle = if (com.dotroid.ee.integrationlab.common.ReceiptPrintPreference.enabled(requireContext())) {
                    "On. Every payment asks the terminal to print."
                } else {
                    "Off. The terminal setting decides whether a receipt prints."
                },
                tone = ConsoleLine.Tone.INFO,
            ),
        )
        val lines = receipt + reconciliation + ConfigurationCatalog.properties.filter {
            query.isBlank() || it.name.contains(query, true) || it.group.contains(query, true)
        }.map { property ->
            ConsoleLine(
                id = property.name,
                title = "${property.group} · ${property.name}",
                subtitle = "value ${draft[property.name].orEmpty().ifBlank { "(empty)" }} · default ${property.defaultValue.ifBlank { "(empty)" }} · ${property.type} · ${property.privilege}",
                tone = if (property.mandatoryDisclosure) ConsoleLine.Tone.WARNING else ConsoleLine.Tone.INFO,
            )
        }
        console.adapter.submit(lines)
        console.body.text = "${ConfigurationCatalog.properties.size} properties · source ${ConfigurationCatalog.SOURCE}. Tap a row to edit the local draft."
    }

    private fun edit(name: String) {
        if (name == RECONCILIATION_ROW) {
            (requireActivity() as LabNavigator).openReconciliation()
            return
        }
        if (name == RECEIPT_ROW) {
            val enabled = !com.dotroid.ee.integrationlab.common.ReceiptPrintPreference.enabled(requireContext())
            com.dotroid.ee.integrationlab.common.ReceiptPrintPreference.setEnabled(requireContext(), enabled)
            render()
            return
        }
        val property = ConfigurationCatalog.properties.first { it.name == name }
        if (property.type == PropertyType.BOOLEAN) {
            draft[name] = if (draft[name] == "true") "false" else "true"
            render()
            return
        }
        val input = EditText(requireContext())
        input.setText(draft[name].orEmpty())
        input.hint = property.type.name
        AlertDialog.Builder(requireContext())
            .setTitle(property.name)
            .setMessage("Local draft only. Privilege ${property.privilege}.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                draft[name] = input.text.toString()
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun validationText(): String {
        val problems = ConfigurationValidator.validate(draft)
        return if (problems.isEmpty()) {
            "Local validation found no problems. This is not an App B validateConfiguration result."
        } else {
            problems.joinToString("\n")
        }
    }

    private fun applyDraft() {
        val problems = ConfigurationValidator.validate(draft)
        if (problems.isNotEmpty()) {
            showText(problems.joinToString("\n"))
            return
        }
        val method = PublicContractCatalog.all.first { it.methodName == "applyConfiguration" }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.invoke(method, mapOf("methodName" to method.methodName))
            showText("Local draft kept in App A.\n${result.errorCode}: ${result.message}")
        }
    }

    private fun resetDraft() {
        draft.clear()
        draft.putAll(ConfigurationCatalog.defaults())
        render()
        val method = PublicContractCatalog.all.first { it.methodName == "resetConfiguration" }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.invoke(method, emptyMap())
            Toast.makeText(requireContext(), result.errorCode + " — App B was not reset", Toast.LENGTH_LONG).show()
        }
    }

    private fun showPresets() {
        val names = ConfigurationPresets.builtIn.keys.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle("LAB presets")
            .setItems(names) { _, which ->
                draft.clear()
                draft.putAll(ConfigurationCatalog.defaults())
                draft.putAll(ConfigurationPresets.builtIn.getValue(names[which]))
                render()
                Toast.makeText(requireContext(), "Loaded ${names[which]} into the local draft", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Open App B SETTINGS") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = (requireActivity().application as GatewayHost).gateway.launchProductUi("SETTINGS")
                    Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun showText(message: String) {
        AlertDialog.Builder(requireContext()).setMessage(message).setPositiveButton("Close", null).show()
    }

    override fun onDestroyView() {
        screen = null
        super.onDestroyView()
    }

    private companion object {
        const val RECONCILIATION_ROW = "__lab_reconciliation__"
        const val RECEIPT_ROW = "__print_receipt__"
    }
}
