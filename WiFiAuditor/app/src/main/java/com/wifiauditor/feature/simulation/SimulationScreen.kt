package com.wifiauditor.feature.simulation

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.PowerOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.core.password.AttackScenarios
import com.wifiauditor.core.simulation.BruteForceSimulator
import com.wifiauditor.core.simulation.WpsPinModel
import com.wifiauditor.core.util.DurationFormatter
import com.wifiauditor.feature.password.SecureWindowEffect
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.BarChart
import com.wifiauditor.ui.components.BarEntry
import com.wifiauditor.ui.components.InfoRow
import com.wifiauditor.ui.components.MeterBar
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.components.SeverityPill
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.CyberRed
import com.wifiauditor.ui.theme.MonoStyle
import com.wifiauditor.ui.theme.color
import com.wifiauditor.ui.theme.scoreColor
import java.util.Locale
import kotlin.math.log10

@Composable
fun SimulationScreen(onBack: () -> Unit, vm: SimulationViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    SecureWindowEffect()
    AppScaffold(
        title = "Simulações", subtitle = "Locais e controladas — nada é transmitido", onBack = onBack,
        actions = { IconButton(onClick = { vm.refreshData() }) { Icon(Icons.Outlined.Refresh, "Atualizar dados") } },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NoticeBanner("Estas simulações estimam a resistência da SUA rede usando apenas cálculos locais e dados já coletados passivamente. Nenhum quadro, handshake ou tentativa de login é enviado a qualquer equipamento. Use somente em redes próprias ou autorizadas.")
            NoticeBanner("Captura de tráfego pelo ar e desautenticação NÃO são realizadas: o Android não permite a apps comuns e seriam técnicas ofensivas. A avaliação da senha abaixo é equivalente, pois um ataque real também consiste em adivinhar a senha.", color = com.wifiauditor.ui.theme.CyberAmber)
            DictionarySection(vm)
            BruteForceSection()
            WpsSection(vm)
            DeauthSection(vm)
            EvilTwinSection(vm)
        }
    }
}

