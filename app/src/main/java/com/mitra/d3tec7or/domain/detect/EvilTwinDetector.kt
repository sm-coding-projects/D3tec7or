package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ApObservation
import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the detector remembers about a network across scans, used to spot
 * changes (downgrade, RSSI jump, disconnect storms). Purely observational.
 */
data class ScanContext(
    /** Best security previously seen per SSID (e.g. from trusted profile or earlier scans). */
    val knownSecurityBySsid: Map<String, com.mitra.d3tec7or.domain.model.WifiSecurity> = emptyMap(),
    /** Last RSSI seen per BSSID. */
    val lastRssiByBssid: Map<String, Int> = emptyMap(),
    /** Unexpected disconnects from the current SSID within the recent window. */
    val recentDisconnectCount: Int = 0
) {
    companion object {
        val EMPTY = ScanContext()
    }
}

/**
 * Passive Evil-Twin heuristics over visible scan results. Observation only:
 * this class never transmits, never connects, never interferes with any AP.
 */
@Singleton
class EvilTwinDetector @Inject constructor() {

    fun analyze(
        scan: List<ApObservation>,
        connectedSsid: String?,
        context: ScanContext = ScanContext.EMPTY
    ): List<Finding> {
        val findings = mutableListOf<Finding>()
        val bySsid = scan.filter { it.ssid.isNotBlank() }.groupBy { it.ssid }

        findings += detectMixedVendorTwins(bySsid, connectedSsid)
        findings += detectEncryptionDowngrade(bySsid, context)
        findings += detectSuspiciousOui(bySsid, connectedSsid)
        findings += detectRssiAnomaly(scan, context)
        findings += detectDisconnectPattern(connectedSsid, context)

        return findings
    }

    /**
     * Same SSID broadcast by APs from different hardware vendors. Legit
     * multi-AP networks (mesh, enterprise) almost always share an OUI;
     * a rogue clone usually doesn't match the real AP's vendor.
     */
    private fun detectMixedVendorTwins(
        bySsid: Map<String, List<ApObservation>>,
        connectedSsid: String?
    ): List<Finding> = bySsid.mapNotNull { (ssid, aps) ->
        val ouis = aps.map { it.oui }.toSet()
        if (aps.size < 2 || ouis.size < 2) return@mapNotNull null
        val connected = ssid == connectedSsid
        Finding(
            type = FindingType.EVIL_TWIN_MIXED_VENDORS,
            severity = if (connected) Severity.DANGER else Severity.CAUTION,
            title = "Possible evil twin: \"$ssid\"",
            detail = "${aps.size} access points broadcast \"$ssid\" from " +
                "${ouis.size} different hardware vendors " +
                "(${aps.joinToString { it.bssid }}). Multi-AP networks " +
                "normally use matching vendor prefixes; a mismatched one can " +
                "be an impostor.",
            recommendation = if (connected) {
                "Disconnect, or avoid logins and enable a VPN until you can " +
                    "verify which access point is genuine."
            } else {
                "Avoid joining \"$ssid\" until you can verify the genuine " +
                    "access point."
            }
        )
    }

    /**
     * An SSID we know as secured is now visible as an open network — the
     * classic evil-twin lure (clone the name, drop the password).
     */
    private fun detectEncryptionDowngrade(
        bySsid: Map<String, List<ApObservation>>,
        context: ScanContext
    ): List<Finding> = bySsid.mapNotNull { (ssid, aps) ->
        val known = context.knownSecurityBySsid[ssid] ?: return@mapNotNull null
        if (!known.isEncrypted) return@mapNotNull null
        val openAps = aps.filter { !it.security.isEncrypted }
        if (openAps.isEmpty()) return@mapNotNull null
        Finding(
            type = FindingType.ENCRYPTION_DOWNGRADE,
            severity = Severity.DANGER,
            title = "Encryption downgrade: \"$ssid\"",
            detail = "\"$ssid\" is known to use $known, but " +
                "${openAps.joinToString { it.bssid }} now broadcasts it as an " +
                "OPEN network. Attackers clone a trusted name without its " +
                "password to lure devices onto their hardware.",
            recommendation = "Do not join the open \"$ssid\". If you are " +
                "connected to it, disconnect now."
        )
    }

    /**
     * Locally-administered BSSIDs duplicating an SSID that other,
     * vendor-addressed APs also broadcast — typical of software APs
     * (hotspot tools) impersonating real infrastructure.
     */
    private fun detectSuspiciousOui(
        bySsid: Map<String, List<ApObservation>>,
        connectedSsid: String?
    ): List<Finding> = bySsid.mapNotNull { (ssid, aps) ->
        if (aps.size < 2) return@mapNotNull null
        val local = aps.filter { it.isLocallyAdministeredMac }
        val global = aps.filter { !it.isLocallyAdministeredMac }
        if (local.isEmpty() || global.isEmpty()) return@mapNotNull null
        Finding(
            type = FindingType.SUSPICIOUS_OUI,
            severity = if (ssid == connectedSsid) Severity.CAUTION else Severity.CAUTION,
            title = "Software AP mimics \"$ssid\"",
            detail = "${local.joinToString { it.bssid }} uses a " +
                "locally-administered (non-vendor) MAC address while other " +
                "\"$ssid\" access points use vendor hardware addresses. " +
                "Software-spawned hotspots often look like this.",
            recommendation = "Prefer the network's known access points; avoid " +
                "sensitive logins on \"$ssid\" until verified."
        )
    }

    /**
     * A BSSID whose signal jumped sharply since the last scan can indicate
     * the address is now being transmitted by different, closer hardware.
     */
    private fun detectRssiAnomaly(
        scan: List<ApObservation>,
        context: ScanContext
    ): List<Finding> = scan.mapNotNull { ap ->
        val previous = context.lastRssiByBssid[ap.bssid] ?: return@mapNotNull null
        val jump = ap.rssi - previous
        if (jump < RSSI_JUMP_THRESHOLD_DB) return@mapNotNull null
        Finding(
            type = FindingType.RSSI_ANOMALY,
            severity = Severity.CAUTION,
            title = "Signal jump on ${ap.bssid}",
            detail = "Signal for \"${ap.ssid}\" (${ap.bssid}) jumped " +
                "${jump} dB since the previous scan (${previous} → ${ap.rssi} " +
                "dBm). A sudden jump can mean a different transmitter has " +
                "taken over this address nearby.",
            recommendation = "Treat \"${ap.ssid}\" with caution; avoid logins " +
                "until the signal change is explained."
        )
    }

    /**
     * Repeated unexpected disconnects from our own connection are consistent
     * with a deauthentication attack pushing clients toward a rogue AP. We
     * only observe our own link state — never other devices.
     */
    private fun detectDisconnectPattern(
        connectedSsid: String?,
        context: ScanContext
    ): List<Finding> {
        if (context.recentDisconnectCount < DISCONNECT_THRESHOLD) return emptyList()
        val ssid = connectedSsid ?: "this network"
        return listOf(
            Finding(
                type = FindingType.DISCONNECT_PATTERN,
                severity = Severity.CAUTION,
                title = "Repeated disconnects",
                detail = "Your device was dropped from $ssid " +
                    "${context.recentDisconnectCount} times in the last few " +
                    "minutes. Disconnect storms are how attackers push " +
                    "devices off a real network and onto a clone.",
                recommendation = "If drops continue, disable auto-reconnect " +
                    "for $ssid and use mobile data or a VPN."
            )
        )
    }

    companion object {
        const val RSSI_JUMP_THRESHOLD_DB = 25
        const val DISCONNECT_THRESHOLD = 3
    }
}
