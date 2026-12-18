package com.dotroid.ee.integrationlab.updates

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.storage.StorageHost
import kotlinx.coroutines.launch

class UpdatesFragment : Fragment() {
    private var screen: ConsoleScreen? = null
    private var tab = "Requests"

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        screen = console
        console.title.text = "UPDATES"
        console.body.text = "Local references and redacted events only. App B private storage is not opened. A missed callback does not create another financial request."
        console.input.hint = "Request id for status or replay cursor"
        console.primary.text = "Refresh"
        console.secondary.text = "Status"
        console.tertiary.text = "Replay"
        console.extra.text = "App B UPDATES"
        console.primary.setOnClickListener { render() }
        console.secondary.setOnClickListener { status() }
        console.tertiary.setOnClickListener { replay() }
        console.extra.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = (requireActivity().application as GatewayHost).gateway.launchProductUi("UPDATES")
                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
            }
        }
        console.adapter.onClick = { line ->
            tab = line.id
            render()
        }
        render()
        return console.root
    }

    private fun render() {
        val console = screen ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = (requireActivity().application as StorageHost).database.evidence()
            val requests = dao.requests()
            val events = dao.events()
            val history = dao.history()
            val tabs = listOf(
                ConsoleLine("Requests", "Active and stored requests", "${requests.size} local references", ConsoleLine.Tone.INFO),
                ConsoleLine("Events", "Redacted events", "${events.size} stored", ConsoleLine.Tone.INFO),
                ConsoleLine("Unknown", "Unknown outcomes", requests.count { it.lastStatus == "UNKNOWN_OUTCOME" }.toString(), ConsoleLine.Tone.WARNING),
                ConsoleLine("History", "Connection history", "${history.size} records", ConsoleLine.Tone.NEUTRAL),
            )
            val detail = when (tab) {
                "Events" -> events.map {
                    ConsoleLine(it.eventId, it.stage, "seq ${it.sequence} · ${it.requestId}", ConsoleLine.Tone.INFO)
                }
                "History" -> history.map {
                    ConsoleLine(it.id.toString(), it.state, it.detail, ConsoleLine.Tone.NEUTRAL)
                }
                "Unknown" -> requests.filter { it.lastStatus == "UNKNOWN_OUTCOME" }.map { requestLine(it.requestId, it) }
                else -> requests.map { requestLine(it.requestId, it) }
            }
            console.adapter.submit(tabs + detail.ifEmpty {
                listOf(ConsoleLine("empty", "Nothing stored", "Recovery will query App B later. It will not submit a new payment.", ConsoleLine.Tone.WARNING))
            })
        }
    }

    private fun requestLine(id: String, request: com.dotroid.ee.integrationlab.storage.LocalRequestReferenceEntity) = ConsoleLine(
        id = id,
        title = "${request.transactionType} · ${request.amountMinor} ${request.currency}",
        subtitle = "status ${request.lastStatus} · authoritative ${request.authoritative} · fingerprint ${request.fingerprint.take(12)}",
        tone = if (request.authoritative) ConsoleLine.Tone.SUCCESS else ConsoleLine.Tone.WARNING,
    )

    private fun status() {
        val requestId = screen?.input?.text?.toString().orEmpty().ifBlank { return }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.queryStatus(requestId)
            Toast.makeText(requireContext(), "${result.category} ${result.errorCode}: ${result.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun replay() {
        val cursor = screen?.input?.text?.toString()?.toLongOrNull() ?: 0L
        viewLifecycleOwner.lifecycleScope.launch {
            val result = (requireActivity().application as GatewayHost).gateway.replay(cursor, 50)
            Toast.makeText(requireContext(), "${result.category} ${result.errorCode}: ${result.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        screen = null
        super.onDestroyView()
    }
}
