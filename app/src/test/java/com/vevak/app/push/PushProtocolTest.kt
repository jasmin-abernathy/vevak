package com.vevak.app.push

import org.junit.Assert.*
import org.junit.Test

class PushProtocolTest {
    @Test fun requestBoundToCorrectRecipientAndFreshness() {
        val now = 1_000_000L
        val request = PushPayload(PushType.REQUEST, "recipient", timestamp = now)
        assertEquals(request, PushPayload.decode(request.encode(), "recipient", now))
        assertNull(PushPayload.decode(request.encode(), "other-device", now))
        assertNull(PushPayload.decode(request.encode(), "recipient", now + PushPayload.MAX_AGE_MS + 1))
        assertNull(PushPayload.decode(request.encode(), "recipient", now - 16_000))
    }

    @Test fun rejectsBodyInRequestAndUncorrelatedAck() {
        assertNull(PushPayload.decode(PushPayload(PushType.REQUEST, "recipient", body = "unexpected").encode(), "recipient", System.currentTimeMillis()))
        assertNull(PushPayload.decode(PushPayload(PushType.ACK, "recipient").encode(), "recipient", System.currentTimeMillis()))
    }

    @Test fun pairingRefusesPlaintextAndCredentialUrls() {
        assertTrue(PushAddress.validEndpoint("https://example.org/push/abc"))
        assertFalse(PushAddress.validEndpoint("http://example.org/push"))
        assertFalse(PushAddress.validEndpoint("https://user:pass@example.org/push"))
        assertFalse(PushAddress.validEndpoint("https://example.org/push#fragment"))
    }
}
