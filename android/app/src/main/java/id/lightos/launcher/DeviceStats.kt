package id.lightos.launcher

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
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
