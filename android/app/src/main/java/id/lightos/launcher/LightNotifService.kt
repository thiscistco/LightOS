package id.lightos.launcher

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Bus notifikasi satu proses: dipakai service listener & dibaca langsung oleh UI
 * sehingga dot folder bisa berubah tanpa polling.
 */
/** Satu notifikasi aktif, diringkas jadi teks saja (tanpa ikon). */
data class NotifRow(val pkg: String, val title: String, val text: String, val key: String = "")

object NotifBus {
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var rows by mutableStateOf<List<NotifRow>>(emptyList())
        private set
    var connected by mutableStateOf(false)
        private set

    fun publish(map: Map<String, Int>, isConnected: Boolean, list: List<NotifRow> = rows) {
        counts = map
        rows = list
        connected = isConnected
    }

    /** Listener aktif, dipakai untuk menghapus satu notifikasi dari layar Notifikasi. */
    var listener: LightNotifService? = null
        private set

    fun attach(service: LightNotifService?) {
        listener = service
    }

    fun dismiss(key: String) {
        if (key.isBlank()) return
        runCatching { listener?.cancelNotification(key) }
    }

    fun reset() {
        counts = emptyMap()
        rows = emptyList()
        connected = false
    }
}

class LightNotifService : NotificationListenerService() {

    override fun onListenerConnected() {
        NotifBus.attach(this)
        NotifBus.publish(countActive(), true, listActive())
    }

    override fun onDestroy() {
        NotifBus.attach(null)
        super.onDestroy()
    }

    override fun onListenerDisconnected() {
        NotifBus.reset()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        NotifBus.publish(countActive(), true, listActive())
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        NotifBus.publish(countActive(), true, listActive())
    }

    private fun listActive(): List<NotifRow> = runCatching {
        val list = activeNotifications ?: return@runCatching emptyList<NotifRow>()
        list.filter { it.packageName != packageName }
            .sortedByDescending { it.postTime }
            .take(12)
            .map { sbn ->
                val n = sbn.notification
                val title = n.extras.getCharSequence("android.title")?.toString() ?: ""
                val text = (n.extras.getCharSequence("android.text")?.toString()
                    ?: n.extras.getCharSequence("android.bigText")?.toString() ?: "")
                NotifRow(sbn.packageName, title.ifBlank { "Notifikasi" }, text, sbn.key)
            }
    }.getOrDefault(emptyList())

    private fun countActive(): Map<String, Int> = runCatching {
        val list = activeNotifications ?: return@runCatching emptyMap<String, Int>()
        list.filter { it.packageName != packageName }
            .groupingBy { it.packageName }
            .eachCount()
    }.getOrDefault(emptyMap())
}
