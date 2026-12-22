/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import com.vevak.app.VeVakApplication
import com.vevak.app.data.VeVakSettingsRepository
import com.vevak.app.security.IncomingRequestMode
import com.vevak.app.sms.SmsRequestHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

class VeVakPushReceiver : PushService() {
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val store = PushStore(this)
        if (!store.enabled) return
        val publicKey = endpoint.pubKeySet?.pubKey ?: return
        val auth = endpoint.pubKeySet?.auth ?: return
        val address = runCatching {
            PushAddress(endpoint.url, publicKey, auth, WebPushCrypto.b64enc(IdentityKeyStore.idPub()))
        }.getOrNull() ?: return
        store.setOwn(PushAddress.decode(address.encode()))
    }

    override fun onMessage(message: PushMessage, instance: String) {
        if (!message.decrypted || message.content.size > 4096 || !PushStore(this).enabled) return
        val app = applicationContext as VeVakApplication
        app.applicationScope.launch(Dispatchers.IO) {
            runCatching { process(app, message.content) }
        }
    }

    private suspend fun process(app: VeVakApplication, bytes: ByteArray) {
        val store = PushStore(app)
        val repository = VeVakSettingsRepository(app)
        val settings = repository.current()
        if (!store.enabled || !settings.completedOnboarding || store.ownAddress() == null) return

        val contacts = settings.activeTrustedContacts().mapNotNull { contact ->
            if (store.channel(contact) == ShareChannel.SMS) null else store.peer(contact)?.let { contact to it }
        }
        val opened = P2pEnvelope.open(bytes) { identity ->
            contacts.count { it.second.identity == WebPushCrypto.b64enc(identity) } == 1
        } ?: return
        val sender = WebPushCrypto.b64enc(opened.senderIdPub)
        val (contact, peer) = contacts.singleOrNull { it.second.identity == sender } ?: return
        val now = System.currentTimeMillis()
        val payload = PushPayload.decode(opened.payload, WebPushCrypto.b64enc(IdentityKeyStore.idPub()), now) ?: return
        if (!store.claim(sender, payload.id, now)) return

        suspend fun stillAllowed(): Boolean {
            val latest = repository.current().contactById(contact.id) ?: return false
            return latest.hasActiveAuthorization() && store.channel(latest) != ShareChannel.SMS && store.peer(latest) == peer
        }

        when (payload.type) {
            PushType.REQUEST -> {
                // Legacy protection has no contact identity; conservatively use fallback, never real location.
                val mode = if (settings.usesLegacyProtectionPhrase() ||
                    (settings.usesContactTargetedProtection() && settings.protectedContactId == contact.id))
                    IncomingRequestMode.Duress else IncomingRequestMode.Normal
                if (!stillAllowed()) return
                SmsRequestHandler(app).sendReply(contact, settings, mode, now) { body ->
                    if (!stillAllowed()) false else {
                        // Fail closed on a concurrent change of protection settings during acquisition.
                        val latest = repository.current()
                        if (latest.duressEnabled != settings.duressEnabled ||
                            latest.protectedContactId != settings.protectedContactId ||
                            latest.duressPhrase != settings.duressPhrase ||
                            latest.fallbackLatitude != settings.fallbackLatitude ||
                            latest.fallbackLongitude != settings.fallbackLongitude ||
                            latest.fallbackAccuracyMeters != settings.fallbackAccuracyMeters) false
                        else {
                            val response = PushPayload(PushType.POSITION, peer.identity, body = body.take(1000), replyTo = payload.id)
                            PushInbox.track(response.id, peer.identity)
                            PushTransport.send(app, peer, response) == PushSendResult.ACCEPTED
                        }
                    }
                }
            }
            PushType.POSITION -> {
                if (!stillAllowed()) return
                // One latest result in memory; no notification containing sensitive information.
                PushInbox.latest.value = PushInbox.Item(contact.id, sender, payload.body)
                PushTransport.send(app, peer, PushPayload(PushType.ACK, peer.identity, replyTo = payload.id))
            }
            PushType.ACK -> if (stillAllowed() && PushInbox.confirm(payload.replyTo, sender)) {
                PushInbox.receipt.value = PushInbox.Item(contact.id, sender, "Réception confirmée cryptographiquement par l’application du contact (pas une preuve de lecture).")
            }
        }
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) { PushStore(this).setOwn(null) }
    override fun onUnregistered(instance: String) { PushStore(this).setOwn(null) }
}
