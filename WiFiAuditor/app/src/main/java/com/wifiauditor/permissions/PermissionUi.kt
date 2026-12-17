package com.wifiauditor.permissions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wifiauditor.ui.components.SectionCard
import com.wifiauditor.ui.theme.CyberAmber
import com.wifiauditor.ui.theme.CyberRed

class PermissionStatus(
    val granted: Boolean,
    val locationEnabled: Boolean,
    val wifiEnabled: Boolean,
    val permanentlyDenied: Boolean,
    val request: () -> Unit,
) {
    val ready: Boolean get() = granted && locationEnabled && wifiEnabled
}

/**
 * Estado das permissões de Wi-Fi/localização, reavaliado sempre que a tela volta ao primeiro plano
 * (ex.: após o usuário alterar algo nas Configurações).
 */
@Composable
fun rememberWifiPermissionStatus(onGranted: () -> Unit = {}): PermissionStatus {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(WifiPermissions.hasAll(context)) }
    var locationOn by remember { mutableStateOf(WifiPermissions.isLocationEnabled(context)) }
    var wifiOn by remember { mutableStateOf(isWifiOn(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        granted = WifiPermissions.hasAll(context)
        permanentlyDenied = context.findActivity()?.let { a -> WifiPermissions.isPermanentlyDenied(a, true) } ?: false
        if (granted) onGranted()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val before = granted
        granted = WifiPermissions.hasAll(context)
        locationOn = WifiPermissions.isLocationEnabled(context)
        wifiOn = isWifiOn(context)
        if (granted) permanentlyDenied = false
        if (!before && granted) onGranted()
    }

    return PermissionStatus(granted, locationOn, wifiOn, permanentlyDenied) {
        if (permanentlyDenied) context.startActivity(WifiPermissions.appSettingsIntent(context))
        else launcher.launch(WifiPermissions.required)
    }
}

private fun isWifiOn(context: android.content.Context): Boolean =
    context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)?.isWifiEnabled == true

/** Cartão explicando por que as permissões são necessárias, com ações para resolver cada pendência. */
@Composable
fun PermissionRequirementsCard(status: PermissionStatus, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!status.granted) {
            SectionCard(title = "Permissão necessária", icon = Icons.Outlined.Lock) {
                Text(
                    "O Android só libera a lista de redes Wi-Fi próximas e o nome (SSID/BSSID) da rede conectada " +
                        "para apps com permissão de localização" +
                        (if (android.os.Build.VERSION.SDK_INT >= 33) " e de dispositivos Wi-Fi próximos" else "") +
                        ". O WiFiAuditor não coleta nem envia sua localização.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                WifiPermissions.missing(context).forEach {
                    Text("• " + WifiPermissions.label(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (status.permanentlyDenied) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "A permissão foi negada permanentemente. Abra as configurações do app para concedê-la.",
                        color = CyberRed, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = status.request, modifier = Modifier.fillMaxWidth()) {
                    Text(if (status.permanentlyDenied) "Abrir configurações do app" else "Conceder permissões")
                }
            }
        }
        if (!status.locationEnabled) {
            SectionCard(title = "Localização desativada", icon = Icons.Outlined.LocationOff) {
                Text(
                    "Com o serviço de localização desligado, o Android retorna listas de redes vazias e oculta o SSID.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { context.startActivity(WifiPermissions.locationSettingsIntent()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Ativar localização")
                }
            }
        }
        if (!status.wifiEnabled) {
            SectionCard(title = "Wi-Fi desligado", icon = Icons.Outlined.WifiOff) {
                Row { Text("Ative o Wi-Fi para escanear redes e auditar a rede conectada.", color = CyberAmber, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { context.startActivity(WifiPermissions.wifiSettingsIntent()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Abrir configurações de Wi-Fi")
                }
            }
        }
    }
}
