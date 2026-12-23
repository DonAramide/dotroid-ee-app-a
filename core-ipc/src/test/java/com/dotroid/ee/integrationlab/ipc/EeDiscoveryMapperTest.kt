package com.dotroid.ee.integrationlab.ipc

import android.os.DeadObjectException
import com.dotroid.ee.integrationlab.model.DiscoveryFailure
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.payment.PaymentError
import com.dotroid.ee.payment.PaymentErrorCodes
import com.dotroid.ee.payment.PaymentUnresolvedQueryResult
import com.dotroid.ee.payment.PaymentUnresolvedTransaction
import com.dotroid.ee.payment.client.PaymentProtocolException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EeDiscoveryMapperTest {
    private fun item(requestId: String) = PaymentUnresolvedTransaction(
        requestId = requestId,
        transactionId = "tx-$requestId",
        status = "UNKNOWN_OUTCOME",
        submissionCertainty = "UNKNOWN",
        reconciliationState = "REQUIRED",
        cancellationState = "NONE",
        reasonCodes = listOf("UNKNOWN_OUTCOME"),
        transactionType = "PURCHASE",
        amountMinor = 500L,
        currency = "NGN",
        merchantId = "M1",
        terminalId = "T1",
        contextBound = true,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
    )

    private fun result(vararg items: PaymentUnresolvedTransaction, total: Int = items.size, complete: Boolean = true, error: PaymentError? = null) =
        PaymentUnresolvedQueryResult(
            transactions = items.toList(),
            totalUnresolved = total,
            complete = complete,
            queriedAtEpochMs = 9L,
            serviceInstanceId = "svc-1",
            error = error,
        )

    @Test
    fun completeAnswerMapsEveryItem() {
        val outcome = EeDiscoveryMapper.map(result(item("a"), item("b")), 77L) as EeDiscoveryOutcome.Complete
        assertEquals(listOf("a", "b"), outcome.transactions.map { it.requestId })
        assertEquals(77L, outcome.discoveredAtMs)
        assertEquals("svc-1", outcome.serviceInstanceId)
        assertEquals("tx-a", outcome.transactions[0].transactionId)
    }

    @Test
    fun emptyCompleteAnswerIsTheOnlyClearAnswer() {
        assertTrue(EeDiscoveryMapper.map(result(), 1L) is EeDiscoveryOutcome.Complete)
        assertEquals(DiscoveryFailure.REMOTE_ERROR, (EeDiscoveryMapper.map(null, 1L) as EeDiscoveryOutcome.Failed).failure)
    }

    @Test
    fun truncatedAnswerIsIncompleteAndKeepsPartialList() {
        for (r in listOf(result(item("a"), total = 51, complete = false), result(item("a"), total = 2, complete = true))) {
            val failed = EeDiscoveryMapper.map(r, 1L) as EeDiscoveryOutcome.Failed
            assertEquals(DiscoveryFailure.INCOMPLETE, failed.failure)
            assertEquals(listOf("a"), failed.partial.map { it.requestId })
        }
    }

    @Test
    fun eeErrorsMapToFailClosedFailures() {
        val cases = mapOf(
            PaymentError(PaymentErrorCodes.UNAUTHORIZED_CALLER, "UNAUTHORIZED", "caller_not_matched") to DiscoveryFailure.UNAUTHORIZED,
            PaymentError(PaymentErrorCodes.ENTITLEMENT_DENIED, "ENTITLEMENT", "merchant") to DiscoveryFailure.ENTITLEMENT_DENIED,
            PaymentError(PaymentErrorCodes.UNSUPPORTED_PROTOCOL, "PROTOCOL", "old") to DiscoveryFailure.PROTOCOL_UNSUPPORTED,
            PaymentError(PaymentErrorCodes.INTERNAL_ERROR, "JOURNAL_UNAVAILABLE", "io") to DiscoveryFailure.JOURNAL_UNAVAILABLE,
            PaymentError(PaymentErrorCodes.INTERNAL_ERROR, "INTERNAL", "x") to DiscoveryFailure.REMOTE_ERROR,
            PaymentError(PaymentErrorCodes.RATE_LIMITED, "RATE", "x") to DiscoveryFailure.REMOTE_ERROR,
        )
        for ((error, expected) in cases) {
            val failed = EeDiscoveryMapper.map(result(error = error, complete = false), 1L) as EeDiscoveryOutcome.Failed
            assertEquals(error.toString(), expected, failed.failure)
        }
        // An error answer is never "complete", even with an empty list and complete=true.
        val withError = EeDiscoveryMapper.map(result(error = PaymentError(PaymentErrorCodes.INTERNAL_ERROR, "X", "y")), 1L)
        assertTrue(withError is EeDiscoveryOutcome.Failed)
    }

    @Test
    fun exceptionsMapToUnavailableOrUnsupported() {
        assertEquals(
            DiscoveryFailure.PROTOCOL_UNSUPPORTED,
            EeDiscoveryMapper.mapFailure(PaymentProtocolException("UNRESOLVED_DISCOVERY_UNSUPPORTED:negotiated=1001")).failure,
        )
        assertEquals(
            DiscoveryFailure.PROTOCOL_UNSUPPORTED,
            EeDiscoveryMapper.mapFailure(GatewayError.ProtocolMismatch(Plane.PAYMENT, "x")).failure,
        )
        for (e in listOf(GatewayError.PlaneNotConnected(Plane.PAYMENT), GatewayError.BindTimeout(Plane.PAYMENT), DeadObjectException(), RuntimeException("x"))) {
            assertEquals(e.toString(), DiscoveryFailure.EE_UNAVAILABLE, EeDiscoveryMapper.mapFailure(e).failure)
        }
    }
}
