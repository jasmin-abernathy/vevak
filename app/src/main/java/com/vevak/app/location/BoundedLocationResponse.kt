/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.location

import java.io.InputStream
import java.io.IOException

/** A geolocation response is tiny; reject an unexpectedly large upstream body. */
internal fun readBoundedLocationResponse(input: InputStream): String {
    val limit = 16 * 1024
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(1024)
    while (true) {
        val count = input.read(buffer, 0, minOf(buffer.size, limit + 1 - output.size()))
        if (count == -1) return output.toString("UTF-8")
        output.write(buffer, 0, count)
        if (output.size() > limit) throw IOException("Oversized geolocation response")
    }
}
