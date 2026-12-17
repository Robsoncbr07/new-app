package com.wifiauditor.feature.lan

import androidx.lifecycle.ViewModel
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.data.repository.DeviceScanState
import com.wifiauditor.data.repository.ExposureState
import com.wifiauditor.data.repository.NetworkInfoState
import com.wifiauditor.data.repository.WifiScanState
import kotlinx.coroutines.flow.StateFlow

class LanViewModel(private val repository: AuditRepository) : ViewModel() {
    val network: StateFlow<NetworkInfoState> = repository.network
    val devices: StateFlow<DeviceScanState> = repository.devices
    val exposure: StateFlow<ExposureState> = repository.exposure
    val wifi: StateFlow<WifiScanState> = repository.wifi
    val authorizedNetwork: StateFlow<String?> = repository.authorizedNetwork

    fun connectedProfile() = repository.connectedProfile()
    fun isAuthorized() = repository.isAuthorized()
    fun confirmAuthorization() = repository.confirmAuthorization()
    fun refreshInfo() = repository.refreshNetworkInfo()
    fun scanDevices() = repository.scanDevices()
    fun cancelDevices() = repository.cancelDeviceScan()
    fun scanExposure() = repository.scanExposure()
    fun cancelExposure() = repository.cancelExposureScan()
}
