package com.dotroid.ee.integrationlab.home

import android.app.Application
import android.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.ipc.IntegrationGateway
import com.dotroid.ee.integrationlab.model.ConnectionState
import com.dotroid.ee.integrationlab.model.ExecutionMode
import kotlinx.coroutines.launch

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val host = app as GatewayHost
    val gateway: IntegrationGateway = host.gateway
    val role: String = host.clientRole
    val versionName: String = host.appVersionName
    val connection = gateway.connection

    fun connect() = viewModelScope.launch { gateway.connect() }
    fun disconnect() = viewModelScope.launch { gateway.disconnect() }
    fun reconnect() = viewModelScope.launch { gateway.reconnect() }

    fun stateColor(state: ConnectionState, authentic: Boolean): Int = when {
        state == ConnectionState.CONNECTED && authentic -> Color.parseColor("#22C55E")
        state == ConnectionState.PARTIALLY_CONNECTED -> Color.parseColor("#F59E0B")
        state == ConnectionState.UNAUTHORIZED || state == ConnectionState.CERTIFICATE_MISMATCH -> Color.parseColor("#EF4444")
        state == ConnectionState.NOT_INSTALLED || state == ConnectionState.SERVICE_UNAVAILABLE -> Color.parseColor("#F59E0B")
        else -> Color.parseColor("#94A3B8")
    }

    fun modeLabel(mode: ExecutionMode): String = when (mode) {
        ExecutionMode.DEMO_SIMULATION -> "DEMO SIMULATION — not a Binder integration"
        ExecutionMode.LAB_BINDER -> "LAB BINDER — client $role — $versionName"
    }
}
