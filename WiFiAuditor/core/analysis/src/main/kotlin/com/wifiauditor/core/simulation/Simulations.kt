package com.wifiauditor.core.simulation

import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.password.AttackScenarios
import com.wifiauditor.core.password.Wordlists
import com.wifiauditor.core.security.SecurityProfile
import com.wifiauditor.core.security.SecurityProtocol
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.pow

/** Derivação real da PMK do WPA2/WPA3-PSK: PBKDF2-HMAC-SHA1(passphrase, SSID, 4096, 256 bits). */
object WpaPmk {
    fun derive(passphrase: CharArray, ssid: String): ByteArray {
        val spec = PBEKeySpec(passphrase, ssid.toByteArray(Charsets.UTF_8), 4096, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Mede quantas PMKs por segundo este dispositivo calcula, usando passphrases sintéticas.
     * Serve de referência realista para o custo de um ataque de dicionário offline.
     */
    fun benchmark(iterations: Int = 40, ssid: String = "WiFiAuditor-Bench"): Double {
        val start = System.nanoTime()
        repeat(iterations) { i -> derive("bench-passphrase-$i".toCharArray(), ssid) }
        val seconds = (System.nanoTime() - start) / 1e9
        return if (seconds <= 0) 0.0 else iterations / seconds
    }
}

/**
 * Gerador de candidatos de um ataque de dicionário com regras (estilo "best64"),
 * usado SOMENTE para testar localmente uma senha digitada pelo próprio usuário.
 */
object DictionaryRules {
    private val suffixes: List<String> = buildList {
        add(""); add("!"); add("@"); add("#"); add("*"); add("."); add("123"); add("1234"); add("12345"); add("123456"); add("@123")
        for (n in 0..99) add(n.toString())
        for (y in 1960..2030) add(y.toString())
        for (n in 0..9) add("0$n")
    }

    private fun variants(word: String): List<String> = linkedSetOf(
        word,
        word.replaceFirstChar { it.uppercase() },
        word.uppercase(),
        leet(word),
        leet(word).replaceFirstChar { it.uppercase() },
    ).toList()

    private fun leet(w: String) = w.replace('a', '@').replace('e', '3').replace('i', '1').replace('o', '0').replace('s', '$')

    val baseWords: List<String> get() = (Wordlists.commonPasswords + Wordlists.dictionaryWords).distinct()

    /**
     * Candidatos na mesma ordem que um atacante usaria: primeiro as senhas comuns,
     * depois a lista grande de senhas vazadas ([leaked]) e, por fim, palavras do
     * dicionário com regras de mutação (maiúsculas, leet, sufixos, anos).
     */
    fun candidates(leaked: Sequence<String> = emptySequence()): Sequence<String> = sequence {
        for (w in Wordlists.commonPasswords) yield(w)
        yieldAll(leaked)
        for (w in baseWords) for (v in variants(w)) for (s in suffixes) yield(v + s)
    }

    fun ruleSpace(): Long = Wordlists.commonPasswords.size.toLong() + baseWords.sumOf { variants(it).size.toLong() } * suffixes.size

    fun estimatedSize(leakedCount: Long = 0): Long = ruleSpace() + leakedCount
}

data class DictionaryAttackResult(
    val found: Boolean,
    val attempts: Long,
    val candidateSpace: Long,
    val elapsedMillis: Long,
    val devicePmkPerSecond: Double,
    val gpuSecondsToFind: Double?,
    val deviceSecondsToFind: Double?,
)

object DictionaryAttackSimulator {
    /**
     * Executa o ataque de dicionário contra a senha fornecida localmente, sem rede.
     * A comparação é feita sobre o texto do candidato (equivalente lógico à comparação de PMK),
     * e o custo real é extrapolado pelo benchmark de PBKDF2 deste aparelho.
     */
    fun run(
        password: CharArray,
        devicePmkPerSecond: Double,
        leaked: Sequence<String> = emptySequence(),
        leakedCount: Long = 0,
        isCancelled: () -> Boolean = { false },
    ): DictionaryAttackResult {
        val start = System.currentTimeMillis()
        var attempts = 0L
        var found = false
        val target = String(password)
        for (c in DictionaryRules.candidates(leaked)) {
            attempts++
            if (c == target) { found = true; break }
            if (attempts % 4096 == 0L && isCancelled()) break
        }
        val elapsed = System.currentTimeMillis() - start
        return DictionaryAttackResult(
            found = found,
            attempts = attempts,
            candidateSpace = DictionaryRules.estimatedSize(leakedCount),
            elapsedMillis = elapsed,
            devicePmkPerSecond = devicePmkPerSecond,
            gpuSecondsToFind = if (found) attempts / AttackScenarios.WPA2_SINGLE_GPU else null,
            deviceSecondsToFind = if (found && devicePmkPerSecond > 0) attempts / devicePmkPerSecond else null,
        )
    }
}

data class BruteForceRow(val label: String, val keyspace: Double, val seconds: Double)

object BruteForceSimulator {
    /** Tempo médio (metade do espaço) para esgotar senhas de [length] caracteres em um alfabeto de [pool] símbolos. */
    fun table(pool: Int, lengths: List<Int> = listOf(8, 10, 12, 14, 16, 20), rate: Double = AttackScenarios.WPA2_GPU_RIG): List<BruteForceRow> =
        lengths.map { len ->
            val space = pool.toDouble().pow(len)
            BruteForceRow("$len caracteres", space, space / 2 / rate)
        }

    val alphabets = listOf(
        "Somente números (10)" to 10,
        "Minúsculas (26)" to 26,
        "Letras + números (62)" to 62,
        "ASCII imprimível (95)" to 95,
    )
}

/** Modelo do PIN WPS: 8 dígitos, sendo o último um checksum; validado em duas metades. */
object WpsPinModel {
    const val FIRST_HALF = 10_000
    const val SECOND_HALF = 1_000
    const val WORST_CASE_ATTEMPTS = FIRST_HALF + SECOND_HALF

    fun checksum(first7: Int): Int {
        var pin = first7
        var accum = 0
        while (pin > 0) {
            accum += 3 * (pin % 10); pin /= 10
            accum += pin % 10; pin /= 10
        }
        return (10 - accum % 10) % 10
    }

    fun isValid(pin: String): Boolean {
        if (pin.length != 8 || !pin.all { it.isDigit() }) return false
        return checksum(pin.substring(0, 7).toInt()) == pin.last().digitToInt()
    }

    data class Scenario(val label: String, val secondsPerAttempt: Double, val lockoutEvery: Int, val lockoutSeconds: Double)

    val scenarios = listOf(
        Scenario("Roteador sem bloqueio", 2.0, 0, 0.0),
        Scenario("Bloqueio de 60 s a cada 3 tentativas", 2.0, 3, 60.0),
        Scenario("Bloqueio de 5 min a cada 5 tentativas", 2.0, 5, 300.0),
    )

    fun worstCaseSeconds(s: Scenario): Double {
        val base = WORST_CASE_ATTEMPTS * s.secondsPerAttempt
        val lock = if (s.lockoutEvery > 0) (WORST_CASE_ATTEMPTS / s.lockoutEvery) * s.lockoutSeconds else 0.0
        return base + lock
    }
}

data class DeauthAssessment(val resilience: Int, val severity: Severity, val summary: String, val details: List<String>)

/** Avaliação teórica (sem transmitir quadros) da resistência a desautenticação forjada. */
object DeauthResilience {
    fun assess(profile: SecurityProfile?): DeauthAssessment {
        if (profile == null) return DeauthAssessment(0, Severity.INFO, "Sem dados da rede conectada.", emptyList())
        val details = mutableListOf<String>()
        val (score, sev) = when {
            profile.pmfRequiredInferred -> {
                details += "PMF (802.11w) obrigatório: quadros de desautenticação/desassociação são autenticados e quadros forjados são descartados."
                details += "Ataques de interferência física (jamming) continuam possíveis, mas não revelam a senha."
                90 to Severity.INFO
            }
            profile.pmfCapable -> {
                details += "PMF anunciado como opcional: clientes compatíveis ficam protegidos, clientes antigos não."
                65 to Severity.LOW
            }
            profile.isOpen -> {
                details += "Rede aberta: além de desautenticação, o tráfego pode ser observado diretamente."
                5 to Severity.CRITICAL
            }
            else -> {
                details += "Sem PMF obrigatório: um atacante pode forjar desautenticações para derrubar clientes e forçar novo handshake WPA2."
                details += "O handshake capturado permite ataque de dicionário offline — a robustez passa a depender inteiramente da senha."
                30 to Severity.MEDIUM
            }
        }
        if (profile.transitionMode) details += "Modo de transição: clientes que caem para WPA2 voltam a ficar sem PMF obrigatório."
        val summary = when (sev) {
            Severity.INFO -> "Alta resistência"
            Severity.LOW -> "Resistência parcial"
            Severity.MEDIUM -> "Baixa resistência"
            else -> "Sem resistência"
        }
        return DeauthAssessment(score, sev, summary, details)
    }

    fun recommendation(primary: SecurityProtocol?): String =
        if (primary == SecurityProtocol.WPA3_PERSONAL || primary == SecurityProtocol.WPA3_ENTERPRISE) "Configuração adequada; mantenha PMF obrigatório."
        else "Ative WPA3 ou, no mínimo, PMF (802.11w) no roteador."
}
