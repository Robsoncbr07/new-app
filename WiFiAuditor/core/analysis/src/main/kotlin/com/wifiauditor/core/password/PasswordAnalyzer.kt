package com.wifiauditor.core.password

import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class PasswordStrength(val label: String) {
    VERY_WEAK("Muito fraca"), WEAK("Fraca"), FAIR("Razoável"), STRONG("Forte"), VERY_STRONG("Muito forte")
}

data class CharacterClasses(
    val lower: Boolean,
    val upper: Boolean,
    val digits: Boolean,
    val symbols: Boolean,
    val space: Boolean,
    val other: Boolean,
) {
    val poolSize: Int
        get() = (if (lower) 26 else 0) + (if (upper) 26 else 0) + (if (digits) 10 else 0) +
            (if (symbols) 33 else 0) + (if (space) 1 else 0) + (if (other) 100 else 0)
    val count: Int get() = listOf(lower, upper, digits, symbols, space, other).count { it }
}

data class PatternWarning(val title: String, val detail: String)

data class CrackEstimate(val scenario: String, val guessesPerSecond: Double, val seconds: Double, val offline: Boolean)

/**
 * Relatório de análise. Propositalmente NÃO contém a senha nem qualquer derivado reversível
 * (como hash), apenas métricas agregadas.
 */
data class PasswordReport(
    val length: Int,
    val classes: CharacterClasses,
    val bruteForceEntropyBits: Double,
    val effectiveEntropyBits: Double,
    val strength: PasswordStrength,
    val score: Int,
    val warnings: List<PatternWarning>,
    val suggestions: List<String>,
    val wpaValid: Boolean,
    val wpaValidationMessage: String?,
    val isCommon: Boolean,
    val estimatedGuesses: Double,
    val crackEstimates: List<CrackEstimate>,
)

/** Cenários de ataque usados para estimar tempo de quebra (taxas aproximadas, publicamente documentadas). */
object AttackScenarios {
    /** WPA2-PSK: PBKDF2-HMAC-SHA1 com 4096 iterações (hashcat modo 22000). */
    const val WPA2_SINGLE_GPU = 2.5e6
    const val WPA2_GPU_RIG = 2.0e7
    const val WPA2_CLOUD = 5.0e8
    /** WPA3-SAE: sem ataque offline; tentativas online limitadas pelo AP (anti-clogging). */
    const val WPA3_ONLINE = 10.0

    val all = listOf(
        "WPA2 offline · 1 GPU de ponta" to WPA2_SINGLE_GPU,
        "WPA2 offline · rig com 8 GPUs" to WPA2_GPU_RIG,
        "WPA2 offline · cluster em nuvem" to WPA2_CLOUD,
        "WPA3-SAE · apenas online" to WPA3_ONLINE,
    )
}

object PasswordAnalyzer {

    fun analyze(password: CharSequence): PasswordReport {
        val length = password.length
        val classes = classes(password)
        val pool = max(classes.poolSize, 1)
        val brute = if (length == 0) 0.0 else length * log2(pool.toDouble())

        val warnings = mutableListOf<PatternWarning>()
        val lower = password.toString().lowercase()
        val normalized = deLeet(lower)

        var effective = brute
        val isCommon = lower in Wordlists.commonSet || normalized in Wordlists.commonSet ||
            stripAffixes(normalized) in Wordlists.commonSet
        if (isCommon) {
            warnings += PatternWarning("Senha comum", "Está entre as senhas mais usadas e aparece em todas as listas de ataque.")
            effective = min(effective, log2(Wordlists.commonPasswords.size.toDouble() * 50))
        }

        // Palavras de dicionário: substitui a entropia dos caracteres da palavra pela do índice no dicionário.
        val words = Wordlists.dictionaryWords.filter { it.length >= 4 && normalized.contains(it) }
            .sortedByDescending { it.length }
        if (words.isNotEmpty()) {
            val covered = mutableSetOf<Int>()
            var reduced = 0.0
            for (w in words) {
                var idx = normalized.indexOf(w)
                while (idx >= 0) {
                    val range = idx until idx + w.length
                    if (range.none { it in covered }) {
                        covered += range
                        reduced += w.length * log2(pool.toDouble()) - (log2(Wordlists.dictionaryWords.size.toDouble()) + 2)
                    }
                    idx = normalized.indexOf(w, idx + 1)
                }
            }
            if (reduced > 0) {
                effective -= reduced
                warnings += PatternWarning("Palavra de dicionário", "Contém: ${words.take(3).joinToString()}. Ataques com regras testam palavras com variações (maiúsculas, números, @ no lugar de a).")
            }
        }

        val repeats = repeatedRuns(password)
        if (repeats > 0) {
            effective -= repeats * log2(pool.toDouble()) * 0.85
            warnings += PatternWarning("Caracteres repetidos", "Sequências como \"aaa\" ou \"111\" adicionam pouca entropia.")
        }

        val seq = sequentialRuns(lower)
        if (seq > 0) {
            effective -= seq * log2(pool.toDouble()) * 0.85
            warnings += PatternWarning("Sequência previsível", "Sequências como \"abc\", \"123\" ou \"987\" são testadas primeiro.")
        }

        val kb = keyboardRuns(lower)
        if (kb > 0) {
            effective -= kb * log2(pool.toDouble()) * 0.8
            warnings += PatternWarning("Padrão de teclado", "Trechos como \"qwerty\" ou \"asdf\" estão em todas as listas.")
        }

        if (Regex("(19[5-9]\\d|20[0-4]\\d)").containsMatchIn(lower)) {
            effective -= 6.0
            warnings += PatternWarning("Ano detectado", "Anos (datas de nascimento, casamento) são acrescentados automaticamente por ferramentas de ataque.")
        }
        if (classes.digits && !classes.lower && !classes.upper && !classes.symbols && length in 8..11) {
            warnings += PatternWarning("Somente números", "Senhas numéricas de 8 a 11 dígitos (datas, telefones, CPFs) são esgotadas rapidamente.")
            effective = min(effective, length * log2(10.0) - 3)
        }
        if (classes.count == 1 && length > 0 && !classes.digits) {
            warnings += PatternWarning("Um único tipo de caractere", "Misture letras maiúsculas, minúsculas, números e símbolos ou use uma frase longa.")
        }

        effective = effective.coerceIn(if (length == 0) 0.0 else 1.0, brute)
        val guesses = 2.0.pow(effective) / 2.0

        val strength = when {
            effective < 28 -> PasswordStrength.VERY_WEAK
            effective < 40 -> PasswordStrength.WEAK
            effective < 60 -> PasswordStrength.FAIR
            effective < 80 -> PasswordStrength.STRONG
            else -> PasswordStrength.VERY_STRONG
        }
        val score = (effective / 100.0 * 100).toInt().coerceIn(0, 100)

        val (wpaValid, wpaMsg) = validateWpa(password)

        val suggestions = buildList {
            if (length < 12) add("Use pelo menos 12 caracteres; para Wi-Fi recomenda-se 16 ou mais.")
            if (!classes.upper || !classes.lower) add("Combine letras maiúsculas e minúsculas.")
            if (!classes.digits) add("Inclua números fora do início/fim da senha.")
            if (!classes.symbols) add("Inclua símbolos.")
            if (words.isNotEmpty() || isCommon) add("Evite palavras e nomes reais; prefira uma frase-senha com 4+ palavras aleatórias.")
            if (strength.ordinal >= PasswordStrength.STRONG.ordinal) add("Boa senha. Para máxima proteção, migre para WPA3-SAE, que impede ataques offline.")
        }

        val estimates = AttackScenarios.all.map { (name, rate) ->
            CrackEstimate(name, rate, guesses / rate, offline = !name.startsWith("WPA3"))
        }

        return PasswordReport(
            length = length,
            classes = classes,
            bruteForceEntropyBits = brute,
            effectiveEntropyBits = effective,
            strength = strength,
            score = score,
            warnings = warnings,
            suggestions = suggestions,
            wpaValid = wpaValid,
            wpaValidationMessage = wpaMsg,
            isCommon = isCommon,
            estimatedGuesses = guesses,
            crackEstimates = estimates,
        )
    }

