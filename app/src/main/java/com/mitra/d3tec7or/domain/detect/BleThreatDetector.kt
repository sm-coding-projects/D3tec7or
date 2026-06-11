package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.BleObservation
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.SuspectDevice
import com.mitra.d3tec7or.domain.model.Transport
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Matches passively-received BLE advertisements against known gadget
 * signatures ([ToolSignatures]). Observation only — we never connect to,
 * pair with, or transmit toward any device.
 */
@Singleton
class BleThreatDetector @Inject constructor() {

    fun detect(observations: List<BleObservation>): List<SuspectDevice> =
        observations.mapNotNull { obs ->
            val sig = ToolSignatures.matchBle(obs) ?: return@mapNotNull null
            SuspectDevice(
                kind = sig.kind,
                label = sig.label,
                identifier = shortAddress(obs.address),
                transport = Transport.BLE,
                rssi = obs.rssi,
                // Presence of a tool nearby is informational/caution, not an
                // attack in progress.
                severity = Severity.CAUTION,
                detail = "${sig.description} Seen broadcasting over Bluetooth LE" +
                    (obs.name?.let { " as \"$it\"" } ?: "") +
                    " (${proximityHint(obs.rssi)}).",
                recommendation = "No action needed unless you also see Wi-Fi or " +
                    "TLS warnings — then treat the area as untrusted and avoid " +
                    "sensitive activity.",
                lastSeenMillis = obs.timestampMillis
            )
        }.distinctBy { it.identifier to it.kind }

    private fun shortAddress(address: String): String {
        // BLE addresses are typically randomized; show only the last octets so
        // the UI is useful without echoing a full identifier.
        val parts = address.split(":")
        return if (parts.size >= 2) "··:${parts.takeLast(2).joinToString(":")}" else address
    }

    private fun proximityHint(rssi: Int): String = when {
        rssi >= -55 -> "very close"
        rssi >= -70 -> "nearby"
        else -> "in range"
    }
}
