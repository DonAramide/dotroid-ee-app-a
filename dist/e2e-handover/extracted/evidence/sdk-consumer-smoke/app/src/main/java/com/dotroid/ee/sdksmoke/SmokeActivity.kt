package com.dotroid.ee.sdksmoke

import android.app.Activity
import android.os.Bundle
import com.dotroid.ee.ipc.EeIpcContract
import com.dotroid.ee.ipc.client.AndroidEeServiceConnector
import com.dotroid.ee.ipc.client.EeIpcClient
import com.dotroid.ee.payment.IPaymentCallback
import com.dotroid.ee.payment.IPaymentService
import com.dotroid.ee.payment.PaymentContract
import com.dotroid.ee.payment.PaymentEvent
import com.dotroid.ee.payment.PaymentTransactionRequest
import com.dotroid.ee.payment.client.ConfigurationClient
import com.dotroid.ee.payment.client.PaymentClient
import com.dotroid.ee.payment.client.defaultPayAction
import com.dotroid.ee.payment.client.defaultSettingsAction
import com.dotroid.ee.payment.client.defaultUpdatesAction

/**
 * Compile-time smoke: resolves public SDK classes, AIDL Stubs, Parcelables, clients.
 * Not a runtime Binder qualification.
 */
class SmokeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val payClient = PaymentClient(this)
        val cfgClient = ConfigurationClient(this)
        val entryClient = EeIpcClient(AndroidEeServiceConnector(this))
        val proto = PaymentContract.PROTOCOL_VERSION
        val entryProto = EeIpcContract.PROTOCOL_VERSION
        val stubClass = IPaymentService.Stub::class.java
        val cb: IPaymentCallback = object : IPaymentCallback.Stub() {
            override fun onPaymentEvent(event: PaymentEvent) = Unit
        }
        val req = PaymentTransactionRequest(
            requestId = "smoke-1",
            correlationId = "corr-1",
            transactionReference = "ref-1",
            transactionType = "PURCHASE",
            amountMinor = 100L,
            currency = "NGN",
            merchantId = "M1",
            terminalId = "T1",
        )
        // Touch helpers so R8/compiler cannot drop them
        check(defaultPayAction().isNotBlank())
        check(defaultSettingsAction().isNotBlank())
        check(defaultUpdatesAction().isNotBlank())
        check(stubClass.name.contains("IPaymentService"))
        check(proto == 1001)
        check(entryProto == 1)
        check(req.amountMinor == 100L)
        check(cb != null)
        check(payClient != null && cfgClient != null && entryClient != null)
        finish()
    }
}
