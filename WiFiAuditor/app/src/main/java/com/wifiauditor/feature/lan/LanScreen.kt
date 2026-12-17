package com.wifiauditor.feature.lan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.net.PortCatalog
import com.wifiauditor.core.security.WifiFrequency
import com.wifiauditor.data.network.DiscoveredHost
import com.wifiauditor.data.repository.HostExposure
import com.wifiauditor.data.repository.TaskStatus
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.EmptyState
import com.wifiauditor.ui.components.InfoRow
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.components.SeverityPill
import com.wifiauditor.ui.formatTime
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberCyan
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.CyberOrange
import com.wifiauditor.ui.theme.CyberRed
import com.wifiauditor.ui.theme.MonoStyle
import com.wifiauditor.ui.theme.color

@Composable
fun LanScreen(vm: LanViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val net by vm.network.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(Unit) { if (net.status == TaskStatus.IDLE) vm.refreshInfo() }

    /** Exige confirmação de autorização antes de qualquer sondagem ativa. */
    val guarded: (() -> Unit) -> Unit = { action ->
        if (vm.isAuthorized()) action() else pendingAction = action
    }
    pendingAction?.let { action ->
        AuthorizationDialog(
            networkName = net.info?.ssid,
            onConfirm = { vm.confirmAuthorization(); pendingAction = null; action() },
            onDismiss = { pendingAction = null },
        )
    }

    AppScaffold(
        title = "Rede local",
        subtitle = net.info?.subnet?.let { "Sub-rede $it" },
        actions = { IconButton(onClick = { vm.refreshInfo() }) { Icon(Icons.Outlined.Refresh, "Atualizar") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf("Gateway e rede" to Icons.Outlined.Router, "Dispositivos" to Icons.Outlined.Devices, "Exposição" to Icons.Outlined.Lan)
                    .forEachIndexed { i, (label, icon) ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label, maxLines = 1) }, icon = { Icon(icon, null) })
                    }
            }
            when (tab) {
                0 -> NetworkInfoTab(vm)
                1 -> DevicesTab(vm, guarded)
                else -> ExposureTab(vm, guarded)
            }
        }
    }
}

