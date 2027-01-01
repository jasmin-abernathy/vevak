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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Public reference data only; never records the user's observed cells or queries. */
internal class LocalCellIndex(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "opencellid.sqlite")
    fun installed() = file.isFile
    suspend fun remove() = withContext(Dispatchers.IO) { !file.exists() || file.delete() }

    suspend fun importDataset(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tmp = File.createTempFile("cells-", ".sqlite", context.noBackupFilesDir)
        try {
            var count = 0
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
            check(tmp.renameTo(file)) { "Cannot replace index" }
            count
        } finally { tmp.delete() }
    }

    fun lookup(key: CellKey): CellRecord? {
        if (!installed() || !key.valid()) return null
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
