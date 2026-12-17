package com.wifiauditor.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/** Permissões de tempo de execução necessárias para escanear redes e ler SSID/BSSID. */
object WifiPermissions {

    val required: Array<String>
        get() = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()

    /** Permissões mínimas: localização precisa (e Wi-Fi próximo no Android 13+). */
    private val essential: List<String>
        get() = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }

    fun hasAll(context: Context): Boolean = essential.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun missing(context: Context): List<String> = essential.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    /** Se o usuário negou com "não perguntar novamente", só é possível conceder pelas configurações. */
    fun isPermanentlyDenied(activity: Activity, alreadyAsked: Boolean): Boolean =
        alreadyAsked && missing(activity).none { activity.shouldShowRequestPermissionRationale(it) } && !hasAll(activity)

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun label(permission: String): String = when (permission) {
        Manifest.permission.ACCESS_FINE_LOCATION -> "Localização precisa"
        Manifest.permission.ACCESS_COARSE_LOCATION -> "Localização aproximada"
        "android.permission.NEARBY_WIFI_DEVICES" -> "Dispositivos Wi-Fi próximos"
        else -> permission.substringAfterLast('.')
    }

    fun appSettingsIntent(context: Context) = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun locationSettingsIntent() = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun wifiSettingsIntent() = (if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
