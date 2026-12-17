package com.wifiauditor.data.wordlist

import android.content.Context
import java.io.BufferedReader
import java.util.zip.GZIPInputStream

/**
 * Lista de senhas vazadas embutida (assets/wordlist.txt.gz), lida por streaming para
 * não carregar ~1,2 milhão de linhas na memória. Usada somente para comparar, no
 * aparelho, a senha que o usuário digita.
 */
class Wordlist(context: Context) {
    private val assets = context.applicationContext.assets

    val count: Long = COUNT

    /** Nova sequência a cada chamada; o chamador percorre uma vez e a fecha. */
    fun sequence(): Sequence<String> = sequence {
        reader().use { br ->
            while (true) {
                val line = br.readLine() ?: break
                if (line.isNotEmpty()) yield(line)
            }
        }
    }

    private fun reader(): BufferedReader =
        GZIPInputStream(assets.open(ASSET)).bufferedReader(Charsets.UTF_8)

    companion object {
        private const val ASSET = "wordlist.txt.gz"
        const val COUNT = 1_200_000L
    }
}
