package com.wifiauditor

import com.wifiauditor.core.password.PasswordAnalyzer
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.data.repository.WifiScanState
import com.wifiauditor.feature.dashboard.DashboardViewModel
import com.wifiauditor.feature.networks.NetworkFilter
import com.wifiauditor.feature.networks.NetworkSort
import com.wifiauditor.feature.networks.NetworksViewModel
import com.wifiauditor.feature.password.PasswordGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLogicTest {
    private val nets = listOf(
        AccessPoint("Aberta", "00:00:00:00:00:01", "[ESS]", 2412, -40),
        AccessPoint("Casa", "00:00:00:00:00:02", "[RSN-SAE-CCMP][ESS][MFPR]", 5180, -60),
        AccessPoint("Vizinho", "00:00:00:00:00:03", "[WPA2-PSK-CCMP][ESS][WPS]", 2437, -80),
        AccessPoint("Antiga", "00:00:00:00:00:04", "[WEP][ESS]", 2437, -70),
    )

    @Test fun distributionCountsEachCategory() {
        val d = DashboardViewModel.distribution(WifiScanState(networks = nets))
        assertEquals(1, d.wpa3); assertEquals(1, d.wpa2); assertEquals(1, d.legacy); assertEquals(1, d.open)
    }

    @Test fun channelOccupancyOnly24GHz() {
        val occ = DashboardViewModel.channelOccupancy(WifiScanState(networks = nets))
        assertEquals(1, occ[1]); assertEquals(2, occ[6]); assertEquals(13, occ.size)
    }

    @Test fun filtersAndSorting() {
        // WPA2 com WPS ativo também é classificada como insegura (score < 50).
        assertEquals(listOf("Aberta", "Antiga", "Vizinho"), NetworksViewModel.apply(nets, NetworkFilter.INSECURE, NetworkSort.NAME).map { it.ssid })
        assertEquals(listOf("Vizinho"), NetworksViewModel.apply(nets, NetworkFilter.WPS, NetworkSort.SIGNAL).map { it.ssid })
        assertEquals("Aberta", NetworksViewModel.apply(nets, NetworkFilter.ALL, NetworkSort.SIGNAL).first().ssid)
        assertEquals("Aberta", NetworksViewModel.apply(nets, NetworkFilter.ALL, NetworkSort.RISK).first().ssid)
    }

    @Test fun generatedPasswordsAreStrongAndWpaValid() {
        repeat(20) {
            val p = PasswordGenerator.generate()
            assertEquals(20, p.length)
            val r = PasswordAnalyzer.analyze(p)
            assertTrue(r.wpaValid)
            assertTrue(r.effectiveEntropyBits > 80)
        }
    }
}
