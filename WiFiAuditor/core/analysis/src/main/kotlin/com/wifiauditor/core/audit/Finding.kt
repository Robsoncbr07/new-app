package com.wifiauditor.core.audit

enum class Severity(val label: String, val weight: Int, val scorePenalty: Int, val networkPenalty: Int) {
    CRITICAL("Crítica", 4, 35, 40),
    HIGH("Alta", 3, 18, 20),
    MEDIUM("Média", 2, 8, 10),
    LOW("Baixa", 1, 3, 4),
    INFO("Informativa", 0, 0, 0),
}

enum class FindingCategory(val label: String) {
    WIFI_SECURITY("Segurança Wi-Fi"),
    ROUTER("Roteador / Gateway"),
    SERVICE_EXPOSURE("Exposição de serviços"),
    NETWORK_CONFIG("Configuração de rede"),
    ENVIRONMENT("Ambiente de RF"),
    DEVICES("Dispositivos"),
}

data class Finding(
    val id: String,
    val title: String,
    val description: String,
    val recommendation: String,
    val severity: Severity,
    val category: FindingCategory,
    val evidence: String? = null,
)
