package com.wifiauditor.core.audit

import com.wifiauditor.core.net.PortCatalog
import com.wifiauditor.core.security.NetworkRiskEvaluator
import com.wifiauditor.core.security.SecurityProtocol
import com.wifiauditor.core.simulation.EvilTwinDetector

/**
 * Consolida os dados coletados em achados com severidade e recomendações,
 * e calcula a pontuação de segurança (0-100).
 */
object AuditEngine {

    fun run(input: AuditInput): AuditResult {
        val findings = mutableListOf<Finding>()
        input.connection?.let { findings += connectionFindings(it) }
        findings += exposureFindings(input)
        findings += environmentFindings(input)
        val unique = findings.distinctBy { it.id }.sortedByDescending { it.severity.weight }
        val score = score(unique, hasData = input.connection != null || input.hosts.isNotEmpty())
        return AuditResult(score, grade(score), unique)
    }

    fun score(findings: List<Finding>, hasData: Boolean = true): Int {
        if (!hasData) return 0
        // Penalidades decrescentes para achados repetidos da mesma severidade evitam notas negativas irreais.
        var penalty = 0.0
        for (sev in Severity.entries) {
            val n = findings.count { it.severity == sev }
            for (i in 0 until n) penalty += sev.scorePenalty / (1.0 + i * 0.5)
        }
        return (100 - penalty).toInt().coerceIn(0, 100)
    }

    fun grade(score: Int): String = when {
        score >= 90 -> "A"
        score >= 75 -> "B"
        score >= 60 -> "C"
        score >= 40 -> "D"
        else -> "F"
    }

    private fun connectionFindings(c: ConnectionSnapshot): List<Finding> {
        val out = mutableListOf<Finding>()
        val sec = c.security
        if (sec == null) {
            out += Finding(
                "conn-security-unknown", "Segurança da rede atual não determinada",
                "Não foi possível obter o tipo de segurança da conexão atual (permissão de localização negada ou API indisponível).",
                "Conceda a permissão de localização e execute um novo escaneamento para identificar a configuração anunciada.",
                Severity.INFO, FindingCategory.WIFI_SECURITY,
            )
        } else {
            val risk = NetworkRiskEvaluator.evaluate(sec, c.hiddenSsid, c.band)
            for (item in risk.items) {
                out += Finding(
                    id = "conn-" + item.title.lowercase().replace(Regex("[^a-z0-9]+"), "-"),
                    title = item.title + " (rede conectada)",
                    description = item.detail,
                    recommendation = recommendationFor(item.title, sec.primary),
                    severity = item.severity,
                    category = FindingCategory.WIFI_SECURITY,
                    evidence = "Capacidades: ${sec.raw.ifBlank { sec.primary.label }}",
                )
            }
        }
        if (c.privateDnsActive == false) {
            out += Finding(
                "dns-private-off", "DNS privado desativado",
                "As consultas DNS trafegam em texto claro e podem ser observadas ou manipuladas na rede local.",
                "Ative o DNS privado (DNS over TLS) em Configurações > Rede > DNS privado ou configure DoH/DoT no roteador.",
                Severity.LOW, FindingCategory.NETWORK_CONFIG,
                evidence = c.dnsServers.joinToString().ifBlank { null },
            )
        }
        if (c.captivePortal) {
            out += Finding(
                "captive-portal", "Portal cativo detectado",
                "A rede intercepta o tráfego HTTP para autenticação, comportamento típico de redes públicas.",
                "Evite transmitir dados sensíveis sem VPN e confirme a legitimidade do portal.",
                Severity.MEDIUM, FindingCategory.NETWORK_CONFIG,
            )
        }
        if (c.gateway != null && c.ipAddress != null && c.prefixLength != null && c.prefixLength < 22) {
            out += Finding(
                "subnet-large", "Sub-rede muito ampla (/${c.prefixLength})",
                "Domínios de broadcast grandes facilitam a movimentação lateral e dificultam o inventário de dispositivos.",
                "Use sub-redes /24 ou menores e segmente IoT e convidados em VLANs/SSIDs separados.",
                Severity.LOW, FindingCategory.NETWORK_CONFIG,
            )
        }
        return out
    }

    private fun recommendationFor(title: String, primary: SecurityProtocol): String = when {
        title.startsWith("Rede aberta") -> "Habilite WPA3-Personal (ou WPA2-AES no mínimo) com uma senha longa e aleatória."
        title.startsWith("WEP") -> "Substitua imediatamente o WEP por WPA3-Personal ou WPA2-AES. Se o equipamento não suportar, troque o roteador."
        title.startsWith("WPA/TKIP") -> "Configure WPA2-AES ou WPA3 e desative TKIP."
        title.startsWith("WPA2-Personal") -> "Ative WPA3-Personal (SAE) se todos os dispositivos suportarem, ou o modo de transição WPA2/WPA3. Use senha com 16+ caracteres aleatórios."
        title.startsWith("Modo de transição") -> "Quando todos os clientes suportarem WPA3, desative o modo de transição e use somente SAE."
        title.startsWith("Cifra TKIP") -> "No roteador, selecione criptografia somente AES/CCMP."
        title.startsWith("Modo misto") -> "Selecione somente WPA2 (AES) ou WPA2/WPA3 nas configurações de segurança do roteador."
        title.startsWith("WPS") -> "Desative o WPS (PIN e botão) na interface do roteador."
        title.startsWith("SSID oculto") -> "Torne o SSID visível e confie em criptografia forte em vez de ocultação."
        title.startsWith("Banda 2,4") -> "Prefira 5 GHz/6 GHz para dispositivos compatíveis e reduza a potência de transmissão se o sinal vazar para fora do perímetro."
        title.startsWith("PMF") -> "Ative PMF (802.11w) como 'obrigatório' ou 'opcional' no roteador; o WPA3 já o exige."
        title.startsWith("Enhanced Open") -> "Use OWE apenas para redes de convidados; para redes privadas use WPA3-Personal."
        else -> if (primary.strength < 60) "Atualize a configuração de segurança para WPA3." else "Revise a configuração de segurança do roteador."
    }

