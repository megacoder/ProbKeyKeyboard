package com.probkey.ime.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.probkey.ime.R
import com.probkey.ime.model.KeyboardSettings
import com.probkey.ime.model.NextLetterPredictor
import com.probkey.ime.view.AdaptiveKeyboardView
import com.probkey.ime.view.CandidateBarHelper

/**
 * Companion onboarding & live interactive sandbox screen for ProbKey IME.
 * Includes a clickable multi-candidate probability word strip above the embedded keyboard
 * and direct access to [SettingsActivity].
 */
class MainActivity : AppCompatActivity() {

    private lateinit var settings: KeyboardSettings
    private lateinit var previewPredictor: NextLetterPredictor

    private lateinit var tvEnableStatus: TextView
    private lateinit var tvActiveStatus: TextView
    private lateinit var etSandbox: EditText
    private lateinit var tvTopPredictions: TextView
    private lateinit var previewCandidateStrip: View
    private lateinit var previewCandidateScroll: HorizontalScrollView
    private lateinit var previewCandidateContainer: LinearLayout
    private lateinit var previewKeyboard: AdaptiveKeyboardView
    private lateinit var switchMorphEnabled: SwitchMaterial
    private lateinit var seekIntensity: SeekBar
    private lateinit var tvIntensityValue: TextView
    private lateinit var seekMorph: SeekBar
    private lateinit var tvMorphValue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        settings = KeyboardSettings(this)
        previewPredictor = createPreviewPredictor()

