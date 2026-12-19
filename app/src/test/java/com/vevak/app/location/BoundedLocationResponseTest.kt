package com.vevak.app.location

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class BoundedLocationResponseTest {
    @Test fun acceptsUtf8() {
        val body = "{\"label\":\"é\"}"
        assertEquals(body, readBoundedLocationResponse(ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))))
    }

    @Test fun acceptsExactLimit() {
        assertEquals(16384, readBoundedLocationResponse(ByteArrayInputStream(ByteArray(16384) { 32 })).length)
    }

    @Test(expected = IOException::class) fun rejectsOversizedResponse() {
        readBoundedLocationResponse(ByteArrayInputStream(ByteArray(16385)))
    }
}
