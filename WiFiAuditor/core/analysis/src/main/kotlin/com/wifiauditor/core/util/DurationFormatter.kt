package com.wifiauditor.core.util

import java.util.Locale
import kotlin.math.roundToLong

object DurationFormatter {
    private const val MINUTE = 60.0
    private const val HOUR = 3600.0
    private const val DAY = 86400.0
    private const val YEAR = 31_557_600.0

    /** Formata uma duração em segundos de forma legível (pt-BR). */
    fun format(seconds: Double): String {
        if (seconds.isNaN()) return "—"
        if (seconds.isInfinite() || seconds > YEAR * 1e12) return "mais que a idade do universo"
        return when {
            seconds < 1 -> "instantâneo"
            seconds < MINUTE -> plural(seconds.roundToLong(), "segundo", "segundos")
            seconds < HOUR -> plural((seconds / MINUTE).roundToLong(), "minuto", "minutos")
            seconds < DAY -> plural((seconds / HOUR).roundToLong(), "hora", "horas")
            seconds < YEAR -> plural((seconds / DAY).roundToLong(), "dia", "dias")
            seconds < YEAR * 1000 -> plural((seconds / YEAR).roundToLong(), "ano", "anos")
            seconds < YEAR * 1e6 -> "${(seconds / YEAR / 1000).roundToLong()} mil anos"
            seconds < YEAR * 1e9 -> "${(seconds / YEAR / 1e6).roundToLong()} milhões de anos"
            else -> "${(seconds / YEAR / 1e9).roundToLong()} bilhões de anos"
        }
    }

    fun rate(perSecond: Double): String = when {
        perSecond >= 1e12 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f T/s", perSecond / 1e12)
        perSecond >= 1e9 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f G/s", perSecond / 1e9)
        perSecond >= 1e6 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f M/s", perSecond / 1e6)
        perSecond >= 1e3 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f k/s", perSecond / 1e3)
        else -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f /s", perSecond)
    }

    private fun plural(n: Long, one: String, many: String) = if (n == 1L) "1 $one" else "$n $many"
}
