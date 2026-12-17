package com.wifiauditor.feature.report

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifiauditor.core.audit.Finding
import com.wifiauditor.core.audit.Severity
import com.wifiauditor.ui.AppViewModelProvider
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.ChartSlice
import com.wifiauditor.ui.components.EmptyState
import com.wifiauditor.ui.components.Pill
import com.wifiauditor.ui.components.ScoreGauge
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.components.SeverityPill
import com.wifiauditor.ui.components.StackedBar
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.MonoStyle
import com.wifiauditor.ui.theme.color
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
@Composable
fun ReportScreen(vm: ReportViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val audit by vm.audit.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    AppScaffold(
        title = "Relatório",
        subtitle = "${audit.findings.size} achados · nota ${audit.grade}",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(vm.buildMarkdown()))
                scope.launch { snackbar.showSnackbar("Relatório copiado") }
            }) { Icon(Icons.Outlined.ContentCopy, "Copiar relatório") }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Relatório de auditoria Wi-Fi")
                    putExtra(Intent.EXTRA_TEXT, vm.buildMarkdown())
                }
                runCatching { context.startActivity(Intent.createChooser(send, "Exportar relatório")) }
                    .onFailure { scope.launch { snackbar.showSnackbar("Nenhum app disponível para compartilhar.") } }
            }) { Icon(Icons.Outlined.Share, "Exportar relatório") }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SectionCard(title = "Resumo executivo", icon = Icons.Outlined.Assessment) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        ScoreGauge(audit.score, audit.grade, "pontuação", size = 170.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    StackedBar(Severity.entries.map { ChartSlice(it.label, audit.count(it).toFloat(), it.color()) })
                    Spacer(Modifier.height(10.dp))
                    Severity.entries.forEach { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            SeverityPill(s)
                            Spacer(Modifier.weight(1f))
                            Text(audit.count(s).toString(), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            if (audit.findings.isEmpty()) {
                item {
                    EmptyState(Icons.Outlined.TaskAlt, "Sem achados", "Execute a auditoria completa para gerar o relatório de vulnerabilidades e recomendações.") {
                        Button(onClick = { vm.runAudit() }) { Text("Executar auditoria") }
                    }
                }
            }
            val grouped = audit.findings.groupBy { it.category }
            grouped.forEach { (category, list) ->
                item { Text(category.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = CyberGreen, modifier = Modifier.padding(top = 6.dp)) }
                items(list, key = { it.id }) { FindingCard(it) }
            }
            item {
                Text(
                    "Relatório gerado a partir de dados coletados localmente. Senhas nunca são incluídas.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FindingCard(f: Finding) {
    var expanded by rememberSaveable(f.id) { mutableStateOf(f.severity.weight >= Severity.HIGH.weight) }
    SectionCard(Modifier.clickable { expanded = !expanded }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.title, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.width(8.dp))
            SeverityPill(f.severity)
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        }
        AnimatedVisibility(expanded) {
            Column {
                Spacer(Modifier.height(8.dp))
                Text(f.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                f.evidence?.let { Spacer(Modifier.height(6.dp)); Text(it, style = MonoStyle) }
                Spacer(Modifier.height(8.dp))
                Row { Pill("Recomendação", CyberGreen) }
                Spacer(Modifier.height(4.dp))
                Text(f.recommendation, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
