package com.probkey.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Populates a horizontally scrollable container with clickable word-candidate pills
 * styled using the active [KeyboardPalette]. Clicking any pill invokes [onCandidateClick].
 */
object CandidateBarHelper {

    fun renderCandidates(
        context: Context,
        container: LinearLayout,
        words: List<String>,
        palette: KeyboardPalette,
        onCandidateClick: (String) -> Unit
    ) {
        container.removeAllViews()
        if (words.isEmpty()) return

        val dp4 = dp(context, 4f)
        val dp12 = dp(context, 12f)
        val dp14 = dp(context, 14f).toFloat()
        val strokePx = dp(context, 1f).coerceAtLeast(1)

        words.forEachIndexed { index, word ->
            val chip = TextView(context).apply {
                text = word
                textSize = 14f
                setTextColor(if (index == 0) palette.highProbText else palette.candidateChipText)
                typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                isSingleLine = true
                setPadding(dp12, 0, dp12, 0)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp14
                    setColor(if (index == 0) palette.highProbKeyBg else palette.candidateChipBg)
                    setStroke(
                        strokePx,
                        if (index == 0) palette.highProbStroke else palette.candidateChipStroke
                    )
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { onCandidateClick(word) }
            }

            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                marginEnd = dp4 * 2
            }
            container.addView(chip, lp)
        }
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()
}
