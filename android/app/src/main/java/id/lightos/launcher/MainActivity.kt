package id.lightos.launcher

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt

private object LpColors {
    val Black = Color(0xFF000000)
    val Surface = Color(0xFF0A0A0A)
    val SurfaceAlt = Color(0xFF121214)
    val Border = Color(0xFF222226)
    val White = Color(0xFFF5F5F3)
    val Gray = Color(0xFF9A9A98)
    val Dim = Color(0xFF4F4F4D)
    val GrillDot = Color(0xFF2A2A2C)
    val TrackBg = Color(0xFF141416)
}

private const val FOCUS_PAUSE_SECONDS = 15
private const val FOCUS_DURATION_MS = 30L * 60L * 1000L

enum class KnobMode { NAV, VOLUME, BRIGHTNESS }
enum class RingerState(val label: String) { AKTIF("AKTIF"), GETAR("GETAR"), HENING("HENING") }

/** Tipe entri bawaan yang membuka layar di dalam LightOS. */
private val ToolTypes = setOf("tool-notes", "tool-calc", "tool-timer", "tool-phone", "tool-sms", "settings")

data class AppEntry(
    val name: String,
    val packageName: String = "",
    val note: String = "",
    val type: String = "app" // app | distract | tool-notes | tool-calc | tool-timer | settings
)

data class FolderEntry(
    val id: String,
    val name: String,
    val hasNotif: Boolean = false,
    val apps: List<AppEntry>
)

data class ChatMsg(val isUser: Boolean, val text: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LightOSApp()
        }
    }
}

