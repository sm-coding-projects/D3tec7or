package com.mitra.d3tec7or.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Last-seen certificate per probed host — the trust-on-first-use baseline. */
@Entity(tableName = "cert_fingerprints")
data class CertFingerprintEntity(
    @PrimaryKey val host: String,
    val leafSha256: String,
    val chainSha256: String, // comma-joined, leaf first
    val leafSubject: String?,
    val leafIssuer: String?,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long
)

/** A persisted alert shown in Alerts/History. All data stays on-device. */
@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val severity: String,      // Severity.name
    val findingType: String,   // FindingType.name
    val title: String,
    val detail: String,
    val recommendation: String,
    val ssid: String?,
    val bssid: String?,
    val acknowledged: Boolean = false
)
