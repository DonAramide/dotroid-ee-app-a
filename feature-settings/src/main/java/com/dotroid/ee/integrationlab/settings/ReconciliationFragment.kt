package com.dotroid.ee.integrationlab.settings

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.AttestationInput
import com.dotroid.ee.integrationlab.model.AttestationStepResult
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.ReconciliationRecordView
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * LAB only. Read-only view of the EE reconciliation report (verdict per unresolved record, no card
 * data) plus the two-operator maker-checker attestation. The maker step only records a pending
 * request at the EE; nothing closes until a different operator approves it as checker. The app
 * never fills in operator ids and never approves on its own.
 */
class ReconciliationFragment : Fragment() {
    private var screen: ConsoleScreen? = null
    private var records: List<ReconciliationRecordView> = emptyList()
    private val selected = linkedSetOf<String>()
    private var lastPendingRequestId: String? = null
    private var lastMakerId: String? = null
    private var busy = false

    private val gateway get() = (requireActivity().application as GatewayHost).gateway

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        screen = console
        console.title.text = "RECONCILIATION (LAB)"
        console.input.hint = "Filter by request id, status or verdict"
        console.primary.text = "Refresh report"
        console.secondary.text = "Maker: journal"
        console.tertiary.text = "Maker: historical"
        console.extra.text = "Checker: approve"
        console.primary.setOnClickListener { refresh() }
        console.secondary.setOnClickListener { makerJournalProven() }
        console.tertiary.setOnClickListener { makerHistorical() }
        console.extra.setOnClickListener { checker() }
        console.adapter.onClick = { line -> toggle(line.id) }
        console.input.addTextChangedListener(com.dotroid.ee.integrationlab.common.SimpleWatcher { render() })
        if (gateway.mode != ExecutionMode.LAB_BINDER) {
            console.body.text = "Reconciliation needs the LAB Binder build. Nothing was requested."
            listOf(console.primary, console.secondary, console.tertiary, console.extra).forEach { it.isEnabled = false }
        } else {
            console.body.text = "Read-only report from the EE. Tap rows to preselect request ids for a maker request."
            refresh()
        }
        return console.root
    }

    private fun refresh() {
        if (busy) return
        busy = true
        screen?.body?.text = "Asking the EE for its reconciliation report…"
        viewLifecycleOwner.lifecycleScope.launch {
            when (val outcome = gateway.reconciliationReport()) {
                is ReconciliationOutcome.Report -> {
                    val r = outcome.report
                    records = r.records
                    selected.retainAll(records.map { it.requestId }.toSet())
                    screen?.body?.text = buildString {
                        append("EE ${r.serviceVersion ?: "?"} · channel ${r.releaseChannel ?: "?"} · attestation ")
                        append(if (r.attestationAvailable) "available" else "NOT available on this build")
                        append("\nUnresolved ${r.totalUnresolved} · eligible ${r.eligibleCount} · not eligible ${r.notEligibleCount}")
                        append(" · attested closed ${r.attestedClosedCount}")
                        if (!r.complete) append("\nReport is truncated; more unresolved records exist than were listed.")
                    }
                }
                is ReconciliationOutcome.Failed -> {
                    records = emptyList()
                    screen?.body?.text = "Report unavailable: ${outcome.code} ${outcome.detail}\nThis is not proof that nothing is unresolved."
                }
            }
            busy = false
            render()
        }
    }

    private fun render() {
        val console = screen ?: return
        val query = console.input.text?.toString().orEmpty()
        val lines = records.filter {
            query.isBlank() || it.requestId.contains(query, true) || (it.status ?: "").contains(query, true) ||
                it.eligibility.contains(query, true)
        }.map { r ->
            ConsoleLine(
                id = r.requestId,
                title = "${if (r.requestId in selected) "[x] " else ""}${r.requestId} · ${r.status ?: "?"} · ${r.eligibility}",
                subtitle = buildString {
                    append("certainty ${r.submissionCertainty ?: "?"}")
                    r.createdAtEpochMs?.takeIf { it > 0 }?.let { append(" · created ${formatTime(it)}") }
                    r.createdByServiceVersion?.let { append(" · by EE $it") }
                    if (r.reasons.isNotEmpty()) append("\nreasons ${r.reasons.joinToString()}")
                    if (r.missingProvenance.isNotEmpty()) append("\nmissing provenance ${r.missingProvenance.joinToString()}")
                    r.historicalEligibility?.let { append("\nhistorical $it") }
                    if (r.historicalReasons.isNotEmpty()) append(" (${r.historicalReasons.joinToString()})")
                },
                tone = when (r.eligibility) {
                    "ELIGIBLE" -> ConsoleLine.Tone.SUCCESS
                    "ELIGIBLE_HISTORICAL_EVIDENCE" -> ConsoleLine.Tone.WARNING
                    "ALREADY_CLOSED" -> ConsoleLine.Tone.NEUTRAL
                    else -> ConsoleLine.Tone.DANGER
                },
            )
        }
        console.adapter.submit(lines)
    }

    private fun toggle(requestId: String) {
        if (!selected.remove(requestId)) selected += requestId
        render()
    }

    private fun makerJournalProven() {
        val ids = field("Request ids (comma separated)", selected.joinToString(","))
        val evidence = field("Evidence reference (sha256 hex)")
        val maker = field("Maker operator id")
        form("Maker: journal-proven synthetic attestation", ids, evidence, maker) {
            val requestIds = AttestationInput.parseRequestIds(ids.text.toString())
            val evidenceRef = evidence.text.toString().trim()
            val makerId = maker.text.toString().trim()
            AttestationInput.makerProblem(requestIds, listOf(evidenceRef), makerId)?.let { return@form show(it) }
            viewLifecycleOwner.lifecycleScope.launch {
                onMaker(makerId, gateway.requestSyntheticAttestation(requestIds, evidenceRef, makerId))
            }
        }
    }

    private fun makerHistorical() {
        val ids = field("Request ids (comma separated)", selected.joinToString(","))
        val apk = field("Creating APK sha256")
        val assessment = field("Assessment document sha256")
        val perRequest = field("Per-request evidence sha256")
        val maker = field("Maker operator id")
        form("Maker: historical-evidence attestation", ids, apk, assessment, perRequest, maker) {
            val requestIds = AttestationInput.parseRequestIds(ids.text.toString())
            val hashes = listOf(apk, assessment, perRequest).map { it.text.toString().trim() }
            val makerId = maker.text.toString().trim()
            AttestationInput.makerProblem(requestIds, hashes, makerId)?.let { return@form show(it) }
            viewLifecycleOwner.lifecycleScope.launch {
                onMaker(makerId, gateway.requestHistoricalEvidenceAttestation(requestIds, hashes[0], hashes[1], hashes[2], makerId))
            }
        }
    }

    private fun onMaker(makerId: String, step: AttestationStepResult) {
        if (step.success && step.pendingRequestId != null) {
            lastPendingRequestId = step.pendingRequestId
            lastMakerId = makerId
            show(
                "Pending attestation recorded at the EE by maker $makerId.\nPending id ${step.pendingRequestId}\n" +
                    "No record has changed. A different operator must approve it as checker within 15 minutes.",
            )
        } else {
            show("Maker request refused: ${step.errorCode} ${step.detail}\nNo record has changed.")
        }
    }

    private fun checker() {
        val pending = field("Pending attestation id", lastPendingRequestId.orEmpty())
        val checker = field("Checker operator id (not the maker)")
        form("Checker: approve attestation", pending, checker) {
            val pendingId = pending.text.toString().trim()
            val checkerId = checker.text.toString().trim()
            AttestationInput.checkerProblem(pendingId, checkerId, lastMakerId.takeIf { pendingId == lastPendingRequestId })
                ?.let { return@form show(it) }
            AlertDialog.Builder(requireContext())
                .setTitle("Confirm approval")
                .setMessage(
                    "Checker $checkerId approves pending attestation $pendingId. The EE re-checks eligibility and closes " +
                        "each record as CLOSED_SYNTHETIC_NO_FINANCIAL_EFFECT. This is not an approval of any payment.",
                )
                .setPositiveButton("Approve") { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        val step = gateway.approveSyntheticAttestation(pendingId, checkerId)
                        if (step.success) {
                            lastPendingRequestId = null
                            lastMakerId = null
                            selected.clear()
                            show("Approved by checker $checkerId. The EE appended RECONCILIATION_ATTESTED; refresh to see the result.")
                            refresh()
                        } else {
                            show("Checker approval refused: ${step.errorCode} ${step.detail}\nNo record has changed.")
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun field(hint: String, value: String = ""): EditText = EditText(requireContext()).apply {
        this.hint = hint
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setText(value)
    }

    private fun form(title: String, vararg fields: EditText, onSubmit: () -> Unit) {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            fields.forEach { addView(it) }
        }
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setView(layout)
            .setPositiveButton("Send") { _, _ -> onSubmit() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun show(message: String) {
        AlertDialog.Builder(requireContext()).setMessage(message).setPositiveButton("Close", null).show()
    }

    private fun formatTime(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(epochMs))

    override fun onDestroyView() {
        screen = null
        super.onDestroyView()
    }
}
