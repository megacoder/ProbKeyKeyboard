package com.probkey.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.graphics.ColorUtils
import com.probkey.ime.audio.KeySoundPlayer
import com.probkey.ime.model.CharacterSet
import com.probkey.ime.model.HapticStrength
import com.probkey.ime.model.KeyScaleCalculator
import com.probkey.ime.model.KeyTopStyle
import com.probkey.ime.model.KeyboardConfig
import com.probkey.ime.model.KeyboardLayoutDefinitions
import com.probkey.ime.model.PredictionResult
import com.probkey.ime.model.ScalingMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Custom Canvas-rendered Android keyboard view featuring:
 * - Probability-driven key icon scaling and configurable character morphing distortion at 60fps
 * - 3 keyboard pages: QWERTY Alpha, Numeric & Programming Symbols, and Latin-1/ISO + Extra Programming
 * - 5 selectable key-top geometries and 6 dynamic color themes
 * - Classical typewriter / mechanical keypress sounds and configurable haptic strength
 * - Prominent Backspace key with press-and-hold repeat on every page
 */
class AdaptiveKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface KeyboardListener {
        fun onCharacter(char: Char)
        fun onBackspace()
        fun onEnter()
        fun onSpace()
    }

    enum class ShiftState { OFF, SHIFTED, CAPS_LOCK }

    enum class KeyboardPage { ALPHA, SYMBOLS_NUM, LATIN_PROG }

    private enum class KeyType {
        LETTER, SYMBOL, SHIFT, BACKSPACE, TO_ALPHA, TO_SYMBOLS, TO_LATIN_PROG, SPACE, ENTER
    }

    private data class KeyModel(
        val type: KeyType,
        val primaryChar: Char? = null,
        val shiftedChar: Char? = null,
        val label: String = "",
        val baseWeight: Float = 1f,
        val rowIndex: Int = 0,
        val rect: RectF = RectF(),
        val drawRect: RectF = RectF(),
        var probability: Float = 0f,
        var currentIconScale: Float = 1f,
        var targetIconScale: Float = 1f,
        var currentCapScale: Float = 1f,
        var targetCapScale: Float = 1f,
        var currentWidthWeight: Float = baseWeight,
        var targetWidthWeight: Float = baseWeight,
        var currentHeat: Float = 0f,
        var targetHeat: Float = 0f,
        var currentMorphScaleX: Float = 1f,
        var targetMorphScaleX: Float = 1f,
        var currentGlyphAlpha: Float = 1f,
        var targetGlyphAlpha: Float = 1f
    )

    var listener: KeyboardListener? = null

    private var config: KeyboardConfig = KeyboardConfig()
    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, config.colorTheme)
    private var currentPage: KeyboardPage = KeyboardPage.ALPHA
    private var shiftState: ShiftState = ShiftState.SHIFTED
    private var latinShiftActive: Boolean = false
    private var imeAction: Int = EditorInfo.IME_ACTION_DONE
    private var lastPrediction: PredictionResult? = null

    private val alphaRows: List<List<KeyModel>> = buildAlphaRows()
    private val symbolRows: List<List<KeyModel>> = buildSymbolNumRows()
    private var latinProgRows: List<List<KeyModel>> = buildLatinProgRows(config.characterSet)

    private val activeRows: List<List<KeyModel>>
        get() = when (currentPage) {
            KeyboardPage.ALPHA -> alphaRows
            KeyboardPage.SYMBOLS_NUM -> symbolRows
            KeyboardPage.LATIN_PROG -> latinProgRows
        }

    private var pressedKey: KeyModel? = null
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var lastShiftTapTimeMs: Long = 0L

    private var isAnimating: Boolean = false
    private var lastFrameTimeMs: Long = 0L

    private var soundPlayer: KeySoundPlayer? = null
    private val vibrator: Vibrator? = resolveVibrator(context)

    private val handler = Handler(Looper.getMainLooper())
    private var backspaceRepeating = false
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (pressedKey?.type == KeyType.BACKSPACE) {
                backspaceRepeating = true
                listener?.onBackspace()
                triggerFeedback(KeySoundPlayer.SoundKind.BACKSPACE)
                handler.postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
            }
        }
    }

    // Dimensions
    private val keyGapX = dp(4f)
    private val keyGapY = dp(7.5f)
    private val padHorizontal = dp(4f)
    private val padTop = dp(8f)
    private val padBottom = dp(10f)
    private val preferredHeightPx = dp(248f).toInt()
    private val baseLetterSizePx = sp(20f)
    private val symbolLetterSizePx = sp(18f)
    private val specialLabelSizePx = sp(13f)
    private val probBadgeSizePx = sp(8.5f)
    private val previewSizePx = sp(28f)

    // Paints
    private val keyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val keyBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val keyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val boldLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val probBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = probBadgeSizePx
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val vectorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(2.1f)
    }
    private val vectorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val previewBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val previewTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = previewSizePx
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val reusablePath = Path()
    private val shadowRect = RectF()
    private val innerBevelRect = RectF()
    private val previewRect = RectF()
    private val drawOrderList = ArrayList<KeyModel>(40)

    init {
        isClickable = true
        isFocusable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (soundPlayer == null) {
            soundPlayer = KeySoundPlayer(context)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacks(backspaceRepeatRunnable)
        isAnimating = false
        soundPlayer?.release()
        soundPlayer = null
    }

    fun applyConfig(newConfig: KeyboardConfig) {
        val charsetChanged = config.characterSet != newConfig.characterSet
        config = newConfig
        palette = KeyboardPalette.resolve(context, newConfig.colorTheme)
        if (charsetChanged) {
            latinProgRows = buildLatinProgRows(newConfig.characterSet)
        }
        lastPrediction?.let { applyPredictionTargets(it) }
        layoutKeys(width, height)
        startSmoothAnimation()
        invalidate()
    }

    fun getCurrentPalette(): KeyboardPalette = palette

    fun setPage(page: KeyboardPage) {
        if (currentPage != page) {
            currentPage = page
            latinShiftActive = false
            layoutKeys(width, height)
            invalidate()
        }
    }

    fun getPage(): KeyboardPage = currentPage

    fun setImeAction(action: Int) {
        imeAction = action
        invalidate()
    }

    fun setShiftState(state: ShiftState) {
        if (shiftState != state) {
            shiftState = state
            invalidate()
        }
    }

    fun getShiftState(): ShiftState = shiftState

    fun playCandidateFeedback() {
        triggerFeedback(KeySoundPlayer.SoundKind.SPACE)
    }

    fun updatePrediction(prediction: PredictionResult) {
        lastPrediction = prediction
        applyPredictionTargets(prediction)
        startSmoothAnimation()
    }

    private fun applyPredictionTargets(prediction: PredictionResult) {
        val effectiveIntensity = if (config.keytopMorphingEnabled) config.intensity else 0f
        val effectiveMorph = if (config.keytopMorphingEnabled) config.morphDistortion else 0f

        val metrics = KeyScaleCalculator.computeLetterMetrics(
            probabilities = prediction.letterProbabilities,
            mode = config.scalingMode,
            intensity = effectiveIntensity,
            morphDistortion = effectiveMorph
        )
        val spaceScale = KeyScaleCalculator.computeSpaceIconScale(
            spaceProbability = prediction.spaceProbability,
            intensity = effectiveIntensity
        )

        for (row in alphaRows) {
            val isElastic = config.keytopMorphingEnabled && config.scalingMode == ScalingMode.ELASTIC_ROW
            val letterKeys = row.filter { it.type == KeyType.LETTER }
            val rawWeights = FloatArray(letterKeys.size) { i ->
                val ch = letterKeys[i].primaryChar!!
                metrics[ch - 'a'].widthWeight
            }
            val normalizedWeights = if (isElastic && letterKeys.isNotEmpty()) {
                KeyScaleCalculator.normalizeRowWeights(rawWeights, letterKeys.size.toFloat())
            } else {
                FloatArray(letterKeys.size) { 1f }
            }

            var letterCursor = 0
            for (key in row) {
                when (key.type) {
                    KeyType.LETTER -> {
                        val idx = key.primaryChar!! - 'a'
                        val m = metrics[idx]
                        key.probability = prediction.letterProbabilities[idx]
                        key.targetIconScale = m.iconScale
                        key.targetCapScale = m.capScale
                        key.targetWidthWeight = normalizedWeights[letterCursor++]
                        key.targetHeat = m.heat
                        key.targetMorphScaleX = m.morphScaleX
                        key.targetGlyphAlpha = m.glyphAlpha
                    }

                    KeyType.SPACE -> {
                        key.probability = prediction.spaceProbability
                        key.targetIconScale = spaceScale
                        key.targetCapScale = 1f
                        key.targetWidthWeight = key.baseWeight
                        key.targetHeat = (prediction.spaceProbability * 0.45f * effectiveIntensity)
                            .coerceIn(0f, 0.45f)
                        key.targetMorphScaleX = 1f
                        key.targetGlyphAlpha = 1f
                    }

                    else -> {
                        key.probability = 0f
                        key.targetIconScale = 1f
                        key.targetCapScale = 1f
                        key.targetWidthWeight = key.baseWeight
                        key.targetHeat = 0f
                        key.targetMorphScaleX = 1f
                        key.targetGlyphAlpha = 1f
                    }
                }
            }
        }
    }

    private fun startSmoothAnimation() {
        if (!isAnimating) {
            isAnimating = true
            lastFrameTimeMs = SystemClock.uptimeMillis()
            postOnAnimation(animationTick)
        }
    }

    private val animationTick = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameTimeMs).coerceIn(1L, 48L)) / 1000f
            lastFrameTimeMs = now

            val alpha = 1f - kotlin.math.exp(-dt * 20f)
            var needsMoreFrames = false

            for (row in alphaRows) {
                for (key in row) {
                    key.currentIconScale = stepToward(key.currentIconScale, key.targetIconScale, alpha)
                    key.currentCapScale = stepToward(key.currentCapScale, key.targetCapScale, alpha)
                    key.currentWidthWeight = stepToward(key.currentWidthWeight, key.targetWidthWeight, alpha)
                    key.currentHeat = stepToward(key.currentHeat, key.targetHeat, alpha)
                    key.currentMorphScaleX = stepToward(key.currentMorphScaleX, key.targetMorphScaleX, alpha)
                    key.currentGlyphAlpha = stepToward(key.currentGlyphAlpha, key.targetGlyphAlpha, alpha)

                    if (
                        abs(key.currentIconScale - key.targetIconScale) > 0.004f ||
                        abs(key.currentCapScale - key.targetCapScale) > 0.004f ||
                        abs(key.currentWidthWeight - key.targetWidthWeight) > 0.004f ||
                        abs(key.currentHeat - key.targetHeat) > 0.004f ||
                        abs(key.currentMorphScaleX - key.targetMorphScaleX) > 0.004f ||
                        abs(key.currentGlyphAlpha - key.targetGlyphAlpha) > 0.004f
                    ) {
                        needsMoreFrames = true
                    } else {
                        key.currentIconScale = key.targetIconScale
                        key.currentCapScale = key.targetCapScale
                        key.currentWidthWeight = key.targetWidthWeight
                        key.currentHeat = key.targetHeat
                        key.currentMorphScaleX = key.targetMorphScaleX
                        key.currentGlyphAlpha = key.targetGlyphAlpha
                    }
                }
            }

            layoutKeys(width, height)
            invalidate()

            if (needsMoreFrames) {
                postOnAnimation(this)
            } else {
                isAnimating = false
            }
        }
    }

    private fun stepToward(current: Float, target: Float, alpha: Float): Float =
        current + (target - current) * alpha

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val finalHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> min(preferredHeightPx, heightSize)
            else -> preferredHeightPx
        }
        setMeasuredDimension(desiredWidth, finalHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w, h)
    }

    private fun layoutKeys(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val rows = activeRows
        val rowCount = rows.size
        val usableHeight = h - padTop - padBottom
        val rowHeight = (usableHeight - keyGapY * (rowCount - 1)) / rowCount
        val usableWidth = w - padHorizontal * 2f

        for (r in 0 until rowCount) {
            val row = rows[r]
            val top = padTop + r * (rowHeight + keyGapY)
            val bottom = top + rowHeight

            val sideInsetFraction = if (currentPage == KeyboardPage.ALPHA && r == 1) 0.05f else 0f
            val rowUsableWidth = usableWidth * (1f - 2f * sideInsetFraction)
            var x = padHorizontal + usableWidth * sideInsetFraction

            val totalWeight = row.sumOf { it.currentWidthWeight.toDouble() }.toFloat().coerceAtLeast(1f)
            val totalGap = keyGapX * (row.size - 1)
            val unitWidth = (rowUsableWidth - totalGap) / totalWeight

            for (key in row) {
                val keyW = unitWidth * key.currentWidthWeight
                key.rect.set(x, top, x + keyW, bottom)

                val capScale = if (currentPage == KeyboardPage.ALPHA) key.currentCapScale else 1f
                val cx = key.rect.centerX()
                val cy = key.rect.centerY()
                val halfW = (key.rect.width() * 0.5f) * capScale
                val halfH = (key.rect.height() * 0.5f) * capScale
                val clampedLeft = max(padHorizontal * 0.5f, cx - halfW)
                val clampedRight = min(w - padHorizontal * 0.5f, cx + halfW)
                val clampedTop = max(2f, cy - halfH)
                val clampedBottom = min(h - 2f, cy + halfH)
                key.drawRect.set(clampedLeft, clampedTop, clampedRight, clampedBottom)

                x += keyW + keyGapX
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(palette.background)

        val rows = activeRows
        if (rows.firstOrNull()?.firstOrNull()?.rect?.isEmpty == true) {
            layoutKeys(width, height)
        }

        drawOrderList.clear()
        for (row in rows) {
            for (key in row) {
                drawOrderList.add(key)
            }
        }
        drawOrderList.sortBy { key ->
            when {
                key === pressedKey -> 10f
                key.type == KeyType.LETTER -> key.currentHeat
                else -> -1f
            }
        }

        for (key in drawOrderList) {
            drawKey(canvas, key)
        }

        pressedKey?.let { active ->
            if (active.type == KeyType.LETTER || active.type == KeyType.SYMBOL) {
                drawKeyPreview(canvas, active)
            }
        }
    }

    private fun drawKey(canvas: Canvas, key: KeyModel) {
        val isPressed = key === pressedKey
        val rect = key.drawRect
        val isAlpha = currentPage == KeyboardPage.ALPHA
        val heat = if (isAlpha) key.currentHeat else 0f

        val isShiftLit = (key.type == KeyType.SHIFT) && (
            (currentPage == KeyboardPage.ALPHA && shiftState != ShiftState.OFF) ||
                (currentPage == KeyboardPage.LATIN_PROG && latinShiftActive)
            )

        val isSpecial = key.type == KeyType.SHIFT ||
            key.type == KeyType.BACKSPACE ||
            key.type == KeyType.TO_ALPHA ||
            key.type == KeyType.TO_SYMBOLS ||
            key.type == KeyType.TO_LATIN_PROG

        val fillColor = when {
            isPressed -> palette.pressedKeyBg
            key.type == KeyType.ENTER -> palette.actionBg
            isShiftLit -> ColorUtils.blendARGB(palette.specialKeyBg, palette.actionBg, 0.34f)
            isSpecial -> palette.specialKeyBg
            key.type == KeyType.LETTER && heat > 0.02f ->
                ColorUtils.blendARGB(palette.keyBg, palette.highProbKeyBg, heat)
            key.type == KeyType.SPACE && heat > 0.02f ->
                ColorUtils.blendARGB(palette.keyBg, palette.highProbKeyBg, heat)
            else -> palette.keyBg
        }

        drawKeyTopShape(canvas, key, rect, fillColor, heat, isPressed, isSpecial)

        when (key.type) {
            KeyType.LETTER -> drawLetterKeyContent(canvas, key, heat, isPressed)
            KeyType.SYMBOL -> drawSymbolKeyContent(canvas, key, isPressed)
            KeyType.SHIFT -> drawShiftIcon(canvas, rect, isShiftLit)
            KeyType.BACKSPACE -> drawBackspaceIcon(canvas, rect, isPressed)
            KeyType.ENTER -> drawEnterIcon(canvas, rect)
            KeyType.SPACE -> drawSpaceContent(canvas, key)
            KeyType.TO_ALPHA,
            KeyType.TO_SYMBOLS,
            KeyType.TO_LATIN_PROG -> drawTextCentered(
                canvas, key.label, rect, specialLabelSizePx, palette.keyText, bold = true
            )
        }
    }

    private fun drawKeyTopShape(
        canvas: Canvas,
        key: KeyModel,
        rect: RectF,
        fillColor: Int,
        heat: Float,
        isPressed: Boolean,
        isSpecial: Boolean
    ) {
        val style = config.keyTopStyle
        val radius = when (style) {
            KeyTopStyle.ROUNDED -> dp(8f)
            KeyTopStyle.FLAT_SQUARE -> dp(2f)
            KeyTopStyle.PILL_CIRCLE -> min(rect.width(), rect.height()) * 0.46f
            KeyTopStyle.CLASSIC_BEVEL -> dp(7f)
            KeyTopStyle.BORDERLESS -> dp(10f)
        }

        when (style) {
            KeyTopStyle.BORDERLESS -> {
                // Only draw subtle pill surface for pressed, action, space, or noticeably probable keys
                val showSurface = isPressed || key.type == KeyType.ENTER || key.type == KeyType.SPACE ||
                    key.type == KeyType.BACKSPACE || heat > 0.16f
                if (showSurface) {
                    keyFillPaint.color = if (key.type == KeyType.LETTER && !isPressed) {
                        ColorUtils.setAlphaComponent(fillColor, (heat * 210f).toInt().coerceIn(45, 220))
                    } else {
                        fillColor
                    }
                    canvas.drawRoundRect(rect, radius, radius, keyFillPaint)
                }
                if (currentPage == KeyboardPage.ALPHA && key.type == KeyType.LETTER && heat > 0.18f && !isPressed) {
                    keyStrokePaint.strokeWidth = dp(1.4f)
                    keyStrokePaint.color = ColorUtils.setAlphaComponent(
                        palette.highProbStroke,
                        (heat * 215f).toInt().coerceIn(50, 220)
                    )
                    canvas.drawRoundRect(rect, radius, radius, keyStrokePaint)
                }
            }

            KeyTopStyle.CLASSIC_BEVEL -> {
                // 3D sculpted typewriter / mechanical keycap with dark skirt and raised top dish
                val sinkY = if (isPressed) dp(1.8f) else 0f
                shadowRect.set(rect.left, rect.top + dp(2.2f), rect.right, rect.bottom + dp(2.4f))
                keyShadowPaint.color = palette.shadow
                canvas.drawRoundRect(shadowRect, radius, radius, keyShadowPaint)

                // Outer lower skirt
                keyBevelPaint.color = palette.keyBevelDark
                canvas.drawRoundRect(rect, radius, radius, keyBevelPaint)

                // Raised inner top face
                val sideInset = dp(2.2f)
                val topInset = dp(1.5f) + sinkY
                val bottomInset = if (isPressed) dp(1.8f) else dp(4.2f)
                innerBevelRect.set(
                    rect.left + sideInset,
                    rect.top + topInset,
                    rect.right - sideInset,
                    max(rect.top + topInset + dp(4f), rect.bottom - bottomInset)
                )
                keyFillPaint.color = fillColor
                canvas.drawRoundRect(innerBevelRect, max(dp(3f), radius - dp(2f)), max(dp(3f), radius - dp(2f)), keyFillPaint)

                // Top specular rim or probability accent stroke
                keyStrokePaint.strokeWidth = dp(1.2f)
                keyStrokePaint.color = if (currentPage == KeyboardPage.ALPHA && key.type == KeyType.LETTER && heat > 0.15f && !isPressed) {
                    ColorUtils.setAlphaComponent(palette.highProbStroke, (120 + heat * 135).toInt().coerceIn(0, 255))
                } else {
                    ColorUtils.setAlphaComponent(palette.keyBevelLight, 140)
                }
                canvas.drawRoundRect(innerBevelRect, max(dp(3f), radius - dp(2f)), max(dp(3f), radius - dp(2f)), keyStrokePaint)
            }

            KeyTopStyle.FLAT_SQUARE -> {
                keyFillPaint.color = fillColor
                canvas.drawRoundRect(rect, radius, radius, keyFillPaint)
                keyStrokePaint.strokeWidth = dp(1f)
                keyStrokePaint.color = if (currentPage == KeyboardPage.ALPHA && key.type == KeyType.LETTER && heat > 0.14f && !isPressed) {
                    ColorUtils.setAlphaComponent(palette.highProbStroke, (heat * 230f).toInt().coerceIn(70, 240))
                } else if (isSpecial) {
                    ColorUtils.setAlphaComponent(palette.keyBevelDark, 110)
                } else {
                    ColorUtils.setAlphaComponent(palette.keyBevelDark, 80)
                }
                canvas.drawRoundRect(rect, radius, radius, keyStrokePaint)
            }

            KeyTopStyle.ROUNDED, KeyTopStyle.PILL_CIRCLE -> {
                val shadowOffset = dp(1.5f) + heat * dp(2.0f)
                shadowRect.set(rect.left, rect.top + shadowOffset, rect.right, rect.bottom + shadowOffset)
                keyShadowPaint.color = palette.shadow
                canvas.drawRoundRect(shadowRect, radius, radius, keyShadowPaint)

                keyFillPaint.color = fillColor
                canvas.drawRoundRect(rect, radius, radius, keyFillPaint)

                if (currentPage == KeyboardPage.ALPHA && key.type == KeyType.LETTER && heat > 0.14f && !isPressed) {
                    keyStrokePaint.strokeWidth = dp(1.5f)
                    keyStrokePaint.color = ColorUtils.setAlphaComponent(
                        palette.highProbStroke,
                        (heat * 215f).toInt().coerceIn(0, 230)
                    )
                    canvas.drawRoundRect(rect, radius, radius, keyStrokePaint)
                }
            }
        }
    }

    private fun drawLetterKeyContent(canvas: Canvas, key: KeyModel, heat: Float, isPressed: Boolean) {
        val ch = key.primaryChar ?: return
        val display = if (shiftState != ShiftState.OFF) ch.uppercaseChar().toString() else ch.toString()

        val maxFitTextSize = min(key.drawRect.height() * 0.84f, key.drawRect.width() * 1.18f)
        val scaledTextSize = (baseLetterSizePx * key.currentIconScale).coerceIn(sp(10.5f), maxFitTextSize)

        val paint = if (heat > 0.30f || (config.morphDistortion > 0.65f && heat > 0.15f)) {
            boldLetterPaint
        } else {
            letterPaint
        }
        paint.textSize = scaledTextSize
        paint.textScaleX = key.currentMorphScaleX.coerceIn(0.68f, 1.32f)

        val baseColor = when {
            isPressed -> palette.highProbText
            heat > 0.22f -> ColorUtils.blendARGB(palette.keyText, palette.highProbText, heat)
            else -> palette.keyText
        }
        val alphaInt = (255f * if (isPressed) 1f else key.currentGlyphAlpha).toInt().coerceIn(115, 255)
        paint.color = ColorUtils.setAlphaComponent(baseColor, alphaInt)

        val fm = paint.fontMetrics
        val yOffset = if (config.keyTopStyle == KeyTopStyle.CLASSIC_BEVEL && !isPressed) -dp(1.2f) else 0f
        val baseline = key.drawRect.centerY() + yOffset - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(display, key.drawRect.centerX(), baseline, paint)

        // Reset textScaleX so other keys render neutrally
        paint.textScaleX = 1f

        if (config.showProbabilities && key.probability >= 0.08f && (config.intensity > 0.05f || config.morphDistortion > 0.05f)) {
            val pct = "${(key.probability * 100f).toInt()}%"
            probBadgePaint.color = ColorUtils.setAlphaComponent(
                palette.highProbStroke,
                (115 + heat * 140).toInt().coerceIn(95, 255)
            )
            canvas.drawText(
                pct,
                key.drawRect.right - dp(3.5f),
                key.drawRect.top + probBadgeSizePx + dp(2f),
                probBadgePaint
            )
        }
    }

    private fun drawSymbolKeyContent(canvas: Canvas, key: KeyModel, isPressed: Boolean) {
        val ch = resolvedSymbolChar(key)
        val display = ch?.toString() ?: key.label
        val textColor = if (isPressed) palette.highProbText else palette.keyText
        val yOffset = if (config.keyTopStyle == KeyTopStyle.CLASSIC_BEVEL && !isPressed) -dp(1.2f) else 0f
        drawTextCentered(canvas, display, key.drawRect, symbolLetterSizePx, textColor, bold = false, yOffset = yOffset)
    }

    private fun resolvedSymbolChar(key: KeyModel): Char? {
        if (currentPage == KeyboardPage.LATIN_PROG && latinShiftActive && key.shiftedChar != null) {
            return key.shiftedChar
        }
        return key.primaryChar
    }

    private fun drawSpaceContent(canvas: Canvas, key: KeyModel) {
        val rect = key.drawRect
        val scale = if (currentPage == KeyboardPage.ALPHA) key.currentIconScale else 1f
        val halfW = dp(18f) * scale
        val bracketH = dp(4.5f) * scale
        val cx = rect.centerX()
        val cy = rect.centerY() + dp(1f)

        vectorPaint.color = ColorUtils.blendARGB(palette.subText, palette.highProbStroke, key.currentHeat)
        vectorPaint.strokeWidth = dp(2.0f) * (0.9f + 0.2f * scale)
        reusablePath.reset()
        reusablePath.moveTo(cx - halfW, cy - bracketH)
        reusablePath.lineTo(cx - halfW, cy + bracketH)
        reusablePath.lineTo(cx + halfW, cy + bracketH)
        reusablePath.lineTo(cx + halfW, cy - bracketH)
        canvas.drawPath(reusablePath, vectorPaint)
    }

    private fun drawShiftIcon(canvas: Canvas, rect: RectF, isLit: Boolean) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = dp(8.5f)

        reusablePath.reset()
        reusablePath.moveTo(cx, cy - s)
        reusablePath.lineTo(cx + s, cy + s * 0.1f)
        reusablePath.lineTo(cx + s * 0.42f, cy + s * 0.1f)
        reusablePath.lineTo(cx + s * 0.42f, cy + s * 0.85f)
        reusablePath.lineTo(cx - s * 0.42f, cy + s * 0.85f)
        reusablePath.lineTo(cx - s * 0.42f, cy + s * 0.1f)
        reusablePath.lineTo(cx - s, cy + s * 0.1f)
        reusablePath.close()

        if (!isLit) {
            vectorPaint.color = palette.keyText
            vectorPaint.strokeWidth = dp(1.9f)
            canvas.drawPath(reusablePath, vectorPaint)
        } else {
            vectorFillPaint.color = palette.actionBg
            canvas.drawPath(reusablePath, vectorFillPaint)
            if (currentPage == KeyboardPage.ALPHA && shiftState == ShiftState.CAPS_LOCK) {
                vectorPaint.color = palette.actionBg
                vectorPaint.strokeWidth = dp(2.2f)
                canvas.drawLine(cx - s * 0.65f, cy + s * 1.25f, cx + s * 0.65f, cy + s * 1.25f, vectorPaint)
            }
        }
    }

    private fun drawBackspaceIcon(canvas: Canvas, rect: RectF, isPressed: Boolean) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = dp(11f)
        val h = dp(7.2f)

        vectorPaint.color = if (isPressed) palette.highProbText else palette.keyText
        vectorPaint.strokeWidth = dp(2.1f)

        reusablePath.reset()
        reusablePath.moveTo(cx - w, cy)
        reusablePath.lineTo(cx - w * 0.42f, cy - h)
        reusablePath.lineTo(cx + w, cy - h)
        reusablePath.lineTo(cx + w, cy + h)
        reusablePath.lineTo(cx - w * 0.42f, cy + h)
        reusablePath.close()
        canvas.drawPath(reusablePath, vectorPaint)

        val xSize = dp(3.3f)
        val xCenter = cx + w * 0.24f
        canvas.drawLine(xCenter - xSize, cy - xSize, xCenter + xSize, cy + xSize, vectorPaint)
        canvas.drawLine(xCenter + xSize, cy - xSize, xCenter - xSize, cy + xSize, vectorPaint)
    }

    private fun drawEnterIcon(canvas: Canvas, rect: RectF) {
        val label = when (imeAction) {
            EditorInfo.IME_ACTION_SEARCH -> "Go"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> null
        }
        if (label != null) {
            drawTextCentered(canvas, label, rect, specialLabelSizePx, palette.actionText, bold = true)
            return
        }

        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = dp(8.5f)
        val h = dp(5.5f)
        vectorPaint.color = palette.actionText
        vectorPaint.strokeWidth = dp(2.1f)
        reusablePath.reset()
        reusablePath.moveTo(cx + w, cy - h)
        reusablePath.lineTo(cx + w, cy + h * 0.4f)
        reusablePath.lineTo(cx - w, cy + h * 0.4f)
        canvas.drawPath(reusablePath, vectorPaint)

        val ah = dp(4f)
        canvas.drawLine(cx - w, cy + h * 0.4f, cx - w + ah, cy + h * 0.4f - ah, vectorPaint)
        canvas.drawLine(cx - w, cy + h * 0.4f, cx - w + ah, cy + h * 0.4f + ah, vectorPaint)
    }

    private fun drawKeyPreview(canvas: Canvas, key: KeyModel) {
        val display = when (key.type) {
            KeyType.LETTER -> {
                val ch = key.primaryChar ?: return
                if (shiftState != ShiftState.OFF) ch.uppercaseChar().toString() else ch.toString()
            }
            KeyType.SYMBOL -> resolvedSymbolChar(key)?.toString() ?: return
            else -> return
        }

        val bubbleW = max(key.rect.width() * 1.25f, dp(42f))
        val bubbleH = dp(48f)
        val cx = key.rect.centerX().coerceIn(bubbleW * 0.5f + dp(4f), width - bubbleW * 0.5f - dp(4f))
        val bottom = max(bubbleH + dp(4f), key.rect.top - dp(6f))
        previewRect.set(cx - bubbleW * 0.5f, bottom - bubbleH, cx + bubbleW * 0.5f, bottom)

        previewBgPaint.color = palette.actionBg
        previewTextPaint.color = palette.actionText
        canvas.drawRoundRect(previewRect, dp(10f), dp(10f), previewBgPaint)
        val fm = previewTextPaint.fontMetrics
        val baseline = previewRect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(display, previewRect.centerX(), baseline, previewTextPaint)
    }

    private fun drawTextCentered(
        canvas: Canvas,
        text: String,
        rect: RectF,
        sizePx: Float,
        color: Int,
        bold: Boolean,
        yOffset: Float = 0f
    ) {
        val paint = if (bold) boldLetterPaint else letterPaint
        paint.textScaleX = 1f
        paint.textSize = sizePx
        paint.color = color
        val fm = paint.fontMetrics
        val baseline = rect.centerY() + yOffset - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, rect.centerX(), baseline, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                val key = findKeyAt(event.x, event.y)
                pressedKey = key
                backspaceRepeating = false
                if (key?.type == KeyType.BACKSPACE) {
                    handler.removeCallbacks(backspaceRepeatRunnable)
                    handler.postDelayed(backspaceRepeatRunnable, BACKSPACE_REPEAT_DELAY_MS)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    val key = findKeyAt(event.getX(idx), event.getY(idx))
                    if (key !== pressedKey) {
                        handler.removeCallbacks(backspaceRepeatRunnable)
                        pressedKey = key
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(backspaceRepeatRunnable)
                val released = pressedKey
                pressedKey = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (released != null) {
                    handleKeyCommit(released)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(backspaceRepeatRunnable)
                pressedKey = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleKeyCommit(key: KeyModel) {
        when (key.type) {
            KeyType.LETTER -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                val ch = key.primaryChar ?: return
                val outChar = if (shiftState != ShiftState.OFF) ch.uppercaseChar() else ch
                listener?.onCharacter(outChar)
                if (shiftState == ShiftState.SHIFTED) {
                    shiftState = ShiftState.OFF
                }
            }

            KeyType.SYMBOL -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                resolvedSymbolChar(key)?.let { listener?.onCharacter(it) }
            }

            KeyType.SPACE -> {
                triggerFeedback(KeySoundPlayer.SoundKind.SPACE)
                listener?.onSpace()
            }

            KeyType.BACKSPACE -> {
                if (!backspaceRepeating) {
                    triggerFeedback(KeySoundPlayer.SoundKind.BACKSPACE)
                    listener?.onBackspace()
                }
                backspaceRepeating = false
            }

            KeyType.ENTER -> {
                triggerFeedback(KeySoundPlayer.SoundKind.ENTER)
                listener?.onEnter()
            }

            KeyType.SHIFT -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                if (currentPage == KeyboardPage.LATIN_PROG) {
                    latinShiftActive = !latinShiftActive
                } else {
                    val now = SystemClock.uptimeMillis()
                    shiftState = when {
                        shiftState == ShiftState.CAPS_LOCK -> ShiftState.OFF
                        shiftState == ShiftState.SHIFTED && (now - lastShiftTapTimeMs) < DOUBLE_TAP_SHIFT_MS ->
                            ShiftState.CAPS_LOCK
                        shiftState == ShiftState.SHIFTED -> ShiftState.OFF
                        else -> ShiftState.SHIFTED
                    }
                    lastShiftTapTimeMs = now
                }
            }

            KeyType.TO_ALPHA -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                setPage(KeyboardPage.ALPHA)
            }

            KeyType.TO_SYMBOLS -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                setPage(KeyboardPage.SYMBOLS_NUM)
            }

            KeyType.TO_LATIN_PROG -> {
                triggerFeedback(KeySoundPlayer.SoundKind.STANDARD)
                setPage(KeyboardPage.LATIN_PROG)
            }
        }
    }

    private fun findKeyAt(x: Float, y: Float): KeyModel? {
        val rows = activeRows

        for (row in rows) {
            for (key in row) {
                if (key.type != KeyType.LETTER && key.rect.contains(x, y)) {
                    return key
                }
            }
        }

        if (currentPage == KeyboardPage.ALPHA && config.adaptiveTouchBias && config.intensity > 0.05f) {
            var bestKey: KeyModel? = null
            var bestScore = Float.MAX_VALUE
            val maxReach = dp(38f)

            for (row in rows) {
                for (key in row) {
                    if (key.type != KeyType.LETTER) continue
                    val dist = hypot(x - key.rect.centerX(), y - key.rect.centerY())
                    if (dist <= maxReach) {
                        val bias = key.currentHeat * key.rect.width() * 0.22f
                        val score = dist - bias
                        if (score < bestScore) {
                            bestScore = score
                            bestKey = key
                        }
                    }
                }
            }
            if (bestKey != null) return bestKey
        }

        var nearest: KeyModel? = null
        var nearestDist = Float.MAX_VALUE
        for (row in rows) {
            for (key in row) {
                if (key.rect.contains(x, y)) return key
                val dist = hypot(x - key.rect.centerX(), y - key.rect.centerY())
                if (dist < nearestDist) {
                    nearestDist = dist
                    nearest = key
                }
            }
        }
        return if (nearestDist <= dp(42f)) nearest else null
    }

    private fun triggerFeedback(soundKind: KeySoundPlayer.SoundKind) {
        soundPlayer?.play(config.keySoundStyle, soundKind)
        val haptic = config.hapticStrength
        if (haptic != HapticStrength.OFF) {
            try {
                val vib = vibrator
                if (vib != null && vib.hasVibrator()) {
                    vib.vibrate(VibrationEffect.createOneShot(haptic.durationMs, haptic.amplitude))
                } else {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
            } catch (_: Exception) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
    }

    private fun resolveVibrator(ctx: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private fun buildAlphaRows(): List<List<KeyModel>> = listOf(
        "qwertyuiop".map { KeyModel(KeyType.LETTER, primaryChar = it, rowIndex = 0) },
        "asdfghjkl".map { KeyModel(KeyType.LETTER, primaryChar = it, rowIndex = 1) },
        buildList {
            add(KeyModel(KeyType.SHIFT, baseWeight = 1.45f, rowIndex = 2))
            "zxcvbnm".forEach { add(KeyModel(KeyType.LETTER, primaryChar = it, rowIndex = 2)) }
            add(KeyModel(KeyType.BACKSPACE, baseWeight = 1.55f, rowIndex = 2))
        },
        listOf(
            KeyModel(KeyType.TO_SYMBOLS, label = "?123", baseWeight = 1.35f, rowIndex = 3),
            KeyModel(KeyType.TO_LATIN_PROG, label = "~À", baseWeight = 1.15f, rowIndex = 3),
            KeyModel(KeyType.SYMBOL, primaryChar = ',', baseWeight = 0.9f, rowIndex = 3),
            KeyModel(KeyType.SPACE, baseWeight = 4.1f, rowIndex = 3),
            KeyModel(KeyType.SYMBOL, primaryChar = '.', baseWeight = 0.9f, rowIndex = 3),
            KeyModel(KeyType.ENTER, baseWeight = 1.6f, rowIndex = 3)
        )
    )

    private fun buildSymbolNumRows(): List<List<KeyModel>> = listOf(
        KeyboardLayoutDefinitions.SYMBOLS_NUM_ROW_0.map { KeyModel(KeyType.SYMBOL, primaryChar = it, rowIndex = 0) },
        KeyboardLayoutDefinitions.SYMBOLS_NUM_ROW_1.map { KeyModel(KeyType.SYMBOL, primaryChar = it, rowIndex = 1) },
        buildList {
            add(KeyModel(KeyType.TO_LATIN_PROG, label = "~À", baseWeight = 1.3f, rowIndex = 2))
            KeyboardLayoutDefinitions.SYMBOLS_NUM_ROW_2.forEach {
                add(KeyModel(KeyType.SYMBOL, primaryChar = it, rowIndex = 2))
            }
            add(KeyModel(KeyType.BACKSPACE, baseWeight = 1.55f, rowIndex = 2))
        },
        listOf(
            KeyModel(KeyType.TO_ALPHA, label = "ABC", baseWeight = 1.45f, rowIndex = 3),
            KeyModel(KeyType.SYMBOL, primaryChar = ',', baseWeight = 1.0f, rowIndex = 3),
            KeyModel(KeyType.SPACE, baseWeight = 4.95f, rowIndex = 3),
            KeyModel(KeyType.SYMBOL, primaryChar = '.', baseWeight = 1.0f, rowIndex = 3),
            KeyModel(KeyType.ENTER, baseWeight = 1.6f, rowIndex = 3)
        )
    )

    private fun buildLatinProgRows(charset: CharacterSet): List<List<KeyModel>> {
        val row1Lower = KeyboardLayoutDefinitions.latinRow1(charset, shifted = false)
        val row1Upper = KeyboardLayoutDefinitions.latinRow1(charset, shifted = true)
        val row2Lower = KeyboardLayoutDefinitions.latinRow2(charset, shifted = false)
        val row2Upper = KeyboardLayoutDefinitions.latinRow2(charset, shifted = true)

        return listOf(
            KeyboardLayoutDefinitions.LATIN_PROG_ROW_0.map {
                KeyModel(KeyType.SYMBOL, primaryChar = it, rowIndex = 0)
            },
            row1Lower.indices.map { i ->
                KeyModel(
                    type = KeyType.SYMBOL,
                    primaryChar = row1Lower[i],
                    shiftedChar = row1Upper.getOrNull(i),
                    rowIndex = 1
                )
            },
            buildList {
                add(KeyModel(KeyType.SHIFT, baseWeight = 1.3f, rowIndex = 2))
                row2Lower.indices.forEach { i ->
                    add(
                        KeyModel(
                            type = KeyType.SYMBOL,
                            primaryChar = row2Lower[i],
                            shiftedChar = row2Upper.getOrNull(i),
                            rowIndex = 2
                        )
                    )
                }
                add(KeyModel(KeyType.BACKSPACE, baseWeight = 1.55f, rowIndex = 2))
            },
            listOf(
                KeyModel(KeyType.TO_ALPHA, label = "ABC", baseWeight = 1.35f, rowIndex = 3),
                KeyModel(KeyType.TO_SYMBOLS, label = "?123", baseWeight = 1.25f, rowIndex = 3),
                KeyModel(KeyType.SYMBOL, primaryChar = ',', baseWeight = 0.9f, rowIndex = 3),
                KeyModel(KeyType.SPACE, baseWeight = 4.0f, rowIndex = 3),
                KeyModel(KeyType.SYMBOL, primaryChar = '.', baseWeight = 0.9f, rowIndex = 3),
                KeyModel(KeyType.ENTER, baseWeight = 1.6f, rowIndex = 3)
            )
        )
    }

    companion object {
        private const val BACKSPACE_REPEAT_DELAY_MS = 380L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
        private const val DOUBLE_TAP_SHIFT_MS = 320L
    }
}