        bindViews()
        syncSettingsToUi()
        wireInteractions()
        updatePreviewFromSandbox()
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatusBadges()
        syncSettingsToUi()
        updatePreviewFromSandbox()
    }

    private fun createPreviewPredictor(): NextLetterPredictor {
        val engine = NextLetterPredictor()
        resources.openRawResource(R.raw.words_en).use { stream ->
            engine.loadFromStream(stream)
        }
        for ((word, count) in settings.loadLearnedWords()) {
            engine.learnWord(word, count)
        }
        return engine
    }

    private fun bindViews() {
        tvEnableStatus = findViewById(R.id.tv_enable_status)
        tvActiveStatus = findViewById(R.id.tv_active_status)
        etSandbox = findViewById(R.id.et_sandbox)
        tvTopPredictions = findViewById(R.id.tv_top_predictions)
        previewCandidateStrip = findViewById(R.id.preview_candidate_strip)
        previewCandidateScroll = findViewById(R.id.preview_candidate_scroll)
        previewCandidateContainer = findViewById(R.id.preview_candidate_container)
        previewKeyboard = findViewById(R.id.preview_keyboard_view)
        switchMorphEnabled = findViewById(R.id.switch_morph_enabled)
        seekIntensity = findViewById(R.id.seek_intensity)
        tvIntensityValue = findViewById(R.id.tv_intensity_value)
        seekMorph = findViewById(R.id.seek_morph)
        tvMorphValue = findViewById(R.id.tv_morph_value)
    }

    private fun syncSettingsToUi() {
        val cfg = settings.loadConfig()
        switchMorphEnabled.isChecked = cfg.keytopMorphingEnabled
        updateSliderEnabledState(cfg.keytopMorphingEnabled)

        val pct = (cfg.intensity * 100f).toInt().coerceIn(0, 100)
        seekIntensity.progress = pct
        tvIntensityValue.text = "$pct%"

        val morphPct = (cfg.morphDistortion * 100f).toInt().coerceIn(0, 100)
        seekMorph.progress = morphPct
        tvMorphValue.text = "$morphPct%"

        previewKeyboard.applyConfig(cfg)
        previewCandidateStrip.setBackgroundColor(previewKeyboard.getCurrentPalette().stripBackground)
    }

    private fun updateSliderEnabledState(enabled: Boolean) {
        val alpha = if (enabled) 1f else 0.45f
        seekIntensity.isEnabled = enabled
        seekIntensity.alpha = alpha
        seekMorph.isEnabled = enabled
        seekMorph.alpha = alpha
    }

    private fun wireInteractions() {
        val openSettings = View.OnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btn_open_settings_page).setOnClickListener(openSettings)
        findViewById<MaterialButton>(R.id.btn_more_settings).setOnClickListener(openSettings)

        findViewById<MaterialButton>(R.id.btn_enable_ime).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<MaterialButton>(R.id.btn_select_ime).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<MaterialButton>(R.id.btn_clear_sandbox).setOnClickListener {
            etSandbox.setText("")
            previewKeyboard.setShiftState(AdaptiveKeyboardView.ShiftState.SHIFTED)
            updatePreviewFromSandbox()
        }

        etSandbox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                updatePreviewFromSandbox()
            }
        })

        previewKeyboard.listener = object : AdaptiveKeyboardView.KeyboardListener {
            override fun onCharacter(char: Char) {
                insertIntoSandbox(char.toString())
            }

            override fun onSpace() {
                val word = NextLetterPredictor.extractCurrentPrefix(currentSandboxTextBeforeCursor())
                if (word.length >= 2 && settings.loadConfig().learnFromTyping) {
                    previewPredictor.learnWord(word)
                }
                insertIntoSandbox(" ")
            }

            override fun onBackspace() {
                val editable = etSandbox.text ?: return
                val start = etSandbox.selectionStart.coerceAtLeast(0)
                val end = etSandbox.selectionEnd.coerceAtLeast(0)
                if (start != end) {
                    editable.delete(minOf(start, end), maxOf(start, end))
                } else if (start > 0) {
                    editable.delete(start - 1, start)
                }
            }

            override fun onEnter() {
                insertIntoSandbox("\n")
            }
        }

        switchMorphEnabled.setOnCheckedChangeListener { _, isChecked ->
            settings.setKeytopMorphingEnabled(isChecked)
            updateSliderEnabledState(isChecked)
            previewKeyboard.applyConfig(settings.loadConfig())
        }

        seekIntensity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvIntensityValue.text = "$progress%"
                if (fromUser) {
                    settings.setIntensity(progress / 100f)
                    previewKeyboard.applyConfig(settings.loadConfig())
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        seekMorph.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvMorphValue.text = "$progress%"
                if (fromUser) {
                    settings.setMorphDistortion(progress / 100f)
                    previewKeyboard.applyConfig(settings.loadConfig())
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun onSandboxCandidateClicked(chosen: String) {
        val editable = etSandbox.text ?: return
        previewKeyboard.playCandidateFeedback()

        val cursor = etSandbox.selectionStart.coerceIn(0, editable.length)
        val before = editable.substring(0, cursor)
        var prefixStart = before.length
        while (prefixStart > 0 && before[prefixStart - 1].isLetter()) {
            prefixStart--
        }
        val rawPrefix = before.substring(prefixStart)
        val formatted = when {
            rawPrefix.isNotEmpty() && rawPrefix.length > 1 && rawPrefix.all { it.isUpperCase() } ->
                chosen.uppercase()
            rawPrefix.isNotEmpty() && rawPrefix[0].isUpperCase() ->
                chosen.replaceFirstChar { it.uppercaseChar() }
            rawPrefix.isEmpty() && previewKeyboard.getShiftState() != AdaptiveKeyboardView.ShiftState.OFF ->
                chosen.replaceFirstChar { it.uppercaseChar() }
            else -> chosen
        }

        editable.replace(prefixStart, cursor, "$formatted ")
        etSandbox.setSelection((prefixStart + formatted.length + 1).coerceAtMost(editable.length))

        if (settings.loadConfig().learnFromTyping) {
            previewPredictor.learnWord(chosen)
        }
        if (previewKeyboard.getShiftState() == AdaptiveKeyboardView.ShiftState.SHIFTED) {
            previewKeyboard.setShiftState(AdaptiveKeyboardView.ShiftState.OFF)
        }
        updatePreviewFromSandbox()
    }

    private fun insertIntoSandbox(text: String) {
        val editable = etSandbox.text ?: return
        val start = etSandbox.selectionStart.coerceIn(0, editable.length)
        val end = etSandbox.selectionEnd.coerceIn(0, editable.length)
        editable.replace(minOf(start, end), maxOf(start, end), text)
    }

    private fun currentSandboxTextBeforeCursor(): String {
        val full = etSandbox.text?.toString().orEmpty()
        val cursor = etSandbox.selectionStart.coerceIn(0, full.length)
        return full.substring(0, cursor)
    }

    private fun updatePreviewFromSandbox() {
        val before = currentSandboxTextBeforeCursor()
        val prediction = previewPredictor.predict(before, maxCandidates = NextLetterPredictor.MAX_SUGGESTIONS)
        previewKeyboard.updatePrediction(prediction)

        val palette = previewKeyboard.getCurrentPalette()
        previewCandidateStrip.setBackgroundColor(palette.stripBackground)
        CandidateBarHelper.renderCandidates(
            context = this,
            container = previewCandidateContainer,
            words = prediction.topWords,
            palette = palette,
            onCandidateClick = { word -> onSandboxCandidateClicked(word) }
        )
        previewCandidateScroll.scrollTo(0, 0)

        val top5 = (0 until 26)
            .sortedByDescending { prediction.letterProbabilities[it] }
            .take(5)
            .joinToString("  •  ") { idx ->
                val ch = ('A' + idx)
                val pct = (prediction.letterProbabilities[idx] * 100f).toInt()
                "$ch $pct%"
            }
        val contextLabel = if (prediction.currentPrefix.isEmpty()) "Start of word" else "\"${prediction.currentPrefix}\""
        tvTopPredictions.text = "Next after $contextLabel:  $top5"
    }

    private fun refreshImeStatusBadges() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isActive = defaultIme.startsWith("$packageName/")

        tvEnableStatus.text = getString(if (isEnabled) R.string.status_enabled else R.string.status_disabled)
        tvEnableStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isEnabled) R.color.brand_primary else R.color.text_secondary
            )
        )

        tvActiveStatus.text = getString(if (isActive) R.string.status_active else R.string.status_inactive)
        tvActiveStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isActive) R.color.brand_primary else R.color.text_secondary
            )
        )
    }
}
