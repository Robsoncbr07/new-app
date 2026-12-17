package com.wifiauditor.core.security

/** Representação neutra (sem dependência do Android) de uma rede observada. */
data class AccessPoint(
    val ssid: String,
    val bssid: String,
    val capabilities: String,
    val frequencyMhz: Int,
    val rssi: Int,
    val channelWidthMhz: Int = 20,
    val wifiStandard: String? = null,
    val timestampMillis: Long = 0L,
) {
    val profile: SecurityProfile by lazy { CapabilitiesParser.parse(capabilities) }
    val band: WifiBand get() = WifiFrequency.band(frequencyMhz)
    val channel: Int get() = WifiFrequency.channel(frequencyMhz)
    val isHidden: Boolean get() = ssid.isBlank()
    val displayName: String get() = if (isHidden) "<rede oculta>" else ssid
}
