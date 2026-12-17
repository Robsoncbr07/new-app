package com.wifiauditor.core.net

import com.wifiauditor.core.audit.Severity

data class PortInfo(
    val port: Int,
    val service: String,
    val risk: Severity,
    val description: String,
    val recommendation: String,
    val adminInterface: Boolean = false,
)

data class OpenPort(val port: Int, val banner: String? = null) {
    val info: PortInfo? get() = PortCatalog.find(port)
}

/** Portas TCP verificadas na auditoria de exposição de serviços, com avaliação de risco. */
object PortCatalog {
    val ports: List<PortInfo> = listOf(
        PortInfo(21, "FTP", Severity.HIGH, "FTP transmite credenciais e arquivos sem criptografia.", "Desative o FTP ou substitua por SFTP/FTPS."),
        PortInfo(22, "SSH", Severity.LOW, "Acesso remoto por shell. Seguro se usar chaves e senha forte, mas é alvo frequente de força bruta.", "Use autenticação por chave, desative login por senha e restrinja o acesso.", adminInterface = true),
        PortInfo(23, "Telnet", Severity.CRITICAL, "Telnet expõe shell administrativo em texto claro; muito explorado por botnets (ex.: Mirai).", "Desative o Telnet imediatamente e use SSH se for necessário acesso remoto.", adminInterface = true),
        PortInfo(53, "DNS", Severity.INFO, "Resolvedor DNS local (normal em roteadores).", "Garanta que o DNS não responda a consultas vindas da WAN."),
        PortInfo(80, "HTTP", Severity.LOW, "Interface web sem criptografia.", "Prefira HTTPS e troque senhas padrão.", adminInterface = true),
        PortInfo(139, "NetBIOS", Severity.MEDIUM, "NetBIOS revela nomes e compartilhamentos da máquina.", "Desative NetBIOS sobre TCP/IP se não for necessário."),
        PortInfo(443, "HTTPS", Severity.INFO, "Interface web criptografada.", "Mantenha o firmware atualizado e use senha forte.", adminInterface = true),
        PortInfo(445, "SMB", Severity.HIGH, "Compartilhamento de arquivos SMB; historicamente alvo de worms (EternalBlue/WannaCry).", "Desative SMBv1, exija senha e restrinja compartilhamentos."),
        PortInfo(554, "RTSP", Severity.MEDIUM, "Streaming de câmera (RTSP) frequentemente sem autenticação.", "Exija autenticação na câmera e isole dispositivos IoT."),
        PortInfo(1883, "MQTT", Severity.MEDIUM, "Broker MQTT sem TLS; dispositivos IoT podem ser controlados.", "Habilite autenticação e TLS (porta 8883)."),
        PortInfo(1900, "UPnP (TCP)", Severity.MEDIUM, "Serviço UPnP exposto via TCP.", "Desative UPnP se não for necessário."),
        PortInfo(3306, "MySQL", Severity.HIGH, "Banco de dados acessível pela rede.", "Restrinja o bind a localhost ou use firewall."),
        PortInfo(3389, "RDP", Severity.HIGH, "Área de trabalho remota exposta; alvo comum de força bruta e exploits.", "Desative RDP ou exija NLA, MFA e VPN."),
        PortInfo(5000, "UPnP/HTTP alt", Severity.LOW, "Serviço HTTP alternativo, comum em UPnP e NAS.", "Verifique se o serviço é necessário."),
        PortInfo(5555, "ADB", Severity.CRITICAL, "Android Debug Bridge aberto permite controle total do dispositivo.", "Desative a depuração por rede no dispositivo afetado."),
        PortInfo(5900, "VNC", Severity.HIGH, "Acesso remoto gráfico; muitas vezes com senha fraca ou sem criptografia.", "Desative ou proteja com senha forte e túnel VPN/SSH."),
        PortInfo(7547, "TR-069 (CWMP)", Severity.MEDIUM, "Gerenciamento remoto do provedor; vulnerabilidades já exploradas em massa.", "Confirme com o provedor se é necessário e mantenha o firmware atualizado.", adminInterface = true),
        PortInfo(8080, "HTTP alternativo", Severity.LOW, "Interface web/proxy alternativa sem criptografia.", "Verifique a necessidade e proteja com HTTPS.", adminInterface = true),
        PortInfo(8443, "HTTPS alternativo", Severity.INFO, "Interface web criptografada alternativa.", "Mantenha firmware e credenciais atualizados.", adminInterface = true),
        PortInfo(9100, "Impressão RAW (JetDirect)", Severity.MEDIUM, "Permite enviar trabalhos de impressão e às vezes comandos PJL sem autenticação.", "Restrinja o acesso à impressora por firewall/VLAN."),
        PortInfo(62078, "iPhone Sync (lockdownd)", Severity.INFO, "Serviço de sincronização de dispositivos Apple.", "Comportamento normal de dispositivos iOS."),
    )

    private val byPort = ports.associateBy { it.port }

    fun find(port: Int): PortInfo? = byPort[port]

    /** Portas usadas apenas para detectar se um host está ativo (conexão aceita ou recusada). */
    val discoveryPorts = listOf(80, 443, 22, 445, 139, 62078, 8080, 554, 5000, 53)
}
