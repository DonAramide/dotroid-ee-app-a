package com.dotroid.ee.integrationlab

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotroid.ee.integrationlab.diagnostics.MemoryDiagnosticSink
import com.dotroid.ee.integrationlab.ipc.LabIntegrationGateway
import com.dotroid.ee.integrationlab.model.InvocationResult
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PublicContractCatalog
import com.dotroid.ee.integrationlab.security.AndroidPackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phase 8C.6 (RR-06): adapter process death during an open entry session, driven by the host script
 * (`R6_SESSION_OPEN` marker → host SIGKILLs the adapter). No card is required; no detection is started.
 */
@RunWith(AndroidJUnit4::class)
class Phase8cAdapterResilienceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val appBPin = "da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c"
    private fun log(line: String) = Log.i(TAG, line)

    private fun gateway() = LabIntegrationGateway(
        context = context,
        inspector = AndroidPackageInspector(context),
        resolver = ServiceResolver(context),
        trustProvider = { LabTrustConfiguration(setOf(appBPin)) },
        diagnostics = MemoryDiagnosticSink(),
    )

    private suspend fun LabIntegrationGateway.call(iface: String, name: String, fields: Map<String, String> = emptyMap()): InvocationResult {
        val m = PublicContractCatalog.all.first { it.interfaceName == iface && it.methodName == name }
        val r = runCatching { invoke(m, fields) }.getOrElse { InvocationResult(false, "FAIL", it.javaClass.simpleName, it.message ?: "", 0) }
        log("$iface.$name category=${r.category} code=${r.errorCode} msg=${r.message.take(220)}")
        return r
    }

    private suspend fun openSession(gw: LabIntegrationGateway, phase: String): InvocationResult {
        gw.call("IEEManager", "discoverAdapters")
        gw.call("IEEManager", "getAdapterInfo", mapOf("adapterId" to "topwise-mp45p-lab"))
        val open = gw.call("IEEManager", "openEntrySession", mapOf("technologies" to "CONTACT", "timeoutMs" to "60000"))
        log("$phase openEntrySession category=${open.category}")
        return open
    }

    @Test
    fun r01_adapterDeathDuringSession() = runBlocking {
        val waitMs = args.getString("waitMs")?.toLongOrNull() ?: 10_000L
        val gw = gateway()
        gw.connect()
        val first = openSession(gw, "before")
        assertEquals("PASS", first.category)
        gw.call("IEntrySession", "readNonFinancialStatus")
        log("R6_SESSION_OPEN waitingMs=$waitMs")
        delay(waitMs)
        val afterKill = gw.call("IEntrySession", "readNonFinancialStatus")
        gw.call("IEEManager", "getServiceHealth")
        gw.call("IEntrySession", "releaseSession")
        log("R6_AFTER_KILL status=${afterKill.category}")

        val second = openSession(gw, "recovered")
        if (second.category == "PASS") {
            gw.call("IEntrySession", "readNonFinancialStatus")
            gw.call("IEntrySession", "requestSafeCleanup")
            gw.call("IEntrySession", "releaseSession")
        }
        log("R6_RESULT recoveredOpen=${second.category}")
        gw.disconnect()
        assertEquals("PASS", second.category)
    }

    private companion object {
        const val TAG = "EE_8C_R6"
    }
}
