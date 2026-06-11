package com.mitra.d3tec7or.data.alerts

import com.mitra.d3tec7or.data.db.AlertDao
import com.mitra.d3tec7or.data.db.AlertEntity
import com.mitra.d3tec7or.domain.model.Finding
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists findings as alert history (on-device only) with a dedup window so
 * a condition that persists across polls doesn't flood the list.
 */
@Singleton
class AlertRecorder @Inject constructor(
    private val alertDao: AlertDao
) {
    /** Returns only the alerts that were actually new (not deduped). */
    suspend fun record(
        findings: List<Finding>,
        ssid: String?,
        bssid: String?
    ): List<AlertEntity> {
        val now = System.currentTimeMillis()
        val inserted = mutableListOf<AlertEntity>()
        for (finding in findings) {
            val duplicates = alertDao.countRecentSimilar(
                type = finding.type.name,
                ssid = ssid,
                sinceMillis = now - DEDUP_WINDOW_MILLIS
            )
            if (duplicates > 0) continue
            val entity = AlertEntity(
                timestampMillis = now,
                severity = finding.severity.name,
                findingType = finding.type.name,
                title = finding.title,
                detail = finding.detail,
                recommendation = finding.recommendation,
                ssid = ssid,
                bssid = bssid
            )
            val id = alertDao.insert(entity)
            inserted += entity.copy(id = id)
        }
        return inserted
    }

    companion object {
        const val DEDUP_WINDOW_MILLIS = 30 * 60_000L
    }
}
