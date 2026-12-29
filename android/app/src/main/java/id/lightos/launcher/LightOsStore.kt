package id.lightos.launcher

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lightOsDataStore by preferencesDataStore(name = "lightos_prefs")

data class LightOsPrefs(
    val noteText: String = "Belanja besok:\n- Kopi hitam\n- Buku catatan kecil",
    val nightMode: Boolean = false,
    val knobOnLeft: Boolean = true,
    val showBars: Boolean = true,
    val grillHeightDp: Float = 165f,
    val brightnessPct: Int = 90,
    val autoBrightness: Boolean = false,
    val volumePct: Int = 60,
    val hiddenPackages: Set<String> = emptySet(),
    val hiddenPin: String = "0000",
    val distractPackages: Set<String> = setOf(
        "com.whatsapp",
        "com.instagram.android",
        "com.google.android.youtube"
    ),
    val customLabelsRaw: String = "",
    val folderMapRaw: String = "",
    val foldersRaw: String = "",
    val gestureSwipeAll: Boolean = true,
    val gestureDoubleTapLock: Boolean = true,
    val swipeHintSeen: Int = 0,
    val shortcutsRaw: String = "",
    val shortcutSlots: Int = 4,
    val pauseNormal: Int = 5,
    val pauseNight: Int = 10,
    val autoNight: Boolean = false,
    val showNotifDots: Boolean = true,
    val sortFoldersAZ: Boolean = false,
    val voiceAi: Boolean = true,
    val blockedPackages: Set<String> = emptySet(),
    val setupDone: Boolean = false,
    val focusUntil: Long = 0L,
    val focusSchedule: Boolean = false,
    val bottomLeft: String = "builtin|tool:notes",
    val bottomRight: String = "action|all",
    val knobCenter: Boolean = true,
    val foldersBottom: Boolean = true,
    val clockSizeSp: Int = 38,
    val rowPadDp: Int = 13,
    val compactDock: Boolean = false,
    val folderRows: Int = 5,
    val appearanceProfile: String = "siang",
    val gesturePanel: Boolean = true,
    val lookProfilesRaw: String = "",
    val autoProfile: Boolean = false,
    val lastBackup: Long = 0L,
    val wifiTrigger: String = "",
    val oneHand: Boolean = false,
    val lastSearch: String = "",
    val reminderAt: Long = 0L,
    val alarmHour: Int = -1,
    val alarmMinute: Int = 0,
    val alarmDaily: Boolean = true,
    val snoozeMinutes: Int = 5,
    val usageLimitsRaw: String = "",
    val dndSchedule: Boolean = false,
    val quietHoursRaw: String = "",
    val folderSort: String = "self",
    val folderOrderRaw: String = "",
    val allOrderRaw: String = "",
    val aiModel: String = "",
    val aiDownloadId: Long = 0L,
    val notesItemsRaw: String = "",
    val settingsSimple: Boolean = true,
    val timerEndAt: Long = 0L
)

