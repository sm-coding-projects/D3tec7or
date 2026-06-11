package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.BleObservation
import com.mitra.d3tec7or.domain.model.SuspectKind

/**
 * Broadcast signatures for known hacking gadgets, matched passively against
 * public BLE advertisements.
 *
 * IMPORTANT — honesty about reliability:
 * These match a device's *advertised* name / service UUIDs / company ID, which
 * are public and (for default configs) identifying. They are deliberately
 * conservative: an operator who renames their device or disables advertising
 * will not match. We only add a signature when its broadcast tell is
 * documented and stable, to keep false positives near zero. The table is
 * structured so new gadgets ("...and so on") can be added as their broadcast
 * identifiers are verified.
 */
data class BleSignature(
    val label: String,
    val kind: SuspectKind,
    /** Advertised local-name prefixes (case-insensitive). */
    val namePrefixes: List<String> = emptyList(),
    /** Advertised 128/16-bit service UUIDs (lowercase, exact). */
    val serviceUuids: List<String> = emptyList(),
    /** Bluetooth SIG company identifiers in manufacturer data. */
    val companyIds: List<Int> = emptyList(),
    val description: String
) {
    fun matches(obs: BleObservation): Boolean {
        val name = obs.name?.lowercase().orEmpty()
        val nameHit = namePrefixes.any { name.startsWith(it.lowercase()) }
        val uuidHit = serviceUuids.isNotEmpty() &&
            obs.serviceUuids.map { it.lowercase() }.any { it in serviceUuids }
        val companyHit = companyIds.isNotEmpty() && obs.companyIds.any { it in companyIds }
        return nameHit || uuidHit || companyHit
    }
}

object ToolSignatures {

    /**
     * Known BLE gadget signatures.
     *
     * Flipper Zero advertises over BLE with a local name that, by default,
     * begins with "Flipper " (e.g. "Flipper Ziqx"). That name prefix is the
     * documented, stable tell we match on. UUID/company-ID slots are left for
     * verified additions rather than guessed values.
     */
    val BLE_SIGNATURES: List<BleSignature> = listOf(
        BleSignature(
            label = "Flipper Zero",
            kind = SuspectKind.FLIPPER_ZERO,
            namePrefixes = listOf("flipper"),
            description = "A Flipper Zero is a portable multi-tool for pentesters " +
                "and hardware hackers (sub-GHz, NFC, RFID, IR, BadUSB). Its " +
                "presence isn't an attack by itself, but it's worth noting who's " +
                "carrying one nearby."
        )
        // Add further gadgets here as their broadcast identifiers are verified,
        // e.g. other BLE-advertising tools by name prefix / service UUID.
    )

    fun matchBle(obs: BleObservation): BleSignature? =
        BLE_SIGNATURES.firstOrNull { it.matches(obs) }
}
