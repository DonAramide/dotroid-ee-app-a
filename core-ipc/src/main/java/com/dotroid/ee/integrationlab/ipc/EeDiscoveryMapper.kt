package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.DiscoveryFailure
import com.dotroid.ee.integrationlab.model.EeDiscoveryOutcome
import com.dotroid.ee.integrationlab.model.EeUnresolvedTransaction
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.payment.PaymentErrorCodes
import com.dotroid.ee.payment.PaymentUnresolvedQueryResult
import com.dotroid.ee.payment.PaymentUnresolvedTransaction
import com.dotroid.ee.payment.client.PaymentProtocolException

/** Maps the SDK discovery answer to App A's model. Anything short of a complete, error-free answer is a failure. */
object EeDiscoveryMapper {
    fun map(result: PaymentUnresolvedQueryResult?, receivedAtMs: Long): EeDiscoveryOutcome {
        if (result == null) return EeDiscoveryOutcome.Failed(DiscoveryFailure.REMOTE_ERROR, "null_result")
        val items = result.transactions.map(::toModel)
        val error = result.error
        if (error != null) {
            val failure = when (error.code) {
                PaymentErrorCodes.UNAUTHORIZED_CALLER -> DiscoveryFailure.UNAUTHORIZED
                PaymentErrorCodes.ENTITLEMENT_DENIED -> DiscoveryFailure.ENTITLEMENT_DENIED
                PaymentErrorCodes.UNSUPPORTED_PROTOCOL -> DiscoveryFailure.PROTOCOL_UNSUPPORTED
                PaymentErrorCodes.INTERNAL_ERROR ->
                    if (error.category == "JOURNAL_UNAVAILABLE") DiscoveryFailure.JOURNAL_UNAVAILABLE else DiscoveryFailure.REMOTE_ERROR
                else -> DiscoveryFailure.REMOTE_ERROR
            }
            return EeDiscoveryOutcome.Failed(failure, "${error.category}:${error.message}", items)
        }
        if (!result.complete || result.totalUnresolved > items.size) {
            return EeDiscoveryOutcome.Failed(
                DiscoveryFailure.INCOMPLETE,
                "listed=${items.size} total=${result.totalUnresolved}",
                items,
            )
        }
        return EeDiscoveryOutcome.Complete(items, receivedAtMs, result.serviceInstanceId)
    }

    fun mapFailure(error: Throwable): EeDiscoveryOutcome.Failed = when {
        error is PaymentProtocolException || error.cause is PaymentProtocolException ->
            EeDiscoveryOutcome.Failed(DiscoveryFailure.PROTOCOL_UNSUPPORTED, error.message ?: "protocol")
        error is GatewayError.ProtocolMismatch ->
            EeDiscoveryOutcome.Failed(DiscoveryFailure.PROTOCOL_UNSUPPORTED, error.detail)
        error is GatewayError -> EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, error.code)
        else -> EeDiscoveryOutcome.Failed(DiscoveryFailure.EE_UNAVAILABLE, error.javaClass.simpleName)
    }

    private fun toModel(t: PaymentUnresolvedTransaction) = EeUnresolvedTransaction(
        requestId = t.requestId,
        transactionId = t.transactionId,
        status = t.status,
        submissionCertainty = t.submissionCertainty,
        reasonCodes = t.reasonCodes,
        transactionType = t.transactionType,
        amountMinor = t.amountMinor,
        currency = t.currency,
        merchantId = t.merchantId,
        terminalId = t.terminalId,
        contextBound = t.contextBound,
        createdEpochMs = t.createdAtEpochMs,
        updatedEpochMs = t.updatedAtEpochMs,
    )
}