class LightOsStore(private val context: Context) {
    private object Keys {
        val NOTE_TEXT = stringPreferencesKey("note_text")
        val NIGHT_MODE = booleanPreferencesKey("night_mode")
        val KNOB_ON_LEFT = booleanPreferencesKey("knob_on_left")
        val SHOW_BARS = booleanPreferencesKey("show_bars")
        val GRILL_HEIGHT_DP = floatPreferencesKey("grill_height_dp")
        val BRIGHTNESS_PCT = intPreferencesKey("brightness_pct")
        val AUTO_BRIGHTNESS = booleanPreferencesKey("auto_brightness")
        val VOLUME_PCT = intPreferencesKey("volume_pct")
        val HIDDEN_PACKAGES = stringSetPreferencesKey("hidden_packages")
        val HIDDEN_PIN = stringPreferencesKey("hidden_pin")
        val DISTRACT_PACKAGES = stringSetPreferencesKey("distract_packages")
        val CUSTOM_LABELS = stringPreferencesKey("custom_labels")
        val FOLDER_MAP = stringPreferencesKey("folder_map")
        val FOLDERS = stringPreferencesKey("folders_layout_v2")
        val GESTURE_SWIPE_ALL = booleanPreferencesKey("gesture_swipe_all")
        val GESTURE_DOUBLE_TAP_LOCK = booleanPreferencesKey("gesture_double_tap_lock")
        val SWIPE_HINT_SEEN = intPreferencesKey("swipe_hint_seen")
        val SHORTCUTS = stringPreferencesKey("shortcuts_v1")
        val SHORTCUT_SLOTS = intPreferencesKey("shortcut_slots")
        val PAUSE_NORMAL = intPreferencesKey("pause_normal")
        val PAUSE_NIGHT = intPreferencesKey("pause_night")
        val AUTO_NIGHT = booleanPreferencesKey("auto_night")
        val SHOW_NOTIF_DOTS = booleanPreferencesKey("show_notif_dots")
        val SORT_FOLDERS_AZ = booleanPreferencesKey("sort_folders_az")
        val VOICE_AI = booleanPreferencesKey("voice_ai")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val FOCUS_UNTIL = longPreferencesKey("focus_until")
        val FOCUS_SCHEDULE = booleanPreferencesKey("focus_schedule")
        val BOTTOM_LEFT = stringPreferencesKey("bottom_left")
        val BOTTOM_RIGHT = stringPreferencesKey("bottom_right")
        val KNOB_CENTER = booleanPreferencesKey("knob_center")
        val FOLDERS_BOTTOM = booleanPreferencesKey("folders_bottom")
        val CLOCK_SIZE_SP = intPreferencesKey("clock_size_sp")
        val ROW_PAD_DP = intPreferencesKey("row_pad_dp")
        val COMPACT_DOCK = booleanPreferencesKey("compact_dock")
        val FOLDER_ROWS = intPreferencesKey("folder_rows")
        val APPEARANCE_PROFILE = stringPreferencesKey("appearance_profile")
        val GESTURE_PANEL = booleanPreferencesKey("gesture_panel")
        val LOOK_PROFILES = stringPreferencesKey("look_profiles")
        val AUTO_PROFILE = booleanPreferencesKey("auto_profile")
        val LAST_BACKUP = longPreferencesKey("last_backup")
        val WIFI_TRIGGER = stringPreferencesKey("wifi_trigger")
        val ONE_HAND = booleanPreferencesKey("one_hand")
        val LAST_SEARCH = stringPreferencesKey("last_search")
        val REMINDER_AT = longPreferencesKey("reminder_at")
        val ALARM_HOUR = intPreferencesKey("alarm_hour")
        val ALARM_MINUTE = intPreferencesKey("alarm_minute")
        val ALARM_DAILY = booleanPreferencesKey("alarm_daily")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val USAGE_LIMITS = stringPreferencesKey("usage_limits")
        val DND_SCHEDULE = booleanPreferencesKey("dnd_schedule")
        val QUIET_HOURS = stringPreferencesKey("quiet_hours")
        val FOLDER_SORT = stringPreferencesKey("folder_sort")
        val FOLDER_ORDER = stringPreferencesKey("folder_order")
        val ALL_ORDER = stringPreferencesKey("all_order")
        val NOTES_ITEMS = stringPreferencesKey("notes_items")
        val SETTINGS_SIMPLE = booleanPreferencesKey("settings_simple")
        val TIMER_END_AT = longPreferencesKey("timer_end_at")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_DOWNLOAD_ID = longPreferencesKey("ai_download_id")
    }

