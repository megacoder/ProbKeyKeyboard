package com.probkey.ime.service

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.probkey.ime.R
import com.probkey.ime.model.KeyboardConfig
import com.probkey.ime.model.KeyboardSettings
import com.probkey.ime.model.NextLetterPredictor
import com.probkey.ime.model.PredictionResult
import com.probkey.ime.ui.SettingsActivity
import com.probkey.ime.view.AdaptiveKeyboardView
import com.probkey.ime.view.CandidateBarHelper
import com.probkey.ime.view.KeyboardPalette

/**
 * System Android InputMethodService powering ProbKey Adaptive Keyboard.
 * Continuously observes text before the cursor, computes next-letter probabilities and
 * multi-candidate spellings via [NextLetterPredictor], and animates [AdaptiveKeyboardView].
 */
class ProbKeyImeService : InputMethodService(),
    AdaptiveKeyboardView.KeyboardListener,
    SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var settings: KeyboardSettings
    private lateinit var predictor: NextLetterPredictor
    private var config: KeyboardConfig = KeyboardConfig()

    private var keyboardRoot: View? = null
    private var candidateStrip: View? = null
    private var candidateScroll: HorizontalScrollView? = null
    private var candidateContainer: LinearLayout? = null
    private var settingsButton: TextView? = null
    private var keyboardView: AdaptiveKeyboardView? = null

    private var lastPrediction: PredictionResult? = null
    private var currentImeAction: Int = EditorInfo.IME_ACTION_NONE
    private var isMultiLineField: Boolean = false
    private var wantsSentenceCaps: Boolean = false

    override fun onCreate() {
        super.onCreate()
        settings = KeyboardSettings(this)
        config = settings.loadConfig()
        settings.registerListener(this)
        predictor = buildPredictor()
    }

    override fun onDestroy() {
        settings.unregisterListener(this)
        super.onDestroy()
    }

    private fun buildPredictor(): NextLetterPredictor {
        val engine = NextLetterPredictor()
        resources.openRawResource(R.raw.words_en).use { stream ->
            engine.loadFromStream(stream)
        }
        if (config.learnFromTyping) {
            for ((word, count) in settings.loadLearnedWords()) {
                engine.learnWord(word, count)
            }
        }
        return engine
    }

    override fun onCreateInputView(): View {
        val root = layoutInflater.inflate(R.layout.keyboard_container, null)
        keyboardRoot = root.findViewById(R.id.keyboard_root)
        candidateStrip = root.findViewById(R.id.candidate_strip)
        candidateScroll = root.findViewById(R.id.candidate_scroll)
        candidateContainer = root.findViewById(R.id.candidate_container)
        settingsButton = root.findViewById<TextView>(R.id.btn_open_settings).apply {
            setOnClickListener { openSettingsPage() }
        }
        keyboardView = root.findViewById<AdaptiveKeyboardView>(R.id.adaptive_keyboard_view).apply {
            listener = this@ProbKeyImeService
            applyConfig(config)
        }
        applyStripPalette()
        refreshPredictions()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        config = settings.loadConfig()
        keyboardView?.applyConfig(config)
        applyStripPalette()

        val inputType = info?.inputType ?: 0
        isMultiLineField = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        wantsSentenceCaps = (inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0 ||
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT

        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        currentImeAction = if (noEnterAction || isMultiLineField) {
            EditorInfo.IME_ACTION_NONE
        } else {
            action
        }
        keyboardView?.setImeAction(currentImeAction)

        refreshPredictions()
        updateAutoCapitalization()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        refreshPredictions()
        updateAutoCapitalization()
    }

    override fun onCharacter(char: Char) {
        val ic = currentInputConnection ?: return
        if (!char.isLetter()) {
            maybeLearnPrecedingWord()
        }
        ic.commitText(char.toString(), 1)
        refreshPredictions()
        if (!char.isLetter()) {
            updateAutoCapitalization()
        }
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        maybeLearnPrecedingWord()
        ic.commitText(" ", 1)
        refreshPredictions()
        updateAutoCapitalization()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        refreshPredictions()
        updateAutoCapitalization()
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        maybeLearnPrecedingWord()
        when (currentImeAction) {
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_DONE -> {
                ic.performEditorAction(currentImeAction)
            }
            else -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }
        refreshPredictions()
        updateAutoCapitalization()
    }

    private fun onCandidateClicked(chosen: String) {
        val ic = currentInputConnection ?: return
        keyboardView?.playCandidateFeedback()

        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val rawPrefix = extractRawPrefix(before)
        val formatted = when {
            rawPrefix.isNotEmpty() && rawPrefix.length > 1 && rawPrefix.all { it.isUpperCase() } ->
                chosen.uppercase()
            rawPrefix.isNotEmpty() && rawPrefix[0].isUpperCase() ->
                chosen.replaceFirstChar { it.uppercaseChar() }
            rawPrefix.isEmpty() && keyboardView?.getShiftState() != AdaptiveKeyboardView.ShiftState.OFF ->
                chosen.replaceFirstChar { it.uppercaseChar() }
            else -> chosen
        }

        ic.beginBatchEdit()
        if (rawPrefix.isNotEmpty()) {
            ic.deleteSurroundingText(rawPrefix.length, 0)
        }
        ic.commitText("$formatted ", 1)
        ic.endBatchEdit()

        if (config.learnFromTyping) {
            predictor.learnWord(chosen)
            settings.recordLearnedWord(chosen)
        }
        refreshPredictions()
        updateAutoCapitalization()
    }

    private fun openSettingsPage() {
        val intent = Intent(this, SettingsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun maybeLearnPrecedingWord() {
        if (!config.learnFromTyping) return
        val before = currentInputConnection?.getTextBeforeCursor(32, 0) ?: return
        val word = NextLetterPredictor.extractCurrentPrefix(before)
        if (word.length >= 2) {
            predictor.learnWord(word)
            settings.recordLearnedWord(word)
        }
    }

    private fun refreshPredictions() {
        val before = currentInputConnection?.getTextBeforeCursor(32, 0) ?: ""
        val result = predictor.predict(before, maxCandidates = NextLetterPredictor.MAX_SUGGESTIONS)
        lastPrediction = result
        keyboardView?.updatePrediction(result)
        updateCandidateBar(result)
    }

    private fun updateCandidateBar(result: PredictionResult) {
        val container = candidateContainer ?: return
        val palette = keyboardView?.getCurrentPalette()
            ?: KeyboardPalette.resolve(this, config.colorTheme)
        CandidateBarHelper.renderCandidates(
            context = this,
            container = container,
            words = result.topWords,
            palette = palette,
            onCandidateClick = { word -> onCandidateClicked(word) }
        )
        candidateScroll?.scrollTo(0, 0)
    }

    private fun applyStripPalette() {
        val palette = keyboardView?.getCurrentPalette()
            ?: KeyboardPalette.resolve(this, config.colorTheme)
        keyboardRoot?.setBackgroundColor(palette.background)
        candidateStrip?.setBackgroundColor(palette.stripBackground)
        settingsButton?.let { btn ->
            btn.setTextColor(palette.candidateChipText)
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 12f, resources.displayMetrics
                )
                setColor(palette.candidateChipBg)
                setStroke(1, palette.candidateChipStroke)
            }
        }
    }

    private fun updateAutoCapitalization() {
        val view = keyboardView ?: return
        if (view.getShiftState() == AdaptiveKeyboardView.ShiftState.CAPS_LOCK) return
        if (!wantsSentenceCaps) return

        val before = currentInputConnection?.getTextBeforeCursor(16, 0)?.toString().orEmpty()
        val trimmed = before.trimEnd()
        val shouldCap = before.isEmpty() ||
            before.endsWith("\n") ||
            (trimmed.isNotEmpty() &&
                (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")) &&
                before.length > trimmed.length)

        view.setShiftState(
            if (shouldCap) AdaptiveKeyboardView.ShiftState.SHIFTED
            else AdaptiveKeyboardView.ShiftState.OFF
        )
    }

    private fun extractRawPrefix(textBeforeCursor: String): String {
        var start = textBeforeCursor.length
        while (start > 0 && textBeforeCursor[start - 1].isLetter()) {
            start--
        }
        return textBeforeCursor.substring(start)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        config = settings.loadConfig()
        if (key == KeyboardSettings.KEY_LEARNED_WORDS || key == KeyboardSettings.KEY_LEARN_FROM_TYPING) {
            predictor = buildPredictor()
        }
        keyboardView?.applyConfig(config)
        applyStripPalette()
        refreshPredictions()
    }
}
