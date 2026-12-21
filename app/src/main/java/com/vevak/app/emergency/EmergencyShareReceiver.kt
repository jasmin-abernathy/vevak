/*
 * Copyright (C) 2026 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.emergency

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionManager
import com.vevak.app.data.EmergencyRecipientStore
import com.vevak.app.data.VeVakSettingsRepository
import com.vevak.app.location.VeVakPositionResolution
import com.vevak.app.location.VeVakPositionResolver
import com.vevak.app.sms.SmsReplyFormatter
import com.vevak.app.push.ShareRouter
import com.vevak.app.push.ShareOutcome
import com.vevak.app.system.BatteryReader
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async

/**
 * Explicit receiver used by the local emergency shortcut.
 *
 * There is no confirmation screen or grace timer: one validated tap requests dispatch now.
 * Automatic-request anti-tracking limits do not apply to this voluntary alert.
 */
class EmergencyShareReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_EMERGENCY_LOCATION) return
        val armId = intent.getStringExtra(EXTRA_ARM_ID) ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (!EmergencyShortcutArmController(appContext).consumeIfArmed(armId)) return@launch
                EmergencyFeedback(appContext).result(armId, "Urgence prise en charge. Préparation du message ; annulation terminée.")
                val result = sendEmergency(appContext)
                EmergencyFeedback(appContext).result(armId, result)
            } catch (cancelled: CancellationException) {
                EmergencyFeedback(appContext).result(armId, "Traitement interrompu. Résultat d’envoi inconnu.")
                throw cancelled
            } catch (_: Exception) {
                EmergencyFeedback(appContext).result(armId, "Impossible de terminer la demande. Livraison non confirmée.")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun sendEmergency(context: Context): String {
        val subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId().takeIf { it >= 0 }
        val settings = VeVakSettingsRepository(context).current()
        if (!settings.completedOnboarding) {
            return "Envoi non demandé : terminez l'assistant VeVak."
        }

        val recipients = EmergencyRecipientStore(context).recipients(settings)
        if (recipients.isEmpty()) {
            return "Envoi non demandé : aucun destinataire autorisé. Vérifiez Sécurité."
        }

        val router = ShareRouter(context)
        if (recipients.none { router.canAttempt(it, subscriptionId) }) {
            return "Aucun canal de livraison disponible. Vérifiez la SIM SMS ou les appairages chiffrés."
        }

        // Emergency uses the same canonical resolver as an authorised phrase-key request. This keeps
        // trusted-place, current Android position, optional network approximation and remembered
        // fallback semantics consistent instead of maintaining a second location policy.
        val resolution = try {
            VeVakPositionResolver(context).resolve(settings)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            VeVakPositionResolution.Unavailable
        }

        val batteryLabel = BatteryReader(context).label()
        val body = SmsReplyFormatter.formatEmergencyResolutionWithBatteryLabel(
            settings = settings,
            resolution = resolution,
            batteryLabel = batteryLabel
        )

        val outcomes = kotlinx.coroutines.coroutineScope {
            recipients.map { contact ->
                async { router.send(contact, body, subscriptionId) }
            }.map { it.await() }
        }
        val accepted = outcomes.count { it == ShareOutcome.SMS_ACCEPTED || it == ShareOutcome.PUSH_ACCEPTED }
        return "$accepted/" + recipients.size + " messages acceptés par Android ou le relais. Livraison non confirmée."

    }

    companion object {
        const val ACTION_SEND_EMERGENCY_LOCATION = "com.vevak.app.action.SEND_EMERGENCY_LOCATION"
        const val EXTRA_ARM_ID = "emergency_arm_id"
    }
}
