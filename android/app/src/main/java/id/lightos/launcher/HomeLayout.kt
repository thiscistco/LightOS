package id.lightos.launcher

import org.json.JSONArray
import org.json.JSONObject

/**
 * Satu folder di layar utama LightOS.
 *
 * [items] menyimpan token bawaan LightOS (mis. "tool:notes") dan token aplikasi
 * bawaan paket (mis. "pkg:com.whatsapp"). Aplikasi terpasang yang dipilih pengguna
 * tetap disimpan di folderMap (package -> folderId).
 */
data class FolderDef(
    val id: String,
    val name: String,
    val glyph: String = "▤",
    val items: List<String> = emptyList()
)

/** Satu slot pintasan di bawah daftar folder. kind: action | builtin | app | folder */
data class ShortcutDef(val kind: String, val value: String)

object Shortcuts {

    val actions: List<Pair<String, String>> = listOf(
        "lock" to "Kunci Perangkat",
        "all" to "Semua Aplikasi",
        "night" to "Mode Malam",
        "jeda" to "Jeda Sadar",
        "focus" to "Fokus 30 Menit",
        "torch" to "Senter",
        "profile" to "Panel Profil",
        "sleep" to "Layar Tidur",
        "settings" to "Pengaturan LightOS"
    )

    fun defaults(): List<ShortcutDef?> = listOf(
        ShortcutDef("builtin", "tool:notes"),
        ShortcutDef("builtin", "tool:calc"),
        ShortcutDef("builtin", "tool:timer"),
        ShortcutDef("action", "all")
    )

    fun actionLabel(value: String): String =
        actions.firstOrNull { it.first == value }?.second ?: value

    /** Label ringkas untuk baris pintasan di beranda (teks, bukan ikon). */
    fun shortLabel(
        s: ShortcutDef?,
        folders: List<FolderDef>,
        installed: List<AppEntry>,
        customLabels: Map<String, String>
    ): String = when {
        s == null -> "+"
        s.kind == "action" -> when (s.value) {
            "lock" -> "Kunci"
            "all" -> "Semua"
            "night" -> "Malam"
            "jeda" -> "Jeda"
            "focus" -> "Fokus"
            "sleep" -> "Tidur"
            else -> "Setelan"
        }
        s.kind == "folder" -> folders.firstOrNull { it.id == s.value }?.name?.take(9) ?: "Folder"
        s.kind == "app" -> (installed.firstOrNull { it.packageName == s.value }
            ?.let { customLabels[it.packageName] ?: it.name } ?: s.value).take(9)
        else -> when (s.value) {
            "tool:calc" -> "Kalk"
            "tool:timer" -> "Timer"
            "tool:notes" -> "Catatan"
            "tool:settings" -> "Setelan"
            "tool:phone" -> "Telepon"
            "tool:sms" -> "Pesan"
            else -> HomeLayout.builtInTokens.firstOrNull { it.first == s.value }
                ?.second?.name?.take(9) ?: "Bawaan"
        }
    }

    fun glyph(s: ShortcutDef?): String = when {
        s == null -> "+"
        s.kind == "action" -> when (s.value) {
            "lock" -> "◉"
            "all" -> "▦"
            "night" -> "☾"
            "jeda" -> "◐"
            "focus" -> "◍"
            "torch" -> "✦"
            "profile" -> "◧"
            "sleep" -> "◯"
            else -> "⚙"
        }
        s.kind == "folder" -> "▤"
        s.kind == "app" -> "▣"
        s.value == "tool:notes" -> "▤"
        s.value == "tool:calc" -> "="
        s.value == "tool:timer" -> "◷"
        s.value == "tool:settings" -> "⚙"
        else -> "◆"
    }

    fun label(
        s: ShortcutDef?,
        folders: List<FolderDef>,
        installed: List<AppEntry>,
        customLabels: Map<String, String>
    ): String = when {
        s == null -> "kosong"
        s.kind == "action" -> actionLabel(s.value)
        s.kind == "folder" -> folders.firstOrNull { it.id == s.value }?.name ?: "Folder"
        s.kind == "app" -> installed.firstOrNull { it.packageName == s.value }
            ?.let { customLabels[it.packageName] ?: it.name } ?: s.value
        else -> HomeLayout.builtInTokens.firstOrNull { it.first == s.value }?.second?.name ?: s.value
    }

    fun encodeOne(s: ShortcutDef?): String = if (s == null) "" else "${s.kind}|${s.value}"

    fun decodeOne(raw: String): ShortcutDef? {
        if (raw.isBlank() || !raw.contains("|")) return null
        val kind = raw.substringBefore("|")
        val value = raw.substringAfter("|")
        if (kind.isBlank() || value.isBlank()) return null
        return ShortcutDef(kind, value)
    }

