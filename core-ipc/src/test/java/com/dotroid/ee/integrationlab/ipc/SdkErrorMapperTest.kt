package com.dotroid.ee.integrationlab.ipc

import android.os.DeadObjectException
import android.os.RemoteException
import com.dotroid.ee.integrationlab.model.GatewayError
import com.dotroid.ee.integrationlab.model.Plane
import com.dotroid.ee.integrationlab.model.SubmitDisposition
import com.dotroid.ee.payment.client.PaymentBindTimeoutException
import com.dotroid.ee.payment.client.PaymentClientException
import com.dotroid.ee.payment.client.PaymentNotConnectedException
import com.dotroid.ee.payment.client.PaymentProtocolException
import com.dotroid.ee.payment.client.PaymentRemoteException
import com.dotroid.ee.payment.client.PaymentServiceIdentityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SdkErrorMapperTest {
    @Test
    fun sdkExceptionsMapToDistinctTypedErrors() {
        val notConnected = SdkErrorMapper.map(Plane.CONFIGURATION, PaymentNotConnectedException())
        assertTrue(notConnected is GatewayError.PlaneNotConnected)
        assertEquals(Plane.CONFIGURATION, (notConnected as GatewayError.PlaneNotConnected).plane)

        assertTrue(SdkErrorMapper.map(Plane.PAYMENT, PaymentBindTimeoutException()) is GatewayError.BindTimeout)
        assertTrue(SdkErrorMapper.map(Plane.PAYMENT, PaymentServiceIdentityException()) is GatewayError.ServiceIdentityMismatch)
        assertTrue(SdkErrorMapper.map(Plane.PAYMENT, PaymentProtocolException("UNSUPPORTED_PROTOCOL")) is GatewayError.ProtocolMismatch)
        assertTrue(SdkErrorMapper.map(Plane.PAYMENT, PaymentRemoteException("remote")) is GatewayError.RemoteFailure)
        assertTrue(SdkErrorMapper.map(Plane.PAYMENT, PaymentClientException("x")) is GatewayError.RemoteFailure)
        assertTrue(SdkErrorMapper.map(Plane.ENTRY, IllegalStateException("x")) is GatewayError.RemoteFailure)

        val codes = listOf(
            SdkErrorMapper.map(Plane.PAYMENT, PaymentNotConnectedException()),
            SdkErrorMapper.map(Plane.PAYMENT, PaymentBindTimeoutException()),
            SdkErrorMapper.map(Plane.PAYMENT, PaymentServiceIdentityException()),
            SdkErrorMapper.map(Plane.PAYMENT, PaymentProtocolException("p")),
            SdkErrorMapper.map(Plane.PAYMENT, PaymentRemoteException("r")),
        ).map { it.code }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun typedErrorsPassThrough() {
        val original = GatewayError.InvalidArgument("requestId required")
        assertSame(original, SdkErrorMapper.map(Plane.PAYMENT, original))
    }

    @Test
    fun onlyNotConnectedProvesSubmitWasNeverSent() {
        val (disposition, error) = SdkErrorMapper.mapSubmitFailure("req-1", PaymentNotConnectedException())
        assertEquals(SubmitDisposition.NOT_SENT, disposition)
        assertTrue(error is GatewayError.PlaneNotConnected)
    }

    @Test
    fun binderFailureTimeoutAndLostResponseAreOutcomeUnknown() {
        val failures = listOf(
            PaymentClientException("remote_submit_failed", cause = RemoteException()),
            DeadObjectException(),
            RemoteException(),
            PaymentBindTimeoutException(),
            SecurityException("denied"),
            RuntimeException("lost"),
        )
        for (failure in failures) {
            val (disposition, error) = SdkErrorMapper.mapSubmitFailure("req-1", failure)
            assertEquals("$failure", SubmitDisposition.OUTCOME_UNKNOWN, disposition)
            assertTrue("$failure", error is GatewayError.OutcomeUnknown)
            assertEquals("req-1", (error as GatewayError.OutcomeUnknown).requestId)
        }
    }
}
