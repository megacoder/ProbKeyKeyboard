package com.probkey.ime.model

import android.content.Context
import android.content.SharedPreferences

enum class ScalingMode(val prefValue: String) {
    ICON_AND_CAP("icon_and_cap"),
    ICON_ONLY("icon_only"),
    ELASTIC_ROW("elastic_row");

    companion object {
        fun fromPref(value: String?): ScalingMode =
            entries.firstOrNull { it.prefValue == value } ?: ICON_AND_CAP
    }
}

enum class KeyboardColorTheme(val prefValue: String, val displayName: String) {
    INDIGO("indigo", "Classic Indigo"),
    MIDNIGHT_AMOLED("midnight_amoled", "Midnight OLED"),
    EMERALD_FOREST("emerald_forest", "Emerald Slate"),
    AMBER_CLASSIC("amber_classic", "Warm Amber"),
    ROSE_QUARTZ("rose_quartz", "Rose Quartz"),
    HIGH_CONTRAST("high_contrast", "High Contrast");

    companion object {
        fun fromPref(value: String?): KeyboardColorTheme =
            entries.firstOrNull { it.prefValue == value } ?: INDIGO
    }
}

enum class CharacterSet(val prefValue: String, val displayName: String) {
    LATIN_1("latin1", "Latin-1 (ISO-8859-1)"),
    ISO_8859_15("iso_8859_15", "ISO-8859-15 (ISO Latin-9)");

    companion object {
        fun fromPref(value: String?): CharacterSet =
            entries.firstOrNull { it.prefValue == value } ?: LATIN_1
    }
}

enum class KeyTopStyle(val prefValue: String, val displayName: String) {
    ROUNDED("rounded", "Modern Rounded"),
    FLAT_SQUARE("flat_square", "Flat Square"),
    PILL_CIRCLE("pill_circle", "Pill / Capsule"),
    CLASSIC_BEVEL("classic_bevel", "3D Typewriter Bevel"),
    BORDERLESS("borderless", "Borderless Minimal");

    companion object {
        fun fromPref(value: String?): KeyTopStyle =
            entries.firstOrNull { it.prefValue == value } ?: ROUNDED
    }
}

enum class KeySoundStyle(val prefValue: String, val displayName: String) {
    OFF("off", "Off"),
    TYPEWRITER("typewriter", "Classical Typewriter"),
    CLASSIC_CLICK("classic_click", "Crisp Mechanical Click"),
    SYSTEM("system", "Android System Click");

    companion object {
        fun fromPref(value: String?): KeySoundStyle =
            entries.firstOrNull { it.prefValue == value } ?: TYPEWRITER
    }
}

enum class HapticStrength(val prefValue: String, val displayName: String, val durationMs: Long, val amplitude: Int) {
    OFF("off", "Off", 0L, 0),
    LIGHT("light", "Light", 10L, 45),
    MEDIUM("medium", "Medium", 18L, 95),
    STRONG("strong", "Strong", 28L, 175);

    companion object {
        fun fromPref(value: String?): HapticStrength =
            entries.firstOrNull { it.prefValue == value } ?: MEDIUM
    }
}

data class KeyboardConfig(
    val keytopMorphingEnabled: Boolean = true,
    val scalingMode: ScalingMode = ScalingMode.ICON_AND_CAP,
    val intensity: Float = 0.78f,
    val morphDistortion: Float = 0.55f,
    val colorTheme: KeyboardColorTheme = KeyboardColorTheme.INDIGO,
    val characterSet: CharacterSet = CharacterSet.LATIN_1,
    val keyTopStyle: KeyTopStyle = KeyTopStyle.ROUNDED,
    val keySoundStyle: KeySoundStyle = KeySoundStyle.TYPEWRITER,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val showProbabilities: Boolean = true,
    val adaptiveTouchBias: Boolean = true,
    val learnFromTyping: Boolean = true
) {
    val hapticFeedback: Boolean
        get() = hapticStrength != HapticStrength.OFF
}

class KeyboardSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): KeyboardConfig {
        // Migrate legacy boolean haptic_feedback if haptic_strength isn't stored yet
        val haptic = if (prefs.contains(KEY_HAPTIC_STRENGTH)) {
            HapticStrength.fromPref(prefs.getString(KEY_HAPTIC_STRENGTH, null))
        } else {
            val legacyEnabled = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true)
            if (legacyEnabled) HapticStrength.MEDIUM else HapticStrength.OFF
        }
        return KeyboardConfig(
            keytopMorphingEnabled = prefs.getBoolean(KEY_KEYTOP_MORPHING_ENABLED, true),
            scalingMode = ScalingMode.fromPref(prefs.getString(KEY_SCALING_MODE, null)),
            intensity = prefs.getFloat(KEY_INTENSITY, 0.78f).coerceIn(0f, 1f),
            morphDistortion = prefs.getFloat(KEY_MORPH_DISTORTION, 0.55f).coerceIn(0f, 1f),
            colorTheme = KeyboardColorTheme.fromPref(prefs.getString(KEY_COLOR_THEME, null)),
            characterSet = CharacterSet.fromPref(prefs.getString(KEY_CHARACTER_SET, null)),
            keyTopStyle = KeyTopStyle.fromPref(prefs.getString(KEY_KEY_TOP_STYLE, null)),
            keySoundStyle = KeySoundStyle.fromPref(prefs.getString(KEY_KEY_SOUND_STYLE, null)),
            hapticStrength = haptic,
            showProbabilities = prefs.getBoolean(KEY_SHOW_PROBABILITIES, true),
            adaptiveTouchBias = prefs.getBoolean(KEY_ADAPTIVE_TOUCH_BIAS, true),
            learnFromTyping = prefs.getBoolean(KEY_LEARN_FROM_TYPING, true)
        )
    }

    fun setKeytopMorphingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEYTOP_MORPHING_ENABLED, enabled).apply()
    }

    fun setScalingMode(mode: ScalingMode) {
        prefs.edit().putString(KEY_SCALING_MODE, mode.prefValue).apply()
    }

    fun setIntensity(intensity: Float) {
        prefs.edit().putFloat(KEY_INTENSITY, intensity.coerceIn(0f, 1f)).apply()
    }

    fun setMorphDistortion(distortion: Float) {
        prefs.edit().putFloat(KEY_MORPH_DISTORTION, distortion.coerceIn(0f, 1f)).apply()
    }

    fun setColorTheme(theme: KeyboardColorTheme) {
        prefs.edit().putString(KEY_COLOR_THEME, theme.prefValue).apply()
    }

    fun setCharacterSet(charset: CharacterSet) {
        prefs.edit().putString(KEY_CHARACTER_SET, charset.prefValue).apply()
    }

    fun setKeyTopStyle(style: KeyTopStyle) {
        prefs.edit().putString(KEY_KEY_TOP_STYLE, style.prefValue).apply()
    }

    fun setKeySoundStyle(style: KeySoundStyle) {
        prefs.edit().putString(KEY_KEY_SOUND_STYLE, style.prefValue).apply()
    }

    fun setHapticStrength(strength: HapticStrength) {
        prefs.edit()
            .putString(KEY_HAPTIC_STRENGTH, strength.prefValue)
            .putBoolean(KEY_HAPTIC_FEEDBACK, strength != HapticStrength.OFF)
            .apply()
    }

    fun setShowProbabilities(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PROBABILITIES, enabled).apply()
    }

    fun setAdaptiveTouchBias(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADAPTIVE_TOUCH_BIAS, enabled).apply()
    }

    fun setLearnFromTyping(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LEARN_FROM_TYPING, enabled).apply()
    }

    fun recordLearnedWord(word: String) {
        val clean = word.lowercase().filter { it in 'a'..'z' }
        if (clean.length < 2 || clean.length > 24) return
        val current = loadLearnedWords().toMutableMap()
        current[clean] = (current[clean] ?: 0) + 1
        val trimmed = if (current.size > MAX_LEARNED_WORDS) {
            current.entries.sortedByDescending { it.value }.take(MAX_LEARNED_WORDS)
                .associate { it.key to it.value }
        } else {
            current
        }
        val serialized = trimmed.entries.joinToString("\n") { "${it.key}:${it.value}" }
        prefs.edit().putString(KEY_LEARNED_WORDS, serialized).apply()
    }

    fun loadLearnedWords(): Map<String, Int> {
        val raw = prefs.getString(KEY_LEARNED_WORDS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val result = HashMap<String, Int>()
        raw.lineSequence().forEach { line ->
            val sep = line.indexOf(':')
            if (sep > 0) {
                val word = line.substring(0, sep)
                val count = line.substring(sep + 1).toIntOrNull()
                if (word.isNotEmpty() && count != null && count > 0) {
                    result[word] = count
                }
            }
        }
        return result
    }

    fun clearLearnedWords() {
        prefs.edit().remove(KEY_LEARNED_WORDS).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "probkey_settings"
        const val KEY_KEYTOP_MORPHING_ENABLED = "keytop_morphing_enabled"
        const val KEY_SCALING_MODE = "scaling_mode"
        const val KEY_INTENSITY = "intensity"
        const val KEY_MORPH_DISTORTION = "morph_distortion"
        const val KEY_COLOR_THEME = "color_theme"
        const val KEY_CHARACTER_SET = "character_set"
        const val KEY_KEY_TOP_STYLE = "key_top_style"
        const val KEY_KEY_SOUND_STYLE = "key_sound_style"
        const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        const val KEY_SHOW_PROBABILITIES = "show_probabilities"
        const val KEY_ADAPTIVE_TOUCH_BIAS = "adaptive_touch_bias"
        const val KEY_LEARN_FROM_TYPING = "learn_from_typing"
        const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        const val KEY_LEARNED_WORDS = "learned_words"
        private const val MAX_LEARNED_WORDS = 500
    }
}
