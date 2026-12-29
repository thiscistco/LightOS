package id.lightos.launcher

import android.content.Context
import android.net.Uri

/**
 * Profil tampilan: satu set nilai desain yang bisa dipakai ulang.
 * Profil bawaan (siang/malam/fokus) tidak disimpan di sini — hanya profil buatan pengguna.
 */
data class LookProfile(
    val id: String,
    val label: String,
    val grillDp: Int,
    val knobCenter: Boolean,
    val knobOnLeft: Boolean,
    val foldersBottom: Boolean,
    val clockSizeSp: Int,
    val rowPadDp: Int,
    val folderRows: Int,
    val compactDock: Boolean,
    val nightMode: Boolean
)

object LookProfiles {

    fun defaultsOf(): List<Pair<String, LookProfile>> = listOf(
        "siang" to LookProfile("siang", "Siang", 155, true, true, true, 38, 13, 5, false, false),
        "malam" to LookProfile("malam", "Malam", 165, true, true, true, 46, 16, 4, true, true),
        "fokus" to LookProfile("fokus", "Fokus", 140, false, true, true, 34, 10, 6, true, false)
    )

    fun builtIn(id: String): LookProfile? = defaultsOf().firstOrNull { it.first == id }?.second

    fun encode(list: List<LookProfile>): String = list.joinToString("\n") { p ->
        listOf(
            p.id,
            p.label.replace("|", " ").replace("\n", " "),
            p.grillDp,
            if (p.knobCenter) 1 else 0,
            if (p.knobOnLeft) 1 else 0,
            if (p.foldersBottom) 1 else 0,
            p.clockSizeSp,
            p.rowPadDp,
            p.folderRows,
            if (p.compactDock) 1 else 0,
            if (p.nightMode) 1 else 0
        ).joinToString("|")
    }

    fun decode(raw: String): List<LookProfile> = raw.lineSequence()
        .mapNotNull { line ->
            val f = line.split("|")
            if (f.size < 11) return@mapNotNull null
            LookProfile(
                id = f[0],
                label = f[1].ifBlank { "Profil" },
                grillDp = f[2].toIntOrNull() ?: 165,
                knobCenter = f[3] == "1",
                knobOnLeft = f[4] == "1",
                foldersBottom = f[5] == "1",
                clockSizeSp = f[6].toIntOrNull() ?: 38,
                rowPadDp = f[7].toIntOrNull() ?: 13,
                folderRows = f[8].toIntOrNull() ?: 5,
                compactDock = f[9] == "1",
                nightMode = f[10] == "1"
            )
        }
        .toList()
}

/** Satu hasil pencarian universal (pengaturan, aplikasi, folder, atau aksi). */
data class SearchHit(val kind: String, val label: String, val sub: String, val payload: String)

/** Satu pesan SMS masuk yang sudah diringkas per nomor. */
data class SmsThread(val address: String, val body: String, val date: Long)

object SmsBox {

    /** Ambil pesan masuk terakhir per nomor. Butuh izin READ_SMS. */
    fun loadThreads(context: Context, limit: Int = 40): List<SmsThread> {
        val out = LinkedHashMap<String, SmsThread>()
        runCatching {
            val cursor = context.contentResolver.query(
                Uri.parse("content://sms/inbox"),
                arrayOf("address", "body", "date"),
                null,
                null,
                "date DESC"
            ) ?: return emptyList()
            cursor.use { c ->
                val iAddr = c.getColumnIndex("address")
                val iBody = c.getColumnIndex("body")
                val iDate = c.getColumnIndex("date")
                var guard = 0
                while (c.moveToNext() && guard < 200) {
                    guard++
                    val addr = if (iAddr >= 0) c.getString(iAddr) ?: "" else ""
                    val body = if (iBody >= 0) c.getString(iBody) ?: "" else ""
                    val date = if (iDate >= 0) c.getLong(iDate) else 0L
                    val key = addr.ifBlank { "Tidak dikenal" }
                    if (!out.containsKey(key)) {
                        out[key] = SmsThread(key, body, date)
                    }
                    if (out.size >= limit) break
                }
            }
        }
        return out.values.toList()
    }

    /** Jumlah pesan masuk yang belum dibaca. Tanpa izin → 0. */
    fun unreadCount(context: Context): Int = runCatching {
        val cursor = context.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            arrayOf("_id"),
            "read = 0",
            null,
            null
        ) ?: return 0
        cursor.use { it.count }
    }.getOrDefault(0)
}
