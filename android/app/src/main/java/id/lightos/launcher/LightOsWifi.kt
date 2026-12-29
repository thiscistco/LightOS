package id.lightos.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat

/** Nama Wi-Fi yang sedang tersambung, dipakai sebagai pemicu profil otomatis. */
object LightOsWifi {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun currentSsid(context: Context): String = runCatching {
        if (!hasPermission(context)) return ""
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val raw = wm.connectionInfo?.ssid ?: ""
        val clean = raw.trim().removeSurrounding("\"")
        if (clean == "<unknown ssid>") "" else clean
    }.getOrDefault("")
}
