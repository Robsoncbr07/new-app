package com.wifiauditor.feature.networks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.wifiauditor.core.security.AccessPoint
import com.wifiauditor.core.security.NetworkRiskEvaluator
import com.wifiauditor.core.security.WifiFrequency
import com.wifiauditor.data.repository.TaskStatus
import com.wifiauditor.permissions.PermissionRequirementsCard
import com.wifiauditor.permissions.rememberWifiPermissionStatus
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.EmptyState
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.SignalBars
import com.wifiauditor.ui.formatTime
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.CyberOrange
import com.wifiauditor.ui.theme.MonoStyle
import com.wifiauditor.ui.theme.Navy700
import com.wifiauditor.ui.theme.color
import com.wifiauditor.ui.theme.scoreColor

@Composable
fun NetworksScreen(onOpenNetwork: (String) -> Unit, vm: NetworksViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val net by vm.network.collectAsStateWithLifecycle()
    val permissions = rememberWifiPermissionStatus(onGranted = { vm.scan() })
    var filter by rememberSaveable { mutableStateOf(NetworkFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(NetworkSort.SIGNAL) }
    var sortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(permissions.ready) {
        if (permissions.ready && wifi.status == TaskStatus.IDLE) vm.scan()
    }

    AppScaffold(
        title = "Redes Wi-Fi",
        subtitle = wifi.lastScanMillis?.let { "${wifi.networks.size} redes · ${formatTime(it)}" + if (!wifi.fresh) " (cache)" else "" },
        actions = {
            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, "Ordenar") }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                NetworkSort.entries.forEach {
                    DropdownMenuItem(text = { Text("Ordenar por ${it.label.lowercase()}") }, onClick = { sort = it; sortMenu = false })
                }
            }
            IconButton(onClick = { vm.scan() }, enabled = permissions.granted && wifi.status != TaskStatus.RUNNING) {
                Icon(Icons.Outlined.Radar, "Escanear")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (wifi.status == TaskStatus.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
            }
            val list = remember(wifi.networks, filter, sort) { NetworksViewModel.apply(wifi.networks, filter, sort) }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!permissions.ready) item { PermissionRequirementsCard(permissions) }
                wifi.message?.let { msg ->
                    item { NoticeBanner(msg, color = if (wifi.status == TaskStatus.ERROR) MaterialTheme.colorScheme.error else CyberAmber) }
                }
                if (list.isEmpty() && wifi.status != TaskStatus.RUNNING && permissions.ready) {
                    item {
                        EmptyState(
                            Icons.Outlined.WifiFind,
                            if (wifi.networks.isEmpty()) "Nenhuma rede listada" else "Nenhuma rede neste filtro",
                            "Toque no radar para escanear. O Android limita a 4 escaneamentos a cada 2 minutos.",
                        )
                    }
                }
                items(list) { ap ->
                    NetworkRow(ap, connected = net.info?.bssid?.equals(ap.bssid, ignoreCase = true) == true, onClick = { onOpenNetwork(ap.bssid) })
                }
            }
        }
    }
}

@Composable
private fun NetworkRow(ap: AccessPoint, connected: Boolean, onClick: () -> Unit) {
    val risk = remember(ap) { NetworkRiskEvaluator.evaluate(ap) }
    val quality = WifiFrequency.signalQuality(ap.rssi)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Navy700),
        border = if (connected) CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CyberGreen)) else CardDefaults.outlinedCardBorder(),
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
                SignalBars(quality, scoreColor(quality))
                Spacer(Modifier.height(4.dp))
                Text("${ap.rssi} dBm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ap.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (connected) { Spacer(Modifier.width(6.dp)); Pill("conectada", CyberGreen) }
                }
                Text(ap.bssid, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(ap.profile.primary.label, ap.profile.primary.color())
                    Pill("${ap.band.label} · ${ap.channel}", MaterialTheme.colorScheme.secondary)
                    if (ap.profile.wpsEnabled) Pill("WPS", CyberOrange)
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(risk.score.toString(), style = MaterialTheme.typography.titleLarge, color = scoreColor(risk.score))
                Text("score", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
