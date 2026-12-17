package com.wifiauditor.core

import com.wifiauditor.core.net.ArpTableParser
import com.wifiauditor.core.net.Ipv4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkUtilsTest {

    @Test fun ipRoundTrip() {
        val v = Ipv4.toInt("192.168.1.10")!!
        assertEquals("192.168.1.10", Ipv4.fromInt(v))
        assertNull(Ipv4.toInt("300.1.1.1"))
    }

    @Test fun littleEndian() {
        // 192.168.1.1 em little-endian, como devolvido por DhcpInfo.gateway
        assertEquals("192.168.1.1", Ipv4.fromLittleEndianInt(0x0101A8C0))
    }

    @Test fun networkAndHosts() {
        assertEquals("10.0.0.0", Ipv4.network("10.0.0.77", 24))
        val hosts = Ipv4.hostsToScan("192.168.0.20", 24)
        assertEquals(253, hosts.size)
        assertFalse("192.168.0.20" in hosts)
        assertEquals("192.168.0.1", hosts.first())
        assertEquals("192.168.0.254", hosts.last())
    }

    @Test fun largeSubnetIsCappedTo24() {
        assertEquals(253, Ipv4.hostsToScan("10.1.2.3", 16).size)
    }

    @Test fun privateRanges() {
        assertTrue(Ipv4.isPrivate("10.1.1.1"))
        assertTrue(Ipv4.isPrivate("172.20.0.1"))
        assertFalse(Ipv4.isPrivate("8.8.8.8"))
    }

    @Test fun parseArp() {
        val content = """
            IP address       HW type     Flags       HW address            Mask     Device
            192.168.1.1      0x1         0x2         a4:2b:b0:11:22:33     *        wlan0
            192.168.1.40     0x1         0x0         00:00:00:00:00:00     *        wlan0
            192.168.1.55     0x1         0x2         DA:A1:19:00:00:01     *        wlan0
        """.trimIndent()
        val entries = ArpTableParser.parse(content)
        assertEquals(2, entries.size)
        assertEquals("a4:2b:b0:11:22:33", entries[0].mac)
        assertTrue(ArpTableParser.isLocallyAdministered(entries[1].mac))
        assertFalse(ArpTableParser.isLocallyAdministered(entries[0].mac))
    }
}