    private fun exposureFindings(input: AuditInput): List<Finding> {
        val out = mutableListOf<Finding>()
        for (host in input.hosts) {
            for (port in host.openPorts) {
                val info = PortCatalog.find(port.port) ?: continue
                if (info.risk == Severity.INFO) continue
                val where = if (host.isGateway) "gateway ${host.address}" else host.address
                out += Finding(
                    id = "port-${host.address}-${port.port}",
                    title = "${info.service} exposto (${port.port}/tcp) em $where",
                    description = info.description,
                    recommendation = info.recommendation,
                    severity = if (host.isGateway && info.risk.weight < Severity.HIGH.weight && info.adminInterface) Severity.MEDIUM else info.risk,
                    category = if (host.isGateway) FindingCategory.ROUTER else FindingCategory.SERVICE_EXPOSURE,
                    evidence = port.banner?.take(160),
                )
            }
        }
        if (input.gatewayAdminOverHttpOnly == true) {
            out += Finding(
                "gw-http-admin", "Painel do roteador sem HTTPS",
                "A interface de administração do gateway responde apenas por HTTP; credenciais de administrador trafegam em texto claro na LAN.",
                "Habilite HTTPS na administração, restrinja o acesso à rede cabeada e troque a senha padrão do administrador.",
                Severity.MEDIUM, FindingCategory.ROUTER,
            )
        }
        val igd = input.upnpDevices.filter { it.isInternetGateway }
        if (igd.isNotEmpty()) {
            out += Finding(
                "upnp-igd", "UPnP IGD habilitado no roteador",
                "Qualquer dispositivo da LAN (inclusive malware) pode abrir portas no firewall automaticamente via UPnP.",
                "Desative o UPnP no roteador ou restrinja-o a dispositivos confiáveis; prefira redirecionamentos de porta manuais.",
                Severity.MEDIUM, FindingCategory.ROUTER,
                evidence = igd.joinToString { (it.server ?: "?") + " @ " + it.address },
            )
        } else if (input.upnpDevices.isNotEmpty()) {
            out += Finding(
                "upnp-devices", "Dispositivos anunciando serviços UPnP/SSDP",
                "${input.upnpDevices.size} dispositivo(s) respondem a descoberta SSDP, revelando modelo e versão de firmware.",
                "Mantenha o firmware desses dispositivos atualizado e isole IoT em uma rede separada.",
                Severity.LOW, FindingCategory.DEVICES,
                evidence = input.upnpDevices.take(5).joinToString { (it.server ?: "?") + " @ " + it.address },
            )
        }
        val n = input.deviceCount
        if (n != null && n >= 25) {
            out += Finding(
                "many-devices", "Muitos dispositivos na mesma rede ($n)",
                "Grande quantidade de dispositivos no mesmo segmento aumenta a superfície de ataque.",
                "Revise dispositivos desconhecidos e segmente IoT/convidados.",
                Severity.LOW, FindingCategory.DEVICES,
            )
        }
        return out
    }

    private fun environmentFindings(input: AuditInput): List<Finding> {
        val out = mutableListOf<Finding>()
        val conn = input.connection ?: return out
        val twins = EvilTwinDetector.analyze(input.nearby, conn.ssid, conn.bssid)
        for (t in twins.suspicious) {
            out += Finding(
                id = "twin-${t.bssid}",
                title = "Possível AP gêmeo para \"${t.ssid}\"",
                description = t.reason,
                recommendation = "Verifique se o BSSID ${t.bssid} pertence à sua infraestrutura. Desative a conexão automática para redes abertas e use WPA3 (que impede downgrade).",
                severity = t.severity,
                category = FindingCategory.ENVIRONMENT,
                evidence = "BSSID ${t.bssid}, ${t.security}",
            )
        }
        val ownChannel = input.nearby.firstOrNull { it.bssid.equals(conn.bssid, ignoreCase = true) }?.channel
        val sameChannel = if (ownChannel == null || ownChannel < 0) 0 else input.nearby.count { it.channel == ownChannel }
        if (sameChannel >= 8) {
            out += Finding(
                "channel-congestion", "Canal congestionado",
                "$sameChannel redes compartilham o canal da sua conexão, reduzindo desempenho e estabilidade.",
                "Selecione um canal menos ocupado (veja o gráfico de canais) ou migre para 5/6 GHz.",
                Severity.INFO, FindingCategory.ENVIRONMENT,
            )
        }
        return out
    }
}
