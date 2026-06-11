package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskScorerTest {

    private val scorer = RiskScorer()

    private fun finding(type: FindingType, severity: Severity = Severity.CAUTION) =
        Finding(
            type = type,
            severity = severity,
            title = "t",
            detail = "d",
            recommendation = "r"
        )

    @Test
    fun `no findings means safe and zero`() {
        val assessment = scorer.assess(emptyList(), timestampMillis = 1L)
        assertEquals(0, assessment.score)
        assertEquals(Severity.SAFE, assessment.severity)
    }

    @Test
    fun `encryption downgrade alone lands in danger`() {
        val assessment = scorer.assess(
            listOf(finding(FindingType.ENCRYPTION_DOWNGRADE, Severity.DANGER)),
            timestampMillis = 1L
        )
        assertTrue(assessment.score >= RiskScorer.DANGER_FLOOR)
        assertEquals(Severity.DANGER, assessment.severity)
    }

    @Test
    fun `single weak signal stays below caution ceiling`() {
        val assessment = scorer.assess(
            listOf(finding(FindingType.RSSI_ANOMALY)),
            timestampMillis = 1L
        )
        assertEquals(Severity.SAFE, assessment.severity)
    }

    @Test
    fun `open network alone is caution`() {
        val assessment = scorer.assess(
            listOf(finding(FindingType.OPEN_NETWORK)),
            timestampMillis = 1L
        )
        assertEquals(Severity.CAUTION, assessment.severity)
    }

    @Test
    fun `stacked findings raise the score but cap at 100`() {
        val assessment = scorer.assess(
            listOf(
                finding(FindingType.TLS_CERT_MISMATCH, Severity.DANGER),
                finding(FindingType.DNS_HIJACK, Severity.DANGER),
                finding(FindingType.GATEWAY_CHANGED, Severity.DANGER),
                finding(FindingType.ENCRYPTION_DOWNGRADE, Severity.DANGER)
            ),
            timestampMillis = 1L
        )
        assertEquals(100, assessment.score)
        assertEquals(Severity.DANGER, assessment.severity)
    }

    @Test
    fun `any danger finding forces the danger band`() {
        // Even if weights summed low, a DANGER finding must not present as SAFE.
        val assessment = scorer.assess(
            listOf(finding(FindingType.RSSI_ANOMALY, Severity.DANGER)),
            timestampMillis = 1L
        )
        assertEquals(Severity.DANGER, assessment.severity)
    }

    @Test
    fun `findings are ordered most severe first`() {
        val assessment = scorer.assess(
            listOf(
                finding(FindingType.RSSI_ANOMALY),
                finding(FindingType.TLS_CERT_MISMATCH, Severity.DANGER),
                finding(FindingType.OPEN_NETWORK)
            ),
            timestampMillis = 1L
        )
        assertEquals(FindingType.TLS_CERT_MISMATCH, assessment.findings.first().type)
    }

    @Test
    fun `severity thresholds match the color mapping contract`() {
        assertEquals(Severity.SAFE, scorer.severityOf(0))
        assertEquals(Severity.SAFE, scorer.severityOf(33))
        assertEquals(Severity.CAUTION, scorer.severityOf(34))
        assertEquals(Severity.CAUTION, scorer.severityOf(66))
        assertEquals(Severity.DANGER, scorer.severityOf(67))
        assertEquals(Severity.DANGER, scorer.severityOf(100))
    }
}
