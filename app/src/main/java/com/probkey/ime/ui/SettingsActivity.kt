package com.probkey.ime.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.probkey.ime.R
import com.probkey.ime.model.CharacterSet
import com.probkey.ime.model.HapticStrength
import com.probkey.ime.model.KeySoundStyle
import com.probkey.ime.model.KeyTopStyle
import com.probkey.ime.model.KeyboardColorTheme
import com.probkey.ime.model.KeyboardSettings
import com.probkey.ime.model.NextLetterPredictor
import com.probkey.ime.model.ScalingMode
import com.probkey.ime.view.AdaptiveKeyboardView
import com.probkey.ime.view.KeyboardPalette

/**
 * Dedicated Settings page for configuring ProbKey Keyboard:
 * - Color Theme selection
 * - Key Top style
 * - Latin-1 vs ISO-8859-15 character set
 * - Adaptive scaling mode, icon intensity, and character morphing distortion
 * - Classical keypress sounds and haptic feedback strength
 * - Probability badges, adaptive touch bias, and vocabulary learning
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: KeyboardSettings
    private lateinit var previewPredictor: NextLetterPredictor
    private lateinit var previewKeyboard: AdaptiveKeyboardView

    private lateinit var colorThemeContainer: LinearLayout
    private lateinit var rgKeyTopStyle: RadioGroup
    private lateinit var rgCharacterSet: RadioGroup
    private lateinit var switchMorphEnabled: SwitchMaterial
    private lateinit var rgScalingMode: RadioGroup
    private lateinit var seekIntensity: SeekBar
    private lateinit var tvIntensityValue: TextView
    private lateinit var seekMorph: SeekBar
    private lateinit var tvMorphValue: TextView
    private lateinit var rgSoundStyle: RadioGroup
    private lateinit var rgHapticStrength: RadioGroup
    private lateinit var switchShowProb: SwitchMaterial
    private lateinit var switchAdaptiveTouch: SwitchMaterial
    private lateinit var switchLearnTyping: SwitchMaterial

    private var previewBuffer = StringBuilder("th")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        settings = KeyboardSettings(this)
        previewPredictor = NextLetterPredictor().apply {
            resources.openRawResource(R.raw.words_en).use { loadFromStream(it) }
        }

        bindViews()
        populateDynamicOptions()
        loadConfigIntoUi()
        wireListeners()
        refreshPreview()
    }

    private fun bindViews() {
        previewKeyboard = findViewById(R.id.settings_preview_keyboard)
        colorThemeContainer = findViewById(R.id.color_theme_container)
        rgKeyTopStyle = findViewById(R.id.rg_key_top_style)
        rgCharacterSet = findViewById(R.id.rg_character_set)
        switchMorphEnabled = findViewById(R.id.switch_settings_morph_enabled)
        rgScalingMode = findViewById(R.id.rg_settings_scaling_mode)
        seekIntensity = findViewById(R.id.seek_settings_intensity)
        tvIntensityValue = findViewById(R.id.tv_settings_intensity_value)
        seekMorph = findViewById(R.id.seek_settings_morph)
        tvMorphValue = findViewById(R.id.tv_settings_morph_value)
        rgSoundStyle = findViewById(R.id.rg_sound_style)
        rgHapticStrength = findViewById(R.id.rg_haptic_strength)
        switchShowProb = findViewById(R.id.switch_settings_show_prob)
        switchAdaptiveTouch = findViewById(R.id.switch_settings_adaptive_touch)
        switchLearnTyping = findViewById(R.id.switch_settings_learn_typing)

        findViewById<MaterialButton>(R.id.btn_settings_back).setOnClickListener { finish() }
    }

    private fun populateDynamicOptions() {
        val textColor = ContextCompat.getColor(this, R.color.text_primary)

        KeyTopStyle.entries.forEachIndexed { idx, style ->
            val rb = RadioButton(this).apply {
                id = 1000 + idx
                tag = style
                text = style.displayName
                setTextColor(textColor)
                textSize = 14f
            }
            rgKeyTopStyle.addView(rb)
        }

        CharacterSet.entries.forEachIndexed { idx, charset ->
            val rb = RadioButton(this).apply {
                id = 2000 + idx
                tag = charset
                text = charset.displayName
                setTextColor(textColor)
                textSize = 14f
            }
            rgCharacterSet.addView(rb)
        }

        KeySoundStyle.entries.forEachIndexed { idx, sound ->
            val rb = RadioButton(this).apply {
                id = 3000 + idx
                tag = sound
                text = sound.displayName
                setTextColor(textColor)
                textSize = 14f
            }
            rgSoundStyle.addView(rb)
        }

        HapticStrength.entries.forEachIndexed { idx, haptic ->
            val rb = RadioButton(this).apply {
                id = 4000 + idx
                tag = haptic
                text = haptic.displayName
                setTextColor(textColor)
                textSize = 12f
                layoutParams = RadioGroup.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            rgHapticStrength.addView(rb)
        }
    }

    private fun renderColorThemeSwatches(selected: KeyboardColorTheme) {
        colorThemeContainer.removeAllViews()
        val dp8 = dp(8f)
        val dp12 = dp(12f)
        val dp14 = dp(14f).toFloat()
        val strokeSelected = dp(2.5f).coerceAtLeast(2)
        val strokeNormal = dp(1f).coerceAtLeast(1)
        val textPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val cardBg = ContextCompat.getColor(this, R.color.surface_bg)

        for (theme in KeyboardColorTheme.entries) {
            val isSelected = theme == selected
            val swatchColor = KeyboardPalette.previewSwatchColor(theme)

            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp12, dp8, dp12, dp8)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp14
                    setColor(cardBg)
                    setStroke(
                        if (isSelected) strokeSelected else strokeNormal,
                        if (isSelected) swatchColor else Color.GRAY
                    )
                }
                isClickable = true
                setOnClickListener {
                    settings.setColorTheme(theme)
                    renderColorThemeSwatches(theme)
                    refreshPreview()
                }
            }

            val dotSize = dp(14f)
            val dot = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    marginEnd = dp(6f)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(swatchColor)
                }
            }

            val label = TextView(this).apply {
                text = theme.displayName
                textSize = 13f
                setTextColor(textPrimary)
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }

            chip.addView(dot)
            chip.addView(label)

            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp8
            }
            colorThemeContainer.addView(chip, lp)
        }
    }

    private fun loadConfigIntoUi() {
        val cfg = settings.loadConfig()
        renderColorThemeSwatches(cfg.colorTheme)

        rgKeyTopStyle.check(1000 + KeyTopStyle.entries.indexOf(cfg.keyTopStyle))
        rgCharacterSet.check(2000 + CharacterSet.entries.indexOf(cfg.characterSet))
        rgSoundStyle.check(3000 + KeySoundStyle.entries.indexOf(cfg.keySoundStyle))
        rgHapticStrength.check(4000 + HapticStrength.entries.indexOf(cfg.hapticStrength))

        switchMorphEnabled.isChecked = cfg.keytopMorphingEnabled
        updateMorphControlsEnabled(cfg.keytopMorphingEnabled)

        when (cfg.scalingMode) {
            ScalingMode.ICON_AND_CAP -> rgScalingMode.check(R.id.rb_settings_icon_and_cap)
            ScalingMode.ICON_ONLY -> rgScalingMode.check(R.id.rb_settings_icon_only)
            ScalingMode.ELASTIC_ROW -> rgScalingMode.check(R.id.rb_settings_elastic_row)
        }

        val intensityPct = (cfg.intensity * 100f).toInt().coerceIn(0, 100)
        seekIntensity.progress = intensityPct
        tvIntensityValue.text = "$intensityPct%"

        val morphPct = (cfg.morphDistortion * 100f).toInt().coerceIn(0, 100)
        seekMorph.progress = morphPct
        tvMorphValue.text = "$morphPct%"

        switchShowProb.isChecked = cfg.showProbabilities
        switchAdaptiveTouch.isChecked = cfg.adaptiveTouchBias
        switchLearnTyping.isChecked = cfg.learnFromTyping
    }

    private fun updateMorphControlsEnabled(enabled: Boolean) {
        val alpha = if (enabled) 1f else 0.45f
        for (i in 0 until rgScalingMode.childCount) {
            rgScalingMode.getChildAt(i).isEnabled = enabled
        }
        rgScalingMode.alpha = alpha
        seekIntensity.isEnabled = enabled
        seekIntensity.alpha = alpha
        seekMorph.isEnabled = enabled
        seekMorph.alpha = alpha
    }

    private fun wireListeners() {
        switchMorphEnabled.setOnCheckedChangeListener { _, isChecked ->
            settings.setKeytopMorphingEnabled(isChecked)
            updateMorphControlsEnabled(isChecked)
            previewKeyboard.setPage(AdaptiveKeyboardView.KeyboardPage.ALPHA)
            refreshPreview()
        }
        previewKeyboard.listener = object : AdaptiveKeyboardView.KeyboardListener {
            override fun onCharacter(char: Char) {
                if (previewBuffer.length > 24) previewBuffer.clear()
                previewBuffer.append(char)
                refreshPreview()
            }

            override fun onSpace() {
                previewBuffer.clear()
                refreshPreview()
            }

            override fun onBackspace() {
                if (previewBuffer.isNotEmpty()) {
                    previewBuffer.deleteCharAt(previewBuffer.length - 1)
                }
                refreshPreview()
            }

            override fun onEnter() {
                previewBuffer.clear()
                refreshPreview()
            }
        }

        rgKeyTopStyle.setOnCheckedChangeListener { group, checkedId ->
            val style = group.findViewById<RadioButton>(checkedId)?.tag as? KeyTopStyle ?: return@setOnCheckedChangeListener
            settings.setKeyTopStyle(style)
            refreshPreview()
        }

        rgCharacterSet.setOnCheckedChangeListener { group, checkedId ->
            val charset = group.findViewById<RadioButton>(checkedId)?.tag as? CharacterSet ?: return@setOnCheckedChangeListener
            settings.setCharacterSet(charset)
            // Switch preview to the Latin & Programming page so the user sees Latin-1 vs ISO-8859-15 immediately
            previewKeyboard.setPage(AdaptiveKeyboardView.KeyboardPage.LATIN_PROG)
            refreshPreview()
        }

        rgScalingMode.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.rb_settings_icon_only -> ScalingMode.ICON_ONLY
                R.id.rb_settings_elastic_row -> ScalingMode.ELASTIC_ROW
                else -> ScalingMode.ICON_AND_CAP
            }
            settings.setScalingMode(mode)
            previewKeyboard.setPage(AdaptiveKeyboardView.KeyboardPage.ALPHA)
            refreshPreview()
        }

        seekIntensity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvIntensityValue.text = "$progress%"
                if (fromUser) {
                    settings.setIntensity(progress / 100f)
                    previewKeyboard.setPage(AdaptiveKeyboardView.KeyboardPage.ALPHA)
                    refreshPreview()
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
                    previewKeyboard.setPage(AdaptiveKeyboardView.KeyboardPage.ALPHA)
                    refreshPreview()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        rgSoundStyle.setOnCheckedChangeListener { group, checkedId ->
            val sound = group.findViewById<RadioButton>(checkedId)?.tag as? KeySoundStyle ?: return@setOnCheckedChangeListener
            settings.setKeySoundStyle(sound)
            refreshPreview()
        }

        rgHapticStrength.setOnCheckedChangeListener { group, checkedId ->
            val haptic = group.findViewById<RadioButton>(checkedId)?.tag as? HapticStrength ?: return@setOnCheckedChangeListener
            settings.setHapticStrength(haptic)
            refreshPreview()
        }

        switchShowProb.setOnCheckedChangeListener { _, isChecked ->
            settings.setShowProbabilities(isChecked)
            refreshPreview()
        }

        switchAdaptiveTouch.setOnCheckedChangeListener { _, isChecked ->
            settings.setAdaptiveTouchBias(isChecked)
            refreshPreview()
        }

        switchLearnTyping.setOnCheckedChangeListener { _, isChecked ->
            settings.setLearnFromTyping(isChecked)
            refreshPreview()
        }

        findViewById<MaterialButton>(R.id.btn_settings_reset_learned).setOnClickListener {
            settings.clearLearnedWords()
            Toast.makeText(this, R.string.learned_reset_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshPreview() {
        previewKeyboard.applyConfig(settings.loadConfig())
        val prediction = previewPredictor.predict(previewBuffer.toString())
        previewKeyboard.updatePrediction(prediction)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        ).toInt()
}
