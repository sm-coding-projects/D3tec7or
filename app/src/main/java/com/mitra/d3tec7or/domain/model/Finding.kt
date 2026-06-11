package com.mitra.d3tec7or.domain.model

enum class FindingType {
    // Evil-twin heuristics (from visible scan results)
    EVIL_TWIN_MIXED_VENDORS,
    SUSPICIOUS_OUI,
    RSSI_ANOMALY,
    ENCRYPTION_DOWNGRADE,
    DISCONNECT_PATTERN,
    OPEN_NETWORK,

    // TLS probe results (our own probes to pinned hosts)
    TLS_CERT_MISMATCH,
    TLS_UNKNOWN_CA,
    TLS_SELF_SIGNED,
    TLS_DOWNGRADE,
    TLS_CERT_CHANGED,

    // Gateway / DNS
    GATEWAY_CHANGED,
    DNS_HIJACK,
    CAPTIVE_PORTAL,

    // Trusted-profile deviation
    BASELINE_DEVIATION,

    // Nearby hostile-tool detection (passive observation of public broadcasts)
    ROGUE_AP_POOL,     // Wi-Fi Pineapple / KARMA-style multi-SSID access point
    NEARBY_HACK_TOOL,  // Flipper Zero or similar gadget seen via BLE advertisement

    // Optional root module (read-only ARP table inspection)
    ARP_ANOMALY
}

/**
 * A single detection result, always phrased for humans: what we saw,
 * why it matters, and what the user should do about it.
 */
data class Finding(
    val type: FindingType,
    val severity: Severity,
    val title: String,
    val detail: String,
    val recommendation: String
)
