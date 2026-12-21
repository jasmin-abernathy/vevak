/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import android.content.Context
import com.vevak.app.model.TrustedContact
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Device-private configuration, excluded from Android and VeVak configuration backups.
 * Pairing is bound to the exact local grant; reauthorisation requires explicit re-pairing.
 */
internal class PushStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("vevak_push", Context.MODE_PRIVATE)
    val enabled: Boolean get() = prefs.getBoolean("enabled", false)
    fun setEnabled(enabled: Boolean) { prefs.edit().putBoolean("enabled", enabled).commit(); changed() }
    fun ownAddress(): PushAddress? = prefs.getString("own", null)?.let(PushAddress::decode)
    fun setOwn(address: PushAddress?) { prefs.edit().putString("own", address?.encode()).commit(); changed() }

    private fun key(contact: TrustedContact) = "peer:" + contact.id + ":" + hash(contact.phone)
    private fun config(contact: TrustedContact): JSONObject? =
        prefs.getString(key(contact), null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun channel(contact: TrustedContact): ShareChannel {
        if (!prefs.contains(key(contact))) return ShareChannel.SMS
        // Damaged persisted channel settings must not cause a plaintext downgrade.
        return config(contact)?.optString("mode")?.let {
            runCatching { ShareChannel.valueOf(it) }.getOrNull()
        } ?: ShareChannel.SECURE
    }

    fun peer(contact: TrustedContact): PushAddress? {
        if (!enabled || ownAddress() == null || !contact.hasActiveAuthorization()) return null
        val config = config(contact) ?: return null
        if (config.optLong("grant") != contact.authorizationGrantedAtEpochMs) return null
        return PushAddress.decode(config.optString("address"))
    }

    fun pair(contact: TrustedContact, address: PushAddress): Boolean = synchronized(lock) {
        if (!enabled || ownAddress() == null || !contact.hasActiveAuthorization() || address.identity == ownAddress()?.identity) return@synchronized false
        // Never allow one key to identify two different locally configured contacts.
        if (prefs.all.any { (key, raw) ->
            key.startsWith("peer:") && key != this.key(contact) && raw is String &&
                runCatching { PushAddress.decode(JSONObject(raw).optString("address"))?.identity == address.identity }.getOrDefault(false)
        }) return@synchronized false
        val config = JSONObject().put("mode", ShareChannel.SECURE.name)
            .put("grant", contact.authorizationGrantedAtEpochMs).put("address", address.encode())
        val ok = prefs.edit().putString(key(contact), config.toString()).commit()
        changed()
        ok
    }

    fun setChannel(contact: TrustedContact, mode: ShareChannel): Boolean = synchronized(lock) {
        if (mode != ShareChannel.SMS && peer(contact) == null) return@synchronized false
        val config = config(contact) ?: JSONObject()
        config.put("mode", mode.name)
        val ok = prefs.edit().putString(key(contact), config.toString()).commit()
        changed()
        ok
    }

    fun unpair(contact: TrustedContact) = synchronized(lock) {
        // Keep secure-only mode until owner explicitly selects SMS; never silently downgrade.
        val config = JSONObject().put("mode", channel(contact).name)
        prefs.edit().putString(key(contact), config.toString()).commit()
        changed()
    }

    /** Persist only bounded hashes, not messages. Fail closed if storage fails or is full. */
    fun claim(identity: String, id: String, now: Long): Boolean = synchronized(lock) {
        val replay = prefs.all.filterKeys { it.startsWith("seen:") }
        val editor = prefs.edit()
        val expired = replay.filterValues { it is Long && it <= now }
        expired.keys.forEach(editor::remove)
        val name = "seen:" + hash("$identity:$id")
        if (replay.containsKey(name) && !expired.containsKey(name)) return@synchronized false
        if (replay.size - expired.size >= 256) return@synchronized false
        editor.putLong(name, now + 2 * PushPayload.MAX_AGE_MS).commit()
    }

    fun forget(contact: TrustedContact) = synchronized(lock) {
        prefs.edit().remove(key(contact)).commit()
        changed()
    }
    fun clear() { synchronized(lock) { prefs.edit().clear().commit(); changed() }; PushInbox.clear() }
    private fun changed() { changes.value = changes.value + 1 }
    companion object {
        private val lock = Any()
        val changes = MutableStateFlow(0)
        private fun hash(value: String) = WebPushCrypto.b64enc(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))
    }
}
