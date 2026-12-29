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
    external fun nativeFree(handle: Long)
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

    fun ask(prompt: String, maxTokens: Int = 160): String {
        if (handle == 0L) return ""
        return runCatching { AiEngine.nativeGenerate(handle, prompt, maxTokens, 0.7f) }.getOrDefault("")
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

    fun chat(user: String, extraContext: String = ""): String {
        val system = if (extraContext.isBlank()) SYSTEM else "$SYSTEM $extraContext"
        return "<|im_start|>system\n$system<|im_end|>\n" +
            "<|im_start|>user\n$user<|im_end|>\n" +
            "<|im_start|>assistant\n"
    }
}
