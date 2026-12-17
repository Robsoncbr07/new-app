package com.wifiauditor.feature.networks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifiauditor.core.security.NetworkRiskEvaluator
import com.wifiauditor.core.security.WifiFrequency
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.EmptyState
import com.wifiauditor.ui.components.InfoRow
import com.wifiauditor.ui.components.MeterBar
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.components.SeverityPill
import com.wifiauditor.ui.formatDateTime
import com.wifiauditor.ui.theme.MonoStyle
import com.wifiauditor.ui.theme.color
import com.wifiauditor.ui.theme.scoreColor

@Composable
fun NetworkDetailScreen(bssid: String, onBack: () -> Unit, vm: NetworksViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val ap = remember(wifi, bssid) { wifi.networks.firstOrNull { it.bssid == bssid } }

    AppScaffold(title = ap?.displayName ?: "Rede", subtitle = bssid, onBack = onBack) { padding ->
        if (ap == null) {
            EmptyState(Icons.Outlined.Info, "Rede não encontrada", "Ela pode ter saído do alcance no último escaneamento.", Modifier.padding(padding))
            return@AppScaffold
        }
        val profile = ap.profile
        val risk = remember(ap) { NetworkRiskEvaluator.evaluate(ap) }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(title = "Avaliação de segurança", icon = Icons.Outlined.Report) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${risk.score}", style = MaterialTheme.typography.headlineLarge, color = scoreColor(risk.score))
                    Text(" /100", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Pill(profile.primary.label, profile.primary.color())
                }
                Spacer(Modifier.height(8.dp))
                MeterBar(risk.score / 100f, scoreColor(risk.score))
                Spacer(Modifier.height(12.dp))
                if (risk.items.isEmpty()) Text("Nenhum problema identificado nas configurações anunciadas.", style = MaterialTheme.typography.bodyMedium)
                risk.items.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        SeverityPill(item.severity)
                    }
                }
            }

            SectionCard(title = "Configuração anunciada", icon = Icons.Outlined.Key) {
                InfoRow("Protocolo principal", profile.primary.label)
                InfoRow("Protocolos aceitos", profile.protocols.joinToString { it.label })
                InfoRow("Autenticação", profile.authMethods.joinToString { it.label })
                InfoRow("Cifras", profile.ciphers.joinToString { it.label }.ifBlank { "—" })
                InfoRow("Modo de transição WPA2/WPA3", if (profile.transitionMode) "Sim" else "Não")
                InfoRow("PMF (802.11w)", when {
                    profile.pmfRequiredInferred -> "Obrigatório"
                    profile.pmfCapable -> "Opcional"
                    else -> "Não anunciado"
                })
                InfoRow("WPS", if (profile.wpsEnabled) "Habilitado" else "Não anunciado")
                Spacer(Modifier.height(8.dp))
                Text("Capacidades brutas", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(profile.raw.ifBlank { "(vazio)" }, style = MonoStyle)
            }

            SectionCard(title = "Rádio", icon = Icons.Outlined.SettingsInputAntenna) {
                InfoRow("BSSID", ap.bssid, mono = true)
                InfoRow("Frequência", "${ap.frequencyMhz} MHz")
                InfoRow("Banda / canal", "${ap.band.label} · canal ${ap.channel}")
                InfoRow("Largura de canal", "${ap.channelWidthMhz} MHz")
                InfoRow("Padrão", ap.wifiStandard ?: "Indisponível (Android < 11)")
                InfoRow("Sinal", "${ap.rssi} dBm · ${WifiFrequency.signalLabel(ap.rssi)} (${WifiFrequency.signalQuality(ap.rssi)}%)")
                if (ap.timestampMillis > 0) InfoRow("Visto em", formatDateTime(ap.timestampMillis))
            }

            Text(
                "Dados obtidos passivamente a partir dos beacons/probe responses recebidos pelo sistema. " +
                    "Algumas propriedades (como PMF em WPA2) não são expostas por todas as versões do Android.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
