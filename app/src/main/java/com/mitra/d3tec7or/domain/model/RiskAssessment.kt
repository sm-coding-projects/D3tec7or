package com.mitra.d3tec7or.domain.model

/**
 * Aggregated verdict for the current network situation.
 * Score 0–100 maps to severity: 0–33 SAFE · 34–66 CAUTION · 67–100 DANGER
 * (the same thresholds [com.mitra.d3tec7or.ui.theme.riskColor] uses).
 */
data class RiskAssessment(
    val score: Int,
    val severity: Severity,
    val findings: List<Finding>,
    val timestampMillis: Long
) {
    /** The most urgent recommendation, surfaced on the dashboard. */
    val primaryRecommendation: String?
        get() = findings.maxByOrNull { it.severity.ordinal }?.recommendation

    companion object {
        fun safe(timestampMillis: Long) = RiskAssessment(
            score = 0,
            severity = Severity.SAFE,
            findings = emptyList(),
            timestampMillis = timestampMillis
        )
    }
}
