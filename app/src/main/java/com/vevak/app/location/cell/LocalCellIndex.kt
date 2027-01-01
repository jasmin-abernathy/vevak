/*
 * Copyright (C) 2027 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.location.cell

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import java.security.MessageDigest
import java.security.DigestInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Public reference data only; never records the user's observed cells or queries. */
internal class LocalCellIndex(private val context: Context) {
    private val directory = context.noBackupFilesDir
    private val preferences = context.getSharedPreferences("cellular_index", Context.MODE_PRIVATE)
    private fun countryFile(mcc: Int) = File(directory, "opencellid-$mcc.sqlite")
    private val legacy = File(directory, "opencellid.sqlite")
    private val assetsByMcc: Map<Int, String> by lazy {
        runCatching {
            context.assets.list("cells").orEmpty().filter { BUNDLED_PATTERN.matches(it) }
                .groupBy { it.take(3).toInt() }.mapNotNull { (mcc, names) ->
                    names.singleOrNull()?.let { mcc to it }
                }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun bundledCountries() = assetsByMcc.keys.sorted()
    fun bundledFrance() = assetsByMcc.containsKey(208)
    fun enabled() = preferences.getBoolean("enabled", true)
    fun setEnabled(enabled: Boolean) { preferences.edit().putBoolean("enabled", enabled).apply() }
    fun importedCountries(): List<Int> = directory.listFiles().orEmpty().mapNotNull { file ->
        IMPORTED_PATTERN.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull()
    }.sorted()
    fun installed() = assetsByMcc.isNotEmpty() || importedCountries().isNotEmpty() || legacy.isFile

    suspend fun remove() = withContext(Dispatchers.IO) {
        val files = importedCountries().map(::countryFile) + legacy
        files.map { !it.exists() || it.delete() }.all { it }
    }

    suspend fun reset() {
        remove()
        setEnabled(true)
    }

    // The compressed, immutable asset is signed as part of the APK. Extract a verified copy once,
    // off the main thread. The SHA in its filename changes when the bundled snapshot is updated.
    suspend fun prepareBundledFrance() = withContext(Dispatchers.IO) { bundledFile(208) != null }

    private fun bundledFile(mcc: Int): File? = synchronized(BUNDLE_LOCK) {
        val name = assetsByMcc[mcc] ?: return@synchronized null
        val digestHex = BUNDLED_PATTERN.matchEntire(name)!!.groupValues[2]
        val destination = File(directory, "cells-bundled-$mcc-$digestHex.sqlite")
        if (destination.isFile) return@synchronized destination
        runCatching {
            val tmp = File.createTempFile("cells-bundle-", ".tmp", directory)
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                context.assets.open("cells/$name").use { asset ->
                    GZIPInputStream(asset).use { gzip ->
                        DigestInputStream(gzip, digest).use { input ->
                            tmp.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    check(total <= 150L * 1024 * 1024) { "Oversized bundled database" }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) } == digestHex)
                check(tmp.renameTo(destination))
                directory.listFiles().orEmpty().filter {
                    it != destination && it.name.startsWith("cells-bundled-$mcc-") && it.name.endsWith(".sqlite")
                }.forEach { it.delete() }
                destination
            } finally { tmp.delete() }
        }.getOrNull()
    }

    private companion object {
        val BUNDLE_LOCK = Any()
        val BUNDLED_PATTERN = Regex("([0-9]{3})-([a-f0-9]{64})[.]sqlite[.]gz")
        val IMPORTED_PATTERN = Regex("opencellid-([0-9]{3})[.]sqlite")
    }

    suspend fun importDataset(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tmp = File.createTempFile("cells-", ".sqlite", context.noBackupFilesDir)
        try {
            var count = 0
            var country: Int? = null
            SQLiteDatabase.openOrCreateDatabase(tmp, null).use { db ->
                db.execSQL("CREATE TABLE cells (radio TEXT, mcc INTEGER, mnc INTEGER, area INTEGER, cid INTEGER, lat REAL, lon REAL, radius INTEGER, samples INTEGER, updated INTEGER, PRIMARY KEY(radio,mcc,mnc,area,cid)) WITHOUT ROWID")
                db.beginTransaction()
                try {
                    val raw = context.contentResolver.openInputStream(uri) ?: error("No file")
                    PushbackInputStream(raw, 2).use { input ->
                        val a = input.read()
                        val b = input.read()
                        if (b >= 0) input.unread(b)
                        if (a >= 0) input.unread(a)
                        val decoded = if (a == 0x1f && b == 0x8b) GZIPInputStream(input) else input
                        decoded.bufferedReader().use { reader ->
                            db.compileStatement("INSERT OR REPLACE INTO cells VALUES (?,?,?,?,?,?,?,?,?,?)").use { stmt ->
                                var lines = 0
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val line = reader.readLine() ?: break
                                    if (++lines > 3_000_000) error("Use a smaller country export")
                                    val row = CellDataset.parse(line) ?: continue
                                    if (country == null) country = row.key.mcc
                                    check(country == row.key.mcc) { "Import one country at a time" }
                                    if (!row.usable(System.currentTimeMillis() / 1000)) continue
                                    stmt.bindString(1, row.key.radio)
                                    stmt.bindLong(2, row.key.mcc.toLong())
                                    stmt.bindLong(3, row.key.mnc.toLong())
                                    stmt.bindLong(4, row.key.area.toLong())
                                    stmt.bindLong(5, row.key.cid)
                                    stmt.bindDouble(6, row.latitude)
                                    stmt.bindDouble(7, row.longitude)
                                    stmt.bindLong(8, row.range.toLong())
                                    stmt.bindLong(9, row.samples.toLong())
                                    stmt.bindLong(10, row.updated)
                                    stmt.executeInsert()
                                    count++
                                }
                            }
                        }
                    }
                    check(count > 0) { "No usable cells" }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            }
            coroutineContext.ensureActive()
            check(tmp.renameTo(countryFile(checkNotNull(country)))) { "Cannot replace index" }
            count
        } finally { tmp.delete() }
    }

    fun lookup(key: CellKey): CellRecord? {
        if (!enabled() || !key.valid()) return null
        // An imported full country snapshot supersedes the bundled snapshot for that country.
        // Never mix old and new rows once the user has installed an update.
        val imported = countryFile(key.mcc)
        if (imported.isFile) return lookupIn(imported, key)
        val old = if (legacy.isFile) lookupIn(legacy, key) else null
        return old ?: bundledFile(key.mcc)?.let { lookupIn(it, key) }
    }

    private fun lookupIn(file: File, key: CellKey): CellRecord? {
        return runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT lat,lon,radius,samples,updated FROM cells WHERE radio=? AND mcc=? AND mnc=? AND area=? AND cid=?",
                    arrayOf(key.radio, key.mcc.toString(), key.mnc.toString(), key.area.toString(), key.cid.toString())).use { cursor ->
                    if (!cursor.moveToFirst()) null else CellRecord(key, cursor.getDouble(0), cursor.getDouble(1),
                        cursor.getInt(2), cursor.getInt(3), cursor.getLong(4))
                        .takeIf { it.usable(System.currentTimeMillis() / 1000) }
                }
            }
        }.getOrNull()
    }
}
