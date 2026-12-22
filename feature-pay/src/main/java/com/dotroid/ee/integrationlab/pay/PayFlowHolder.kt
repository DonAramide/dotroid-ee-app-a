package com.dotroid.ee.integrationlab.pay

import android.app.Application
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.ipc.GatewayPaymentPort
import com.dotroid.ee.integrationlab.ipc.PaymentFlow
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.FilePendingRequestStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Process-wide durable payment flow; the in-progress requestId lives in noBackupFilesDir. */
object PayFlowHolder {
    private const val STORE_FILE = "pay_pending_request.properties"
    private val mutex = Mutex()
    @Volatile private var flow: PaymentFlow? = null

    suspend fun obtain(app: Application): PaymentFlow = flow ?: mutex.withLock {
        flow ?: withContext(Dispatchers.IO) {
            val store = FilePendingRequestStore(File(app.noBackupFilesDir, STORE_FILE))
            val coordinator = DurableRequestCoordinator(store, newId = { UUID.randomUUID().toString() })
            PaymentFlow(coordinator, GatewayPaymentPort((app as GatewayHost).gateway))
        }.also { flow = it }
    }
}
