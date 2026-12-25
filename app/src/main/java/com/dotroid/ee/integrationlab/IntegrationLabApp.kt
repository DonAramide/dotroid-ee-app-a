package com.dotroid.ee.integrationlab

import android.app.Application
import android.util.Log
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticHost
import com.dotroid.ee.integrationlab.diagnostics.DiagnosticSink
import com.dotroid.ee.integrationlab.diagnostics.MemoryDiagnosticSink
import com.dotroid.ee.integrationlab.ipc.DemoIntegrationGateway
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.ipc.IntegrationGateway
import com.dotroid.ee.integrationlab.ipc.LabIntegrationGateway
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.IpcDiagnostic
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.security.AndroidPackageInspector
import com.dotroid.ee.integrationlab.security.ServiceResolver
import com.dotroid.ee.integrationlab.storage.AppDatabase
import com.dotroid.ee.integrationlab.storage.ConnectionHistoryEntity
import com.dotroid.ee.integrationlab.storage.FailClosedAppDatabase
import com.dotroid.ee.integrationlab.storage.IpcInvocationEntity
import com.dotroid.ee.integrationlab.storage.PersistenceBlockedException
import com.dotroid.ee.integrationlab.storage.PreferenceRepository
import com.dotroid.ee.integrationlab.storage.StorageHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

class IntegrationLabApp : Application(), GatewayHost, StorageHost, DiagnosticHost {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override val diagnostics: MemoryDiagnosticSink = MemoryDiagnosticSink()
    @Volatile
    var databaseDiagnostic: String = "DB_UNOPENED"
        private set
    override val database: AppDatabase by lazy {
        try {
            FailClosedAppDatabase.open(this).also { databaseDiagnostic = "DB_OPEN_CURRENT" }
        } catch (blocked: PersistenceBlockedException) {
            databaseDiagnostic = blocked.diagnostic
            throw blocked
        }
    }
    override val preferences: PreferenceRepository by lazy { PreferenceRepository(this) }
    override val trust: LabTrustConfiguration by lazy { loadTrust() }
    override val clientRole: String = BuildConfig.CLIENT_ROLE
    override val appVersionName: String = BuildConfig.VERSION_NAME
    private val persistingDiagnostics = PersistingDiagnosticSink(diagnostics) {
        database.evidence()
    }
    override val gateway: IntegrationGateway by lazy {
        if (BuildConfig.EXECUTION_MODE == "DEMO") {
            DemoIntegrationGateway(this, persistingDiagnostics)
        } else {
            LabIntegrationGateway(
                context = this,
                inspector = AndroidPackageInspector(this),
                resolver = ServiceResolver(this),
                trustProvider = { trust },
                diagnostics = persistingDiagnostics,
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            val saved = runCatching { database.evidence().requests() }.getOrElse {
                Log.w("PayAppPersistence", "storage blocked diagnostic=$databaseDiagnostic")
                return@launch
            }
            if (saved.isNotEmpty() && BuildConfig.EXECUTION_MODE == "LAB") {
                gateway.connect()
            }
        }
        appScope.launch {
            gateway.connection.collect { snapshot ->
                if (snapshot.state in TERMINAL_STATES) {
                    runCatching {
                        database.evidence().insertHistory(
                            ConnectionHistoryEntity(
                                state = snapshot.state.name,
                                detail = snapshot.detail.take(300),
                                epochMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun loadTrust(): LabTrustConfiguration {
        val text = assets.open("lab_trust.json").bufferedReader().use { it.readText() }
        val array = JSONObject(text).optJSONArray("approvedCertificateSha256") ?: return LabTrustConfiguration()
        val pins = buildSet {
            for (index in 0 until array.length()) {
                add(array.getString(index))
            }
        }
        return LabTrustConfiguration(pins)
    }

    private companion object {
        val TERMINAL_STATES = setOf(
            ConnectionState.NOT_INSTALLED,
            ConnectionState.CONNECTED,
            ConnectionState.PARTIALLY_CONNECTED,
            ConnectionState.DISCONNECTED,
            ConnectionState.UNAUTHORIZED,
            ConnectionState.CERTIFICATE_MISMATCH,
            ConnectionState.UNSUPPORTED_PROTOCOL,
            ConnectionState.SERVICE_UNAVAILABLE,
        )
    }
}

private class PersistingDiagnosticSink(
    private val memory: MemoryDiagnosticSink,
    private val dao: () -> com.dotroid.ee.integrationlab.storage.EvidenceDao,
) : DiagnosticSink {
    override suspend fun record(entry: IpcDiagnostic) {
        memory.record(entry)
        runCatching {
            dao().insertInvocation(
                IpcInvocationEntity(
                    invocationId = entry.invocationId,
                    interfaceName = entry.interfaceName,
                    methodName = entry.methodName,
                    requestId = entry.requestId,
                    correlationId = entry.correlationId,
                    startedEpochMs = entry.startedEpochMs,
                    finishedEpochMs = entry.finishedEpochMs,
                    durationMs = entry.durationMs,
                    connectionState = entry.connectionState,
                    resultCategory = entry.resultCategory,
                    errorCode = entry.errorCode,
                    sanitizedRequest = entry.sanitizedRequest.entries.joinToString(";") { "${it.key}=${it.value}" },
                    sanitizedResponse = entry.sanitizedResponse.entries.joinToString(";") { "${it.key}=${it.value}" },
                    callbackSequence = entry.callbackSequence,
                    serviceInstanceId = entry.serviceInstanceId,
                ),
            )
        }
    }
}
