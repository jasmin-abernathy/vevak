/*
 * Copyright (C) 2027 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.location.cell

internal data class CellKey(val radio: String, val mcc: Int, val mnc: Int, val area: Int, val cid: Long) {
    fun valid() = radio in setOf("GSM", "UMTS", "LTE", "NR") &&
        mcc in 100..999 && mnc in 0..999 && area in 0..(if (radio == "NR" || radio == "LTE") 16_777_215 else 65_535) &&
        cid in 1L..(when (radio) { "NR" -> 68_719_476_735L; "GSM" -> 65_535L; else -> 268_435_455L })
}

internal data class CellRecord(
    val key: CellKey, val latitude: Double, val longitude: Double,
    val range: Int, val samples: Int, val updated: Long
) {
    fun usable(nowSeconds: Long) = samples >= 2 && range in 1..100_000 &&
        updated in (nowSeconds - 548L * 86400)..nowSeconds
    // A tower estimate is not the handset's actual distance or a guaranteed confidence radius.
    val approximateRadius: Float get() = range.coerceAtLeast(500).toFloat()
}

internal object CellDataset {
    fun parse(line: String): CellRecord? {
        val fields = line.split(',')
        if (fields.size != 14) return null
        val key = CellKey(fields[0].trim(), fields[1].toIntOrNull() ?: return null,
            fields[2].toIntOrNull() ?: return null, fields[3].toIntOrNull() ?: return null,
            fields[4].toLongOrNull() ?: return null)
        if (!key.valid()) return null
        val lon = fields[6].toDoubleOrNull() ?: return null
        val lat = fields[7].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || (lat == 0.0 && lon == 0.0)) return null
        return CellRecord(key, lat, lon, fields[8].toIntOrNull() ?: return null,
            fields[9].toIntOrNull() ?: return null, fields[12].toLongOrNull() ?: return null)
    }
}
