package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.RiskAssessment
import com.mitra.d3tec7or.domain.model.Severity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Folds findings into a 0–100 score and severity. Thresholds intentionally
 * mirror ui/theme/Color.kt's riskColor(): 0–33 SAFE · 34–66 CAUTION · 67–100 DANGER.
 */
@Singleton
class RiskScorer @Inject constructor() {

    fun assess(findings: List<Finding>, timestampMillis: Long): RiskAssessment {
        // Strongest signal counts in full; further findings add half weight so
        // several weak signals raise the score without three trivia hitting DANGER.
        val weights = findings.map { weightOf(it.type) }.sortedDescending()
        val raw = weights.firstOrNull()?.plus(
            weights.drop(1).sumOf { it / 2 }
        ) ?: 0
        var score = raw.coerceIn(0, 100)

        // A DANGER-class finding must never present below the DANGER band.
        if (findings.any { it.severity == Severity.DANGER }) {
            score = score.coerceAtLeast(DANGER_FLOOR)
        }

        return RiskAssessment(
            score = score,
            severity = severityOf(score),
            findings = findings.sortedByDescending { weightOf(it.type) },
            timestampMillis = timestampMillis
        )
    }

    fun severityOf(score: Int): Severity = when {
        score <= 33 -> Severity.SAFE
        score <= 66 -> Severity.CAUTION
        else -> Severity.DANGER
    }

    fun weightOf(type: FindingType): Int = when (type) {
        FindingType.TLS_CERT_MISMATCH -> 85
        FindingType.TLS_SELF_SIGNED -> 85
        FindingType.TLS_UNKNOWN_CA -> 80
        FindingType.ARP_ANOMALY -> 80
        FindingType.ENCRYPTION_DOWNGRADE -> 75
        FindingType.ROGUE_AP_POOL -> 70
        FindingType.DNS_HIJACK -> 70
        FindingType.GATEWAY_CHANGED -> 60
        FindingType.TLS_CERT_CHANGED -> 50
        FindingType.BASELINE_DEVIATION -> 45
        FindingType.EVIL_TWIN_MIXED_VENDORS -> 45
        FindingType.TLS_DOWNGRADE -> 40
        FindingType.OPEN_NETWORK -> 35
        FindingType.DISCONNECT_PATTERN -> 30
        FindingType.SUSPICIOUS_OUI -> 20
        FindingType.CAPTIVE_PORTAL -> 20
        FindingType.RSSI_ANOMALY -> 15
        FindingType.NEARBY_HACK_TOOL -> 25
    }

    companion object {
        const val DANGER_FLOOR = 67
    }
}
