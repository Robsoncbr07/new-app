package com.wifiauditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wifiauditor.navigation.WiFiAuditorRoot
import com.wifiauditor.ui.theme.Navy900
import com.wifiauditor.ui.theme.WiFiAuditorTheme
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Navy900.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Navy900.toArgb()),
        )
        super.onCreate(savedInstanceState)
        setContent {
            WiFiAuditorTheme {
                WiFiAuditorRoot()
            }
        }
    }
}