@Composable
private fun NetworkInfoTab(vm: LanViewModel) {
    val state by vm.network.collectAsStateWithLifecycle()
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val info = state.info
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.status == TaskStatus.RUNNING) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.error?.let { item { NoticeBanner(it, color = CyberRed) } }
        if (info == null || !info.connectedToWifi) {
            item { EmptyState(Icons.Outlined.Wifi, "Sem conexão Wi-Fi", "Conecte-se à rede que deseja auditar para ver gateway, DNS e endereçamento.") }
            return@LazyColumn
        }
        item {
            SectionCard(title = "Gateway", icon = Icons.Outlined.Router) {
                InfoRow("Endereço do gateway", info.gateway, mono = true)
                InfoRow("Servidor DHCP", info.dhcpServer, mono = true)
                InfoRow("Interface", info.interfaceName, mono = true)
                InfoRow("BSSID do AP", info.bssid, mono = true)
            }
        }
        item {
            SectionCard(title = "Endereçamento", icon = Icons.Outlined.Hub) {
                InfoRow("IPv4 deste aparelho", info.ipAddress, mono = true)
                InfoRow("Máscara", info.netmask?.let { "$it (/${info.prefixLength})" }, mono = true)
                InfoRow("Sub-rede", info.subnet, mono = true)
                InfoRow("IPv6", info.ipv6Addresses.joinToString("\n").ifBlank { "Não configurado" }, mono = true)
                InfoRow("MTU", info.mtu?.toString())
            }
        }
        item {
            SectionCard(title = "DNS", icon = Icons.Outlined.Dns) {
                InfoRow("Servidores", info.dnsServers.joinToString("\n").ifBlank { null }, mono = true)
                InfoRow("DNS privado (DoT)", when (info.privateDnsActive) { true -> "Ativo"; false -> "Inativo"; null -> "Indisponível (Android < 9)" })
                info.privateDnsServer?.let { InfoRow("Servidor DoT", it, mono = true) }
                InfoRow("Domínios de busca", info.searchDomains)
            }
        }
        item {
            val profile = remember(wifi, info) { vm.connectedProfile() }
            SectionCard(title = "Enlace Wi-Fi", icon = Icons.Outlined.Wifi) {
                InfoRow("SSID", info.ssid ?: "Oculto pelo sistema")
                InfoRow("Segurança", profile?.primary?.label ?: info.currentSecurity?.label ?: "Não determinada")
                InfoRow("Padrão", info.wifiStandard)
                InfoRow("Frequência", info.frequencyMhz?.let { "$it MHz · ${WifiFrequency.band(it).label} · canal ${WifiFrequency.channel(it)}" })
                InfoRow("Sinal", info.rssi?.let { "$it dBm (${WifiFrequency.signalLabel(it)})" })
                InfoRow("Velocidade do enlace", info.linkSpeedMbps?.let { "$it Mbps" })
                if (info.txLinkSpeedMbps != null || info.rxLinkSpeedMbps != null) InfoRow("TX / RX", "${info.txLinkSpeedMbps ?: "?"} / ${info.rxLinkSpeedMbps ?: "?"} Mbps")
                InfoRow("Internet validada", when (info.validated) { true -> "Sim"; false -> "Não"; null -> "—" })
                InfoRow("Portal cativo", if (info.captivePortal) "Detectado" else "Não")
                InfoRow("Rede tarifada", when (info.metered) { true -> "Sim"; false -> "Não"; null -> "—" })
                InfoRow("SSID oculto", if (info.hiddenSsid) "Sim" else "Não")
            }
        }
        item {
            Text("Atualizado às ${formatTime(info.timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DevicesTab(vm: LanViewModel, guarded: (() -> Unit) -> Unit) {
    val state by vm.devices.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(title = "Descoberta de dispositivos", icon = Icons.Outlined.Devices) {
                Text(
                    "Sonda cada endereço da sub-rede (até /24) com ICMP e conexões TCP. Um host que aceita ou recusa a conexão é considerado ativo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                if (state.status == TaskStatus.RUNNING) {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("${state.scanned}/${state.total} endereços · ${state.hosts.size} ativos", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.cancelDevices() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Stop, null); Spacer(Modifier.width(6.dp)); Text("Cancelar")
                    }
                } else {
                    Button(onClick = { guarded { vm.scanDevices() } }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.status == TaskStatus.DONE) "Escanear novamente" else "Escanear rede local")
                    }
                }
            }
        }
        state.error?.let { item { NoticeBanner(it, color = if (state.status == TaskStatus.ERROR) CyberRed else CyberAmber) } }
        if (state.status == TaskStatus.DONE && !state.arpAvailable) {
            item { NoticeBanner("A partir do Android 10 o sistema bloqueia a leitura da tabela ARP, por isso endereços MAC e fabricantes não são exibidos.") }
        }
        items(state.hosts) { host -> HostRow(host) }
        if (state.status == TaskStatus.DONE && state.hosts.size <= 1) {
            item { NoticeBanner("Poucos dispositivos responderam. Redes com isolamento de clientes (AP isolation) ou firewalls nos dispositivos impedem a descoberta.", color = CyberAmber) }
        }
    }
}

