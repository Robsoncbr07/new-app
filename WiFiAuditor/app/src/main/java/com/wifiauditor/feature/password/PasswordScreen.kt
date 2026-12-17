package com.wifiauditor.feature.password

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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wifiauditor.core.password.PasswordAnalyzer
import com.wifiauditor.core.password.PasswordReport
import com.wifiauditor.core.password.PasswordStrength
import com.wifiauditor.core.util.DurationFormatter
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.InfoRow
import com.wifiauditor.ui.components.MeterBar
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberCyan
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.CyberOrange
import com.wifiauditor.ui.theme.CyberRed
import com.wifiauditor.ui.theme.Slate300
import java.util.Locale

fun PasswordStrength.color() = when (this) {
    PasswordStrength.VERY_WEAK -> CyberRed
    PasswordStrength.WEAK -> CyberOrange
    PasswordStrength.FAIR -> CyberAmber
    PasswordStrength.STRONG -> CyberCyan
    PasswordStrength.VERY_STRONG -> CyberGreen
}

/**
 * Análise de senha totalmente local. A senha fica apenas em memória volátil da composição
 * (não usa rememberSaveable, ViewModel, disco ou rede) e é apagada ao sair da tela.
 */
@Composable
fun PasswordScreen(onBack: () -> Unit) {
    SecureWindowEffect()
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { password = "" } }
    val report: PasswordReport? = remember(password) { if (password.isEmpty()) null else PasswordAnalyzer.analyze(password) }

    AppScaffold(title = "Análise de senha", subtitle = "Processamento 100% local", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it.take(128) },
                label = { Text("Senha do Wi-Fi a avaliar") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                trailingIcon = {
                    Row {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (visible) "Ocultar" else "Mostrar")
                        }
                        if (password.isNotEmpty()) IconButton(onClick = { password = "" }) { Icon(Icons.Outlined.Clear, "Limpar") }
                    }
                },
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { password = PasswordGenerator.generate(); visible = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.AutoFixHigh, null); Spacer(Modifier.width(8.dp)); Text("Gerar senha forte (20 caracteres)")
            }
            NoticeBanner("A senha não é salva, registrada em log nem enviada pela rede. Capturas de tela estão bloqueadas nesta tela.")

            if (report != null) PasswordReportView(report)
        }
    }
}

@Composable
private fun PasswordReportView(r: PasswordReport) {
    SectionCard(title = "Força", icon = Icons.Outlined.Lock) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.strength.label, style = MaterialTheme.typography.headlineMedium, color = r.strength.color(), modifier = Modifier.weight(1f))
            Pill(String.format(Locale.forLanguageTag("pt-BR"), "%.0f bits", r.effectiveEntropyBits), r.strength.color())
        }
        Spacer(Modifier.height(8.dp))
        MeterBar((r.effectiveEntropyBits / 100.0).toFloat(), r.strength.color())
        Spacer(Modifier.height(12.dp))
        InfoRow("Comprimento", "${r.length} caracteres")
        InfoRow("Alfabeto estimado", "${r.classes.poolSize} símbolos")
        InfoRow("Entropia (força bruta)", String.format(Locale.forLanguageTag("pt-BR"), "%.1f bits", r.bruteForceEntropyBits))
        InfoRow("Entropia efetiva", String.format(Locale.forLanguageTag("pt-BR"), "%.1f bits", r.effectiveEntropyBits))
        InfoRow("Tentativas estimadas", String.format(Locale.forLanguageTag("pt-BR"), "%.2e", r.estimatedGuesses))
        Spacer(Modifier.height(8.dp))
        com.wifiauditor.ui.components.PillRow {
            Pill("a-z", if (r.classes.lower) CyberGreen else Slate300)
            Pill("A-Z", if (r.classes.upper) CyberGreen else Slate300)
            Pill("0-9", if (r.classes.digits) CyberGreen else Slate300)
            Pill("#$!", if (r.classes.symbols) CyberGreen else Slate300)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (r.wpaValid) "✓ Compatível com WPA/WPA2/WPA3-Personal" + (r.wpaValidationMessage?.let { " · $it" } ?: "")
            else "✗ ${r.wpaValidationMessage}",
            color = if (r.wpaValid) CyberGreen else CyberRed, style = MaterialTheme.typography.bodySmall,
        )
    }

    if (r.warnings.isNotEmpty()) {
        SectionCard(title = "Padrões detectados", icon = Icons.Outlined.Warning) {
            r.warnings.forEachIndexed { i, w ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(w.title, style = MaterialTheme.typography.titleSmall, color = CyberAmber)
                Text(w.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    SectionCard(title = "Tempo estimado de quebra", icon = Icons.Outlined.Timer) {
        r.crackEstimates.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.scenario, style = MaterialTheme.typography.bodyMedium)
                    Text("${DurationFormatter.rate(c.guessesPerSecond)} tentativas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(DurationFormatter.format(c.seconds), style = MaterialTheme.typography.titleSmall,
                    color = if (c.seconds < 86_400 * 30) CyberRed else if (c.seconds < 31_557_600.0 * 100) CyberAmber else CyberGreen)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "WPA2-PSK: quem captura o handshake pode testar senhas offline (PBKDF2-SHA1, 4096 iterações). " +
                "WPA3-SAE elimina o ataque offline: cada tentativa exige interação com o roteador.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (r.suggestions.isNotEmpty()) {
        SectionCard(title = "Recomendações", icon = Icons.Outlined.Lightbulb) {
            r.suggestions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
        }
    }
}
