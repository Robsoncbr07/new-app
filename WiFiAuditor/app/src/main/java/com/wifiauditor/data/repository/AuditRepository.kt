package com.wifiauditor.data.repository

import com.wifiauditor.core.audit.AuditEngine
import com.wifiauditor.core.audit.AuditInput
import com.wifiauditor.core.audit.AuditResult
import com.wifiauditor.core.audit.ConnectionSnapshot
import com.wifiauditor.core.audit.HostServices
import com.wifiauditor.core.audit.UpnpDevice
import com.wifiauditor.core.net.Ipv4
import com.wifiauditor.core.net.OpenPort
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.CapabilitiesParser
import com.wifiauditor.core.security.SecurityProfile
import com.wifiauditor.core.security.WifiBand
import com.wifiauditor.core.security.WifiFrequency
import com.wifiauditor.data.network.DiscoveredHost
import com.wifiauditor.data.network.HttpProbe
import com.wifiauditor.data.network.LanScanner
import com.wifiauditor.data.network.NetworkInfo
import com.wifiauditor.data.network.NetworkInfoProvider
import com.wifiauditor.data.network.SsdpDiscovery
import com.wifiauditor.data.network.syntheticCapabilities
import com.wifiauditor.data.wifi.WifiScanException
import com.wifiauditor.data.wifi.WifiScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.coroutines.cancellation.CancellationException

enum class TaskStatus { IDLE, RUNNING, DONE, ERROR }

data class WifiScanState(
    val networks: List<AccessPoint> = emptyList(),
    val status: TaskStatus = TaskStatus.IDLE,
    val message: String? = null,
    val lastScanMillis: Long? = null,
    val fresh: Boolean = false,
)

data class NetworkInfoState(
    val info: NetworkInfo? = null,
    val status: TaskStatus = TaskStatus.IDLE,
    val error: String? = null,
)

data class DeviceScanState(
    val hosts: List<DiscoveredHost> = emptyList(),
    val status: TaskStatus = TaskStatus.IDLE,
    val progress: Float = 0f,
    val scanned: Int = 0,
    val total: Int = 0,
    val error: String? = null,
    val arpAvailable: Boolean = false,
    val lastScanMillis: Long? = null,
)

data class HostExposure(val host: String, val isGateway: Boolean, val openPorts: List<OpenPort>, val http: List<HttpProbe>, val hostname: String?)

data class ExposureState(
    val hosts: List<HostExposure> = emptyList(),
    val upnp: List<UpnpDevice> = emptyList(),
    val status: TaskStatus = TaskStatus.IDLE,
    val progressLabel: String? = null,
    val error: String? = null,
    val gatewayHttpOnly: Boolean? = null,
    val lastScanMillis: Long? = null,
)

/**
 * Fonte única de verdade da auditoria. Mantém apenas dados em memória (nada é persistido)
 * e executa as tarefas no escopo da aplicação, para que continuem ao trocar de tela.
 */
