package com.dotroid.ee.integrationlab

import android.os.Bundle
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotroid.ee.payment.PaymentEvent
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.PaymentClientConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Phase 8C device qualification against a LAB App B candidate with the synthetic window open.
 * All traffic uses the genuine public SDK over Binder. Scenarios are LAB-only (`labScenario`
 * extension, MOCK_PROCESSOR only). Each test logs sanitized `EE_8C` lines; launch tokens are never logged.
 */
@RunWith(AndroidJUnit4::class)
class Phase8cQualificationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args: Bundle = InstrumentationRegistry.getArguments()
    private val appBPin = "da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"
    private lateinit var client: PaymentClient

    private fun log(line: String) = Log.i(TAG, line)

    @Before
    fun setUp() {
        client = PaymentClient(
            context.applicationContext,
            PaymentClientConfig(
                expectedPackage = "com.dotroid.ee",
                expectedCertSha256Pins = setOf(appBPin),
                clientInstanceId = "app-a-8c-${UUID.randomUUID()}",
            ),
        )
        assertTrue(client.connect())
    }

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
    }

    private fun request(
        requestId: String = "p8c-${UUID.randomUUID()}",
        scenario: String? = null,
        amountMinor: Long = 500_000L,
        merchantId: String = "M1",
        terminalId: String = "T1",
        processor: String? = "MOCK_PROCESSOR",
    ) = PaymentTransactionRequest(
        requestId = requestId,
        correlationId = "corr-${UUID.randomUUID()}",
        transactionReference = requestId,
        transactionType = "PURCHASE",
        amountMinor = amountMinor,
        currency = "NGN",
        primaryProcessor = processor,
        secondaryProcessor = null,
        fallbackPolicy = "SAFE_ONLY",
        timeoutMs = 60_000L,
        merchantId = merchantId,
        terminalId = terminalId,
        extensionsJson = scenario?.let { """{"labScenario":"$it"}""" },
    )

    private fun ev(e: PaymentEvent) = "${e.eventSequence}:${e.eventType}:${e.status}"

    private fun awaitStatus(requestId: String, accept: (String) -> Boolean, timeoutMs: Long = 20_000L): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        var status = ""
        while (System.currentTimeMillis() < deadline) {
            status = client.getStatus(requestId).status
            if (accept(status)) return status
            Thread.sleep(150)
        }
        return status
    }

    private fun awaitTerminal(requestId: String, timeoutMs: Long = 20_000L) =
        awaitStatus(requestId, { it in TERMINAL }, timeoutMs)

    private fun replay(requestId: String) = client.replayEvents(requestId, 0L).events.map(::ev)

    private fun snapshot(requestId: String): String {
        val s = client.getStatus(requestId)
        return "status=${s.status} certainty=${s.submissionCertainty} enquiry=${s.enquiryRequired} lastSeq=${s.lastEventSequence} err=${s.error?.code}"
    }

    // ---------------- RR-08 cancellation and state integrity ----------------

    @Test
    fun c01_cancelAfterApprovedIsRejected() {
        val r = request(scenario = "APPROVED")
        val sub = client.submit(r)
        assertEquals("ACCEPTED", sub.resultCode)
        assertEquals("APPROVED", awaitTerminal(r.requestId))
        val before = replay(r.requestId)
        val cancel = client.cancel(r.requestId, "8C cancel after approved")
        val after = replay(r.requestId)
        log("c01 requestId=${r.requestId} cancel success=${cancel.success} code=${cancel.errorCode} msg=${cancel.errorMessage} state=${cancel.state} ${snapshot(r.requestId)} replayBefore=$before replayAfter=$after")
        assertFalse(cancel.success)
        assertEquals(2005, cancel.errorCode)
        assertEquals("APPROVED", client.getStatus(r.requestId).status)
        assertEquals(before, after)
    }

    @Test
    fun c02_cancelAfterDeclinedIsRejected() {
        val r = request(scenario = "DECLINED")
        client.submit(r)
        assertEquals("DECLINED", awaitTerminal(r.requestId))
        val cancel = client.cancel(r.requestId, "8C cancel after declined")
        log("c02 requestId=${r.requestId} cancel success=${cancel.success} code=${cancel.errorCode} msg=${cancel.errorMessage} ${snapshot(r.requestId)} replay=${replay(r.requestId)}")
        assertFalse(cancel.success)
        assertEquals("DECLINED", client.getStatus(r.requestId).status)
    }

    @Test
    fun c03_cancelBeforeDispatchCancels() {
        val r = request(scenario = "APPROVED;HOLD_BEFORE_DISPATCH=4000")
        client.submit(r)
        Thread.sleep(500)
        val cancel = client.cancel(r.requestId, "8C cancel before dispatch")
        Thread.sleep(5_000)
        val replayed = replay(r.requestId)
        log("c03 requestId=${r.requestId} cancel success=${cancel.success} code=${cancel.errorCode} msg=${cancel.errorMessage} ${snapshot(r.requestId)} replay=$replayed")
        assertTrue(cancel.success)
        val s = client.getStatus(r.requestId)
        assertEquals("CANCELLED", s.status)
        assertEquals("CONFIRMED_NOT_PROCESSED", s.submissionCertainty)
        assertFalse(replayed.any { it.contains("APPROVED") || it.contains("PROCESSING") })
    }

    @Test
    fun c04_cancelInFlightIsRejectedAndOutcomeLands() {
        val r = request(scenario = "APPROVED;HOLD_IN_PROCESSOR=4000")
        client.submit(r)
        awaitStatus(r.requestId, { it == "PROCESSING" }, 5_000)
        val cancel = client.cancel(r.requestId, "8C cancel in flight")
        val final = awaitTerminal(r.requestId)
        log("c04 requestId=${r.requestId} cancel success=${cancel.success} code=${cancel.errorCode} msg=${cancel.errorMessage} final=$final ${snapshot(r.requestId)} replay=${replay(r.requestId)}")
        assertFalse(cancel.success)
        assertEquals("APPROVED", final)
    }

    @Test
    fun c05_cancelUnknownPreservesReconciliation() {
        val r = request(scenario = "UNKNOWN")
        client.submit(r)
        val st = awaitTerminal(r.requestId)
        val cancel = client.cancel(r.requestId, "8C cancel unknown")
        val s = client.getStatus(r.requestId)
        log("c05 requestId=${r.requestId} status=$st cancel success=${cancel.success} code=${cancel.errorCode} msg=${cancel.errorMessage} ${snapshot(r.requestId)}")
        assertEquals("UNKNOWN_OUTCOME", s.status)
        assertFalse(cancel.success)
        assertTrue(s.enquiryRequired)
    }

    @Test
    fun c06_cancelIsIdempotentOnCancelled() {
        val r = request(scenario = "APPROVED;HOLD_BEFORE_DISPATCH=3000")
        client.submit(r)
        Thread.sleep(300)
        val first = client.cancel(r.requestId, "8C first")
        val second = client.cancel(r.requestId, "8C second")
        log("c06 requestId=${r.requestId} first=${first.success}/${first.idempotentReplay} second=${second.success}/${second.idempotentReplay} ${snapshot(r.requestId)}")
        assertTrue(first.success)
        assertTrue(second.success && second.idempotentReplay)
    }

    @Test
    fun c07_cancelRaceAgainstApproval() {
        val pool = Executors.newFixedThreadPool(4)
        var cancelled = 0
        var approved = 0
        repeat(10) { i ->
            val r = request(scenario = "APPROVED;HOLD_BEFORE_DISPATCH=400")
            client.submit(r)
            val latch = CountDownLatch(1)
            pool.execute { Thread.sleep(i * 80L); client.cancel(r.requestId, "race"); latch.countDown() }
            latch.await(5, TimeUnit.SECONDS)
            val final = awaitTerminal(r.requestId)
            val events = replay(r.requestId)
            val terminalEvents = events.count { e -> TERMINAL.any { e.endsWith(":$it") } }
            log("c07 i=$i requestId=${r.requestId} final=$final terminalEvents=$terminalEvents replay=$events")
            assertEquals(1, terminalEvents)
            assertTrue(final == "CANCELLED" || final == "APPROVED")
            if (final == "CANCELLED") cancelled++ else approved++
        }
        pool.shutdown()
        log("c07 summary cancelled=$cancelled approved=$approved")
        assertTrue(cancelled > 0 && approved > 0)
    }

    // ---------------- RR-09 submit callback ----------------

    @Test
    fun k01_submitCallbackReceivesFullOrderedSequence() {
        val r = request(scenario = "APPROVED")
        val got = Collections.synchronizedList(mutableListOf<String>())
        val done = CountDownLatch(1)
        val sub = client.submit(r) { e -> got += ev(e); if (e.status in TERMINAL) done.countDown() }
        assertTrue(done.await(15, TimeUnit.SECONDS))
        Thread.sleep(300)
        val replayed = replay(r.requestId)
        log("k01 requestId=${r.requestId} result=${sub.resultCode} callback=$got replay=$replayed match=${got.toList() == replayed}")
        assertEquals(replayed, got.toList())
        assertEquals("1:TRANSACTION_ACCEPTED:ACCEPTED", got.first())
    }

    @Test
    fun k02_submitCallbackSlowCompletion() {
        val r = request(scenario = "DELAYED;HOLD_IN_PROCESSOR=5000")
        val got = Collections.synchronizedList(mutableListOf<String>())
        val done = CountDownLatch(1)
        client.submit(r) { e -> got += ev(e); if (e.status in TERMINAL) done.countDown() }
        assertTrue(done.await(20, TimeUnit.SECONDS))
        Thread.sleep(300)
        log("k02 requestId=${r.requestId} callback=$got replay=${replay(r.requestId)}")
        assertEquals(replay(r.requestId), got.toList())
    }

    @Test
    fun k03_duplicateSubmitReattachesToInFlight() {
        val r = request(scenario = "APPROVED;HOLD_IN_PROCESSOR=4000")
        val first = Collections.synchronizedList(mutableListOf<String>())
        val second = Collections.synchronizedList(mutableListOf<String>())
        val done = CountDownLatch(2)
        client.submit(r) { e -> first += ev(e); if (e.status in TERMINAL) done.countDown() }
        Thread.sleep(800)
        val dup = client.submit(r) { e -> second += ev(e); if (e.status in TERMINAL) done.countDown() }
        assertTrue(done.await(20, TimeUnit.SECONDS))
        log("k03 requestId=${r.requestId} dup=${dup.resultCode} first=$first second=$second")
        assertEquals("DUPLICATE", dup.resultCode)
        assertTrue(second.any { it.endsWith(":APPROVED") })
    }

    @Test
    fun k04_conflictingDuplicateDoesNotAttach() {
        val r = request(scenario = "APPROVED;HOLD_IN_PROCESSOR=3000")
        client.submit(r)
        Thread.sleep(400)
        val got = Collections.synchronizedList(mutableListOf<String>())
        val conflict = client.submit(r.copy(amountMinor = 600_000L)) { e -> got += ev(e) }
        awaitTerminal(r.requestId)
        Thread.sleep(800)
        log("k04 requestId=${r.requestId} conflict=${conflict.resultCode} code=${conflict.error?.code} conflictCallbackEvents=$got")
        assertEquals("CONFLICT", conflict.resultCode)
        assertTrue(got.isEmpty())
    }

    @Test
    fun k05_throwingCallbackDoesNotAffectProcessing() {
        val r = request(scenario = "APPROVED")
        client.submit(r) { throw IllegalStateException("8C client callback failure") }
        val final = awaitTerminal(r.requestId)
        log("k05 requestId=${r.requestId} final=$final replay=${replay(r.requestId)}")
        assertEquals("APPROVED", final)
    }

    @Test
    fun k06_concurrentSubmitsWithCallbacks() {
        val n = 12
        val pool = Executors.newFixedThreadPool(6)
        val ids = (1..n).map { "p8c-conc-${UUID.randomUUID()}" }
        val matches = Collections.synchronizedList(mutableListOf<Boolean>())
        val done = CountDownLatch(n)
        ids.forEach { id ->
            pool.execute {
                val got = Collections.synchronizedList(mutableListOf<String>())
                val term = CountDownLatch(1)
                client.submit(request(requestId = id, scenario = "APPROVED")) { e -> got += ev(e); if (e.status in TERMINAL) term.countDown() }
                term.await(20, TimeUnit.SECONDS)
                Thread.sleep(200)
                matches += got.toList() == replay(id)
                done.countDown()
            }
        }
        assertTrue(done.await(60, TimeUnit.SECONDS))
        pool.shutdown()
        val statuses = ids.map { client.getStatus(it).status }
        log("k06 n=$n callbackMatchesReplay=${matches.count { it }} statuses=${statuses.groupingBy { it }.eachCount()}")
        assertTrue(statuses.all { it == "APPROVED" })
        assertEquals(n, matches.count { it })
    }

    // ---------------- RR-05 scenario table ----------------

    @Test
    fun s01_scenarioTable() {
        val expected = linkedMapOf(
            "APPROVED" to "APPROVED",
            "DECLINED" to "DECLINED",
            "DELAYED" to "APPROVED",
            "NOT_SENT" to "FAILED",
            "PROCESSOR_UNAVAILABLE" to "FAILED",
            "TIMEOUT_BEFORE_DISPATCH" to "FAILED",
            "TIMEOUT_AFTER_DISPATCH" to "UNKNOWN_OUTCOME",
            "UNKNOWN" to "UNKNOWN_OUTCOME",
            "RECONCILIATION_REQUIRED" to "UNKNOWN_OUTCOME",
        )
        val failures = mutableListOf<String>()
        for ((scenario, want) in expected) {
            val r = request(scenario = scenario)
            val sub = client.submit(r)
            val got = awaitTerminal(r.requestId)
            log("s01 scenario=$scenario requestId=${r.requestId} submit=${sub.resultCode} expected=$want ${snapshot(r.requestId)}")
            if (got != want) failures += "$scenario:$got"
        }
        assertTrue("mismatches=$failures", failures.isEmpty())
    }

    @Test
    fun s02_invalidScenarioRejected() {
        val bad = listOf("NOPE", "APPROVED;HOLD_IN_PROCESSOR=999999", "APPROVED;NOT_A_CHECKPOINT=10")
        for (spec in bad) {
            val r = request(scenario = spec)
            val sub = client.submit(r)
            log("s02 spec=$spec result=${sub.resultCode} code=${sub.error?.code} msg=${sub.error?.message} status=${client.getStatus(r.requestId).error?.code}")
            assertEquals("REJECTED", sub.resultCode)
        }
    }

    @Test
    fun s03_entitlementUnderEligibleRequest() {
        val cases = listOf(
            "foreign-merchant" to request(merchantId = "M9"),
            "foreign-terminal" to request(terminalId = "T9"),
            "live-processor" to request(processor = "NIBSS"),
            "zero-amount" to request(amountMinor = 0L),
        )
        for ((label, r) in cases) {
            val sub = client.submit(r)
            val status = if (sub.resultCode == "ACCEPTED") awaitTerminal(r.requestId, 8_000L) else ""
            log("s03 case=$label result=${sub.resultCode} code=${sub.error?.code} category=${sub.error?.category} msg=${sub.error?.message} status=$status")
            if (label == "live-processor") assertEquals(2004, sub.error?.code)
            else assertFalse(sub.error?.code == 2004)
            assertFalse(status == "APPROVED")
        }
    }

    @Test
    fun s04_unownedAndForwardedHandles() {
        val ghost = "p8c-unowned-${UUID.randomUUID()}"
        val st = client.getStatus(ghost)
        val cancel = client.cancel(ghost, "unowned")
        val rp = client.replayEvents(ghost, 0L)
        val reg = client.registerListener("p8c-l-${UUID.randomUUID()}", ghost) { }
        log("s04 unowned status=${st.error?.code} cancel=${cancel.errorCode} replay=${rp.error?.code} listener=${reg.success}/${reg.errorCode}")
        assertEquals(2006, st.error?.code)
        assertFalse(cancel.success)
        assertFalse(reg.success)
    }

    /** Run only against the synthetic-disabled candidate (window closed). */
    @Test
    fun w01_windowClosedRejectsExecutionAndScenarios() {
        val plain = request()
        val p = client.submit(plain)
        log("w01 plain result=${p.resultCode} code=${p.error?.code} msg=${p.error?.message} status=${client.getStatus(plain.requestId).error?.code}")
        assertEquals("REJECTED", p.resultCode)
        assertEquals(2004, p.error?.code)
        assertEquals(2006, client.getStatus(plain.requestId).error?.code)

        val scen = request(scenario = "APPROVED")
        val s = client.submit(scen)
        log("w01 scenario result=${s.resultCode} code=${s.error?.code} msg=${s.error?.message} status=${client.getStatus(scen.requestId).error?.code}")
        assertEquals("REJECTED", s.resultCode)
        assertEquals(2004, s.error?.code)
        assertEquals(2006, client.getStatus(scen.requestId).error?.code)
    }

    // ---------------- 8C.4 process death (driven by host script) ----------------

    @Test
    fun d01_submitHoldForProcessDeath() {
        val scenario = args.getString("scenario").orEmpty()
        assertTrue("pass -e scenario", scenario.isNotBlank())
        val r = request(requestId = args.getString("requestId") ?: "p8c-death-${UUID.randomUUID()}", scenario = scenario)
        log("d01 R3_DEATH_REQUEST_ID=${r.requestId} scenario=$scenario")
        val sub = runCatching { client.submit(r) }
        log("d01 submit result=${sub.getOrNull()?.resultCode} error=${sub.exceptionOrNull()?.javaClass?.simpleName}")
        if (args.getString("cancel") == "true") {
            Thread.sleep(300)
            val c = runCatching { client.cancel(r.requestId, "8C cancel for death checkpoint") }
            log("d01 cancel success=${c.getOrNull()?.success} error=${c.exceptionOrNull()?.javaClass?.simpleName}")
        }
        // Keep the binding alive so the only App B death in the run is the one the host script induces.
        val holdMs = args.getString("holdMs")?.toLongOrNull() ?: 0L
        if (holdMs > 0) Thread.sleep(holdMs)
        log("d01 done connected=${client.isConnected()}")
    }

    @Test
    fun d02_verifyAfterProcessDeath() {
        val requestId = args.getString("requestId").orEmpty()
        val expect = args.getString("expect").orEmpty()
        assertTrue("pass -e requestId", requestId.isNotBlank())
        val info = client.getServiceInfo()
        val s = client.getStatus(requestId)
        val replayed = if (s.error == null) replay(requestId) else emptyList()
        val dup = client.submit(request(requestId = requestId, scenario = args.getString("scenario")))
        Thread.sleep(1_500)
        val after = client.getStatus(requestId)
        log("d02 requestId=$requestId service=${info.serviceVersion} instance=${info.serviceInstanceId} status=${s.status} certainty=${s.submissionCertainty} enquiry=${s.enquiryRequired} err=${s.error?.code} replay=$replayed resubmit=${dup.resultCode} afterResubmit=${after.status}")
        if (expect.isNotBlank()) assertEquals(expect, if (s.error?.code == 2006) "NOT_FOUND" else s.status)
    }

    private companion object {
        const val TAG = "EE_8C"
        val TERMINAL = setOf("APPROVED", "DECLINED", "FAILED", "CANCELLED", "UNKNOWN_OUTCOME")
    }
}
