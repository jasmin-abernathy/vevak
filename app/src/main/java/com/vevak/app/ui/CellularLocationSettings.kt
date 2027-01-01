/*
 * Copyright (C) 2027 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.vevak.app.location.VeVakLocationSnapshot
import com.vevak.app.location.cell.CellularLocationProvider
import com.vevak.app.location.cell.LocalCellIndex
import com.vevak.app.model.MapProvider
import com.vevak.app.sms.MapLinkBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CellularLocationSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val index = remember { LocalCellIndex(context.applicationContext) }
    var installed by remember { mutableStateOf(index.installed()) }
    var enabled by remember { mutableStateOf(index.enabled()) }
    var countries by remember { mutableStateOf(index.importedCountries()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<VeVakLocationSnapshot?>(null) }
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { message = "Aucun navigateur ou application de carte disponible." }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            result = null
            scope.launch {
                try {
                    val count = index.importDataset(uri)
                    installed = index.installed()
                    countries = index.importedCountries()
                    message = "Base importée : $count lignes exploitables."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = "Import impossible : choisissez un export pays OpenCellID CSV ou CSV.GZ récent. L'ancienne base est conservée."
                } finally { busy = false }
            }
        }
    }
    Text("Localisation par antenne (hors ligne)")
    Text(if (index.bundledFrance()) "France (MCC 208) incluse dans l’application. Aucun téléchargement initial nécessaire."
        else "Cette compilation ne contient pas encore la base France. Un import local est nécessaire.")
    if (index.bundledCountries().isNotEmpty()) Text("Bases embarquées : " + index.bundledCountries().joinToString { mcc ->
        when (mcc) {
            208 -> "France (208)"
            234, 235 -> "Royaume-Uni ($mcc)"
            in 310..316 -> "États-Unis ($mcc)"
            else -> "MCC $mcc"
        }
    })
    if (countries.isNotEmpty()) Text("Bases importées ou actualisées : MCC " + countries.joinToString())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = enabled, enabled = !busy, onCheckedChange = {
            index.setEnabled(it)
            enabled = it
            result = null
        })
        Text("Utiliser les antennes comme repli hors ligne")
    }
    Text("Ajoutez ou actualisez un pays avec son export complet OpenCellID CSV/GZ. Les autres pays sont conservés. Aucun identifiant radio n’est envoyé.")
    OutlinedButton(onClick = { open("https://opencellid.org/downloads") }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
        Text("Télécharger une base OpenCellID")
    }
    Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
        Text(if (busy) "Traitement en cours…" else if (installed) "Actualiser la base CSV / GZ" else "Importer la base CSV / GZ")
    }
    Text(if (installed && enabled) "Base locale disponible · repli actif" else "Repli cellulaire inactif")
    if (installed) {
        OutlinedButton(onClick = {
            busy = true
            result = null
            scope.launch {
                try {
                    result = CellularLocationProvider(context.applicationContext).locate()
                    message = if (result == null) "Aucune cellule active récente et connue. Vérifiez la permission de localisation et la couverture de la base." else null
                } finally { busy = false }
            }
        }, enabled = !busy && enabled, modifier = Modifier.fillMaxWidth()) { Text("Localiser l'antenne active") }
        result?.let { cell ->
            Text("Position estimée de l'antenne, pas du téléphone. Rayon indicatif : ${cell.accuracyLabel()} · observation ${cell.ageLabel()}.")
            OutlinedButton(onClick = {
                open(MapLinkBuilder.build(MapProvider.OpenStreetMap, cell.latitude, cell.longitude))
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Afficher l'antenne sur OpenStreetMap")
            }
            Text("L'ouverture de la carte transmet ses coordonnées au service cartographique ; la recherche elle-même est hors ligne.")
        }
        OutlinedButton(onClick = {
            busy = true
            scope.launch {
                try {
                    if (index.remove()) {
                        installed = index.installed()
                        countries = index.importedCountries()
                        result = null
                        message = "Bases importées supprimées. Les bases intégrées restent disponibles."
                    } else message = "Suppression impossible."
                } finally { busy = false }
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Supprimer les bases importées") }
    }
    message?.let { Text(it) }
    Text("Données OpenCellID · CC BY-SA 4.0. Lignes filtrées selon la qualité, rayon indicatif ajusté.")
    OutlinedButton(onClick = { open("https://opencellid.org") }, modifier = Modifier.fillMaxWidth()) { Text("Source : OpenCellID") }
    OutlinedButton(onClick = { open("https://creativecommons.org/licenses/by-sa/4.0/") }, modifier = Modifier.fillMaxWidth()) { Text("Licence CC BY-SA 4.0") }
}
