package com.mitra.d3tec7or.domain.model

enum class WifiSecurity {
    OPEN, OWE, WEP, WPA, WPA2, WPA3, EAP, UNKNOWN;

    val isEncrypted: Boolean
        get() = this != OPEN && this != UNKNOWN
}

/** One access point as seen in a Wi-Fi scan. */
data class ApObservation(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val security: WifiSecurity,
    val timestampMillis: Long
) {
    /** First three octets of the BSSID — the vendor (OUI) part. */
    val oui: String
        get() = bssid.split(":").take(3).joinToString(":").lowercase()

    /**
     * Locally-administered MAC: bit 0x02 of the first octet. Legit APs
     * normally use their vendor-assigned (globally unique) MAC; a locally
     * administered BSSID is a weak signal of a software-spawned AP.
     */
    val isLocallyAdministeredMac: Boolean
        get() {
            val first = bssid.substringBefore(":").toIntOrNull(16) ?: return false
            return first and 0x02 != 0
        }
}

/** The connection we are on right now (null fields = not available/denied). */
data class ConnectionSnapshot(
    val ssid: String?,
    val bssid: String?,
    val rssi: Int?,
    val linkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val security: WifiSecurity?,
    val gatewayIp: String?,
    val dhcpServerIp: String?,
    val dnsServers: List<String>,
    val ipAddress: String?
)

/** Why scan data may be missing — drives the degraded-mode UI. */
enum class ScanAvailability {
    READY,
    NO_LOCATION_PERMISSION,
    LOCATION_SERVICES_OFF,
    WIFI_OFF
}

data class WifiSnapshot(
    val availability: ScanAvailability,
    val connection: ConnectionSnapshot?,
    val visibleAps: List<ApObservation>,
    val timestampMillis: Long
)
