package id.lightos.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

class LightOsKeyboardService : InputMethodService() {

    private data class KeySpec(
        val main: String,
        val label: String? = null,
        val tl: String? = null,
        val tr: String? = null,
        val bl: String? = null,
        val br: String? = null,
        val weight: Float = 1f,
        val special: Boolean = false
    )

    private var isShift = false
    private var isListening = false
    private var lastSpaceMs = 0L
    private var rootLayout: LinearLayout? = null
    private var voicePill: TextView? = null
    private var suggestionRow: LinearLayout? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private val idWords = listOf(
        "saya", "kamu", "aku", "kita", "kami", "mereka", "yang", "dan", "tidak", "bukan",
        "bisa", "untuk", "dengan", "akan", "sudah", "belum", "juga", "dari", "dalam", "ada",
        "atau", "kalau", "karena", "jadi", "harus", "mau", "tahu", "bagaimana", "tolong", "terima",
        "kasih", "selamat", "pagi", "siang", "sore", "malam", "besok", "hari", "sekarang", "nanti",
        "lagi", "sampai", "ketemu", "meeting", "kerja", "kantor", "rumah", "makan", "minum", "kopi",
        "waktu", "cepat", "pelan", "baik", "bagus", "oke", "siap", "mohon", "maaf", "tunggu",
        "sebentar", "catat", "catatan", "pesan", "telepon", "kirim", "buka", "tutup", "cari", "simpan",
        "hapus", "ubah", "baru", "lama", "besar", "kecil", "banyak", "sedikit", "semua", "saja",
        "masih", "sangat", "banget", "sekali", "dulu", "tadi", "kemarin", "minggu", "bulan", "tahun",
        "depan", "jalan", "berangkat", "pulang", "sampai", "dimana", "kapan", "siapa", "apa", "kenapa",
        "berapa", "bantu", "coba", "langsung", "benar", "salah", "penting", "jangan", "perlu", "boleh",
        "bisa", "lihat", "dengar", "baca", "tulis", "kirim", "terlalu", "sudah", "sedang", "mulai",
        "selesai", "lanjut", "berhenti", "istirahat", "tidur", "bangun", "beli", "bayar", "uang", "harga",
        "toko", "pasar", "nomor", "alamat", "jadwal", "alarm", "timer", "pengingat", "agenda", "tugas"
    ).distinct()

    private val userFreq by lazy {
        getSharedPreferences("lightos_kb_freq", MODE_PRIVATE)
    }

