package com.wifiauditor.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.ShieldMoon
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.security.WifiFrequency
import com.wifiauditor.data.repository.TaskStatus
import com.wifiauditor.feature.lan.AuthorizationDialog
import com.wifiauditor.permissions.PermissionRequirementsCard
import com.wifiauditor.permissions.rememberWifiPermissionStatus
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.BarEntry
import com.wifiauditor.ui.components.BarChart
import com.wifiauditor.ui.components.ChartSlice
import com.wifiauditor.ui.components.DonutChart
import com.wifiauditor.ui.components.InfoRow
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.ScoreGauge
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.components.SeverityPill
import com.wifiauditor.ui.components.SignalBars
import com.wifiauditor.ui.components.StackedBar
import com.wifiauditor.ui.components.StatTile
import com.wifiauditor.ui.formatTime
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberCyan
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.CyberOrange
import com.wifiauditor.ui.theme.CyberRed
import com.wifiauditor.ui.theme.CyberViolet
import com.wifiauditor.ui.theme.color
import com.wifiauditor.ui.theme.scoreColor

@Composable
fun DashboardScreen(
    onOpenReport: () -> Unit,
    onOpenNetworks: () -> Unit,
    onOpenLan: () -> Unit,
    vm: DashboardViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val audit by vm.audit.collectAsStateWithLifecycle()
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val net by vm.network.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val exposure by vm.exposure.collectAsStateWithLifecycle()
    val permissions = rememberWifiPermissionStatus(onGranted = { vm.refresh() })
    var showAuthDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (net.status == TaskStatus.IDLE) vm.refresh()
    }

    val busy = vm.isBusy(wifi, devices, exposure, net)
    val hasData = net.info?.connectedToWifi == true || wifi.networks.isNotEmpty()

    if (showAuthDialog) {
        AuthorizationDialog(
            networkName = net.info?.ssid,
            onConfirm = { vm.confirmAuthorization(); showAuthDialog = false; vm.runFullAudit() },
            onDismiss = { showAuthDialog = false; vm.runFullAudit() },
        )
    }

    AppScaffold(
        title = "WiFiAuditor",
        subtitle = "Auditoria de segurança da sua rede",
        actions = {
            IconButton(onClick = { vm.refresh() }, enabled = !busy) { Icon(Icons.Outlined.Refresh, "Atualizar") }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!permissions.ready) PermissionRequirementsCard(permissions)

            // Pontuação
            SectionCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val label = when {
                        !hasData -> "sem dados"
                        audit.score >= 85 -> "Seguro"
                        audit.score >= 70 -> "Bom"
                        audit.score >= 50 -> "Atenção"
                        audit.score >= 30 -> "Vulnerável"
                        else -> "Crítico"
                    }
                    ScoreGauge(score = if (hasData) audit.score else 0, grade = if (hasData) audit.grade else "—", label = label)
                    Spacer(Modifier.height(12.dp))
                    StackedBar(Severity.entries.filter { it != Severity.INFO }.map { ChartSlice(it.label, audit.count(it).toFloat(), it.color()) })
                    Spacer(Modifier.height(8.dp))
                    com.wifiauditor.ui.components.PillRow {
                        for (s in listOf(Severity.CRITICAL, Severity.HIGH, Severity.MEDIUM, Severity.LOW)) {
                            Pill("${audit.count(s)} ${s.label.lowercase()}", s.color())
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { if (vm.isAuthorized()) vm.runFullAudit() else showAuthDialog = true },
                        enabled = !busy && permissions.granted,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(progressLabel(wifi.status, devices.status, exposure.status, devices.scanned, devices.total))
                        } else {
                            Icon(Icons.Outlined.Security, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Executar auditoria completa")
                        }
                    }
                }
            }

            // Indicadores
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Redes próximas", wifi.networks.size.toString(), Icons.Outlined.Wifi, CyberCyan, Modifier.weight(1f).fillMaxHeight(),
                    caption = wifi.lastScanMillis?.let { "às " + formatTime(it) })
                StatTile("Dispositivos", if (devices.status == TaskStatus.IDLE) "—" else devices.hosts.size.toString(), Icons.Outlined.Devices, CyberGreen, Modifier.weight(1f).fillMaxHeight(),
                    caption = if (devices.status == TaskStatus.RUNNING) "${(devices.progress * 100).toInt()}%" else null)
            }
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val openPorts = exposure.hosts.sumOf { it.openPorts.size }
                StatTile("Serviços expostos", if (exposure.status == TaskStatus.IDLE) "—" else openPorts.toString(), Icons.Outlined.Lan, CyberAmber, Modifier.weight(1f).fillMaxHeight())
                val severe = audit.count(Severity.CRITICAL) + audit.count(Severity.HIGH)
                StatTile("Achados graves", severe.toString(), Icons.Outlined.BugReport, if (severe > 0) CyberRed else CyberGreen, Modifier.weight(1f).fillMaxHeight())
            }

            // Rede conectada
            ConnectedNetworkCard(vm, onOpenLan)

            // Gráficos
            val dist = DashboardViewModel.distribution(wifi)
            SectionCard(title = "Segurança das redes próximas", icon = Icons.Outlined.PieChart, action = {
                Text("Ver todas", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onOpenNetworks))
            }) {
                if (wifi.networks.isEmpty()) {
                    Text("Execute um escaneamento para ver a distribuição.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    DonutChart(
                        listOf(
                            ChartSlice("WPA3", dist.wpa3.toFloat(), CyberGreen),
                            ChartSlice("WPA2", dist.wpa2.toFloat(), CyberViolet),
                            ChartSlice("WPA/WEP/outros", dist.legacy.toFloat(), CyberOrange),
                            ChartSlice("Abertas/OWE", dist.open.toFloat(), CyberRed),
                        ),
                        centerText = wifi.networks.size.toString(),
                    )
                }
            }

            val occupancy = DashboardViewModel.channelOccupancy(wifi)
            val myChannel = net.info?.frequencyMhz?.let { WifiFrequency.channel(it) }
            SectionCard(title = "Ocupação de canais · 2,4 GHz", icon = Icons.Outlined.SignalCellularAlt) {
                BarChart(occupancy.map { (ch, n) -> BarEntry(ch.toString(), n.toFloat(), if (ch == myChannel) CyberGreen else CyberCyan, highlight = ch == myChannel) })
                Spacer(Modifier.height(6.dp))
                Text(
                    "Canais 1, 6 e 11 não se sobrepõem. Em verde: canal da sua conexão (se em 2,4 GHz).",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Principais achados
            SectionCard(title = "Principais achados", icon = Icons.Outlined.ShieldMoon, action = {
                Text("Relatório", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onOpenReport))
            }) {
                val top = audit.findings.filter { it.severity != Severity.INFO }.take(4)
                if (top.isEmpty()) {
                    Text(if (hasData) "Nenhuma vulnerabilidade relevante encontrada até agora." else "Nenhum dado coletado ainda.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                top.forEachIndexed { i, f ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(Modifier.fillMaxWidth().clickable(onClick = onOpenReport), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(f.category.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        SeverityPill(f.severity)
                    }
                }
            }

            NoticeBanner("Use o WiFiAuditor apenas em redes próprias ou com autorização expressa. Nenhuma ação ofensiva é executada: o app não captura handshakes, não envia desautenticações e não armazena senhas.")
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun progressLabel(w: TaskStatus, d: TaskStatus, e: TaskStatus, scanned: Int, total: Int) = when {
    w == TaskStatus.RUNNING -> "Escaneando redes Wi-Fi…"
    d == TaskStatus.RUNNING -> "Mapeando dispositivos $scanned/$total…"
    e == TaskStatus.RUNNING -> "Verificando serviços expostos…"
    else -> "Coletando informações…"
}

@Composable
private fun ConnectedNetworkCard(vm: DashboardViewModel, onOpenLan: () -> Unit) {
    val net by vm.network.collectAsStateWithLifecycle()
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val info = net.info
    SectionCard(title = "Rede conectada", icon = Icons.Outlined.Router, action = {
        IconButton(onClick = onOpenLan) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Detalhes da rede") }
    }) {
        when {
            net.status == TaskStatus.RUNNING && info == null -> CircularProgressIndicator(Modifier.size(24.dp))
            info == null || !info.connectedToWifi -> Text(
                if (info?.wifiEnabled == false) "Wi-Fi desligado." else "Não conectado a uma rede Wi-Fi.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                val profile = remember(wifi, info) { vm.connectedProfile() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(info.ssid ?: "SSID oculto pelo sistema", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        info.bssid?.let { Text(it, style = com.wifiauditor.ui.theme.MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    info.rssi?.let { SignalBars(WifiFrequency.signalQuality(it), scoreColor(WifiFrequency.signalQuality(it))) }
                }
                Spacer(Modifier.height(8.dp))
                com.wifiauditor.ui.components.PillRow {
                    profile?.let { Pill(it.primary.label, it.primary.color()) } ?: Pill("Segurança ?", CyberAmber)
                    info.frequencyMhz?.let { Pill(WifiFrequency.band(it).label + " · canal " + WifiFrequency.channel(it), CyberCyan) }
                    if (profile?.wpsEnabled == true) Pill("WPS", CyberOrange)
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Endereço IP", info.ipAddress?.let { "$it/${info.prefixLength}" }, mono = true)
                InfoRow("Gateway", info.gateway, mono = true)
                InfoRow("Sinal", info.rssi?.let { "$it dBm · ${WifiFrequency.signalLabel(it)}" })
                InfoRow("DNS privado", when (info.privateDnsActive) { true -> "Ativo"; false -> "Inativo"; null -> "Indisponível" })
                if (info.ssidRedacted) {
                    Spacer(Modifier.height(6.dp))
                    Text("O Android ocultou o SSID/BSSID: conceda a permissão de localização e ative a localização.",
                        style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                }
            }
        }
    }
}
