package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import javax.inject.Inject
import javax.inject.Singleton

/** One row of this device's own ARP/neighbour table. */
data class ArpEntry(val ip: String, val mac: String)

/**
 * Pure analysis of the device's own ARP table (root module). The classic
 * ARP-spoof signature: the gateway's IP answers from a MAC that also claims
 * other IPs, or multiple IPs collapse onto one MAC.
 */
@Singleton
class ArpAnalyzer @Inject constructor() {

    fun analyze(entries: List<ArpEntry>, gatewayIp: String?): List<Finding> {
        val valid = entries.filter { it.mac.isNotBlank() && it.mac != NULL_MAC }
        if (valid.isEmpty()) return emptyList()

        val findings = mutableListOf<Finding>()
        val byMac = valid.groupBy { it.mac.lowercase() }

        val gatewayMac = gatewayIp?.let { gw ->
            valid.firstOrNull { it.ip == gw }?.mac?.lowercase()
        }

        if (gatewayMac != null) {
            val sharedWithGateway = byMac.getValue(gatewayMac).filter { it.ip != gatewayIp }
            if (sharedWithGateway.isNotEmpty()) {
                findings += Finding(
                    type = FindingType.ARP_ANOMALY,
                    severity = Severity.DANGER,
                    title = "Gateway MAC claims other addresses",
                    detail = "The gateway ($gatewayIp) resolves to MAC " +
                        "$gatewayMac, which also answers for " +
                        "${sharedWithGateway.joinToString { it.ip }}. One " +
                        "machine answering for several addresses including " +
                        "your gateway is the signature of ARP spoofing.",
                    recommendation = "Disconnect from this network now."
                )
            }
        }

        byMac.filterValues { it.size > 2 }
            .filterKeys { it != gatewayMac }
            .forEach { (mac, claims) ->
                findings += Finding(
                    type = FindingType.ARP_ANOMALY,
                    severity = Severity.CAUTION,
                    title = "One MAC answers for ${claims.size} addresses",
                    detail = "MAC $mac claims " +
                        "${claims.joinToString { it.ip }}. This can be NAT " +
                        "hardware — or a device impersonating its neighbours.",
                    recommendation = "Treat this network with caution; avoid " +
                        "sensitive logins."
                )
            }

        return findings
    }

    companion object {
        const val NULL_MAC = "00:00:00:00:00:00"
    }
}