    fun encode(list: List<ShortcutDef?>): String {
        val arr = JSONArray()
        list.forEach { s ->
            if (s == null) {
                arr.put(JSONObject.NULL)
            } else {
                arr.put(JSONObject().put("kind", s.kind).put("value", s.value))
            }
        }
        return arr.toString()
    }

    fun decode(raw: String): List<ShortcutDef?>? {
        if (raw.isBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<ShortcutDef?>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                out.add(if (o == null) null else ShortcutDef(o.optString("kind"), o.optString("value")))
            }
            out
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}

object HomeLayout {

    val glyphs: List<String> = listOf("▤", "▣", "✉", "♪", "⌂", "◈", "◉", "◆")

    /** Token bawaan yang bisa dipilih untuk mengisi folder. */
    val builtInTokens: List<Pair<String, AppEntry>> = listOf(
        "tool:notes" to AppEntry("Catatan", note = "Bawaan", type = "tool-notes"),
        "tool:calc" to AppEntry("Kalkulator", note = "Bawaan", type = "tool-calc"),
        "tool:timer" to AppEntry("Timer", note = "Bawaan", type = "tool-timer"),
        "tool:settings" to AppEntry("Pengaturan", note = "LightOS", type = "settings"),
        "sys:dialer" to AppEntry("Telepon", note = "Bawaan", type = "tool-phone"),
        "sys:sms" to AppEntry("Pesan", note = "Bawaan", type = "tool-sms"),
        "sys:contacts" to AppEntry("Kontak", note = "Daftar"),
        "sys:camera" to AppEntry("Kamera", note = "Sistem"),
        "sys:music" to AppEntry("Musik", note = "Lokal"),
        "sys:maps" to AppEntry("Peta", note = "Navigasi"),
        "sys:calendar" to AppEntry("Kalender", note = "Jadwal")
    )

    fun defaults(): List<FolderDef> = listOf(
        FolderDef(
            id = "komunikasi",
            name = "Komunikasi",
            glyph = "✉",
            items = listOf("sys:dialer", "sys:sms", "pkg:com.whatsapp", "sys:contacts")
        ),
        FolderDef(
            id = "alat",
            name = "Alat",
            glyph = "▤",
            items = listOf("tool:notes", "tool:calc", "tool:timer", "sys:camera")
        ),
        FolderDef(
            id = "media",
            name = "Media",
            glyph = "♪",
            items = listOf("sys:music", "pkg:com.instagram.android", "pkg:com.google.android.youtube")
        ),
        FolderDef(
            id = "lainnya",
            name = "Lainnya",
            glyph = "⌂",
            items = listOf("sys:maps", "sys:calendar", "tool:settings")
        )
    )

    /** Nama folder yang aman: kosong atau hanya-glyph tidak dibiarkan. */
    fun safeName(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || glyphs.contains(trimmed) || trimmed.length == 1) fallback else trimmed
    }

    fun newId(): String = "f" + System.currentTimeMillis().toString().takeLast(7)

    fun labelFor(token: String): String =
        builtInTokens.firstOrNull { it.first == token }?.second?.name
            ?: token.removePrefix("pkg:")

    /** Ubah token menjadi entri aplikasi; null jika aplikasi paket tidak terpasang. */
    fun entryFor(token: String, installed: List<AppEntry>): AppEntry? {
        if (token.startsWith("pkg:")) {
            val pkg = token.removePrefix("pkg:")
            return installed.firstOrNull { it.packageName == pkg }
        }
        return builtInTokens.firstOrNull { it.first == token }?.second
    }

    fun encode(list: List<FolderDef>): String {
        val arr = JSONArray()
        list.forEach { f ->
            val o = JSONObject()
            o.put("id", f.id)
            o.put("name", f.name.ifBlank { "Folder" })
            o.put("glyph", f.glyph)
            o.put("items", JSONArray(f.items))
            arr.put(o)
        }
        return arr.toString()
    }

    fun decode(raw: String): List<FolderDef>? {
        if (raw.isBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FolderDef>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val itemsArr = o.optJSONArray("items") ?: JSONArray()
                val items = ArrayList<String>()
                for (j in 0 until itemsArr.length()) items.add(itemsArr.optString(j))
                out.add(
                    FolderDef(
                        id = o.optString("id", "f$i"),
                        name = safeName(o.optString("name", ""), "Folder"),
                        glyph = o.optString("glyph", "▤"),
                        items = items
                    )
                )
            }
            out
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
