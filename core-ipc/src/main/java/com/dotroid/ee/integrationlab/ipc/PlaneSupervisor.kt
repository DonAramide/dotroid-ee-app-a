package com.dotroid.ee.integrationlab.ipc

import android.os.Looper
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.PlaneLinkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** One Binder plane as seen by the gateway. */
interface PlaneLink {
    val plane: Plane

    /** True when the SDK itself rebinds after a loss (payment/configuration with autoReconnect). */
    val selfReconnecting: Boolean

    fun isConnected(): Boolean

    /**
     * Connected and answering a cheap read-only call. A binder whose host process is gone can still
     * look connected until Android reports the loss. Blocks; never call on the main thread.
     */
    fun isAlive(): Boolean = isConnected()

    /** Blocks until bound and validated. Never call on the main thread. Throws SDK errors or [GatewayError]. */
    fun connect(): Boolean

    fun disconnect()

    fun onLoss(listener: () -> Unit)
}

fun interface PlaneLinkFactory {
    fun create(plane: Plane, approvedCertificateSha256: Set<String>): PlaneLink
}

internal fun isAndroidMainThread(): Boolean {
    val main = Looper.getMainLooper() ?: return false
    return Looper.myLooper() === main
}

/**
 * Tracks each plane independently: connects only the planes asked for, off the main thread, and
 * reports CONNECTED / RECONNECTING / DISCONNECTED per plane. Restoring a plane restores
 * communication only; it never issues financial calls.
 */
class PlaneSupervisor(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val isMainThread: () -> Boolean = ::isAndroidMainThread,
    private val pollMs: Long = 500L,
    private val reconnectWindowMs: Long = 30_000L,
    private val slowPollMs: Long = 5_000L,
    private val initialBackoffMs: Long = 1_000L,
    private val maxBackoffMs: Long = 30_000L,
) {
    private val links = ConcurrentHashMap<Plane, PlaneLink>()
    private val wanted = ConcurrentHashMap<Plane, Boolean>()
    private val monitors = ConcurrentHashMap<Plane, Job>()
    private val lastErrors = ConcurrentHashMap<Plane, GatewayError>()
    private val mutableStates = MutableStateFlow(Plane.entries.associateWith { PlaneLinkState.DISCONNECTED })
    val states: StateFlow<Map<Plane, PlaneLinkState>> = mutableStates.asStateFlow()

    fun link(plane: Plane): PlaneLink? = links[plane]

    fun register(link: PlaneLink) {
        links.put(link.plane, link)?.takeIf { it !== link }?.let { old -> runCatching { old.disconnect() } }
        link.onLoss { onLoss(link) }
    }

    fun isConnected(plane: Plane): Boolean = links[plane]?.isConnected() == true

    /** Blocking liveness probe; see [PlaneLink.isAlive]. */
    fun isAlive(plane: Plane): Boolean = runCatching { links[plane]?.isAlive() == true }.getOrDefault(false)

    fun lastError(plane: Plane): GatewayError? = lastErrors[plane]

    /**
     * Connects every plane in [planes] that is not already connected, each independently, on
     * [ioDispatcher]. Returns the failures keyed by plane.
     */
    suspend fun connect(planes: Collection<Plane>): Map<Plane, GatewayError> = withContext(ioDispatcher) {
        check(!isMainThread()) { "Plane binding must not run on the main thread." }
        val failures = linkedMapOf<Plane, GatewayError>()
        for (plane in planes) {
            val link = links[plane]
            if (link == null) {
                failures[plane] = GatewayError.PlaneNotConnected(plane)
                continue
            }
            if (link.isConnected()) {
                setState(plane, PlaneLinkState.CONNECTED)
                continue
            }
            wanted[plane] = true
            val error = try {
                if (link.connect() && link.isConnected()) null else GatewayError.PlaneNotConnected(plane)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Throwable) {
                SdkErrorMapper.map(plane, failure)
            }
            if (error == null) {
                monitors.remove(plane)?.cancel()
                lastErrors.remove(plane)
                setState(plane, PlaneLinkState.CONNECTED)
            } else {
                lastErrors[plane] = error
                failures[plane] = error
                // Initial bind can fail while the EE process is still starting (R7-R1 D2). Retry with
                // the same backoff used after a loss, inside the reconnect window. Never a financial call.
                setState(plane, PlaneLinkState.RECONNECTING)
                startWatch(link, retryConnect = true)
            }
        }
        failures
    }

    fun disconnectAll() {
        wanted.clear()
        monitors.values.forEach { it.cancel() }
        monitors.clear()
        links.values.forEach { runCatching { it.disconnect() } }
        links.clear()
        lastErrors.clear()
        mutableStates.value = Plane.entries.associateWith { PlaneLinkState.DISCONNECTED }
    }

    private fun onLoss(link: PlaneLink) {
        val plane = link.plane
        if (links[plane] !== link || wanted[plane] != true) return
        setState(plane, PlaneLinkState.RECONNECTING)
        startWatch(link, retryConnect = !link.selfReconnecting)
    }

    /**
     * Marks every live plane CONNECTED. Used when Reconnect finds every binder answering so the
     * published link state cannot stay RECONNECTING after the planes have recovered (R7-R1 D1).
     */
    fun acknowledgeLivePlanes() {
        for (plane in Plane.entries) {
            val link = links[plane] ?: continue
            if (runCatching { link.isAlive() }.getOrDefault(false)) {
                monitors.remove(plane)?.cancel()
                lastErrors.remove(plane)
                setState(plane, PlaneLinkState.CONNECTED)
            }
        }
    }

    private fun startWatch(link: PlaneLink, retryConnect: Boolean) {
        val job = scope.launch(ioDispatcher) { watch(link, retryConnect) }
        monitors.put(link.plane, job)?.cancel()
    }

    private suspend fun watch(link: PlaneLink, retryConnect: Boolean) {
        val plane = link.plane
        val deadline = System.currentTimeMillis() + reconnectWindowMs
        var backoff = initialBackoffMs
        while (System.currentTimeMillis() < deadline) {
            if (links[plane] !== link) return
            if (link.isConnected()) {
                setState(plane, PlaneLinkState.CONNECTED)
                return
            }
            if (link.selfReconnecting && !retryConnect) {
                delay(pollMs)
            } else {
                val restored = runCatching { link.connect() }.getOrDefault(false) && link.isConnected()
                if (restored) {
                    setState(plane, PlaneLinkState.CONNECTED)
                    return
                }
                delay(backoff)
                backoff = minOf(maxBackoffMs, backoff * 2)
            }
        }
        if (links[plane] !== link) return
        setState(plane, PlaneLinkState.DISCONNECTED)
        while (links[plane] === link) {
            delay(slowPollMs)
            if (link.isConnected()) {
                setState(plane, PlaneLinkState.CONNECTED)
                return
            }
        }
    }

    private fun setState(plane: Plane, state: PlaneLinkState) {
        mutableStates.update { it + (plane to state) }
    }
}