@Composable
private fun HostRow(host: DiscoveredHost) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when { host.isGateway -> Icons.Outlined.Router; host.isSelf -> Icons.Outlined.PhoneAndroid; else -> Icons.Outlined.Devices },
                null, tint = if (host.isGateway) CyberGreen else CyberCyan, modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(host.ip, style = MonoStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize))
                Text(host.hostname ?: "Nome não resolvido", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                host.mac?.let { Text(it, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (host.respondingPorts.isNotEmpty()) {
                    Text("Portas: " + host.respondingPorts.joinToString { p -> "$p (${PortCatalog.find(p)?.service ?: "?"})" }, style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                when {
                    host.isGateway -> Pill("Gateway", CyberGreen)
                    host.isSelf -> Pill("Este aparelho", CyberCyan)
                }
                host.latencyMs?.takeIf { !host.isSelf }?.let { Text("${it} ms · ${host.method}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun ExposureTab(vm: LanViewModel, guarded: (() -> Unit) -> Unit) {
    val state by vm.exposure.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(title = "Serviços expostos", icon = Icons.Outlined.Lan) {
                Text(
                    "Verifica ${PortCatalog.ports.size} portas TCP sensíveis (Telnet, FTP, SMB, RDP, ADB, TR-069…) no gateway" +
                        (if (devices.hosts.size > 1) " e nos ${devices.hosts.size - 1} dispositivos descobertos" else " (rode a descoberta de dispositivos para incluir os demais hosts)") +
                        ", além de anúncios UPnP/SSDP e do painel web do roteador.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                if (state.status == TaskStatus.RUNNING) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(state.progressLabel ?: "Verificando…", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.cancelExposure() }, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
                } else {
                    Button(onClick = { guarded { vm.scanExposure() } }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.status == TaskStatus.DONE) "Verificar novamente" else "Verificar exposição")
                    }
                }
            }
        }
        state.error?.let { item { NoticeBanner(it, color = CyberRed) } }
        if (state.status == TaskStatus.DONE) {
            item {
                SectionCard(title = "Verificações do roteador", icon = Icons.Outlined.Router) {
                    CheckLine("Painel web somente via HTTP", when (state.gatewayHttpOnly) { true -> false; false -> true; null -> null },
                        if (state.gatewayHttpOnly == null) "Nenhuma interface HTTP encontrada no gateway" else null)
                    val gw = state.hosts.firstOrNull { it.isGateway }
                    val gwPorts = gw?.openPorts?.map { it.port }?.toSet().orEmpty()
                    CheckLine("Telnet (23) fechado", 23 !in gwPorts)
                    CheckLine("FTP (21) fechado", 21 !in gwPorts)
                    CheckLine("TR-069 (7547) fechado na LAN", 7547 !in gwPorts)
                    CheckLine("UPnP IGD desativado", state.upnp.none { it.isInternetGateway })
                    CheckLine("Autenticação Basic sem TLS", gw?.http?.none { it.basicAuthOverHttp } ?: true)
                }
            }
            items(state.hosts) { HostExposureCard(it) }
            if (state.upnp.isNotEmpty()) {
                item {
                    SectionCard(title = "Dispositivos UPnP/SSDP (${state.upnp.size})", icon = Icons.Outlined.Hub) {
                        state.upnp.forEachIndexed { i, d ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(d.address, style = MonoStyle)
                                    Text(d.server ?: "Servidor não informado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    d.searchTarget?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                if (d.isInternetGateway) Pill("IGD", CyberOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckLine(label: String, ok: Boolean?, note: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        when (ok) {
            true -> Pill("OK", CyberGreen)
            false -> Pill("Falha", CyberRed)
            null -> Pill("N/A", MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HostExposureCard(h: HostExposure) {
    SectionCard(title = if (h.isGateway) "Gateway ${h.host}" else h.host, icon = if (h.isGateway) Icons.Outlined.Router else Icons.Outlined.Devices) {
        h.hostname?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (h.openPorts.isEmpty()) Text("Nenhuma porta do catálogo aberta.", style = MaterialTheme.typography.bodyMedium, color = CyberGreen)
        h.openPorts.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
            val info = p.info
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${p.port}/tcp · ${info?.service ?: "desconhecido"}", style = MaterialTheme.typography.titleSmall)
                    info?.let { Text(it.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    p.banner?.let { Text(it, style = MonoStyle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                Spacer(Modifier.width(8.dp))
                SeverityPill(info?.risk ?: Severity.INFO)
            }
        }
        h.http.filter { it.title != null || it.server != null }.forEach {
            Spacer(Modifier.height(6.dp))
            Text("HTTP :${it.port} → ${it.statusCode ?: "?"} ${it.title ?: ""} ${it.server?.let { s -> "($s)" } ?: ""}".trim(),
                style = MaterialTheme.typography.labelSmall, color = Severity.LOW.color())
        }
    }
}