    private fun learnWord(word: String) {
        val w = word.lowercase().trim()
        if (w.length < 3 || !w.all { it.isLetter() }) return
        val next = userFreq.getInt(w, 0) + 1
        userFreq.edit().putInt(w, next).apply()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val repeatDeleteRunnable = object : Runnable {
        override fun run() {
            currentInputConnection?.deleteSurroundingText(1, 0)
            tick(6)
            handler.postDelayed(this, 65L)
        }
    }

    private val bgBlack = Color.parseColor("#000000")
    private val keyFill = Color.parseColor("#0A0A0C")
    private val keyBorder = Color.parseColor("#232327")
    private val keySpecialFill = Color.parseColor("#070708")
    private val textWhite = Color.parseColor("#F5F5F3")
    private val textGray = Color.parseColor("#9A9A98")
    private val textCorner = Color.parseColor("#6A6A6E")

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgBlack)
            setPadding(dp(4), dp(6), dp(4), dp(12))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        rootLayout = root
        renderKeys()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        isShift = false
        renderKeys()
    }

    override fun onDestroy() {
        handler.removeCallbacks(repeatDeleteRunnable)
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    private fun renderKeys() {
        val root = rootLayout ?: return
        root.removeAllViews()

        // Top bar: Wispr-style Voice Dictation + Quick Keyboard Switcher (compact)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(28)
            ).apply {
                bottomMargin = dp(4)
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        }

        val pill = TextView(this).apply {
            text = if (isListening) "● MENDENGARKAN..." else "● DICTATE (ID)"
            gravity = Gravity.CENTER
            setTextColor(if (isListening) bgBlack else textWhite)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = android.graphics.Typeface.MONOSPACE
            background = GradientDrawable().apply {
                setColor(if (isListening) textWhite else Color.parseColor("#0E0E10"))
                setStroke(dp(1), if (isListening) textWhite else Color.parseColor("#26262A"))
                cornerRadius = dp(99).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                rightMargin = dp(6)
            }
            setOnClickListener {
                tick()
                toggleDictation()
            }
        }
        voicePill = pill
        topBar.addView(pill)

        val sugRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                rightMargin = dp(6)
            }
        }
        suggestionRow = sugRow
        topBar.addView(sugRow)

        val switchBtn = TextView(this).apply {
            text = "⌨"
            gravity = Gravity.CENTER
            setTextColor(textGray)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0C0C0E"))
                setStroke(dp(1), Color.parseColor("#242428"))
                cornerRadius = dp(99).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            setOnClickListener {
                tick()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }
        }
        topBar.addView(switchBtn)
        root.addView(topBar)

        // Unexpected Keyboard-style rows (number row + corner swipe symbols)
        val rows = listOf(
            listOf(
                KeySpec("1", br = "!"), KeySpec("2", br = "@"), KeySpec("3", br = "#"),
                KeySpec("4", br = "$"), KeySpec("5", br = "%"), KeySpec("6", br = "^"),
                KeySpec("7", br = "&"), KeySpec("8", br = "*"), KeySpec("9", br = "("),
                KeySpec("0", br = ")")
            ),
            listOf(
                KeySpec("q", tr = "~"), KeySpec("w", tl = "`"), KeySpec("e", tr = "é"),
                KeySpec("r"), KeySpec("t"), KeySpec("y"), KeySpec("u"),
                KeySpec("i"), KeySpec("o"), KeySpec("p")
            ),
            listOf(
                KeySpec("a", bl = "€"), KeySpec("s"), KeySpec("d"), KeySpec("f"),
                KeySpec("g", tr = "-"), KeySpec("h", tr = "="),
                KeySpec("j", bl = "{", br = "}"), KeySpec("k", bl = "[", br = "]"),
                KeySpec("l", tr = "|", br = "\\")
            ),
            listOf(
                KeySpec("⇧", weight = 1.45f, special = true),
                KeySpec("z"), KeySpec("x"),
                KeySpec("c", bl = ".", tr = "<"),
                KeySpec("v", bl = ",", tr = ">"),
                KeySpec("b", tr = "?", bl = "/"),
                KeySpec("n", tr = ":", bl = ";"),
                KeySpec("m", tr = "\"", bl = "'"),
                KeySpec("⌫", weight = 1.45f, special = true)
            ),
            listOf(
                KeySpec("←", special = true),
                KeySpec("→", special = true),
                KeySpec(" ", label = "spasi", weight = 4.2f),
                KeySpec(".", special = true),
                KeySpec("↵", weight = 1.45f, special = true)
            )
        )

        rows.forEach { keys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(38)
                ).apply {
                    bottomMargin = dp(3)
                }
            }
            keys.forEach { spec ->
                rowLayout.addView(buildKeyView(spec))
            }
            root.addView(rowLayout)
        }
    }

    private fun buildKeyView(spec: KeySpec): View {
        val frame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(if (spec.special) keySpecialFill else keyFill)
                setStroke(dp(1), if (spec.main == "⇧" && isShift) textWhite else keyBorder)
                cornerRadius = dp(5).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, spec.weight).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        }

        val mainLabel = when {
            spec.label != null -> spec.label
            !spec.special && isShift && spec.main.length == 1 -> spec.main.uppercase()
            else -> spec.main
        }

        val mainTv = TextView(this).apply {
            text = mainLabel
            gravity = Gravity.CENTER
            setTextColor(if (spec.special || spec.main == " ") textGray else textWhite)
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                when {
                    spec.main == " " -> 11f
                    spec.special -> 13f
                    else -> 17f
                }
            )
        }
        frame.addView(mainTv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        fun addCorner(txt: String?, gravity: Int) {
            if (txt == null) return
            val tv = TextView(this).apply {
                text = txt
                setTextColor(textCorner)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                typeface = android.graphics.Typeface.MONOSPACE
                setPadding(dp(3), dp(1), dp(3), dp(1))
            }
            frame.addView(tv, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                gravity
            ))
        }
        addCorner(spec.tl, Gravity.TOP or Gravity.START)
        addCorner(spec.tr, Gravity.TOP or Gravity.END)
        addCorner(spec.bl, Gravity.BOTTOM or Gravity.START)
        addCorner(spec.br, Gravity.BOTTOM or Gravity.END)

        var downX = 0f
        var downY = 0f
        val swipeThreshold = dp(20).toFloat()

        frame.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    if (spec.main == "⌫") {
                        currentInputConnection?.deleteSurroundingText(1, 0)
                        tick()
                        handler.postDelayed(repeatDeleteRunnable, 350L)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (spec.main == "⌫") {
                        handler.removeCallbacks(repeatDeleteRunnable)
                        return@setOnTouchListener true
                    }
                    val dx = event.x - downX
                    val dy = event.y - downY
                    tick()
                    if (hypot(dx, dy) > swipeThreshold) {
                        val corner = when {
                            dx < 0 && dy < 0 -> spec.tl
                            dx > 0 && dy < 0 -> spec.tr
                            dx < 0 && dy > 0 -> spec.bl
                            dx > 0 && dy > 0 -> spec.br
                            else -> null
                        }
                        if (corner != null) {
                            currentInputConnection?.commitText(corner, 1)
                            return@setOnTouchListener true
                        }
                    }
                    handleTap(spec.main)
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(repeatDeleteRunnable)
                    true
                }
                else -> false
            }
        }
        return frame
    }

    private fun handleTap(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "⇧" -> {
                isShift = !isShift
                renderKeys()
            }
            "↵" -> {
                val word = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty().takeLastWhile { it.isLetter() }
                if (word.isNotEmpty()) learnWord(word)
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
            "←" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT))
            }
            "→" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
            }
            " " -> {
                val word = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty().takeLastWhile { it.isLetter() }
                if (word.isNotEmpty()) learnWord(word)
                val now = System.currentTimeMillis()
                if (now - lastSpaceMs < 300L) {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                } else {
                    ic.commitText(" ", 1)
                }
                lastSpaceMs = now
            }
            else -> {
                val out = if (isShift && key.length == 1) key.uppercase() else key
                ic.commitText(out, 1)
                if (isShift) {
                    isShift = false
                    renderKeys()
                }
            }
        }
        updateSuggestions()
    }

    private fun updateSuggestions() {
        val ic = currentInputConnection ?: return
        val row = suggestionRow ?: return
        val pill = voicePill ?: return
        if (isListening) {
            row.visibility = View.GONE
            pill.visibility = View.VISIBLE
            return
        }
        val before = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty()
        val token = before.takeLastWhile { it.isLetter() }
        if (token.isEmpty()) {
            row.visibility = View.GONE
            pill.visibility = View.VISIBLE
            return
        }
        val lowerToken = token.lowercase()
        val learnedMatches = userFreq.all.keys
            .filter { it.startsWith(lowerToken) && it != lowerToken }
        val matches = (learnedMatches + idWords.filter { it.startsWith(lowerToken) && it != lowerToken })
            .distinct()
            .sortedByDescending { userFreq.getInt(it, 0) }
            .take(3)
        if (matches.isEmpty()) {
            row.visibility = View.GONE
            pill.visibility = View.VISIBLE
            return
        }
        pill.visibility = View.GONE
        row.visibility = View.VISIBLE
        row.removeAllViews()
        matches.forEach { word ->
            val tv = TextView(this).apply {
                text = word
                gravity = Gravity.CENTER
                setTextColor(textGray)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    tick()
                    learnWord(word)
                    ic.deleteSurroundingText(token.length, 0)
                    ic.commitText("$word ", 1)
                    updateSuggestions()
                }
            }
            row.addView(tv)
        }
    }

    private fun toggleDictation() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        if (isListening) {
            speechRecognizer?.stopListening()
            isListening = false
            updateVoicePill()
            return
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { isListening = true; updateVoicePill() }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { isListening = false; updateVoicePill() }
                    override fun onError(error: Int) { isListening = false; updateVoicePill() }
                    override fun onResults(results: Bundle?) {
                        isListening = false
                        updateVoicePill()
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!text.isNullOrBlank()) {
                            val formatted = text.replaceFirstChar { it.uppercase() } + " "
                            currentInputConnection?.commitText(formatted, 1)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun updateVoicePill() {
        voicePill?.apply {
            text = if (isListening) "● MENDENGARKAN..." else "● DICTATE (ID)"
            setTextColor(if (isListening) bgBlack else textWhite)
            background = GradientDrawable().apply {
                setColor(if (isListening) textWhite else Color.parseColor("#0E0E10"))
                setStroke(dp(1), if (isListening) textWhite else Color.parseColor("#26262A"))
                cornerRadius = dp(99).toFloat()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun tick(ms: Long = 10L) {
        runCatching {
            val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(ms)
            }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
