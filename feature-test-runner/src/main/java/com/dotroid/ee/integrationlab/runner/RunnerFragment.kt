package com.dotroid.ee.integrationlab.runner

import android.os.Build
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
import com.dotroid.ee.integrationlab.ipc.QualificationRunner
import com.dotroid.ee.integrationlab.model.QualificationCatalog
import com.dotroid.ee.integrationlab.model.TestResultState
import com.dotroid.ee.integrationlab.security.AndroidPackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import com.dotroid.ee.integrationlab.storage.StorageHost
import com.dotroid.ee.integrationlab.storage.TestCaseResultEntity
import com.dotroid.ee.integrationlab.storage.TestRunEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

class RunnerFragment : Fragment() {
    private var screen: ConsoleScreen? = null
    private var job: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        screen = console
        console.title.text = "Test Runner"
        console.body.text = "Safe runs never contact a financial switch. BLOCKED is not PASS. App B runtime cases stay blocked until the public SDK is present."
        console.input.visibility = View.GONE
        console.primary.text = "All safe"
        console.secondary.text = "Discovery"
        console.tertiary.text = "Local policy"
        console.extra.text = "Stop"
        console.primary.setOnClickListener { runCases(QualificationCatalog.cases) }
        console.secondary.setOnClickListener { runCases(QualificationCatalog.cases.filter { it.group.startsWith("A") }) }
        console.tertiary.setOnClickListener { runCases(QualificationCatalog.cases.filter { it.evidenceClass == "APP_A_POLICY" }) }
        console.extra.setOnClickListener {
            job?.cancel()
            Toast.makeText(requireContext(), "Stop requested", Toast.LENGTH_SHORT).show()
        }
        return console.root
    }

    private fun runCases(cases: List<com.dotroid.ee.integrationlab.model.QualificationCase>) {
        val console = screen ?: return
        job?.cancel()
        job = viewLifecycleOwner.lifecycleScope.launch {
            console.body.text = "Running ${cases.size} cases"
            val host = requireActivity().application as GatewayHost
            val runner = QualificationRunner(
                inspector = AndroidPackageInspector(requireContext()),
                resolver = ServiceResolver(requireContext()),
                trust = host.trust,
            )
            val executed = runner.run(cases)
            val runId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val dao = (requireActivity().application as StorageHost).database.evidence()
            dao.insertRun(TestRunEntity(runId, now, now, host.clientRole, "safe"))
            dao.insertResults(executed.map { item ->
                TestCaseResultEntity(
                    runId = runId,
                    testId = item.case.id,
                    requirement = item.case.requirement,
                    title = item.case.title,
                    groupName = item.case.group,
                    appAVersion = host.appVersionName,
                    appBVersion = "not-installed-or-unverified",
                    sdkVersion = "missing",
                    deviceIdentity = Build.MODEL,
                    androidVersion = Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT,
                    environment = "LAB",
                    preconditions = item.case.evidenceClass,
                    expected = item.case.expected,
                    actual = item.actual,
                    result = item.result.name,
                    durationMs = item.durationMs,
                    evidence = item.case.evidenceClass,
                    timestampEpochMs = now,
                )
            })
            console.adapter.submit(executed.map { item ->
                ConsoleLine(
                    id = item.case.id,
                    title = "${item.result.name} · ${item.case.id} ${item.case.title}",
                    subtitle = item.actual,
                    tone = when (item.result) {
                        TestResultState.PASS -> ConsoleLine.Tone.SUCCESS
                        TestResultState.FAIL -> ConsoleLine.Tone.DANGER
                        TestResultState.BLOCKED -> ConsoleLine.Tone.WARNING
                        else -> ConsoleLine.Tone.NEUTRAL
                    },
                )
            })
            val passed = executed.count { it.result == TestResultState.PASS }
            val blocked = executed.count { it.result == TestResultState.BLOCKED }
            console.body.text = "Finished. PASS $passed · BLOCKED $blocked · FAIL ${executed.count { it.result == TestResultState.FAIL }}. Passes of local policy are not App B qualification."
        }
    }

    override fun onDestroyView() {
        job?.cancel()
        screen = null
        super.onDestroyView()
    }
}