@Composable
fun LightOSApp() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val store = remember { LightOsStore(context) }
    val scope = rememberCoroutineScope()

    // Clock, date, battery, day progress
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPct(context)) }
    var screenTimeText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            now = Calendar.getInstance()
            batteryPct = readBatteryPct(context)
            delay(15_000L)
        }
    }

    // Screen time nyata (UsageStatsManager), diperbarui tiap menit
    LaunchedEffect(Unit) {
        while (true) {
            screenTimeText = readScreenTimeToday(context)
            delay(60_000L)
        }
    }

    val clockText = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time) }
    val dateText = remember(now) {
        SimpleDateFormat("EEE, d MMM", Locale("id", "ID")).format(now.time)
    }
    val dayProgress = remember(now) {
        ((now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) / 1440f).coerceIn(0f, 1f)
    }

    // Installed apps
    val installedApps = remember { loadInstalledApps(context) }

    // Hidden apps, PIN, custom labels, folder assignments, distract list
    var hiddenPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hiddenPin by remember { mutableStateOf("0000") }
    var distractPackages by remember { mutableStateOf(setOf("com.whatsapp", "com.instagram.android", "com.google.android.youtube")) }
    var customLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var folderMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // Tata letak folder layar utama (bisa diubah lewat Mode Tata Letak)
    var foldersDef by remember { mutableStateOf(HomeLayout.defaults()) }
    var gestureSwipeAll by remember { mutableStateOf(true) }
    var gestureDoubleTapLock by remember { mutableStateOf(true) }
    var swipeHintSeen by remember { mutableIntStateOf(0) }
    var shortcuts by remember { mutableStateOf(Shortcuts.defaults()) }
    var shortcutSlotCount by remember { mutableIntStateOf(4) }
    var notifAccessOn by remember { mutableStateOf(false) }
    var dragTargetIdx by remember { mutableIntStateOf(-1) }
    // Preferensi perilaku
    var pauseNormal by remember { mutableIntStateOf(5) }
    var pauseNight by remember { mutableIntStateOf(10) }
    var autoNight by remember { mutableStateOf(false) }
    var showNotifDots by remember { mutableStateOf(true) }
    var sortFoldersAZ by remember { mutableStateOf(false) }
    var voiceAi by remember { mutableStateOf(true) }
    // Kalender (Fokus Hari Ini)
    var calendarAccess by remember { mutableStateOf(hasCalendarAccess(context)) }
    var focusLine by remember { mutableStateOf("") }
    var blockedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var setupDone by remember { mutableStateOf(false) }
    var restoreDraft by remember { mutableStateOf("") }
    var restoreNote by remember { mutableStateOf("") }
    var blockedApp by remember { mutableStateOf<AppEntry?>(null) }
    // Fokus
    var focusUntil by remember { mutableLongStateOf(0L) }
    var focusSchedule by remember { mutableStateOf(false) }
    // Dua pintasan bar bawah (bisa diganti)
    var bottomLeft by remember { mutableStateOf(ShortcutDef("builtin", "tool:notes")) }
    var bottomRight by remember { mutableStateOf(ShortcutDef("action", "all")) }
    var shortcutTarget by remember { mutableStateOf("left") }
    // Tampilan (bisa diatur langsung)
    var knobCenter by remember { mutableStateOf(true) }
    var foldersBottom by remember { mutableStateOf(true) }
    var clockSizeSp by remember { mutableIntStateOf(38) }
    var rowPadDp by remember { mutableIntStateOf(13) }
    var compactDock by remember { mutableStateOf(false) }
    var folderRows by remember { mutableIntStateOf(5) }
    var expandedSetting by remember { mutableStateOf<String?>(null) }
    var appearanceProfile by remember { mutableStateOf("siang") }
    var lastChanged by remember { mutableStateOf<String?>(null) }
    var lastChangedTick by remember { mutableIntStateOf(0) }
    var settingsQuery by remember { mutableStateOf("") }
    var customProfiles by remember { mutableStateOf<List<LookProfile>>(emptyList()) }
    var autoProfile by remember { mutableStateOf(false) }
    var undoSnapshot by remember { mutableStateOf<LookProfile?>(null) }
    var undoTick by remember { mutableIntStateOf(0) }
    var dialNumber by remember { mutableStateOf("") }
    var smsThreads by remember { mutableStateOf<List<SmsThread>>(emptyList()) }
    var smsLoaded by remember { mutableStateOf(false) }
    var smsDenied by remember { mutableStateOf(false) }
    var unreadSms by remember { mutableIntStateOf(0) }
    var importNote by remember { mutableStateOf("") }
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetFraction by remember { mutableFloatStateOf(0.58f) }
    var gesturePanel by remember { mutableStateOf(true) }
    var lastBackupAt by remember { mutableStateOf(0L) }
    var wifiTrigger by remember { mutableStateOf("") }
    var wifiNow by remember { mutableStateOf("") }
    var oneHand by remember { mutableStateOf(false) }
    var lastSearch by remember { mutableStateOf("") }
    var reminderAt by remember { mutableStateOf(0L) }
    var alarmHour by remember { mutableStateOf(-1) }
    var alarmMinute by remember { mutableStateOf(0) }
    var alarmDaily by remember { mutableStateOf(true) }
    var alarmFiredKey by remember { mutableStateOf("") }
    var alarmRinging by remember { mutableStateOf(false) }
    var snoozeUntil by remember { mutableStateOf(0L) }
    var snoozeMinutes by remember { mutableIntStateOf(5) }
    var usageLimits by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var limitEditing by remember { mutableStateOf<String?>(null) }
    var dndSchedule by remember { mutableStateOf(false) }
    var dndAuto by remember { mutableStateOf(false) }
    var warnedLimits by remember { mutableStateOf<Set<String>>(emptySet()) }
    var quietHours by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var quietEditing by remember { mutableStateOf<String?>(null) }
    var blockedReason by remember { mutableStateOf("") }
    var folderSort by remember { mutableStateOf("self") }
    var folderOrder by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reorderMode by remember { mutableStateOf(false) }
    var allOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var allReorder by remember { mutableStateOf(false) }
    // Model AI luring (GGUF) — diunduh ke folder aplikasi
    var aiModel by remember { mutableStateOf("") }
    var aiDownloadId by remember { mutableLongStateOf(0L) }
    var aiDownloadName by remember { mutableStateOf("") }
    var aiProgress by remember { mutableIntStateOf(0) }
    var aiImportNote by remember { mutableStateOf("") }
    var localAi by remember { mutableStateOf<LocalAi?>(null) }
    var aiThinking by remember { mutableStateOf(false) }
    // Tiga giliran terakhir dikirim ulang sebagai konteks supaya model tidak lupa
    val aiHistory = remember { mutableStateListOf<Pair<String, String>>() }
    var settingsTab by remember { mutableStateOf("all") } // all | display | function
    var shortcutSlot by remember { mutableIntStateOf(0) }
    var undoFolder by remember { mutableStateOf<FolderDef?>(null) }
    var undoFolderIndex by remember { mutableIntStateOf(0) }
    var dragAppIdx by remember { mutableIntStateOf(-1) }
    var dragAppTarget by remember { mutableIntStateOf(-1) }
    var dragAppOffsetY by remember { mutableFloatStateOf(0f) }
    var dragFolderIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    // Helper to apply custom label & distract flag
    fun decorateApp(entry: AppEntry): AppEntry {
        val label = if (entry.packageName.isNotEmpty()) customLabels[entry.packageName] ?: entry.name else entry.name
        val isDistract = entry.packageName.isNotEmpty() && distractPackages.contains(entry.packageName)
        val type = when {
            entry.type.startsWith("tool-") || entry.type == "settings" -> entry.type
            isDistract -> "distract"
            else -> entry.type
        }
        return entry.copy(name = label, type = type, note = if (isDistract && entry.note.isEmpty()) "Jeda" else entry.note)
    }

    // Folder layar utama: urutan & nama dari foldersDef, isi dari items + folderMap
    val folders: List<FolderEntry> = remember(
        installedApps, foldersDef, folderMap, customLabels, hiddenPackages, distractPackages, sortFoldersAZ
    ) {
        foldersDef.map { def ->
            val installedInFolder = installedApps
                .filter { folderMap[it.packageName] == def.id && !hiddenPackages.contains(it.packageName) }
                .map { decorateApp(it) }
            val fromTokens = def.items
                .mapNotNull { HomeLayout.entryFor(it, installedApps) }
                .filter { !hiddenPackages.contains(it.packageName) }
                .map { decorateApp(it) }
            FolderEntry(
                id = def.id,
                name = def.name,
                hasNotif = def.id == "komunikasi",
                apps = (fromTokens + installedInFolder)
                    .distinctBy { it.packageName.ifEmpty { it.name } }
            )
        }.let { list -> if (sortFoldersAZ) list.sortedBy { it.name.lowercase() } else list }
    }

    // UI State
    var view by remember { mutableStateOf("home") } // home | folder | folder-add | all | layout | folder-edit | folder-pick | pause | notes | calc | timer | settings | settings-sub | app-menu | hidden-pin | hidden-apps
    var previousView by remember { mutableStateOf("home") }
    var currentFolder by remember { mutableStateOf<FolderEntry?>(null) }
    var settingsGroup by remember { mutableStateOf("display") }
    var settingsSimple by remember { mutableStateOf(true) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    var nightMode by remember { mutableStateOf(false) }
    var grillHeight by remember { mutableStateOf(165.dp) }
    var knobOnLeft by remember { mutableStateOf(true) }
    var showBars by remember { mutableStateOf(true) }
    var torchOn by remember { mutableStateOf(false) }

    // Knob & vertical HUD
    var knobMode by remember { mutableStateOf(KnobMode.NAV) }
    var knobOffset by remember { mutableFloatStateOf(0f) }
    var volumePct by remember { mutableIntStateOf(60) }
    var ringerState by remember { mutableStateOf(RingerState.AKTIF) }
    var brightnessPct by remember { mutableIntStateOf(90) }
    var autoBrightness by remember { mutableStateOf(false) }
    var hudVisible by remember { mutableStateOf(false) }
    var hudLabel by remember { mutableStateOf("") }
    var hudPercent by remember { mutableFloatStateOf(0.6f) }
    var hudStyle by remember { mutableStateOf("") } // "" | "vibrate" | "muted"
    var hudTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(hudTrigger) {
        if (hudTrigger > 0) {
            hudVisible = true
            delay(1200L)
            hudVisible = false
        }
    }

    // Tools state
    var noteText by remember { mutableStateOf("Belanja besok:\n- Kopi hitam\n- Buku catatan kecil") }
    var notes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }
    var noteEditingId by remember { mutableLongStateOf(0L) }

    var selectedAppForMenu by remember { mutableStateOf<AppEntry?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var showRenameInput by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }

    var pinInput by remember { mutableStateOf("") }
    var pinPurpose by remember { mutableStateOf("unlock") } // "unlock" | "change"
    var pinError by remember { mutableStateOf("") }

    // Mode Tata Letak
    var editFolderId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteFolder by remember { mutableStateOf(false) }
    var a11yOn by remember { mutableStateOf(false) }
    var adminOn by remember { mutableStateOf(false) }

    // Restore persisted settings & note on launch
    // Status timer dipakai juga saat memulihkan sisa waktu setelah aplikasi dibuka
    var timerSeconds by remember { mutableIntStateOf(300) }
    var timerFinished by remember { mutableStateOf(false) }
    var timerRunning by remember { mutableStateOf(false) }
    var timerEndAt by remember { mutableLongStateOf(0L) }

    // Timer: hitung sisa dari waktu akhir supaya tetap benar setelah aplikasi dibuka ulang
    fun syncTimerSession() {
        val target = timerEndAt
        scope.launch { store.saveTimerEndAt(target) }
    }

    fun timerStart() {
        timerFinished = false
        if (timerSeconds <= 0) timerSeconds = 300
        timerEndAt = System.currentTimeMillis() + timerSeconds * 1000L
        timerRunning = true
        syncTimerSession()
    }

    fun timerStop() {
        timerRunning = false
        timerEndAt = 0L
        syncTimerSession()
    }

    fun timerPreset(seconds: Int) {
        timerSeconds = seconds
        timerFinished = false
        if (timerRunning) timerEndAt = System.currentTimeMillis() + seconds * 1000L else timerEndAt = 0L
        syncTimerSession()
    }

    LaunchedEffect(Unit) {
        val saved = store.prefsFlow.first()
        noteText = saved.noteText
        val savedNotes = Notes.decode(saved.notesItemsRaw)
        if (saved.timerEndAt > 0L) {
            val left = ((saved.timerEndAt - System.currentTimeMillis()) / 1000L).toInt()
            if (left > 0) {
                timerSeconds = left
                timerEndAt = saved.timerEndAt
                timerRunning = true
            } else {
                timerSeconds = 0
                timerFinished = true
                scope.launch { store.saveTimerEndAt(0L) }
            }
        }
        notes = if (savedNotes.isNotEmpty()) {
            savedNotes
        } else if (saved.noteText.isNotBlank()) {
            // migrasi catatan tunggal lama → satu catatan di daftar
            listOf(NoteItem(id = System.currentTimeMillis(), text = saved.noteText, updatedAt = System.currentTimeMillis()))
        } else {
            emptyList()
        }
        if (savedNotes.isEmpty() && notes.isNotEmpty()) {
            store.saveNotesItems(Notes.encode(notes))
        }
        nightMode = saved.nightMode
        knobOnLeft = saved.knobOnLeft
        showBars = saved.showBars
        grillHeight = saved.grillHeightDp.dp
        brightnessPct = saved.brightnessPct
        autoBrightness = saved.autoBrightness
        volumePct = saved.volumePct
        hiddenPackages = saved.hiddenPackages
        hiddenPin = saved.hiddenPin
        distractPackages = saved.distractPackages
        customLabels = LightOsStore.decodeMap(saved.customLabelsRaw)
        folderMap = LightOsStore.decodeMap(saved.folderMapRaw)
        HomeLayout.decode(saved.foldersRaw)?.let { foldersDef = it }
        gestureSwipeAll = saved.gestureSwipeAll
        gestureDoubleTapLock = saved.gestureDoubleTapLock
        swipeHintSeen = saved.swipeHintSeen
        Shortcuts.decode(saved.shortcutsRaw)?.let { shortcuts = it }
        shortcutSlotCount = saved.shortcutSlots.coerceIn(3, 5)
        pauseNormal = saved.pauseNormal
        pauseNight = saved.pauseNight
        autoNight = saved.autoNight
        showNotifDots = saved.showNotifDots
        sortFoldersAZ = saved.sortFoldersAZ
        voiceAi = saved.voiceAi
        blockedPackages = saved.blockedPackages
        focusUntil = if (saved.focusUntil > System.currentTimeMillis()) saved.focusUntil else 0L
        focusSchedule = saved.focusSchedule
        Shortcuts.decodeOne(saved.bottomLeft)?.let { bottomLeft = it }
        Shortcuts.decodeOne(saved.bottomRight)?.let { bottomRight = it }
        knobCenter = saved.knobCenter
        foldersBottom = saved.foldersBottom
        clockSizeSp = saved.clockSizeSp
        rowPadDp = saved.rowPadDp
        compactDock = saved.compactDock
        folderRows = saved.folderRows
        appearanceProfile = saved.appearanceProfile
        gesturePanel = saved.gesturePanel
        customProfiles = LookProfiles.decode(saved.lookProfilesRaw)
        autoProfile = saved.autoProfile
        wifiTrigger = saved.wifiTrigger
        oneHand = saved.oneHand
        lastSearch = saved.lastSearch
        reminderAt = saved.reminderAt
        alarmHour = saved.alarmHour
        alarmMinute = saved.alarmMinute
        alarmDaily = saved.alarmDaily
        snoozeMinutes = saved.snoozeMinutes.coerceIn(1, 60)
        usageLimits = LightOsStore.decodeMap(saved.usageLimitsRaw)
        dndSchedule = saved.dndSchedule
        quietHours = LightOsStore.decodeMap(saved.quietHoursRaw)
        folderSort = saved.folderSort
        folderOrder = LightOsStore.decodeMap(saved.folderOrderRaw)
        allOrder = saved.allOrderRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }
        aiModel = saved.aiModel
        aiDownloadId = saved.aiDownloadId
        settingsSimple = saved.settingsSimple
        setupDone = saved.setupDone
        if (!saved.setupDone) view = "setup"
        notifAccessOn = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)
        a11yOn = LockHelper.isAccessibilityEnabled(context)
        adminOn = LockHelper.isDeviceAdminActive(context)
    }

    // Undo hapus folder otomatis hilang setelah 5 detik
    LaunchedEffect(undoFolder) {
        if (undoFolder != null) {
            delay(5000L)
            undoFolder = null
        }
    }

    val hourNow = now.get(Calendar.HOUR_OF_DAY)
    val scheduledFocus = focusSchedule && (hourNow >= 22 || hourNow < 6)
    val focusActive = scheduledFocus || focusUntil > now.timeInMillis
    val focusRemainingMin = if (focusUntil > now.timeInMillis) {
        (((focusUntil - now.timeInMillis) / 60_000L) + 1).toInt()
    } else 0

    LaunchedEffect(now, scheduledFocus) {
        if (focusUntil in 1..now.timeInMillis) {
            focusUntil = 0L
            store.saveFocusUntil(0L)
        }
        if (scheduledFocus && !nightMode) {
            nightMode = true
            store.saveNightMode(true)
        }
    }

    // Agenda hari ini (Kalender) -> Fokus Hari Ini
    LaunchedEffect(calendarAccess) {
        while (true) {
            focusLine = readNextCalendarEvent(context)
            delay(60_000L)
        }
    }

    // Mode malam otomatis 22:00 - 06:00
    LaunchedEffect(autoNight, now) {
        if (autoNight) {
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val shouldBeNight = hour >= 22 || hour < 6
            if (shouldBeNight != nightMode) {
                nightMode = shouldBeNight
                scope.launch { store.saveNightMode(shouldBeNight) }
            }
        }
    }

    // Segarkan status izin setiap kali masuk Pengaturan
    LaunchedEffect(view, settingsGroup) {
        if (view == "settings" || view == "settings-sub" || view == "setup" || view == "diagnostics" || view == "restore") {
            a11yOn = LockHelper.isAccessibilityEnabled(context)
            adminOn = LockHelper.isDeviceAdminActive(context)
            notifAccessOn = NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
            screenTimeText = readScreenTimeToday(context)
        }
    }
    val chatMessages = remember { mutableStateListOf<ChatMsg>() }
    var calcVal by remember { mutableStateOf("0") }
    var calcHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(timerFinished) {
        if (!timerFinished) return@LaunchedEffect
        var count = 0
        while (count < 8) {
            runCatching {
                val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                }
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(450, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(450)
                }
            }
            count += 1
            delay(2600)
        }
    }
    LaunchedEffect(timerRunning) {
        if (timerRunning && timerSeconds > 0) timerFinished = false
        while (timerRunning && timerSeconds > 0) {
            delay(1000L)
            timerSeconds--
        }
        if (timerSeconds == 0) {
            timerRunning = false
            timerFinished = true
            timerEndAt = 0L
            scope.launch { store.saveTimerEndAt(0L) }
            runCatching {
                val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                }
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(600, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(600)
                }
            }
            runCatching {
                val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 90)
                tone.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900)
                delay(1000)
                tone.release()
            }
            chatMessages.add(ChatMsg(false, "Timer selesai."))
        }
    }

    // Mindful pause state
    var pauseApp by remember { mutableStateOf<AppEntry?>(null) }
    var pauseRemaining by remember { mutableIntStateOf(5) }
    LaunchedEffect(view, pauseApp) {
        if (view == "pause") {
            pauseRemaining = when {
                focusActive -> FOCUS_PAUSE_SECONDS
                nightMode -> pauseNight
                else -> pauseNormal
            }
            while (pauseRemaining > 0) {
                delay(1000L)
                pauseRemaining--
            }
        }
    }

    // AI Voice & compact chat log
    var listening by remember { mutableStateOf(false) }
    var showTextInput by remember { mutableStateOf(false) }
    var aiInput by remember { mutableStateOf("") }
    var voiceSampleIdx by remember { mutableIntStateOf(0) }

    fun goHome() {
        reorderMode = false
        allReorder = false
        view = "home"
        currentFolder = null
        selectedIndex = 0
        confirmDeleteFolder = false
    }

    // ---- Mode Tata Letak ----
    fun saveLayout(next: List<FolderDef>) {
        foldersDef = next
        scope.launch { store.saveFolders(HomeLayout.encode(next)) }
    }

    fun openLayoutEditor() {
        confirmDeleteFolder = false
        view = "layout"
    }

    fun addFolder() {
        val newDef = FolderDef(
            id = HomeLayout.newId(),
            name = "Folder ${foldersDef.size + 1}",
            glyph = "▤",
            items = emptyList()
        )
        saveLayout(foldersDef + newDef)
        editFolderId = newDef.id
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun moveFolder(index: Int, delta: Int) {
        val target = index + delta
        if (target !in foldersDef.indices) return
        val list = foldersDef.toMutableList()
        val item = list.removeAt(index)
        list.add(target, item)
        saveLayout(list)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun updateFolder(id: String, transform: (FolderDef) -> FolderDef) {
        saveLayout(foldersDef.map { if (it.id == id) transform(it) else it })
    }

    fun deleteFolder(id: String) {
        val idx = foldersDef.indexOfFirst { it.id == id }
        if (idx >= 0) {
            undoFolder = foldersDef[idx]
            undoFolderIndex = idx
        }
        saveLayout(foldersDef.filterNot { it.id == id })
        editFolderId = null
        confirmDeleteFolder = false
        view = "layout"
    }

    fun undoDeleteFolder() {
        val back = undoFolder ?: return
        val list = foldersDef.toMutableList()
        list.add(undoFolderIndex.coerceIn(0, list.size), back)
        saveLayout(list)
        undoFolder = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun toggleToken(def: FolderDef, token: String) {
        val items = if (def.items.contains(token)) def.items - token else def.items + token
        updateFolder(def.id) { it.copy(items = items) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun togglePackage(def: FolderDef, pkg: String) {
        val next = folderMap.toMutableMap()
        if (next[pkg] == def.id) next.remove(pkg) else next[pkg] = def.id
        folderMap = next
        scope.launch { store.saveFolderMap(next) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // ---- Gestur ----
    fun openAllApps() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (swipeHintSeen < 3) {
            swipeHintSeen += 1
            scope.launch { store.saveSwipeHintSeen(swipeHintSeen) }
        }
        view = "all"
        selectedIndex = 0
    }

    fun lockDevice() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!LockHelper.lock(context)) {
            settingsGroup = "gesture"
            view = "settings-sub"
        }
    }

    // ---- Pintasan (4 slot) ----
    fun saveShortcuts(next: List<ShortcutDef?>) {
        shortcuts = next
        scope.launch { store.saveShortcuts(Shortcuts.encode(next)) }
    }

    fun applyBottomShortcut(def: ShortcutDef) {
        if (shortcutTarget == "left") bottomLeft = def else bottomRight = def
        scope.launch {
            store.saveBottomShortcuts(
                Shortcuts.encodeOne(bottomLeft),
                Shortcuts.encodeOne(bottomRight)
            )
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        view = "home"
    }

    fun setShortcut(slot: Int, value: ShortcutDef?) {
        val next = shortcuts.toMutableList()
        while (next.size < 5) next.add(null)
        if (slot in next.indices) next[slot] = value
        saveShortcuts(next)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        view = "home"
    }

    // Geser melewati ujung daftar (overscroll) -> semua aplikasi
    val overscrollAccum = remember { mutableFloatStateOf(0f) }
    val onOverscrollOpen by rememberUpdatedState { openAllApps() }
    val drawerOverscroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0f) {
                    overscrollAccum.floatValue += available.y
                    if (overscrollAccum.floatValue > 140f) {
                        overscrollAccum.floatValue = 0f
                        onOverscrollOpen()
                    }
                } else if (available.y < 0f) {
                    overscrollAccum.floatValue = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                overscrollAccum.floatValue = 0f
                return Velocity.Zero
            }
        }
    }

    fun navigateBack() {
        when (view) {
            "settings-sub" -> view = "settings"
            "hidden-pin", "hidden-apps", "distract-list" -> view = "settings-sub"
            "folder-add" -> view = "folder"
            "app-menu" -> view = previousView
            "folder-edit" -> view = "layout"
            "folder-pick" -> view = "folder-edit"
            "shortcut-pick" -> view = "home"
            "restore", "diagnostics", "ai-model" -> view = "settings-sub"
            "blocked" -> goHome()
            "setup" -> {
                setupDone = true
                scope.launch { store.saveSetupDone(true) }
                goHome()
            }
            "layout" -> {
                confirmDeleteFolder = false
                goHome()
            }
            "home" -> Unit
            else -> goHome()
        }
    }

    // Jumlah pesan belum dibaca diperbarui tiap menit, tanpa meminta izin
    LaunchedEffect(Unit) {
        while (true) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
            unreadSms = if (granted) SmsBox.unreadCount(context) else 0
            delay(60_000L)
        }
    }

    // Alarm jam tertentu: sekali per menit, getar pola panjang + notifikasi
    LaunchedEffect(now, alarmHour, alarmMinute, alarmDaily) {
        if (alarmHour < 0) return@LaunchedEffect
        if (now.get(Calendar.HOUR_OF_DAY) == alarmHour && now.get(Calendar.MINUTE) == alarmMinute) {
            val key = "${now.get(Calendar.DAY_OF_YEAR)}-$alarmHour-$alarmMinute"
            if (alarmFiredKey != key) {
                alarmFiredKey = key
                hudLabel = "ALARM"
                hudPercent = 1f
                hudTrigger++
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                vibratePattern(context, true)
                postReminderNotification(
                    context,
                    "Alarm ${alarmHour.toString().padStart(2, '0')}:${alarmMinute.toString().padStart(2, '0')}"
                )
                alarmRinging = true
                if (!alarmDaily) {
                    alarmHour = -1
                    scope.launch { store.saveAlarm(-1, alarmMinute, alarmDaily) }
                }
            }
        }
    }

    // Batas pemakaian harian per aplikasi + Jangan Ganggu otomatis 22:00–06:00
    LaunchedEffect(now, usageLimits, dndSchedule, alarmRinging) {
        if (usageLimits.isNotEmpty()) {
            val day = now.get(Calendar.DAY_OF_YEAR)
            topAppsToday(context, 20).forEach { (pkg, menit) ->
                val limit = usageLimits[pkg]?.toIntOrNull() ?: return@forEach
                val key = "$pkg-$day"
                if (limit > 0 && menit >= limit.toLong() && key !in warnedLimits) {
                    warnedLimits = warnedLimits + key
                    val nama = installedApps.firstOrNull { it.packageName == pkg }?.name
                        ?: pkg.substringAfterLast('.')
                    hudLabel = "BATAS ${menit}m"
                    hudPercent = 1f
                    hudTrigger++
                    vibratePattern(context, false)
                    postReminderNotification(context, "Batas $limit mnt tercapai: $nama")
                }
            }
        }
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val inWindow = hour >= 22 || hour < 6
        val granted = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted
        if (dndSchedule && granted) {
            if (inWindow && !alarmRinging && snoozeUntil == 0L && !dndAuto) {
                dndAuto = true
                ringerState = RingerState.HENING
                setDeviceRinger(context, RingerState.HENING)
                hudLabel = "HENING"
                hudPercent = 1f
                hudTrigger++
            } else if ((!inWindow || alarmRinging) && dndAuto) {
                dndAuto = false
                ringerState = RingerState.AKTIF
                setDeviceRinger(context, RingerState.AKTIF)
            }
        }
    }

    // Tunda alarm 5 menit
    LaunchedEffect(snoozeUntil, now) {
        if (snoozeUntil > 0L && System.currentTimeMillis() >= snoozeUntil) {
            snoozeUntil = 0L
            alarmRinging = true
            vibratePattern(context, true)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Pengingat: bunyi HUD + notifikasi saat waktunya tiba
    LaunchedEffect(reminderAt, now) {
        if (reminderAt <= 0L) return@LaunchedEffect
        if (System.currentTimeMillis() >= reminderAt) {
            reminderAt = 0L
            scope.launch { store.saveReminderAt(0L) }
            hudLabel = "PENGINGAT"
            hudPercent = 1f
            hudTrigger++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vibratePattern(context, false)
            postReminderNotification(context, "Pengingat LightOS")
        }
    }

    // Sorotan baris yang baru diubah hilang sendiri setelah 1,6 detik
    LaunchedEffect(lastChangedTick) {
        if (lastChangedTick > 0) {
            delay(1600)
            lastChanged = null
        }
    }

    BackHandler(enabled = view != "home") {
        navigateBack()
    }

    BackHandler(enabled = sheetOpen) {
        sheetOpen = false
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val ssid = LightOsWifi.currentSsid(context)
            wifiNow = ssid
            if (ssid.isNotEmpty()) {
                wifiTrigger = "$ssid|$appearanceProfile"
                scope.launch { store.saveWifiTrigger(wifiTrigger) }
            }
        }
    }

    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        smsThreads = if (granted) SmsBox.loadThreads(context) else emptyList()
        unreadSms = if (granted) SmsBox.unreadCount(context) else 0
        smsLoaded = true
        smsDenied = !granted
    }

    // Jam tenang per app: nilai "mulai-selesai" dalam jam (mis. "21-06")
    fun inQuietHours(pkg: String, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        val raw = quietHours[pkg] ?: return false
        val mulai = raw.substringBefore("-").toIntOrNull() ?: return false
        val selesai = raw.substringAfter("-", "").toIntOrNull() ?: return false
        return if (mulai <= selesai) hour in mulai until selesai
        else hour >= mulai || hour < selesai
    }

    // Kunci stabil untuk urutan isi folder (paket, atau nama untuk alat bawaan)
    fun appKey(entry: AppEntry): String = entry.packageName.ifBlank { entry.name }

    // Pindahkan app di daftar Semua Aplikasi, lalu simpan urutannya
    fun moveAllApp(apps: List<AppEntry>, from: Int, to: Int) {
        if (apps.isEmpty()) return
        val keys = apps.map { appKey(it) }.toMutableList()
        if (from !in keys.indices || to !in keys.indices || from == to) return
        val moved = keys.removeAt(from)
        keys.add(to, moved)
        allOrder = keys
        scope.launch { store.saveAllOrder(keys.joinToString(",")) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Pindahkan satu app ke posisi lain, lalu simpan urutan folder itu
    fun moveFolderAppTo(folderId: String, apps: List<AppEntry>, from: Int, to: Int) {
        if (apps.isEmpty()) return
        val keys = apps.map { appKey(it) }.toMutableList()
        if (from !in keys.indices || to !in keys.indices || from == to) return
        val moved = keys.removeAt(from)
        keys.add(to, moved)
        folderOrder = folderOrder + (folderId to keys.joinToString(","))
        scope.launch { store.saveFolderOrder(LightOsStore.encodeMap(folderOrder)) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Geser satu app satu langkah (tombol ▲ ▼)
    fun moveFolderApp(folderId: String, apps: List<AppEntry>, index: Int, delta: Int) {
        moveFolderAppTo(folderId, apps, index, index + delta)
    }

    fun openEntry(entry: AppEntry) {
        if (entry.packageName.isNotEmpty() && inQuietHours(entry.packageName)) {
            blockedApp = entry
            blockedReason = "Jam tenang"
            view = "blocked"
            return
        }
        if (entry.packageName.isNotEmpty() && blockedPackages.contains(entry.packageName)) {
            blockedApp = entry
            blockedReason = "Blokir"
            view = "blocked"
            return
        }
        when (entry.type) {
            "tool-notes" -> view = "notes"
            "tool-calc" -> view = "calc"
            "tool-timer" -> view = "timer"
            "tool-phone" -> {
                dialNumber = ""
                view = "phone"
            }
            "tool-sms" -> {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_SMS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    smsThreads = SmsBox.loadThreads(context)
                    unreadSms = SmsBox.unreadCount(context)
                    smsLoaded = true
                    smsDenied = false
                } else {
                    smsLauncher.launch(Manifest.permission.READ_SMS)
                }
                view = "sms"
            }
            "settings" -> view = "settings"
            "distract" -> {
                pauseApp = entry
                view = "pause"
            }
            else -> {
                if (entry.packageName.isNotEmpty()) {
                    launchApp(context, entry.packageName)
                }
            }
        }
    }

    fun bottomOptions(): List<ShortcutDef> = listOf(
        ShortcutDef("builtin", "tool:notes"),
        ShortcutDef("builtin", "tool:calc"),
        ShortcutDef("builtin", "tool:timer"),
        ShortcutDef("action", "all"),
        ShortcutDef("action", "focus"),
        ShortcutDef("action", "lock"),
        ShortcutDef("action", "settings")
    )

    fun saveAppearance() {
        scope.launch { store.saveAppearance(knobCenter, foldersBottom, clockSizeSp, rowPadDp) }
    }

    fun profileLabel(id: String): String {
        LookProfiles.builtIn(id)?.let { return it.label }
        customProfiles.firstOrNull { it.id == id }?.let { return it.label }
        return "Khusus"
    }

    // Nilai desain saat ini, dibungkus sebagai profil (dipakai untuk simpan & undo)
    fun currentLook(label: String = "Sekarang", id: String = "snap"): LookProfile = LookProfile(
        id = id,
        label = label,
        grillDp = grillHeight.value.toInt(),
        knobCenter = knobCenter,
        knobOnLeft = knobOnLeft,
        foldersBottom = foldersBottom,
        clockSizeSp = clockSizeSp,
        rowPadDp = rowPadDp,
        folderRows = folderRows,
        compactDock = compactDock,
        nightMode = nightMode
    )

    fun applyLook(p: LookProfile, markAs: String = p.id) {
        grillHeight = p.grillDp.dp
        knobCenter = p.knobCenter
        knobOnLeft = p.knobOnLeft
        foldersBottom = p.foldersBottom
        clockSizeSp = p.clockSizeSp
        rowPadDp = p.rowPadDp
        folderRows = p.folderRows
        compactDock = p.compactDock
        nightMode = p.nightMode
        appearanceProfile = markAs
        saveAppearance()
        scope.launch {
            store.saveGrillHeight(grillHeight.value)
            store.saveKnobOnLeft(knobOnLeft)
            store.saveFolderRows(folderRows)
            store.saveCompactDock(compactDock)
            store.saveNightMode(nightMode)
            store.saveAppearanceProfile(markAs)
        }
    }

    // Profil tampilan: satu ketukan mengubah seluruh nilai desain sekaligus
    fun applyProfile(id: String) {
        val profile = LookProfiles.builtIn(id) ?: customProfiles.firstOrNull { it.id == id }
        if (profile != null) applyLook(profile, id)
    }

    // Sorot baris yang baru diubah supaya jelas mana yang barusan dipakai
    fun markChanged(title: String) {
        lastChanged = title
        lastChangedTick++
    }

    // Simpan nilai desain sekarang sebagai profil buatan sendiri
    fun saveProfileAsNew() {
        val n = customProfiles.size + 1
        val label = "Profil $n"
        val p = currentLook(label = label, id = "p$n-${System.currentTimeMillis() % 10000}")
        customProfiles = customProfiles + p
        scope.launch { store.saveLookProfiles(LookProfiles.encode(customProfiles)) }
        appearanceProfile = p.id
        scope.launch { store.saveAppearanceProfile(p.id) }
        markChanged("Profil Tampilan")
    }

    // Daftar opsi per baris: pilih langsung, tidak lagi menekan berulang
    fun choiceOptions(title: String): List<String> = when (title) {
        "Tinggi Grill Atas" -> listOf("140dp", "155dp", "165dp", "180dp")
        "Posisi Knob" -> listOf("Kiri", "Kanan")
        "Posisi Knob Vertikal" -> listOf("Tengah", "Bawah")
        "Ukuran Jam" -> listOf("34sp", "38sp", "42sp", "46sp")
        "Posisi Daftar Folder" -> listOf("Bawah", "Atas")
        "Jarak Baris Folder" -> listOf("10dp", "13dp", "16dp")
        "Jeda Normal" -> listOf("3 detik", "5 detik", "10 detik")
        "Urutan Isi Folder" -> listOf("Urutan Sendiri", "Abjad A–Z", "Abjad Z–A")
        "Jeda Mode Malam" -> listOf("5 detik", "10 detik", "15 detik")
        "Tunda Alarm" -> listOf("5 menit", "10 menit", "15 menit")
        "Profil Tampilan" -> listOf("Siang", "Malam", "Fokus") +
            customProfiles.map { it.label } + listOf("Simpan Profil Ini")
        else -> emptyList()
    }

    fun applyChoice(title: String, value: String) {
        if (title == "Profil Tampilan") {
            undoSnapshot = currentLook()
            undoTick++
            if (value == "Simpan Profil Ini") {
                saveProfileAsNew()
                return
            }
            val custom = customProfiles.firstOrNull { it.label == value }
            if (custom != null) applyLook(custom, custom.id) else applyProfile(value.lowercase())
            markChanged(title)
            return
        }
        undoSnapshot = currentLook()
        undoTick++
        when (title) {
            "Tinggi Grill Atas" -> {
                val dp = value.removeSuffix("dp").toFloat()
                grillHeight = dp.dp
                scope.launch { store.saveGrillHeight(dp) }
            }
            "Posisi Knob" -> {
                knobOnLeft = value == "Kiri"
                scope.launch { store.saveKnobOnLeft(knobOnLeft) }
            }
            "Posisi Knob Vertikal" -> {
                knobCenter = value == "Tengah"
                saveAppearance()
            }
            "Ukuran Jam" -> {
                clockSizeSp = value.removeSuffix("sp").toInt()
                saveAppearance()
            }
            "Posisi Daftar Folder" -> {
                foldersBottom = value == "Bawah"
                saveAppearance()
            }
            "Jarak Baris Folder" -> {
                rowPadDp = value.removeSuffix("dp").toInt()
                saveAppearance()
            }
            "Jeda Normal" -> {
                pauseNormal = value.substringBefore(' ').toInt()
                scope.launch { store.savePauseDurations(pauseNormal, pauseNight) }
            }
            "Jeda Mode Malam" -> {
                pauseNight = value.substringBefore(' ').toInt()
                scope.launch { store.savePauseDurations(pauseNormal, pauseNight) }
            }
            "Urutan Isi Folder" -> {
                folderSort = when (value) {
                    "Abjad A–Z" -> "az"
                    "Abjad Z–A" -> "za"
                    else -> "self"
                }
                scope.launch { store.saveFolderSort(folderSort) }
            }
            "Tunda Alarm" -> {
                snoozeMinutes = value.substringBefore(' ').toInt()
                scope.launch { store.saveSnoozeMinutes(snoozeMinutes) }
            }
        }
        if (title in AppearanceRowTitles) {
            appearanceProfile = "custom"
            scope.launch { store.saveAppearanceProfile("custom") }
        }
        markChanged(title)
    }

    // Dipakai panel cepat: terapkan nilai + getar halus
    fun pickQuick(title: String, opt: String) {
        applyChoice(title, opt)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Kembalikan nilai desain sebelum perubahan terakhir (berlaku 10 detik)
    fun undoLastChange() {
        val snap = undoSnapshot ?: return
        undoSnapshot = null
        applyLook(snap.copy(id = appearanceProfile, label = profileLabel(appearanceProfile)), appearanceProfile)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Undo tampilan hanya berlaku 10 detik
    LaunchedEffect(undoTick) {
        if (undoTick > 0) {
            delay(10_000L)
            undoSnapshot = null
        }
    }

    // Jadwal profil: Siang 06:00–17:59, Malam 18:00–05:59 (opsional)
    LaunchedEffect(autoProfile, now) {
        if (!autoProfile) return@LaunchedEffect
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val want = if (hour in 6..17) "siang" else "malam"
        if (appearanceProfile == "siang" || appearanceProfile == "malam") {
            if (appearanceProfile != want) applyProfile(want)
        }
    }

    fun cycleBottom(target: String) {
        val options = bottomOptions()
        val current = if (target == "left") bottomLeft else bottomRight
        val idx = options.indexOfFirst { it.kind == current.kind && it.value == current.value }
        val next = options[(idx + 1).mod(options.size)]
        if (target == "left") bottomLeft = next else bottomRight = next
        scope.launch { store.saveBottomShortcuts(Shortcuts.encodeOne(bottomLeft), Shortcuts.encodeOne(bottomRight)) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun bottomLabel(target: String): String {
        val def = if (target == "left") bottomLeft else bottomRight
        if (def?.kind == "look") return profileLabel(def.value).uppercase(Locale("id", "ID"))
        return Shortcuts.shortLabel(def, foldersDef, installedApps, customLabels).uppercase(Locale("id", "ID"))
    }

    fun startFocus(minutes: Int = 30) {
        focusUntil = System.currentTimeMillis() + minutes * 60_000L
        scope.launch { store.saveFocusUntil(focusUntil) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        hudLabel = "FOKUS ${minutes}m"
        hudPercent = 1f
        hudStyle = ""
        hudTrigger++
    }

    fun stopFocus() {
        focusUntil = 0L
        scope.launch { store.saveFocusUntil(0L) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun runShortcut(s: ShortcutDef) {
        when (s.kind) {
            "action" -> when (s.value) {
                "lock" -> lockDevice()
                "all" -> openAllApps()
                "night" -> {
                    nightMode = !nightMode
                    scope.launch { store.saveNightMode(nightMode) }
                    hudLabel = if (nightMode) "MALAM" else "SIANG"
                    hudPercent = if (nightMode) 0.35f else 0.85f
                    hudTrigger++
                }
                "jeda" -> {
                    pauseApp = null
                    view = "pause"
                }
                "focus" -> startFocus()
                "torch" -> {
                    torchOn = !torchOn
                    toggleTorch(context, torchOn)
                }
                "profile" -> {
                    view = "home"
                    sheetFraction = 0.58f
                    sheetOpen = true
                }
                "sleep" -> view = "sleep"
                "settings" -> view = "settings"
            }
            "look" -> {
                applyProfile(s.value)
                hudLabel = profileLabel(s.value).uppercase(Locale("id", "ID"))
                hudPercent = 0.9f
                hudTrigger++
            }
            "folder" -> {
                val target = folders.firstOrNull { it.id == s.value }
                if (target != null) {
                    currentFolder = target
                    view = "folder"
                    selectedIndex = 0
                }
            }
            "builtin" -> HomeLayout.builtInTokens
                .firstOrNull { it.first == s.value }
                ?.let { openEntry(it.second) }
            "app" -> {
                if (inQuietHours(s.value)) {
                    blockedApp = AppEntry(
                        customLabels[s.value]
                            ?: installedApps.firstOrNull { it.packageName == s.value }?.name
                            ?: s.value,
                        s.value
                    )
                    blockedReason = "Jam tenang"
                    view = "blocked"
                } else {
                    launchApp(context, s.value)
                }
            }
        }
    }


    // ---- Catatan: banyak catatan, tersimpan otomatis ----
    fun persistNotes(next: List<NoteItem>) {
        notes = Notes.sorted(next)
        scope.launch { store.saveNotesItems(Notes.encode(notes)) }
    }

    fun newNote() {
        val item = NoteItem(
            id = System.currentTimeMillis(),
            text = "",
            updatedAt = System.currentTimeMillis()
        )
        notes = listOf(item) + notes
        noteEditingId = item.id
        view = "note-edit"
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun updateNote(id: Long, text: String) {
        val next = notes.map { if (it.id == id) it.copy(text = text, updatedAt = System.currentTimeMillis()) else it }
        notes = Notes.sorted(next)
        scope.launch { store.saveNotesItems(Notes.encode(notes)) }
    }

    fun togglePin(id: Long) {
        persistNotes(notes.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun shareText(text: String) {
        if (text.isBlank()) return
        runCatching {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    },
                    "Bagikan catatan"
                )
            )
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun deleteNote(id: Long) {
        persistNotes(notes.filter { it.id != id })
        if (noteEditingId == id) {
            noteEditingId = 0L
            view = "notes"
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun runAiCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty()) return
        val lower = cmd.lowercase(Locale("id", "ID"))
        chatMessages.add(ChatMsg(true, cmd))
        when {
            lower.startsWith("catat ") -> {
                val note = cmd.drop(6).trim()
                val item = NoteItem(System.currentTimeMillis(), note, System.currentTimeMillis())
                notes = Notes.sorted(listOf(item) + notes)
                scope.launch { store.saveNotesItems(Notes.encode(notes)) }
                view = "notes"
                chatMessages.add(ChatMsg(false, "Dicatat sebagai catatan baru: \"$note\""))
            }
            lower.contains("bantuan") || lower.contains("perintah") || lower == "apa bisa" -> {
                chatMessages.add(
                    ChatMsg(
                        false,
                        "Aku jalan luring dengan aturan tetap. Contoh perintah:\n" +
                            "· catat beli sabun\n" +
                            "· timer 5 menit / berhenti\n" +
                            "· buka kamera · cari catatan\n" +
                            "· volume 40 · kecerahan 60\n" +
                            "· senter · kunci · mode malam\n" +
                            "· alarm 6 pagi\n" +
                            "· jeda sadar · semua aplikasi\n" +
                            "· baterai · jam berapa"
                    )
                )
            }
            lower.contains("baterai") -> {
                chatMessages.add(ChatMsg(false, "Baterai ${readBatteryPct(context)}%."))
            }
            lower.contains("jam berapa") || lower == "jam" -> {
                val now = SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date())
                chatMessages.add(ChatMsg(false, "Sekarang $now."))
            }
            lower.contains("tanggal") -> {
                val today = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(Date())
                chatMessages.add(ChatMsg(false, "Hari ini $today."))
            }
            lower.contains("berhenti") || lower == "stop" || lower.contains("matikan timer") -> {
                timerRunning = false
                timerSeconds = 0
                chatMessages.add(ChatMsg(false, "Timer dihentikan."))
            }
            lower.contains("alarm") -> {
                val hours = Regex("(\\d{1,2})").find(lower)?.value?.toIntOrNull()
                val minutes = Regex("\\d{1,2}[.:](\\d{2})").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: 0
                if (hours == null) {
                    chatMessages.add(ChatMsg(false, "Sebut jamnya, misalnya \"alarm 6 pagi\"."))
                } else {
                    // "alarm 6 pagi" → 06.00, "alarm 18.30" → 18.30
                    val hour = (if (lower.contains("pagi") && hours in 1..11) hours else hours % 24)
                        .coerceIn(0, 23)
                    val minute = minutes.coerceIn(0, 59)
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                    chatMessages.add(
                        ChatMsg(false, "Membuka alarm %02d.%02d.".format(hour, minute))
                    )
                }
            }
            lower.contains("jeda") -> {
                pauseApp = null
                pauseRemaining = pauseNormal
                view = "pause"
                chatMessages.add(ChatMsg(false, "Jeda sadar dimulai."))
            }
            lower.contains("kecerahan") || lower.contains("brightness") -> {
                val value = Regex("(\\d{1,3})").find(lower)?.value?.toIntOrNull()
                if (value == null) {
                    chatMessages.add(ChatMsg(false, "Sebut angkanya, misalnya \"kecerahan 60\"."))
                } else {
                    brightnessPct = value.coerceIn(10, 100)
                    setDeviceBrightness(context, brightnessPct, false)
                    scope.launch { store.saveBrightness(brightnessPct, false) }
                    chatMessages.add(ChatMsg(false, "Kecerahan $brightnessPct%."))
                }
            }
            lower.contains("semua aplikasi") || lower == "semua app" -> {
                view = "all"
                selectedIndex = 0
                chatMessages.add(ChatMsg(false, "Membuka Semua Aplikasi."))
            }
            lower.contains("pengaturan") || lower.contains("setelan") -> {
                view = "settings"
                chatMessages.add(ChatMsg(false, "Membuka Pengaturan."))
            }
            lower.contains("timer") -> {
                val mins = Regex("(\\d+)").find(lower)?.value?.toIntOrNull() ?: 5
                timerSeconds = mins * 60
                timerRunning = false
                view = "timer"
                chatMessages.add(ChatMsg(false, "Timer diset ke $mins menit."))
            }
            lower.contains("catatan") -> {
                view = "notes"
                chatMessages.add(ChatMsg(false, "Membuka Catatan."))
            }
            lower.contains("kalkulator") -> {
                view = "calc"
                chatMessages.add(ChatMsg(false, "Membuka Kalkulator."))
            }
            lower.contains("beranda") || lower.contains("home") -> {
                goHome()
                chatMessages.add(ChatMsg(false, "Kembali ke Beranda."))
            }
            lower.contains("kunci") -> {
                lockDevice()
                chatMessages.add(ChatMsg(false, "Mengunci perangkat."))
            }
            lower.contains("senter") || lower.contains("flash") -> {
                torchOn = !torchOn
                toggleTorch(context, torchOn)
                chatMessages.add(ChatMsg(false, if (torchOn) "Senter menyala." else "Senter mati."))
            }
            lower.contains("volume") -> {
                val value = Regex("(\\d{1,3})").find(lower)?.value?.toIntOrNull()
                if (value != null) {
                    volumePct = value.coerceIn(0, 100)
                    setDeviceVolume(context, volumePct)
                    scope.launch { store.saveVolume(volumePct) }
                    chatMessages.add(ChatMsg(false, "Volume $volumePct%."))
                } else {
                    chatMessages.add(ChatMsg(false, "Sebut angkanya, misalnya \"volume 40\"."))
                }
            }
            lower.contains("malam") || lower.contains("gelap") -> {
                nightMode = !nightMode
                scope.launch { store.saveNightMode(nightMode) }
                chatMessages.add(ChatMsg(false, if (nightMode) "Mode malam aktif." else "Mode malam mati."))
            }
            lower.startsWith("cari ") -> {
                searchQuery = cmd.drop(5).trim()
                view = "all"
                selectedIndex = 0
                chatMessages.add(ChatMsg(false, "Mencari \"$searchQuery\"."))
            }
            lower.startsWith("buka ") -> {
                val query = cmd.drop(5).trim()
                val target = installedApps.firstOrNull { it.name.equals(query, true) }
                    ?: installedApps.firstOrNull { it.name.contains(query, true) }
                if (target != null) {
                    launchApp(context, target.packageName)
                    chatMessages.add(ChatMsg(false, "Membuka ${target.name}."))
                } else {
                    chatMessages.add(ChatMsg(false, "Aplikasi \"$query\" tidak ditemukan."))
                }
            }
            else -> {
                val modelFile = aiModel.takeIf { it.isNotBlank() }?.let { AiModels.fileForName(context, it) }
                val canAskModel = modelFile != null && modelFile.exists() && AiEngine.isAvailable()
                if (canAskModel && modelFile != null) {
                    chatMessages.add(ChatMsg(false, "…"))
                    val placeholder = chatMessages.lastIndex
                    aiThinking = true
                    scope.launch {
                        val prompt = LocalPrompt.chat(cmd, history = aiHistory.toList())
                        val builder = StringBuilder()
                        val answer = withContext(Dispatchers.IO) {
                            val engine = localAi ?: LocalAi.open(modelFile.absolutePath, 4)?.also { localAi = it }
                            engine?.askStream(prompt, 96) { piece ->
                                builder.append(piece)
                                val shown = builder.toString().trim()
                                // tulis ke state Compose dari thread utama
                                scope.launch { chatMessages[placeholder] = ChatMsg(false, shown.ifBlank { "…" }) }
                            }?.trim().orEmpty()
                        }
                        aiThinking = false
                        val finalText = answer.ifBlank { builder.toString().trim() }
                        chatMessages[placeholder] = ChatMsg(
                            false,
                            finalText.ifBlank {
                                "Model tidak menjawab. Coba lagi, atau ucapkan \"bantuan\" untuk perintah luring."
                            }
                        )
                        if (finalText.isNotBlank()) {
                            aiHistory.add(cmd to finalText)
                            while (aiHistory.size > 3) aiHistory.removeAt(0)
                        }
                    }
                } else {
                    chatMessages.add(
                        ChatMsg(
                            false,
                            "Belum paham \"$cmd\". Coba: bantuan, timer 5 menit, buka kamera, catat …, " +
                                "volume 40, senter, kunci, atau alarm 6 pagi." +
                                if (aiModel.isBlank()) "\nUnduh model di Pengaturan → AI untuk jawaban bebas." else ""
                        )
                    )
                }
            }
        }
    }

    // ---- Perintah suara nyata (SpeechRecognizer, id-ID) ----
    val voice = remember {
        VoiceRecognizer(
            context = context,
            onListening = { listening = it },
            onPartial = { aiInput = it },
            onFinal = { text ->
                aiInput = ""
                runAiCommand(text)
            },
            onError = { message -> chatMessages.add(ChatMsg(false, message)) }
        )
    }
    DisposableEffect(Unit) {
        onDispose { voice.cancel() }
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        chatMessages.add(
            ChatMsg(
                false,
                if (granted) "Mikrofon siap. Tahan tombol untuk bicara."
                else "Izin mikrofon diperlukan untuk perintah suara."
            )
        )
    }
    val aiModelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "model-${System.currentTimeMillis()}.gguf"
                val target = AiModels.fileForName(context, if (name.endsWith(".gguf")) name else "$name.gguf")
                val ok = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } != null
                }.getOrElse { false }
                if (ok) {
                    aiModel = target.name
                    store.saveAiModel(target.name)
                    aiImportNote = "Model ${target.name} dipasang."
                } else {
                    aiImportNote = "Gagal menyalin file model."
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { localAi?.close() }
    }

    // Pantau unduhan model: persen, selesai, atau gagal
    LaunchedEffect(aiDownloadId) {
        if (aiDownloadId <= 0L) return@LaunchedEffect
        while (true) {
            val p = AiModels.progress(context, aiDownloadId)
            aiProgress = p.percent
            aiDownloadName = p.fileName.ifBlank { aiDownloadName }
            if (!p.running) {
                if (p.failed) {
                    aiImportNote = "Unduhan gagal. Coba lagi atau impor file .gguf."
                } else if (p.fileName.isNotBlank()) {
                    aiModel = p.fileName
                    store.saveAiModel(p.fileName)
                    aiImportNote = "Model ${p.fileName} siap."
                    chatMessages.add(ChatMsg(false, "Model AI ${p.fileName} selesai diunduh."))
                }
                aiDownloadId = 0L
                store.saveAiDownloadId(0L)
                break
            }
            delay(800)
        }
    }

    val restoreFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                restoreNote = "File tidak bisa dibaca."
            } else {
                restoreDraft = text
                restoreNote = "File dimuat. Tekan Pulihkan."
            }
        }
    }
    val calendarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        calendarAccess = granted
        focusLine = if (granted) readNextCalendarEvent(context) else ""
        if (!granted) chatMessages.add(ChatMsg(false, "Izin kalender ditolak."))
    }

    // ---- Cadangan JSON (dibagikan lewat aplikasi lain) ----
    fun backupJson(): String = runCatching {
        val root = JSONObject()
        root.put("app", "LightOS")
        root.put("version", 2)
        root.put("savedAt", System.currentTimeMillis())
        root.put("noteText", noteText)
        root.put("notesItems", Notes.encode(notes))
        root.put("nightMode", nightMode)
        root.put("knobOnLeft", knobOnLeft)
        root.put("showBars", showBars)
        root.put("grillHeightDp", grillHeight.value.toInt())
        root.put("brightnessPct", brightnessPct)
        root.put("volumePct", volumePct)
        root.put("pauseNormal", pauseNormal)
        root.put("pauseNight", pauseNight)
        root.put("autoNight", autoNight)
        root.put("showNotifDots", showNotifDots)
        root.put("sortFoldersAZ", sortFoldersAZ)
        root.put("voiceAi", voiceAi)
        root.put("shortcutSlots", shortcutSlotCount)
        val hidden = JSONArray()
        hiddenPackages.forEach { hidden.put(it) }
        root.put("hiddenPackages", hidden)
        val distract = JSONArray()
        distractPackages.forEach { distract.put(it) }
        root.put("distractPackages", distract)
        val labels = JSONObject()
        customLabels.forEach { (k, v) -> labels.put(k, v) }
        root.put("customLabels", labels)
        val assign = JSONObject()
        folderMap.forEach { (k, v) -> assign.put(k, v) }
        root.put("folderMap", assign)
        root.put("folders", JSONArray(HomeLayout.encode(foldersDef)))
        root.put("shortcuts", JSONArray(Shortcuts.encode(shortcuts)))
        root.toString(2)
    }.getOrElse { "{}" }

    fun shareDiagnostics(text: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "LightOS-diagnostik")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(
                Intent.createChooser(send, "Bagikan Diagnostik")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun shareBackup() {
        runCatching {
            val json = backupJson()
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "LightOS-backup.json")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            context.startActivity(
                Intent.createChooser(send, "Cadangkan LightOS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // Ekspor/impor khusus profil tampilan (tanpa menyentuh setelan lain)
    fun profilesJson(): String = runCatching {
        val root = JSONObject()
        root.put("app", "LightOS")
        root.put("kind", "look-profiles")
        root.put("autoProfile", autoProfile)
        val arr = JSONArray()
        LookProfiles.encode(customProfiles).lineSequence()
            .filter { it.isNotBlank() }
            .forEach { arr.put(it) }
        root.put("profiles", arr)
        root.toString(2)
    }.getOrElse { "{}" }

    fun shareProfiles() {
        if (customProfiles.isEmpty()) {
            markChanged("Bagikan Profil")
            return
        }
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "LightOS-profil.json")
                putExtra(Intent.EXTRA_TEXT, profilesJson())
            }
            context.startActivity(
                Intent.createChooser(send, "Bagikan profil tampilan")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun importProfilesFromClipboard(): String = runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val raw = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            ?: return "Papan klip kosong."
        val root = JSONObject(raw)
        val arr = root.optJSONArray("profiles") ?: return "JSON tidak berisi profil."
        val lines = mutableListOf<String>()
        for (i in 0 until arr.length()) lines.add(arr.optString(i))
        val incoming = LookProfiles.decode(lines.joinToString("\n"))
        if (incoming.isEmpty()) return "Tidak ada profil yang bisa dibaca."
        val merged = customProfiles.toMutableList()
        incoming.forEach { p ->
            if (merged.none { it.id == p.id }) merged.add(p)
        }
        customProfiles = merged
        autoProfile = root.optBoolean("autoProfile", autoProfile)
        scope.launch {
            store.saveLookProfiles(LookProfiles.encode(customProfiles))
            store.saveAutoProfile(autoProfile)
        }
        "Profil ditambahkan: ${incoming.size}"
    }.getOrElse { "Gagal: ${it.message ?: "format salah"}" }

    // Cadangan otomatis: satu file JSON di penyimpanan aplikasi, diperbarui tiap 7 hari
    fun writeAutoBackup(): Long {
        runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            java.io.File(dir, "lightos-cadangan.json").writeText(backupJson())
        }
        return System.currentTimeMillis()
    }

    fun lastBackupText(): String {
        if (lastBackupAt <= 0L) return "Belum pernah"
        val cal = Calendar.getInstance()
        cal.timeInMillis = lastBackupAt
        val hari = (System.currentTimeMillis() - lastBackupAt) / (24L * 3600L * 1000L)
        val tgl = String.format(
            Locale.US, "%02d/%02d",
            cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1
        )
        return "$tgl · ${if (hari <= 0) "hari ini" else "$hari hari lalu"}"
    }

    LaunchedEffect(Unit) {
        val at = runCatching { store.prefsFlow.first().lastBackup }.getOrDefault(0L)
        lastBackupAt = at
        if (at == 0L || System.currentTimeMillis() - at > 7L * 24L * 3600L * 1000L) {
            lastBackupAt = writeAutoBackup()
            runCatching { store.saveLastBackup(lastBackupAt) }
        }
    }

    // Pemicu Wi-Fi: "ssid|profil". Aktif hanya bila izin lokasi ada (syarat SSID di Android 10+)
    fun setWifiTrigger(ssid: String) {
        val clean = ssid.replace("|", " ").trim()
        if (clean.isEmpty()) return
        wifiTrigger = "$clean|$appearanceProfile"
        scope.launch { store.saveWifiTrigger(wifiTrigger) }
    }

    fun clearWifiTrigger() {
        wifiTrigger = ""
        scope.launch { store.saveWifiTrigger("") }
    }

    fun wifiTriggerText(): String {
        if (wifiTrigger.isBlank()) return "Belum aktif"
        val ssid = wifiTrigger.substringBefore("|")
        val prof = wifiTrigger.substringAfter("|", appearanceProfile)
        return "$ssid → ${profileLabel(prof)}"
    }

    LaunchedEffect(wifiTrigger) {
        while (wifiTrigger.isNotBlank()) {
            val ssid = LightOsWifi.currentSsid(context)
            wifiNow = ssid
            val wantSsid = wifiTrigger.substringBefore("|")
            val wantProfile = wifiTrigger.substringAfter("|", "")
            if (ssid.isNotEmpty() && ssid == wantSsid && wantProfile.isNotBlank() &&
                appearanceProfile != wantProfile
            ) {
                applyProfile(wantProfile)
            }
            delay(120_000L)
        }
    }

    fun setAppLevel(pkg: String, level: Int) {
        distractPackages = if (level >= 1) distractPackages + pkg else distractPackages - pkg
        blockedPackages = if (level >= 2) blockedPackages + pkg else blockedPackages - pkg
        scope.launch {
            store.saveDistractPackages(distractPackages)
            store.saveBlockedPackages(blockedPackages)
        }
    }

    // ---- Pulihkan dari JSON ----
    fun applyBackup(raw: String): String {
        if (raw.isBlank()) return "Belum ada JSON untuk dipulihkan."
        return runCatching {
            val root = JSONObject(raw)
            if (root.optString("app") != "LightOS") return@runCatching "JSON ini bukan cadangan LightOS."

            noteText = root.optString("noteText", noteText)
            val restoredNotes = Notes.decode(root.optString("notesItems", ""))
            if (restoredNotes.isNotEmpty()) notes = restoredNotes
            nightMode = root.optBoolean("nightMode", nightMode)
            knobOnLeft = root.optBoolean("knobOnLeft", knobOnLeft)
            showBars = root.optBoolean("showBars", showBars)
            grillHeight = root.optDouble("grillHeightDp", grillHeight.value.toDouble()).toFloat().dp
            brightnessPct = root.optInt("brightnessPct", brightnessPct)
            volumePct = root.optInt("volumePct", volumePct)
            pauseNormal = root.optInt("pauseNormal", pauseNormal)
            pauseNight = root.optInt("pauseNight", pauseNight)
            autoNight = root.optBoolean("autoNight", autoNight)
            showNotifDots = root.optBoolean("showNotifDots", showNotifDots)
            sortFoldersAZ = root.optBoolean("sortFoldersAZ", sortFoldersAZ)
            voiceAi = root.optBoolean("voiceAi", voiceAi)
            shortcutSlotCount = root.optInt("shortcutSlots", shortcutSlotCount).coerceIn(3, 5)
            hiddenPackages = jsonToSet(root.optJSONArray("hiddenPackages"))
            distractPackages = jsonToSet(root.optJSONArray("distractPackages"))
            customLabels = jsonToStringMap(root.optJSONObject("customLabels"))
            folderMap = jsonToStringMap(root.optJSONObject("folderMap"))
            HomeLayout.decode(root.optJSONArray("folders")?.toString() ?: "")?.let { foldersDef = it }
            Shortcuts.decode(root.optJSONArray("shortcuts")?.toString() ?: "")?.let { shortcuts = it }

            scope.launch {
                store.saveNote(noteText)
                store.saveNightMode(nightMode)
                store.saveKnobOnLeft(knobOnLeft)
                store.saveShowBars(showBars)
                store.saveGrillHeight(grillHeight.value)
                store.saveBrightness(brightnessPct, autoBrightness)
                store.saveVolume(volumePct)
                store.savePauseDurations(pauseNormal, pauseNight)
                store.saveAutoNight(autoNight)
                store.saveShowNotifDots(showNotifDots)
                store.saveSortFoldersAZ(sortFoldersAZ)
                store.saveVoiceAi(voiceAi)
                store.saveShortcutSlots(shortcutSlotCount)
                store.saveHiddenPackages(hiddenPackages)
                store.saveDistractPackages(distractPackages)
                store.saveCustomLabels(customLabels)
                store.saveFolderMap(folderMap)
                store.saveFolders(HomeLayout.encode(foldersDef))
                store.saveShortcuts(Shortcuts.encode(shortcuts))
            }
            "Cadangan dipulihkan."
        }.getOrElse { "JSON tidak valid: ${it.message ?: "format salah"}" }
    }

    fun activeItemCount(): Int = when (view) {
        "home" -> folders.size
        "folder" -> currentFolder?.apps?.size ?: 0
        "all" -> installedApps.count { it.name.contains(searchQuery, ignoreCase = true) }
        else -> 0
    }

    fun handleKnobDelta(deltaY: Float) {
        knobOffset += deltaY
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (knobMode) {
            KnobMode.NAV -> {
                val count = activeItemCount()
                if (count > 0) {
                    val step = if (deltaY > 0) 1 else -1
                    selectedIndex = (selectedIndex + step + count) % count
                }
            }
            KnobMode.VOLUME -> {
                ringerState = RingerState.AKTIF
                volumePct = (volumePct - if (deltaY > 0) 5 else -5).coerceIn(0, 100)
                setDeviceVolume(context, volumePct)
                scope.launch { store.saveVolume(volumePct) }
                hudLabel = "$volumePct%"
                hudPercent = volumePct / 100f
                hudStyle = ""
                hudTrigger++
            }
            KnobMode.BRIGHTNESS -> {
                autoBrightness = false
                brightnessPct = (brightnessPct - if (deltaY > 0) 5 else -5).coerceIn(10, 100)
                setDeviceBrightness(context, brightnessPct, false)
                scope.launch { store.saveBrightness(brightnessPct, false) }
                hudLabel = "$brightnessPct%"
                hudPercent = brightnessPct / 100f
                hudStyle = ""
                hudTrigger++
            }
        }
    }

    fun handleKnobTap() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (knobMode) {
            KnobMode.VOLUME -> {
                val next = RingerState.entries[(ringerState.ordinal + 1) % RingerState.entries.size]
                ringerState = next
                setDeviceRinger(context, next)
                hudLabel = next.label
                hudPercent = if (next == RingerState.HENING) 1f else volumePct / 100f
                hudStyle = when (next) {
                    RingerState.AKTIF -> ""
                    RingerState.GETAR -> "vibrate"
                    RingerState.HENING -> "muted"
                }
                hudTrigger++
            }
            KnobMode.BRIGHTNESS -> {
                autoBrightness = !autoBrightness
                setDeviceBrightness(context, brightnessPct, autoBrightness)
                hudLabel = if (autoBrightness) "AUTO" else "MANUAL"
                hudPercent = brightnessPct / 100f
                hudStyle = if (autoBrightness) "vibrate" else ""
                hudTrigger++
            }
            KnobMode.NAV -> Unit
        }
    }

    val contentAlpha = if (nightMode) 0.72f else 1f

    // Layar-layar simple dipisah ke lambda komposit sendiri (batas 64 KB per method)
    val contentSimple: @Composable () -> Unit = {
        when (view) {
                            "home" -> {
                                val folderListState = rememberLazyListState()
                                // Knob bisa memilih folder di luar layar → geser hanya bila perlu
                                LaunchedEffect(selectedIndex, folders.size) {
                                    val visible = folderListState.layoutInfo.visibleItemsInfo
                                    if (visible.isNotEmpty() && visible.none { it.index == selectedIndex }) {
                                        folderListState.scrollToItem(
                                            selectedIndex.coerceIn(0, (folders.size - 1).coerceAtLeast(0))
                                        )
                                    }
                                }
                                Column(modifier = Modifier.fillMaxSize()) {
                                  Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    // Jarak baris murni dari Jarak Baris Folder (versi awal);
                                    // daftar menempel bawah supaya terjangkau jempol.
                                    LazyColumn(
                                        state = folderListState,
                                        verticalArrangement = if (foldersBottom) Arrangement.Bottom else Arrangement.Top,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .nestedScroll(drawerOverscroll)
                                    ) {
                                        if (folders.isEmpty()) {
                                            item {
                                                Text(
                                                    text = "Belum ada folder. Buka Pengaturan → Tata Letak.",
                                                    color = LpColors.Dim,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                                                )
                                            }
                                        }
                                        itemsIndexed(folders) { idx, folder ->
                                            FolderRow(
                                                name = HomeLayout.safeName(folder.name, "Folder ${idx + 1}"),
                                                count = folder.apps.size,
                                                hasDot = showNotifDots && !focusActive && folder.apps.any { app ->
                                                    app.packageName.isNotEmpty() &&
                                                        (NotifBus.counts[app.packageName] ?: 0) > 0
                                                },
                                                selected = idx == selectedIndex,
                                                verticalPad = rowPadDp.dp,
                                                onClick = {
                                                    reorderMode = false
                                                    currentFolder = folder
                                                    view = "folder"
                                                    selectedIndex = 0
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (folderSort != "self") {
                                                        folderSort = "self"
                                                        scope.launch { store.saveFolderSort("self") }
                                                    }
                                                    currentFolder = folder
                                                    selectedIndex = 0
                                                    reorderMode = true
                                                    view = "folder"
                                                }
                                            )
                                        }
                                    }
                                  }
                                }
                            }
                            "folder-pick" -> {
                                val def = foldersDef.firstOrNull { it.id == editFolderId }
                                if (def == null) {
                                    LaunchedEffect(Unit) { view = "layout" }
                                } else {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        item { MonoSectionLabel("BAWAAN LIGHTOS") }
                                        itemsIndexed(HomeLayout.builtInTokens) { _, pair ->
                                            val on = def.items.contains(pair.first)
                                            ToggleRow(
                                                label = pair.second.name,
                                                on = on,
                                                onClick = { toggleToken(def, pair.first) }
                                            )
                                        }
                                        item { MonoSectionLabel("APLIKASI TERPASANG") }
                                        itemsIndexed(installedApps) { _, app ->
                                            ToggleRow(
                                                label = customLabels[app.packageName] ?: app.name,
                                                on = folderMap[app.packageName] == def.id,
                                                onClick = { togglePackage(def, app.packageName) }
                                            )
                                        }
                                        item { Spacer(Modifier.height(12.dp)) }
                                    }
                                }
                            }
                            "folder" -> {
                                val folderId = currentFolder?.id ?: ""
                                val base = currentFolder?.apps ?: emptyList()
                                val customKeys = folderOrder[folderId]
                                    ?.split(',')
                                    ?.map { it.trim() }
                                    ?.filter { it.isNotBlank() }
                                val apps = when {
                                    folderSort == "az" -> base.sortedBy { it.name.lowercase() }
                                    folderSort == "za" -> base.sortedByDescending { it.name.lowercase() }
                                    customKeys != null -> {
                                        val byKey = base.associateBy { appKey(it) }
                                        customKeys.mapNotNull { byKey[it] } +
                                            base.filter { appKey(it) !in customKeys }
                                    }
                                    else -> base
                                }
                                LazyColumn(verticalArrangement = Arrangement.Bottom) {
                                    if (reorderMode) {
                                        item {
                                            Text(
                                                text = "Tahan lalu seret untuk menggeser, atau pakai ▲ ▼",
                                                color = LpColors.Dim,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    itemsIndexed(apps, key = { _, app -> appKey(app) }) { idx, app ->
                                        if (reorderMode) {
                                            val dragging = dragAppIdx == idx
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .offset {
                                                        IntOffset(
                                                            0,
                                                            if (dragging) dragAppOffsetY.roundToInt() else 0
                                                        )
                                                    }
                                                    .zIndex(if (dragging) 2f else 0f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        if (dragging) Color(0xFF16161A)
                                                        else if (idx == selectedIndex) Color(0xFF171717)
                                                        else Color.Transparent
                                                    )
                                                    .drawBehind {
                                                        if (dragAppIdx >= 0 && dragAppTarget == idx) {
                                                            drawLine(
                                                                color = Color(0xFFF5F5F3).copy(alpha = 0.9f),
                                                                start = Offset(0f, 0f),
                                                                end = Offset(size.width, 0f),
                                                                strokeWidth = 1.dp.toPx()
                                                            )
                                                        }
                                                    }
                                                    .pointerInput(folderId, apps.map { appKey(it) }) {
                                                        val rowPx = 44.dp.toPx()
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = {
                                                                dragAppIdx = idx
                                                                dragAppTarget = idx
                                                                dragAppOffsetY = 0f
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            },
                                                            onDrag = { change, amount ->
                                                                change.consume()
                                                                dragAppOffsetY += amount.y
                                                                val target = (idx + (dragAppOffsetY / rowPx).roundToInt())
                                                                    .coerceIn(0, (apps.size - 1).coerceAtLeast(0))
                                                                if (target != dragAppTarget) {
                                                                    dragAppTarget = target
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                            },
                                                            onDragEnd = {
                                                                val from = dragAppIdx
                                                                val target = dragAppTarget
                                                                dragAppIdx = -1
                                                                dragAppTarget = -1
                                                                dragAppOffsetY = 0f
                                                                if (from >= 0 && target >= 0 && target != from) {
                                                                    moveFolderAppTo(folderId, apps, from, target)
                                                                }
                                                            },
                                                            onDragCancel = {
                                                                dragAppIdx = -1
                                                                dragAppTarget = -1
                                                                dragAppOffsetY = 0f
                                                            }
                                                        )
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = app.name,
                                                    color = LpColors.White,
                                                    fontSize = 17.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    "▲",
                                                    color = if (idx == 0) Color(0xFF2A2A2D) else LpColors.Gray,
                                                    fontSize = 15.sp,
                                                    modifier = Modifier
                                                        .clickable(enabled = idx > 0) {
                                                            moveFolderApp(folderId, apps, idx, -1)
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                                Text(
                                                    "▼",
                                                    color = if (idx == apps.lastIndex) Color(0xFF2A2A2D) else LpColors.Gray,
                                                    fontSize = 15.sp,
                                                    modifier = Modifier
                                                        .clickable(enabled = idx < apps.lastIndex) {
                                                            moveFolderApp(folderId, apps, idx, 1)
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        } else {
                                            ListRow(
                                                label = app.name,
                                                sub = app.note,
                                                hasDot = showNotifDots && !focusActive && app.packageName.isNotEmpty() &&
                                                    (NotifBus.counts[app.packageName] ?: 0) > 0,
                                                selected = idx == selectedIndex,
                                                onClick = { openEntry(app) },
                                                onLongClick = if (app.packageName.isNotEmpty()) {
                                                    {
                                                        previousView = "folder"
                                                        selectedAppForMenu = app
                                                        renameDraft = app.name
                                                        showRenameInput = false
                                                        showFolderPicker = false
                                                        view = "app-menu"
                                                    }
                                                } else null
                                            )
                                        }
                                    }
                                }
                            }
                            "all" -> {
                                val visibleApps = installedApps
                                    .filter { !hiddenPackages.contains(it.packageName) }
                                    .map { decorateApp(it) }
                                val orderedApps = if (allOrder.isEmpty()) {
                                    visibleApps
                                } else {
                                    val byKey = visibleApps.associateBy { appKey(it) }
                                    allOrder.mapNotNull { byKey[it] } +
                                        visibleApps.filter { appKey(it) !in allOrder }
                                }
                                val filtered = orderedApps
                                    .filter { it.name.contains(searchQuery, ignoreCase = true) }
                                Column {
                                    if (!allReorder) BasicTextField(
                                        value = searchQuery,
                                        onValueChange = {
                                            searchQuery = it
                                            selectedIndex = 0
                                        },
                                        textStyle = TextStyle(color = LpColors.White, fontSize = 14.sp),
                                        cursorBrush = SolidColor(LpColors.White),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0D0D0D), RoundedCornerShape(6.dp))
                                            .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        decorationBox = { inner ->
                                            if (searchQuery.isEmpty()) {
                                                Text("Cari aplikasi...", color = LpColors.Dim, fontSize = 14.sp)
                                            }
                                            inner()
                                        }
                                    )
                                    if (!allReorder) Spacer(Modifier.height(8.dp))
                                    if (allReorder) Text(
                                        text = "Tahan lalu seret untuk menggeser, atau pakai ▲ ▼",
                                        color = LpColors.Dim,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                    LazyColumn {
                                        itemsIndexed(filtered, key = { _, app -> appKey(app) }) { idx, app ->
                                            if (allReorder) {
                                                val dragging = dragAppIdx == idx
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .offset {
                                                            IntOffset(
                                                                0,
                                                                if (dragging) dragAppOffsetY.roundToInt() else 0
                                                            )
                                                        }
                                                        .zIndex(if (dragging) 2f else 0f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (dragging) Color(0xFF16161A) else Color.Transparent)
                                                        .drawBehind {
                                                            if (dragAppIdx >= 0 && dragAppTarget == idx) {
                                                                drawLine(
                                                                    color = Color(0xFFF5F5F3).copy(alpha = 0.9f),
                                                                    start = Offset(0f, 0f),
                                                                    end = Offset(size.width, 0f),
                                                                    strokeWidth = 1.dp.toPx()
                                                                )
                                                            }
                                                        }
                                                        .pointerInput(filtered.map { appKey(it) }) {
                                                            val rowPx = 44.dp.toPx()
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = {
                                                                    dragAppIdx = idx
                                                                    dragAppTarget = idx
                                                                    dragAppOffsetY = 0f
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDrag = { change, amount ->
                                                                    change.consume()
                                                                    dragAppOffsetY += amount.y
                                                                    val target = (idx + (dragAppOffsetY / rowPx).roundToInt())
                                                                        .coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
                                                                    if (target != dragAppTarget) {
                                                                        dragAppTarget = target
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    val from = dragAppIdx
                                                                    val target = dragAppTarget
                                                                    dragAppIdx = -1
                                                                    dragAppTarget = -1
                                                                    dragAppOffsetY = 0f
                                                                    if (from >= 0 && target >= 0 && target != from) {
                                                                        moveAllApp(filtered, from, target)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    dragAppIdx = -1
                                                                    dragAppTarget = -1
                                                                    dragAppOffsetY = 0f
                                                                }
                                                            )
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = app.name,
                                                        color = LpColors.White,
                                                        fontSize = 17.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        "▲",
                                                        color = if (idx == 0) Color(0xFF2A2A2D) else LpColors.Gray,
                                                        fontSize = 15.sp,
                                                        modifier = Modifier
                                                            .clickable(enabled = idx > 0) {
                                                                moveAllApp(filtered, idx, idx - 1)
                                                            }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                    Text(
                                                        "▼",
                                                        color = if (idx == filtered.lastIndex) Color(0xFF2A2A2D) else LpColors.Gray,
                                                        fontSize = 15.sp,
                                                        modifier = Modifier
                                                            .clickable(enabled = idx < filtered.lastIndex) {
                                                                moveAllApp(filtered, idx, idx + 1)
                                                            }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                }
                                            } else {
                                                ListRow(
                                                    label = app.name,
                                                    sub = app.note,
                                                    selected = idx == selectedIndex,
                                                    fontSize = 17,
                                                    onClick = { openEntry(app) },
                                                    onLongClick = {
                                                        selectedAppForMenu = app
                                                        renameDraft = app.name
                                                        showRenameInput = false
                                                        showFolderPicker = false
                                                        view = "app-menu"
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "app-menu" -> {
                                val app = selectedAppForMenu
                                if (app != null) {
                                    val isHidden = hiddenPackages.contains(app.packageName)
                                    val isDistract = distractPackages.contains(app.packageName)
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            app.name.uppercase(Locale("id", "ID")),
                                            color = LpColors.Dim,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
                                        if (showFolderPicker) {
                                            listOf(
                                                "komunikasi" to "Komunikasi",
                                                "alat" to "Alat",
                                                "media" to "Media",
                                                "lainnya" to "Lainnya",
                                                "" to "Hapus dari Folder"
                                            ).forEach { (fid, fname) ->
                                                ListRow(label = fname, sub = "", fontSize = 16, onClick = {
                                                    val next = folderMap.toMutableMap()
                                                    if (fid.isEmpty()) next.remove(app.packageName)
                                                    else next[app.packageName] = fid
                                                    folderMap = next
                                                    scope.launch { store.saveFolderMap(next) }
                                                    showFolderPicker = false
                                                    view = "home"
                                                })
                                            }
                                        } else if (showRenameInput) {
                                            BasicTextField(
                                                value = renameDraft,
                                                onValueChange = { renameDraft = it },
                                                textStyle = TextStyle(color = LpColors.White, fontSize = 15.sp),
                                                cursorBrush = SolidColor(LpColors.White),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(Color(0xFF0D0D0D), RoundedCornerShape(6.dp))
                                                    .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                                                    .padding(10.dp)
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                MonoButton("Simpan", filled = true) {
                                                    val next = customLabels.toMutableMap()
                                                    if (renameDraft.isBlank()) next.remove(app.packageName)
                                                    else next[app.packageName] = renameDraft.trim()
                                                    customLabels = next
                                                    scope.launch { store.saveCustomLabels(next) }
                                                    showRenameInput = false
                                                    view = "all"
                                                }
                                                MonoButton("Batal", filled = false) { showRenameInput = false }
                                            }
                                        } else {
                                            LazyColumn {
                                                item {
                                                    ListRow(label = "Tambah / Pindah ke Folder", sub = "", fontSize = 16) {
                                                        showFolderPicker = true
                                                    }
                                                    ListRow(label = "Ubah Nama", sub = "", fontSize = 16) {
                                                        showRenameInput = true
                                                    }
                                                    ListRow(
                                                        label = if (isHidden) "Tampilkan Kembali" else "Sembunyikan (PIN)",
                                                        sub = "",
                                                        fontSize = 16
                                                    ) {
                                                        val next = hiddenPackages.toMutableSet()
                                                        if (isHidden) next.remove(app.packageName) else next.add(app.packageName)
                                                        hiddenPackages = next
                                                        scope.launch { store.saveHiddenPackages(next) }
                                                        view = "all"
                                                    }
                                                    ListRow(
                                                        label = if (isDistract) "Matikan Jeda Sadar" else "Aktifkan Jeda Sadar",
                                                        sub = "",
                                                        fontSize = 16
                                                    ) {
                                                        val next = distractPackages.toMutableSet()
                                                        if (isDistract) next.remove(app.packageName) else next.add(app.packageName)
                                                        distractPackages = next
                                                        scope.launch { store.saveDistractPackages(next) }
                                                        view = "all"
                                                    }
                                                    ListRow(label = "Info Aplikasi", sub = "", fontSize = 16) {
                                                        openAppInfo(context, app.packageName)
                                                    }
                                                    ListRow(label = "Hapus Aplikasi", sub = "Uninstall", fontSize = 16) {
                                                        uninstallApp(context, app.packageName)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "pause" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "JEDA SADAR",
                                        color = LpColors.Dim,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        if (pauseRemaining > 0) "$pauseRemaining" else "•",
                                        color = LpColors.White,
                                        fontSize = 48.sp,
                                        fontWeight = FontWeight.Light,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        if (pauseApp == null) "Tarik napas sejenak."
                                        else "Tarik napas sejenak. Ingin membuka ${pauseApp?.name}?",
                                        color = LpColors.Gray,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MonoButton("Kembali", filled = true) { goHome() }
                                        MonoButton("Lanjut", filled = false, enabled = pauseRemaining == 0) {
                                            pauseApp?.packageName?.let {
                                                if (it.isNotEmpty()) launchApp(context, it)
                                            }
                                            goHome()
                                        }
                                    }
                                }
                            }
                            "notes" -> {
                                if (notes.isEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            "BELUM ADA CATATAN",
                                            color = LpColors.Dim,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        MonoButton("Catatan Baru", filled = true) { newNote() }
                                    }
                                } else {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        itemsIndexed(notes, key = { _, note -> note.id }) { _, note ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        noteEditingId = note.id
                                                        view = "note-edit"
                                                    }
                                                    .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = Notes.title(note.text),
                                                        color = LpColors.White,
                                                        fontSize = 16.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val sub = listOf(Notes.whenText(note.updatedAt), Notes.preview(note.text))
                                                        .filter { it.isNotBlank() }
                                                        .joinToString(" · ")
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            color = LpColors.Dim,
                                                            fontSize = 9.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (note.pinned) "★" else "☆",
                                                    color = if (note.pinned) LpColors.White else LpColors.Dim,
                                                    fontSize = 15.sp,
                                                    modifier = Modifier
                                                        .clickable { togglePin(note.id) }
                                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                                )
                                                Text(
                                                    text = "×",
                                                    color = LpColors.Dim,
                                                    fontSize = 16.sp,
                                                    modifier = Modifier
                                                        .clickable { deleteNote(note.id) }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "note-edit" -> {
                                val draft = notes.firstOrNull { it.id == noteEditingId }
                                if (draft == null) {
                                    LaunchedEffect(Unit) { view = "notes" }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = Notes.whenText(draft.updatedAt).uppercase(Locale("id", "ID")),
                                                color = LpColors.Dim,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = if (draft.pinned) "★ DIPIN" else "☆ PIN",
                                                color = if (draft.pinned) LpColors.White else LpColors.Gray,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier
                                                    .clickable { togglePin(draft.id) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                            Text(
                                                text = "BAGIKAN",
                                                color = LpColors.Gray,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier
                                                    .clickable { shareText(draft.text) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        BasicTextField(
                                            value = draft.text,
                                            onValueChange = { text -> updateNote(draft.id, text) },
                                            textStyle = TextStyle(color = LpColors.White, fontSize = 15.sp, lineHeight = 22.sp),
                                            cursorBrush = SolidColor(LpColors.White),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xFF080808), RoundedCornerShape(6.dp))
                                                .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                                                .padding(10.dp),
                                            decorationBox = { inner ->
                                                if (draft.text.isEmpty()) {
                                                    Text("Tulis catatan…", color = LpColors.Dim, fontSize = 15.sp)
                                                }
                                                inner()
                                            }
                                        )
                                    }
                                }
                            }
                            "calc" -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    calcHistory.takeLast(3).forEach { line ->
                                        Text(
                                            line,
                                            color = LpColors.Dim,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Text(
                                        calcVal,
                                        color = LpColors.White,
                                        fontSize = 30.sp,
                                        fontFamily = FontFamily.Monospace,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .pointerInput(calcVal) {
                                                detectTapGestures(
                                                    onLongPress = {
                                                        runCatching {
                                                            val clipboard = context.getSystemService(
                                                                Context.CLIPBOARD_SERVICE
                                                            ) as android.content.ClipboardManager
                                                            clipboard.setPrimaryClip(
                                                                android.content.ClipData.newPlainText("Hasil", calcVal)
                                                            )
                                                        }
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        chatMessages.add(ChatMsg(false, "Hasil disalin: $calcVal"))
                                                    }
                                                )
                                            }
                                    )
                                    val rows = listOf(
                                        listOf("(", ")", "%", "÷"),
                                        listOf("7", "8", "9", "×"),
                                        listOf("4", "5", "6", "−"),
                                        listOf("1", "2", "3", "+"),
                                        listOf("0", ".", "⌫", "=")
                                    )
                                    rows.forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            row.forEach { key ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(vertical = 3.dp)
                                                        .background(Color(0xFF101010), RoundedCornerShape(6.dp))
                                                        .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            calcVal = when {
                                                                key == "=" -> {
                                                                    val result = evalSimple(calcVal)
                                                                    if (result != "Error") {
                                                                        calcHistory = (calcHistory + "$calcVal = $result").takeLast(3)
                                                                    }
                                                                    result
                                                                }
                                                                key == "⌫" -> calcVal.dropLast(1).ifBlank { "0" }
                                                                key == "(" || key == ")" -> {
                                                                    if (calcVal == "0" || calcVal == "Error") key else calcVal + key
                                                                }
                                                                key == "%" -> {
                                                                    val result = evalSimple(calcVal)
                                                                    evalSimple("$result/100")
                                                                }
                                                                calcVal == "0" || calcVal == "Error" -> key
                                                                else -> calcVal + key
                                                            }
                                                        }
                                                        .padding(vertical = 9.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(key, color = LpColors.White, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "timer" -> {
                                val mm = (timerSeconds / 60).toString().padStart(2, '0')
                                val ss = (timerSeconds % 60).toString().padStart(2, '0')
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        if (timerFinished) "SELESAI" else "$mm:$ss",
                                        color = if (timerFinished) LpColors.Gray else LpColors.White,
                                        fontSize = if (timerFinished) 34.sp else 46.sp,
                                        fontWeight = FontWeight.Light,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MonoButton(
                                            when {
                                                timerFinished -> "Ulangi"
                                                timerRunning -> "Jeda"
                                                else -> "Mulai"
                                            },
                                            filled = true
                                        ) {
                                            when {
                                                timerFinished -> {
                                                    timerSeconds = 300
                                                    timerStart()
                                                }
                                                timerRunning -> timerStop()
                                                else -> timerStart()
                                            }
                                        }
                                        MonoButton("+1 mnt", filled = false) {
                                            timerPreset(timerSeconds + 60)
                                        }
                                        MonoButton("Reset", filled = false) {
                                            timerStop()
                                            timerPreset(300)
                                        }
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(5, 10, 25, 45).forEach { minutes ->
                                            MonoButton("$minutes mnt", filled = false) {
                                                timerStop()
                                                timerPreset(minutes * 60)
                                            }
                                        }
                                    }
                                }
                            }
                            "quiet" -> QuietHoursScreen(
                                apps = installedApps.map { app ->
                                    (customLabels[app.packageName] ?: app.name) to app.packageName
                                },
                                windows = quietHours,
                                editing = quietEditing,
                                onEdit = { pkg -> quietEditing = if (quietEditing == pkg) null else pkg },
                                onSet = { pkg, win ->
                                    quietHours = if (win == null) quietHours - pkg
                                    else quietHours + (pkg to win)
                                    quietEditing = null
                                    scope.launch { store.saveQuietHours(LightOsStore.encodeMap(quietHours)) }
                                },
                                onHome = { goHome() }
                            )
                            "report" -> WeeklyReportScreen(
                                rows = dailyUsage(context, 7),
                                onHome = { goHome() }
                            )
                            "audit" -> AuditScreen(
                                apk = apkSizeText(context),
                                rows = listOf(
                                    "Launcher Default" to if (isDefaultLauncher(context)) "OK" else "Belum",
                                    "Aksesibilitas Kunci" to if (LockHelper.isAccessibilityEnabled(context)) "OK" else "Belum",
                                    "Admin Perangkat" to if (adminOn) "OK" else "Belum",
                                    "Akses Notifikasi" to if (notifAccessOn) "OK" else "Belum",
                                    "Izin Notifikasi" to if (ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED) "OK" else "Belum",
                                    "Usage Access" to if (hasUsageAccess(context)) "OK" else "Belum",
                                    "Kalender" to if (calendarAccess) "OK" else "Belum",
                                    "Mikrofon" to if (ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED) "OK" else "Belum",
                                    "SMS" to if (ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.READ_SMS
                                    ) == PackageManager.PERMISSION_GRANTED) "OK" else "Belum",
                                    "Lokasi (Wi-Fi)" to if (LightOsWifi.hasPermission(context)) "OK" else "Belum",
                                    "Ubah Cahaya" to if (Settings.System.canWrite(context)) "OK" else "Belum",
                                    "Kebijakan Notifikasi" to if ((context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                                        .isNotificationPolicyAccessGranted) "OK" else "Belum",
                                    "Baterai XOS" to if (isIgnoringBatteryOptimizations(context)) "OK" else "Belum"
                                ),
                                onFix = { view = "setup" },
                                onHome = { goHome() }
                            )
                            "limits" -> LimitsScreen(
                                apps = installedApps.map { app ->
                                    (customLabels[app.packageName] ?: app.name) to app.packageName
                                },
                                limits = usageLimits,
                                editing = limitEditing,
                                onEdit = { pkg -> limitEditing = if (limitEditing == pkg) null else pkg },
                                onSet = { pkg, menit ->
                                    usageLimits = if (menit == null) usageLimits - pkg
                                    else usageLimits + (pkg to menit.toString())
                                    limitEditing = null
                                    scope.launch {
                                        store.saveUsageLimits(LightOsStore.encodeMap(usageLimits))
                                    }
                                },
                                onHome = { goHome() }
                            )
                            "usage" -> UsageScreen(
                                total = screenTimeText.ifEmpty { "—" },
                                rows = topAppsToday(context, 8).map { (pkg, menit) ->
                                    val nama = customLabels[pkg]
                                        ?: installedApps.firstOrNull { it.packageName == pkg }?.name
                                        ?: pkg.substringAfterLast('.').ifBlank { pkg }
                                    nama to menit
                                },
                                onOpen = { nama ->
                                    installedApps.firstOrNull { it.name == nama }?.let { openEntry(it) }
                                },
                                onHome = { goHome() }
                            )
                            "alarm" -> AlarmScreen(
                                hour = alarmHour,
                                minute = alarmMinute,
                                daily = alarmDaily,
                                remaining = nextAlarmText(alarmHour, alarmMinute),
                                onHour = {
                                    alarmHour = it
                                    if (alarmMinute !in 0..59) alarmMinute = 0
                                    scope.launch { store.saveAlarm(alarmHour, alarmMinute, alarmDaily) }
                                },
                                onMinute = {
                                    alarmMinute = it
                                    scope.launch { store.saveAlarm(alarmHour, alarmMinute, alarmDaily) }
                                },
                                onDaily = {
                                    alarmDaily = it
                                    scope.launch { store.saveAlarm(alarmHour, alarmMinute, alarmDaily) }
                                },
                                onOff = {
                                    alarmHour = -1
                                    scope.launch { store.saveAlarm(-1, alarmMinute, alarmDaily) }
                                },
                                onHome = { goHome() }
                            )
                            "notif" -> NotifScreen(
                                rows = NotifBus.rows,
                                appName = { pkg ->
                                    customLabels[pkg]
                                        ?: installedApps.firstOrNull { it.packageName == pkg }?.name
                                        ?: pkg.substringAfterLast('.').ifBlank { pkg }
                                },
                                onOpen = { pkg ->
                                    if (pkg.isNotEmpty()) launchApp(context, pkg)
                                },
                                onDismiss = { key -> NotifBus.dismiss(key) },
                                onHome = { goHome() }
                            )
                            "sleep" -> SleepScreen(
                                now = now,
                                battery = batteryPct,
                                reminderAt = reminderAt,
                                alarmHour = alarmHour,
                                alarmMinute = alarmMinute,
                                alarmDaily = alarmDaily,
                                onSetReminder = { menit ->
                                    reminderAt = System.currentTimeMillis() + menit * 60_000L
                                    scope.launch { store.saveReminderAt(reminderAt) }
                                },
                                onClearReminder = {
                                    reminderAt = 0L
                                    scope.launch { store.saveReminderAt(0L) }
                                },
                                onEditAlarm = { view = "alarm" },
                                onExit = { goHome() }
                            )
                            "phone" -> {
                                PhoneScreen(
                                    number = dialNumber,
                                    onDigit = { d -> if (dialNumber.length < 18) dialNumber += d },
                                    onErase = { dialNumber = dialNumber.dropLast(1) },
                                    onClear = { dialNumber = "" },
                                    onHome = { goHome() },
                                    onCall = {
                                        if (dialNumber.isNotBlank()) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Intent.ACTION_DIAL,
                                                        Uri.parse("tel:" + dialNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' })
                                                    )
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                            "sms" -> {
                                SmsScreen(
                                    threads = smsThreads,
                                    unread = unreadSms,
                                    denied = smsDenied,
                                    onOpen = { t ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:${t.address}")))
                                        }
                                    },
                                    onRetry = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.READ_SMS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            smsThreads = SmsBox.loadThreads(context)
                                            smsLoaded = true
                                            smsDenied = false
                                        } else {
                                            smsLauncher.launch(Manifest.permission.READ_SMS)
                                        }
                                    },
                                    onHome = { goHome() }
                                )
                            }
                            "blocked" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "DIBLOKIR",
                                        color = LpColors.Dim,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        blockedApp?.name ?: "Aplikasi",
                                        color = LpColors.White,
                                        fontSize = 22.sp,
                                        letterSpacing = (-0.4).sp
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (blockedReason == "Jam tenang") "Aplikasi ini masuk jam tenang."
                                        else "Aplikasi ini kamu blokir lewat Jeda Sadar.",
                                        color = LpColors.Gray,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MonoButton("Kembali", filled = true) { goHome() }
                                        MonoButton("Buka (jeda)", filled = false) {
                                            pauseApp = blockedApp
                                            view = "pause"
                                        }
                                    }
                                }
                            }
        }
    }

    // Layar-layar editor dipisah ke lambda komposit sendiri (batas 64 KB per method)
    val contentEditor: @Composable () -> Unit = {
        when (view) {
                            "layout" -> {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        if (undoFolder != null) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF101012))
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Dihapus: ${undoFolder?.name}",
                                                    color = LpColors.Gray,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "URUNGKAN",
                                                    color = LpColors.White,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier
                                                        .clickable { undoDeleteFolder() }
                                                        .padding(start = 12.dp)
                                                )
                                            }
                                        }
                                    }
                                    itemsIndexed(foldersDef) { idx, def ->
                                        val dragging = dragFolderIdx == idx
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .offset {
                                                    IntOffset(
                                                        0,
                                                        if (dragging) dragOffsetY.roundToInt() else 0
                                                    )
                                                }
                                                .zIndex(if (dragging) 2f else 0f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (dragging) Color(0xFF16161A) else Color.Transparent)
                                                .drawBehind {
                                                    if (dragFolderIdx >= 0 && dragTargetIdx == idx) {
                                                        drawLine(
                                                            color = LpColors.White.copy(alpha = 0.9f),
                                                            start = Offset(0f, 0f),
                                                            end = Offset(size.width, 0f),
                                                            strokeWidth = 1.dp.toPx()
                                                        )
                                                    }
                                                }
                                                .pointerInput(def.id, foldersDef.size) {
                                                    val rowPx = 44.dp.toPx()
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            dragFolderIdx = idx
                                                            dragTargetIdx = idx
                                                            dragOffsetY = 0f
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDrag = { change, amount ->
                                                            change.consume()
                                                            dragOffsetY += amount.y
                                                            val target = (idx + (dragOffsetY / rowPx).roundToInt())
                                                                .coerceIn(0, (foldersDef.size - 1).coerceAtLeast(0))
                                                            if (target != dragTargetIdx) {
                                                                dragTargetIdx = target
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            val from = dragFolderIdx
                                                            val target = dragTargetIdx
                                                            dragFolderIdx = -1
                                                            dragTargetIdx = -1
                                                            dragOffsetY = 0f
                                                            if (from >= 0 && target >= 0 && target != from) {
                                                                moveFolder(from, target - from)
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            dragFolderIdx = -1
                                                            dragTargetIdx = -1
                                                            dragOffsetY = 0f
                                                        }
                                                    )
                                                }
                                                .clickable {
                                                    editFolderId = def.id
                                                    confirmDeleteFolder = false
                                                    view = "folder-edit"
                                                }
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(def.glyph, color = LpColors.Gray, fontSize = 14.sp)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = def.name,
                                                color = LpColors.White,
                                                fontSize = 17.sp,
                                                letterSpacing = (-0.4).sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${def.items.size}",
                                                color = LpColors.Dim,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            MonoMini("↑") { moveFolder(idx, -1) }
                                            Spacer(Modifier.width(4.dp))
                                            MonoMini("↓") { moveFolder(idx, 1) }
                                        }
                                    }
                                    item {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = "Tahan & seret untuk mengurutkan, atau pakai ↑ ↓. Ketuk untuk ubah nama, isi, atau hapus.",
                                            color = LpColors.Dim,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 10.dp)
                                        )
                                    }
                                }
                            }
                            "folder-edit" -> {
                                val def = foldersDef.firstOrNull { it.id == editFolderId }
                                if (def == null) {
                                    LaunchedEffect(Unit) { view = "layout" }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        Text(
                                            text = "NAMA",
                                            color = LpColors.Dim,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        BasicTextField(
                                            value = def.name,
                                            onValueChange = { text ->
                                                updateFolder(def.id) { it.copy(name = text.take(14)) }
                                            },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = LpColors.White,
                                                fontSize = 18.sp
                                            ),
                                            cursorBrush = SolidColor(LpColors.White),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(Color(0xFF1E1E20))
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = "GLYPH",
                                            color = LpColors.Dim,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            HomeLayout.glyphs.forEach { g ->
                                                val on = def.glyph == g
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (on) LpColors.SurfaceAlt else Color.Transparent)
                                                        .border(
                                                            1.dp,
                                                            if (on) Color(0xFF3A3A3D) else Color(0xFF1C1C1E),
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                        .clickable { updateFolder(def.id) { it.copy(glyph = g) } },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = g,
                                                        color = if (on) LpColors.White else LpColors.Dim,
                                                        fontSize = 13.sp
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MonoButton("Pilih Aplikasi", filled = true) { view = "folder-pick" }
                                            MonoButton("Hapus", filled = false) { confirmDeleteFolder = true }
                                        }
                                        if (confirmDeleteFolder) {
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = "Hapus folder \"${def.name}\"? Aplikasi tidak akan dihapus.",
                                                color = LpColors.Gray,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                MonoButton("YAKIN", filled = true) { deleteFolder(def.id) }
                                                MonoButton("Batal", filled = false) { confirmDeleteFolder = false }
                                            }
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            text = "ISI FOLDER",
                                            color = LpColors.Dim,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        val members = def.items.map { HomeLayout.labelFor(it) } +
                                            installedApps
                                                .filter { folderMap[it.packageName] == def.id }
                                                .map { customLabels[it.packageName] ?: it.name }
                                        if (members.isEmpty()) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = "Belum ada aplikasi.",
                                                color = LpColors.Dim,
                                                fontSize = 11.sp
                                            )
                                        }
                                        LazyColumn(modifier = Modifier.weight(1f)) {
                                            itemsIndexed(members) { _, m ->
                                                Text(
                                                    text = m,
                                                    color = LpColors.Gray,
                                                    fontSize = 13.sp,
                                                    modifier = Modifier.padding(vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "folder-add" -> {
                                val targetFolder = currentFolder
                                if (targetFolder != null) {
                                    val available = installedApps
                                        .filter { !hiddenPackages.contains(it.packageName) }
                                        .map { decorateApp(it) }
                                    LazyColumn {
                                        itemsIndexed(available) { _, app ->
                                            val inFolder = folderMap[app.packageName] == targetFolder.id
                                            ListRow(
                                                label = app.name,
                                                sub = if (inFolder) "✓" else "+",
                                                fontSize = 17,
                                                onClick = {
                                                    val next = folderMap.toMutableMap()
                                                    if (inFolder) next.remove(app.packageName)
                                                    else next[app.packageName] = targetFolder.id
                                                    folderMap = next
                                                    scope.launch { store.saveFolderMap(next) }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
        }
    }

    // Layar-layar settings dipisah ke lambda komposit sendiri (batas 64 KB per method)
    val contentSettings: @Composable () -> Unit = {
        when (view) {
                            "settings" -> {
                                val lookGroups = listOf(
                                    Triple("display", "Tampilan & Ergonomi", "Grill, knob, jam, jarak baris"),
                                    Triple("gesture", "Gestur & Tata Letak", "Pintasan, tata letak folder")
                                )
                                val functionGroups = listOf(
                                    Triple("folders", "Folder & Aplikasi", "Isi folder, urutan, sembunyikan"),
                                    Triple("focus", "Fokus & Jeda Sadar", "Jeda, jam tenang, batas"),
                                    Triple("ai", "AI, Suara & Bahasa", if (voiceAi) "Suara aktif" else "Suara mati"),
                                    Triple("defaults", "Launcher & Bawaan", if (isDefaultLauncher(context)) "Sudah default" else "Belum default"),
                                    Triple("perms", "Perizinan Sistem", "Izin sistem & akses")
                                )
                                Column(modifier = Modifier.fillMaxSize()) {
                                    SettingsSearchField(
                                        query = settingsQuery,
                                        onQueryChange = { settingsQuery = it }
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    if (settingsQuery.isNotBlank()) {
                                        val q = settingsQuery
                                        val hits = mutableListOf<UniHit>()
                                        SettingsIndex.filter { it.first.contains(q, ignoreCase = true) }
                                            .take(6)
                                            .forEach { hit ->
                                                hits.add(
                                                    UniHit(hit.first, "Pengaturan") {
                                                        settingsGroup = hit.second
                                                        expandedSetting = if (choiceOptions(hit.first).isNotEmpty()) {
                                                            hit.first
                                                        } else {
                                                            null
                                                        }
                                                        view = "settings-sub"
                                                    }
                                                )
                                            }
                                        Shortcuts.actions.filter { it.second.contains(q, ignoreCase = true) }
                                            .take(3)
                                            .forEach { act ->
                                                hits.add(
                                                    UniHit(act.second, "Aksi") {
                                                        settingsQuery = ""
                                                        runShortcut(ShortcutDef("action", act.first))
                                                    }
                                                )
                                            }
                                        HomeLayout.builtInTokens.filter {
                                            it.second.type in ToolTypes && it.second.name.contains(q, ignoreCase = true)
                                        }
                                            .take(4)
                                            .forEach { token ->
                                                hits.add(
                                                    UniHit(token.second.name, "Alat") {
                                                        settingsQuery = ""
                                                        openEntry(token.second)
                                                    }
                                                )
                                            }
                                        installedApps.filter { it.name.contains(q, ignoreCase = true) }
                                            .take(6)
                                            .forEach { app ->
                                                hits.add(
                                                    UniHit(app.name, "Aplikasi") {
                                                        searchQuery = ""
                                                        openEntry(app)
                                                    }
                                                )
                                            }
                                        folders.filter { it.name.contains(q, ignoreCase = true) }
                                            .take(4)
                                            .forEach { f ->
                                                hits.add(
                                                    UniHit(f.name, "Folder") {
                                                        currentFolder = f
                                                        selectedIndex = 0
                                                        view = "folder"
                                                    }
                                                )
                                            }
                                        notes.filter { it.text.contains(q, ignoreCase = true) }
                                            .take(3)
                                            .forEach { note ->
                                                hits.add(
                                                    UniHit(Notes.title(note.text), "Catatan") {
                                                        settingsQuery = ""
                                                        noteEditingId = note.id
                                                        view = "note-edit"
                                                    }
                                                )
                                            }
                                        smsThreads.filter {
                                            it.body.contains(q, ignoreCase = true) || it.address.contains(q, ignoreCase = true)
                                        }.take(3).forEach { t ->
                                            hits.add(
                                                UniHit(t.body.take(36), "Pesan · ${t.address}") {
                                                    settingsQuery = ""
                                                    view = "sms"
                                                }
                                            )
                                        }
                                        if (hits.isEmpty()) {
                                            Text(
                                                text = "Tidak ada yang cocok: \"$q\"",
                                                color = LpColors.Dim,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                        SettingsSearchResults(
                                            hits = hits,
                                            modifier = Modifier.weight(1f),
                                            onUsed = {
                                                lastSearch = q
                                                scope.launch { store.saveLastSearch(q) }
                                            }
                                        )
                                    } else if (settingsSimple) {
                                        // Mode sederhana: hanya empat pintu masuk + pencarian di atas.
                                        Spacer(Modifier.height(8.dp))
                                        val simpleGroups = listOf(
                                            Triple("display", "Tampilan", "Grill, knob, jam, jarak baris"),
                                            Triple("folders", "Folder & Aplikasi", "Isi folder, urutan, sembunyikan"),
                                            Triple("ai", "AI & Suara", if (aiModel.isNotBlank()) "Model siap" else "Model & perintah"),
                                            Triple("perms", "Izin & Sistem", "Izin, keyboard, launcher default")
                                        )
                                        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            item {
                                                Text(
                                                    text = "Pilih satu untuk mengatur · atau cari di kotak atas",
                                                    color = LpColors.Dim,
                                                    fontSize = 9.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                            itemsIndexed(simpleGroups) { _, g ->
                                                ListRow(
                                                    label = g.second,
                                                    sub = g.third,
                                                    fontSize = 16,
                                                    onClick = {
                                                        settingsGroup = g.first
                                                        expandedSetting = null
                                                        view = "settings-sub"
                                                    }
                                                )
                                            }
                                            item {
                                                Spacer(Modifier.height(8.dp))
                                                ListRow(
                                                    label = "Tampilkan semua pengaturan",
                                                    sub = "7 grup · untuk yang ingin detail",
                                                    fontSize = 13,
                                                    onClick = {
                                                        settingsSimple = false
                                                        scope.launch { store.saveSettingsSimple(false) }
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.height(2.dp))
                                        // Mode satu tangan: daftar grup menempel ke bawah agar terjangkau jempol
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            Box(
                                                modifier = if (oneHand) {
                                                    Modifier.fillMaxWidth().fillMaxHeight(0.62f)
                                                } else {
                                                    Modifier.fillMaxSize()
                                                },
                                                contentAlignment = Alignment.BottomCenter
                                            ) {
                                                SettingsGroupList(
                                                    showLook = true,
                                                    showFunction = true,
                                                    lookGroups = lookGroups,
                                                    functionGroups = functionGroups,
                                                    quickPicks = listOf(
                                                        Triple("display", "Jarak Baris Folder", "${rowPadDp}dp"),
                                                        Triple("folders", "Urutan Isi Folder", if (folderSort == "self") "Urutan Sendiri" else if (folderSort == "az") "Abjad A–Z" else "Abjad Z–A"),
                                                        Triple("display", "Mode Satu Tangan", if (oneHand) "Aktif" else "Mati"),
                                                        Triple("gesture", "Pintasan Kanan (bawah)", bottomLabel("right"))
                                                    ),
                                                    onOpenGroup = { id ->
                                                        settingsGroup = id
                                                        expandedSetting = null
                                                        view = "settings-sub"
                                                    },
                                                    onSimpleMode = {
                                                        settingsSimple = true
                                                        scope.launch { store.saveSettingsSimple(true) }
                                                    },
                                                    onOpenSetting = { group, title ->
                                                        settingsGroup = group
                                                        expandedSetting = if (choiceOptions(title).isNotEmpty()) title else null
                                                        view = "settings-sub"
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "ai-model" -> {
                                val activeName = aiModel
                                val freeMb = runCatching {
                                    val stat = android.os.StatFs(AiModels.modelDir(context).absolutePath)
                                    (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
                                }.getOrDefault(0L)
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = "MODEL AI · DIUNDUH SEKALI KE HP",
                                        color = LpColors.Dim,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                    Text(
                                        text = if (activeName.isNotBlank()) {
                                            "Aktif: ${AiModels.optionForFile(activeName)?.label ?: activeName} · " +
                                                AiModels.sizeOnDiskText(context, activeName)
                                        } else {
                                            "Belum ada model. Unduh salah satu di bawah."
                                        },
                                        color = if (activeName.isNotBlank()) LpColors.White else LpColors.Gray,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = "Ruang kosong ±$freeMb MB · tanpa akun, tanpa kunci API",
                                        color = LpColors.Dim,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                    )
                                    LazyColumn(modifier = Modifier.weight(1f)) {
                                        itemsIndexed(AiModels.options) { _, option ->
                                            val downloaded = AiModels.isDownloaded(context, option)
                                            val downloading = aiDownloadId > 0L && aiDownloadName == option.fileName
                                            val isActive = activeName == option.fileName
                                            val badge = when {
                                                option.smartest -> " · PALING PINTAR"
                                                option.recommended -> " · DISARANKAN"
                                                else -> ""
                                            }
                                            ListRow(
                                                label = option.label,
                                                sub = when {
                                                    downloading -> "Mengunduh $aiProgress% · ${option.sizeLabel}"
                                                    isActive -> "Aktif · ${AiModels.sizeOnDiskText(context, option.fileName)}"
                                                    downloaded -> "Terpasang$badge · ketuk untuk memakai"
                                                    else -> "${option.sizeLabel} · ${option.note}$badge" + if (option.ramHint.isBlank()) "" else " · ${option.ramHint}"
                                                },
                                                selected = isActive,
                                                fontSize = 15,
                                                onClick = {
                                                    if (downloading) {
                                                        aiImportNote = "Masih mengunduh ${option.label}…"
                                                    } else if (downloaded) {
                                                        aiModel = option.fileName
                                                        scope.launch { store.saveAiModel(option.fileName) }
                                                        aiImportNote = "${option.label} dipakai."
                                                    } else {
                                                        val neededMb = (option.approxBytes / (1024L * 1024L)) + 64L
                                                        val notEnough = freeMb in 1 until neededMb
                                                        val id = if (notEnough) {
                                                            null
                                                        } else {
                                                            runCatching { AiModels.startDownload(context, option) }.getOrNull()
                                                        }
                                                        if (notEnough) {
                                                            aiImportNote = "Ruang tidak cukup: butuh ±${option.sizeLabel}."
                                                        } else if (id != null && id > 0L) {
                                                            aiDownloadId = id
                                                            aiDownloadName = option.fileName
                                                            aiProgress = 0
                                                            scope.launch { store.saveAiDownloadId(id) }
                                                            aiImportNote = "Mengunduh ${option.label}…"
                                                        } else {
                                                            aiImportNote = "Tidak bisa mulai unduh. Periksa koneksi."
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                        item {
                                            Spacer(Modifier.height(8.dp))
                                            ListRow(
                                                label = "Mesin AI",
                                                sub = if (AiEngine.isAvailable()) {
                                                    if (localAi != null) "Siap di memori · arm64" else "Siap · arm64"
                                                } else {
                                                    "Tidak tersedia di perangkat ini (butuh arm64)"
                                                },
                                                fontSize = 15,
                                                onClick = { }
                                            )
                                            if (localAi != null) {
                                                ListRow(
                                                    label = "Bongkar dari RAM",
                                                    sub = "Model tetap tersimpan di HP",
                                                    fontSize = 15,
                                                    onClick = {
                                                        localAi?.close()
                                                        localAi = null
                                                        aiImportNote = "Model dikeluarkan dari memori."
                                                    }
                                                )
                                            }
                                            ListRow(
                                                label = "Impor dari File",
                                                sub = "Pilih .gguf yang sudah di HP",
                                                fontSize = 15,
                                                onClick = { aiModelPicker.launch(arrayOf("*/*")) }
                                            )
                                            if (activeName.isNotBlank()) {
                                                ListRow(
                                                    label = "Hapus Model Aktif",
                                                    sub = AiModels.sizeOnDiskText(context, activeName),
                                                    fontSize = 15,
                                                    onClick = {
                                                        AiModels.deleteModel(context, activeName)
                                                        aiModel = ""
                                                        scope.launch { store.saveAiModel("") }
                                                        aiImportNote = "Model dihapus."
                                                    }
                                                )
                                            }
                                            if (aiImportNote.isNotBlank()) {
                                                Text(
                                                    text = aiImportNote,
                                                    color = LpColors.Gray,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                            Text(
                                                text = if (AiEngine.isAvailable()) {
                                                    "Mesin luring (llama.cpp) aktif di perangkat ini. Perintah yang tidak " +
                                                        "dikenal aturan luring akan dijawab oleh model yang dipilih, tanpa internet."
                                                } else {
                                                    "Model disimpan di folder aplikasi. Mesin native hanya tersedia untuk " +
                                                        "arm64; di perangkat lain semua perintah tetap dijalankan aturan luring."
                                                },
                                                color = LpColors.Dim,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace,
                                                lineHeight = 14.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            "settings-sub" -> {
                                val isDefaultNow = isDefaultLauncher(context)
                                val imeOn = isKeyboardEnabled(context)
                                val writeOk = Settings.System.canWrite(context)
                                val dndOk = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                                    .isNotificationPolicyAccessGranted
                                val micOk = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val rows = when (settingsGroup) {
                                    "gesture" -> listOf(
                                        "Pintasan Kiri (bawah)" to bottomLabel("left"),
                                        "Pintasan Kanan (bawah)" to bottomLabel("right"),
                                        "Tata Letak Layar Utama" to "${foldersDef.size} folder",
                                        "Ketuk 2× Jam → Kunci" to if (gestureDoubleTapLock) "Aktif" else "Mati",
                                        "Geser ke Atas → Semua" to if (gestureSwipeAll) "Aktif" else "Mati",
                                        "Geser ke Bawah → Panel Cepat" to if (gesturePanel) "Aktif" else "Mati",
                                        "Aksesibilitas Kunci" to if (a11yOn) "AKTIF" else "Belum",
                                        "Admin Perangkat" to if (adminOn) "AKTIF" else "Belum"
                                    )
                                    "display" -> listOf(
                                        "Profil Tampilan" to profileLabel(appearanceProfile),
                                        "Tinggi Grill Atas" to "${grillHeight.value.toInt()}dp",
                                        "Posisi Knob" to if (knobOnLeft) "Kiri" else "Kanan",
                                        "Posisi Knob Vertikal" to if (knobCenter) "Tengah" else "Bawah",
                                        "Bar Baterai & Hari" to if (showBars) "Aktif" else "Mati",
                                        "Ukuran Jam" to "${clockSizeSp}sp",
                                        "Posisi Daftar Folder" to if (foldersBottom) "Bawah" else "Atas",
                                        "Jarak Baris Folder" to "${rowPadDp}dp",
                                        "Mode Tidur / Malam" to if (nightMode) "Aktif" else "Mati",
                                        "Mode Malam Otomatis" to if (autoNight) "22:00–06:00" else "Mati",
                                        "Jadwal Profil Otomatis" to if (autoProfile) "06:00 / 18:00" else "Mati",
                                        "Alarm" to if (alarmHour < 0) "Mati"
                                            else "${alarmHour.toString().padStart(2, '0')}:${alarmMinute.toString().padStart(2, '0')}" +
                                                if (alarmDaily) " harian" else "",
                                        "Tunda Alarm" to "$snoozeMinutes menit",
                                        "Mode Satu Tangan" to if (oneHand) "Aktif" else "Mati",
                                        "Profil via Wi-Fi" to if (wifiTrigger.isBlank()) "Belum aktif"
                                            else wifiTriggerText() + if (wifiNow.isBlank()) "" else " · $wifiNow",
                                        "Hapus Pemicu Wi-Fi" to if (wifiTrigger.isBlank()) "—" else "Hapus",
                                        "Layar Tidur" to "Jam besar",
                                        "Bagikan Profil" to "${customProfiles.size} profil",
                                        "Impor Profil" to importNote.ifBlank { "Dari papan klip" },
                                        "Buka Panel Cepat" to "Setengah layar",
                                        "Kembalikan Tampilan Awal" to "Reset"
                                    )
                                    "folders" -> listOf(
                                        "Tata Letak & Urutan" to "Ubah",
                                        "Jumlah Folder" to "${folders.size}",
                                        "Urutan Daftar" to if (sortFoldersAZ) "Abjad A–Z" else "Manual",
                                        "Urutan Isi Folder" to when (folderSort) {
                                            "az" -> "Abjad A–Z"
                                            "za" -> "Abjad Z–A"
                                            else -> "Urutan Sendiri"
                                        },
                                        "Dot Notifikasi" to if (showNotifDots) "Aktif" else "Mati",
                                        "Aplikasi Tersembunyi" to "${hiddenPackages.size} app",
                                        "Ubah PIN (4 angka)" to "••••"
                                    )
                                    "focus" -> listOf(
                                        "Fokus Sekarang" to if (focusActive) {
                                            if (focusRemainingMin > 0) "$focusRemainingMin mnt" else "Jadwal"
                                        } else "Mulai 30 mnt",
                                        "Jadwal Fokus Malam" to if (focusSchedule) "22:00–06:00" else "Mati",
                                        "Jeda Normal" to "$pauseNormal detik",
                                        "Jeda Mode Malam" to "$pauseNight detik",
                                        "Batas Pemakaian" to if (usageLimits.isEmpty()) "Belum ada" else "${usageLimits.size} app",
                                        "Jangan Ganggu Otomatis" to if (dndSchedule) "22:00–06:00" else "Mati",
                                        "Jam Tenang per App" to if (quietHours.isEmpty()) "Belum ada" else "${quietHours.size} app",
                                        "App Terjeda" to "${distractPackages.size} app"
                                    )
                                    "ai" -> listOf(
                                        "AI Dock Ringkas" to if (compactDock) "Aktif" else "Mati",
                                        "Perintah Suara" to if (voiceAi) "Aktif · id-ID" else "Mati",
                                        "Bahasa" to "Indonesia",
                                        "Model AI" to when {
                                            aiDownloadId > 0L -> "Mengunduh $aiProgress%"
                                            aiModel.isNotBlank() -> AiModels.sizeOnDiskText(context, aiModel)
                                            else -> "Belum diunduh"
                                        }
                                    )
                                    "defaults" -> listOf(
                                        "Jadikan Launcher Default" to if (isDefaultNow) "SUDAH" else "Belum",
                                        "LightOS Keyboard" to if (imeOn) "AKTIF" else "Belum",
                                        "Telepon" to "Papan angka",
                                        "Pesan" to if (unreadSms > 0) "$unreadSms belum dibaca" else "Kotak masuk",
                                        "Aplikasi Bawaan Sistem" to "Kelola"
                                    )
                                    else -> listOf(
                                        "Ubah Cahaya" to if (writeOk) "AKTIF" else "Belum",
                                        "Volume / DND" to if (dndOk) "AKTIF" else "Belum",
                                        "Notifikasi Masuk" to "${NotifBus.rows.size} aktif",
                                        "Pemakaian Hari Ini" to screenTimeText.ifEmpty { "—" },
                                        "Laporan Mingguan" to "7 hari",
                                        "Audit Izin & Ukuran" to apkSizeText(context),
                                        "Cadangan Otomatis" to "Mingguan · ${lastBackupText()}",
                                        "Akses Notifikasi" to if (notifAccessOn) "AKTIF" else "Belum",
                                        "Usage Access" to if (screenTimeText.isNotEmpty()) "AKTIF" else "Belum",
                                        "Kalender (Fokus)" to if (calendarAccess) "AKTIF" else "Belum",
                                        "Mikrofon (AI)" to if (micOk) "AKTIF" else "Belum",
                                        "Baterai XOS" to if (isIgnoringBatteryOptimizations(context)) "AKTIF" else "Belum",
                                        "Panduan Izin" to "Buka ulang",
                                        "Diagnostik" to "Cek sistem",
                                        "Cadangkan (JSON)" to "Bagikan",
                                        "Pulihkan dari JSON" to "Impor"
                                    )
                                }
                                val visibleRows = if (settingsQuery.isBlank()) rows
                                    else rows.filter { it.first.contains(settingsQuery, ignoreCase = true) }
                                Column(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = when (settingsGroup) {
                                        "gesture" -> "GESTUR & TATA LETAK"
                                        "display" -> "TAMPILAN & ERGONOMI"
                                        "folders" -> "FOLDER & APLIKASI"
                                        "focus" -> "FOKUS & JEDA SADAR"
                                        "ai" -> "AI, SUARA & BAHASA"
                                        "defaults" -> "LAUNCHER & BAWAAN"
                                        else -> "PERIZINAN SISTEM"
                                    },
                                    color = LpColors.White,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
                                )
                                if (settingsGroup == "display") {
                                    LivePreviewPanel(
                                        clockSizeSp = clockSizeSp,
                                        foldersBottom = foldersBottom,
                                        rowPadDp = rowPadDp,
                                        folderRows = folderRows,
                                        knobCenter = knobCenter,
                                        knobOnLeft = knobOnLeft,
                                        compactDock = compactDock,
                                        showBars = showBars,
                                        compact = expandedSetting != null
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "KETUK BARIS ▾ LALU PILIH LANGSUNG",
                                        color = LpColors.Dim,
                                        fontSize = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 0.5.sp,
                                        modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
                                    )
                                }
                                LazyColumn(modifier = Modifier.weight(1f)) {
                                    if (settingsQuery.isNotBlank()) {
                                        item {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF101012))
                                                    .clickable { settingsQuery = "" }
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Filter: \"$settingsQuery\"",
                                                    color = LpColors.Gray,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                Text(
                                                    text = "TAMPILKAN SEMUA",
                                                    color = LpColors.White,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                    if (settingsGroup == "ai") {
                                        item {
                                            Text(
                                                text = "Perintah yang sudah dikenal (ketik atau ucapkan):\n" +
                                                    "· catat <isi> — menambah ke Catatan\n" +
                                                    "· timer 5 menit — menjalankan timer\n" +
                                                    "· buka <nama app> — membuka aplikasi\n" +
                                                    "· cari <kata> — mencari di Semua Aplikasi\n" +
                                                    "· volume 40 — mengatur volume\n" +
                                                    "· senter — menyalakan/mematikan obor\n" +
                                                    "· kunci — mengunci layar\n" +
                                                    "· mode malam — mengubah tema\n" +
                                                    "· alarm 6 pagi — membuka alarm\n" +
                                                    "· jeda sadar — memulai jeda\n" +
                                                    "· kecerahan 60 — mengatur kecerahan\n" +
                                                    "· baterai · jam berapa — info cepat\n" +
                                                    "· bantuan — daftar perintah\n" +
                                                    "AI masih bekerja luring dengan aturan tetap; belum ada model bahasa.",
                                                color = LpColors.Dim,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                lineHeight = 15.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    itemsIndexed(visibleRows) { _, r ->
                                        val opts = choiceOptions(r.first)
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                        ListRow(
                                            label = r.first,
                                            sub = if (opts.isEmpty()) r.second else "${r.second}  ▾",
                                            selected = lastChanged == r.first,
                                            fontSize = 14,
                                            onClick = {
                                            if (opts.isNotEmpty()) {
                                                expandedSetting = if (expandedSetting == r.first) null else r.first
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else {
                                              when (r.first) {
                                                "Pintasan Kiri (bawah)" -> {
                                                    shortcutTarget = "left"
                                                    view = "shortcut-pick"
                                                }
                                                "Pintasan Kanan (bawah)" -> {
                                                    shortcutTarget = "right"
                                                    view = "shortcut-pick"
                                                }
                                                "Tata Letak Layar Utama", "Tata Letak & Urutan" -> openLayoutEditor()
                                                "Ketuk 2× Jam → Kunci" -> {
                                                    gestureDoubleTapLock = !gestureDoubleTapLock
                                                    scope.launch { store.saveGestureDoubleTapLock(gestureDoubleTapLock) }
                                                }
                                                "Geser ke Atas → Semua" -> {
                                                    gestureSwipeAll = !gestureSwipeAll
                                                    scope.launch { store.saveGestureSwipeAll(gestureSwipeAll) }
                                                }
                                                "Aksesibilitas Kunci" -> LockHelper.openAccessibilitySettings(context)
                                                "Admin Perangkat" -> if (adminOn) {
                                                    LockHelper.removeDeviceAdmin(context)
                                                } else {
                                                    LockHelper.requestDeviceAdmin(context)
                                                }
                                                "Tinggi Grill Atas" -> {
                                                    val next = when (grillHeight.value.toInt()) {
                                                        140 -> 155
                                                        155 -> 165
                                                        165 -> 180
                                                        else -> 140
                                                    }
                                                    grillHeight = next.dp
                                                    scope.launch { store.saveGrillHeight(next.toFloat()) }
                                                }
                                                "Posisi Knob" -> {
                                                    knobOnLeft = !knobOnLeft
                                                    scope.launch { store.saveKnobOnLeft(knobOnLeft) }
                                                }
                                                "Posisi Knob Vertikal" -> {
                                                    knobCenter = !knobCenter
                                                    saveAppearance()
                                                }
                                                "Ukuran Jam" -> {
                                                    clockSizeSp = when (clockSizeSp) {
                                                        34 -> 38
                                                        38 -> 42
                                                        42 -> 46
                                                        else -> 34
                                                    }
                                                    saveAppearance()
                                                }
                                                "Posisi Daftar Folder" -> {
                                                    foldersBottom = !foldersBottom
                                                    saveAppearance()
                                                }
                                                "Jarak Baris Folder" -> {
                                                    rowPadDp = when (rowPadDp) {
                                                        10 -> 13
                                                        13 -> 16
                                                        else -> 10
                                                    }
                                                    saveAppearance()
                                                }
                                                "Jadwal Profil Otomatis" -> {
                                                    autoProfile = !autoProfile
                                                    scope.launch { store.saveAutoProfile(autoProfile) }
                                                }
                                                "Layar Tidur" -> {
                                                    settingsQuery = ""
                                                    expandedSetting = null
                                                    view = "sleep"
                                                }
                                                "Alarm" -> view = "alarm"
                                                "Mode Satu Tangan" -> {
                                                    oneHand = !oneHand
                                                    scope.launch { store.saveOneHand(oneHand) }
                                                }
                                                "Profil via Wi-Fi" -> {
                                                    val ssid = LightOsWifi.currentSsid(context)
                                                    wifiNow = ssid
                                                    if (ssid.isEmpty()) {
                                                        if (!LightOsWifi.hasPermission(context)) {
                                                            locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                                        }
                                                    } else {
                                                        setWifiTrigger(ssid)
                                                    }
                                                }
                                                "Hapus Pemicu Wi-Fi" -> clearWifiTrigger()
                                                "Bagikan Profil" -> shareProfiles()
                                                "Impor Profil" -> {
                                                    importNote = importProfilesFromClipboard()
                                                    markChanged("Impor Profil")
                                                }
                                                "Buka Panel Cepat" -> {
                                                    settingsQuery = ""
                                                    expandedSetting = null
                                                    sheetFraction = 0.58f
                                                    sheetOpen = true
                                                    view = "home"
                                                }
                                                "Geser ke Bawah → Panel Cepat" -> {
                                                    gesturePanel = !gesturePanel
                                                    scope.launch { store.saveGesturePanel(gesturePanel) }
                                                }
                                                "Kembalikan Tampilan Awal" -> {
                                                    grillHeight = 165.dp
                                                    knobOnLeft = true
                                                    knobCenter = true
                                                    foldersBottom = true
                                                    clockSizeSp = 38
                                                    rowPadDp = 13
                                                    folderRows = 5
                                                    compactDock = false
                                                    expandedSetting = null
                                                    saveAppearance()
                                                    scope.launch {
                                                        store.saveGrillHeight(165f)
                                                        store.saveKnobOnLeft(true)
                                                        store.saveFolderRows(5)
                                                        store.saveCompactDock(false)
                                                    }
                                                }
                                                "Legacy Jumlah Folder" -> {
                                                    folderRows = when (folderRows) {
                                                        4 -> 5
                                                        5 -> 6
                                                        else -> 4
                                                    }
                                                    scope.launch { store.saveFolderRows(folderRows) }
                                                }
                                                "AI Dock Ringkas" -> {
                                                    compactDock = !compactDock
                                                    scope.launch { store.saveCompactDock(compactDock) }
                                                }
                                                "Model AI" -> view = "ai-model"
                                                "Bar Baterai & Hari" -> {
                                                    showBars = !showBars
                                                    scope.launch { store.saveShowBars(showBars) }
                                                }
                                                "Mode Tidur / Malam" -> {
                                                    nightMode = !nightMode
                                                    scope.launch { store.saveNightMode(nightMode) }
                                                }
                                                "Mode Malam Otomatis" -> {
                                                    autoNight = !autoNight
                                                    scope.launch { store.saveAutoNight(autoNight) }
                                                }
                                                "Urutan Daftar" -> {
                                                    sortFoldersAZ = !sortFoldersAZ
                                                    scope.launch { store.saveSortFoldersAZ(sortFoldersAZ) }
                                                }
                                                "Dot Notifikasi" -> {
                                                    showNotifDots = !showNotifDots
                                                    scope.launch { store.saveShowNotifDots(showNotifDots) }
                                                }
                                                "Aplikasi Tersembunyi" -> {
                                                    pinPurpose = "unlock"
                                                    pinInput = ""
                                                    pinError = ""
                                                    view = "hidden-pin"
                                                }
                                                "Ubah PIN (4 angka)" -> {
                                                    pinPurpose = "change"
                                                    pinInput = ""
                                                    pinError = ""
                                                    view = "hidden-pin"
                                                }
                                                "Jeda Normal" -> {
                                                    pauseNormal = when (pauseNormal) {
                                                        3 -> 5
                                                        5 -> 10
                                                        else -> 3
                                                    }
                                                    scope.launch { store.savePauseDurations(pauseNormal, pauseNight) }
                                                }
                                                "Jeda Mode Malam" -> {
                                                    pauseNight = when (pauseNight) {
                                                        5 -> 10
                                                        10 -> 15
                                                        else -> 5
                                                    }
                                                    scope.launch { store.savePauseDurations(pauseNormal, pauseNight) }
                                                }
                                                "Fokus Sekarang" -> if (focusActive) stopFocus() else startFocus(30)
                                                "Jadwal Fokus Malam" -> {
                                                    focusSchedule = !focusSchedule
                                                    scope.launch { store.saveFocusSchedule(focusSchedule) }
                                                }
                                                "App Terjeda" -> view = "distract-list"
                                                "Perintah Suara" -> {
                                                    voiceAi = !voiceAi
                                                    scope.launch { store.saveVoiceAi(voiceAi) }
                                                }
                                                "Jadikan Launcher Default" -> requestDefaultLauncher(context)
                                                "LightOS Keyboard" -> openSystemSettings(
                                                    context, Settings.ACTION_INPUT_METHOD_SETTINGS
                                                )
                                                "Telepon" -> {
                                                    dialNumber = ""
                                                    view = "phone"
                                                }
                                                "Pesan" -> {
                                                    val granted = ContextCompat.checkSelfPermission(
                                                        context, Manifest.permission.READ_SMS
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (granted) {
                                                        smsThreads = SmsBox.loadThreads(context)
                                                        unreadSms = SmsBox.unreadCount(context)
                                                        smsLoaded = true
                                                        smsDenied = false
                                                    } else {
                                                        smsLauncher.launch(Manifest.permission.READ_SMS)
                                                    }
                                                    view = "sms"
                                                }
                                                "Aplikasi Bawaan Sistem" -> openSystemSettings(
                                                    context, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
                                                )
                                                "Ubah Cahaya" -> openSystemSettings(
                                                    context, Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri = true
                                                )
                                                "Volume / DND" -> openSystemSettings(
                                                    context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                                                )
                                                "Notifikasi Masuk" -> view = "notif"
                                                "Pemakaian Hari Ini" -> view = "usage"
                                                "Laporan Mingguan" -> view = "report"
                                                "Audit Izin & Ukuran" -> view = "audit"
                                                "Batas Pemakaian" -> {
                                                    limitEditing = null
                                                    view = "limits"
                                                }
                                                "Jam Tenang per App" -> {
                                                    quietEditing = null
                                                    view = "quiet"
                                                }
                                                "Jangan Ganggu Otomatis" -> {
                                                    dndSchedule = !dndSchedule
                                                    dndAuto = false
                                                    scope.launch { store.saveDndSchedule(dndSchedule) }
                                                }
                                                "Cadangan Otomatis" -> {
                                                    lastBackupAt = writeAutoBackup()
                                                    scope.launch { store.saveLastBackup(lastBackupAt) }
                                                    markChanged("Cadangan Otomatis")
                                                }
                                                "Akses Notifikasi" -> openSystemSettings(
                                                    context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                                                )
                                                "Usage Access" -> openSystemSettings(
                                                    context, Settings.ACTION_USAGE_ACCESS_SETTINGS
                                                )
                                                "Kalender (Fokus)" -> calendarLauncher.launch(
                                                    Manifest.permission.READ_CALENDAR
                                                )
                                                "Mikrofon (AI)" -> micLauncher.launch(
                                                    Manifest.permission.RECORD_AUDIO
                                                )
                                                "Baterai XOS" -> openSystemSettings(
                                                    context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                                                )
                                                "Cadangkan (JSON)" -> shareBackup()
                                                "Pulihkan dari JSON" -> {
                                                    restoreNote = ""
                                                    view = "restore"
                                                }
                                                "Panduan Izin" -> {
                                                    setupDone = false
                                                    view = "setup"
                                                }
                                                "Diagnostik" -> view = "diagnostics"
                                            }
                                            }
                                            }
                                        )
                                        // Opsi tampil tepat di bawah baris: satu ketuk langsung dipakai
                                        if (opts.isNotEmpty() && expandedSetting == r.first) {
                                            SettingOptionPanel(
                                                current = r.second,
                                                options = opts,
                                                onPick = { opt -> applyChoice(r.first, opt) }
                                            )
                                        }
                                    }
                                }
                                }
                            }
        }
    }
    }

    // Layar-layar system dipisah ke lambda komposit sendiri (batas 64 KB per method)
    val contentSystem: @Composable () -> Unit = {
        when (view) {
                            "hidden-pin" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        if (pinPurpose == "change") "PIN BARU (4 ANGKA)" else "MASUKKAN PIN",
                                        color = LpColors.Dim,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "●".repeat(pinInput.length) + "○".repeat((4 - pinInput.length).coerceAtLeast(0)),
                                        color = LpColors.White,
                                        fontSize = 24.sp,
                                        letterSpacing = 8.sp
                                    )
                                    if (pinError.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(pinError, color = LpColors.Gray, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    val pad = listOf(
                                        listOf("1", "2", "3"),
                                        listOf("4", "5", "6"),
                                        listOf("7", "8", "9"),
                                        listOf("⌫", "0", "OK")
                                    )
                                    pad.forEach { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            row.forEach { key ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .padding(vertical = 2.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF101010))
                                                        .border(1.dp, LpColors.Border, RoundedCornerShape(8.dp))
                                                        .clickable {
                                                            pinError = ""
                                                            when (key) {
                                                                "⌫" -> if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                                                                "OK" -> {
                                                                    if (pinInput.length == 4) {
                                                                        if (pinPurpose == "change") {
                                                                            hiddenPin = pinInput
                                                                            scope.launch { store.saveHiddenPin(pinInput) }
                                                                            pinInput = ""
                                                                            view = "settings-sub"
                                                                        } else if (pinInput == hiddenPin) {
                                                                            pinInput = ""
                                                                            view = "hidden-apps"
                                                                        } else {
                                                                            pinError = "PIN salah"
                                                                            pinInput = ""
                                                                        }
                                                                    }
                                                                }
                                                                else -> if (pinInput.length < 4) pinInput += key
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(key, color = LpColors.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "hidden-apps" -> {
                                val hiddenList = installedApps
                                    .filter { hiddenPackages.contains(it.packageName) }
                                    .map { decorateApp(it) }
                                if (hiddenList.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            "Belum ada aplikasi tersembunyi.\nTahan aplikasi di Semua untuk menyembunyikan.",
                                            color = LpColors.Dim,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    LazyColumn {
                                        itemsIndexed(hiddenList) { _, app ->
                                            ListRow(
                                                label = app.name,
                                                sub = "Tahan: opsi",
                                                fontSize = 17,
                                                onClick = { launchApp(context, app.packageName) },
                                                onLongClick = {
                                                    selectedAppForMenu = app
                                                    renameDraft = app.name
                                                    showRenameInput = false
                                                    showFolderPicker = false
                                                    view = "app-menu"
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            "shortcut-pick" -> {
                                val current = if (shortcutTarget == "left") bottomLeft else bottomRight
                                val isPick = { kind: String, value: String ->
                                    current != null && current.kind == kind && current.value == value
                                }
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        MonoSectionLabel(
                                            if (shortcutTarget == "left") "PINTASAN KIRI — PILIH SUMBER"
                                            else "PINTASAN KANAN — PILIH SUMBER"
                                        )
                                    }
                                    item { MonoSectionLabel("PROFIL TAMPILAN") }
                                    itemsIndexed(LookProfiles.defaultsOf().map { it.second } + customProfiles) { _, prof ->
                                        ToggleRow(
                                            label = prof.label,
                                            on = isPick("look", prof.id),
                                            onClick = { applyBottomShortcut(ShortcutDef("look", prof.id)) }
                                        )
                                    }
                                    item { MonoSectionLabel("AKSI") }
                                    itemsIndexed(Shortcuts.actions) { _, a ->
                                        ToggleRow(
                                            label = a.second,
                                            on = isPick("action", a.first),
                                            onClick = { applyBottomShortcut(ShortcutDef("action", a.first)) }
                                        )
                                    }
                                    item { MonoSectionLabel("BAWAAN LIGHTOS") }
                                    itemsIndexed(HomeLayout.builtInTokens) { _, tok ->
                                        ToggleRow(
                                            label = tok.second.name,
                                            on = isPick("builtin", tok.first),
                                            onClick = { applyBottomShortcut(ShortcutDef("builtin", tok.first)) }
                                        )
                                    }
                                    item { MonoSectionLabel("FOLDER") }
                                    itemsIndexed(foldersDef) { _, f ->
                                        ToggleRow(
                                            label = f.name,
                                            on = isPick("folder", f.id),
                                            onClick = { applyBottomShortcut(ShortcutDef("folder", f.id)) }
                                        )
                                    }
                                    item { MonoSectionLabel("APLIKASI TERPASANG") }
                                    itemsIndexed(installedApps) { _, app ->
                                        ToggleRow(
                                            label = customLabels[app.packageName] ?: app.name,
                                            on = isPick("app", app.packageName),
                                            onClick = { applyBottomShortcut(ShortcutDef("app", app.packageName)) }
                                        )
                                    }
                                    item { Spacer(Modifier.height(12.dp)) }
                                }
                            }
                            "distract-list" -> {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item { MonoSectionLabel("KETUK UNTUK GANTI: BEBAS → JEDA → BLOKIR") }
                                    itemsIndexed(installedApps) { _, app ->
                                        val level = when {
                                            blockedPackages.contains(app.packageName) -> 2
                                            distractPackages.contains(app.packageName) -> 1
                                            else -> 0
                                        }
                                        LevelRow(
                                            label = customLabels[app.packageName] ?: app.name,
                                            level = level,
                                            onClick = { setAppLevel(app.packageName, (level + 1) % 3) }
                                        )
                                    }
                                    item { Spacer(Modifier.height(12.dp)) }
                                }
                            }
                            "setup" -> {
                                val micOk = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val steps = listOf(
                                    Triple(
                                        "Jadikan Launcher Default",
                                        if (isDefaultLauncher(context)) "SUDAH" else "Ketuk",
                                        "launcher"
                                    ),
                                    Triple(
                                        "Aksesibilitas (kunci layar)",
                                        if (a11yOn) "AKTIF" else "Belum",
                                        "a11y"
                                    ),
                                    Triple("Admin Perangkat", if (adminOn) "AKTIF" else "Belum", "admin"),
                                    Triple("Akses Notifikasi", if (notifAccessOn) "AKTIF" else "Belum", "notif"),
                                    Triple(
                                        "Usage Access (screen time)",
                                        if (hasUsageAccess(context)) "AKTIF" else "Belum",
                                        "usage"
                                    ),
                                    Triple(
                                        "Kalender (Fokus Hari Ini)",
                                        if (calendarAccess) "AKTIF" else "Belum",
                                        "cal"
                                    ),
                                    Triple("Mikrofon (AI Voice)", if (micOk) "AKTIF" else "Belum", "mic"),
                                    Triple(
                                        "Baterai XOS (pengecualian)",
                                        if (isIgnoringBatteryOptimizations(context)) "AKTIF" else "Belum",
                                        "battery"
                                    )
                                )
                                val siap = steps.count { it.second != "Belum" }
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        "SIAPKAN LIGHTOS",
                                        color = LpColors.Dim,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "$siap/${steps.size} izin siap",
                                            color = if (siap == steps.size) LpColors.White else LpColors.Gray,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            "AUDIT LENGKAP",
                                            color = LpColors.Dim,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier
                                                .clickable { view = "audit" }
                                                .padding(4.dp)
                                        )
                                    }
                                    LazyColumn(modifier = Modifier.weight(1f)) {
                                        itemsIndexed(steps) { _, step ->
                                            ListRow(
                                                label = step.first,
                                                sub = step.second,
                                                fontSize = 14,
                                                onClick = {
                                                    when (step.third) {
                                                        "launcher" -> requestDefaultLauncher(context)
                                                        "a11y" -> LockHelper.openAccessibilitySettings(context)
                                                        "admin" -> if (adminOn) {
                                                            LockHelper.removeDeviceAdmin(context)
                                                        } else {
                                                            LockHelper.requestDeviceAdmin(context)
                                                        }
                                                        "notif" -> openSystemSettings(
                                                            context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                                                        )
                                                        "usage" -> openSystemSettings(
                                                            context, Settings.ACTION_USAGE_ACCESS_SETTINGS
                                                        )
                                                        "cal" -> calendarLauncher.launch(
                                                            Manifest.permission.READ_CALENDAR
                                                        )
                                                        "mic" -> micLauncher.launch(
                                                            Manifest.permission.RECORD_AUDIO
                                                        )
                                                        "battery" -> openSystemSettings(
                                                            context,
                                                            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MonoButton("SELESAI", filled = true) {
                                            setupDone = true
                                            scope.launch { store.saveSetupDone(true) }
                                            goHome()
                                        }
                                        MonoButton("Nanti", filled = false) { goHome() }
                                    }
                                }
                            }
                            "diagnostics" -> {
                                val micOk = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val rows = listOf(
                                    "Launcher Default" to if (isDefaultLauncher(context)) "OK" else "Belum",
                                    "Skala Font" to "${context.resources.configuration.fontScale}",
                                    "Tampilan" to "knob ${if (knobCenter) "tengah" else "bawah"} · ${clockSizeSp}sp · jeda baris ${rowPadDp}dp",
                                    "Folder" to "${foldersDef.size}: " + foldersDef.joinToString(", ") {
                                        it.name.ifBlank { "∅" }
                                    }.take(60),
                                    "Aksesibilitas" to if (a11yOn) "AKTIF" else "Belum",
                                    "Service A11y Hidup" to if (LockHelper.isAccessibilityEnabled(context)) "Terdaftar" else "Mati",
                                    "Admin Perangkat" to if (adminOn) "AKTIF" else "Belum",
                                    "Notifikasi" to if (notifAccessOn) "AKTIF" else "Belum",
                                    "Notif Masuk" to "${NotifBus.counts.values.sum()} aktif",
                                    "Usage Access" to if (hasUsageAccess(context)) "AKTIF" else "Belum",
                                    "Screen Time" to screenTimeText.ifEmpty { "—" },
                                    "Kalender" to if (calendarAccess) "AKTIF" else "Belum",
                                    "Agenda" to focusLine.ifEmpty { "—" },
                                    "Mikrofon" to if (micOk) "AKTIF" else "Belum",
                                    "Speech Engine" to if (SpeechRecognizer.isRecognitionAvailable(context)) "Ada" else "Tidak ada",
                                    "Keyboard LightOS" to if (isKeyboardEnabled(context)) "AKTIF" else "Belum",
                                    "Baterai XOS" to if (isIgnoringBatteryOptimizations(context)) "Dikecualikan" else "Belum",
                                    "Baterai" to "$batteryPct%",
                                    "Pengingat" to if (reminderAt > System.currentTimeMillis()) {
                                        val sisa = ((reminderAt - System.currentTimeMillis()) / 60_000L) + 1
                                        "$sisa mnt"
                                    } else "Mati",
                                    "Cadangan" to lastBackupText(),
                                    "Satu Tangan" to if (oneHand) "Aktif" else "Mati",
                                    "Ukuran APK" to apkSizeText(context),
                                    "Minggu Ini" to run {
                                        val (total, rata) = weeklyUsage(context)
                                        if (total <= 0L) "—" else "${total / 60}j ${total % 60}m · rata ${rata}m/hari"
                                    },
                                    "Terpakai Hari Ini" to run {
                                        val top = topAppsToday(context, 3)
                                        if (top.isEmpty()) "—"
                                        else top.joinToString(" · ") { (pkg, menit) ->
                                            val nama = installedApps.firstOrNull { it.packageName == pkg }?.name
                                                ?: pkg.substringAfterLast('.')
                                            "$nama ${menit}m"
                                        }
                                    }
                                )
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        MonoSectionLabel("DIAGNOSTIK SISTEM")
                                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                            MonoButton("Bagikan Diagnostik", filled = true) {
                                                shareDiagnostics(
                                                    rows.joinToString("\n") { "${it.first}: ${it.second}" }
                                                )
                                            }
                                        }
                                    }
                                    itemsIndexed(rows) { _, r ->
                                        ListRow(label = r.first, sub = r.second, fontSize = 13, onClick = {})
                                    }
                                }
                            }
                            "restore" -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        "TEMPEL TEKS JSON CADANGAN",
                                        color = LpColors.Dim,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    BasicTextField(
                                        value = restoreDraft,
                                        onValueChange = {
                                            restoreDraft = it
                                            restoreNote = ""
                                        },
                                        textStyle = TextStyle(
                                            color = LpColors.Gray,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        cursorBrush = SolidColor(LpColors.White),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .background(Color(0xFF080808), RoundedCornerShape(6.dp))
                                            .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                                            .padding(8.dp),
                                        decorationBox = { inner ->
                                            if (restoreDraft.isEmpty()) {
                                                Text(
                                                    text = "Tempel JSON cadangan di sini",
                                                    color = LpColors.Dim,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MonoButton("Pulihkan", filled = true) {
                                            restoreNote = applyBackup(restoreDraft)
                                        }
                                        MonoButton("Pilih File", filled = false) {
                                            restoreFileLauncher.launch(arrayOf("*/*"))
                                        }
                                    }
                                    if (restoreNote.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            restoreNote,
                                            color = LpColors.White,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LpColors.Black)
    ) {
        // 1. TOP SPEAKER GRILL (no text labels; double-tap = Home, long-press = Torch)
        TopSpeakerGrill(
            height = grillHeight,
            showBars = showBars,
            notifActive = !focusActive && NotifBus.counts.isNotEmpty(),
            batteryPct = batteryPct,
            dayProgress = dayProgress,
            onDoubleTap = { goHome() },
            onLongPress = {
                torchOn = !torchOn
                toggleTorch(context, torchOn)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        )

        // 2. MIDDLE ACTIVE ZONE + LEFT/RIGHT KNOB STRIP
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(LpColors.Black)
        ) {
            if (knobOnLeft) {
                KnobStrip(
                    centerWheel = if (oneHand) false else knobCenter,
                    knobMode = knobMode,
                    knobOffset = knobOffset,
                    nightMode = nightMode,
                    onToggleNight = { nightMode = !nightMode },
                    onSelectMode = { knobMode = it },
                    onOpenSettings = { view = if (view == "settings") "home" else "settings" },
                    onSettingsLongPress = { openLayoutEditor() },
                    onScrollDelta = ::handleKnobDelta,
                    onTap = ::handleKnobTap
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .alpha(contentAlpha)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    // Area atas hanya untuk dibaca (tanpa gestur) — gestur dipindah ke bawah
                    if (!oneHand) Box(modifier = Modifier.fillMaxWidth()) {
                        Column {
                    // Status row: Clock vertically centered against Date + Battery/Screen Time
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = clockText,
                            color = LpColors.White,
                            fontSize = clockSizeSp.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-(clockSizeSp * 0.042f)).sp
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = dateText,
                                color = LpColors.Gray,
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (screenTimeText.isEmpty()) "$batteryPct% · —" else "$batteryPct% · $screenTimeText",
                                color = LpColors.Dim,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // 1-line Fokus Hari Ini (dari Kalender)
                    Text(
                        text = when {
                            !calendarAccess -> "Kalender belum diizinkan"
                            focusLine.isEmpty() -> "Tidak ada agenda hari ini"
                            else -> focusLine
                        },
                        color = LpColors.Dim,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = if (focusActive) 6.dp else 10.dp)
                    )

                    // Ringkasan notifikasi: satu baris, ketuk untuk membuka layar Notifikasi
                    if (NotifBus.rows.isNotEmpty()) {
                        val firstPkg = NotifBus.rows.first().pkg
                        val firstName = customLabels[firstPkg]
                            ?: installedApps.firstOrNull { it.packageName == firstPkg }?.name
                            ?: firstPkg.substringAfterLast('.')
                        Text(
                            text = "${NotifBus.rows.size} notifikasi · $firstName",
                            color = LpColors.Gray,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(bottom = 10.dp)
                                .clickable { view = "notif" }
                        )
                    }

                    if (focusActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    focusRemainingMin > 0 -> "● FOKUS $focusRemainingMin mnt"
                                    else -> "● FOKUS MALAM"
                                },
                                color = LpColors.White,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "AKHIRI",
                                color = LpColors.Dim,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier
                                    .clickable { stopFocus() }
                                    .padding(start = 10.dp)
                            )
                        }
                    }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF141414))
                    )
                    Spacer(Modifier.height(10.dp))

                    // Main view area
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (view) {
                            "home", "folder", "folder-pick", "all", "app-menu", "pause",
                            "notes", "note-edit", "calc", "timer", "blocked" -> contentSimple()
                            "layout", "folder-edit", "folder-add" -> contentEditor()
                            "settings", "settings-sub" -> contentSettings()
                            else -> contentSystem()
                        }
                    }

                    // Mode satu tangan: jam + tanggal dipindah ke bawah, dekat jempol
                    if (oneHand) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = clockText,
                                color = LpColors.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Light,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = (-0.5).sp
                            )
                            Text(
                                text = dateText.uppercase(Locale("id", "ID")),
                                color = LpColors.Dim,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }

                    // Bottom thumb navigation bar inside active zone
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF141414))
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (view) {
                                "home" -> bottomLabel("left")
                                "layout" -> "+ FOLDER"
                                "folder-edit" -> "← TATA LETAK"
                                "ai-model" -> "← AI"
                                "note-edit" -> "← CATATAN"
                                "folder-pick" -> "← FOLDER"
                                "settings-sub" -> "← PENGATURAN"
                                "folder-add", "app-menu" -> "← KEMBALI"
                                else -> "← BERANDA"
                            },
                            color = LpColors.Gray,
                            fontSize = if (oneHand) 13.sp else 11.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.clickable {
                                when (view) {
                                    "home" -> runShortcut(bottomLeft)
                                    "layout" -> addFolder()
                                    "folder-edit", "folder-pick" -> navigateBack()
                                    "note-edit" -> {
                                        noteEditingId = 0L
                                        view = "notes"
                                    }
                                    "settings-sub", "folder-add", "app-menu" -> navigateBack()
                                    else -> goHome()
                                }
                            }
                        )
                        // Tengah: di dalam folder tombol URUTKAN, di layar lain zona gestur
                        if (view == "folder") {
                            Text(
                                text = if (reorderMode) "SELESAI" else "URUTKAN",
                                color = LpColors.Gray,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (reorderMode) {
                                            reorderMode = false
                                        } else {
                                            if (folderSort != "self") {
                                                folderSort = "self"
                                                scope.launch { store.saveFolderSort("self") }
                                            }
                                            reorderMode = true
                                        }
                                    }
                                    .padding(vertical = 10.dp)
                            )
                        } else {
                        // Zona gestur bawah: geser ke atas = Semua Aplikasi, ketuk 2× = kunci
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .pointerInput(gestureDoubleTapLock, view) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (gestureDoubleTapLock && view == "home") {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                lockDevice()
                                            }
                                        }
                                    )
                                }
                                .pointerInput(gestureSwipeAll, gesturePanel, view) {
                                    val threshold = 26.dp.toPx()
                                    var dragY = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { dragY = 0f },
                                        onVerticalDrag = { _, amount ->
                                            dragY += amount
                                            if (gestureSwipeAll && view == "home" && dragY < -threshold) {
                                                dragY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                openAllApps()
                                            } else if (gesturePanel && view == "home" && dragY > threshold) {
                                                dragY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                sheetFraction = 0.58f
                                                sheetOpen = true
                                            }
                                        }
                                    )
                                }
                        )
                        }
                        Text(
                            text = when (view) {
                                "home" -> bottomLabel("right")
                                "layout" -> "SELESAI"
                                "folder-edit" -> "PILIH APP"
                                "folder-pick" -> "SELESAI"
                                "notes" -> "BARU"
                                "note-edit" -> "SELESAI"
                                "folder" -> if (reorderMode) "SELESAI" else "+ TAMBAH"
                                "all" -> if (allReorder) "SELESAI" else "URUTKAN"
                                "folder-add" -> "SELESAI"
                                "calc" -> "HAPUS"
                                "timer" -> "RESET"
                                else -> ""
                            },
                            color = LpColors.Gray,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.clickable {
                                when (view) {
                                    "home" -> runShortcut(bottomRight)
                                    "layout" -> goHome()
                                    "folder-edit" -> view = "folder-pick"
                                    "folder-pick" -> view = "folder-edit"
                                    "folder" -> {
                                        if (reorderMode) reorderMode = false else view = "folder-add"
                                    }
                                    "notes" -> newNote()
                                    "note-edit" -> {
                                        noteEditingId = 0L
                                        view = "notes"
                                    }
                                    "all" -> {
                                        allReorder = !allReorder
                                        searchQuery = ""
                                    }
                                    "folder-add" -> view = "folder"
                                    "calc" -> calcVal = "0"
                                    "timer" -> {
                                        timerStop()
                                        timerPreset(300)
                                    }
                                }
                            }
                        )
                    }
                }

                // Edge swipe-back zone on the opposite side of the knob (no conflict with knob scroll)
                Box(
                    modifier = Modifier
                        .align(if (knobOnLeft) Alignment.CenterEnd else Alignment.CenterStart)
                        .width(22.dp)
                        .fillMaxHeight()
                        .pointerInput(knobOnLeft, view) {
                            var dragSum = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragSum = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragSum += dragAmount
                                    val triggered = if (knobOnLeft) dragSum < -55f else dragSum > 55f
                                    if (triggered && view != "home") {
                                        dragSum = 0f
                                        navigateBack()
                                    }
                                }
                            )
                        }
                )

                // Vertical HUD bar: selalu menempel di sisi roda knob, ikut naik/turun
                if (hudVisible) {
                    BoxWithConstraints(modifier = Modifier.matchParentSize()) {
                        // Rumus sama dengan KnobStrip: tengah (default) atau menempel bawah
                        val hudTop = if (knobCenter) {
                            ((maxHeight - 170.dp) / 2).coerceAtLeast(30.dp)
                        } else {
                            (maxHeight - 170.dp - 128.dp).coerceAtLeast(30.dp)
                        }
                        VerticalKnobHud(
                            label = hudLabel,
                            percent = hudPercent,
                            style = hudStyle,
                            alignStart = knobOnLeft,
                            modifier = Modifier
                                .align(if (knobOnLeft) Alignment.TopStart else Alignment.TopEnd)
                                .padding(top = hudTop, start = 6.dp, end = 6.dp)
                        )
                    }
                }

                // Alarm berbunyi: menutup layar dengan dua pilihan
                if (alarmRinging) {
                    AlarmRingingOverlay(
                        label = if (alarmHour < 0) "ALARM" else String.format(
                            Locale.US, "%02d:%02d", alarmHour, alarmMinute
                        ),
                        snoozeMinutes = snoozeMinutes,
                        onSnooze = { menit ->
                            alarmRinging = false
                            snoozeUntil = System.currentTimeMillis() + menit * 60_000L
                            hudLabel = "TUNDA ${menit}m"
                            hudPercent = 0.5f
                            hudTrigger++
                        },
                        onStop = {
                            alarmRinging = false
                            snoozeUntil = 0L
                            hudTrigger++
                        }
                    )
                }

                // Panel setengah layar: beranda tetap hidup di atas, panel bisa digeser naik/turun
                if (sheetOpen) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { sheetOpen = false }
                    )
                    QuickLookSheet(
                        sheetFraction = sheetFraction,
                        onFractionChange = { sheetFraction = it },
                        onClose = { sheetOpen = false },
                        profileText = profileLabel(appearanceProfile),
                        profileOptions = listOf("Siang", "Malam", "Fokus") + customProfiles.map { it.label },
                        clockText = "${clockSizeSp}sp",
                        rowPadText = "${rowPadDp}dp",
                        knobText = if (knobCenter) "Tengah" else "Bawah",
                        foldersText = if (foldersBottom) "Bawah" else "Atas",
                        undoVisible = undoSnapshot != null,
                        onUndo = { undoLastChange() },
                        onPick = { title, opt -> pickQuick(title, opt) },
                        onOpenSettings = {
                            sheetOpen = false
                            settingsQuery = ""
                            view = "settings"
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }
            }

            if (!knobOnLeft) {
                KnobStrip(
                    centerWheel = if (oneHand) false else knobCenter,
                    knobMode = knobMode,
                    knobOffset = knobOffset,
                    nightMode = nightMode,
                    onToggleNight = { nightMode = !nightMode },
                    onSelectMode = { knobMode = it },
                    onOpenSettings = { view = if (view == "settings") "home" else "settings" },
                    onSettingsLongPress = { openLayoutEditor() },
                    onScrollDelta = ::handleKnobDelta,
                    onTap = ::handleKnobTap
                )
            }
        }

        // 3. BOTTOM AI VOICE & COMPACT CONVERSATION LOG (no "Light AI:" label, no chips)
        AiVoiceDock(
            messages = chatMessages,
            busy = aiThinking,
            onStop = { localAi?.stop() },
            compact = compactDock,
            listening = listening,
            showTextInput = showTextInput,
            input = aiInput,
            onInputChange = { aiInput = it },
            onToggleInput = { showTextInput = !showTextInput },
            onSend = {
                runAiCommand(aiInput)
                aiInput = ""
            },
            onStartListen = {
                if (!voiceAi) {
                    chatMessages.add(ChatMsg(false, "Perintah suara dimatikan di Pengaturan."))
                } else if (
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    voice.start()
                } else {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onStopListen = { voice.stop() },
            modifier = Modifier.alpha(contentAlpha)
        )
    }
}

@Composable
private fun TopSpeakerGrill(
    height: Dp,
    showBars: Boolean,
    notifActive: Boolean,
    batteryPct: Int,
    dayProgress: Float,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(LpColors.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(top = 18.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(3.dp)
                .background(Color(0xFF222224), RoundedCornerShape(99.dp))
        )
        if (showBars) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth(0.94f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(2.5.dp).background(LpColors.TrackBg, RoundedCornerShape(99.dp))
                ) {
                    Box(
                        Modifier.fillMaxWidth((batteryPct / 100f).coerceIn(0f, 1f)).fillMaxHeight()
                            .background(Color(0xFF6C6C70))
                    )
                }
                Box(
                    Modifier.fillMaxWidth().height(2.5.dp).background(LpColors.TrackBg, RoundedCornerShape(99.dp))
                ) {
                    Box(
                        Modifier.fillMaxWidth(dayProgress).fillMaxHeight()
                            .background(Color(0xFF48484C))
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Canvas(modifier = Modifier.fillMaxWidth(0.94f).weight(1f)) {
            val step = 9.dp.toPx()
            val radius = 1.25.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(LpColors.GrillDot, radius, Offset(x, y))
                    x += step
                }
                y += step
            }
            // Satu titik grill menyala halus saat ada notifikasi
            if (notifActive) {
                drawCircle(
                    color = LpColors.White.copy(alpha = 0.9f),
                    radius = radius * 1.7f,
                    center = Offset(size.width / 2f, size.height * 0.72f)
                )
            }
        }
    }
}

@Composable
private fun KnobStrip(
    centerWheel: Boolean,
    knobMode: KnobMode,
    knobOffset: Float,
    nightMode: Boolean,
    onToggleNight: () -> Unit,
    onSelectMode: (KnobMode) -> Unit,
    onOpenSettings: () -> Unit,
    onSettingsLongPress: () -> Unit,
    onScrollDelta: (Float) -> Unit,
    onTap: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .width(30.dp)
            .fillMaxHeight()
            .background(Color(0xFF050505))
    ) {
        val wheelHeight = 170.dp
        // Tengah vertikal (default) atau menempel bawah, ikon mode selalu mengikuti di bawahnya
        val wheelTop = if (centerWheel) {
            ((maxHeight - wheelHeight) / 2).coerceAtLeast(30.dp)
        } else {
            (maxHeight - wheelHeight - 128.dp).coerceAtLeast(30.dp)
        }
        val trackHeight = (wheelTop - 44.dp).coerceAtLeast(0.dp)

        // Ikon bulan di ujung atas
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            KnobIconButton(active = nightMode, onClick = onToggleNight) {
                MonoGlyph("moon", 12.dp)
            }
        }
        // Garis track tipis dari ikon bulan sampai atas roda
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 40.dp)
                .width(1.dp)
                .height(trackHeight)
                .background(Color(0xFF222226))
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = wheelTop),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // Knurled wheel (drag = scroll, tap = action)
        var totalDrag by remember { mutableFloatStateOf(0f) }
        var accum by remember { mutableFloatStateOf(0f) }
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(170.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, Color(0xFF2C2C2E), RoundedCornerShape(6.dp))
                .pointerInput(knobMode) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            totalDrag = 0f
                            accum = 0f
                        },
                        onVerticalDrag = { _, dragAmount ->
                            totalDrag += abs(dragAmount)
                            accum += dragAmount
                            if (abs(accum) >= 22f) {
                                onScrollDelta(accum)
                                accum = 0f
                            }
                        }
                    )
                }
                .pointerInput(knobMode) {
                    detectTapGestures(onTap = { onTap() })
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pitch = 6.dp.toPx()
                val shift = ((knobOffset % pitch) + pitch) % pitch
                var y = shift
                while (y < size.height) {
                    drawLine(
                        color = Color(0xFF3A3A3C),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.dp.toPx()
                    )
                    y += pitch
                }
                drawLine(
                    color = LpColors.White.copy(alpha = 0.75f),
                    start = Offset(0f, size.height / 2),
                    end = Offset(size.width, size.height / 2),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // 3 Mode Icons: Nav · Vol · Cahaya
        KnobIconButton(active = knobMode == KnobMode.NAV, onClick = { onSelectMode(KnobMode.NAV) }) {
            MonoGlyph("nav", 12.dp)
        }
        Spacer(Modifier.height(4.dp))
        KnobIconButton(active = knobMode == KnobMode.VOLUME, onClick = { onSelectMode(KnobMode.VOLUME) }) {
            MonoGlyph("volume", 12.dp)
        }
        Spacer(Modifier.height(4.dp))
        KnobIconButton(active = knobMode == KnobMode.BRIGHTNESS, onClick = { onSelectMode(KnobMode.BRIGHTNESS) }) {
            MonoGlyph("sun", 12.dp)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(16.dp).height(1.dp).background(Color(0xFF1E1E20)))
        Spacer(Modifier.height(4.dp))
        // Settings Icon below mode icons (tahan = Mode Tata Letak)
        KnobIconButton(active = false, onClick = onOpenSettings, onLongClick = onSettingsLongPress) {
            MonoGlyph("gear", 12.dp)
        }
        Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Ikon garis kecil untuk knob dan bilah AI. Digambar sendiri dengan Canvas supaya
 * tetap monokrom, tajam di semua kerapatan layar, dan tidak menambah ukuran APK.
 */
@Composable
private fun MonoGlyph(kind: String, glyphSize: Dp, tint: Color = Color.Unspecified) {
    val inherited = androidx.compose.material3.LocalContentColor.current
    val color = if (tint == Color.Unspecified) inherited else tint
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = this.size.minDimension
        val stroke = (s * 0.095f).coerceAtLeast(0.8.dp.toPx())
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(x1, y1), Offset(x2, y2), stroke, StrokeCap.Round)
        }
        when (kind) {
            "nav" -> {
                val left = s * 0.10f
                val right = s * 0.90f
                for (i in 0..2) {
                    val y = s * (0.28f + i * 0.22f)
                    line(left, y, right, y)
                }
            }
            "volume" -> {
                // badan pengeras suara
                val path = Path().apply {
                    moveTo(s * 0.12f, s * 0.38f)
                    lineTo(s * 0.30f, s * 0.38f)
                    lineTo(s * 0.52f, s * 0.16f)
                    lineTo(s * 0.52f, s * 0.84f)
                    lineTo(s * 0.30f, s * 0.62f)
                    lineTo(s * 0.12f, s * 0.62f)
                    close()
                }
                drawPath(path, color, style = Stroke(width = stroke * 0.9f))
                // gelombang suara
                drawArc(
                    color = color,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(s * 0.30f, s * 0.28f),
                    size = Size(s * 0.55f, s * 0.44f),
                    style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round)
                )
            }
            "sun" -> {
                drawCircle(color, radius = s * 0.17f, center = c, style = Stroke(width = stroke))
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val dx = Math.cos(angle).toFloat()
                    val dy = Math.sin(angle).toFloat()
                    line(
                        c.x + dx * s * 0.30f, c.y + dy * s * 0.30f,
                        c.x + dx * s * 0.44f, c.y + dy * s * 0.44f
                    )
                }
            }
            "moon" -> {
                val path = Path().apply {
                    // bulan sabit: busur luar lalu busur dalam
                    moveTo(s * 0.66f, s * 0.12f)
                    cubicTo(s * 0.28f, s * 0.20f, s * 0.20f, s * 0.72f, s * 0.58f, s * 0.88f)
                    cubicTo(s * 0.34f, s * 0.62f, s * 0.38f, s * 0.36f, s * 0.66f, s * 0.12f)
                    close()
                }
                drawPath(path, color)
            }
            "gear" -> {
                drawCircle(color, radius = s * 0.22f, center = c, style = Stroke(width = stroke))
                for (i in 0 until 6) {
                    val angle = Math.toRadians((i * 60).toDouble())
                    val dx = Math.cos(angle).toFloat()
                    val dy = Math.sin(angle).toFloat()
                    line(
                        c.x + dx * s * 0.28f, c.y + dy * s * 0.28f,
                        c.x + dx * s * 0.44f, c.y + dy * s * 0.44f
                    )
                }
            }
            "keyboard" -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(s * 0.04f, s * 0.24f),
                    size = Size(s * 0.92f, s * 0.52f),
                    cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
                    style = Stroke(width = stroke)
                )
                for (i in 0 until 3) {
                    val x = s * (0.24f + i * 0.26f)
                    line(x, s * 0.44f, x + s * 0.04f, s * 0.44f)
                }
                line(s * 0.34f, s * 0.62f, s * 0.66f, s * 0.62f)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KnobIconButton(
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (active) LpColors.SurfaceAlt else Color.Transparent)
            .border(1.dp, if (active) Color(0xFF3A3A3D) else Color.Transparent, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (if (active) LpColors.White else LpColors.Dim)
        ) {
            content()
        }
    }
}

@Composable
private fun VerticalKnobHud(
    label: String,
    percent: Float,
    style: String,
    alignStart: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.height(170.dp).width(26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .width(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Color(0xFF1D1D20))
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(percent.coerceIn(0f, 1f))
                    .alpha(if (style == "muted") 0.25f else 1f)
                    .background(LpColors.White)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = LpColors.Gray,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun AiVoiceDock(
    messages: List<ChatMsg>,
    busy: Boolean = false,
    onStop: () -> Unit = {},
    compact: Boolean = false,
    listening: Boolean,
    showTextInput: Boolean,
    input: String,
    onInputChange: (String) -> Unit,
    onToggleInput: () -> Unit,
    onSend: () -> Unit,
    onStartListen: () -> Unit,
    onStopListen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val wave by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse),
        label = "waveHeight"
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF050505))
            .border(1.dp, Color(0xFF161618))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!compact) LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp, max = 56.dp)) {
            itemsIndexed(messages.takeLast(4)) { _, msg ->
                Text(
                    text = msg.text,
                    color = if (msg.isUser) LpColors.Dim else LpColors.Gray,
                    fontSize = 11.sp,
                    textAlign = if (msg.isUser) TextAlign.End else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(12.dp).alpha(if (listening) 1f else 0.2f),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(7) { idx ->
                val factor = if (listening) ((wave + idx * 0.13f) % 1f).coerceIn(0.25f, 1f) else 0.3f
                Box(
                    Modifier.width(2.dp).height((12f * factor).dp).background(LpColors.White, RoundedCornerShape(99.dp))
                )
            }
        }
        if (showTextInput) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    textStyle = TextStyle(color = LpColors.White, fontSize = 13.sp),
                    cursorBrush = SolidColor(LpColors.White),
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF0D0D0F), RoundedCornerShape(8.dp))
                        .border(1.dp, LpColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("Tulis perintah...", color = LpColors.Dim, fontSize = 13.sp)
                        inner()
                    }
                )
                if (busy) {
                    MonoButton("Stop", filled = true) { onStop() }
                } else {
                    MonoButton("Kirim", filled = true) { onSend() }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(if (listening) LpColors.White else LpColors.SurfaceAlt)
                    .border(1.dp, if (listening) LpColors.White else LpColors.Border, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            onStartListen()
                            tryAwaitRelease()
                            onStopListen()
                        })
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (listening) "MENDENGARKAN..." else "● TAHAN UNTUK BICARA",
                    color = if (listening) LpColors.Black else LpColors.White,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0D0D0F))
                    .border(1.dp, if (showTextInput) LpColors.Gray else LpColors.Border, CircleShape)
                    .clickable { onToggleInput() },
                contentAlignment = Alignment.Center
            ) {
                MonoGlyph("keyboard", 20.dp, tint = LpColors.Gray)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListRow(
    label: String,
    sub: String,
    hasDot: Boolean = false,
    selected: Boolean = false,
    fontSize: Int = 20,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF171717) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = LpColors.White, fontSize = fontSize.sp, letterSpacing = (-0.5).sp)
            if (hasDot) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(5.dp).background(LpColors.White.copy(alpha = 0.85f), CircleShape))
            }
        }
        if (sub.isNotEmpty()) {
            Text(sub, color = LpColors.Dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

private fun jsonToSet(arr: JSONArray?): Set<String> {
    if (arr == null) return emptySet()
    val out = mutableSetOf<String>()
    for (i in 0 until arr.length()) {
        val value = arr.optString(i)
        if (value.isNotEmpty()) out.add(value)
    }
    return out
}

private fun jsonToStringMap(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        out[key] = obj.optString(key)
    }
    return out
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    name: String,
    count: Int,
    hasDot: Boolean,
    selected: Boolean,
    verticalPad: Dp = 13.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF171717) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = verticalPad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            color = Color(0xFFFFFFFF),
            fontSize = 19.sp,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = true)
        )
        if (hasDot) {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(5.dp)
                    .background(Color.White, CircleShape)
            )
        }
        Text(
            text = count.toString(),
            color = Color(0xFF6E6E6C),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

@Composable
private fun MonoMini(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 26.dp, height = 24.dp)
            .clip(RoundedCornerShape(5.dp))
            .border(1.dp, Color(0xFF2A2A2D), RoundedCornerShape(5.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = LpColors.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun MonoSectionLabel(text: String) {
    Text(
        text = text,
        color = LpColors.Dim,
        fontSize = 9.sp,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
    )
}

@Composable
private fun LevelRow(label: String, level: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = when (level) {
                2 -> LpColors.Dim
                1 -> LpColors.White
                else -> LpColors.Gray
            },
            fontSize = 14.sp
        )
        Text(
            text = when (level) {
                2 -> "BLOKIR"
                1 -> "JEDA"
                else -> "BEBAS"
            },
            color = if (level == 0) LpColors.Dim else LpColors.White,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (on) LpColors.White else LpColors.Gray, fontSize = 14.sp)
        Text(
            text = if (on) "✓" else "·",
            color = if (on) LpColors.White else LpColors.Dim,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun MonoButton(
    label: String,
    filled: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(6.dp))
            .background(if (filled) LpColors.White else Color.Transparent)
            .border(1.dp, if (filled) LpColors.White else Color(0xFF3A3A3C), RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (filled) LpColors.Black else LpColors.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// System helpers
private fun readBatteryPct(context: Context): Int {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

private fun loadInstalledApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .sortedBy { it.name.lowercase(Locale("id", "ID")) }
}

/** Getar berbeda: alarm (pola panjang) vs pengingat (satu ketuk pendek). */
private fun vibratePattern(context: Context, alarm: Boolean) {
    runCatching {
        val vib = if (android.os.Build.VERSION.SDK_INT >= 31) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                as android.os.VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
        }
        val pattern = if (alarm) longArrayOf(0, 140, 90, 140, 90, 380) else longArrayOf(0, 45)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            vib.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, -1)
        }
    }
}

/** Notifikasi pengingat sederhana; diabaikan bila izin notifikasi belum ada. */
private fun postReminderNotification(context: Context, text: String) {
    runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                android.app.NotificationChannel(
                    "lightos_reminder",
                    "Pengingat LightOS",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val notif = androidx.core.app.NotificationCompat.Builder(context, "lightos_reminder")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Pengingat")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        androidx.core.app.NotificationManagerCompat.from(context).notify(4711, notif)
    }
}

private fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

private fun uninstallApp(context: Context, packageName: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun openAppInfo(context: Context, packageName: String) {
    runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun openSystemSettings(context: Context, action: String, packageUri: Boolean = false) {
    runCatching {
        val intent = Intent(action).apply {
            if (packageUri) data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

private fun toggleTorch(context: Context, on: Boolean) {
    runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull() ?: return
        cm.setTorchMode(id, on)
    }
}

private fun setDeviceVolume(context: Context, pct: Int) {
    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_RING)
        am.setStreamVolume(AudioManager.STREAM_RING, (max * pct / 100).coerceIn(0, max), 0)
    }
}

private fun setDeviceRinger(context: Context, state: RingerState) {
    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = when (state) {
            RingerState.AKTIF -> AudioManager.RINGER_MODE_NORMAL
            RingerState.GETAR -> AudioManager.RINGER_MODE_VIBRATE
            RingerState.HENING -> AudioManager.RINGER_MODE_SILENT
        }
    }
}

private fun setDeviceBrightness(context: Context, pct: Int, auto: Boolean) {
    if (!Settings.System.canWrite(context)) return
    runCatching {
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        if (!auto) {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                (pct * 255 / 100).coerceIn(10, 255)
            )
        }
    }
}

private fun evalSimple(raw: String): String = runCatching {
    val clean = raw.replace("÷", "/").replace("×", "*").replace("−", "-").replace(" ", "")
    val value = ExpressionParser(clean).parse()
    if (value.isNaN() || value.isInfinite()) "Error"
    else if (value == Math.floor(value) && Math.abs(value) < 1e15) value.toLong().toString()
    else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
}.getOrDefault("Error")

/** Parser ekspresi sederhana: + − × ÷, kurung, dan tanda minus di depan. */
private class ExpressionParser(private val input: String) {
    private var pos = 0

    fun parse(): Double {
        val value = parseSum()
        if (pos < input.length) throw IllegalArgumentException("sisa: ${input.substring(pos)}")
        return value
    }

    private fun parseSum(): Double {
        var value = parseProduct()
        while (pos < input.length) {
            when (input[pos]) {
                '+' -> { pos++; value += parseProduct() }
                '-' -> { pos++; value -= parseProduct() }
                else -> return value
            }
        }
        return value
    }

    private fun parseProduct(): Double {
        var value = parseFactor()
        while (pos < input.length) {
            when (input[pos]) {
                '*' -> { pos++; value *= parseFactor() }
                '/' -> {
                    pos++
                    val divisor = parseFactor()
                    if (divisor == 0.0) throw ArithmeticException("bagi nol")
                    value /= divisor
                }
                else -> return value
            }
        }
        return value
    }

    private fun parseFactor(): Double {
        if (pos < input.length && (input[pos] == '-' || input[pos] == '+')) {
            val sign = input[pos]
            pos++
            val value = parseFactor()
            return if (sign == '-') -value else value
        }
        if (pos < input.length && input[pos] == '(') {
            pos++
            val value = parseSum()
            if (pos < input.length && input[pos] == ')') pos++
            return value
        }
        val startPos = pos
        while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
        if (startPos == pos) throw IllegalArgumentException("angka diharapkan")
        return input.substring(startPos, pos).toDouble()
    }
}

/* ---------------------------------------------------------------------------
 * PRATINJAU LANGSUNG — miniatur beranda yang berubah saat pengaturan diubah.
 * Skala ±30% dari layar asli; hanya bentuk, bukan teks, agar tetap tajam di OLED.
 * ------------------------------------------------------------------------- */
@Composable
private fun LivePreviewPanel(
    clockSizeSp: Int,
    foldersBottom: Boolean,
    rowPadDp: Int,
    folderRows: Int,
    knobCenter: Boolean,
    knobOnLeft: Boolean,
    compactDock: Boolean,
    showBars: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF070708))
            .border(1.dp, Color(0xFF1B1B1D), RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PRATINJAU",
                color = LpColors.Dim,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.7.sp
            )
            Text(
                text = "LANGSUNG",
                color = LpColors.Dim,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.7.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth().height(if (compact) 82.dp else 102.dp)) {
            if (knobOnLeft) MiniKnobRail(knobCenter = knobCenter)
            MiniHomeCanvas(
                clockSizeSp = clockSizeSp,
                foldersBottom = foldersBottom,
                rowPadDp = rowPadDp,
                folderRows = folderRows,
                compactDock = compactDock,
                showBars = showBars,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            if (!knobOnLeft) MiniKnobRail(knobCenter = knobCenter)
        }
    }
}

@Composable
private fun MiniKnobRail(knobCenter: Boolean) {
    BoxWithConstraints(
        modifier = Modifier
            .width(14.dp)
            .fillMaxHeight()
            .background(Color(0xFF050505))
    ) {
        val wheelH = 44.dp
        val top = if (knobCenter) {
            ((maxHeight - wheelH) / 2).coerceAtLeast(10.dp)
        } else {
            (maxHeight - wheelH - 26.dp).coerceAtLeast(10.dp)
        }
        // Ikon bulan
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(Color(0xFF4A4A4C))
        )
        // Garis track
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 9.dp)
                .width(0.7.dp)
                .height((top - 9.dp).coerceAtLeast(0.dp))
                .background(Color(0xFF232326))
        )
        Column(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = top),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(wheelH)
                    .clip(RoundedCornerShape(2.dp))
                    .border(0.7.dp, Color(0xFF343437), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.height(3.dp))
            repeat(3) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2A2A2D))
                )
            }
        }
    }
}

@Composable
private fun MiniHomeCanvas(
    clockSizeSp: Int,
    foldersBottom: Boolean,
    rowPadDp: Int,
    folderRows: Int,
    compactDock: Boolean,
    showBars: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Grill speaker: 2 bar tipis + pola titik
        if (showBars) {
            Box(Modifier.fillMaxWidth(0.95f).height(1.dp).background(Color(0xFF57575A)))
            Spacer(Modifier.height(1.5.dp))
            Box(Modifier.fillMaxWidth(0.75f).height(1.dp).background(Color(0xFF323235)))
            Spacer(Modifier.height(3.dp))
        }
        MiniGrill(rows = 3)
        Spacer(Modifier.height(5.dp))
        // Jam + meta tanggal/baterai
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "10:42",
                color = LpColors.White,
                fontSize = (clockSizeSp * 0.30f).sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-(clockSizeSp * 0.013f)).sp
            )
            Column(horizontalAlignment = Alignment.End) {
                Box(Modifier.width(24.dp).height(1.5.dp).background(Color(0xFF4C4C4E)))
                Spacer(Modifier.height(2.dp))
                Box(Modifier.width(18.dp).height(1.5.dp).background(Color(0xFF2B2B2E)))
            }
        }
        Spacer(Modifier.height(4.dp))
        // Fokus Hari Ini
        Box(Modifier.fillMaxWidth(0.78f).height(1.5.dp).background(Color(0xFF3B3B3D)))
        Spacer(Modifier.height(6.dp))
        // Daftar folder: jumlah baris = Jumlah Folder per Layar, jarak = Jarak Baris Folder
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = if (foldersBottom) Arrangement.Bottom else Arrangement.Top
        ) {
            val gap = (rowPadDp * 0.22f).dp
            repeat(folderRows) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(2.5.dp)
                        .background(Color(0xFFEDEDED))
                )
                Spacer(Modifier.height(gap))
            }
        }
        // Bar bawah CATATAN / SEMUA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(Modifier.width(16.dp).height(1.5.dp).background(Color(0xFF5A5A5C)))
            Box(Modifier.width(10.dp).height(1.5.dp).background(Color(0xFF5A5A5C)))
        }
        // Dock AI (hilang saat AI Dock Ringkas aktif)
        if (!compactDock) {
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                repeat(9) { i ->
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(if (i % 2 == 0) 5.dp else 3.dp)
                            .background(Color(0xFF3A3A3C))
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniGrill(rows: Int) {
    Canvas(modifier = Modifier.fillMaxWidth().height((rows * 3).dp)) {
        val pitchX = 4.5.dp.toPx()
        val pitchY = 3.dp.toPx()
        val radius = 0.55.dp.toPx()
        for (r in 0 until rows) {
            val y = 1.dp.toPx() + r * pitchY
            var x = 0f
            while (x < size.width) {
                drawCircle(color = Color(0xFF2B2B2D), radius = radius, center = Offset(x, y))
                x += pitchX
            }
        }
    }
}

/* ---------------------------------------------------------------------------
 * Indeks pengaturan: dipakai kotak cari di Pengaturan supaya satu kata
 * (mis. "jam", "grill", "pin", "kalender") langsung menuju baris yang tepat.
 * ------------------------------------------------------------------------- */
private val AppearanceRowTitles = setOf(
    "Tinggi Grill Atas",
    "Posisi Knob",
    "Posisi Knob Vertikal",
    "Ukuran Jam",
    "Posisi Daftar Folder",
    "Jarak Baris Folder",
    "Jumlah Folder per Layar"
)

private val SettingsIndex: List<Pair<String, String>> = listOf(
    "Profil Tampilan" to "display",
    "Tinggi Grill Atas" to "display",
    "Posisi Knob" to "display",
    "Posisi Knob Vertikal" to "display",
    "Ukuran Jam" to "display",
    "Posisi Daftar Folder" to "display",
    "Jarak Baris Folder" to "display",
    "Bar Baterai & Hari" to "display",
    "Mode Tidur / Malam" to "display",
    "Mode Malam Otomatis" to "display",
    "Buka Panel Cepat" to "display",
    "Jadwal Profil Otomatis" to "display",
    "Alarm" to "display",
    "Tunda Alarm" to "display",
    "Mode Satu Tangan" to "display",
    "Profil via Wi-Fi" to "display",
    "Hapus Pemicu Wi-Fi" to "display",
    "Layar Tidur" to "display",
    "Bagikan Profil" to "display",
    "Impor Profil" to "display",
    "Kembalikan Tampilan Awal" to "display",
    "Pintasan Kiri (bawah)" to "gesture",
    "Pintasan Kanan (bawah)" to "gesture",
    "Tata Letak Layar Utama" to "gesture",
    "Ketuk 2× Jam → Kunci" to "gesture",
    "Geser ke Atas → Semua" to "gesture",
    "Geser ke Bawah → Panel Cepat" to "gesture",
    "Aksesibilitas Kunci" to "gesture",
    "Admin Perangkat" to "gesture",
    "Tata Letak & Urutan" to "folders",
    "Jumlah Folder" to "folders",
    "Urutan Daftar" to "folders",
    "Urutan Isi Folder" to "folders",
    "Dot Notifikasi" to "folders",
    "Aplikasi Tersembunyi" to "folders",
    "Ubah PIN (4 angka)" to "folders",
    "Fokus Sekarang" to "focus",
    "Jadwal Fokus Malam" to "focus",
    "Jeda Normal" to "focus",
    "Jeda Mode Malam" to "focus",
    "App Terjeda" to "focus",
    "AI Dock Ringkas" to "ai",
    "Perintah Suara" to "ai",
    "Bahasa" to "ai",
    "Model AI" to "ai",
    "Jadikan Launcher Default" to "defaults",
    "LightOS Keyboard" to "defaults",
    "Telepon" to "defaults",
    "Pesan" to "defaults",
    "Aplikasi Bawaan Sistem" to "defaults",
    "Ubah Cahaya" to "perms",
    "Volume / DND" to "perms",
    "Notifikasi Masuk" to "perms",
    "Pemakaian Hari Ini" to "perms",
    "Laporan Mingguan" to "perms",
    "Audit Izin & Ukuran" to "perms",
    "Batas Pemakaian" to "focus",
    "Jangan Ganggu Otomatis" to "focus",
    "Jam Tenang per App" to "focus",
    "Cadangan Otomatis" to "perms",
    "Akses Notifikasi" to "perms",
    "Usage Access" to "perms",
    "Kalender (Fokus)" to "perms",
    "Mikrofon (AI)" to "perms",
    "Baterai XOS" to "perms",
    "Panduan Izin" to "perms",
    "Diagnostik" to "perms",
    "Cadangkan (JSON)" to "perms",
    "Pulihkan dari JSON" to "perms"
)

private fun groupTitle(id: String): String = when (id) {
    "gesture" -> "Gestur & Tata Letak"
    "display" -> "Tampilan & Ergonomi"
    "folders" -> "Folder & Aplikasi"
    "focus" -> "Fokus & Jeda Sadar"
    "ai" -> "AI, Suara & Bahasa"
    "defaults" -> "Launcher & Bawaan"
    else -> "Perizinan Sistem"
}

/* Baris ringkas di panel setengah layar: label + chip pilihan langsung. */
@Composable
private fun QuickSettingRow(
    title: String,
    current: String,
    options: List<String>,
    onPick: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = LpColors.Gray,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.4.sp
            )
            Text(
                text = current,
                color = LpColors.Dim,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { opt ->
                val on = opt == current
                Text(
                    text = opt,
                    color = if (on) LpColors.White else LpColors.Dim,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (on) Color(0xFF1C1C1E) else Color.Transparent)
                        .border(
                            1.dp,
                            if (on) Color(0xFF3A3A3D) else Color(0xFF1E1E20),
                            RoundedCornerShape(99.dp)
                        )
                        .clickable { onPick(opt) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/* Panel setengah layar di atas beranda: chip langsung untuk nilai tampilan utama. */
@Composable
private fun QuickLookSheet(
    sheetFraction: Float,
    onFractionChange: (Float) -> Unit,
    onClose: () -> Unit,
    profileText: String,
    profileOptions: List<String>,
    clockText: String,
    rowPadText: String,
    knobText: String,
    foldersText: String,
    undoVisible: Boolean,
    onUndo: () -> Unit,
    onPick: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val panelHeight = maxHeight * sheetFraction
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(panelHeight)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(Color(0xFF0A0A0B))
                .border(1.dp, Color(0xFF1E1E20), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
        ) {
            // Pegangan: geser naik = panel lebih tinggi, geser turun = lebih pendek
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .pointerInput(heightPx) {
                        detectVerticalDragGestures { _, dy ->
                            onFractionChange((sheetFraction - dy / heightPx).coerceIn(0.32f, 0.94f))
                        }
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF3A3A3D))
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "PENGATURAN CEPAT",
                    color = LpColors.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp
                )
                Text(
                    "TUTUP",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(8.dp)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                QuickSettingRow("Profil", profileText, profileOptions) {
                    onPick("Profil Tampilan", it)
                }
                if (undoVisible) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                            .clickable { onUndo() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "KEMBALIKAN TAMPILAN",
                            color = LpColors.White,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            "BATAL",
                            color = LpColors.White,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                QuickSettingRow("Jam", clockText, listOf("34sp", "38sp", "42sp", "46sp")) {
                    onPick("Ukuran Jam", it)
                }
                QuickSettingRow("Jarak baris", rowPadText, listOf("10dp", "13dp", "16dp")) {
                    onPick("Jarak Baris Folder", it)
                }
                QuickSettingRow("Knob vertikal", knobText, listOf("Tengah", "Bawah")) {
                    onPick("Posisi Knob Vertikal", it)
                }
                QuickSettingRow("Daftar folder", foldersText, listOf("Bawah", "Atas")) {
                    onPick("Posisi Daftar Folder", it)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "BUKA PENGATURAN LENGKAP →",
                    color = LpColors.White,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier
                        .clickable { onOpenSettings() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/* Kotak cari pengaturan (dipisah agar LightOSApp tidak melewati batas ukuran method). */
@Composable
private fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(
            color = LpColors.White,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace
        ),
        cursorBrush = SolidColor(LpColors.White),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D0D0D), RoundedCornerShape(6.dp))
            .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        decorationBox = { inner ->
            if (query.isEmpty()) {
                Text(
                    "Cari pengaturan: jam, grill, pin, kalender…",
                    color = LpColors.Dim,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            inner()
        }
    )
}

/* Daftar opsi yang terbuka tepat di bawah baris pengaturan. */
@Composable
private fun SettingOptionPanel(
    current: String,
    options: List<String>,
    onPick: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 8.dp, bottom = 8.dp)
    ) {
        options.forEach { opt ->
            val active = opt == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) Color(0xFF141416) else Color.Transparent)
                    .clickable {
                        onPick(opt)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = opt,
                    color = if (active) LpColors.White else LpColors.Gray,
                    fontSize = 13.sp
                )
                Text(
                    text = if (active) "●" else "",
                    color = LpColors.White,
                    fontSize = 8.sp
                )
            }
        }
    }
}

/* Tab kategori pengaturan (SEMUA / TAMPILAN / FUNGSI). */
@Composable
private fun SettingsTabs(tab: String, onTab: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            "all" to "SEMUA",
            "display" to "TAMPILAN",
            "function" to "FUNGSI"
        ).forEach { item ->
            val on = tab == item.first
            Text(
                text = item.second,
                color = if (on) LpColors.White else LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (on) Color(0xFF171717) else Color.Transparent)
                    .border(
                        1.dp,
                        if (on) Color(0xFF3A3A3D) else Color(0xFF1E1E20),
                        RoundedCornerShape(99.dp)
                    )
                    .clickable {
                        onTab(item.first)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/* Daftar grup dengan judul bagian DESAIN & TAMPILAN / FUNGSI LAUNCHER. */
@Composable
private fun SettingsGroupList(
    showLook: Boolean,
    showFunction: Boolean,
    lookGroups: List<Triple<String, String, String>>,
    functionGroups: List<Triple<String, String, String>>,
    quickPicks: List<Triple<String, String, String>>,
    onSimpleMode: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenSetting: (group: String, title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier) {
        if (quickPicks.isNotEmpty()) {
            item {
                Text(
                    text = "PALING SERING · satu ketukan langsung ke pilihannya",
                    color = LpColors.Dim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            itemsIndexed(quickPicks) { _, p ->
                ListRow(
                    label = p.second,
                    sub = p.third,
                    fontSize = 15,
                    onClick = { onOpenSetting(p.first, p.second) }
                )
            }
            item {
                Text(
                    text = "ATUR SEMUA",
                    color = LpColors.Dim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (showLook) {
            item { MonoSectionLabel("DESAIN & TAMPILAN") }
            itemsIndexed(lookGroups) { _, g ->
                ListRow(
                    label = g.second,
                    sub = g.third,
                    fontSize = 15,
                    onClick = { onOpenGroup(g.first) }
                )
            }
        }
        if (showFunction) {
            item { MonoSectionLabel("FUNGSI LAUNCHER") }
            itemsIndexed(functionGroups) { _, g ->
                ListRow(
                    label = g.second,
                    sub = g.third,
                    fontSize = 15,
                    onClick = { onOpenGroup(g.first) }
                )
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            ListRow(
                label = "Kembali ke mode sederhana",
                sub = "Sembunyikan pengaturan lanjutan",
                fontSize = 13,
                onClick = onSimpleMode
            )
        }
    }
}

/** Jam tenang per aplikasi: blokir sementara pada rentang jam tertentu. */
@Composable
private fun QuietHoursScreen(
    apps: List<Pair<String, String>>,
    windows: Map<String, String>,
    editing: String?,
    onEdit: (String) -> Unit,
    onSet: (String, String?) -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "JAM TENANG",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${windows.size} app",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        Text(
            "Ketuk app lalu pilih rentang jamnya. Di luar rentang, app kembali normal.",
            color = Color(0xFF4F4F4D),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(apps) { _, row ->
                val nama = row.first
                val pkg = row.second
                val win = windows[pkg]
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEdit(pkg) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            nama,
                            color = LpColors.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            win?.let { jamLabel(it) } ?: "—",
                            color = if (win == null) LpColors.Dim else LpColors.White,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (editing == pkg) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("09-17", "17-21", "21-06").forEach { w ->
                                val on = win == w
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (on) LpColors.White else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (on) LpColors.White else Color(0xFF242426),
                                            RoundedCornerShape(99.dp)
                                        )
                                        .clickable { onSet(pkg, w) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        jamLabel(w),
                                        color = if (on) LpColors.Black else Color(0xFF8A8A88),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .border(1.dp, Color(0xFF242426), RoundedCornerShape(99.dp))
                                    .clickable { onSet(pkg, null) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "Mati",
                                    color = Color(0xFF8A8A88),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "21-06" → "21:00–06:00". */
private fun jamLabel(win: String): String {
    val a = win.substringBefore("-")
    val b = win.substringAfter("-", "")
    return "$a:00–$b:00"
}

/** Laporan 7 hari: satu baris per hari dengan porsi pemakaian + total & rata-rata. */
@Composable
private fun WeeklyReportScreen(rows: List<Pair<String, Long>>, onHome: () -> Unit) {
    val total = rows.sumOf { it.second }
    val rata = if (rows.isEmpty()) 0L else total / rows.size
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "LAPORAN 7 HARI",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${total / 60}j ${total % 60}m",
                    color = LpColors.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        Text(
            "rata-rata ${rata / 60}j ${rata % 60}m per hari",
            color = Color(0xFF4F4F4D),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )
        if (rows.isEmpty() || total <= 0L) {
            Text(
                "Belum ada data. Beri izin Usage Access lewat Panduan Izin.",
                color = LpColors.Dim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            val max = rows.maxOf { it.second }.coerceAtLeast(1L)
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(rows) { _, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                row.first.uppercase(Locale("id", "ID")),
                                color = LpColors.Gray,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                if (row.second <= 0L) "—" else {
                                    val j = row.second / 60
                                    val m = row.second % 60
                                    if (j > 0) "${j}j ${m}m" else "${m}m"
                                },
                                color = if (row.second <= 0L) LpColors.Dim else LpColors.White,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(row.second.toFloat() / max.toFloat())
                                .height(2.dp)
                                .background(Color(0xFF2A2A2D))
                        )
                    }
                }
            }
        }
    }
}

/** Audit izin: satu layar untuk melihat semua izin + ukuran APK. */
@Composable
private fun AuditScreen(
    apk: String,
    rows: List<Pair<String, String>>,
    onFix: () -> Unit,
    onHome: () -> Unit
) {
    val belum = rows.count { it.second != "OK" }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "AUDIT IZIN",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (belum == 0) "lengkap" else "$belum belum",
                    color = if (belum == 0) LpColors.White else LpColors.Gray,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ukuran APK", color = LpColors.White, fontSize = 13.sp)
                    Text(apk, color = LpColors.Dim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
            itemsIndexed(rows) { _, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(row.first, color = LpColors.Gray, fontSize = 13.sp)
                    Text(
                        row.second,
                        color = if (row.second == "OK") LpColors.White else Color(0xFF8A8A88),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    MonoButton("Buka Panduan Izin", filled = true) { onFix() }
                }
            }
        }
    }
}

/** Batas pemakaian harian per aplikasi: pilih 15/30/60/120 menit atau matikan. */
@Composable
private fun LimitsScreen(
    apps: List<Pair<String, String>>,
    limits: Map<String, String>,
    editing: String?,
    onEdit: (String) -> Unit,
    onSet: (String, Int?) -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "BATAS PEMAKAIAN",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${limits.size} app",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        Text(
            "Ketuk app lalu pilih batasnya. Saat batas lewat: getar + notifikasi, sekali per hari.",
            color = Color(0xFF4F4F4D),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(apps) { _, row ->
                val nama = row.first
                val pkg = row.second
                val limit = limits[pkg]?.toIntOrNull()
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEdit(pkg) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            nama,
                            color = LpColors.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (limit == null) "—" else "${limit}m",
                            color = if (limit == null) LpColors.Dim else LpColors.White,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (editing == pkg) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15, 30, 60, 120).forEach { menit ->
                                val on = limit == menit
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (on) LpColors.White else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (on) LpColors.White else Color(0xFF242426),
                                            RoundedCornerShape(99.dp)
                                        )
                                        .clickable { onSet(pkg, menit) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        "${menit}m",
                                        color = if (on) LpColors.Black else Color(0xFF8A8A88),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .border(1.dp, Color(0xFF242426), RoundedCornerShape(99.dp))
                                    .clickable { onSet(pkg, null) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "Mati",
                                    color = Color(0xFF8A8A88),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pemakaian hari ini per aplikasi: nama, menit, dan garis panjang sesuai porsi. */
@Composable
private fun UsageScreen(
    total: String,
    rows: List<Pair<String, Long>>,
    onOpen: (String) -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "PEMAKAIAN",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    total,
                    color = LpColors.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        if (rows.isEmpty()) {
            Text(
                "Belum ada data. Beri izin Usage Access lewat Panduan Izin.",
                color = LpColors.Dim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            val max = rows.maxOf { it.second }.coerceAtLeast(1L)
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(rows) { _, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(row.first) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                row.first,
                                color = LpColors.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${row.second}m",
                                color = LpColors.Dim,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(row.second.toFloat() / max.toFloat())
                                .height(2.dp)
                                .background(Color(0xFF2A2A2D))
                        )
                    }
                }
            }
        }
    }
}

/** Alarm berbunyi: layar penuh dengan dua tombol besar (tunda / matikan). */
@Composable
private fun AlarmRingingOverlay(
    label: String,
    snoozeMinutes: Int,
    onSnooze: (Int) -> Unit,
    onStop: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "ALARM",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                color = LpColors.White,
                fontSize = 56.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-2).sp
            )
            Spacer(Modifier.height(22.dp))
            Text(
                "TUNDA",
                color = LpColors.Dim,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 10, 15).forEach { menit ->
                    val on = menit == snoozeMinutes
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (on) LpColors.White else Color.Transparent)
                            .border(
                                1.dp,
                                if (on) LpColors.White else Color(0xFF3A3A3C),
                                RoundedCornerShape(99.dp)
                            )
                            .clickable { onSnooze(menit) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            "$menit mnt",
                            color = if (on) LpColors.Black else LpColors.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            MonoButton("Matikan", filled = false) { onStop() }
        }
    }
}

/** Sisa waktu ke kemunculan alarm berikutnya, mis. "7 jam 12 mnt lagi" atau "besok". */
private fun nextAlarmText(hour: Int, minute: Int): String {
    if (hour < 0) return ""
    val now = Calendar.getInstance()
    val next = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (next.timeInMillis <= now.timeInMillis) next.add(Calendar.DAY_OF_YEAR, 1)
    val mins = (next.timeInMillis - now.timeInMillis) / 60_000L
    val jam = mins / 60
    val sisa = mins % 60
    val besok = next.get(Calendar.DAY_OF_YEAR) != now.get(Calendar.DAY_OF_YEAR)
    return buildString {
        if (jam > 0L) append("$jam jam ")
        if (sisa > 0L || jam == 0L) append("$sisa mnt ")
        append("lagi")
        if (besok) append(" · besok")
    }
}

/** Alarm: pilih jam (0–23) dan menit (00/15/30/45), bisa diulang harian. */
@Composable
private fun AlarmScreen(
    hour: Int,
    minute: Int,
    daily: Boolean,
    remaining: String,
    onHour: (Int) -> Unit,
    onMinute: (Int) -> Unit,
    onDaily: (Boolean) -> Unit,
    onOff: () -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "ALARM",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Text(
                "BERANDA",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clickable { onHome() }
                    .padding(6.dp)
            )
        }
        Text(
            text = if (hour < 0) "--:--" else String.format(
                Locale.US, "%02d:%02d", hour, minute
            ),
            color = if (hour < 0) LpColors.Dim else LpColors.White,
            fontSize = 42.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
            letterSpacing = (-1).sp,
            modifier = Modifier.padding(start = 14.dp, bottom = 2.dp)
        )
        Text(
            text = remaining.ifBlank { "Alarm belum diatur" },
            color = Color(0xFF4F4F4D),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(start = 14.dp, bottom = 10.dp)
        )
        Text(
            "JAM",
            color = LpColors.Dim,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
        )
        (0 until 24 step 6).forEach { start ->
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                (start until start + 6).forEach { h ->
                    val on = h == hour
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (on) Color(0xFF171717) else Color.Transparent)
                            .border(1.dp, if (on) Color(0xFF3A3A3D) else Color(0xFF1E1E20), RoundedCornerShape(5.dp))
                            .clickable { onHour(h) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            h.toString().padStart(2, '0'),
                            color = if (on) LpColors.White else Color(0xFF8A8A88),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
        Text(
            "MENIT",
            color = LpColors.Dim,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            listOf(0, 15, 30, 45).forEach { m ->
                val on = m == minute
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (on) Color(0xFF171717) else Color.Transparent)
                        .border(1.dp, if (on) Color(0xFF3A3A3D) else Color(0xFF1E1E20), RoundedCornerShape(5.dp))
                        .clickable { onMinute(m) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        m.toString().padStart(2, '0'),
                        color = if (on) LpColors.White else Color(0xFF8A8A88),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MonoButton(if (daily) "Ulangi Harian: Ya" else "Ulangi Harian: Tidak", filled = daily,
                modifier = Modifier.weight(1f)) { onDaily(!daily) }
            if (hour >= 0) {
                MonoButton("Matikan", filled = false) { onOff() }
            }
        }
    }
}

/** Notifikasi masuk: satu baris per app, teks saja, ketuk untuk membuka app-nya. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotifScreen(
    rows: List<NotifRow>,
    appName: (String) -> String,
    onOpen: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "NOTIFIKASI",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${rows.size}",
                    color = if (rows.isEmpty()) LpColors.Dim else LpColors.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        if (rows.isEmpty()) {
            Text(
                if (NotifBus.connected) "Tidak ada notifikasi aktif."
                else "Akses notifikasi belum aktif. Buka Panduan Izin.",
                color = LpColors.Dim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(rows) { _, r ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onOpen(r.pkg) },
                                onLongClick = { onDismiss(r.key) }
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                appName(r.pkg).uppercase(Locale("id", "ID")),
                                color = LpColors.Dim,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                "TEKAN LAMA = HAPUS",
                                color = Color(0xFF3A3A3C),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            r.title,
                            color = LpColors.White,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (r.text.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                r.text.replace("\n", " "),
                                color = LpColors.Gray,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LpColors.Border)
                    )
                }
            }
        }
    }
}

/** Layar tidur: hanya jam, tanggal, baterai. Ketuk di mana saja untuk bangun. */
@Composable
private fun SleepScreen(
    now: Calendar,
    battery: Int,
    reminderAt: Long,
    alarmHour: Int,
    alarmMinute: Int,
    alarmDaily: Boolean,
    onSetReminder: (Int) -> Unit,
    onClearReminder: () -> Unit,
    onEditAlarm: () -> Unit,
    onExit: () -> Unit
) {
    val hh = String.format(Locale.US, "%02d", now.get(Calendar.HOUR_OF_DAY))
    val mm = String.format(Locale.US, "%02d", now.get(Calendar.MINUTE))
    val hari = when (now.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> "SEN"
        Calendar.TUESDAY -> "SEL"
        Calendar.WEDNESDAY -> "RAB"
        Calendar.THURSDAY -> "KAM"
        Calendar.FRIDAY -> "JUM"
        Calendar.SATURDAY -> "SAB"
        else -> "MIN"
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onExit() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$hh:$mm",
                color = LpColors.White,
                fontSize = 68.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-2).sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "$hari ${now.get(Calendar.DAY_OF_MONTH)}",
                color = LpColors.Dim,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "$battery%",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                if (alarmHour < 0) "ATUR ALARM"
                else "ALARM ${alarmHour.toString().padStart(2, '0')}:${alarmMinute.toString().padStart(2, '0')}" +
                    if (alarmDaily) " · HARIAN" else "",
                color = if (alarmHour < 0) Color(0xFF4F4F4D) else LpColors.Gray,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .clickable { onEditAlarm() }
                    .padding(top = 8.dp)
            )
            if (reminderAt > now.timeInMillis) {
                val sisa = ((reminderAt - now.timeInMillis) / 60_000L).toInt() + 1
                Text(
                    "PENGINGAT $sisa MNT · HAPUS",
                    color = LpColors.Gray,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier
                        .clickable { onClearReminder() }
                        .padding(top = 14.dp)
                )
            } else {
                Row(
                    modifier = Modifier.padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 15, 30, 60).forEach { menit ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .border(1.dp, Color(0xFF1E1E20), RoundedCornerShape(99.dp))
                                .clickable { onSetReminder(menit) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                "$menit mnt",
                                color = Color(0xFF8A8A88),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "KETUK UNTUK BANGUN",
                color = Color(0xFF2E2E30),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
        }
    }
}

/** Telepon: papan angka besar, mono, tanpa warna. */
@Composable
private fun PhoneScreen(
    number: String,
    onDigit: (String) -> Unit,
    onErase: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
    onHome: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "TELEPON",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Text(
                "BERANDA",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clickable { onHome() }
                    .padding(6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (number.isEmpty()) "NOMOR" else number,
            color = if (number.isEmpty()) LpColors.Dim else LpColors.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("*", "0", "#")
        )
        keys.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(3.dp)
                            .background(Color(0xFF101010), RoundedCornerShape(6.dp))
                            .border(1.dp, LpColors.Border, RoundedCornerShape(6.dp))
                            .clickable { onDigit(key) }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            key,
                            color = LpColors.White,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MonoButton("Hapus", filled = false, modifier = Modifier.weight(1f)) { onErase() }
            MonoButton("Kosong", filled = false, modifier = Modifier.weight(1f)) { onClear() }
            MonoButton("Telepon", filled = true, modifier = Modifier.weight(1.4f)) { onCall() }
        }
    }
}

/** Kotak masuk SMS: pengirim, potongan pesan, jam. Ketuk untuk balas di aplikasi bawaan. */
@Composable
private fun SmsScreen(
    threads: List<SmsThread>,
    unread: Int,
    denied: Boolean,
    onOpen: (SmsThread) -> Unit,
    onRetry: () -> Unit,
    onHome: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "PESAN",
                color = LpColors.Dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (unread > 0) "${threads.size} · $unread baru" else "${threads.size}",
                    color = if (unread > 0) LpColors.White else LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "BERANDA",
                    color = LpColors.Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onHome() }
                        .padding(6.dp)
                )
            }
        }
        when {
            denied -> Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Izin SMS belum aktif.",
                    color = LpColors.White,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "LightOS hanya membaca pesan masuk untuk daftar ini, tidak mengirim apa pun.",
                    color = LpColors.Gray,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MonoButton("Izinkan", filled = true) { onRetry() }
                    MonoButton("Beranda", filled = false) { onHome() }
                }
            }
            threads.isEmpty() -> Text(
                "Belum ada pesan masuk.",
                color = LpColors.Dim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(threads) { _, t ->
                    val jam = remember(t.date) {
                        val cal = java.util.Calendar.getInstance()
                        cal.timeInMillis = t.date
                        String.format(
                            Locale.US,
                            "%02d/%02d %02d:%02d",
                            cal.get(java.util.Calendar.DAY_OF_MONTH),
                            cal.get(java.util.Calendar.MONTH) + 1,
                            cal.get(java.util.Calendar.HOUR_OF_DAY),
                            cal.get(java.util.Calendar.MINUTE)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(t) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                t.address,
                                color = LpColors.White,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                jam,
                                color = LpColors.Dim,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            t.body.replace("\n", " "),
                            color = LpColors.Gray,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LpColors.Border)
                    )
                }
            }
        }
    }
}

private data class UniHit(
    val label: String,
    val section: String,
    val run: () -> Unit
)

/** Saran cepat saat kotak cari masih kosong — sekali ketuk langsung mencari. */
@Composable
private fun SearchSuggestions(last: String, onPick: (String) -> Unit) {
    val base = listOf("Profil", "Pesan", "Notifikasi", "Catatan", "Timer", "Tidur")
    val items = if (last.isBlank() || base.any { it.equals(last, ignoreCase = true) }) base
    else listOf(last) + base
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { label ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .border(1.dp, Color(0xFF1E1E20), RoundedCornerShape(99.dp))
                    .clickable { onPick(label) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    label,
                    color = Color(0xFF8A8A88),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}

/** Hasil pencarian universal: pengaturan, alat, aplikasi, folder, aksi. */
@Composable
private fun SettingsSearchResults(
    hits: List<UniHit>,
    modifier: Modifier = Modifier,
    onUsed: () -> Unit = {}
) {
    LazyColumn(modifier = modifier) {
        itemsIndexed(hits) { _, hit ->
            ListRow(
                label = hit.label,
                sub = hit.section,
                fontSize = 14,
                onClick = {
                    onUsed()
                    hit.run()
                }
            )
        }
    }
}
