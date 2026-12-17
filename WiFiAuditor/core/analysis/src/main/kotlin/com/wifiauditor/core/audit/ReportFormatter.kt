package com.wifiauditor.core.audit

data class ReportMeta(
    val generatedAt: String,
    val networkName: String?,
    val securityLabel: String?,
    val gateway: String?,
    val ipAddress: String?,
    val nearbyNetworks: Int,
    val devices: Int,
    val appVersion: String,
)

/** Gera o relatório técnico em Markdown. Nunca inclui senhas. */
object ReportFormatter {

    fun markdown(result: AuditResult, meta: ReportMeta): String = buildString {
        appendLine("# Relatório de Auditoria Wi-Fi — WiFiAuditor")
        appendLine()
        appendLine("- **Gerado em:** ${meta.generatedAt}")
        appendLine("- **Rede auditada:** ${meta.networkName ?: "não identificada"}")
        meta.securityLabel?.let { appendLine("- **Segurança anunciada:** $it") }
        meta.gateway?.let { appendLine("- **Gateway:** $it") }
        meta.ipAddress?.let { appendLine("- **Endereço deste aparelho:** $it") }
        appendLine("- **Redes próximas observadas:** ${meta.nearbyNetworks}")
        appendLine("- **Dispositivos detectados na LAN:** ${meta.devices}")
        appendLine("- **Versão do app:** ${meta.appVersion}")
        appendLine()
        appendLine("## Resumo")
        appendLine()
        appendLine("**Pontuação de segurança: ${result.score}/100 (nota ${result.grade})**")
        appendLine()
        appendLine("| Severidade | Quantidade |")
        appendLine("|---|---|")
        for (s in Severity.entries) appendLine("| ${s.label} | ${result.count(s)} |")
        appendLine()
        if (result.findings.isEmpty()) {
            appendLine("Nenhuma vulnerabilidade identificada com os dados coletados.")
        }
        val grouped = result.findings.groupBy { it.category }
        for ((category, items) in grouped) {
            appendLine("## ${category.label}")
            appendLine()
            for ((i, f) in items.withIndex()) {
                appendLine("### ${i + 1}. ${f.title} — ${f.severity.label}")
                appendLine()
                appendLine(f.description)
                appendLine()
                f.evidence?.let { appendLine("*Evidência:* `${it.replace("`", "'")}`"); appendLine() }
                appendLine("**Recomendação:** ${f.recommendation}")
                appendLine()
            }
        }
        appendLine("---")
        appendLine("Auditoria passiva/local realizada apenas em rede própria ou autorizada. ")
        appendLine("Nenhuma credencial foi capturada, nenhum quadro de desautenticação foi enviado e nenhuma senha foi armazenada.")
    }
}
