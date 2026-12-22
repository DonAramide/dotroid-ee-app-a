package com.dotroid.ee.integrationlab.ipc

import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.payment.client.PaymentBindTimeoutException
import com.dotroid.ee.payment.client.PaymentClientException
import com.dotroid.ee.payment.client.PaymentNotConnectedException
import com.dotroid.ee.payment.client.PaymentProtocolException
import com.dotroid.ee.payment.client.PaymentRemoteException
import com.dotroid.ee.payment.client.PaymentServiceIdentityException

/** Maps SDK / Binder failures to [GatewayError]. Only class names and SDK codes are carried over. */
object SdkErrorMapper {
    fun map(plane: Plane, error: Throwable): GatewayError = when (error) {
        is GatewayError -> error
        is PaymentNotConnectedException -> GatewayError.PlaneNotConnected(plane)
        is PaymentBindTimeoutException -> GatewayError.BindTimeout(plane)
        is PaymentServiceIdentityException ->
            GatewayError.ServiceIdentityMismatch(plane, error.message ?: "SERVICE_IDENTITY_MISMATCH")
        is PaymentProtocolException -> GatewayError.ProtocolMismatch(plane, error.message ?: "UNSUPPORTED_PROTOCOL")
        is PaymentRemoteException -> GatewayError.RemoteFailure(plane, "remote error ${error.errorCode ?: "?"}", error)
        is PaymentClientException -> GatewayError.RemoteFailure(plane, error.message ?: "PaymentClientException", error)
        else -> GatewayError.RemoteFailure(plane, error.javaClass.simpleName, error)
    }

    /**
     * A failure raised by the submit call itself. Only "not connected" is proof that the Binder
     * transaction was never issued; everything else may have reached App B.
     */
    fun mapSubmitFailure(requestId: String, error: Throwable): Pair<SubmitDisposition, GatewayError> = when (error) {
        is PaymentNotConnectedException, is GatewayError.PlaneNotConnected ->
            SubmitDisposition.NOT_SENT to GatewayError.PlaneNotConnected(Plane.PAYMENT)
        else -> SubmitDisposition.OUTCOME_UNKNOWN to GatewayError.OutcomeUnknown(
            requestId = requestId,
            detail = map(Plane.PAYMENT, error).let { mapped ->
                if (mapped is GatewayError.RemoteFailure) mapped.detail else mapped.code
            },
            cause = error,
        )
    }
}
