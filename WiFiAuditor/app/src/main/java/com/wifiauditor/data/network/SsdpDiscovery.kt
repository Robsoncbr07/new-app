package com.wifiauditor.data.network

import android.content.Context
import android.net.wifi.WifiManager
import com.wifiauditor.core.audit.UpnpDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Descoberta UPnP via SSDP (M-SEARCH). É a mesma consulta que smart TVs e consoles
 * fazem rotineiramente; serve para saber se o roteador expõe o serviço IGD.
 */
class SsdpDiscovery(context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)

    suspend fun discover(durationMs: Long = 3_000): List<UpnpDevice> = withContext(Dispatchers.IO) {
        val lock = wifiManager?.createMulticastLock("wifiauditor-ssdp")?.apply { setReferenceCounted(false) }
        val devices = linkedMapOf<String, UpnpDevice>()
        try {
            lock?.acquire()
            DatagramSocket().use { socket ->
                socket.soTimeout = 400
                val group = InetAddress.getByName("239.255.255.250")
                for (st in listOf("ssdp:all", "urn:schemas-upnp-org:device:InternetGatewayDevice:1")) {
                    val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $st\r\n\r\n"
                    val bytes = msg.toByteArray()
                    socket.send(DatagramPacket(bytes, bytes.size, group, 1900))
                }
                val deadline = System.currentTimeMillis() + durationMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val headers = parseHeaders(text)
                    val address = packet.address.hostAddress ?: continue
                    val st = headers["st"] ?: headers["nt"]
                    val existing = devices[address]
                    val device = UpnpDevice(headers["location"], headers["server"], st, address)
                    // Mantém, por endereço, a entrada mais relevante (IGD tem prioridade).
                    if (existing == null || (!existing.isInternetGateway && device.isInternetGateway)) devices[address] = device
                    if (devices.size > 64) break
                }
            }
        } catch (_: Exception) {
            // Rede sem suporte a multicast ou socket bloqueado: retornamos o que foi coletado.
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
        devices.values.toList()
    }

    private fun parseHeaders(response: String): Map<String, String> = response.lineSequence()
        .drop(1)
        .mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim()
        }.toMap()
}
