package com.dotroid.ee.integrationlab.reports

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticHost
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.CoverageCalculator
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.model.QuickMicBoundary
import com.dotroid.ee.integrationlab.model.TestResultState
import com.dotroid.ee.integrationlab.storage.StorageHost
import com.dotroid.ee.integrationlab.storage.TestCaseResultEntity
import kotlinx.coroutines.launch
import java.io.File

class ReportsFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        console.title.text = "Test reports"
        console.input.visibility = View.GONE
        console.primary.text = "Refresh"
        console.secondary.text = "Export"
        console.tertiary.text = "Copy"
        console.extra.text = "Theme"
        console.primary.setOnClickListener { load(console) }
        console.secondary.setOnClickListener { export(console) }
        console.tertiary.setOnClickListener { copySummary(console) }
        console.extra.setOnClickListener { cycleTheme() }
        load(console)
        return console.root
    }

    private fun load(console: ConsoleScreen) {
        viewLifecycleOwner.lifecycleScope.launch {
            val results = (requireActivity().application as StorageHost).database.evidence().allResults()
            val summary = CoverageCalculator.summarize(results.map { it.result }.ifEmpty {
                List(PublicContractCatalog.all.size) { TestResultState.NOT_RUN.name }
            })
            console.body.text = "Methods ${PublicContractCatalog.all.size}. Stored results ${results.size}. PASS ${summary.passed}, FAIL ${summary.failed}, BLOCKED ${summary.blocked}, NOT_RUN ${summary.notRun}, NOT_APPLICABLE ${summary.notApplicable}. QuickMic ${QuickMicBoundary.STATUS}."
            console.adapter.submit(
                if (results.isEmpty()) {
                    listOf(ConsoleLine("none", "No in-app run yet", "Unit tests cover local policy. They are not cross-process Binder evidence.", ConsoleLine.Tone.WARNING))
                } else {
                    results.take(80).map { result ->
                        ConsoleLine(result.testId, "${result.result} · ${result.testId}", result.actual, tone(result.result))
                    }
                },
            )
        }
    }

    private fun export(console: ConsoleScreen) {
        viewLifecycleOwner.lifecycleScope.launch {
            val results = (requireActivity().application as StorageHost).database.evidence().allResults()
            val dir = requireContext().getExternalFilesDir("reports") ?: requireContext().filesDir
            val markdown = markdown(results)
            File(dir, "qualification.md").writeText(markdown)
            File(dir, "qualification.json").writeText(json(results))
            File(dir, "qualification.csv").writeText(csv(results))
            File(dir, "qualification.junit.xml").writeText(junit(results))
            console.body.text = "Wrote reports to ${dir.absolutePath}"
            Toast.makeText(requireContext(), "Reports written", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copySummary(console: ConsoleScreen) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("report", console.body.text))
    }

    private fun cycleTheme() {
        val next = when (AppCompatDelegate.getDefaultNightMode()) {
            AppCompatDelegate.MODE_NIGHT_YES -> AppCompatDelegate.MODE_NIGHT_NO
            AppCompatDelegate.MODE_NIGHT_NO -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else -> AppCompatDelegate.MODE_NIGHT_YES
        }
        viewLifecycleOwner.lifecycleScope.launch {
            (requireActivity().application as StorageHost).preferences.setTheme(
                when (next) {
                    AppCompatDelegate.MODE_NIGHT_YES -> "DARK"
                    AppCompatDelegate.MODE_NIGHT_NO -> "LIGHT"
                    else -> "SYSTEM"
                },
            )
        }
        AppCompatDelegate.setDefaultNightMode(next)
    }

    private fun tone(result: String) = when (result) {
        "PASS" -> ConsoleLine.Tone.SUCCESS
        "FAIL" -> ConsoleLine.Tone.DANGER
        "BLOCKED" -> ConsoleLine.Tone.WARNING
        else -> ConsoleLine.Tone.NEUTRAL
    }
}

class DiagnosticsFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        console.title.text = "IPC diagnostics"
        console.body.text = "Allowlisted fields only. PINs, PANs, keys and launch tokens are not recorded."
        console.input.hint = "Filter method"
        console.primary.text = "Refresh"
        console.secondary.text = "Clear"
        console.tertiary.visibility = View.VISIBLE
        console.tertiary.text = "EE reader diagnostic"
        console.extra.visibility = View.GONE
        fun render() {
            val query = console.input.text?.toString().orEmpty()
            val recovered = requireActivity().getSharedPreferences("product_ui_results", android.content.Context.MODE_PRIVATE)
                .getString("lastResult", null)
            console.body.text = listOfNotNull(
                "Allowlisted fields only. PINs, PANs, keys and launch tokens are not recorded.",
                recovered,
            ).joinToString("\n")
            val records = (requireActivity().application as DiagnosticHost).diagnostics.records.value
            console.adapter.submit(records.filter { query.isBlank() || it.methodName.contains(query, true) }.map { entry ->
                ConsoleLine(
                    entry.invocationId,
                    "${entry.resultCategory} · ${entry.interfaceName}.${entry.methodName}",
                    "${entry.errorCode} · ${entry.durationMs} ms · ${entry.connectionState}",
                    ConsoleLine.Tone.WARNING,
                )
            })
        }
        console.primary.setOnClickListener { render() }
        console.secondary.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                (requireActivity().application as DiagnosticHost).diagnostics.clear()
                (requireActivity().application as StorageHost).database.evidence().clearInvocations()
                render()
            }
        }
        console.tertiary.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val gateway = (requireActivity().application as GatewayHost).gateway
                val result = gateway.launchProductUi("DIAGNOSTIC")
                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
            }
        }
        console.input.addTextChangedListener(com.dotroid.ee.integrationlab.common.SimpleWatcher { render() })
        render()
        return console.root
    }
}

class GuideFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        console.title.text = "SDK integration guide"
        val role = (requireActivity().application as GatewayHost).clientRole
        console.body.text = """
            App A package com.dotroid.ee.integrationlab. This process role is $role.
            Consume only ee-payment-api, ee-payment-client, ee-ipc-api and ee-ipc-client when those AARs exist.
            Do not depend on App B private modules, processors, HAL classes or databases.
            labDebug binds the expected actions after an approved certificate pin is configured in assets/lab_trust.json.
            An observed fingerprint is never written into that file automatically.
            demoDebug does not open a Binder connection.
            PAY launches App B only through createPaymentLaunchDescriptor. That call is blocked while the SDK is missing.
            QuickMic is ${QuickMicBoundary.CLASSIFICATION}. No PIN capture is implemented.
            Production gates are not changed by this application.
        """.trimIndent()
        console.input.visibility = View.GONE
        console.primary.visibility = View.GONE
        console.secondary.visibility = View.GONE
        console.tertiary.visibility = View.GONE
        console.extra.visibility = View.GONE
        console.adapter.submit(emptyList())
        return console.root
    }
}

private fun markdown(results: List<TestCaseResultEntity>): String = buildString {
    appendLine("# App A qualification export")
    appendLine()
    appendLine("These rows are evidence from the in-app runner. BLOCKED is not PASS.")
    appendLine()
    results.forEach { result ->
        appendLine("## ${result.testId} ${result.title}")
        appendLine("- Result: ${result.result}")
        appendLine("- Requirement: ${result.requirement}")
        appendLine("- Expected: ${result.expected}")
        appendLine("- Actual: ${result.actual}")
        appendLine("- Evidence class: ${result.evidence}")
        appendLine()
    }
}

private fun json(results: List<TestCaseResultEntity>): String {
    val rows = results.joinToString(",") { result ->
        """{"id":${jsonString(result.testId)},"result":${jsonString(result.result)},"actual":${jsonString(result.actual)}}"""
    }
    return "[$rows]"
}

private fun csv(results: List<TestCaseResultEntity>): String = buildString {
    appendLine("id,result,requirement,expected,actual,evidence")
    results.forEach { result ->
        appendLine(listOf(result.testId, result.result, result.requirement, result.expected, result.actual, result.evidence).joinToString(",") { cell ->
            "\"" + cell.replace("\"", "'") + "\""
        })
    }
}

private fun junit(results: List<TestCaseResultEntity>): String = buildString {
    val failures = results.count { it.result == "FAIL" }
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("""<testsuite name="app-a-qualification" tests="${results.size}" failures="$failures">""")
    results.forEach { result ->
        appendLine("""  <testcase name="${result.testId}" classname="${result.groupName}">""")
        if (result.result == "FAIL") appendLine("    <failure message=\"${result.actual.take(180)}\"/>")
        if (result.result == "BLOCKED" || result.result == "NOT_RUN") {
            appendLine("    <skipped message=\"${result.result}\"/>")
        }
        appendLine("  </testcase>")
    }
    appendLine("</testsuite>")
}

private fun jsonString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
