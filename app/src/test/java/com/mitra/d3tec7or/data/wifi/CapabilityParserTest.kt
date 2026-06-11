package com.mitra.d3tec7or.data.wifi

import com.mitra.d3tec7or.domain.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Test

class CapabilityParserTest {

    @Test
    fun `parses common capability strings`() {
        assertEquals(
            WifiSecurity.WPA3,
            WifiStatusRepository.parseCapabilities("[WPA3-SAE-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurity.WPA2,
            WifiStatusRepository.parseCapabilities("[WPA2-PSK-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurity.WPA,
            WifiStatusRepository.parseCapabilities("[WPA-PSK-TKIP][ESS]")
        )
        assertEquals(
            WifiSecurity.WEP,
            WifiStatusRepository.parseCapabilities("[WEP][ESS]")
        )
        assertEquals(
            WifiSecurity.EAP,
            WifiStatusRepository.parseCapabilities("[WPA2-EAP-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurity.OWE,
            WifiStatusRepository.parseCapabilities("[OWE-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurity.OPEN,
            WifiStatusRepository.parseCapabilities("[ESS]")
        )
    }
}
