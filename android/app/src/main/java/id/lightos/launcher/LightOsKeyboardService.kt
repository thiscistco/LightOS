package id.lightos.launcher

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class LightOsKeyboardService : InputMethodService() {

    private var isShift = false
    private var isSymbols = false
    private var rootLayout: LinearLayout? = null

    private val bgBlack = Color.parseColor("#000000")
    private val keyFill = Color.parseColor("#111113")
    private val keyBorder = Color.parseColor("#262629")
    private val keySpecialFill = Color.parseColor("#0B0B0D")
    private val textWhite = Color.parseColor("#F5F5F3")
    private val textGray = Color.parseColor("#9A9A98")

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgBlack)
            val padH = dp(4)
            val padTop = dp(8)
            val padBot = dp(12)
            setPadding(padH, padTop, padH, padBot)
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
        isSymbols = false
        renderKeys()
    }

    private fun renderKeys() {
        val root = rootLayout ?: return
        root.removeAllViews()

        val rows = if (!isSymbols) {
            listOf(
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"),
                listOf("123", ",", " ", ".", "↵")
            )
        } else {
            listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("@", "#", "$", "_", "&", "-", "+", "(", ")"),
                listOf("ABC", "*", "\"", "'", ":", ";", "!", "?", "⌫"),
                listOf("ABC", ",", " ", ".", "↵")
            )
        }

        rows.forEachIndexed { rowIdx, keys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(48)
                ).apply {
                    bottomMargin = dp(5)
                }
                if (rowIdx == 1 && !isSymbols) {
                    setPadding(dp(16), 0, dp(16), 0)
                }
            }

            keys.forEach { rawKey ->
                val isSpecial = rawKey in setOf("⇧", "⌫", "123", "ABC", "↵")
                val isSpace = rawKey == " "
                val label = when {
                    isSpace -> "spasi"
                    !isSpecial && !isSymbols && isShift -> rawKey.uppercase()
                    else -> rawKey
                }

                val weight = when {
                    isSpace -> 4.2f
                    rawKey in setOf("⇧", "⌫", "123", "ABC", "↵") -> 1.45f
                    else -> 1f
                }

                val btn = TextView(this).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setTextColor(if (isSpace || isSpecial) textGray else textWhite)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isSpace) 11f else if (isSpecial) 13f else 18f)
                    background = GradientDrawable().apply {
                        setColor(if (isSpecial) keySpecialFill else keyFill)
                        setStroke(dp(1), if (rawKey == "⇧" && isShift) textWhite else keyBorder)
                        cornerRadius = dp(6).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                        leftMargin = dp(2)
                        rightMargin = dp(2)
                    }
                    setOnClickListener {
                        tick()
                        handleKey(rawKey)
                    }
                }
                rowLayout.addView(btn)
            }
            root.addView(rowLayout)
        }
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "⇧" -> {
                isShift = !isShift
                renderKeys()
            }
            "123" -> {
                isSymbols = true
                renderKeys()
            }
            "ABC" -> {
                isSymbols = false
                renderKeys()
            }
            "⌫" -> {
                ic.deleteSurroundingText(1, 0)
            }
            "↵" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
            " " -> {
                ic.commitText(" ", 1)
            }
            else -> {
                val out = if (!isSymbols && isShift) key.uppercase() else key
                ic.commitText(out, 1)
                if (isShift) {
                    isShift = false
                    renderKeys()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun tick() {
        runCatching {
            val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(12)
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
