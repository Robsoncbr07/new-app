package com.wifiauditor.core

import com.wifiauditor.core.audit.AuditEngine
import com.wifiauditor.core.audit.AuditInput
import com.wifiauditor.core.audit.ConnectionSnapshot
import com.wifiauditor.core.audit.HostServices
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.audit.UpnpDevice
import com.wifiauditor.core.net.OpenPort
import com.wifiauditor.core.security.CapabilitiesParser
import com.wifiauditor.core.security.WifiBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditEngineTest {

    private fun conn(caps: String, privateDns: Boolean? = true) = ConnectionSnapshot(
        ssid = "Casa", bssid = "aa:bb:cc:dd:ee:ff", security = CapabilitiesParser.parse(caps),
        band = WifiBand.BAND_5, rssi = -50, ipAddress = "192.168.1.10", prefixLength = 24,
        gateway = "192.168.1.1", dnsServers = listOf("192.168.1.1"), privateDnsActive = privateDns,
    )

    @Test fun noDataScoresZero() {
        assertEquals(0, AuditEngine.run(AuditInput()).score)
    }

    @Test fun wpa3CleanNetworkScoresA() {
        val r = AuditEngine.run(AuditInput(connection = conn("[RSN-SAE-CCMP][ESS][MFPR]")))
        assertEquals("A", r.grade)
    }

    @Test fun insecureSetupScoresLow() {
        val r = AuditEngine.run(
            AuditInput(
                connection = conn("[WEP][ESS][WPS]", privateDns = false),
                hosts = listOf(HostServices("192.168.1.1", true, listOf(OpenPort(23), OpenPort(80), OpenPort(7547)))),
                upnpDevices = listOf(UpnpDevice("http://192.168.1.1:5000/igd.xml", "Linux UPnP/1.0", "urn:schemas-upnp-org:device:InternetGatewayDevice:1", "192.168.1.1")),
                gatewayAdminOverHttpOnly = true,
            )
        )
        assertTrue(r.score < 40)
        assertEquals("F", r.grade)
        assertTrue(r.findings.first().severity == Severity.CRITICAL)
        assertTrue(r.findings.any { it.id == "upnp-igd" })
        assertTrue(r.findings.any { it.title.contains("Telnet") })
    }

    @Test fun findingsAreSortedBySeverity() {
        val r = AuditEngine.run(AuditInput(connection = conn("[WPA2-PSK-CCMP][ESS][WPS]", privateDns = false)))
        val weights = r.findings.map { it.severity.weight }
        assertEquals(weights.sortedDescending(), weights)
    }
}
