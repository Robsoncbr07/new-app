package com.wifiauditor.core.security

/** Protocolos de segurança anunciados por um ponto de acesso. */
enum class SecurityProtocol(val label: String, val strength: Int) {
    OPEN("Aberta", 0),
    WEP("WEP", 5),
    WPA("WPA (TKIP)", 20),
    WPA2_PERSONAL("WPA2-Personal", 65),
    WPA2_ENTERPRISE("WPA2-Enterprise", 80),
    WPA3_TRANSITION("WPA2/WPA3 (transição)", 75),
    OWE("Enhanced Open (OWE)", 55),
    WPA3_PERSONAL("WPA3-Personal (SAE)", 92),
    WPA3_ENTERPRISE("WPA3-Enterprise", 95),
    WPA3_ENTERPRISE_192("WPA3-Enterprise 192-bit", 100),
    WAPI("WAPI", 50),
    UNKNOWN("Desconhecida", 40),
}

enum class Cipher(val label: String) { GCMP_256("GCMP-256"), GCMP("GCMP"), CCMP_256("CCMP-256"), CCMP("CCMP (AES)"), TKIP("TKIP"), WEP("WEP"), NONE("Nenhuma") }

enum class AuthMethod(val label: String) { PSK("PSK"), SAE("SAE"), EAP("802.1X/EAP"), EAP_SUITE_B("EAP Suite-B 192"), OWE("OWE"), NONE("Nenhuma") }

/** Resultado da análise da string de capacidades anunciada no beacon. */
data class SecurityProfile(
    val primary: SecurityProtocol,
    val protocols: Set<SecurityProtocol>,
    val authMethods: Set<AuthMethod>,
    val ciphers: Set<Cipher>,
    val wpsEnabled: Boolean,
    val transitionMode: Boolean,
    /** PMF (802.11w) só é obrigatório por norma no WPA3; nos demais casos não é anunciado pela API. */
    val pmfRequiredInferred: Boolean,
    val pmfCapable: Boolean = pmfRequiredInferred,
    val isAdHoc: Boolean,
    val raw: String,
) {
    val usesTkip: Boolean get() = Cipher.TKIP in ciphers
    val isOpen: Boolean get() = primary == SecurityProtocol.OPEN
    val isPersonal: Boolean get() = AuthMethod.PSK in authMethods || AuthMethod.SAE in authMethods
}

/**
 * Interpreta a string `ScanResult.capabilities` do Android, por exemplo
 * `[WPA2-PSK-CCMP][RSN-PSK+SAE-CCMP][ESS][WPS]`.
 *
 * O formato não é documentado oficialmente e varia por fabricante; o parser é
 * tolerante e se baseia em tokens conhecidos do wpa_supplicant/framework.
 */
object CapabilitiesParser {

