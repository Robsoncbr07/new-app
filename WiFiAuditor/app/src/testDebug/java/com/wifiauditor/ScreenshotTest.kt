package com.wifiauditor

import android.Manifest
import android.graphics.Bitmap
import android.location.LocationManager
import androidx.compose.runtime.Composable
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.wifiauditor.core.audit.UpnpDevice
import com.wifiauditor.core.net.OpenPort
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.SecurityProtocol
import com.wifiauditor.data.network.DiscoveredHost
import com.wifiauditor.data.network.HttpProbe
import com.wifiauditor.data.network.NetworkInfo
import com.wifiauditor.data.repository.DeviceScanState
import com.wifiauditor.data.repository.ExposureState
import com.wifiauditor.data.repository.HostExposure
import com.wifiauditor.data.repository.NetworkInfoState
import com.wifiauditor.data.repository.TaskStatus
import com.wifiauditor.data.repository.WifiScanState
import com.wifiauditor.feature.dashboard.DashboardScreen
import com.wifiauditor.feature.lan.LanScreen
import com.wifiauditor.feature.networks.NetworksScreen
import com.wifiauditor.feature.report.ReportScreen
import com.wifiauditor.feature.simulation.SimulationScreen
import com.wifiauditor.ui.theme.WiFiAuditorTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renderiza as telas principais com dados de demonstração e salva PNGs em
 * app/build/screenshots, verificando que a composição não falha.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h1500dp-xhdpi")
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<WiFiAuditorApp>()

    @Before fun seed() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES)
        runCatching { shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true) }
        val now = System.currentTimeMillis()
        val nets = listOf(
            AccessPoint("CasaSilva", "a4:2b:b0:11:22:33", "[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS][WPS]", 2437, -48, 40, "Wi-Fi 6/6E (802.11ax)", now),
            AccessPoint("CasaSilva_5G", "a4:2b:b0:11:22:34", "[RSN-PSK+SAE-CCMP][ESS][MFPC]", 5180, -55, 80, "Wi-Fi 6/6E (802.11ax)", now),
            AccessPoint("CasaSilva", "02:13:37:00:00:01", "[ESS]", 2437, -62, 20, null, now),
            AccessPoint("Escritorio", "c8:3a:35:aa:bb:cc", "[RSN-SAE-CCMP][ESS][MFPR]", 5745, -71, 80, null, now),
            AccessPoint("VIVO-8A21", "f4:6b:ef:12:34:56", "[WPA-PSK-TKIP+CCMP][WPA2-PSK-TKIP+CCMP][ESS][WPS]", 2412, -77, 20, null, now),
            AccessPoint("NET_2G", "00:1a:2b:3c:4d:5e", "[WEP][ESS]", 2462, -83, 20, null, now),
            AccessPoint("Cafe-Convidados", "10:20:30:40:50:60", "[RSN-OWE-CCMP][ESS][MFPR]", 2437, -85, 20, null, now),
            AccessPoint("", "70:80:90:a0:b0:c0", "[RSN-PSK-CCMP][ESS]", 2437, -88, 20, null, now),
        )
        val info = NetworkInfo.EMPTY.copy(
            wifiEnabled = true, connectedToWifi = true, ssid = "CasaSilva", bssid = "a4:2b:b0:11:22:33", rssi = -48,
            linkSpeedMbps = 573, frequencyMhz = 2437, wifiStandard = "Wi-Fi 6/6E (802.11ax)", currentSecurity = SecurityProtocol.WPA2_PERSONAL,
            interfaceName = "wlan0", ipAddress = "192.168.0.23", prefixLength = 24, gateway = "192.168.0.1", dhcpServer = "192.168.0.1",
            dnsServers = listOf("192.168.0.1"), privateDnsActive = false, metered = false, validated = true,
        )
        val hosts = listOf(
            DiscoveredHost("192.168.0.1", "router.home", null, listOf(80), 3, true, false, "TCP 80"),
            DiscoveredHost("192.168.0.15", "smart-tv.home", null, listOf(8080), 12, false, false, "TCP 8080"),
            DiscoveredHost("192.168.0.23", "Este aparelho", null, emptyList(), 0, false, true, "local"),
            DiscoveredHost("192.168.0.40", null, null, listOf(554), 25, false, false, "TCP 554"),
        )
        val exposure = ExposureState(
            hosts = listOf(
                HostExposure("192.168.0.1", true, listOf(OpenPort(23, "BusyBox telnetd"), OpenPort(53), OpenPort(80, "mini_httpd · Login"), OpenPort(7547)),
                    listOf(HttpProbe(80, 200, "mini_httpd", "Login", false, false)), "router.home"),
                HostExposure("192.168.0.40", false, listOf(OpenPort(554)), emptyList(), null),
            ),
            upnp = listOf(UpnpDevice("http://192.168.0.1:5000/rootDesc.xml", "Linux/3.4 UPnP/1.0 MiniUPnPd/2.1", "urn:schemas-upnp-org:device:InternetGatewayDevice:1", "192.168.0.1")),
            status = TaskStatus.DONE, gatewayHttpOnly = true, lastScanMillis = now,
        )
        app.container.repository.seed(
            WifiScanState(nets, TaskStatus.DONE, null, now, true),
            NetworkInfoState(info, TaskStatus.DONE),
            DeviceScanState(hosts, TaskStatus.DONE, 1f, 253, 253, null, false, now),
            exposure,
        )
    }

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent { WiFiAuditorTheme { content() } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bmp)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(bmp.width > 0 && bmp.height > 0)
    }

    @Test fun dashboard() = shoot("1_painel") { DashboardScreen({}, {}, {}) }
    @Test fun networks() = shoot("2_redes") { NetworksScreen({}) }
    @Test fun lan() = shoot("3_rede_local") { LanScreen() }
    @Test fun simulations() = shoot("4_simulacoes") { SimulationScreen({}) }
    @Test fun report() = shoot("5_relatorio") { ReportScreen() }
}
