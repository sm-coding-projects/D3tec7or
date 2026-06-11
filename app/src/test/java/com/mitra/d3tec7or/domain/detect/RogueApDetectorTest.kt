package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ApObservation
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RogueApDetectorTest {

    private val detector = RogueApDetector()

    private fun ap(
        ssid: String,
        bssid: String,
        security: WifiSecurity = WifiSecurity.WPA2,
        rssi: Int = -60
    ) = ApObservation(ssid, bssid, rssi, 2437, security, 1_000L)

    @Test
    fun `normal environment is not flagged`() {
        val scan = listOf(
            ap("HomeNet", "aa:bb:cc:00:00:01"),
            ap("HomeNet_5G", "aa:bb:cc:00:00:02"),
            ap("CoffeeShop", "11:22:33:00:00:01"),
            ap("Office", "44:55:66:00:00:01")
        )
        assertTrue(detector.detect(scan).isEmpty())
    }

    @Test
    fun `one OUI broadcasting many SSIDs is flagged as a rogue AP pool`() {
        val pool = (1..6).map {
            ap("FreeWiFi_$it", "de:ad:be:00:00:0$it", security = WifiSecurity.OPEN)
        }
        val suspect = detector.detect(pool).single()
        assertEquals(FindingType.ROGUE_AP_POOL, suspect.toFinding().type)
    }

    @Test
    fun `large mostly-open pool escalates to danger`() {
        val pool = (1..9).map {
            ap("Airport_$it", "de:ad:be:00:00:1$it", security = WifiSecurity.OPEN)
        }
        val suspect = detector.detect(pool).single()
        assertEquals(Severity.DANGER, suspect.severity)
    }

    @Test
    fun `a smaller pool stays at caution`() {
        val pool = (1..5).map {
            ap("Net_$it", "de:ad:be:00:00:2$it", security = WifiSecurity.OPEN)
        }
        val suspect = detector.detect(pool).single()
        assertEquals(Severity.CAUTION, suspect.severity)
    }

    @Test
    fun `a mesh with several SSIDs but below threshold is ignored`() {
        val mesh = (1..4).map { ap("Mesh_$it", "aa:bb:cc:00:00:0$it") }
        assertTrue(detector.detect(mesh).isEmpty())
    }

    @Test
    fun `the suspect reports the offending vendor OUI`() {
        val pool = (1..6).map { ap("X_$it", "de:ad:be:00:00:0$it", security = WifiSecurity.OPEN) }
        assertEquals("de:ad:be", detector.detect(pool).single().identifier)
    }
}
