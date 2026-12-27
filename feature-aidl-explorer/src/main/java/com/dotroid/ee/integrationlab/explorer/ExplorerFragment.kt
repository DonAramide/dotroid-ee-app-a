package com.dotroid.ee.integrationlab.explorer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.ContractAvailability
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.model.PublicMethodRecord
import com.dotroid.ee.integrationlab.common.SimpleWatcher
import kotlinx.coroutines.launch

class ExplorerFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        build(this, inflater, container, "AIDL Explorer", null)
}

class EntryFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        build(this, inflater, container, "Entry plane", "Entry")
}

private fun build(fragment: Fragment, inflater: LayoutInflater, container: ViewGroup?, title: String, plane: String?): View {
    val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
    console.title.text = title
    console.input.hint = "Filter methods"
    console.primary.text = "All"
    console.secondary.text = "Entry"
    console.tertiary.text = "Payment"
    console.extra.text = "Config"
    var selected = plane
    fun render() {
        val query = console.input.text?.toString().orEmpty()
        val methods = PublicContractCatalog.all.filter { method ->
            (selected == null || method.plane == selected) &&
                (query.isBlank() || method.key.contains(query, true) || method.plane.contains(query, true))
        }
        console.body.text = "${PublicContractCatalog.all.size} inventoried · ${methods.size} shown. A documented signature is not an implemented Binder method."
        console.adapter.submit(methods.map { method ->
            ConsoleLine(
                id = method.key,
                title = "${method.plane} · ${method.key}",
                subtitle = "${method.availability} · ${method.privilege}",
                tone = if (method.availability == ContractAvailability.NOT_APPLICABLE) ConsoleLine.Tone.NEUTRAL else ConsoleLine.Tone.WARNING,
            )
        })
    }
    console.primary.setOnClickListener { selected = plane; render() }
    console.secondary.setOnClickListener { selected = "Entry"; render() }
    console.tertiary.setOnClickListener { selected = "Payment"; render() }
    console.extra.setOnClickListener { selected = "Configuration"; render() }
    console.adapter.onClick = { line ->
        showMethod(fragment, PublicContractCatalog.all.first { it.key == line.id })
    }
    console.input.addTextChangedListener(SimpleWatcher { render() })
    render()
    return console.root
}

private fun showMethod(fragment: Fragment, method: PublicMethodRecord) {
    val gateway = (fragment.requireActivity().application as GatewayHost).gateway
    val message = buildString {
        appendLine(method.signature)
        appendLine("Privilege: ${method.privilege}")
        appendLine("Ownership: ${method.ownership}")
        appendLine("Request: ${method.requestType}")
        appendLine("Response: ${method.responseType}")
        appendLine("Protocol: ${method.protocol}")
        appendLine("Environment: ${method.environment}")
        appendLine("UI: ${method.uiLocation}")
        appendLine("Positive: ${method.positiveTestId}")
        appendLine("Negative: ${method.negativeTestId}")
        appendLine("Recovery: ${method.recoveryTestId}")
        appendLine("Automated: ${method.automatedTestId}")
        appendLine(method.notes)
    }
    AlertDialog.Builder(fragment.requireContext())
        .setTitle(method.key)
        .setMessage(message)
        .setPositiveButton("Execute") { _, _ ->
            executeMethod(fragment, gateway, method)
        }
        .setNeutralButton("Copy") { _, _ ->
            val clipboard = fragment.requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("method", message))
        }
        .setNegativeButton("Close", null)
        .show()
}

private val REQUEST_ID_METHODS = setOf(
    "getTransactionStatus",
    "cancelTransaction",
    "replayEvents",
    "createPaymentLaunchDescriptor",
)

private fun executeMethod(
    fragment: Fragment,
    gateway: com.dotroid.ee.integrationlab.ipc.IntegrationGateway,
    method: PublicMethodRecord,
) {
    val base = mutableMapOf(
        "methodName" to method.methodName,
        "interfaceName" to method.interfaceName,
    )
    if (method.methodName !in REQUEST_ID_METHODS) {
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            val result = gateway.invoke(method, base)
            Toast.makeText(fragment.requireContext(), "${result.category} ${result.errorCode}", Toast.LENGTH_LONG).show()
        }
        return
    }
    val input = EditText(fragment.requireContext()).apply {
        hint = "requestId"
        setSingleLine()
    }
    AlertDialog.Builder(fragment.requireContext())
        .setTitle("${method.methodName} requestId")
        .setView(input)
        .setPositiveButton("Execute") { _, _ ->
            val requestId = input.text?.toString()?.trim().orEmpty()
            fragment.viewLifecycleOwner.lifecycleScope.launch {
                val result = gateway.invoke(method, base + mapOf("requestId" to requestId))
                Toast.makeText(fragment.requireContext(), "${result.category} ${result.errorCode}: ${result.message}", Toast.LENGTH_LONG).show()
            }
        }
        .setNegativeButton("Close", null)
        .show()
}