class AuditRepository(
    private val wifiScanner: WifiScanner,
    private val networkInfoProvider: NetworkInfoProvider,
    private val lanScanner: LanScanner,
    private val ssdp: SsdpDiscovery,
    private val scope: CoroutineScope,
) {
    private val _wifi = MutableStateFlow(WifiScanState())
    val wifi: StateFlow<WifiScanState> = _wifi.asStateFlow()

    private val _network = MutableStateFlow(NetworkInfoState())
    val network: StateFlow<NetworkInfoState> = _network.asStateFlow()

    private val _devices = MutableStateFlow(DeviceScanState())
    val devices: StateFlow<DeviceScanState> = _devices.asStateFlow()

    private val _exposure = MutableStateFlow(ExposureState())
    val exposure: StateFlow<ExposureState> = _exposure.asStateFlow()

    /** Confirmação do usuário de que a rede atual é própria ou autorizada (válida por sessão e por rede). */
    private val _authorizedNetwork = MutableStateFlow<String?>(null)
    val authorizedNetwork: StateFlow<String?> = _authorizedNetwork.asStateFlow()

    private var wifiJob: Job? = null
    private var deviceJob: Job? = null
    private var exposureJob: Job? = null

    val audit: StateFlow<AuditResult> = combine(_wifi, _network, _devices, _exposure) { w, n, d, e ->
        AuditEngine.run(buildInput(w, n, d, e))
    }.stateIn(scope, SharingStarted.Eagerly, AuditEngine.run(AuditInput()))

    fun networkKey(info: NetworkInfo? = _network.value.info): String? =
        info?.let { it.bssid ?: it.gateway?.let { gw -> "gw:$gw" } }

    fun isAuthorized(): Boolean = networkKey() != null && _authorizedNetwork.value == networkKey()

    fun confirmAuthorization() {
        _authorizedNetwork.value = networkKey()
    }

    /** Segurança da rede conectada: usa o escaneamento (mais detalhado) ou o tipo informado pelo sistema. */
    fun connectedProfile(w: WifiScanState = _wifi.value, n: NetworkInfo? = _network.value.info): SecurityProfile? {
        if (n == null || !n.connectedToWifi) return null
        val fromScan = w.networks.firstOrNull { n.bssid != null && it.bssid.equals(n.bssid, ignoreCase = true) }
            ?: w.networks.firstOrNull { n.ssid != null && it.ssid == n.ssid }
        if (fromScan != null) return fromScan.profile
        return n.currentSecurity?.let { CapabilitiesParser.parse(it.syntheticCapabilities()) }
    }

    private fun buildInput(w: WifiScanState, n: NetworkInfoState, d: DeviceScanState, e: ExposureState): AuditInput {
        val info = n.info
        val connection = if (info != null && info.connectedToWifi) {
            ConnectionSnapshot(
                ssid = info.ssid,
                bssid = info.bssid,
                security = connectedProfile(w, info),
                band = info.frequencyMhz?.let { WifiFrequency.band(it) } ?: WifiBand.UNKNOWN,
                rssi = info.rssi,
                ipAddress = info.ipAddress,
                prefixLength = info.prefixLength,
                gateway = info.gateway,
                dnsServers = info.dnsServers,
                privateDnsActive = info.privateDnsActive,
                hiddenSsid = info.hiddenSsid,
                captivePortal = info.captivePortal,
                validatedInternet = info.validated ?: true,
            )
        } else null
        return AuditInput(
            connection = connection,
            nearby = w.networks,
            hosts = e.hosts.map { HostServices(it.host, it.isGateway, it.openPorts, it.hostname) },
            upnpDevices = e.upnp,
            gatewayAdminOverHttpOnly = e.gatewayHttpOnly,
            deviceCount = d.hosts.size.takeIf { d.status == TaskStatus.DONE },
        )
    }

    fun refreshNetworkInfo(): Job = scope.launch {
        _network.update { it.copy(status = TaskStatus.RUNNING, error = null) }
        try {
            val info = networkInfoProvider.load()
            _network.value = NetworkInfoState(info, TaskStatus.DONE)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _network.update { it.copy(status = TaskStatus.ERROR, error = t.message ?: "Falha ao ler informações de rede.") }
        }
    }

    fun scanWifi(): Job {
        wifiJob?.takeIf { it.isActive }?.let { return it }
        return scope.launch {
            _wifi.update { it.copy(status = TaskStatus.RUNNING, message = null) }
            try {
                val outcome = wifiScanner.scan()
                _wifi.value = WifiScanState(
                    networks = outcome.networks.sortedByDescending { it.rssi },
                    status = TaskStatus.DONE,
                    message = outcome.message ?: if (outcome.networks.isEmpty()) "Nenhuma rede encontrada. Verifique se a localização está ativada." else null,
                    lastScanMillis = System.currentTimeMillis(),
                    fresh = outcome.fresh,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: WifiScanException) {
                _wifi.update { it.copy(status = TaskStatus.ERROR, message = e.message) }
            } catch (t: Throwable) {
                _wifi.update { it.copy(status = TaskStatus.ERROR, message = "Erro inesperado no escaneamento: ${t.message}") }
            }
        }.also { wifiJob = it }
    }

    fun scanDevices(): Job {
        deviceJob?.takeIf { it.isActive }?.let { return it }
        return scope.launch {
            val info = ensureNetworkInfo()
            val ip = info?.ipAddress
            val prefix = info?.prefixLength
            if (info == null || !info.connectedToWifi || ip == null || prefix == null) {
                _devices.update { it.copy(status = TaskStatus.ERROR, error = "Conecte-se a uma rede Wi-Fi para escanear dispositivos.") }
                return@launch
            }
            if (!Ipv4.isPrivate(ip)) {
                _devices.update { it.copy(status = TaskStatus.ERROR, error = "O endereço $ip não é privado. A varredura só é permitida em redes locais.") }
                return@launch
            }
            _devices.value = DeviceScanState(status = TaskStatus.RUNNING)
            try {
                val hosts = lanScanner.discover(
                    selfIp = ip, prefixLength = prefix, gateway = info.gateway,
                    onProgress = { done, total ->
                        _devices.update { it.copy(scanned = done, total = total, progress = done.toFloat() / total.coerceAtLeast(1)) }
                    },
                    onHostFound = { host ->
                        _devices.update { s -> s.copy(hosts = (s.hosts + host).sortedBy { Ipv4.sortKey(it.ip) }) }
                    },
                )
                _devices.update {
                    it.copy(
                        hosts = hosts, status = TaskStatus.DONE, progress = 1f,
                        arpAvailable = hosts.any { h -> h.mac != null }, lastScanMillis = System.currentTimeMillis(),
                    )
                }
            } catch (ce: CancellationException) {
                _devices.update { it.copy(status = TaskStatus.IDLE, error = "Varredura cancelada.") }
                throw ce
            } catch (t: Throwable) {
                _devices.update { it.copy(status = TaskStatus.ERROR, error = t.message ?: "Falha na varredura de dispositivos.") }
            }
        }.also { deviceJob = it }
    }

    fun cancelDeviceScan() { deviceJob?.cancel() }

    fun scanExposure(): Job {
        exposureJob?.takeIf { it.isActive }?.let { return it }
        return scope.launch {
            val info = ensureNetworkInfo()
            val gateway = info?.gateway
            if (info == null || !info.connectedToWifi || gateway == null) {
                _exposure.update { it.copy(status = TaskStatus.ERROR, error = "Gateway não identificado. Conecte-se a uma rede Wi-Fi.") }
                return@launch
            }
            if (!Ipv4.isPrivate(gateway)) {
                _exposure.update { it.copy(status = TaskStatus.ERROR, error = "O gateway $gateway não é um endereço privado; verificação bloqueada.") }
                return@launch
            }
            _exposure.value = ExposureState(status = TaskStatus.RUNNING, progressLabel = "Descobrindo serviços UPnP/SSDP…")
            try {
                val upnp = ssdp.discover()
                _exposure.update { it.copy(upnp = upnp, progressLabel = "Verificando serviços do gateway $gateway…") }

                val targets = buildList {
                    add(gateway to true)
                    _devices.value.hosts.filter { !it.isSelf && !it.isGateway }.take(40).forEach { add(it.ip to false) }
                }
                val sem = Semaphore(6)
                val results = targets.map { (host, isGw) ->
                    async {
                        sem.withPermit {
                            val ports = lanScanner.scanPorts(host)
                            val http = ports.map { it.port }.filter { it in setOf(80, 8080, 443, 8443, 5000, 7547) }
                                .mapNotNull { lanScanner.probeHttp(host, it) }
                            val ports2 = ports.map { p ->
                                val probe = http.firstOrNull { it.port == p.port }
                                if (probe != null && p.banner == null) p.copy(banner = listOfNotNull(probe.server, probe.title).joinToString(" · ").ifBlank { null }) else p
                            }
                            _exposure.update { it.copy(progressLabel = "Verificado: $host") }
                            HostExposure(host, isGw, ports2, http, _devices.value.hosts.firstOrNull { it.ip == host }?.hostname)
                        }
                    }
                }.awaitAll()

                val gw = results.first()
                val gwPorts = gw.openPorts.map { it.port }.toSet()
                val httpOnly = if (80 in gwPorts || 8080 in gwPorts) {
                    val redirects = gw.http.any { it.redirectsToHttps }
                    !(redirects || 443 in gwPorts || 8443 in gwPorts)
                } else null

                _exposure.value = ExposureState(
                    hosts = results.filter { it.isGateway || it.openPorts.isNotEmpty() },
                    upnp = upnp,
                    status = TaskStatus.DONE,
                    gatewayHttpOnly = httpOnly,
                    lastScanMillis = System.currentTimeMillis(),
                )
            } catch (ce: CancellationException) {
                _exposure.update { it.copy(status = TaskStatus.IDLE, progressLabel = null) }
                throw ce
            } catch (t: Throwable) {
                _exposure.update { it.copy(status = TaskStatus.ERROR, error = t.message ?: "Falha na verificação de exposição.", progressLabel = null) }
            }
        }.also { exposureJob = it }
    }

    fun cancelExposureScan() { exposureJob?.cancel() }

    private suspend fun ensureNetworkInfo(): NetworkInfo? {
        if (_network.value.info == null || _network.value.status != TaskStatus.DONE) refreshNetworkInfo().join()
        return _network.value.info
    }

    /** Injeta um estado conhecido. Usado apenas por testes de interface (capturas de tela). */
    @androidx.annotation.VisibleForTesting
    fun seed(wifi: WifiScanState, network: NetworkInfoState, devices: DeviceScanState, exposure: ExposureState, authorize: Boolean = true) {
        _wifi.value = wifi
        _network.value = network
        _devices.value = devices
        _exposure.value = exposure
        if (authorize) confirmAuthorization()
    }

    /** Auditoria completa: informações de rede, Wi-Fi, dispositivos e exposição, nessa ordem. */
    fun runFullAudit(includeLan: Boolean): Job = scope.launch {
        refreshNetworkInfo().join()
        scanWifi().join()
        if (includeLan && isAuthorized()) {
            scanDevices().join()
            scanExposure().join()
        }
    }
}
