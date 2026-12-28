package com.dotroid.ee.integrationlab.ipc

import android.content.Context
import com.dotroid.ee.integrationlab.model.AppBIdentity
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.ipc.client.AndroidEeServiceConnector
import com.dotroid.ee.ipc.client.EeConnectResult
import com.dotroid.ee.ipc.client.EeConnectionLifecycleListener
import com.dotroid.ee.ipc.client.EeConnectionState
import com.dotroid.ee.ipc.client.EeIpcClient
import com.dotroid.ee.payment.client.ConfigurationClient
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.PaymentClientConfig
import java.util.UUID

/** A cold EE start on a low-RAM terminal can take well over 15 s; giving up early restarts it. */
private const val COLD_START_BIND_TIMEOUT_MS = 45_000L

class SdkPaymentLink(val client: PaymentClient) : PlaneLink {
    override val plane = Plane.PAYMENT
    override val selfReconnecting = true
    override fun isConnected() = client.isConnected()
    override fun isAlive() = client.isConnected() && runCatching { client.getProtocolVersion() }.isSuccess
    override fun connect() = client.connect()
    override fun disconnect() = client.disconnect()
    override fun onLoss(listener: () -> Unit) = client.addDeathListener(listener)
}

class SdkConfigurationLink(val client: ConfigurationClient) : PlaneLink {
    override val plane = Plane.CONFIGURATION
    override val selfReconnecting = true
    override fun isConnected() = client.isConnected()
    override fun connect() = client.connect()
    override fun disconnect() = client.disconnect()
    override fun onLoss(listener: () -> Unit) = client.addDeathListener(listener)
}

/** The entry client has no SDK auto-reconnect; [PlaneSupervisor] retries it with backoff. */
class SdkEntryLink(val client: EeIpcClient) : PlaneLink {
    override val plane = Plane.ENTRY
    override val selfReconnecting = false

    @Volatile var lastConnectResult: EeConnectResult? = null
        private set

    override fun isConnected() = client.state() == EeConnectionState.CONNECTED

    override fun isAlive() = isConnected() && runCatching { client.getHealth().success }.getOrDefault(false)

    override fun connect(): Boolean {
        val result = client.connect(COLD_START_BIND_TIMEOUT_MS)
        lastConnectResult = result
        return when (result.state) {
            EeConnectionState.AUTH_REJECTED -> throw GatewayError.ServiceIdentityMismatch(Plane.ENTRY, "ENTRY_AUTH_REJECTED")
            EeConnectionState.PROTOCOL_MISMATCH -> throw GatewayError.ProtocolMismatch(Plane.ENTRY, result.error?.name ?: "PROTOCOL_MISMATCH")
            else -> result.connected
        }
    }

    override fun disconnect() = client.disconnect()

    override fun onLoss(listener: () -> Unit) {
        client.addLifecycleListener(object : EeConnectionLifecycleListener {
            override fun onServiceDied(previousServiceInstanceId: String?) = listener()
        })
    }
}

/** Builds genuine SDK clients with certificate pinning and SDK auto-reconnect enabled. */
class SdkPlaneLinkFactory(private val context: Context) : PlaneLinkFactory {
    private val clientInstanceId = "app-a-${UUID.randomUUID()}"

    override fun create(plane: Plane, approvedCertificateSha256: Set<String>): PlaneLink {
        val app = context.applicationContext
        val config = PaymentClientConfig(
            expectedPackage = AppBIdentity.PACKAGE,
            expectedCertSha256Pins = approvedCertificateSha256,
            bindTimeoutMs = COLD_START_BIND_TIMEOUT_MS,
            autoReconnect = true,
            clientInstanceId = clientInstanceId,
        )
        return when (plane) {
            Plane.PAYMENT -> SdkPaymentLink(PaymentClient(app, config))
            Plane.CONFIGURATION -> SdkConfigurationLink(ConfigurationClient(app, config))
            Plane.ENTRY -> SdkEntryLink(EeIpcClient(AndroidEeServiceConnector(app)))
        }
    }
}
