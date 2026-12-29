package id.lightos.launcher

import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Apakah izin "Usage Access" (riwayat pemakaian) sudah diberikan. */
fun hasUsageAccess(context: Context): Boolean = runCatching {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
    } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
    }
    mode == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

/**
 * Total waktu layar hari ini dalam format "1j 20m".
 * Mengembalikan string kosong bila izin belum ada atau tidak ada data.
 */
fun readScreenTimeToday(context: Context): String {
    if (!hasUsageAccess(context)) return ""
    val minutes = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(
            android.app.usage.UsageStatsManager.INTERVAL_DAILY,
            start,
            end
        ) ?: return@runCatching 0L
        stats.sumOf { it.totalTimeInForeground } / TimeUnit.MINUTES.toMillis(1)
    }.getOrDefault(0L)

    if (minutes <= 0L) return ""
    val hours = minutes / 60
    val mins = minutes % 60
    return if (hours > 0) "${hours}j ${mins}m" else "${mins}m"
}


/** Pemakaian hari ini per aplikasi: package → menit, urut terbesar. */
fun topAppsToday(context: Context, limit: Int = 3): List<Pair<String, Long>> = runCatching {
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val stats = usm.queryUsageStats(
        android.app.usage.UsageStatsManager.INTERVAL_DAILY,
        cal.timeInMillis,
        System.currentTimeMillis()
    ) ?: return@runCatching emptyList()
    stats.asSequence()
        .filter { it.totalTimeInForeground > TimeUnit.MINUTES.toMillis(1) }
        .sortedByDescending { it.totalTimeInForeground }
        .map { it.packageName to it.totalTimeInForeground / TimeUnit.MINUTES.toMillis(1) }
        .take(limit)
        .toList()
}.getOrDefault(emptyList())

/** Total menit pemakaian 7 hari terakhir + rata-rata harian. */
fun weeklyUsage(context: Context): Pair<Long, Long> = runCatching {
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -6)
    }.timeInMillis
    val stats = usm.queryUsageStats(
        android.app.usage.UsageStatsManager.INTERVAL_DAILY,
        start,
        System.currentTimeMillis()
    ) ?: return@runCatching 0L to 0L
    val total = stats.sumOf { it.totalTimeInForeground } / TimeUnit.MINUTES.toMillis(1)
    total to total / 7L
}.getOrDefault(0L to 0L)

/** Pemakaian per hari untuk 7 hari terakhir: label ("Sen 23") → menit. */
fun dailyUsage(context: Context, days: Int = 7): List<Pair<String, Long>> = runCatching {
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
    val nama = arrayOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    val out = mutableListOf<Pair<String, Long>>()
    for (mundur in (days - 1) downTo 0) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -mundur)
        }
        val start = cal.timeInMillis
        val end = start + TimeUnit.DAYS.toMillis(1) - 1
        val stats = usm.queryUsageStats(
            android.app.usage.UsageStatsManager.INTERVAL_DAILY,
            start,
            minOf(end, System.currentTimeMillis())
        ) ?: continue
        val menit = stats.sumOf { it.totalTimeInForeground } / TimeUnit.MINUTES.toMillis(1)
        val label = "${nama[cal.get(Calendar.DAY_OF_WEEK) - 1]} ${cal.get(Calendar.DAY_OF_MONTH)}"
        out.add(label to menit)
    }
    out
}.getOrDefault(emptyList())

/** Ukuran APK terpasang (basis saja), mis. "12,4 MB". */
fun apkSizeText(context: Context): String = runCatching {
    val info = context.packageManager.getApplicationInfo(context.packageName, 0)
    val bytes = java.io.File(info.sourceDir).length()
    val mb = bytes / (1024.0 * 1024.0)
    String.format(java.util.Locale.US, "%.1f MB", mb)
}.getOrDefault("—")

/** Apakah LightOS sudah menjadi launcher (Home) default. */
fun isDefaultLauncher(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roles = context.getSystemService(RoleManager::class.java)
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            return roles.isRoleHeld(RoleManager.ROLE_HOME)
        }
    }
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved: ResolveInfo? = context.packageManager
        .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
    return resolved?.activityInfo?.packageName == context.packageName
}

/** Minta jadi launcher default: dialog Role (Android 10+) atau halaman Beranda sistem. */
fun requestDefaultLauncher(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roles = context.getSystemService(RoleManager::class.java)
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            if (roles.isRoleHeld(RoleManager.ROLE_HOME)) return
            val request = roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
            runCatching {
                context.startActivity(request.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
    }
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

fun hasCalendarAccess(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

/** Agenda berikutnya hari ini: "14:00 · Meeting tim". Kosong bila tidak ada / belum diizinkan. */
fun readNextCalendarEvent(context: Context): String {
    if (!hasCalendarAccess(context)) return ""
    return runCatching {
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = maxOf(dayStart.timeInMillis, System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(30))
        val endMillis = dayStart.timeInMillis + TimeUnit.DAYS.toMillis(1)
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(startMillis.toString())
            .appendPath(endMillis.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY
        )
        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            CalendarContract.Instances.BEGIN + " ASC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val title = cursor.getString(0) ?: "Agenda"
                val begin = cursor.getLong(1)
                val allDay = cursor.getInt(2) == 1
                if (allDay) title else DateFormat.format("HH:mm", begin).toString() + " · " + title
            } else null
        }
    }.getOrNull() ?: ""
}


/** Apakah LightOS Keyboard sudah diaktifkan sebagai IME. */
fun isKeyboardEnabled(context: Context): Boolean = runCatching {
    val id = ComponentName(context, LightOsKeyboardService::class.java)
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_INPUT_METHODS
    ) ?: return false
    enabled.contains(id.flattenToShortString()) || enabled.contains(id.flattenToString())
}.getOrDefault(false)


/** Apakah LightOS sudah dikecualikan dari optimasi baterai (penting di XOS). */
fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    pm.isIgnoringBatteryOptimizations(context.packageName)
}.getOrDefault(false)
