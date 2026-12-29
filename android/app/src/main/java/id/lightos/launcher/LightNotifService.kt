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
object NotifBus {
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var connected by mutableStateOf(false)
        private set

    fun publish(map: Map<String, Int>, isConnected: Boolean) {
        counts = map
        connected = isConnected
    }

    fun reset() {
        counts = emptyMap()
        connected = false
    }
}

class LightNotifService : NotificationListenerService() {

    override fun onListenerConnected() {
        NotifBus.publish(countActive(), true)
    }

    override fun onListenerDisconnected() {
        NotifBus.reset()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        NotifBus.publish(countActive(), true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        NotifBus.publish(countActive(), true)
    }

    private fun countActive(): Map<String, Int> = runCatching {
        val list = activeNotifications ?: return@runCatching emptyMap<String, Int>()
        list.filter { it.packageName != packageName }
            .groupingBy { it.packageName }
            .eachCount()
    }.getOrDefault(emptyMap())
}
