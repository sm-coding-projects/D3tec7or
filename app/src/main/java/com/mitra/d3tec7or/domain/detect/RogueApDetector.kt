package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ApObservation
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.SuspectDevice
import com.mitra.d3tec7or.domain.model.SuspectKind
import com.mitra.d3tec7or.domain.model.Transport
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detects Wi-Fi Pineapple / KARMA-style access points from their *broadcast
 * behavior* in the device's own scan results — purely passive.
 *
 * The reliable tell isn't a vendor OUI (those are routinely randomized);
 * it's behavioral: a single radio (one vendor OUI / a tight BSSID cluster)
 * advertising an unusually large pool of distinct SSIDs, frequently open.
 * A normal AP advertises one or a few SSIDs; an SSID pool is how a rogue AP
 * impersonates many networks at once to lure clients.
 *
 * This is distinct from [EvilTwinDetector], which flags one SSID coming from
 * several BSSIDs (cloning a single network).
 */
@Singleton
class RogueApDetector @Inject constructor() {

    fun detect(scan: List<ApObservation>): List<SuspectDevice> {
        val named = scan.filter { it.ssid.isNotBlank() && it.bssid.isNotBlank() }
        if (named.isEmpty()) return emptyList()

        return named.groupBy { it.oui }.mapNotNull { (oui, aps) ->
            val distinctSsids = aps.map { it.ssid }.toSet()
            if (distinctSsids.size < SSID_POOL_THRESHOLD) return@mapNotNull null

            val openCount = aps.filter { !it.security.isEncrypted }.map { it.ssid }.toSet().size
            val mostlyOpen = openCount * 2 >= distinctSsids.size
            val strongest = aps.maxByOrNull { it.rssi }?.rssi

            SuspectDevice(
                kind = SuspectKind.WIFI_ROGUE_AP,
                label = "Rogue access point",
                identifier = oui,
                transport = Transport.WIFI,
                rssi = strongest,
                // A live multi-SSID rogue AP is an active attack platform.
                // Escalate when the pool is large and mostly open.
                severity = if (mostlyOpen && distinctSsids.size >= SSID_POOL_DANGER) {
                    Severity.DANGER
                } else {
                    Severity.CAUTION
                },
                detail = "One radio (vendor prefix $oui) is broadcasting " +
                    "${distinctSsids.size} different network names" +
                    (if (openCount > 0) ", $openCount of them open" else "") +
                    ". Advertising a pool of SSIDs from a single access point is " +
                    "how tools like the Wi-Fi Pineapple impersonate many networks " +
                    "to capture connections.",
                recommendation = "Don't join any of these networks. If you're " +
                    "connected to one, disconnect and use mobile data or a VPN.",
                lastSeenMillis = aps.maxOf { it.timestampMillis }
            )
        }
    }

    companion object {
        const val SSID_POOL_THRESHOLD = 5
        const val SSID_POOL_DANGER = 8
    }
}
