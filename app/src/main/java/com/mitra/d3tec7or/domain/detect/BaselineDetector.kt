package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.TrustedProfile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compares the live connection against the user's trusted baseline for that
 * SSID. Pure logic — no I/O.
 */
@Singleton
class BaselineDetector @Inject constructor() {

    fun analyze(
        connection: ConnectionSnapshot?,
        profile: TrustedProfile?,
        /** host → leaf SHA-256 from the latest TLS probe run, if any. */
        currentCertPrints: Map<String, String> = emptyMap()
    ): List<Finding> {
        if (connection?.ssid == null || profile == null) return emptyList()
        if (connection.ssid != profile.ssid) return emptyList()

        val findings = mutableListOf<Finding>()
        val ssid = profile.ssid

        val bssid = connection.bssid
        if (bssid != null && profile.bssids.isNotEmpty() && bssid !in profile.bssids) {
            findings += Finding(
                type = FindingType.BASELINE_DEVIATION,
                severity = Severity.CAUTION,
                title = "Unknown access point for \"$ssid\"",
                detail = "You trust \"$ssid\", but the access point you're on " +
                    "($bssid) isn't one of the ${profile.bssids.size} this " +
                    "network has used before. New hardware — or an impostor.",
                recommendation = "If the network didn't add equipment " +
                    "recently, disconnect and verify before logging in " +
                    "anywhere."
            )
        }

        val gateway = connection.gatewayIp
        if (gateway != null && profile.gatewayIp != null && gateway != profile.gatewayIp) {
            findings += Finding(
                type = FindingType.BASELINE_DEVIATION,
                severity = Severity.DANGER,
                title = "Gateway differs from trusted baseline",
                detail = "\"$ssid\" normally routes through " +
                    "${profile.gatewayIp}, but this session uses $gateway. " +
                    "Your traffic is taking an unexpected path.",
                recommendation = "Disconnect from \"$ssid\" and re-verify " +
                    "the network."
            )
        }

        val dhcp = connection.dhcpServerIp
        if (dhcp != null && profile.dhcpServerIp != null && dhcp != profile.dhcpServerIp) {
            findings += Finding(
                type = FindingType.BASELINE_DEVIATION,
                severity = Severity.DANGER,
                title = "DHCP server differs from trusted baseline",
                detail = "\"$ssid\" normally assigns addresses from " +
                    "${profile.dhcpServerIp}, but this session got its lease " +
                    "from $dhcp.",
                recommendation = "Disconnect — a rogue DHCP server can " +
                    "reroute everything you send."
            )
        }

        val security = connection.security
        if (security != null && profile.security != null &&
            profile.security.isEncrypted && !security.isEncrypted
        ) {
            findings += Finding(
                type = FindingType.ENCRYPTION_DOWNGRADE,
                severity = Severity.DANGER,
                title = "Trusted network lost its encryption",
                detail = "\"$ssid\" was trusted as a ${profile.security} " +
                    "network but is now open. This is the classic evil-twin " +
                    "lure.",
                recommendation = "Disconnect immediately."
            )
        }

        for ((host, expected) in profile.certPrints) {
            val seen = currentCertPrints[host] ?: continue
            if (!seen.equals(expected, ignoreCase = true)) {
                findings += Finding(
                    type = FindingType.BASELINE_DEVIATION,
                    severity = Severity.CAUTION,
                    title = "TLS fingerprint deviates on \"$ssid\"",
                    detail = "When you trusted \"$ssid\", probes to $host saw " +
                        "certificate ${expected.replace(":", "").take(12)}…; " +
                        "this session sees " +
                        "${seen.replace(":", "").take(12)}…. Certificates do " +
                        "rotate, but combined with other warnings this can " +
                        "indicate interception.",
                    recommendation = "Re-run probes; if other findings are " +
                        "present, avoid sensitive activity."
                )
            }
        }

        return findings
    }
}
