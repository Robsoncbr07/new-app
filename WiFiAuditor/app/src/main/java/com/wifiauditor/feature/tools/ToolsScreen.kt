package com.wifiauditor.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.wifiauditor.ui.components.AppScaffold
import com.wifiauditor.ui.components.NoticeBanner
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.Navy700

@Composable
fun ToolsScreen(onOpenPassword: () -> Unit, onOpenSimulations: () -> Unit) {
    AppScaffold(title = "Ferramentas", subtitle = "Análises locais e controladas") { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ToolCard(
                Icons.Outlined.Password, CyberGreen, "Análise de senha",
                "Entropia, padrões previsíveis, conformidade WPA e tempo estimado de quebra. A senha nunca é armazenada nem transmitida.",
                onOpenPassword,
            )
            ToolCard(
                Icons.Outlined.Science, CyberAmber, "Simulações de resistência",
                "Ataque de dicionário offline local, força bruta, WPS, desautenticação (teórica) e detecção de AP gêmeo.",
                onOpenSimulations,
            )
            NoticeBanner(
                "Todas as simulações rodam somente neste aparelho, sobre dados que você mesmo fornece ou que o sistema já coletou. " +
                    "Nenhum pacote de ataque é transmitido e nenhuma rede de terceiros é testada.",
                icon = Icons.Outlined.VerifiedUser,
            )
        }
    }
}

@Composable
private fun ToolCard(icon: ImageVector, accent: Color, title: String, description: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Navy700),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
        }
    }
}
