package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.BleObservation
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.SuspectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleThreatDetectorTest {

    private val detector = BleThreatDetector()

    private fun obs(
        address: String = "11:22:33:44:55:66",
        name: String? = null,
        rssi: Int = -60,
        serviceUuids: List<String> = emptyList(),
        companyIds: List<Int> = emptyList()
    ) = BleObservation(address, name, rssi, serviceUuids, companyIds, 1_000L)

    @Test
    fun `ordinary ble devices are ignored`() {
        val scan = listOf(
            obs(name = "My Earbuds"),
            obs(address = "aa:bb:cc:dd:ee:ff", name = "Fitbit Charge"),
            obs(address = "de:ad:be:ef:00:01", name = null)
        )
        assertTrue(detector.detect(scan).isEmpty())
    }

    @Test
    fun `flipper zero is detected by name prefix`() {
        val scan = listOf(obs(name = "Flipper Ziqx", rssi = -50))
        val suspect = detector.detect(scan).single()
        assertEquals(SuspectKind.FLIPPER_ZERO, suspect.kind)
        assertEquals("Flipper Zero", suspect.label)
        assertEquals(Severity.CAUTION, suspect.severity)
    }

    @Test
    fun `flipper detection is case-insensitive`() {
        val scan = listOf(obs(name = "flipper bob"))
        assertEquals(1, detector.detect(scan).size)
    }

    @Test
    fun `the short identifier never exposes the full address`() {
        val suspect = detector.detect(listOf(obs(address = "c1:d2:e3:f4:a5:b6", name = "Flipper X")))
            .single()
        assertTrue(suspect.identifier.startsWith("··"))
        assertTrue(suspect.identifier.endsWith("a5:b6"))
        assertTrue(!suspect.identifier.contains("c1"))
    }

    @Test
    fun `duplicate advertisements collapse to one suspect`() {
        val scan = listOf(
            obs(address = "11:22:33:44:55:66", name = "Flipper A"),
            obs(address = "11:22:33:44:55:66", name = "Flipper A")
        )
        assertEquals(1, detector.detect(scan).size)
    }

    @Test
    fun `every suspect carries detail and recommendation`() {
        val suspect = detector.detect(listOf(obs(name = "Flipper Q"))).single()
        assertTrue(suspect.detail.isNotBlank())
        assertTrue(suspect.recommendation.isNotBlank())
        assertEquals(com.mitra.d3tec7or.domain.model.FindingType.NEARBY_HACK_TOOL, suspect.toFinding().type)
    }
}
