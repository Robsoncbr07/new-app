package com.wifiauditor.ui.theme

import androidx.compose.ui.graphics.Color
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.security.SecurityProtocol

val Navy950 = Color(0xFF050C17)
val Navy900 = Color(0xFF07111F)
val Navy800 = Color(0xFF0A1628)
val Navy700 = Color(0xFF0F2038)
val Navy600 = Color(0xFF16294A)
val Navy500 = Color(0xFF1F3760)
val Navy400 = Color(0xFF2A4573)
val Slate300 = Color(0xFF8AA4C8)
val Slate100 = Color(0xFFDCE6F5)

val CyberGreen = Color(0xFF2EE59D)
val CyberGreenDim = Color(0xFF16A06A)
val CyberCyan = Color(0xFF4FC3F7)
val CyberAmber = Color(0xFFFFC53D)
val CyberOrange = Color(0xFFFF8A3D)
val CyberRed = Color(0xFFFF4D6A)
val CyberViolet = Color(0xFFB39DFF)

fun Severity.color(): Color = when (this) {
    Severity.CRITICAL -> CyberRed
    Severity.HIGH -> CyberOrange
    Severity.MEDIUM -> CyberAmber
    Severity.LOW -> CyberCyan
    Severity.INFO -> Slate300
}

fun SecurityProtocol.color(): Color = when (this) {
    SecurityProtocol.WPA3_PERSONAL, SecurityProtocol.WPA3_ENTERPRISE, SecurityProtocol.WPA3_ENTERPRISE_192 -> CyberGreen
    SecurityProtocol.WPA3_TRANSITION, SecurityProtocol.WPA2_ENTERPRISE -> CyberCyan
    SecurityProtocol.WPA2_PERSONAL -> CyberViolet
    SecurityProtocol.OWE, SecurityProtocol.WAPI, SecurityProtocol.UNKNOWN -> CyberAmber
    SecurityProtocol.WPA -> CyberOrange
    SecurityProtocol.WEP, SecurityProtocol.OPEN -> CyberRed
}

fun scoreColor(score: Int): Color = when {
    score >= 85 -> CyberGreen
    score >= 70 -> CyberCyan
    score >= 50 -> CyberAmber
    score >= 30 -> CyberOrange
    else -> CyberRed
}