    fun classes(password: CharSequence): CharacterClasses {
        var lower = false; var upper = false; var digits = false; var symbols = false; var space = false; var other = false
        for (c in password) {
            when {
                c in 'a'..'z' -> lower = true
                c in 'A'..'Z' -> upper = true
                c in '0'..'9' -> digits = true
                c == ' ' -> space = true
                c.code in 33..126 -> symbols = true
                else -> other = true
            }
        }
        return CharacterClasses(lower, upper, digits, symbols, space, other)
    }

    /** Regras do IEEE 802.11i para passphrase WPA/WPA2/WPA3-Personal. */
    fun validateWpa(password: CharSequence): Pair<Boolean, String?> {
        val len = password.length
        if (len == 64 && password.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return true to "Chave PSK hexadecimal de 64 dígitos."
        if (len < 8) return false to "WPA exige no mínimo 8 caracteres."
        if (len > 63) return false to "Passphrase WPA aceita no máximo 63 caracteres (ou 64 hexadecimais)."
        if (password.any { it.code !in 32..126 }) return false to "Use apenas caracteres ASCII imprimíveis para compatibilidade com todos os dispositivos."
        return true to null
    }

    private fun deLeet(s: String): String = buildString(s.length) {
        for (c in s) append(
            when (c) {
                '@', '4' -> 'a'; '3' -> 'e'; '1', '!' -> 'i'; '0' -> 'o'; '$', '5' -> 's'; '7' -> 't'; else -> c
            }
        )
    }

    private fun stripAffixes(s: String): String = s.trim('!', '.', '@', '#', '*').trimEnd { it.isDigit() }

    private fun repeatedRuns(p: CharSequence): Int {
        var extra = 0
        var i = 1
        var run = 1
        while (i <= p.length) {
            if (i < p.length && p[i] == p[i - 1]) run++ else {
                if (run >= 3) extra += run - 1
                run = 1
            }
            i++
        }
        return extra
    }

    /** Conta caracteres que continuam uma progressão +1/-1 (ex.: "abc", "4321"); cada trecho de 3+ soma n-1. */
    private fun sequentialRuns(s: String): Int {
        var extra = 0
        var i = 2
        while (i < s.length) {
            val d1 = s[i - 1].code - s[i - 2].code
            val d2 = s[i].code - s[i - 1].code
            if ((d1 == 1 || d1 == -1) && d1 == d2) {
                var j = i
                while (j + 1 < s.length && s[j + 1].code - s[j].code == d1) j++
                extra += j - i + 2
                i = j + 2
            } else i++
        }
        return extra
    }

    private fun keyboardRuns(s: String): Int {
        var best = 0
        for (row in Wordlists.keyboardRows) {
            for (len in min(row.length, s.length) downTo 4) {
                var found = false
                for (start in 0..row.length - len) {
                    val piece = row.substring(start, start + len)
                    if (s.contains(piece) || s.contains(piece.reversed())) { found = true; break }
                }
                if (found) { best = max(best, len - 1); break }
            }
        }
        return best
    }
}
