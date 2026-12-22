/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import java.net.URI
import java.util.UUID
import org.json.JSONObject

enum class ShareChannel(val label: String) {
    SMS("SMS uniquement"), SECURE("Chiffré uniquement"), FALLBACK("Chiffré avec secours SMS")
}

internal data class PushAddress(val endpoint: String, val encryptionKey: String, val auth: String, val identity: String) {
    fun encode(): String = "vevak1:" + WebPushCrypto.b64enc(
        JSONObject().put("e", endpoint).put("p", encryptionKey).put("a", auth).put("i", identity)
            .toString().toByteArray(Charsets.UTF_8)
    )
    companion object {
        fun decode(code: String): PushAddress? = runCatching {
            require(code.length <= 2048 && code.startsWith("vevak1:"))
            val json = JSONObject(String(WebPushCrypto.b64dec(code.removePrefix("vevak1:")), Charsets.UTF_8))
            val address = PushAddress(json.getString("e"), json.getString("p"), json.getString("a"), json.getString("i"))
            require(validEndpoint(address.endpoint))
            WebPushCrypto.loadPublic(WebPushCrypto.b64dec(address.encryptionKey))
            WebPushCrypto.loadPublic(WebPushCrypto.b64dec(address.identity))
            require(WebPushCrypto.b64dec(address.auth).size == 16)
            require(address.identity == WebPushCrypto.b64enc(WebPushCrypto.b64dec(address.identity)))
            address
        }.getOrNull()

        fun validEndpoint(url: String): Boolean = runCatching {
            val uri = URI(url)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
                uri.fragment == null && uri.rawPath.isNotEmpty() && url.length <= 1024
        }.getOrDefault(false)
    }
}

internal enum class PushType { REQUEST, POSITION, ACK }

internal data class PushPayload(
    val type: PushType, val recipient: String, val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(), val body: String = "", val replyTo: String = ""
) {
    fun encode(): ByteArray = JSONObject().put("protocol", "vevak-position-1")
        .put("type", type.name).put("to", recipient).put("id", id).put("ts", timestamp)
        .put("body", body).put("reply", replyTo).toString().toByteArray(Charsets.UTF_8)

    companion object {
        const val MAX_AGE_MS = 120_000L
        fun decode(bytes: ByteArray, recipient: String, now: Long): PushPayload? = runCatching {
            require(bytes.size <= 2600)
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            require(json.getString("protocol") == "vevak-position-1")
            val payload = PushPayload(PushType.valueOf(json.getString("type")), json.getString("to"),
                json.getString("id"), json.getLong("ts"), json.getString("body"), json.getString("reply"))
            require(payload.recipient == recipient)
            require(payload.timestamp in (now - MAX_AGE_MS)..(now + 15_000L))
            require(validId(payload.id))
            require(payload.body.length <= 1000)
            require(payload.replyTo.isEmpty() || validId(payload.replyTo))
            when (payload.type) {
                PushType.REQUEST -> require(payload.body.isEmpty() && payload.replyTo.isEmpty())
                PushType.ACK -> require(payload.body.isEmpty() && payload.replyTo.isNotEmpty())
                PushType.POSITION -> require(payload.body.isNotBlank())
            }
            payload
        }.getOrNull()
        private fun validId(id: String) = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
    }
}