    val prefsFlow: Flow<LightOsPrefs> = context.lightOsDataStore.data.map { p ->
        LightOsPrefs(
            noteText = p[Keys.NOTE_TEXT] ?: "Belanja besok:\n- Kopi hitam\n- Buku catatan kecil",
            nightMode = p[Keys.NIGHT_MODE] ?: false,
            knobOnLeft = p[Keys.KNOB_ON_LEFT] ?: true,
            showBars = p[Keys.SHOW_BARS] ?: true,
            grillHeightDp = p[Keys.GRILL_HEIGHT_DP] ?: 165f,
            brightnessPct = p[Keys.BRIGHTNESS_PCT] ?: 90,
            autoBrightness = p[Keys.AUTO_BRIGHTNESS] ?: false,
            volumePct = p[Keys.VOLUME_PCT] ?: 60,
            hiddenPackages = p[Keys.HIDDEN_PACKAGES] ?: emptySet(),
            hiddenPin = p[Keys.HIDDEN_PIN] ?: "0000",
            distractPackages = p[Keys.DISTRACT_PACKAGES] ?: setOf(
                "com.whatsapp",
                "com.instagram.android",
                "com.google.android.youtube"
            ),
            customLabelsRaw = p[Keys.CUSTOM_LABELS] ?: "",
            folderMapRaw = p[Keys.FOLDER_MAP] ?: "",
            foldersRaw = p[Keys.FOLDERS] ?: "",
            gestureSwipeAll = p[Keys.GESTURE_SWIPE_ALL] ?: true,
            gestureDoubleTapLock = p[Keys.GESTURE_DOUBLE_TAP_LOCK] ?: true,
            swipeHintSeen = p[Keys.SWIPE_HINT_SEEN] ?: 0,
            shortcutsRaw = p[Keys.SHORTCUTS] ?: "",
            shortcutSlots = p[Keys.SHORTCUT_SLOTS] ?: 4,
            pauseNormal = p[Keys.PAUSE_NORMAL] ?: 5,
            pauseNight = p[Keys.PAUSE_NIGHT] ?: 10,
            autoNight = p[Keys.AUTO_NIGHT] ?: false,
            showNotifDots = p[Keys.SHOW_NOTIF_DOTS] ?: true,
            sortFoldersAZ = p[Keys.SORT_FOLDERS_AZ] ?: false,
            voiceAi = p[Keys.VOICE_AI] ?: true,
            blockedPackages = p[Keys.BLOCKED_PACKAGES] ?: emptySet(),
            setupDone = p[Keys.SETUP_DONE] ?: false,
            focusUntil = p[Keys.FOCUS_UNTIL] ?: 0L,
            focusSchedule = p[Keys.FOCUS_SCHEDULE] ?: false,
            bottomLeft = p[Keys.BOTTOM_LEFT] ?: "builtin|tool:notes",
            bottomRight = p[Keys.BOTTOM_RIGHT] ?: "action|all",
            knobCenter = p[Keys.KNOB_CENTER] ?: true,
            foldersBottom = p[Keys.FOLDERS_BOTTOM] ?: true,
            clockSizeSp = p[Keys.CLOCK_SIZE_SP] ?: 38,
            rowPadDp = p[Keys.ROW_PAD_DP] ?: 13,
            compactDock = p[Keys.COMPACT_DOCK] ?: false,
            folderRows = p[Keys.FOLDER_ROWS] ?: 5,
            appearanceProfile = p[Keys.APPEARANCE_PROFILE] ?: "siang",
            gesturePanel = p[Keys.GESTURE_PANEL] ?: true,
            lookProfilesRaw = p[Keys.LOOK_PROFILES] ?: "",
            autoProfile = p[Keys.AUTO_PROFILE] ?: false,
            lastBackup = p[Keys.LAST_BACKUP] ?: 0L,
            wifiTrigger = p[Keys.WIFI_TRIGGER] ?: "",
            oneHand = p[Keys.ONE_HAND] ?: false,
            lastSearch = p[Keys.LAST_SEARCH] ?: "",
            reminderAt = p[Keys.REMINDER_AT] ?: 0L,
            alarmHour = p[Keys.ALARM_HOUR] ?: -1,
            alarmMinute = p[Keys.ALARM_MINUTE] ?: 0,
            alarmDaily = p[Keys.ALARM_DAILY] ?: true,
            snoozeMinutes = p[Keys.SNOOZE_MINUTES] ?: 5,
            usageLimitsRaw = p[Keys.USAGE_LIMITS] ?: "",
            dndSchedule = p[Keys.DND_SCHEDULE] ?: false,
            quietHoursRaw = p[Keys.QUIET_HOURS] ?: "",
            folderSort = p[Keys.FOLDER_SORT] ?: "self",
            folderOrderRaw = p[Keys.FOLDER_ORDER] ?: "",
            allOrderRaw = p[Keys.ALL_ORDER] ?: "",
            aiModel = p[Keys.AI_MODEL] ?: "",
            aiDownloadId = p[Keys.AI_DOWNLOAD_ID] ?: 0L,
            notesItemsRaw = p[Keys.NOTES_ITEMS] ?: "",
            settingsSimple = p[Keys.SETTINGS_SIMPLE] ?: true,
            timerEndAt = p[Keys.TIMER_END_AT] ?: 0L
        )
    }

    suspend fun saveSettingsSimple(simple: Boolean) {
        context.lightOsDataStore.edit { it[Keys.SETTINGS_SIMPLE] = simple }
    }

