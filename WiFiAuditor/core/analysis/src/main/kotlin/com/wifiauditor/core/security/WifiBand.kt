package com.wifiauditor.core.security

enum class WifiBand(val label: String) { BAND_2_4("2,4 GHz"), BAND_5("5 GHz"), BAND_6("6 GHz"), BAND_60("60 GHz"), UNKNOWN("?") }

object WifiFrequency {
    fun band(frequencyMhz: Int): WifiBand = when (frequencyMhz) {
        in 2400..2500 -> WifiBand.BAND_2_4
        in 4900..5899 -> WifiBand.BAND_5
        in 5925..7125 -> WifiBand.BAND_6
        in 57000..71000 -> WifiBand.BAND_60
        else -> WifiBand.UNKNOWN
    }

    fun channel(frequencyMhz: Int): Int = when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz == 5935 -> 2
        frequencyMhz in 5955..7115 -> (frequencyMhz - 5950) / 5
        frequencyMhz in 4910..5895 -> (frequencyMhz - 5000) / 5
        else -> -1
    }

    /** Converte RSSI (dBm) em qualidade 0..100. */
    fun signalQuality(rssi: Int): Int = when {
        rssi <= -100 -> 0
        rssi >= -50 -> 100
        else -> 2 * (rssi + 100)
    }

    fun signalLabel(rssi: Int): String = when {
        rssi >= -55 -> "Excelente"
        rssi >= -67 -> "Boa"
        rssi >= -75 -> "Razoável"
        rssi >= -85 -> "Fraca"
        else -> "Muito fraca"
    }
}
