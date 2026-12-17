package com.wifiauditor.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.wifiauditor.core.net.Ipv4
import com.wifiauditor.core.security.SecurityProtocol
import com.wifiauditor.data.wifi.wifiStandardLabel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.Inet6Address

/** Fotografia da conexão atual e da configuração IP. */
data class NetworkInfo(
    val wifiEnabled: Boolean,
    val connectedToWifi: Boolean,
    val ssid: String?,
    val bssid: String?,
    val ssidRedacted: Boolean,
    val hiddenSsid: Boolean,
    val rssi: Int?,
    val linkSpeedMbps: Int?,
    val txLinkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val wifiStandard: String?,
    val currentSecurity: SecurityProtocol?,
    val interfaceName: String?,
    val ipAddress: String?,
    val prefixLength: Int?,
    val gateway: String?,
    val dhcpServer: String?,
    val dnsServers: List<String>,
    val searchDomains: String?,
    val ipv6Addresses: List<String>,
    val mtu: Int?,
    val privateDnsActive: Boolean?,
    val privateDnsServer: String?,
    val metered: Boolean?,
    val validated: Boolean?,
    val captivePortal: Boolean,
    val downstreamKbps: Int?,
    val upstreamKbps: Int?,
    val timestamp: Long = System.currentTimeMillis(),
) {
    val subnet: String? get() = if (ipAddress != null && prefixLength != null) "${Ipv4.network(ipAddress, prefixLength)}/$prefixLength" else null
    val netmask: String? get() = prefixLength?.let { Ipv4.fromInt(Ipv4.mask(it)) }

    companion object {
        val EMPTY = NetworkInfo(
            false, false, null, null, false, false, null, null, null, null, null, null, null, null,
            null, null, null, null, emptyList(), null, emptyList(), null, null, null, null, null, false, null, null,
        )
    }
}

/**
 * Coleta informações de rede usando ConnectivityManager/LinkProperties (APIs atuais) com
 * fallback para WifiManager.connectionInfo/dhcpInfo em versões antigas.
 */
class NetworkInfoProvider(context: Context) {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(ConnectivityManager::class.java)
    private val wm = appContext.getSystemService(WifiManager::class.java)

