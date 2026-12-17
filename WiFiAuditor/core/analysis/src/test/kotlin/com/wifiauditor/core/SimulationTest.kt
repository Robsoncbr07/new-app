package com.wifiauditor.core

import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.CapabilitiesParser
import com.wifiauditor.core.simulation.DeauthResilience
import com.wifiauditor.core.simulation.DictionaryAttackSimulator
import com.wifiauditor.core.simulation.EvilTwinDetector
import com.wifiauditor.core.simulation.WpaPmk
import com.wifiauditor.core.simulation.WpsPinModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulationTest {

    @Test fun pmkMatchesIeee80211iTestVector() {
        // IEEE 802.11i-2004, Anexo H.4: passphrase "password", SSID "IEEE"
        val pmk = WpaPmk.derive("password".toCharArray(), "IEEE")
        val hex = pmk.joinToString("") { "%02x".format(it) }
        assertEquals("f42c6fc52df0ebef9ebb4b90b38a5f902e83fe1b135a70e23aed762e9710a12e", hex)
    }

    @Test fun wpsChecksum() {
        assertTrue(WpsPinModel.isValid("12345670"))
        assertFalse(WpsPinModel.isValid("12345678"))
        assertEquals(11_000, WpsPinModel.WORST_CASE_ATTEMPTS)
    }

    @Test fun dictionaryFindsMutatedWord() {
        val r = DictionaryAttackSimulator.run("Flamengo2024".toCharArray(), devicePmkPerSecond = 100.0)
        assertTrue(r.found)
        assertTrue(r.attempts > 0)
    }

    @Test fun dictionaryDoesNotFindRandomPassword() {
        val r = DictionaryAttackSimulator.run("kX9#vT2!qLp8".toCharArray(), devicePmkPerSecond = 100.0)
        assertFalse(r.found)
        assertEquals(r.candidateSpace, r.attempts)
    }

    @Test fun evilTwinOpenCloneIsHigh() {
        val legit = AccessPoint("CasaSilva", "a4:2b:b0:11:22:33", "[RSN-PSK-CCMP][ESS]", 2437, -50)
        val clone = AccessPoint("CasaSilva", "02:11:22:33:44:55", "[ESS]", 2437, -40)
        val mesh = AccessPoint("CasaSilva", "a4:2b:b0:11:22:34", "[RSN-PSK-CCMP][ESS]", 5180, -60)
        val r = EvilTwinDetector.analyze(listOf(legit, clone, mesh), "\"CasaSilva\"", legit.bssid)
        assertEquals(1, r.suspicious.size)
        assertEquals(Severity.HIGH, r.suspicious.first().severity)
        assertTrue(r.downgradePossible)
    }

    @Test fun deauthResilienceDependsOnPmf() {
        val wpa3 = DeauthResilience.assess(CapabilitiesParser.parse("[RSN-SAE-CCMP][ESS][MFPR]"))
        val wpa2 = DeauthResilience.assess(CapabilitiesParser.parse("[RSN-PSK-CCMP][ESS]"))
        assertTrue(wpa3.resilience > wpa2.resilience)
    }
}
