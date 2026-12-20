package com.tecladoia.ime

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * TecladoIA: IME con QWERTY, predicción híbrida (diccionario local + IA) y
 * corrección de texto completo con la IA (tecla ✨) + deshacer.
 */
class TecladoIAService : InputMethodService() {

    private lateinit var prefs: Prefs
    private lateinit var predictor: Predictor
    private lateinit var candidateButtons: List<TextView>
    private lateinit var aiKey: TextView
    private lateinit var undoButton: TextView
    private lateinit var statusText: TextView
    private lateinit var keysArea: FrameLayout

    private var showingNumbers = false
    private var shiftOnce = false
    private var capsLock = false
    private var lastShiftTap = 0L
    private var shiftButton: TextView? = null
    private var spaceButton: TextView? = null

    private var buffer = ""
    private var undoOriginal: String? = null
    private var undoApplied: String? = null
    private var correcting = false
    private var currentCandidates: List<String> = emptyList()

    private val handler = Handler(Looper.getMainLooper())
    private var predictRunnable: Runnable? = null
    private var undoHideRunnable: Runnable? = null
    private var statusHideRunnable: Runnable? = null

    private val ic: InputConnection? get() = currentInputConnection

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()

    // MARK: - Vista raíz

    override fun onCreateInputView(): View {
        prefs = Prefs(this)
        predictor = Predictor(this).also { it.setLanguage(prefs.language) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1C1C1E.toInt())
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Barra de candidatos (3 slots + ✨ + deshacer + estado)
        val candidateArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44))
        }

        val candidateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        candidateButtons = (0..2).map { i ->
            TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 17f
                isClickable = true
                background = rounded(0xFF29292B.toInt(), dp(6))
                foreground = ripple()
                setOnClickListener { insertCandidate(i) }
            }
        }
        candidateButtons.forEach { candidateRow.addView(it) }

        aiKey = TextView(this).apply {
            text = "✨"
            layoutParams = LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.MATCH_PARENT)
                .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 22f
            isClickable = true
            background = rounded(0xFF29292B.toInt(), dp(6))
            foreground = ripple()
            setOnClickListener { startCorrection() }
        }
        candidateRow.addView(aiKey)

        undoButton = TextView(this).apply {
            text = "↩  Deshacer"
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
                .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 16f
            isClickable = true
            background = rounded(0xFF0A84FF.toInt(), dp(8))
            foreground = ripple()
            visibility = View.GONE
            setOnClickListener { undoCorrection() }
        }
        candidateRow.addView(undoButton)

        statusText = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 15f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        candidateArea.addView(candidateRow)
        candidateArea.addView(statusText)
        root.addView(candidateArea)

        keysArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rebuildKeys()
        root.addView(keysArea)

        showCandidates(predictor.topWords())
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        resync()
    }

    // MARK: - Filas de teclas

    private fun rebuildKeys() {
        keysArea.removeAllViews()
        shiftButton = null
        spaceButton = null

        val rows: List<List<Triple<String, Float, () -> Unit>>> =
            if (!showingNumbers) abcRows() else numbersRows()

        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
            }
            row.forEach { (label, weight, action) ->
                val key = TextView(this).apply {
                    text = label
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight)
                        .apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    textSize = if (label.length > 1) 15f else 20f
                    isClickable = true
                    background = rounded(0xFF2C2C2E.toInt(), dp(6))
                    foreground = ripple()
                    setOnClickListener { action() }
                }
                rowLayout.addView(key)
                when (label) {
                    "⇧", "⇪" -> shiftButton = key
                    "ES", "EN" -> spaceButton = key
                }
            }
            keysArea.addView(rowLayout)
        }
        updateLangLabel()
    }

    private fun abcRows(): List<List<Triple<String, Float, () -> Unit>>> {
        fun letter(c: Char) = Triple(c.toString(), 1f) { typeLetter(c.toString()) }
        fun symbol(s: String) = Triple(s, 1f) { typeText(s) }
        return listOf(
            "qwertyuiop".map { letter(it) },
            listOf(Triple("⇧", 1.4f) { toggleShift() }) +
                "asdfghjkl".map { letter(it) } +
                listOf(Triple("⌫", 1.4f) { backspace() }),
            "zxcvbnm".map { letter(it) } + listOf(",", ".", "?", "'").map { symbol(it) },
            listOf(
                Triple("123", 1.3f) { showingNumbers = true; rebuildKeys() },
                Triple("🌐", 1.1f) { toggleLanguage() },
                Triple("ES", 4.6f) { typeText(" ") },
                Triple("✨", 1.1f) { startCorrection() },
                Triple("⏎", 1.3f) { typeText("\n") },
            ),
        )
    }

    private fun numbersRows(): List<List<Triple<String, Float, () -> Unit>>> {
        fun symbol(s: String) = Triple(s, 1f) { typeText(s) }
        return listOf(
            "1234567890".map { symbol(it.toString()) },
            "-/:;()\$&@\"".map { symbol(it.toString()) },
            "#%*+=_\\|~`".map { symbol(it.toString()) },
            listOf(
                Triple("ABC", 1.3f) { showingNumbers = false; rebuildKeys() },
                Triple("🌐", 1.1f) { toggleLanguage() },
                Triple(if (prefs.language == "es") "ES" else "EN", 4.6f) { typeText(" ") },
                Triple("✨", 1.1f) { startCorrection() },
                Triple("⏎", 1.3f) { typeText("\n") },
            ),
        )
    }

    // MARK: - Escritura

    private fun typeLetter(base: String) {
        var ch = base
        if (base.length == 1 && base[0].isLowerCase()) {
            if (capsLock) {
                ch = base.uppercase()
            } else if (shiftOnce) {
                ch = base.uppercase()
                shiftOnce = false
                updateShiftVisual()
            }
        }
        typeText(ch)
    }

    private fun typeText(s: String) {
        ic?.commitText(s, 1)
        buffer += s
        onEdited()
    }

    private fun backspace() {
        if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
        ic?.deleteSurroundingText(1, 0)
        onEdited()
    }

    private fun toggleShift() {
        val now = System.currentTimeMillis()
        if (now - lastShiftTap < 280) {
            // Doble toque: mayúsculas fijas
            capsLock = !capsLock
            shiftOnce = false
        } else {
            capsLock = false
            shiftOnce = !shiftOnce
        }
        lastShiftTap = now
        updateShiftVisual()
    }

    private fun updateShiftVisual() {
        shiftButton?.apply {
            text = if (capsLock) "⇪" else "⇧"
            background = rounded(
                if (capsLock || shiftOnce) 0xFF0A84FF.toInt() else 0xFF2C2C2E.toInt(),
                dp(6)
            )
        }
    }

    private fun toggleLanguage() {
        prefs.language = if (prefs.language == "es") "en" else "es"
        predictor.setLanguage(prefs.language)
        updateLangLabel()
        showCandidates(predictor.topWords())
        schedulePrediction()
    }

    private fun updateLangLabel() {
        spaceButton?.text = if (prefs.language == "es") "ES" else "EN"
    }

    // MARK: - Buffer y predicción

    /** Vuelve a sincronizar el buffer si el cursor se movió o el texto cambió. */
    private fun resync() {
        val before = ic?.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
        if (buffer.isEmpty() || !before.endsWith(buffer)) buffer = before
    }

    private fun currentWord(): String {
        val cut = maxOf(buffer.lastIndexOf(' '), buffer.lastIndexOf('\n'))
        return if (cut >= 0) buffer.substring(cut + 1) else buffer
    }

    private fun onEdited() {
        updateLocalCandidates()
        schedulePrediction()
    }

    private fun updateLocalCandidates() {
        val w = currentWord()
        val list = if (w.length >= 2) {
            val comps = predictor.completions(w)
            if (comps.isNotEmpty()) comps else predictor.topWords()
        } else {
            predictor.topWords()
        }
        showCandidates(list)
    }

    /** Predicción por IA con debounce de 550 ms tras la última tecla. */
    private fun schedulePrediction() {
        predictRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            val tail = if (buffer.length > 80) buffer.substring(buffer.length - 80) else buffer
            if (tail.isBlank()) return@Runnable
            Thread {
                val word = runCatching { AiClient.predictNextWord(prefs, tail) }.getOrNull() ?: return@Thread
                handler.post {
                    val local = currentWord().let { w ->
                        if (w.length >= 2) predictor.completions(w) else predictor.topWords()
                    }
                    val list = ArrayList<String>(3)
                    if (word.isNotBlank()) list.add(word)
                    for (c in local) {
                        if (list.size >= 3) break
                        if (!list.contains(c)) list.add(c)
                    }
                    showCandidates(list)
                }
            }.start()
        }
        predictRunnable = r
        handler.postDelayed(r, 550)
    }

    private fun showCandidates(words: List<String>) {
        currentCandidates = words
        undoHideRunnable?.let { handler.removeCallbacks(it) }
        undoButton.visibility = View.GONE
        candidateButtons.forEachIndexed { i, tv ->
            val w = words.getOrNull(i)
            tv.text = w.orEmpty()
            tv.visibility = if (w != null) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun insertCandidate(i: Int) {
        val word = currentCandidates.getOrNull(i) ?: return
        val w = currentWord()
        val keep = if (w.length >= 2) w.length else 0
        repeat(keep) {
            ic?.deleteSurroundingText(1, 0)
            if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
        }
        typeText("$word ")
    }

    // MARK: - Corrección con IA

    private fun correctionSource(): String {
        val before = ic?.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
        return when {
            buffer.isNotEmpty() && buffer.length >= before.length -> buffer
            before.isEmpty() -> buffer
            else -> before
        }
    }

    private fun startCorrection() {
        if (correcting) return
        val text = correctionSource()
        if (text.isBlank()) {
            flash("Escribe algo primero")
            return
        }
        correcting = true
        flash("Corrigiendo…", sticky = true)
        Thread {
            val result = runCatching { AiClient.correct(prefs, text) }
            handler.post {
                correcting = false
                result.onSuccess { corrected ->
                    hideStatus()
                    if (corrected == text) {
                        flash("Sin cambios")
                        return@onSuccess
                    }
                    val n = text.length
                    repeat(n) { ic?.deleteSurroundingText(1, 0) }
                    ic?.commitText(corrected, 1)
                    buffer = corrected
                    undoOriginal = text
                    undoApplied = corrected
                    showUndo()
                }.onFailure {
                    hideStatus()
                    flash("Error: ${(it.message ?: "fallo").take(50)}")
                }
            }
        }.start()
    }

    private fun showUndo() {
        candidateButtons.forEach { it.visibility = View.INVISIBLE }
        undoButton.visibility = View.VISIBLE
        undoHideRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable { hideUndo() }
        undoHideRunnable = r
        handler.postDelayed(r, 8000)
    }

    private fun hideUndo() {
        undoButton.visibility = View.GONE
        candidateButtons.forEachIndexed { i, tv ->
            tv.visibility = if (i < currentCandidates.size) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun undoCorrection() {
        val applied = undoApplied ?: return
        val original = undoOriginal ?: return
        repeat(applied.length) { ic?.deleteSurroundingText(1, 0) }
        ic?.commitText(original, 1)
        buffer = original
        undoApplied = null
        undoOriginal = null
        hideUndo()
        updateLocalCandidates()
    }

    // MARK: - Estado

    private fun flash(msg: String, sticky: Boolean = false) {
        statusHideRunnable?.let { handler.removeCallbacks(it) }
        statusText.text = msg
        statusText.visibility = if (msg.isEmpty()) View.GONE else View.VISIBLE
        if (!sticky && msg.isNotEmpty()) {
            val r = Runnable { statusText.visibility = View.GONE }
            statusHideRunnable = r
            handler.postDelayed(r, 1800)
        }
    }

    private fun hideStatus() {
        statusText.visibility = View.GONE
    }

    // MARK: - Estilos

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = radius.toFloat()
            setColor(color)
        }

    private fun ripple(): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, null)
}
