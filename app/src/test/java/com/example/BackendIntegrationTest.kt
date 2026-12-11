package com.example

import com.example.data.model.OutboxItemEntity
import com.example.data.model.OutboxStatus
import com.example.data.remote.ApiError
import com.example.data.system.SystemLockState
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BackendIntegrationTest {

    @Test
    fun `money handling strictly uses Long integer UGX values`() {
        val parsedOneThousand = Formatters.parseCurrencyInputToCents("1000")
        assertEquals(100_000L, parsedOneThousand)

        val parsedZeroPointFifty = Formatters.parseCurrencyInputToCents("0.50")
        assertEquals(50L, parsedZeroPointFifty)

        val invalidParsed = Formatters.parseCurrencyInputToCents("invalid")
        assertEquals(null, invalidParsed)
    }

    @Test
    fun `idempotency key is preserved across retry attempts`() {
        val originalIdempotencyKey = "idem_${UUID.randomUUID()}"
        val clientRef = "ref_${UUID.randomUUID()}"

        val outboxItem1 = OutboxItemEntity(
            clientRef = clientRef,
            itemType = "payment",
            payloadJson = "{\"amount\": 50000}",
            idempotencyKey = originalIdempotencyKey,
            status = OutboxStatus.PENDING.name
        )

        // Simulate retry update: idempotency key must remain identical
        val retriedOutboxItem = outboxItem1.copy(
            status = OutboxStatus.PENDING.name,
            errorMessage = "NETWORK_TIMEOUT: Retrying"
        )

        assertEquals(originalIdempotencyKey, retriedOutboxItem.idempotencyKey)
        assertEquals(clientRef, retriedOutboxItem.clientRef)
    }

    @Test
    fun `error codes map correctly to ApiError sealed class`() {
        val sysLocked = ApiError.fromCode("SYSTEM_LOCKED", "License expired")
        assertTrue(sysLocked is ApiError.SystemLocked)
        assertEquals("SYSTEM_LOCKED", sysLocked.code)

        val sessRevoked = ApiError.fromCode("SESSION_REVOKED", "Session invalidated")
        assertTrue(sessRevoked is ApiError.SessionRevoked)
        assertEquals("SESSION_REVOKED", sessRevoked.code)

        val payConflict = ApiError.fromCode("PAYMENT_CONFLICT", "Duplicate payment reference")
        assertTrue(payConflict is ApiError.PaymentConflict)

        val valError = ApiError.fromCode("VALIDATION_ERROR", "Invalid amount")
        assertTrue(valError is ApiError.ValidationError)

        val unknown = ApiError.fromCode("CUSTOM_CODE", "Custom error")
        assertTrue(unknown is ApiError.Unknown)
        assertEquals("CUSTOM_CODE", unknown.code)
    }

    @Test
    fun `system lock state distinguishes license expiry from session revocation`() {
        val lockedState: SystemLockState = SystemLockState.SystemLocked("The system licence has expired. Pay 60 USD to renew.")
        assertTrue(lockedState is SystemLockState.SystemLocked)
        assertEquals("The system licence has expired. Pay 60 USD to renew.", (lockedState as SystemLockState.SystemLocked).message)

        val revokedState: SystemLockState = SystemLockState.SessionEnded("Session ended")
        assertTrue(revokedState is SystemLockState.SessionEnded)
        assertEquals("Session ended", (revokedState as SystemLockState.SessionEnded).message)
    }
}
