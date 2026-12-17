package com.wifiauditor.core.net

/** Utilitários de endereçamento IPv4, independentes do Android. */
object Ipv4 {
    fun toInt(address: String): Int? {
        val parts = address.trim().split('.')
        if (parts.size != 4) return null
        var result = 0
        for (p in parts) {
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            result = (result shl 8) or v
        }
        return result
    }

    fun fromInt(value: Int): String =
        "${value ushr 24 and 0xFF}.${value ushr 16 and 0xFF}.${value ushr 8 and 0xFF}.${value and 0xFF}"

    /** O Android (DhcpInfo/WifiInfo) entrega IPs em little-endian. */
    fun fromLittleEndianInt(value: Int): String =
        "${value and 0xFF}.${value ushr 8 and 0xFF}.${value ushr 16 and 0xFF}.${value ushr 24 and 0xFF}"

    fun mask(prefix: Int): Int = if (prefix <= 0) 0 else (-1 shl (32 - prefix.coerceAtMost(32)))

    fun network(address: String, prefix: Int): String? = toInt(address)?.let { fromInt(it and mask(prefix)) }

    fun isPrivate(address: String): Boolean {
        val v = toInt(address) ?: return false
        val a = v ushr 24 and 0xFF
        val b = v ushr 16 and 0xFF
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
    }

    /**
     * Lista os hosts a sondar. Para sub-redes maiores que [maxPrefix] (por padrão /24),
     * limita a varredura ao /24 que contém o próprio endereço, evitando milhares de sondagens.
     */
    fun hostsToScan(address: String, prefix: Int, maxPrefix: Int = 24): List<String> {
        val ip = toInt(address) ?: return emptyList()
        val effective = prefix.coerceIn(maxPrefix, 30)
        val m = mask(effective)
        val net = ip and m
        val broadcast = net or m.inv()
        val out = ArrayList<String>()
        var h = net + 1
        while (h < broadcast) {
            if (h != ip) out += fromInt(h)
            h++
        }
        return out
    }

    fun sortKey(address: String): Long = (toInt(address)?.toLong() ?: 0L) and 0xFFFFFFFFL
}

data class ArpEntry(val ip: String, val mac: String, val device: String)

object ArpTableParser {
    /** Interpreta /proc/net/arp (acessível apenas até o Android 9). */
    fun parse(content: String): List<ArpEntry> = content.lineSequence()
        .drop(1)
        .map { it.trim().split(Regex("\\s+")) }
        .filter { it.size >= 6 }
        .filter { it[3] != "00:00:00:00:00:00" && it[2] != "0x0" }
        .map { ArpEntry(ip = it[0], mac = it[3].lowercase(), device = it[5]) }
        .toList()

    fun isLocallyAdministered(mac: String): Boolean {
        val first = mac.split(':', '-').firstOrNull()?.toIntOrNull(16) ?: return false
        return first and 0x02 != 0
    }
}
