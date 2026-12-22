/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.vevak.app.data.VeVakSettingsRepository
import com.vevak.app.model.TrustedContact
import com.vevak.app.sms.SmsReplySender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class ShareOutcome(val label: String) {
    PUSH_ACCEPTED("Message chiffré accepté par le relais ; réception non confirmée."),
    SMS_ACCEPTED("SMS remis à Android ; livraison non confirmée."),
    FAILED("Envoi non réalisé ; vérifiez le canal et les autorisations."),
    UNKNOWN("Résultat inconnu ; aucun repli SMS automatique.")
}

/** Only an explicitly configured fallback may downgrade a voluntary share, and only if the
 * encrypted transmission definitely wasn't accepted. No automatic retry after uncertain results. */
internal class ShareRouter(private val context: Context) {
    private val store = PushStore(context)
    fun canAttempt(contact: TrustedContact, subscriptionId: Int?): Boolean {
        val sms = subscriptionId != null && ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        return when (store.channel(contact)) {
            ShareChannel.SMS -> sms
            ShareChannel.SECURE -> store.peer(contact) != null
            ShareChannel.FALLBACK -> store.peer(contact) != null
        }
    }

    suspend fun send(contact: TrustedContact, body: String, subscriptionId: Int?): ShareOutcome =
        withContext(Dispatchers.IO) {
            val current = VeVakSettingsRepository(context).current().contactById(contact.id)
            if (current == null || current.phone != contact.phone ||
                current.authorizationGrantedAtEpochMs != contact.authorizationGrantedAtEpochMs) return@withContext ShareOutcome.FAILED
            val mode = store.channel(current)
            if (mode != ShareChannel.SMS) {
                val peer = store.peer(current)
                // Never send readable SMS as a side effect of a deactivated/expired pairing.
                if (peer == null) return@withContext ShareOutcome.FAILED
                val payload = PushPayload(PushType.POSITION, peer.identity, body = body.take(1000))
                PushInbox.track(payload.id, peer.identity)
                when (PushTransport.send(context, peer, payload)) {
                    PushSendResult.ACCEPTED -> return@withContext ShareOutcome.PUSH_ACCEPTED
                    PushSendResult.UNKNOWN -> return@withContext ShareOutcome.UNKNOWN
                    PushSendResult.NOT_SENT -> if (mode != ShareChannel.FALLBACK) return@withContext ShareOutcome.FAILED
                }
                // Owner must still have fallback enabled after the network attempt.
                val fresh = VeVakSettingsRepository(context).current().contactById(contact.id)
                if (fresh == null || fresh.phone != contact.phone || store.channel(fresh) != ShareChannel.FALLBACK ||
                    store.peer(fresh) != peer) return@withContext ShareOutcome.FAILED
            }
            if (subscriptionId == null || ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
                return@withContext ShareOutcome.FAILED
            if (runCatching { SmsReplySender(context).send(current.phone, body, subscriptionId) }.isSuccess)
                ShareOutcome.SMS_ACCEPTED else ShareOutcome.FAILED
        }
}
