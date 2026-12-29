package id.lightos.launcher

/**
 * Jembatan ke mesin AI luring (llama.cpp, arm64-v8a).
 *
 * Semua panggilan dibungkus: kalau pustaka native tidak ada di perangkat (mis. arsitektur lain)
 * atau gagal dimuat, [isAvailable] bernilai false dan LightOS tetap berjalan dengan perintah
 * aturan luring seperti sebelumnya.
 */
object AiEngine {

    private var loadedState: Boolean? = null

    fun isAvailable(): Boolean {
        loadedState?.let { return it }
        val ok = try {
            System.loadLibrary("lightosai")
            true
        } catch (t: Throwable) {
            false
        }
        loadedState = ok
        return ok
    }

    external fun nativeLoad(path: String, threads: Int): Long
    external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int, temperature: Float): String
    external fun nativeGenerateStream(handle: Long, prompt: String, maxTokens: Int, callback: TokenSink): String
    external fun nativeStop(handle: Long)
    external fun nativeFree(handle: Long)
}

/**
 * Penerima potongan jawaban dari mesin native. Nama kelas dan metode `onToken` harus tetap
 * (di-keep oleh aturan R8) karena dipanggil lewat JNI.
 */
class TokenSink(private val emit: (String) -> Unit) {
    fun onToken(token: String) {
        runCatching { emit(token) }
    }
}

/** Satu model yang sedang dimuat di memori. */
class LocalAi private constructor(private var handle: Long) {

    companion object {
        fun open(path: String, threads: Int = 4): LocalAi? {
            if (!AiEngine.isAvailable()) return null
            if (path.isBlank()) return null
            val h = runCatching { AiEngine.nativeLoad(path, threads) }.getOrDefault(0L)
            return if (h != 0L) LocalAi(h) else null
        }
    }

    fun ask(prompt: String, maxTokens: Int = 96): String {
        if (handle == 0L) return ""
        return runCatching { AiEngine.nativeGenerate(handle, prompt, maxTokens, 0.7f) }.getOrDefault("")
    }

    /** Jawaban bertahap: tiap potongan teks dikirim ke [onToken] begitu dihasilkan. */
    fun askStream(prompt: String, maxTokens: Int = 96, onToken: (String) -> Unit): String {
        if (handle == 0L) return ""
        return runCatching {
            AiEngine.nativeGenerateStream(handle, prompt, maxTokens, TokenSink(onToken))
        }.getOrDefault("")
    }

    fun stop() {
        if (handle != 0L) runCatching { AiEngine.nativeStop(handle) }
    }

    fun close() {
        val h = handle
        handle = 0L
        if (h != 0L) runCatching { AiEngine.nativeFree(h) }
    }
}

/** Format percakapan ChatML yang dipakai SmolLM2-Instruct dan Qwen2.5-Instruct. */
object LocalPrompt {
    private const val SYSTEM =
        "Kamu LightOS, asisten launcher Android berbahasa Indonesia. " +
            "Jawab singkat, paling banyak tiga kalimat, tanpa markdown."

    fun chat(user: String, extraContext: String = "", history: List<Pair<String, String>> = emptyList()): String {
        val system = if (extraContext.isBlank()) SYSTEM else "$SYSTEM $extraContext"
        val builder = StringBuilder()
        builder.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        history.takeLast(3).forEach { (question, answer) ->
            if (question.isBlank() || answer.isBlank()) return@forEach
            builder.append("<|im_start|>user\n").append(question.take(400)).append("<|im_end|>\n")
            builder.append("<|im_start|>assistant\n").append(answer.take(400)).append("<|im_end|>\n")
        }
        builder.append("<|im_start|>user\n").append(user).append("<|im_end|>\n")
        builder.append("<|im_start|>assistant\n")
        return builder.toString()
    }
}
