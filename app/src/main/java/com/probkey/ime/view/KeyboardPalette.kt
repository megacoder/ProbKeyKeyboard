package com.probkey.ime.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.probkey.ime.model.KeyboardColorTheme

/**
 * Resolved ARGB palette for rendering [AdaptiveKeyboardView] and its candidate bar.
 */
data class KeyboardPalette(
    val background: Int,
    val stripBackground: Int,
    val keyBg: Int,
    val keyBevelDark: Int,
    val keyBevelLight: Int,
    val specialKeyBg: Int,
    val pressedKeyBg: Int,
    val highProbKeyBg: Int,
    val highProbStroke: Int,
    val keyText: Int,
    val highProbText: Int,
    val subText: Int,
    val shadow: Int,
    val actionBg: Int,
    val actionText: Int,
    val candidateChipBg: Int,
    val candidateChipText: Int,
    val candidateChipStroke: Int
) {
    companion object {
        fun resolve(context: Context, theme: KeyboardColorTheme): KeyboardPalette {
            val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

            return when (theme) {
                KeyboardColorTheme.INDIGO -> if (isNight) {
                    KeyboardPalette(
                        background = Color.parseColor("#12151E"),
                        stripBackground = Color.parseColor("#191D29"),
                        keyBg = Color.parseColor("#252B3B"),
                        keyBevelDark = Color.parseColor("#151924"),
                        keyBevelLight = Color.parseColor("#353D54"),
                        specialKeyBg = Color.parseColor("#1D2230"),
                        pressedKeyBg = Color.parseColor("#4263EB"),
                        highProbKeyBg = Color.parseColor("#29365E"),
                        highProbStroke = Color.parseColor("#748FFC"),
                        keyText = Color.parseColor("#F1F5F9"),
                        highProbText = Color.parseColor("#DBE4FF"),
                        subText = Color.parseColor("#94A3B8"),
                        shadow = Color.parseColor("#44000000"),
                        actionBg = Color.parseColor("#4C6EF5"),
                        actionText = Color.WHITE,
                        candidateChipBg = Color.parseColor("#252B3B"),
                        candidateChipText = Color.parseColor("#E2E8F0"),
                        candidateChipStroke = Color.parseColor("#3B4866")
                    )
                } else {
                    KeyboardPalette(
                        background = Color.parseColor("#E4E8F0"),
                        stripBackground = Color.parseColor("#DCE1EC"),
                        keyBg = Color.parseColor("#FFFFFF"),
                        keyBevelDark = Color.parseColor("#BCC4D6"),
                        keyBevelLight = Color.parseColor("#FFFFFF"),
                        specialKeyBg = Color.parseColor("#CDD5E4"),
                        pressedKeyBg = Color.parseColor("#BAC8FF"),
                        highProbKeyBg = Color.parseColor("#EDF2FF"),
                        highProbStroke = Color.parseColor("#4C6EF5"),
                        keyText = Color.parseColor("#161925"),
                        highProbText = Color.parseColor("#1E3A8A"),
                        subText = Color.parseColor("#6B7280"),
                        shadow = Color.parseColor("#22000000"),
                        actionBg = Color.parseColor("#3B5BDB"),
                        actionText = Color.WHITE,
                        candidateChipBg = Color.parseColor("#FFFFFF"),
                        candidateChipText = Color.parseColor("#1E293B"),
                        candidateChipStroke = Color.parseColor("#CBD5E1")
                    )
                }

                KeyboardColorTheme.MIDNIGHT_AMOLED -> KeyboardPalette(
                    background = Color.parseColor("#000000"),
                    stripBackground = Color.parseColor("#080B10"),
                    keyBg = Color.parseColor("#141922"),
                    keyBevelDark = Color.parseColor("#05070A"),
                    keyBevelLight = Color.parseColor("#263042"),
                    specialKeyBg = Color.parseColor("#0E131B"),
                    pressedKeyBg = Color.parseColor("#0891B2"),
                    highProbKeyBg = Color.parseColor("#0D2D38"),
                    highProbStroke = Color.parseColor("#22D3EE"),
                    keyText = Color.parseColor("#ECFEFF"),
                    highProbText = Color.parseColor("#67E8F9"),
                    subText = Color.parseColor("#64748B"),
                    shadow = Color.parseColor("#66000000"),
                    actionBg = Color.parseColor("#06B6D4"),
                    actionText = Color.parseColor("#04151C"),
                    candidateChipBg = Color.parseColor("#141922"),
                    candidateChipText = Color.parseColor("#CFFAFE"),
                    candidateChipStroke = Color.parseColor("#164E63")
                )

                KeyboardColorTheme.EMERALD_FOREST -> KeyboardPalette(
                    background = Color.parseColor("#0E1815"),
                    stripBackground = Color.parseColor("#13221D"),
                    keyBg = Color.parseColor("#1B2E28"),
                    keyBevelDark = Color.parseColor("#0B1411"),
                    keyBevelLight = Color.parseColor("#2B473E"),
                    specialKeyBg = Color.parseColor("#14241F"),
                    pressedKeyBg = Color.parseColor("#059669"),
                    highProbKeyBg = Color.parseColor("#1A4335"),
                    highProbStroke = Color.parseColor("#34D399"),
                    keyText = Color.parseColor("#ECFDF5"),
                    highProbText = Color.parseColor("#A7F3D0"),
                    subText = Color.parseColor("#86A89D"),
                    shadow = Color.parseColor("#4D000000"),
                    actionBg = Color.parseColor("#10B981"),
                    actionText = Color.parseColor("#052016"),
                    candidateChipBg = Color.parseColor("#1B2E28"),
                    candidateChipText = Color.parseColor("#D1FAE5"),
                    candidateChipStroke = Color.parseColor("#2F5A4B")
                )

                KeyboardColorTheme.AMBER_CLASSIC -> KeyboardPalette(
                    background = Color.parseColor("#1C1917"),
                    stripBackground = Color.parseColor("#24201C"),
                    keyBg = Color.parseColor("#302A24"),
                    keyBevelDark = Color.parseColor("#171411"),
                    keyBevelLight = Color.parseColor("#4A4037"),
                    specialKeyBg = Color.parseColor("#26211D"),
                    pressedKeyBg = Color.parseColor("#D97706"),
                    highProbKeyBg = Color.parseColor("#4A3519"),
                    highProbStroke = Color.parseColor("#FBBF24"),
                    keyText = Color.parseColor("#FEF3C7"),
                    highProbText = Color.parseColor("#FDE68A"),
                    subText = Color.parseColor("#A8A29E"),
                    shadow = Color.parseColor("#55000000"),
                    actionBg = Color.parseColor("#F59E0B"),
                    actionText = Color.parseColor("#1C1917"),
                    candidateChipBg = Color.parseColor("#302A24"),
                    candidateChipText = Color.parseColor("#FEF3C7"),
                    candidateChipStroke = Color.parseColor("#574329")
                )

                KeyboardColorTheme.ROSE_QUARTZ -> KeyboardPalette(
                    background = Color.parseColor("#F6EAEF"),
                    stripBackground = Color.parseColor("#EFE0E6"),
                    keyBg = Color.parseColor("#FFFFFF"),
                    keyBevelDark = Color.parseColor("#D6BAC6"),
                    keyBevelLight = Color.parseColor("#FFFFFF"),
                    specialKeyBg = Color.parseColor("#E6D2DB"),
                    pressedKeyBg = Color.parseColor("#F472B6"),
                    highProbKeyBg = Color.parseColor("#FCE7F3"),
                    highProbStroke = Color.parseColor("#DB2777"),
                    keyText = Color.parseColor("#3B1829"),
                    highProbText = Color.parseColor("#9D174D"),
                    subText = Color.parseColor("#8C6275"),
                    shadow = Color.parseColor("#24000000"),
                    actionBg = Color.parseColor("#DB2777"),
                    actionText = Color.WHITE,
                    candidateChipBg = Color.parseColor("#FFFFFF"),
                    candidateChipText = Color.parseColor("#4A1D33"),
                    candidateChipStroke = Color.parseColor("#F3C4D8")
                )

                KeyboardColorTheme.HIGH_CONTRAST -> KeyboardPalette(
                    background = Color.parseColor("#000000"),
                    stripBackground = Color.parseColor("#0A0A0A"),
                    keyBg = Color.parseColor("#111111"),
                    keyBevelDark = Color.parseColor("#000000"),
                    keyBevelLight = Color.parseColor("#555555"),
                    specialKeyBg = Color.parseColor("#1E1E1E"),
                    pressedKeyBg = Color.parseColor("#FFE600"),
                    highProbKeyBg = Color.parseColor("#2B2600"),
                    highProbStroke = Color.parseColor("#FFE600"),
                    keyText = Color.parseColor("#FFFFFF"),
                    highProbText = Color.parseColor("#FFE600"),
                    subText = Color.parseColor("#D4D4D4"),
                    shadow = Color.parseColor("#00000000"),
                    actionBg = Color.parseColor("#FFE600"),
                    actionText = Color.parseColor("#000000"),
                    candidateChipBg = Color.parseColor("#181818"),
                    candidateChipText = Color.parseColor("#FFE600"),
                    candidateChipStroke = Color.parseColor("#FFE600")
                )
            }
        }

        fun previewSwatchColor(theme: KeyboardColorTheme): Int = when (theme) {
            KeyboardColorTheme.INDIGO -> Color.parseColor("#4C6EF5")
            KeyboardColorTheme.MIDNIGHT_AMOLED -> Color.parseColor("#06B6D4")
            KeyboardColorTheme.EMERALD_FOREST -> Color.parseColor("#10B981")
            KeyboardColorTheme.AMBER_CLASSIC -> Color.parseColor("#F59E0B")
            KeyboardColorTheme.ROSE_QUARTZ -> Color.parseColor("#DB2777")
            KeyboardColorTheme.HIGH_CONTRAST -> Color.parseColor("#FFE600")
        }
    }
}
