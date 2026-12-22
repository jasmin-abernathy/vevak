/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import android.content.Context
import android.net.ConnectivityManager
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PushSendResult { ACCEPTED, NOT_SENT, UNKNOWN }

internal object PushTransport {
    suspend fun send(context: Context, address: PushAddress, payload: PushPayload): PushSendResult =
        withContext(Dispatchers.IO) {
            if (!PushStore(context).enabled || !PushAddress.validEndpoint(address.endpoint)) return@withContext PushSendResult.NOT_SENT
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            if (connectivity?.activeNetwork == null) return@withContext PushSendResult.NOT_SENT
            val body = try {
                val signed = P2pEnvelope.seal(payload.encode(), IdentityKeyStore.idPub(), IdentityKeyStore::sign)
                WebPushCrypto.encrypt(signed, address.encryptionKey, address.auth)
            } catch (_: Exception) { return@withContext PushSendResult.NOT_SENT }
            var connection: HttpsURLConnection? = null
            try {
                connection = URL(address.endpoint).openConnection() as HttpsURLConnection
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = 4000
                connection.readTimeout = 4000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/octet-stream")
                connection.setRequestProperty("Content-Encoding", "aes128gcm")
                connection.setRequestProperty("TTL", "120")
                connection.setRequestProperty("Urgency", "high")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
                when (connection.responseCode) {
                    in 200..299 -> PushSendResult.ACCEPTED
                    400, 401, 403, 404, 410, 413 -> PushSendResult.NOT_SENT
                    else -> PushSendResult.UNKNOWN
                }
            } catch (_: Exception) {
                // A timeout may happen after a relay accepted the encrypted message. No downgrade.
                PushSendResult.UNKNOWN
            } finally { connection?.disconnect() }
        }
}
