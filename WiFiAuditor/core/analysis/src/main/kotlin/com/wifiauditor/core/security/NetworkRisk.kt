package com.wifiauditor.core.security

import com.wifiauditor.core.audit.Severity

data class RiskItem(val severity: Severity, val title: String, val detail: String)

data class NetworkRiskAssessment(val score: Int, val items: List<RiskItem>) {
    val level: Severity get() = items.maxByOrNull { it.severity.weight }?.severity ?: Severity.INFO
}

/** Avalia o risco das configurações anunciadas por um ponto de acesso. */
object NetworkRiskEvaluator {

    fun evaluate(ap: AccessPoint): NetworkRiskAssessment = evaluate(ap.profile, ap.isHidden, ap.band)

    fun evaluate(profile: SecurityProfile, hidden: Boolean = false, band: WifiBand = WifiBand.UNKNOWN): NetworkRiskAssessment {
        val items = mutableListOf<RiskItem>()
        when (profile.primary) {
            SecurityProtocol.OPEN -> items += RiskItem(Severity.CRITICAL, "Rede aberta",
                "Todo o tráfego trafega sem criptografia na camada de enlace e qualquer pessoa pode se associar.")
            SecurityProtocol.WEP -> items += RiskItem(Severity.CRITICAL, "WEP obsoleto",
                "WEP é quebrado desde 2001; a chave pode ser recuperada em minutos.")
            SecurityProtocol.WPA -> items += RiskItem(Severity.HIGH, "WPA/TKIP legado",
                "WPA com TKIP foi descontinuado pela Wi-Fi Alliance e possui ataques práticos de injeção.")
            SecurityProtocol.WPA2_PERSONAL -> items += RiskItem(Severity.MEDIUM, "WPA2-Personal sem WPA3",
                "O handshake WPA2-PSK permite ataque de dicionário offline caso a senha seja fraca. Prefira WPA3-SAE.")
            SecurityProtocol.WPA3_TRANSITION -> items += RiskItem(Severity.LOW, "Modo de transição WPA2/WPA3",
                "Clientes antigos continuam usando WPA2-PSK, o que mantém a exposição a ataques de dicionário offline e de downgrade.")
            SecurityProtocol.OWE -> items += RiskItem(Severity.LOW, "Enhanced Open",
                "Criptografa o tráfego, mas não autentica usuários: qualquer pessoa pode se associar.")
            SecurityProtocol.WAPI -> items += RiskItem(Severity.MEDIUM, "WAPI",
                "Padrão regional com pouca revisão pública; compatibilidade e auditoria limitadas.")
            SecurityProtocol.UNKNOWN -> items += RiskItem(Severity.LOW, "Segurança não identificada",
                "O dispositivo não informou um conjunto de segurança reconhecido.")
            else -> Unit
        }
        if (profile.usesTkip && profile.primary != SecurityProtocol.WPA) {
            items += RiskItem(Severity.MEDIUM, "Cifra TKIP habilitada",
                "TKIP ainda é aceito para compatibilidade. Configure somente AES-CCMP/GCMP.")
        }
        if (SecurityProtocol.WPA in profile.protocols && profile.primary != SecurityProtocol.WPA) {
            items += RiskItem(Severity.MEDIUM, "Modo misto WPA/WPA2",
                "O roteador aceita WPA (legado). Desative o WPA para evitar negociação insegura.")
        }
        if (profile.wpsEnabled) {
            items += RiskItem(Severity.HIGH, "WPS habilitado",
                "O PIN do WPS tem apenas ~11.000 combinações efetivas e é alvo de ataques de força bruta e Pixie-Dust.")
        }
        if (profile.isAdHoc) {
            items += RiskItem(Severity.MEDIUM, "Rede ad-hoc (IBSS)", "Redes ad-hoc não possuem um ponto de acesso central controlado.")
        }
        if (hidden) {
            items += RiskItem(Severity.INFO, "SSID oculto",
                "Ocultar o SSID não é uma medida de segurança: o nome vaza em probe requests e faz os clientes anunciarem a rede.")
        }
        if (band == WifiBand.BAND_2_4 && profile.primary.strength >= SecurityProtocol.WPA2_PERSONAL.strength) {
            items += RiskItem(Severity.INFO, "Banda 2,4 GHz",
                "Maior alcance físico implica maior superfície de ataque além do perímetro. Considere 5/6 GHz.")
        }
        if (!profile.pmfRequiredInferred && !profile.isOpen) {
            items += RiskItem(Severity.INFO, "PMF não garantido",
                "Sem Protected Management Frames obrigatório, clientes podem ser desconectados por quadros forjados.")
        }

        var score = profile.primary.strength
        for (i in items) score -= i.severity.networkPenalty
        return NetworkRiskAssessment(score.coerceIn(0, 100), items.sortedByDescending { it.severity.weight })
    }
}
