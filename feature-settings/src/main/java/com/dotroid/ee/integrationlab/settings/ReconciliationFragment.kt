package com.dotroid.ee.integrationlab.settings

import android.graphics.Bitmap
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.ipc.AttestationChallengeParser
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.AttestationInput
import com.dotroid.ee.integrationlab.model.ExecutionMode
import com.dotroid.ee.integrationlab.model.ReconciliationOutcome
import com.dotroid.ee.integrationlab.model.ReconciliationRecordView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * LAB only. Read-only reconciliation report plus authenticated attestation: the operator requests a
 * device challenge, hands it to Quasar, then pastes the signed approval token. Free-text maker and
 * checker ids are not accepted.
 */
class ReconciliationFragment : Fragment() {
    private var screen: ConsoleScreen? = null
    private var records: List<ReconciliationRecordView> = emptyList()
    private val selected = linkedSetOf<String>()
    private var lastChallenge: AttestationChallengeParser.Challenge? = null
    private var busy = false

    private val gateway get() = (requireActivity().application as GatewayHost).gateway

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        screen = console
        console.title.text = "RECONCILIATION (LAB)"
        console.input.hint = "Filter by request id, status or verdict"
        console.primary.text = "Refresh report"
        console.secondary.text = "Request historical attestation"
        console.tertiary.text = "Request journal-proven attestation"
        console.extra.text = "Submit approval token"
        console.primary.setOnClickListener { refresh() }
        console.secondary.setOnClickListener { requestChallenge("HISTORICAL_EVIDENCE_ATTESTED") }
        console.tertiary.setOnClickListener { requestChallenge("JOURNAL_PROVEN_SYNTHETIC") }
        console.extra.setOnClickListener { submitToken() }
        console.adapter.onClick = { line -> toggle(line.id) }
        console.input.addTextChangedListener(com.dotroid.ee.integrationlab.common.SimpleWatcher { render() })
        if (gateway.mode != ExecutionMode.LAB_BINDER) {
            console.body.text = "Reconciliation needs the LAB Binder build. Nothing was requested."
            listOf(console.primary, console.secondary, console.tertiary, console.extra).forEach { it.isEnabled = false }
        } else {
            console.body.text = "Read-only report from the EE. Tap rows to preselect request ids for a challenge."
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

    private fun requestChallenge(reason: String) {
        val ids = field("Request ids (comma separated)", selected.joinToString(","))
        val apk = field("Creating APK sha256")
        val assessment = field("Assessment document sha256")
        val evidence = field("Per-request evidence sha256")
        form("Request attestation challenge", ids, apk, assessment, evidence) {
            val requestIds = AttestationInput.parseRequestIds(ids.text.toString())
            val hashes = listOf(apk, assessment, evidence).map { it.text.toString().trim() }
            AttestationInput.challengeProblem(requestIds, hashes)?.let { return@form show(it) }
            viewLifecycleOwner.lifecycleScope.launch {
                val step = gateway.requestAttestationChallenge(requestIds, reason, hashes[0], hashes[1], hashes[2])
                val challenge = AttestationChallengeParser.parse(step.detail)
                if (step.success && challenge != null) {
                    lastChallenge = challenge
                    showChallenge(challenge)
                } else {
                    show("Challenge refused: ${step.errorCode} ${step.detail}\nNo record has changed.")
                }
            }
        }
    }

    private fun showChallenge(c: AttestationChallengeParser.Challenge) {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(android.widget.TextView(requireContext()).apply {
                text = "pendingRequestId ${c.pendingRequestId}\nnonce ${c.challengeNonce}\n" +
                    "requestIdsSha256 ${c.requestIdsSha256}\nserial ${c.deviceSerial}\n" +
                    "reason ${c.reason} · count ${c.requestCount}\nNothing has closed. Hand this challenge to Quasar."
            })
            qrBitmap(c.rawJson)?.let { bmp ->
                addView(ImageView(requireContext()).apply { setImageBitmap(bmp) })
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Attestation challenge")
            .setView(layout)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun submitToken() {
        val token = field("Approval token (v1.…)")
        form("Submit approval token", token) {
            val raw = token.text.toString().trim()
            if (raw.isEmpty()) return@form show("Paste the Quasar approval token.")
            viewLifecycleOwner.lifecycleScope.launch {
                val step = gateway.submitAttestationApprovalToken(raw)
                if (step.success) {
                    lastChallenge = null
                    selected.clear()
                    show("Token accepted. The EE appended RECONCILIATION_ATTESTED; refresh to see the result.")
                    refresh()
                } else {
                    show("Token refused: ${step.errorCode} ${step.detail}\nNo record has changed.")
                }
            }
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

    private fun qrBitmap(text: String): Bitmap? = runCatching {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 512, 512)
        val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565)
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        bmp
    }.getOrNull()

    override fun onDestroyView() {
        screen = null
        super.onDestroyView()
    }
}
