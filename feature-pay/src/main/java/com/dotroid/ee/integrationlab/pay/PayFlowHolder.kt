package com.dotroid.ee.integrationlab.pay

import android.app.Application
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.ipc.GatewayPaymentPort
import com.dotroid.ee.integrationlab.ipc.PaymentFlow
import com.dotroid.ee.integrationlab.model.DurableRequestCoordinator
import com.dotroid.ee.integrationlab.model.FilePendingRequestStore
import com.dotroid.ee.integrationlab.model.FileReleasedObligationStore
import com.dotroid.ee.integrationlab.model.UnresolvedObligationLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Process-wide durable payment flow; the in-progress requestId and operator releases live in
 * noBackupFilesDir. The ledger starts undiscovered on every cold start, so payments stay blocked
 * until the EE has answered which of this app's transactions are unresolved.
 */
object PayFlowHolder {
    private const val STORE_FILE = "pay_pending_request.properties"
    private const val RELEASES_FILE = "pay_released_obligations.properties"
    private val mutex = Mutex()
    @Volatile private var flow: PaymentFlow? = null

    suspend fun obtain(app: Application): PaymentFlow = flow ?: mutex.withLock {
        flow ?: withContext(Dispatchers.IO) {
            val store = FilePendingRequestStore(File(app.noBackupFilesDir, STORE_FILE))
            val coordinator = DurableRequestCoordinator(store, newId = { UUID.randomUUID().toString() })
            val ledger = UnresolvedObligationLedger(FileReleasedObligationStore(File(app.noBackupFilesDir, RELEASES_FILE)))
            PaymentFlow(coordinator, GatewayPaymentPort((app as GatewayHost).gateway), ledger = ledger)
        }.also { flow = it }
    }
}
