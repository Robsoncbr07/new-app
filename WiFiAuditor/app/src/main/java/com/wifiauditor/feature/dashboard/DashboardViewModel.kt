package com.wifiauditor.feature.dashboard

import androidx.lifecycle.ViewModel
import com.wifiauditor.core.audit.AuditResult
import com.wifiauditor.core.security.SecurityProtocol
import com.wifiauditor.core.security.WifiBand
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.data.repository.DeviceScanState
import com.wifiauditor.data.repository.ExposureState
import com.wifiauditor.data.repository.NetworkInfoState
import com.wifiauditor.data.repository.TaskStatus
import com.wifiauditor.data.repository.WifiScanState
import kotlinx.coroutines.flow.StateFlow

data class SecurityDistribution(val wpa3: Int, val wpa2: Int, val legacy: Int, val open: Int)

class DashboardViewModel(private val repository: AuditRepository) : ViewModel() {
    val audit: StateFlow<AuditResult> = repository.audit
    val wifi: StateFlow<WifiScanState> = repository.wifi
    val network: StateFlow<NetworkInfoState> = repository.network
    val devices: StateFlow<DeviceScanState> = repository.devices
    val exposure: StateFlow<ExposureState> = repository.exposure

    fun isAuthorized() = repository.isAuthorized()
    fun confirmAuthorization() = repository.confirmAuthorization()
    fun connectedProfile() = repository.connectedProfile()

    fun refresh() {
        repository.refreshNetworkInfo()
        repository.scanWifi()
    }

    fun runFullAudit() = repository.runFullAudit(includeLan = true)

    fun isBusy(w: WifiScanState, d: DeviceScanState, e: ExposureState, n: NetworkInfoState) =
        listOf(w.status, d.status, e.status, n.status).any { it == TaskStatus.RUNNING }

    companion object {
        fun distribution(w: WifiScanState): SecurityDistribution {
            var wpa3 = 0; var wpa2 = 0; var legacy = 0; var open = 0
            for (ap in w.networks) when (ap.profile.primary) {
                SecurityProtocol.WPA3_PERSONAL, SecurityProtocol.WPA3_ENTERPRISE, SecurityProtocol.WPA3_ENTERPRISE_192,
                SecurityProtocol.WPA3_TRANSITION -> wpa3++
                SecurityProtocol.WPA2_PERSONAL, SecurityProtocol.WPA2_ENTERPRISE -> wpa2++
                SecurityProtocol.OPEN, SecurityProtocol.OWE -> open++
                else -> legacy++
            }
            return SecurityDistribution(wpa3, wpa2, legacy, open)
        }

        /** Quantidade de redes por canal de 2,4 GHz (1 a 13). */
        fun channelOccupancy(w: WifiScanState): Map<Int, Int> {
            val counts = (1..13).associateWith { 0 }.toMutableMap()
            for (ap in w.networks) if (ap.band == WifiBand.BAND_2_4 && ap.channel in 1..13) counts[ap.channel] = counts.getValue(ap.channel) + 1
            return counts
        }
    }
}