    fun parse(capabilities: String?): SecurityProfile {
        val raw = capabilities.orEmpty()
        val blocks = Regex("\\[([^\\]]*)]").findAll(raw).map { it.groupValues[1].uppercase() }.toList()
            .ifEmpty { raw.uppercase().split(' ', ',').filter { it.isNotBlank() } }

        val auth = mutableSetOf<AuthMethod>()
        val ciphers = mutableSetOf<Cipher>()
        var wpa1 = false
        var rsn = false
        var wep = false
        var wps = false
        var adHoc = false
        var wapi = false
        var mfpRequired = false
        var mfpCapable = false
        val flags = KeyFlags()

        for (block in blocks) {
            when {
                block == "WPS" -> wps = true
                block == "MFPR" -> mfpRequired = true
                block == "MFPC" -> mfpCapable = true
                block == "IBSS" -> adHoc = true
                block == "WEP" -> wep = true
                block.startsWith("WAPI") -> wapi = true
                block.startsWith("WPA2") || block.startsWith("RSN") -> { rsn = true; parseKeyBlock(block, auth, ciphers, flags) }
                block.startsWith("WPA") -> { wpa1 = true; parseKeyBlock(block, auth, ciphers, flags) }
                block.startsWith("OWE") -> { rsn = true; auth += AuthMethod.OWE }
                block.startsWith("SAE") || block.contains("-SAE") -> { rsn = true; auth += AuthMethod.SAE }
            }
        }
        if (wep) ciphers += Cipher.WEP

        val protocols = mutableSetOf<SecurityProtocol>()
        val hasSae = AuthMethod.SAE in auth
        val hasPsk = AuthMethod.PSK in auth
        val hasEap = AuthMethod.EAP in auth
        val hasSuiteB = AuthMethod.EAP_SUITE_B in auth
        val gcmp256 = Cipher.GCMP_256 in ciphers

        if (wep) protocols += SecurityProtocol.WEP
        if (wapi) protocols += SecurityProtocol.WAPI
        if (wpa1 && !rsn) protocols += SecurityProtocol.WPA
        if (wpa1 && rsn) protocols += SecurityProtocol.WPA // modo misto WPA/WPA2
        if (hasSuiteB || (hasEap && gcmp256)) protocols += SecurityProtocol.WPA3_ENTERPRISE_192
        if (hasEap && rsn && !hasSuiteB) protocols += SecurityProtocol.WPA2_ENTERPRISE
        if (hasEap && rsn && !hasSuiteB && (flags.sha256 && mfpRequired || Cipher.GCMP in ciphers)) protocols += SecurityProtocol.WPA3_ENTERPRISE
        if (hasSae) protocols += SecurityProtocol.WPA3_PERSONAL
        if (hasPsk && rsn) protocols += SecurityProtocol.WPA2_PERSONAL
        if (AuthMethod.OWE in auth) protocols += SecurityProtocol.OWE
        val transition = hasSae && hasPsk
        if (transition) protocols += SecurityProtocol.WPA3_TRANSITION

        val primary = when {
            protocols.isEmpty() && blocks.none { it.startsWith("WPA") || it.startsWith("RSN") || it == "WEP" } -> SecurityProtocol.OPEN
            protocols.isEmpty() -> SecurityProtocol.UNKNOWN
            SecurityProtocol.WEP in protocols -> SecurityProtocol.WEP
            SecurityProtocol.WPA3_ENTERPRISE_192 in protocols -> SecurityProtocol.WPA3_ENTERPRISE_192
            SecurityProtocol.WPA3_ENTERPRISE in protocols -> SecurityProtocol.WPA3_ENTERPRISE
            transition -> SecurityProtocol.WPA3_TRANSITION
            SecurityProtocol.WPA3_PERSONAL in protocols -> SecurityProtocol.WPA3_PERSONAL
            SecurityProtocol.WPA2_ENTERPRISE in protocols -> SecurityProtocol.WPA2_ENTERPRISE
            SecurityProtocol.WPA in protocols && SecurityProtocol.WPA2_PERSONAL !in protocols -> SecurityProtocol.WPA
            SecurityProtocol.WPA2_PERSONAL in protocols -> SecurityProtocol.WPA2_PERSONAL
            SecurityProtocol.OWE in protocols -> SecurityProtocol.OWE
            SecurityProtocol.WAPI in protocols -> SecurityProtocol.WAPI
            else -> protocols.maxBy { it.strength }
        }
        if (primary == SecurityProtocol.OPEN) ciphers += Cipher.NONE

        val pmf = mfpRequired || primary in setOf(
            SecurityProtocol.WPA3_PERSONAL, SecurityProtocol.WPA3_ENTERPRISE,
            SecurityProtocol.WPA3_ENTERPRISE_192, SecurityProtocol.OWE,
        )

        return SecurityProfile(
            primary = primary,
            protocols = protocols.ifEmpty { setOf(primary) },
            authMethods = auth.ifEmpty { setOf(AuthMethod.NONE) },
            ciphers = ciphers,
            wpsEnabled = wps,
            transitionMode = transition,
            pmfRequiredInferred = pmf,
            pmfCapable = mfpCapable || pmf,
            isAdHoc = adHoc,
            raw = raw,
        )
    }

    private class KeyFlags { var sha256 = false }

    private fun parseKeyBlock(block: String, auth: MutableSet<AuthMethod>, ciphers: MutableSet<Cipher>, flags: KeyFlags) {
        // Formato: PROTO-KEYMGMT[+KEYMGMT]-CIPHER[+CIPHER][-EXTRA]; algumas cifras usam "-256".
        val tokens = block.split('-', '+').drop(1).map { it.trim() }
        for ((i, raw) in tokens.withIndex()) {
            val t = raw.removePrefix("FT/").removePrefix("FT_")
            val next = tokens.getOrNull(i + 1)
            when (t) {
                "PSK", "PSK_SHA256", "PSK/SHA256" -> auth += AuthMethod.PSK
                "SAE", "SAE_EXT_KEY", "SAE/EXT" -> auth += AuthMethod.SAE
                "EAP", "EAP_SHA256", "EAP/SHA256", "FILS", "EAP_FILS_SHA256", "EAP_FILS_SHA384" -> auth += AuthMethod.EAP
                "EAP_SUITE_B_192", "SUITE_B_192", "SUITEB192" -> auth += AuthMethod.EAP_SUITE_B
                "OWE" -> auth += AuthMethod.OWE
                "SHA256" -> flags.sha256 = true
                "CCMP" -> ciphers += if (next == "256") Cipher.CCMP_256 else Cipher.CCMP
                "CCMP_256", "CCMP256" -> ciphers += Cipher.CCMP_256
                "GCMP" -> ciphers += if (next == "256") Cipher.GCMP_256 else Cipher.GCMP
                "GCMP_128" -> ciphers += Cipher.GCMP
                "GCMP_256", "GCMP256" -> ciphers += Cipher.GCMP_256
                "TKIP" -> ciphers += Cipher.TKIP
            }
            if (t.contains("SHA256")) flags.sha256 = true
        }
    }
}
