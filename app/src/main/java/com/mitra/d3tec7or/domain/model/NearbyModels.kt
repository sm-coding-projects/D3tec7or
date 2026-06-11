package com.mitra.d3tec7or.domain.model

/** How a suspect device was observed. */
enum class Transport { WIFI, BLE }

/**
 * What kind of nearby device we think we're looking at. These are *broadcast
 * signatures*, not certainties — a determined operator can rename or randomize
 * to hide, so findings are always phrased as "possible/consistent with".
 */
enum class SuspectKind {
    FLIPPER_ZERO,     // identified from its public BLE advertisement
    BLE_TOOL,         // another known hacking gadget matched by BLE signature
    WIFI_ROGUE_AP     // Wi-Fi Pineapple / KARMA-style multi-SSID access point
}

/**
 * One BLE advertisement we received. BLE advertisements are public broadcasts;
 * this is the same category of passive observation as a Wi-Fi scan result.
 * The [address] is usually a randomized MAC and is kept in memory only for
 * de-duplication — it is never written to disk.
 */
data class BleObservation(
    val address: String,
    val name: String?,
    val rssi: Int,
    val serviceUuids: List<String>,
    val companyIds: List<Int>,
    val timestampMillis: Long
)

/** Why BLE scanning may be unavailable — drives the degraded-mode UI. */
enum class BleAvailability {
    READY,
    NO_BLUETOOTH_PERMISSION,
    BLUETOOTH_OFF,
    NO_BLE_HARDWARE
}

/**
 * A nearby device that matched a known hostile-tool signature. Surfaced on the
 * Nearby screen and folded into the risk score as a [Finding].
 */
data class SuspectDevice(
    val kind: SuspectKind,
    val label: String,
    /** Truncated MAC (BLE) or vendor OUI (Wi-Fi) — never a full bystander identifier. */
    val identifier: String,
    val transport: Transport,
    val rssi: Int?,
    val severity: Severity,
    val detail: String,
    val recommendation: String,
    val lastSeenMillis: Long
) {
    /** Rough proximity bucket from RSSI, for the radar UI. */
    val proximity: String
        get() = when {
            rssi == null -> "unknown range"
            rssi >= -55 -> "very close"
            rssi >= -70 -> "nearby"
            else -> "in range"
        }

    fun toFinding(): Finding = Finding(
        type = when (kind) {
            SuspectKind.WIFI_ROGUE_AP -> FindingType.ROGUE_AP_POOL
            SuspectKind.FLIPPER_ZERO, SuspectKind.BLE_TOOL -> FindingType.NEARBY_HACK_TOOL
        },
        severity = severity,
        title = when (kind) {
            SuspectKind.WIFI_ROGUE_AP -> "Possible rogue access point nearby"
            else -> "$label detected nearby"
        },
        detail = detail,
        recommendation = recommendation
    )
}
