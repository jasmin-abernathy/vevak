/*
 * Copyright (C) 2027 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.location.cell

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telephony.*
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.vevak.app.location.LocationSource
import com.vevak.app.location.VeVakLocationSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class CellularLocationProvider(private val context: Context) {
    private val index = LocalCellIndex(context)
    @Suppress("MissingPermission", "DEPRECATION")
    suspend fun locate(): VeVakLocationSnapshot? = withContext(Dispatchers.IO) {
        if (!index.enabled() || !index.installed() || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return@withContext null
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return@withContext null
        val cells = runCatching { telephony.allCellInfo.orEmpty() }.getOrDefault(emptyList())
        val now = SystemClock.elapsedRealtime()
        val observations = cells.filter { it.isRegistered }.mapNotNull { cell ->
            val timestamp = if (Build.VERSION.SDK_INT >= 30) cell.timestampMillis else cell.timeStamp / 1_000_000
            if (timestamp <= 0 || timestamp > now || now - timestamp > 120_000) return@mapNotNull null
            val key = key(cell)?.takeIf { it.valid() } ?: return@mapNotNull null
            key to (now - timestamp)
        }.sortedBy { it.second }
        for ((key, age) in observations) {
            val row = index.lookup(key) ?: continue
            return@withContext VeVakLocationSnapshot(row.latitude, row.longitude,
                row.approximateRadius, LocationSource.CellularApproximation, age, false)
        }
        null
    }

    @Suppress("DEPRECATION")
    private fun key(cell: CellInfo): CellKey? {
        if (Build.VERSION.SDK_INT >= 29) modernKey(cell)?.let { return it }
        return when (cell) {
            is CellInfoGsm -> cell.cellIdentity.let {
                CellKey("GSM", if (Build.VERSION.SDK_INT >= 28) it.mccString?.toIntOrNull() ?: -1 else it.mcc,
                    if (Build.VERSION.SDK_INT >= 28) it.mncString?.toIntOrNull() ?: -1 else it.mnc, it.lac, it.cid.toLong())
            }
            is CellInfoWcdma -> cell.cellIdentity.let {
                CellKey("UMTS", if (Build.VERSION.SDK_INT >= 28) it.mccString?.toIntOrNull() ?: -1 else it.mcc,
                    if (Build.VERSION.SDK_INT >= 28) it.mncString?.toIntOrNull() ?: -1 else it.mnc, it.lac, it.cid.toLong())
            }
            is CellInfoLte -> cell.cellIdentity.let {
                CellKey("LTE", if (Build.VERSION.SDK_INT >= 28) it.mccString?.toIntOrNull() ?: -1 else it.mcc,
                    if (Build.VERSION.SDK_INT >= 28) it.mncString?.toIntOrNull() ?: -1 else it.mnc, it.tac, it.ci.toLong())
            }
            else -> null
        }
    }

    @RequiresApi(29)
    private fun modernKey(cell: CellInfo): CellKey? = when (cell) {
        is CellInfoNr -> (cell.cellIdentity as? CellIdentityNr)?.let {
            CellKey("NR", it.mccString?.toIntOrNull() ?: -1, it.mncString?.toIntOrNull() ?: -1, it.tac, it.nci)
        }
        is CellInfoTdscdma -> (cell.cellIdentity as? CellIdentityTdscdma)?.let {
            CellKey("UMTS", it.mccString?.toIntOrNull() ?: -1, it.mncString?.toIntOrNull() ?: -1, it.lac, it.cid.toLong())
        }
        else -> null
    }
}
