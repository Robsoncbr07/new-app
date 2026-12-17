package com.wifiauditor

import android.app.Application
import android.content.Context
import com.wifiauditor.data.network.LanScanner
import com.wifiauditor.data.network.NetworkInfoProvider
import com.wifiauditor.data.network.SsdpDiscovery
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.data.wifi.WifiScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Injeção de dependências manual: um único container por processo. */
class AppContainer(context: Context) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository = AuditRepository(
        wifiScanner = WifiScanner(context),
        networkInfoProvider = NetworkInfoProvider(context),
        lanScanner = LanScanner(),
        ssdp = SsdpDiscovery(context),
        scope = applicationScope,
    )
}

class WiFiAuditorApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
