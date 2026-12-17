package com.wifiauditor.core.simulation

import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.SecurityProtocol

data class TwinCandidate(
    val ssid: String,
    val bssid: String,
    val security: String,
    val rssi: Int,
    val severity: Severity,
    val reason: String,
)

data class TwinAnalysis(
    val ssid: String?,
    val sameSsidCount: Int,
    val suspicious: List<TwinCandidate>,
    val legitimate: List<AccessPoint>,
) {
    val downgradePossible: Boolean get() = suspicious.any { it.severity.weight >= Severity.HIGH.weight }
}

/**
 * Detecção passiva de pontos de acesso "gêmeos" (mesmo SSID) com segurança diferente,
 * cenário típico de ataques evil twin e downgrade. Usa somente dados do escaneamento.
 */
object EvilTwinDetector {

    fun analyze(nearby: List<AccessPoint>, ssid: String?, connectedBssid: String?): TwinAnalysis {
        val clean = ssid?.removeSurrounding("\"")
        if (clean.isNullOrBlank() || clean == "<unknown ssid>") return TwinAnalysis(clean, 0, emptyList(), emptyList())
        val same = nearby.filter { it.ssid == clean }
        val reference = same.firstOrNull { it.bssid.equals(connectedBssid, ignoreCase = true) }
            ?: same.maxByOrNull { it.profile.primary.strength }
            ?: return TwinAnalysis(clean, 0, emptyList(), emptyList())
        val refProfile = reference.profile
        val refOui = oui(reference.bssid)

        val suspicious = mutableListOf<TwinCandidate>()
        val legit = mutableListOf<AccessPoint>()
        for (ap in same) {
            if (ap.bssid.equals(reference.bssid, ignoreCase = true)) { legit += ap; continue }
            val p = ap.profile
            when {
                p.primary == SecurityProtocol.OPEN && refProfile.primary != SecurityProtocol.OPEN -> suspicious += TwinCandidate(
                    clean, ap.bssid, p.primary.label, ap.rssi, Severity.HIGH,
                    "Existe uma rede ABERTA com o mesmo nome da sua rede protegida. É o padrão clássico de evil twin/captura de credenciais.",
                )
                p.primary.strength < refProfile.primary.strength - 10 -> suspicious += TwinCandidate(
                    clean, ap.bssid, p.primary.label, ap.rssi, Severity.MEDIUM,
                    "Um AP com o mesmo SSID anuncia segurança mais fraca (${p.primary.label} vs ${refProfile.primary.label}), permitindo downgrade.",
                )
                !sameVendorFamily(refOui, oui(ap.bssid)) -> suspicious += TwinCandidate(
                    clean, ap.bssid, p.primary.label, ap.rssi, Severity.LOW,
                    "Mesmo SSID e segurança, mas fabricante (OUI) diferente. Pode ser um repetidor legítimo ou um AP clonado.",
                )
                else -> legit += ap
            }
        }
        return TwinAnalysis(clean, same.size, suspicious, legit)
    }

    internal fun oui(bssid: String): String = bssid.lowercase().split(':').take(3).joinToString(":")

    /** APs mesh/dual-band geralmente compartilham OUI ou diferem apenas no bit "localmente administrado". */
    private fun sameVendorFamily(a: String, b: String): Boolean {
        if (a == b) return true
        val pa = a.split(':'); val pb = b.split(':')
        if (pa.size < 3 || pb.size < 3) return true
        if (pa[1] == pb[1] && pa[2] == pb[2]) {
            val fa = pa[0].toIntOrNull(16) ?: return true
            val fb = pb[0].toIntOrNull(16) ?: return true
            return (fa or 0x02) == (fb or 0x02)
        }
        return false
    }
}
