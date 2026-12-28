package id.lightos.launcher

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val volumePct: Int = 60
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
            volumePct = p[Keys.VOLUME_PCT] ?: 60
        )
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
}
