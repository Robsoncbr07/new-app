package com.wifiauditor.core.audit

import com.wifiauditor.core.net.OpenPort
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.SecurityProfile
import com.wifiauditor.core.security.WifiBand

/** Dados da conexão Wi-Fi atual, já convertidos para tipos independentes do Android. */
data class ConnectionSnapshot(
    val ssid: String?,
    val bssid: String?,
    val security: SecurityProfile?,
    val band: WifiBand,
    val rssi: Int?,
    val ipAddress: String?,
    val prefixLength: Int?,
    val gateway: String?,
    val dnsServers: List<String>,
    val privateDnsActive: Boolean?,
    val hiddenSsid: Boolean = false,
    val captivePortal: Boolean = false,
    val validatedInternet: Boolean = true,
)

data class HostServices(
    val address: String,
    val isGateway: Boolean,
    val openPorts: List<OpenPort>,
    val hostname: String? = null,
)

data class UpnpDevice(val location: String?, val server: String?, val searchTarget: String?, val address: String) {
    val isInternetGateway: Boolean
        get() = (searchTarget ?: "").contains("InternetGatewayDevice", ignoreCase = true) ||
            (location ?: "").contains("igd", ignoreCase = true)
}

data class AuditInput(
    val connection: ConnectionSnapshot? = null,
    val nearby: List<AccessPoint> = emptyList(),
    val hosts: List<HostServices> = emptyList(),
    val upnpDevices: List<UpnpDevice> = emptyList(),
    val gatewayAdminOverHttpOnly: Boolean? = null,
    val deviceCount: Int? = null,
)

data class AuditResult(
    val score: Int,
    val grade: String,
    val findings: List<Finding>,
) {
    fun count(severity: Severity) = findings.count { it.severity == severity }
}
