package com.wifiauditor.feature.report

import androidx.lifecycle.ViewModel
import com.wifiauditor.BuildConfig
import com.wifiauditor.core.audit.AuditResult
import com.wifiauditor.core.audit.ReportFormatter
import com.wifiauditor.core.audit.ReportMeta
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.ui.formatDateTime
import kotlinx.coroutines.flow.StateFlow

class ReportViewModel(private val repository: AuditRepository) : ViewModel() {
    val audit: StateFlow<AuditResult> = repository.audit

    fun buildMarkdown(): String {
        val info = repository.network.value.info
        val meta = ReportMeta(
            generatedAt = formatDateTime(System.currentTimeMillis()),
            networkName = info?.ssid,
            securityLabel = repository.connectedProfile()?.primary?.label,
            gateway = info?.gateway,
            ipAddress = info?.ipAddress,
            nearbyNetworks = repository.wifi.value.networks.size,
            devices = repository.devices.value.hosts.size,
            appVersion = BuildConfig.VERSION_NAME,
        )
        return ReportFormatter.markdown(repository.audit.value, meta)
    }

    fun runAudit() = repository.runFullAudit(includeLan = true)
}
