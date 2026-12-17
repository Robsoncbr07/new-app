package com.wifiauditor.data.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.wifiauditor.core.security.AccessPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Resultado de uma tentativa de escaneamento. */
data class ScanOutcome(
    val networks: List<AccessPoint>,
    /** true quando o sistema entregou resultados novos; false quando usamos o cache (ex.: throttling). */
    val fresh: Boolean,
    val message: String? = null,
)

class WifiScanException(message: String) : Exception(message)

/**
 * Escaneamento passivo de redes Wi-Fi via [WifiManager].
 *
 * Limitações tratadas:
 *  - Android 9+: no máximo 4 escaneamentos a cada 2 minutos em primeiro plano (throttling);
 *    quando `startScan()` é recusado, devolvemos os resultados em cache com aviso.
 *  - Android 8.1+: resultados exigem permissão de localização e serviço de localização ativo.
 *  - Android 13+: também exige NEARBY_WIFI_DEVICES.
 */
class WifiScanner(context: Context) {
    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)

    val isWifiEnabled: Boolean get() = wifiManager?.isWifiEnabled == true

    @SuppressLint("MissingPermission")
    fun cachedResults(): List<AccessPoint> = try {
        wifiManager?.scanResults.orEmpty().map { it.toAccessPoint() }
    } catch (e: SecurityException) {
        throw WifiScanException("Permissão negada para ler resultados de escaneamento.")
    }

    @Suppress("DEPRECATION")
    suspend fun scan(timeoutMillis: Long = 12_000): ScanOutcome {
        val wm = wifiManager ?: throw WifiScanException("Este aparelho não possui Wi-Fi.")
        if (!wm.isWifiEnabled) throw WifiScanException("O Wi-Fi está desligado. Ative-o para escanear redes próximas.")

        val done = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true)
                done.complete(updated)
            }
        }
        ContextCompat.registerReceiver(
            appContext, receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        try {
            val started = try { wm.startScan() } catch (e: SecurityException) {
                throw WifiScanException("Permissão negada para iniciar o escaneamento.")
            }
            if (!started) {
                return ScanOutcome(
                    cachedResults(), fresh = false,
                    message = "O Android limitou a frequência de escaneamentos (máx. 4 a cada 2 min). Exibindo os últimos resultados disponíveis.",
                )
            }
            val updated = withTimeoutOrNull(timeoutMillis) { done.await() }
            return when (updated) {
                true -> ScanOutcome(cachedResults(), fresh = true)
                false -> ScanOutcome(cachedResults(), fresh = false, message = "O sistema não atualizou os resultados (escaneamento recusado ou limitado). Exibindo cache.")
                null -> ScanOutcome(cachedResults(), fresh = false, message = "O escaneamento demorou demais. Exibindo os resultados mais recentes disponíveis.")
            }
        } finally {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }
}

@Suppress("DEPRECATION")
internal fun ScanResult.toAccessPoint(): AccessPoint {
    val ssidText = (if (Build.VERSION.SDK_INT >= 33) wifiSsid?.toString() else SSID)
        ?.removeSurrounding("\"").orEmpty()
        .let { if (it == WifiManager.UNKNOWN_SSID) "" else it }
    val ageMillis = SystemClock.elapsedRealtime() - timestamp / 1000
    return AccessPoint(
        ssid = ssidText,
        bssid = BSSID.orEmpty().lowercase(),
        capabilities = enrichCapabilities(this),
        frequencyMhz = frequency,
        rssi = level,
        channelWidthMhz = channelWidthMhz(channelWidth),
        wifiStandard = if (Build.VERSION.SDK_INT >= 30) wifiStandardLabel(wifiStandard) else null,
        timestampMillis = System.currentTimeMillis() - ageMillis.coerceAtLeast(0),
    )
}

/**
 * No Android 13+ o sistema expõe os tipos de segurança já interpretados; usamos isso para
 * complementar a string de capacidades quando ela vier incompleta (comum em alguns fabricantes).
 */
private fun enrichCapabilities(sr: ScanResult): String {
    val caps = sr.capabilities.orEmpty()
    if (Build.VERSION.SDK_INT < 33) return caps
    val types = runCatching { sr.securityTypes }.getOrNull() ?: return caps
    val upper = caps.uppercase()
    val extra = StringBuilder()
    if (WifiInfo.SECURITY_TYPE_SAE in types && !upper.contains("SAE")) extra.append("[RSN-SAE-CCMP]")
    if (WifiInfo.SECURITY_TYPE_OWE in types && !upper.contains("OWE")) extra.append("[RSN-OWE-CCMP]")
    if (WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT in types && !upper.contains("SUITE_B")) extra.append("[RSN-EAP_SUITE_B_192-GCMP-256]")
    return caps + extra
}

internal fun channelWidthMhz(width: Int): Int = when (width) {
    ScanResult.CHANNEL_WIDTH_20MHZ -> 20
    ScanResult.CHANNEL_WIDTH_40MHZ -> 40
    ScanResult.CHANNEL_WIDTH_80MHZ -> 80
    ScanResult.CHANNEL_WIDTH_160MHZ -> 160
    ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
    5 -> 320
    else -> 20
}

internal fun wifiStandardLabel(standard: Int): String? = when (standard) {
    ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
    ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
    ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
    ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6/6E (802.11ax)"
    ScanResult.WIFI_STANDARD_11AD -> "WiGig (802.11ad)"
    8 -> "Wi-Fi 7 (802.11be)"
    else -> null
}
