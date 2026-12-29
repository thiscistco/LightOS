package id.lightos.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Satu catatan. Beberapa catatan disimpan berurutan menurut waktu diubah. */
data class NoteItem(
    val id: Long,
    val text: String,
    val updatedAt: Long,
    val pinned: Boolean = false
)

object Notes {

    private val dayFormat = SimpleDateFormat("d MMM", Locale("id", "ID"))
    private val timeFormat = SimpleDateFormat("HH:mm", Locale("id", "ID"))

    fun encode(items: List<NoteItem>): String {
        val array = JSONArray()
        items.forEach { note ->
            val obj = JSONObject()
            obj.put("id", note.id)
            obj.put("text", note.text)
            obj.put("updatedAt", note.updatedAt)
            obj.put("pinned", note.pinned)
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String): List<NoteItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val items = mutableListOf<NoteItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val text = obj.optString("text")
                if (text.isBlank()) continue
                items.add(
                    NoteItem(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        text = text,
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                        pinned = obj.optBoolean("pinned", false)
                    )
                )
            }
            sorted(items)
        }.getOrDefault(emptyList())
    }

    /** Judul satu baris: kalimat pertama yang tidak kosong. */
    fun title(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }?.take(48) ?: "Catatan kosong"

    /** Cuplikan isi tanpa baris judul. */
    fun preview(text: String): String {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size <= 1) return ""
        return lines.drop(1).joinToString(" · ").take(60)
    }

    /** "hari ini 14:05", "kemarin 09:12", "3 Des". */
    fun whenText(at: Long): String {
        if (at <= 0L) return ""
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = at }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return "hari ini ${timeFormat.format(Date(at))}"
        now.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        if (yesterday) return "kemarin ${timeFormat.format(Date(at))}"
        return dayFormat.format(Date(at))
    }

    /** Catatan yang di-pin selalu di atas, sisanya menurut waktu diubah. */
    fun sorted(items: List<NoteItem>): List<NoteItem> = items.sortedWith(
        compareByDescending<NoteItem> { it.pinned }.thenByDescending { it.updatedAt }
    )
}