@Composable
private fun DictionarySection(vm: SimulationViewModel) {
    val state by vm.dictionary.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { input = "" } }
    SectionCard(title = "Ataque de dicionário offline", icon = Icons.Outlined.MenuBook) {
        Text(
            "Reproduz localmente o que um atacante faria após capturar um handshake WPA2: testa senhas comuns e " +
                "palavras com mutações (maiúsculas, leet, anos, sufixos). Informe a senha da sua rede — ela é usada só em memória e apagada ao final.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = input, onValueChange = { input = it.take(63) }, singleLine = true,
            label = { Text("Senha a testar") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(), enabled = !state.running,
        )
        Spacer(Modifier.height(10.dp))
        if (state.running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Text(state.phase.orEmpty(), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { vm.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        } else {
            Button(
                onClick = { val chars = input.toCharArray(); input = ""; vm.runDictionary(chars) },
                enabled = input.length >= 8, modifier = Modifier.fillMaxWidth(),
            ) { Text("Executar simulação") }
            if (input.isNotEmpty() && input.length < 8) Text("WPA exige 8+ caracteres.", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
        }
        state.error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = CyberRed) }
        state.result?.let { r ->
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            if (r.found) {
                Text("Senha ENCONTRADA no dicionário", style = MaterialTheme.typography.titleMedium, color = CyberRed)
                Text("Na tentativa nº ${r.attempts}. Uma GPU levaria ${DurationFormatter.format(r.gpuSecondsToFind ?: 0.0)}; este aparelho, ${DurationFormatter.format(r.deviceSecondsToFind ?: 0.0)}.",
                    style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Senha não encontrada neste dicionário", style = MaterialTheme.typography.titleMedium, color = CyberGreen)
                Text("Dicionários reais têm bilhões de entradas; veja também a análise de entropia.", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            InfoRow("Candidatos testados", "${r.attempts} de ${r.candidateSpace}")
            InfoRow("Tempo da simulação", "${r.elapsedMillis} ms")
            InfoRow("PBKDF2 neste aparelho", DurationFormatter.rate(r.devicePmkPerSecond) + " PMKs")
            InfoRow("Referência GPU (hashcat 22000)", DurationFormatter.rate(AttackScenarios.WPA2_SINGLE_GPU) + " PMKs")
            InfoRow("Dicionário inteiro em 1 GPU", DurationFormatter.format(r.candidateSpace / AttackScenarios.WPA2_SINGLE_GPU))
        }
    }
}

@Composable
private fun BruteForceSection() {
    var alphabetIndex by remember { mutableIntStateOf(2) }
    val (label, pool) = BruteForceSimulator.alphabets[alphabetIndex]
    val rows = remember(pool) { BruteForceSimulator.table(pool) }
    SectionCard(title = "Força bruta exaustiva (WPA2 offline)", icon = Icons.Outlined.Grid4x4) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BruteForceSimulator.alphabets.forEachIndexed { i, (l, _) ->
                FilterChip(selected = i == alphabetIndex, onClick = { alphabetIndex = i }, label = { Text(l) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Tempo médio com rig de 8 GPUs (${DurationFormatter.rate(AttackScenarios.WPA2_GPU_RIG)}) · $label · escala log₁₀(segundos)",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        BarChart(
            rows.map { r ->
                val lg = log10(r.seconds.coerceAtLeast(1.0)).toFloat()
                BarEntry(r.label.substringBefore(' '), lg, scoreColor(((lg / 15f) * 100).toInt().coerceIn(0, 100)))
            },
            valueFormatter = { String.format(Locale.forLanguageTag("pt-BR"), "%.0f", it) },
        )
        Spacer(Modifier.height(8.dp))
        rows.forEach { r -> InfoRow(r.label, DurationFormatter.format(r.seconds)) }
    }
}

@Composable
private fun WpsSection(vm: SimulationViewModel) {
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val wpsNetworks = wifi.networks.filter { it.profile.wpsEnabled }
    val profile = remember(wifi) { vm.connectedProfile() }
    SectionCard(title = "Ataque ao PIN WPS", icon = Icons.Outlined.Pin) {
        Text(
            "O PIN WPS tem 8 dígitos, mas o roteador valida as duas metades separadamente e o último dígito é checksum: " +
                "apenas ${WpsPinModel.WORST_CASE_ATTEMPTS} combinações no pior caso.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sua rede:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            when (profile?.wpsEnabled) {
                true -> Pill("WPS anunciado", CyberRed)
                false -> Pill("WPS não anunciado", CyberGreen)
                null -> Pill("Sem dados", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("${wpsNetworks.size} de ${wifi.networks.size} redes próximas anunciam WPS.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        WpsPinModel.scenarios.forEach { s -> InfoRow(s.label, "≤ " + DurationFormatter.format(WpsPinModel.worstCaseSeconds(s))) }
        Spacer(Modifier.height(6.dp))
        Text("Ataques Pixie-Dust contra chipsets vulneráveis recuperam o PIN em segundos, independentemente do bloqueio. Desative o WPS.",
            style = MaterialTheme.typography.labelSmall, color = CyberAmber)
    }
}

@Composable
private fun DeauthSection(vm: SimulationViewModel) {
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val net by vm.network.collectAsStateWithLifecycle()
    val a = remember(wifi, net) { vm.deauth() }
    SectionCard(title = "Resistência à desautenticação (teórica)", icon = Icons.Outlined.PowerOff) {
        Text("Avaliação baseada na configuração anunciada (PMF/802.11w). Nenhum quadro de gerenciamento é enviado.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.summary, style = MaterialTheme.typography.titleMedium, color = scoreColor(a.resilience), modifier = Modifier.weight(1f))
            SeverityPill(a.severity)
        }
        Spacer(Modifier.height(6.dp))
        MeterBar(a.resilience / 100f, scoreColor(a.resilience))
        Spacer(Modifier.height(8.dp))
        a.details.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

@Composable
private fun EvilTwinSection(vm: SimulationViewModel) {
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    val net by vm.network.collectAsStateWithLifecycle()
    val t = remember(wifi, net) { vm.twins() }
    SectionCard(title = "Detecção de AP gêmeo / downgrade", icon = Icons.Outlined.ContentCopy) {
        Text("Compara os pontos de acesso que anunciam o mesmo SSID da sua rede, procurando clones abertos ou com segurança inferior.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        if (t.ssid == null) {
            Text("Conecte-se à sua rede e conceda a permissão de localização para identificar o SSID.", style = MaterialTheme.typography.bodyMedium, color = CyberAmber)
            return@SectionCard
        }
        InfoRow("SSID analisado", t.ssid)
        InfoRow("APs com este SSID", t.sameSsidCount.toString())
        InfoRow("Considerados legítimos", t.legitimate.size.toString())
        if (t.suspicious.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Nenhum AP suspeito encontrado.", color = CyberGreen, style = MaterialTheme.typography.bodyMedium)
        }
        t.suspicious.forEach { s ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.bssid, style = MonoStyle)
                    Text("${s.security} · ${s.rssi} dBm", style = MaterialTheme.typography.labelSmall)
                    Text(s.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                SeverityPill(s.severity)
            }
        }
        if (t.sameSsidCount == 0) {
            Spacer(Modifier.height(6.dp))
            Text("Sua rede não apareceu no último escaneamento. Toque em atualizar.", style = MaterialTheme.typography.labelSmall, color = Severity.MEDIUM.color())
        }
    }
}
