/*
 * Copyright (C) 2026 VeVak contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vevak.app.sms

import com.vevak.app.location.VeVakLocationSnapshot
import com.vevak.app.location.VeVakPositionResolution
import com.vevak.app.model.VeVakSettings

object SmsReplyFormatter {
    private const val VERY_COARSE_NETWORK_RADIUS_METERS = 10_000f

    fun format(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot?,
        batteryPercent: Int?
    ): String = formatWithBatteryLabel(
        settings,
        location,
        batteryPercent?.let { "Batterie : $it %" }
    )

    fun formatWithBatteryLabel(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot?,
        batteryLabel: String?
    ): String = buildString {
        append("VeVak")
        when {
            location == null -> append("\nPosition indisponible.")
            location.isApproximateNetworkEstimate() -> appendNetworkEstimate(settings, location)
            else -> appendRealLocation(settings, location, includeAddress = true)
        }
        appendBattery(settings.includeBattery, batteryLabel)
    }

    fun formatManualShare(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot,
        batteryPercent: Int?
    ): String = format(settings, location, batteryPercent)

    fun formatManualShareWithBatteryLabel(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot,
        batteryLabel: String?
    ): String = formatWithBatteryLabel(settings, location, batteryLabel)

    /** Manual sharing now uses the same canonical position resolution as normal and emergency SMS. */
    fun formatManualResolutionWithBatteryLabel(
        settings: VeVakSettings,
        resolution: VeVakPositionResolution,
        batteryLabel: String?
    ): String = buildString {
        append("VeVak")
        when (resolution) {
            is VeVakPositionResolution.KnownPlace -> {
                append('\n')
                append(trustedPlaceText(resolution.label))
            }
            is VeVakPositionResolution.Coordinates -> {
                val location = resolution.location
                if (location.isApproximateNetworkEstimate()) {
                    appendNetworkEstimate(settings, location)
                } else {
                    appendRealLocation(settings, location, includeAddress = true)
                }
            }
            VeVakPositionResolution.Unavailable -> append("\nPosition indisponible.")
        }
        appendBattery(settings.includeBattery, batteryLabel)
    }

    /**
     * Emergency keeps its explicit label but uses the same position-resolution result as the normal
     * authorised SMS path. Only presentation differs: real coordinates stay compact and omit
     * reverse-geocoder text; trusted places and opted-in network estimates remain honest about their
     * source instead of being discarded as "no position".
     */
    fun formatEmergencyResolutionWithBatteryLabel(
        settings: VeVakSettings,
        resolution: VeVakPositionResolution,
        batteryLabel: String?
    ): String = buildString {
        append("URGENCE VeVak")
        when (resolution) {
            is VeVakPositionResolution.KnownPlace -> {
                append('\n')
                append(trustedPlaceText(resolution.label))
            }
            is VeVakPositionResolution.Coordinates -> {
                val location = resolution.location
                if (location.isApproximateNetworkEstimate()) {
                    appendNetworkEstimate(settings, location)
                } else {
                    appendRealLocation(settings, location, includeAddress = false)
                }
            }
            VeVakPositionResolution.Unavailable ->
                append("\nAucune position connue n'est disponible sur le téléphone.")
        }
        appendBattery(settings.includeBattery, batteryLabel)
    }

    fun formatEmergencyShareWithBatteryLabel(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot,
        batteryLabel: String?
    ): String = formatEmergencyResolutionWithBatteryLabel(
        settings,
        VeVakPositionResolution.Coordinates(location),
        batteryLabel
    )

    fun formatEmergencyUnavailableWithBatteryLabel(
        settings: VeVakSettings,
        batteryLabel: String?
    ): String = formatEmergencyResolutionWithBatteryLabel(
        settings,
        VeVakPositionResolution.Unavailable,
        batteryLabel
    )

    fun formatTrustedPlace(label: String = "Maison"): String = trustedPlaceText(label)

    fun formatTrustedPlaceWithBattery(
        label: String,
        batteryLabel: String?,
        includeBattery: Boolean
    ): String = buildString {
        append(trustedPlaceText(label))
        appendBattery(includeBattery, batteryLabel)
    }

    fun formatManualTrustedPlace(label: String): String = trustedPlaceText(label)

    fun formatManualTrustedPlaceWithBattery(
        label: String,
        batteryLabel: String?,
        includeBattery: Boolean
    ): String = formatTrustedPlaceWithBattery(label, batteryLabel, includeBattery)

    private fun StringBuilder.appendRealLocation(
        settings: VeVakSettings,
        location: VeVakLocationSnapshot,
        includeAddress: Boolean
    ) {
        append("\nDernière position connue : ")
        append(location.ageLabel())
        append('\n')
        append(MapLinkBuilder.build(settings.mapProvider, location.latitude, location.longitude))
        if (includeAddress) appendAddress(location)
        if (settings.includeAccuracy) {
            append("\nRayon approximatif : ")
            append(location.accuracyLabel())
        }
    }

    private fun StringBuilder.appendAddress(location: VeVakLocationSnapshot) {
        location.address?.trim()?.takeIf { it.isNotBlank() }?.let {
            append("\nAdresse approx. : ")
            append(it)
        }
    }

    private fun StringBuilder.appendNetworkEstimate(settings: VeVakSettings, location: VeVakLocationSnapshot) {
        val accuracy = location.accuracyMeters
        append("\nDernière zone connue : ")
        append(location.ageLabel())
        if (location.source == com.vevak.app.location.LocationSource.CellularApproximation) {
            append("\nEstimation par antenne (pas GPS). OpenCellID https://opencellid.org · CC BY-SA 4.0 https://creativecommons.org/licenses/by-sa/4.0/")
        } else append("\nEstimation via le réseau — pas une position exacte.")
        if (settings.includeAccuracy) {
            if (accuracy != null && accuracy > VERY_COARSE_NETWORK_RADIUS_METERS) {
                append("\nPrécision faible : la zone peut s'étendre sur ")
                append(location.accuracyLabel())
                append(" autour du centre estimé.")
            } else {
                append("\nRayon approximatif : ")
                append(location.accuracyLabel())
            }
        }
        append("\nCarte de la zone : ")
        append(
            MapLinkBuilder.buildApproximateZone(
                settings.mapProvider,
                location.latitude,
                location.longitude,
                accuracy
            )
        )
    }

    private fun trustedPlaceText(label: String): String {
        val cleanLabel = label.trim().ifBlank { "Maison" }
        return if (cleanLabel.equals("Maison", ignoreCase = true)) {
            "Je suis chez moi"
        } else {
            "Je suis à : $cleanLabel"
        }
    }

    private fun StringBuilder.appendBattery(includeBattery: Boolean, batteryLabel: String?) {
        if (includeBattery && !batteryLabel.isNullOrBlank()) {
            append('\n')
            append(batteryLabel.trim())
        }
    }
}
