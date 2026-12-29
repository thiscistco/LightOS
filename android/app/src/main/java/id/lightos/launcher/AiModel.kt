package id.lightos.launcher

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

/**
 * Model AI luring (format GGUF) yang diunduh langsung dari Hugging Face.
 * File disimpan di folder aplikasi sendiri, jadi tidak butuh izin penyimpanan
 * dan tidak pernah masuk ke folder Unduhan umum.
 */
data class AiModelOption(
    val id: String,
    val label: String,
    val note: String,
    val sizeLabel: String,
    val approxBytes: Long,
    val url: String,
    val ramHint: String = "",
    val recommended: Boolean = false,
    val smartest: Boolean = false
) {
    val fileName: String get() = url.substringAfterLast('/')
}

object AiModels {

    const val DEFAULT_ID = "qwen15"

    /*
     * Katalog sengaja dibuat bertingkat: dari yang paling ringan (coba cepat) sampai yang
     * paling pintar yang masih nyaman di HP kelas Infinix GT 30 Pro (Dimensity 8350, RAM 12 GB).
     * Ukuran mengikuti berkas di Hugging Face; ambang verifikasi 85% dari perkiraan.
     */
    val options = listOf(
        AiModelOption(
            id = "smol135",
            label = "SmolLM2 135M",
            note = "Paling ringan, jawaban pendek",
            sizeLabel = "±100 MB",
            approxBytes = 100_000_000L,
            url = "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q4_K_M.gguf",
            ramHint = "±0,2 GB RAM"
        ),
        AiModelOption(
            id = "smol360",
            label = "SmolLM2 360M",
            note = "Cepat, bahasa Indonesia terbatas",
            sizeLabel = "±260 MB",
            approxBytes = 270_590_880L,
            url = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
            ramHint = "±0,5 GB RAM"
        ),
        AiModelOption(
            id = "qwen05",
            label = "Qwen2.5 0.5B",
            note = "Ringan, multibahasa",
            sizeLabel = "±400 MB",
            approxBytes = 397_000_000L,
            url = "https://huggingface.co/bartowski/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            ramHint = "±0,7 GB RAM"
        ),
        AiModelOption(
            id = "llama1b",
            label = "Llama 3.2 1B",
            note = "Seimbang, cepat",
            sizeLabel = "±810 MB",
            approxBytes = 808_000_000L,
            url = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            ramHint = "±1,3 GB RAM"
        ),
        AiModelOption(
            id = "qwen15",
            label = "Qwen2.5 1.5B",
            note = "Pilihan terbaik untuk GT 30 Pro",
            sizeLabel = "±990 MB",
            approxBytes = 1_033_000_000L,
            url = "https://huggingface.co/bartowski/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
            ramHint = "±1,9 GB RAM",
            recommended = true
        ),
        AiModelOption(
            id = "qwen3b",
            label = "Qwen2.5 3B",
            note = "Paling pintar, butuh RAM lega",
            sizeLabel = "±1,9 GB",
            approxBytes = 2_072_000_000L,
            url = "https://huggingface.co/bartowski/Qwen2.5-3B-Instruct-GGUF/resolve/main/Qwen2.5-3B-Instruct-Q4_K_M.gguf",
            ramHint = "±3,5 GB RAM",
            smartest = true
        )
    )

    // Folder model: <app external files>/models — dibaca DownloadManager tanpa izin tambahan.
    fun modelDir(context: Context): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "models")
            .apply { mkdirs() }

    fun fileFor(context: Context, option: AiModelOption): File =
        File(modelDir(context), option.fileName)

    fun fileForName(context: Context, fileName: String): File =
        File(modelDir(context), fileName)

    fun optionForFile(fileName: String): AiModelOption? =
        options.firstOrNull { it.fileName == fileName }

    fun isDownloaded(context: Context, option: AiModelOption): Boolean {
        val f = fileFor(context, option)
        return f.exists() && f.length() > option.approxBytes * 85 / 100
    }

    fun anyDownloaded(context: Context): Boolean = options.any { isDownloaded(context, it) }

    fun sizeOnDiskText(context: Context, fileName: String): String {
        val f = fileForName(context, fileName)
        if (!f.exists()) return "belum ada"
        val mb = f.length() / (1024L * 1024L)
        return "$mb MB"
    }

    /** Mulai unduhan lewat DownloadManager (jalan terus walau aplikasi ditutup). */
    fun startDownload(context: Context, option: AiModelOption): Long {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val target = fileFor(context, option)
        if (target.exists()) target.delete()
        val request = DownloadManager.Request(Uri.parse(option.url))
            .setTitle("Model AI · ${option.label}")
            .setDescription("${option.sizeLabel} · LightOS")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "models/${option.fileName}")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        return manager.enqueue(request)
    }

    data class Progress(
        val running: Boolean,
        val percent: Int,
        val bytes: Long,
        val totalBytes: Long,
        val failed: Boolean,
        val fileName: String = ""
    )

    fun progress(context: Context, downloadId: Long): Progress {
        if (downloadId <= 0L) return Progress(false, 0, 0, 0, false)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(downloadId)
        manager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return Progress(false, 0, 0, 0, true)
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val running = status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PENDING ||
                status == DownloadManager.STATUS_PAUSED
            val failed = status == DownloadManager.STATUS_FAILED
            val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
            val localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)) ?: ""
            val fileName = Uri.parse(localUri).lastPathSegment.orEmpty()
            return Progress(
                running = running,
                percent = if (status == DownloadManager.STATUS_SUCCESSFUL) 100 else percent,
                bytes = done,
                totalBytes = total,
                failed = failed,
                fileName = fileName
            )
        }
        return Progress(false, 0, 0, 0, false)
    }

    fun deleteModel(context: Context, fileName: String) {
        val f = fileForName(context, fileName)
        if (f.exists()) f.delete()
    }
}
