package com.wifiauditor.data.network

import com.wifiauditor.core.net.ArpTableParser
import com.wifiauditor.core.net.Ipv4
import com.wifiauditor.core.net.OpenPort
import com.wifiauditor.core.net.PortCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

data class DiscoveredHost(
    val ip: String,
    val hostname: String?,
    val mac: String?,
    val respondingPorts: List<Int>,
    val latencyMs: Long?,
    val isGateway: Boolean,
    val isSelf: Boolean,
    val method: String,
)

data class HttpProbe(
    val port: Int,
    val statusCode: Int?,
    val server: String?,
    val title: String?,
    val redirectsToHttps: Boolean,
    val basicAuthOverHttp: Boolean,
)

private enum class Probe { OPEN, REFUSED, NO_RESPONSE }

/**
 * Descoberta de dispositivos e verificação de serviços na rede local.
 *
 * Usa apenas conexões TCP comuns (sem pacotes forjados): uma conexão aceita ou
 * recusada (RST) indica que o host existe. Limitações do Android:
 *  - ICMP bruto não está disponível; `isReachable` usa o socket de ping quando permitido.
 *  - Desde o Android 10 a tabela ARP (/proc/net/arp) não pode ser lida, então o MAC pode ficar indisponível.
 */
class LanScanner {

    suspend fun discover(
        selfIp: String,
        prefixLength: Int,
        gateway: String?,
        concurrency: Int = 64,
        onProgress: (done: Int, total: Int) -> Unit,
        onHostFound: (DiscoveredHost) -> Unit,
    ): List<DiscoveredHost> = withContext(Dispatchers.IO) {
        require(Ipv4.isPrivate(selfIp)) { "O endereço $selfIp não é privado; a varredura é restrita a redes locais." }
        val targets = Ipv4.hostsToScan(selfIp, prefixLength)
        val total = targets.size
        val done = AtomicInteger(0)
        val semaphore = Semaphore(concurrency)
        val found = coroutineScope {
            targets.map { ip ->
                async {
                    semaphore.withPermit {
                        coroutineContext.ensureActive()
                        val host = probeHost(ip, gateway)
                        onProgress(done.incrementAndGet(), total)
                        host?.also(onHostFound)
                    }
                }
            }.awaitAll().filterNotNull()
        }
        val arp = readArpTable()
        val self = DiscoveredHost(selfIp, "Este aparelho", null, emptyList(), 0, false, true, "local")
        (found.map { h -> h.copy(mac = arp[h.ip] ?: h.mac) } + self)
            .sortedBy { Ipv4.sortKey(it.ip) }
    }

    private suspend fun probeHost(ip: String, gateway: String?): DiscoveredHost? {
        val start = System.nanoTime()
        val addr = InetAddress.getByName(ip)
        val responding = mutableListOf<Int>()
        var alive = false
        var method = ""
        if (runCatching { addr.isReachable(350) }.getOrDefault(false)) {
            alive = true; method = "ICMP"
        }
        if (!alive || ip == gateway) {
            for (port in PortCatalog.discoveryPorts) {
                coroutineContext.ensureActive()
                when (tcpProbe(ip, port, 250)) {
                    Probe.OPEN -> { alive = true; responding += port; method = method.ifEmpty { "TCP $port" } }
                    Probe.REFUSED -> { alive = true; method = method.ifEmpty { "TCP RST $port" } }
                    Probe.NO_RESPONSE -> Unit
                }
                if (alive && responding.isNotEmpty()) break
            }
        }
        if (!alive) return null
        val latency = (System.nanoTime() - start) / 1_000_000
        val hostname = reverseDns(addr)
        return DiscoveredHost(ip, hostname, null, responding, latency, ip == gateway, false, method)
    }

    private fun tcpProbe(ip: String, port: Int, timeoutMs: Int): Probe = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), timeoutMs) }
        Probe.OPEN
    } catch (e: ConnectException) {
        if (e.message?.contains("ECONNREFUSED") == true || e.message?.contains("refused", ignoreCase = true) == true) Probe.REFUSED else Probe.NO_RESPONSE
    } catch (_: Exception) {
        Probe.NO_RESPONSE
    }

    private suspend fun reverseDns(addr: InetAddress): String? = withTimeoutOrNull(1_500) {
        runCatching { addr.canonicalHostName }.getOrNull()?.takeIf { it != addr.hostAddress }
    }

    /** Tabela ARP do kernel; vazia no Android 10+ (acesso bloqueado pelo SELinux). */
    fun readArpTable(): Map<String, String> = runCatching {
        ArpTableParser.parse(File("/proc/net/arp").readText()).associate { it.ip to it.mac }
    }.getOrDefault(emptyMap())

    /** Verifica as portas do catálogo em um host da LAN e coleta banners quando disponíveis. */
    suspend fun scanPorts(ip: String, ports: List<Int> = PortCatalog.ports.map { it.port }, timeoutMs: Int = 700): List<OpenPort> =
        withContext(Dispatchers.IO) {
            require(Ipv4.isPrivate(ip)) { "Somente endereços privados podem ser verificados." }
            val sem = Semaphore(16)
            ports.map { port ->
                async { sem.withPermit { if (tcpProbe(ip, port, timeoutMs) == Probe.OPEN) port else null } }
            }.awaitAll().filterNotNull().map { port -> OpenPort(port, grabBanner(ip, port)) }
        }

    private fun grabBanner(ip: String, port: Int): String? {
        if (port in setOf(80, 8080, 5000, 7547, 443, 8443)) return null // tratados pelo probe HTTP
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, port), 800)
                s.soTimeout = 900
                val buf = ByteArray(256)
                val n = s.getInputStream().read(buf)
                if (n > 0) String(buf, 0, n, Charsets.ISO_8859_1).filter { it.code in 32..126 || it == '\n' }.trim().take(160).ifBlank { null } else null
            }
        } catch (_: SocketTimeoutException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Requisição HTTP simples à interface web (ex.: painel do roteador) para avaliar exposição. */
    suspend fun probeHttp(ip: String, port: Int): HttpProbe? = withContext(Dispatchers.IO) {
        require(Ipv4.isPrivate(ip)) { "Somente endereços privados podem ser verificados." }
        val scheme = if (port == 443 || port == 8443) "https" else "http"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$scheme://$ip:$port/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 1_500
                readTimeout = 2_000
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "WiFiAuditor/1.0 (auditoria local)")
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty()
            val auth = conn.getHeaderField("WWW-Authenticate").orEmpty()
            val body = runCatching {
                (if (code >= 400) conn.errorStream else conn.inputStream)?.use { s ->
                    val buf = ByteArray(8192)
                    val n = s.read(buf)
                    if (n > 0) String(buf, 0, n, Charsets.UTF_8) else ""
                }
            }.getOrNull().orEmpty()
            val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(body)?.groupValues?.get(1)?.trim()?.take(80)
            HttpProbe(
                port = port,
                statusCode = code,
                server = conn.getHeaderField("Server"),
                title = title?.ifBlank { null },
                redirectsToHttps = location.startsWith("https", ignoreCase = true),
                basicAuthOverHttp = scheme == "http" && auth.startsWith("Basic", ignoreCase = true),
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
