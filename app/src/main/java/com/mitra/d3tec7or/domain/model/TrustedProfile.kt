package com.mitra.d3tec7or.domain.model

import kotlinx.serialization.Serializable

/**
 * The fingerprint of a network the user explicitly trusts. Deviations from
 * this baseline are flagged. Stored on-device only (DataStore).
 *
 * Note: Android does not expose the gateway's MAC without root (ARP is
 * blocked since Android 10), so the baseline pins the gateway/DHCP IPs and
 * the AP BSSIDs we have legitimately roamed across — plus the TLS leaf
 * fingerprints our probes saw while the network was healthy.
 */
@Serializable
data class TrustedProfile(
    val ssid: String,
    val bssids: Set<String>,
    val gatewayIp: String?,
    val dhcpServerIp: String?,
    val security: WifiSecurity?,
    /** host → leaf SHA-256 observed while trusted. */
    val certPrints: Map<String, String> = emptyMap(),
    val createdMillis: Long,
    val updatedMillis: Long
)
