package com.wifiauditor.feature.networks

import androidx.lifecycle.ViewModel
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.NetworkRiskEvaluator
import com.wifiauditor.core.security.SecurityProtocol
import com.wifiauditor.core.security.WifiBand
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.data.repository.NetworkInfoState
import com.wifiauditor.data.repository.WifiScanState
import kotlinx.coroutines.flow.StateFlow

enum class NetworkFilter(val label: String) {
    ALL("Todas"), INSECURE("Inseguras"), WPA3("WPA3"), WPS("WPS ativo"), BAND_24("2,4 GHz"), BAND_5("5/6 GHz")
}

enum class NetworkSort(val label: String) { SIGNAL("Sinal"), RISK("Risco"), NAME("Nome") }

class NetworksViewModel(private val repository: AuditRepository) : ViewModel() {
    val wifi: StateFlow<WifiScanState> = repository.wifi
    val network: StateFlow<NetworkInfoState> = repository.network

    fun scan() {
        repository.scanWifi()
        if (repository.network.value.info == null) repository.refreshNetworkInfo()
    }

    fun find(bssid: String): AccessPoint? = repository.wifi.value.networks.firstOrNull { it.bssid == bssid }

    companion object {
        fun apply(list: List<AccessPoint>, filter: NetworkFilter, sort: NetworkSort): List<AccessPoint> {
            val filtered = when (filter) {
                NetworkFilter.ALL -> list
                NetworkFilter.INSECURE -> list.filter { NetworkRiskEvaluator.evaluate(it).score < 50 }
                NetworkFilter.WPA3 -> list.filter {
                    it.profile.primary in setOf(SecurityProtocol.WPA3_PERSONAL, SecurityProtocol.WPA3_TRANSITION, SecurityProtocol.WPA3_ENTERPRISE, SecurityProtocol.WPA3_ENTERPRISE_192)
                }
                NetworkFilter.WPS -> list.filter { it.profile.wpsEnabled }
                NetworkFilter.BAND_24 -> list.filter { it.band == WifiBand.BAND_2_4 }
                NetworkFilter.BAND_5 -> list.filter { it.band == WifiBand.BAND_5 || it.band == WifiBand.BAND_6 }
            }
            return when (sort) {
                NetworkSort.SIGNAL -> filtered.sortedByDescending { it.rssi }
                NetworkSort.RISK -> filtered.sortedBy { NetworkRiskEvaluator.evaluate(it).score }
                NetworkSort.NAME -> filtered.sortedBy { it.displayName.lowercase() }
            }
        }
    }
}
