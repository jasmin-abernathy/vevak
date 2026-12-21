/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.vevak.app.data.VeVakSettingsRepository
import com.vevak.app.model.VeVakSettings
import com.vevak.app.ui.theme.VeVakTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.unifiedpush.android.connector.UnifiedPush

class SecureShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { VeVakTheme { SecureShareScreen() } }
    }

    @Composable
    private fun SecureShareScreen() {
        val store = remember { PushStore(this) }
        val repository = remember { VeVakSettingsRepository(this) }
        val settings by repository.settingsFlow.collectAsState(initial = VeVakSettings())
        val revision by PushStore.changes.collectAsState()
        val latest by PushInbox.latest.collectAsState()
        val receipt by PushInbox.receipt.collectAsState()
        val enabled = remember(revision) { store.enabled }
        val own = remember(revision) { store.ownAddress() }
        var distributors by remember { mutableStateOf(UnifiedPush.getDistributors(this)) }
        var selected by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var revealQr by remember { mutableStateOf(false) }
        var confirmPair by remember { mutableStateOf<PushAddress?>(null) }
        var pendingMode by remember { mutableStateOf<ShareChannel?>(null) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val contact = settings.contactById(selected)
        val peer = remember(revision, contact) { contact?.let(store::peer) }
        val mode = remember(revision, contact) { contact?.let(store::channel) ?: ShareChannel.SMS }
        val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                        require(opts.outWidth > 0 && opts.outHeight > 0)
                        var sample = 1
                        while (maxOf(opts.outWidth, opts.outHeight) / sample > 1600) sample *= 2
                        val bitmap = contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                        } ?: error("image")
                        try {
                            val pixels = IntArray(bitmap.width * bitmap.height)
                            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                            MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
                        } finally { bitmap.recycle() }
                    }.getOrNull()
                }
                if (decoded == null) message = "QR illisible." else code = decoded.take(2048)
            }
        }

        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Partage chiffré (bêta)", style = MaterialTheme.typography.headlineSmall)
            Text("Facultatif. Internet et un distributeur UnifiedPush sont nécessaires sur les deux appareils. Aucun compte VeVak. Le relais voit des métadonnées, pas le contenu chiffré.")
            if (!settings.completedOnboarding) Text("Terminez d’abord la configuration VeVak.")
            else {
                if (!enabled || own == null) {
                    Text("Choisissez un distributeur installé (par exemple ntfy).")
                    distributors.forEach { distributor ->
                        OutlinedButton(onClick = {
                            runCatching {
                                store.setEnabled(true)
                                UnifiedPush.saveDistributor(this@SecureShareActivity, distributor)
                                UnifiedPush.register(this@SecureShareActivity)
                            }.onFailure { message = "Échec de l’inscription." }
                        }, modifier = Modifier.fillMaxWidth()) { Text(distributor) }
                    }
                    OutlinedButton(onClick = { distributors = UnifiedPush.getDistributors(this@SecureShareActivity) }) { Text("Actualiser les distributeurs") }
                    if (enabled) Text("Inscription en attente. Vérifiez le distributeur et Internet.")
                } else {
                    Text("Canal enregistré.")
                    OutlinedButton(onClick = { revealQr = !revealQr }) { Text(if (revealQr) "Masquer mon QR" else "Afficher mon QR d’appairage") }
                    if (revealQr && own != null) {
                        val bitmap = remember(own) { runCatching { qrBitmap(own!!.encode()) }.getOrNull() }
                        bitmap?.let { Image(it.asImageBitmap(), "QR d’appairage confidentiel", Modifier.size(280.dp)) }
                        Text("Empreinte : " + MessageAuth.fingerprint(WebPushCrypto.b64dec(own!!.identity)))
                        Text("Montrez ce QR uniquement en personne au contact de confiance. Il contient un secret de réception. Ne le partagez pas publiquement.")
                    }
                }
                if (enabled) OutlinedButton(onClick = {
                    store.setEnabled(false); store.setOwn(null); PushInbox.clear()
                    runCatching { UnifiedPush.unregister(this@SecureShareActivity) }
                    revealQr = false
                    message = "Canal chiffré désactivé ; aucun basculement automatique vers les SMS."
                }) { Text("Désactiver UnifiedPush") }
                HorizontalDivider()
                Text("Contacts", style = MaterialTheme.typography.titleLarge)
                settings.trustedContacts().forEach { item ->
                    Row {
                        RadioButton(selected = selected == item.id, onClick = { selected = item.id; code = ""; confirmPair = null; pendingMode = null })
                        Text(item.displayLabel(), Modifier.padding(top = 12.dp))
                    }
                }
                if (contact != null) {
                    Text("Canal actuel : " + mode.label)
                    if (!contact.hasActiveAuthorization()) Text("Autorisation expirée ou révoquée. Réautorisez localement le contact.")
                    if (own != null && contact.hasActiveAuthorization()) {
                        OutlinedButton(onClick = { imagePicker.launch("image/*") }) { Text("Lire le QR du contact depuis une photo") }
                        OutlinedTextField(code, { code = it.take(2048) }, label = { Text("Code d’appairage (optionnel)") },
                            modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            confirmPair = PushAddress.decode(code.trim())
                            if (confirmPair == null) message = "Code d’appairage non valide."
                        }, enabled = code.isNotBlank()) { Text("Vérifier et appairer") }
                    }
                    ShareChannel.entries.forEach { option ->
                        Row {
                            RadioButton(selected = mode == option, enabled = option == ShareChannel.SMS || peer != null,
                                onClick = { pendingMode = option })
                            Text(option.label, Modifier.padding(top = 12.dp))
                        }
                    }
                    if (peer != null) {
                        OutlinedButton(onClick = { store.unpair(contact); message = "Appairage supprimé. Réception chiffrée bloquée." }) { Text("Supprimer l’appairage") }
                        Button(enabled = !busy && mode != ShareChannel.SMS, onClick = {
                            busy = true
                            scope.launch {
                                val current = repository.current().contactById(contact.id)
                                val currentPeer = current?.let(store::peer)
                                if (currentPeer != peer || current == null || store.channel(current) == ShareChannel.SMS) {
                                    message = "Appairage ou autorisation indisponible."
                                } else {
                                    val request = PushPayload(PushType.REQUEST, peer.identity)
                                    val result = PushTransport.send(this@SecureShareActivity, peer, request)
                                    message = when (result) {
                                        PushSendResult.ACCEPTED -> "Demande chiffrée remise au relais ; attente d’une réponse."
                                        PushSendResult.NOT_SENT -> "Demande non transmise."
                                        PushSendResult.UNKNOWN -> "Résultat inconnu. Aucun SMS automatique."
                                    }
                                }
                                busy = false
                            }
                        }) { Text("Demander une position unique") }
                    }
                }
                HorizontalDivider()
                Text("Dernier résultat reçu (mémoire vive uniquement)", style = MaterialTheme.typography.titleMedium)
                val entry = latest
                if (entry != null && settings.contactById(entry.contactId)?.let { store.peer(it)?.identity } == entry.identity) {
                    Text(settings.contactById(entry.contactId)?.displayLabel().orEmpty())
                    Text("Reçu : " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.timestamp)))
                    SelectionContainer { Text(entry.text) }
                    OutlinedButton(onClick = { PushInbox.clear() }) { Text("Effacer") }
                } else Text("Aucun résultat disponible.")
                receipt?.let { ack ->
                    if (settings.contactById(ack.contactId)?.let { store.peer(it)?.identity } == ack.identity) {
                        Text(settings.contactById(ack.contactId)?.displayLabel().orEmpty() + " : " + ack.text)
                    }
                }
            }
            if (message.isNotBlank()) Text(message)
            OutlinedButton(onClick = ::finish, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
        }
        val candidate = confirmPair
        if (candidate != null && contact != null) AlertDialog(
            onDismissRequest = { confirmPair = null },
            title = { Text("Confirmer l’identité du contact") },
            text = { Text("Associer " + contact.displayLabel() + " à la clé " +
                MessageAuth.fingerprint(WebPushCrypto.b64dec(candidate.identity)) +
                " ? Vérifiez cette empreinte sur son appareil. L’appairage sélectionne le canal chiffré uniquement, y compris pour le partage volontaire et l’urgence locale.") },
            confirmButton = { TextButton(onClick = {
                scope.launch {
                    val current = repository.current().contactById(contact.id)
                    message = if (current != null && current == contact && store.pair(current, candidate)) "Contact appairé. Scannez aussi votre QR sur son appareil."
                    else "Appairage refusé."
                    code = ""; confirmPair = null
                }
            }) { Text("Confirmer") } },
            dismissButton = { TextButton(onClick = { confirmPair = null }) { Text("Annuler") } }
        )
        val targetMode = pendingMode
        if (targetMode != null && contact != null) AlertDialog(
            onDismissRequest = { pendingMode = null },
            title = { Text("Modifier le canal") },
            text = { Text(if (targetMode == ShareChannel.SECURE) "Aucun SMS pour ce contact. Vérifiez le canal chiffré."
                else "Les SMS ne sont pas chiffrés de bout en bout. Autorisez explicitement leur utilisation pour ce contact.") },
            confirmButton = { TextButton(onClick = {
                scope.launch {
                    val current = repository.current().contactById(contact.id)
                    message = if (current != null && current == contact && store.setChannel(current, targetMode)) "Canal enregistré." else "Changement refusé."
                    pendingMode = null
                }
            }) { Text("Confirmer") } },
            dismissButton = { TextButton(onClick = { pendingMode = null }) { Text("Annuler") } }
        )
    }

    private fun qrBitmap(code: String): Bitmap {
        val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 640, 640)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    }
}
