package com.wifiauditor.core

import com.wifiauditor.core.password.PasswordAnalyzer
import com.wifiauditor.core.password.PasswordStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log2

class PasswordAnalyzerTest {

    @Test fun bruteForceEntropyMatchesFormula() {
        val r = PasswordAnalyzer.analyze("abcdefgh".reversed().replace('a', 'z'))
        assertTrue(abs(r.bruteForceEntropyBits - 8 * log2(26.0)) < 1e-9)
    }

    @Test fun commonPasswordIsVeryWeak() {
        val r = PasswordAnalyzer.analyze("senha123")
        assertTrue(r.isCommon)
        assertEquals(PasswordStrength.VERY_WEAK, r.strength)
    }

    @Test fun leetSpeakCommonIsDetected() {
        assertTrue(PasswordAnalyzer.analyze("P@ssw0rd").isCommon)
    }

    @Test fun randomLongPasswordIsStrong() {
        val r = PasswordAnalyzer.analyze("t7#Vq9!rLm2@Xk8\$Wp4z")
        assertTrue(r.strength.ordinal >= PasswordStrength.STRONG.ordinal)
        assertTrue(r.warnings.isEmpty())
    }

    @Test fun sequencesAndRepeatsReduceEntropy() {
        val r = PasswordAnalyzer.analyze("aaaa1234")
        assertTrue(r.effectiveEntropyBits < r.bruteForceEntropyBits)
        assertTrue(r.warnings.any { it.title.contains("repetidos") })
        assertTrue(r.warnings.any { it.title.contains("Sequência") })
    }

    @Test fun wpaLengthRules() {
        assertFalse(PasswordAnalyzer.validateWpa("short").first)
        assertTrue(PasswordAnalyzer.validateWpa("longenough").first)
        assertFalse(PasswordAnalyzer.validateWpa("x".repeat(64)).first)
        assertTrue(PasswordAnalyzer.validateWpa("a".repeat(64)).first) // hexadecimal
    }

    @Test fun emptyPassword() {
        val r = PasswordAnalyzer.analyze("")
        assertEquals(0.0, r.effectiveEntropyBits, 0.0)
        assertEquals(PasswordStrength.VERY_WEAK, r.strength)
    }

    @Test fun crackEstimatesAreOrdered() {
        val r = PasswordAnalyzer.analyze("Fl0rAzul#Montanha")
        val seconds = r.crackEstimates.filter { it.offline }.map { it.seconds }
        assertEquals(seconds.sortedDescending(), seconds)
    }
}
