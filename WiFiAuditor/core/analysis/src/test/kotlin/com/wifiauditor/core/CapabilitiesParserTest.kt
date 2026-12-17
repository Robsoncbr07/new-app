package com.wifiauditor.core

import com.wifiauditor.core.security.CapabilitiesParser
import com.wifiauditor.core.security.Cipher
import com.wifiauditor.core.security.NetworkRiskEvaluator
import com.wifiauditor.core.security.SecurityProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilitiesParserTest {

    @Test fun openNetwork() {
        val p = CapabilitiesParser.parse("[ESS]")
        assertEquals(SecurityProtocol.OPEN, p.primary)
        assertTrue(p.isOpen)
    }

    @Test fun wpa2Personal() {
        val p = CapabilitiesParser.parse("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]")
        assertEquals(SecurityProtocol.WPA2_PERSONAL, p.primary)
        assertTrue(Cipher.CCMP in p.ciphers)
        assertFalse(p.wpsEnabled)
    }

    @Test fun wpa3Sae() {
        val p = CapabilitiesParser.parse("[RSN-SAE-CCMP][ESS][MFPR]")
        assertEquals(SecurityProtocol.WPA3_PERSONAL, p.primary)
        assertTrue(p.pmfRequiredInferred)
    }

    @Test fun wpa3Transition() {
        val p = CapabilitiesParser.parse("[WPA2-PSK+SAE-CCMP][RSN-PSK+SAE-CCMP][ESS][MFPC]")
        assertEquals(SecurityProtocol.WPA3_TRANSITION, p.primary)
        assertTrue(p.transitionMode)
        assertTrue(p.pmfCapable)
        assertFalse(p.pmfRequiredInferred)
    }

    @Test fun wepAndWps() {
        val p = CapabilitiesParser.parse("[WEP][ESS][WPS]")
        assertEquals(SecurityProtocol.WEP, p.primary)
        assertTrue(p.wpsEnabled)
    }

    @Test fun mixedWpaTkip() {
        val p = CapabilitiesParser.parse("[WPA-PSK-TKIP+CCMP][WPA2-PSK-TKIP+CCMP][ESS][WPS]")
        assertEquals(SecurityProtocol.WPA2_PERSONAL, p.primary)
        assertTrue(p.usesTkip)
        assertTrue(SecurityProtocol.WPA in p.protocols)
        val risk = NetworkRiskEvaluator.evaluate(p)
        assertTrue(risk.items.any { it.title.startsWith("WPS") })
        assertTrue(risk.items.any { it.title.startsWith("Cifra TKIP") })
    }

    @Test fun enterpriseSuiteB() {
        val p = CapabilitiesParser.parse("[RSN-EAP_SUITE_B_192-GCMP-256][ESS][MFPR]")
        assertEquals(SecurityProtocol.WPA3_ENTERPRISE_192, p.primary)
        assertTrue(Cipher.GCMP_256 in p.ciphers)
    }

    @Test fun wpa2Enterprise() {
        val p = CapabilitiesParser.parse("[WPA2-EAP-CCMP][RSN-EAP-CCMP][ESS]")
        assertEquals(SecurityProtocol.WPA2_ENTERPRISE, p.primary)
    }

    @Test fun owe() {
        assertEquals(SecurityProtocol.OWE, CapabilitiesParser.parse("[RSN-OWE-CCMP][ESS][MFPR]").primary)
    }

    @Test fun wpa3ScoresHigherThanWpa2() {
        val wpa2 = NetworkRiskEvaluator.evaluate(CapabilitiesParser.parse("[RSN-PSK-CCMP][ESS]"))
        val wpa3 = NetworkRiskEvaluator.evaluate(CapabilitiesParser.parse("[RSN-SAE-CCMP][ESS][MFPR]"))
        val open = NetworkRiskEvaluator.evaluate(CapabilitiesParser.parse("[ESS]"))
        assertTrue(wpa3.score > wpa2.score)
        assertTrue(wpa2.score > open.score)
        assertEquals(0, open.score)
    }
}
