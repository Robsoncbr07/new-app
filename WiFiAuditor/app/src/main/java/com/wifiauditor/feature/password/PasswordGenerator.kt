package com.wifiauditor.feature.password

import java.security.SecureRandom

/** Gera passphrases WPA aleatórias com SecureRandom (apenas ASCII imprimível, sem ambíguos). */
object PasswordGenerator {
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#%^&*-_=+?"
    private val random = SecureRandom()

    fun generate(length: Int = 20): String {
        val all = LOWER + UPPER + DIGITS + SYMBOLS
        val chars = mutableListOf(
            LOWER[random.nextInt(LOWER.length)], UPPER[random.nextInt(UPPER.length)],
            DIGITS[random.nextInt(DIGITS.length)], SYMBOLS[random.nextInt(SYMBOLS.length)],
        )
        while (chars.size < length) chars += all[random.nextInt(all.length)]
        for (i in chars.indices.reversed()) {
            val j = random.nextInt(i + 1)
            val t = chars[i]; chars[i] = chars[j]; chars[j] = t
        }
        return chars.joinToString("")
    }
}
