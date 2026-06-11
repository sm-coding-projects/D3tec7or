package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArpAnalyzerTest {

    private val analyzer = ArpAnalyzer()

    @Test
    fun `healthy table produces no findings`() {
        val entries = listOf(
            ArpEntry("192.168.1.1", "aa:bb:cc:00:00:01"),
            ArpEntry("192.168.1.20", "11:22:33:00:00:02"),
            ArpEntry("192.168.1.30", "44:55:66:00:00:03")
        )
        assertTrue(analyzer.analyze(entries, "192.168.1.1").isEmpty())
    }

    @Test
    fun `gateway mac claiming another ip is danger`() {
        val entries = listOf(
            ArpEntry("192.168.1.1", "aa:bb:cc:00:00:01"),
            ArpEntry("192.168.1.50", "aa:bb:cc:00:00:01"),
            ArpEntry("192.168.1.20", "11:22:33:00:00:02")
        )
        val findings = analyzer.analyze(entries, "192.168.1.1")
        val f = findings.single { it.type == FindingType.ARP_ANOMALY }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `non-gateway mac with many claims is caution`() {
        val entries = listOf(
            ArpEntry("192.168.1.1", "aa:bb:cc:00:00:01"),
            ArpEntry("192.168.1.10", "11:22:33:00:00:02"),
            ArpEntry("192.168.1.11", "11:22:33:00:00:02"),
            ArpEntry("192.168.1.12", "11:22:33:00:00:02")
        )
        val findings = analyzer.analyze(entries, "192.168.1.1")
        val f = findings.single { it.type == FindingType.ARP_ANOMALY }
        assertEquals(Severity.CAUTION, f.severity)
    }

    @Test
    fun `null macs are ignored`() {
        val entries = listOf(
            ArpEntry("192.168.1.1", ArpAnalyzer.NULL_MAC),
            ArpEntry("192.168.1.2", ArpAnalyzer.NULL_MAC),
            ArpEntry("192.168.1.3", ArpAnalyzer.NULL_MAC)
        )
        assertTrue(analyzer.analyze(entries, "192.168.1.1").isEmpty())
    }

    @Test
    fun `empty table is fine`() {
        assertTrue(analyzer.analyze(emptyList(), "192.168.1.1").isEmpty())
    }
}