    @SuppressLint("MissingPermission")
    suspend fun load(): NetworkInfo {
        val wifiEnabled = wm?.isWifiEnabled == true
        val (network, caps, wifiInfo) = findWifiNetwork()
        if (network == null || caps == null) return NetworkInfo.EMPTY.copy(wifiEnabled = wifiEnabled)
        val lp: LinkProperties? = cm?.getLinkProperties(network)

        val v4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val v6 = lp?.linkAddresses?.filter { it.address is Inet6Address }?.map { it.address.hostAddress.orEmpty().substringBefore('%') }.orEmpty()
        val gateway = lp?.routes
            ?.firstOrNull { r -> r.gateway is Inet4Address && r.destination.prefixLength == 0 && !r.gateway!!.isAnyLocalAddress }
            ?.gateway?.hostAddress
            ?: dhcpGateway()

        @Suppress("DEPRECATION")
        val rawSsid = wifiInfo?.ssid
        val redacted = rawSsid == null || rawSsid == WifiManager.UNKNOWN_SSID
        val bssid = wifiInfo?.bssid?.takeUnless { it == "02:00:00:00:00:00" }?.lowercase()

        return NetworkInfo(
            wifiEnabled = wifiEnabled,
            connectedToWifi = true,
            ssid = if (redacted) null else rawSsid?.removeSurrounding("\""),
            bssid = bssid,
            ssidRedacted = redacted,
            hiddenSsid = wifiInfo?.hiddenSSID == true,
            rssi = wifiInfo?.rssi?.takeIf { it > -127 && it < 0 },
            linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            txLinkSpeedMbps = if (Build.VERSION.SDK_INT >= 29) wifiInfo?.txLinkSpeedMbps?.takeIf { it > 0 } else null,
            rxLinkSpeedMbps = if (Build.VERSION.SDK_INT >= 29) wifiInfo?.rxLinkSpeedMbps?.takeIf { it > 0 } else null,
            frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
            wifiStandard = if (Build.VERSION.SDK_INT >= 30) wifiInfo?.wifiStandard?.let { wifiStandardLabel(it) } else null,
            currentSecurity = if (Build.VERSION.SDK_INT >= 31) wifiInfo?.currentSecurityType?.let { mapSecurityType(it) } else null,
            interfaceName = lp?.interfaceName,
            ipAddress = v4?.address?.hostAddress,
            prefixLength = v4?.prefixLength,
            gateway = gateway,
            dhcpServer = if (Build.VERSION.SDK_INT >= 30) lp?.dhcpServerAddress?.hostAddress ?: dhcpServer() else dhcpServer(),
            dnsServers = lp?.dnsServers?.mapNotNull { it.hostAddress?.substringBefore('%') }.orEmpty(),
            searchDomains = lp?.domains,
            ipv6Addresses = v6,
            mtu = if (Build.VERSION.SDK_INT >= 29) lp?.mtu?.takeIf { it > 0 } else null,
            privateDnsActive = if (Build.VERSION.SDK_INT >= 28) lp?.isPrivateDnsActive else null,
            privateDnsServer = if (Build.VERSION.SDK_INT >= 28) lp?.privateDnsServerName else null,
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            captivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            downstreamKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 },
            upstreamKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 },
        )
    }

    private data class WifiNet(val network: Network?, val caps: NetworkCapabilities?, val info: WifiInfo?)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun findWifiNetwork(): WifiNet {
        val cm = cm ?: return WifiNet(null, null, null)
        if (Build.VERSION.SDK_INT >= 31) {
            // A partir do Android 12, o WifiInfo completo (SSID/BSSID) só vem por callback com FLAG_INCLUDE_LOCATION_INFO.
            val result = CompletableDeferred<WifiNet>()
            val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    result.complete(WifiNet(network, networkCapabilities, networkCapabilities.transportInfo as? WifiInfo))
                }
            }
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            try {
                cm.registerNetworkCallback(request, callback)
                val r = withTimeoutOrNull(2_000) { result.await() }
                if (r != null) return r
            } catch (_: SecurityException) {
            } finally {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
        val network = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            ?: return WifiNet(null, null, null)
        return WifiNet(network, cm.getNetworkCapabilities(network), runCatching { wm?.connectionInfo }.getOrNull())
    }

    @Suppress("DEPRECATION")
    private fun dhcpGateway(): String? = wm?.dhcpInfo?.gateway?.takeIf { it != 0 }?.let { Ipv4.fromLittleEndianInt(it) }

    @Suppress("DEPRECATION")
    private fun dhcpServer(): String? = wm?.dhcpInfo?.serverAddress?.takeIf { it != 0 }?.let { Ipv4.fromLittleEndianInt(it) }

    private fun mapSecurityType(type: Int): SecurityProtocol? = when (type) {
        WifiInfo.SECURITY_TYPE_OPEN -> SecurityProtocol.OPEN
        WifiInfo.SECURITY_TYPE_WEP -> SecurityProtocol.WEP
        WifiInfo.SECURITY_TYPE_PSK -> SecurityProtocol.WPA2_PERSONAL
        WifiInfo.SECURITY_TYPE_EAP -> SecurityProtocol.WPA2_ENTERPRISE
        WifiInfo.SECURITY_TYPE_SAE -> SecurityProtocol.WPA3_PERSONAL
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> SecurityProtocol.WPA3_ENTERPRISE
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> SecurityProtocol.WPA3_ENTERPRISE_192
        WifiInfo.SECURITY_TYPE_OWE -> SecurityProtocol.OWE
        WifiInfo.SECURITY_TYPE_WAPI_PSK, WifiInfo.SECURITY_TYPE_WAPI_CERT -> SecurityProtocol.WAPI
        else -> null
    }
}

/** Capacidades sintéticas, usadas quando a rede conectada não aparece no escaneamento. */
fun SecurityProtocol.syntheticCapabilities(): String = when (this) {
    SecurityProtocol.OPEN -> "[ESS]"
    SecurityProtocol.WEP -> "[WEP][ESS]"
    SecurityProtocol.WPA -> "[WPA-PSK-TKIP][ESS]"
    SecurityProtocol.WPA2_PERSONAL -> "[RSN-PSK-CCMP][ESS]"
    SecurityProtocol.WPA2_ENTERPRISE -> "[RSN-EAP-CCMP][ESS]"
    SecurityProtocol.WPA3_TRANSITION -> "[RSN-PSK+SAE-CCMP][ESS]"
    SecurityProtocol.OWE -> "[RSN-OWE-CCMP][ESS][MFPR]"
    SecurityProtocol.WPA3_PERSONAL -> "[RSN-SAE-CCMP][ESS][MFPR]"
    SecurityProtocol.WPA3_ENTERPRISE -> "[RSN-EAP-SHA256-CCMP][ESS][MFPR]"
    SecurityProtocol.WPA3_ENTERPRISE_192 -> "[RSN-EAP_SUITE_B_192-GCMP-256][ESS][MFPR]"
    SecurityProtocol.WAPI -> "[WAPI-PSK]"
    SecurityProtocol.UNKNOWN -> ""
}
