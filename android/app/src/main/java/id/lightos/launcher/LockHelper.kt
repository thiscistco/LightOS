package id.lightos.launcher

import android.accessibilityservice.AccessibilityService
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent

/** Device Admin minimum: hanya untuk mengunci layar (force-lock). */
class LightAdminReceiver : DeviceAdminReceiver()

/**
 * Service aksesibilitas ringan. Tidak membaca isi layar (canRetrieveWindowContent=false),
 * hanya dipakai untuk GLOBAL_ACTION_LOCK_SCREEN.
 */
class LightLockService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        sInstance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (sInstance === this) sInstance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var sInstance: LightLockService? = null

        fun connected(): Boolean = sInstance != null

        fun lockScreen(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            val s = sInstance ?: return false
            return runCatching {
                s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            }.getOrDefault(false)
        }
    }
}

/**
 * Kunci perangkat: jalur utama Service Aksesibilitas, cadangan Device Admin.
 */
object LockHelper {

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, LightLockService::class.java)
        val flat = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(flat)
        while (splitter.hasNext()) {
            val part = splitter.next()
            if (part.equals(expected.flattenToString(), true) ||
                part.equals(expected.flattenToShortString(), true)
            ) {
                return true
            }
        }
        return false
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun adminComponent(context: Context) =
        ComponentName(context, LightAdminReceiver::class.java)

    fun isDeviceAdminActive(context: Context): Boolean = runCatching {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        dpm.isAdminActive(adminComponent(context))
    }.getOrDefault(false)

    fun requestDeviceAdmin(context: Context) {
        runCatching {
            context.startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
                    .putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "LightOS memakai izin ini hanya untuk mengunci layar saat ketuk dua kali jam."
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun removeDeviceAdmin(context: Context) {
        runCatching {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.removeActiveAdmin(adminComponent(context))
        }
    }

    /** true bila layar berhasil diminta terkunci. */
    fun lock(context: Context): Boolean {
        if (LightLockService.lockScreen()) return true
        if (isDeviceAdminActive(context)) {
            return runCatching {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                dpm.lockNow()
            }.isSuccess
        }
        return false
    }
}