    suspend fun saveTimerEndAt(at: Long) {
        context.lightOsDataStore.edit { it[Keys.TIMER_END_AT] = at }
    }

    suspend fun saveNotesItems(raw: String) {
        context.lightOsDataStore.edit { it[Keys.NOTES_ITEMS] = raw }
    }

    suspend fun saveNote(text: String) {
        context.lightOsDataStore.edit { it[Keys.NOTE_TEXT] = text }
    }

    suspend fun saveNightMode(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.NIGHT_MODE] = enabled }
    }

    suspend fun saveKnobOnLeft(onLeft: Boolean) {
        context.lightOsDataStore.edit { it[Keys.KNOB_ON_LEFT] = onLeft }
    }

    suspend fun saveShowBars(show: Boolean) {
        context.lightOsDataStore.edit { it[Keys.SHOW_BARS] = show }
    }

    suspend fun saveGrillHeight(dp: Float) {
        context.lightOsDataStore.edit { it[Keys.GRILL_HEIGHT_DP] = dp }
    }

    suspend fun saveBrightness(pct: Int, auto: Boolean) {
        context.lightOsDataStore.edit {
            it[Keys.BRIGHTNESS_PCT] = pct
            it[Keys.AUTO_BRIGHTNESS] = auto
        }
    }

    suspend fun saveVolume(pct: Int) {
        context.lightOsDataStore.edit { it[Keys.VOLUME_PCT] = pct }
    }

    suspend fun saveHiddenPackages(pkgs: Set<String>) {
        context.lightOsDataStore.edit { it[Keys.HIDDEN_PACKAGES] = pkgs }
    }

    suspend fun saveHiddenPin(pin: String) {
        context.lightOsDataStore.edit { it[Keys.HIDDEN_PIN] = pin }
    }

    suspend fun saveDistractPackages(pkgs: Set<String>) {
        context.lightOsDataStore.edit { it[Keys.DISTRACT_PACKAGES] = pkgs }
    }

    suspend fun saveCustomLabels(map: Map<String, String>) {
        context.lightOsDataStore.edit { it[Keys.CUSTOM_LABELS] = encodeMap(map) }
    }

    suspend fun saveFolderMap(map: Map<String, String>) {
        context.lightOsDataStore.edit { it[Keys.FOLDER_MAP] = encodeMap(map) }
    }

    suspend fun saveFolders(raw: String) {
        context.lightOsDataStore.edit { it[Keys.FOLDERS] = raw }
    }

    suspend fun saveGestureSwipeAll(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.GESTURE_SWIPE_ALL] = enabled }
    }

    suspend fun saveGestureDoubleTapLock(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.GESTURE_DOUBLE_TAP_LOCK] = enabled }
    }

    suspend fun savePauseDurations(normal: Int, night: Int) {
        context.lightOsDataStore.edit {
            it[Keys.PAUSE_NORMAL] = normal
            it[Keys.PAUSE_NIGHT] = night
        }
    }

    suspend fun saveAutoNight(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.AUTO_NIGHT] = enabled }
    }

    suspend fun saveShowNotifDots(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.SHOW_NOTIF_DOTS] = enabled }
    }

    suspend fun saveBlockedPackages(pkgs: Set<String>) {
        context.lightOsDataStore.edit { it[Keys.BLOCKED_PACKAGES] = pkgs }
    }

    suspend fun saveFocusUntil(until: Long) {
        context.lightOsDataStore.edit { it[Keys.FOCUS_UNTIL] = until }
    }

    suspend fun saveAppearance(
        knobCenter: Boolean,
        foldersBottom: Boolean,
        clockSizeSp: Int,
        rowPadDp: Int
    ) {
        context.lightOsDataStore.edit {
            it[Keys.KNOB_CENTER] = knobCenter
            it[Keys.FOLDERS_BOTTOM] = foldersBottom
            it[Keys.CLOCK_SIZE_SP] = clockSizeSp
            it[Keys.ROW_PAD_DP] = rowPadDp
        }
    }

    suspend fun saveAppearanceProfile(id: String) {
        context.lightOsDataStore.edit { it[Keys.APPEARANCE_PROFILE] = id }
    }

    suspend fun saveLookProfiles(raw: String) {
        context.lightOsDataStore.edit { it[Keys.LOOK_PROFILES] = raw }
    }

    suspend fun saveOneHand(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.ONE_HAND] = enabled }
    }

    suspend fun saveLastSearch(text: String) {
        context.lightOsDataStore.edit { it[Keys.LAST_SEARCH] = text }
    }

    suspend fun saveSnoozeMinutes(minutes: Int) {
        context.lightOsDataStore.edit { it[Keys.SNOOZE_MINUTES] = minutes }
    }

    suspend fun saveUsageLimits(raw: String) {
        context.lightOsDataStore.edit { it[Keys.USAGE_LIMITS] = raw }
    }

    suspend fun saveAiModel(fileName: String) {
        context.lightOsDataStore.edit { it[Keys.AI_MODEL] = fileName }
    }

    suspend fun saveAiDownloadId(id: Long) {
        context.lightOsDataStore.edit { it[Keys.AI_DOWNLOAD_ID] = id }
    }

    suspend fun saveAllOrder(raw: String) {
        context.lightOsDataStore.edit { it[Keys.ALL_ORDER] = raw }
    }

    suspend fun saveFolderOrder(raw: String) {
        context.lightOsDataStore.edit { it[Keys.FOLDER_ORDER] = raw }
    }

    suspend fun saveFolderSort(mode: String) {
        context.lightOsDataStore.edit { it[Keys.FOLDER_SORT] = mode }
    }

    suspend fun saveQuietHours(raw: String) {
        context.lightOsDataStore.edit { it[Keys.QUIET_HOURS] = raw }
    }

    suspend fun saveDndSchedule(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.DND_SCHEDULE] = enabled }
    }

    suspend fun saveAlarm(hour: Int, minute: Int, daily: Boolean) {
        context.lightOsDataStore.edit {
            it[Keys.ALARM_HOUR] = hour
            it[Keys.ALARM_MINUTE] = minute
            it[Keys.ALARM_DAILY] = daily
        }
    }

    suspend fun saveReminderAt(at: Long) {
        context.lightOsDataStore.edit { it[Keys.REMINDER_AT] = at }
    }

    suspend fun saveWifiTrigger(raw: String) {
        context.lightOsDataStore.edit { it[Keys.WIFI_TRIGGER] = raw }
    }

    suspend fun saveLastBackup(at: Long) {
        context.lightOsDataStore.edit { it[Keys.LAST_BACKUP] = at }
    }

    suspend fun saveAutoProfile(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.AUTO_PROFILE] = enabled }
    }

    suspend fun saveGesturePanel(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.GESTURE_PANEL] = enabled }
    }

    suspend fun saveFolderRows(rows: Int) {
        context.lightOsDataStore.edit { it[Keys.FOLDER_ROWS] = rows }
    }

    suspend fun saveCompactDock(compact: Boolean) {
        context.lightOsDataStore.edit { it[Keys.COMPACT_DOCK] = compact }
    }

    suspend fun saveBottomShortcuts(left: String, right: String) {
        context.lightOsDataStore.edit {
            it[Keys.BOTTOM_LEFT] = left
            it[Keys.BOTTOM_RIGHT] = right
        }
    }

    suspend fun saveFocusSchedule(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.FOCUS_SCHEDULE] = enabled }
    }

    suspend fun saveSetupDone(done: Boolean) {
        context.lightOsDataStore.edit { it[Keys.SETUP_DONE] = done }
    }

    suspend fun saveVoiceAi(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.VOICE_AI] = enabled }
    }

    suspend fun saveSortFoldersAZ(enabled: Boolean) {
        context.lightOsDataStore.edit { it[Keys.SORT_FOLDERS_AZ] = enabled }
    }

    suspend fun saveShortcutSlots(count: Int) {
        context.lightOsDataStore.edit { it[Keys.SHORTCUT_SLOTS] = count }
    }

    suspend fun saveShortcuts(raw: String) {
        context.lightOsDataStore.edit { it[Keys.SHORTCUTS] = raw }
    }

    suspend fun saveSwipeHintSeen(count: Int) {
        context.lightOsDataStore.edit { it[Keys.SWIPE_HINT_SEEN] = count }
    }

    companion object {
        fun encodeMap(map: Map<String, String>): String =
            map.entries.joinToString("\n") { "${it.key}=${it.value.replace("\n", " ")}" }

        fun decodeMap(raw: String): Map<String, String> =
            raw.lineSequence()
                .mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx > 0) line.substring(0, idx) to line.substring(idx + 1) else null
                }
                .toMap()
    }
}
