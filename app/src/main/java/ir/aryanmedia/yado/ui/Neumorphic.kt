package ir.aryanmedia.yado.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * Soft pastel neumorphic surface card supporting D-pad focus glow, Air Mouse hover,
 * and gentle press/click bounce animation without heavy shadow-blur overhead.
 */
open class NeumorphicCardView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette
) : View(context) {

    var cardRadius: Float = ui.pxF(28f)
    var fillColor: Int? = null
    var accentTint: Int = YadoTheme.PASTEL_BLUE
    var selectedState: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var isAirHovered = false
    private var pressScale = 1f
    private var focusScale = 1f
    private var focusProgress = 0f
    private var shakeOffset = 0f
    private var pulseOverlayAlpha = 0f

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val auxRect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setWillNotDraw(false)
        setOnHoverListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> {
                    isAirHovered = true
                    animateFocus(true)
                    true
                }
                MotionEvent.ACTION_HOVER_EXIT -> {
                    isAirHovered = false
                    if (!isFocused) animateFocus(false)
                    true
                }
                else -> false
            }
        }
    }

    open fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        invalidate()
    }

    protected fun currentPalette(): YadoTheme.Palette = palette

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        animateFocus(gainFocus || isAirHovered)
    }

    private fun animateFocus(active: Boolean) {
        val targetScale = if (active) 1.045f else 1f
        val targetProg = if (active) 1f else 0f
        animate()
            .scaleX(targetScale * pressScale)
            .scaleY(targetScale * pressScale)
            .setDuration(150)
            .setInterpolator(DecelerateInterpolator())
            .start()
        focusScale = targetScale
        ValueAnimator.ofFloat(focusProgress, targetProg).apply {
            duration = 150
            addUpdateListener {
                focusProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private var lastTouchRawX = -1f
    private var lastTouchRawY = -1f

    fun playPressBounce() {
        animate().cancel()
        scaleX = 0.93f
        scaleY = 0.93f
        animate()
            .scaleX(focusScale)
            .scaleY(focusScale)
            .setDuration(240)
            .setInterpolator(OvershootInterpolator(2.0f))
            .start()
        if (lastTouchRawX >= 0f && lastTouchRawY >= 0f) {
            SparkleBus.emitScreen(lastTouchRawX, lastTouchRawY)
        } else {
            SparkleBus.emitViewCenter(this)
        }
    }

    fun playWrongShake() {
        ValueAnimator.ofFloat(0f, -18f, 18f, -12f, 12f, -6f, 0f).apply {
            duration = 380
            addUpdateListener {
                shakeOffset = it.animatedValue as Float
                translationX = shakeOffset
            }
            start()
        }
        alpha = 0.52f
    }

    fun playCorrectPop() {
        animate().cancel()
        animate()
            .scaleX(1.10f)
            .scaleY(1.10f)
            .setDuration(190)
            .setInterpolator(OvershootInterpolator(2.2f))
            .withEndAction {
                animate().scaleX(1.03f).scaleY(1.03f).setDuration(160).start()
            }
            .start()
        SparkleBus.emitViewCenter(this)
        ValueAnimator.ofFloat(0.45f, 0f).apply {
            duration = 460
            addUpdateListener {
                pulseOverlayAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchRawX = event.rawX
                lastTouchRawY = event.rawY
                pressScale = 0.94f
                animate().scaleX(focusScale * pressScale).scaleY(focusScale * pressScale).setDuration(80).start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pressScale = 1f
                animate().scaleX(focusScale).scaleY(focusScale).setDuration(140).start()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (drawCustomCard(canvas, w, h)) return

        val pad = ui.pxF(9f)
        if (w <= pad * 2 || h <= pad * 2) return

        val off = ui.pxF(5f)
        // Bottom-right soft neumorphic shadow (two layered passes -> crisp, zero BlurMaskFilter cost)
        val skipPlate = shouldSkipBackingPlate()
        if (!skipPlate) {
            auxRect.set(pad + off, pad + off, w - pad + off * 0.6f, h - pad + off * 0.6f)
            shadowPaint.color = withAlpha(palette.darkShadow, 150)
            canvas.drawRoundRect(auxRect, cardRadius, cardRadius, shadowPaint)

            // Top-left warm highlight
            auxRect.set(pad - off * 0.65f, pad - off * 0.65f, w - pad - off * 0.35f, h - pad - off * 0.35f)
            shadowPaint.color = withAlpha(palette.lightShadow, if (palette.dark) 80 else 210)
            canvas.drawRoundRect(auxRect, cardRadius, cardRadius, shadowPaint)
        }

        // Main card body (skip backing plate for transparent rounded 3D artwork cards)
        rect.set(pad, pad, w - pad, h - pad)
        if (!skipPlate) {
            bodyPaint.color = fillColor ?: palette.surface
            canvas.drawRoundRect(rect, cardRadius, cardRadius, bodyPaint)

            // Subtle inner rim
            borderPaint.strokeWidth = ui.pxF(2f)
            borderPaint.color = if (selectedState) accentTint else withAlpha(palette.lightShadow, if (palette.dark) 75 else 215)
            canvas.drawRoundRect(rect, cardRadius, cardRadius, borderPaint)
        }

        // Card-specific foreground content
        drawCardContent(canvas, rect)

        // Celebratory green tint flash
        if (pulseOverlayAlpha > 0.01f) {
            bodyPaint.color = withAlpha(YadoTheme.PASTEL_MINT, (pulseOverlayAlpha * 255).toInt())
            canvas.drawRoundRect(rect, cardRadius, cardRadius, bodyPaint)
        }

        // Clear TV focus / Air Mouse hover glow ring
        if (focusProgress > 0.02f || selectedState) {
            val p = maxOf(focusProgress, if (selectedState) 0.7f else 0f)
            focusPaint.strokeWidth = ui.pxF(5.5f)
            focusPaint.color = withAlpha(if (selectedState) YadoTheme.PASTEL_MINT else palette.focusRing, (p * 255).toInt())
            auxRect.set(rect.left - ui.pxF(2.5f), rect.top - ui.pxF(2.5f), rect.right + ui.pxF(2.5f), rect.bottom + ui.pxF(2.5f))
            canvas.drawRoundRect(auxRect, cardRadius + ui.pxF(2f), cardRadius + ui.pxF(2f), focusPaint)
        }
    }

    protected fun currentFocusProgress(): Float = focusProgress
    protected fun currentPulseAlpha(): Float = pulseOverlayAlpha
    protected open fun drawCustomCard(canvas: Canvas, w: Float, h: Float): Boolean = false

    protected open fun shouldSkipBackingPlate(): Boolean = false

    protected open fun drawCardContent(canvas: Canvas, bounds: RectF) {}

    companion object {
        fun withAlpha(color: Int, alpha: Int): Int {
            return (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)
        }
    }
}

/**
 * Draws an image card (menu PNG WebP or item thumbnail) inside a soft neumorphic frame,
 * or renders a clean native pastel card with Font Awesome icon + Koodak Bold Persian label
 * when [cardAsset] is null as a safe fallback.
 */
class ImageCardView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val loadBitmap: ((Bitmap?) -> Unit) -> Unit
) : NeumorphicCardView(context, ui, palette) {

    var bitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }
    var fallbackIcon: String? = null
    var titleText: String? = null
    var showBottomLabel: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var emphasizeBottomLabel: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var imageFillOnly: Boolean = false
    var fullImageAspect: Boolean = false
    var locked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val lockBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lockBadgeRect = RectF()

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val clipPath = Path()
    private val imgRect = RectF()
    private var requested = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!requested && bitmap == null) {
            requested = true
            loadBitmap { bmp ->
                if (bmp != null) {
                    post {
                        bitmap = bmp
                    }
                }
            }
        }
    }

    override fun shouldSkipBackingPlate(): Boolean = imageFillOnly && bitmap != null && !bitmap!!.isRecycled

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            if (imageFillOnly) {
                drawCenterInside(canvas, bmp, bounds)
                if (locked) drawLockBadge(canvas, bounds)
                return
            }
            val showLbl = showBottomLabel && !titleText.isNullOrEmpty()
            val lblInitSize = if (emphasizeBottomLabel) {
                (bounds.height() * 0.095f).coerceIn(ui.pxF(28f), ui.pxF(52f))
            } else {
                ui.pxF(26f)
            }
            val labelSpace = if (showLbl) {
                if (emphasizeBottomLabel) lblInitSize * 1.55f else ui.pxF(44f)
            } else {
                0f
            }
            val inset = ui.pxF(10f)
            imgRect.set(
                bounds.left + inset,
                bounds.top + inset,
                bounds.right - inset,
                bounds.bottom - inset - labelSpace
            )
            val innerRadius = maxOf(ui.pxF(14f), cardRadius - inset)
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(imgRect, innerRadius, innerRadius, Path.Direction.CW)
            canvas.clipPath(clipPath)
            if (fullImageAspect) {
                drawCenterCrop(canvas, bmp, imgRect)
            } else {
                drawCenterInside(canvas, bmp, imgRect)
            }
            canvas.restore()

            if (labelSpace > 0f) {
                if (emphasizeBottomLabel) {
                    drawFittedLabelCentered(
                        canvas,
                        titleText!!,
                        bounds.centerX(),
                        bounds.bottom - labelSpace / 2f - ui.pxF(4f),
                        bounds.width() - ui.pxF(28f),
                        lblInitSize,
                        currentPalette().textPrimary
                    )
                } else {
                    drawFittedLabel(
                        canvas,
                        titleText!!,
                        bounds.centerX(),
                        bounds.bottom - ui.pxF(16f),
                        bounds.width() - ui.pxF(28f),
                        lblInitSize,
                        currentPalette().textPrimary
                    )
                }
            }
        } else if (!titleText.isNullOrEmpty()) {
            // Native pastel neumorphic menu card (for missing PNGs or fallback)
            val pal = currentPalette()
            val cx = bounds.centerX()
            val cy = bounds.centerY()
            val circleR = min(bounds.width(), bounds.height()) * 0.24f
            val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(accentTint, if (pal.dark) 70 else 95)
            }
            canvas.drawCircle(cx, cy - ui.pxF(22f), circleR, circlePaint)

            if (!fallbackIcon.isNullOrEmpty()) {
                iconPaint.color = accentTint
                iconPaint.textSize = circleR * 0.92f
                val fm = iconPaint.fontMetrics
                val ty = (cy - ui.pxF(22f)) - (fm.ascent + fm.descent) / 2f
                canvas.drawText(fallbackIcon!!, cx, ty, iconPaint)
            }

            drawFittedLabel(
                canvas,
                titleText!!,
                cx,
                bounds.bottom - ui.pxF(28f),
                bounds.width() - ui.pxF(36f),
                ui.pxF(34f),
                pal.textPrimary
            )
        }
        if (locked) drawLockBadge(canvas, bounds)
    }

    private fun drawLockBadge(canvas: Canvas, bounds: RectF) {
        val badgeSize = (min(bounds.width(), bounds.height()) * 0.21f).coerceIn(ui.pxF(40f), ui.pxF(66f))
        val margin = ui.pxF(14f)
        lockBadgeRect.set(
            bounds.left + margin,
            bounds.top + margin,
            bounds.left + margin + badgeSize,
            bounds.top + margin + badgeSize
        )
        lockBadgeBgPaint.color = Color.argb(215, 28, 34, 54)
        canvas.drawRoundRect(lockBadgeRect, badgeSize * 0.34f, badgeSize * 0.34f, lockBadgeBgPaint)

        iconPaint.color = YadoTheme.PASTEL_YELLOW
        iconPaint.textSize = badgeSize * 0.48f
        val fm = iconPaint.fontMetrics
        val ty = lockBadgeRect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(FaIcons.LOCK, lockBadgeRect.centerX(), ty, iconPaint)
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        val out = RectF(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, null, out, bmpPaint)
    }

    private fun drawCenterInside(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = min(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        val out = RectF(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, null, out, bmpPaint)
    }

    private fun drawFittedLabel(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        maxWidth: Float,
        initialSize: Float,
        color: Int
    ) {
        textPaint.color = color
        var sz = initialSize
        textPaint.textSize = sz
        while (textPaint.measureText(text) > maxWidth && sz > ui.pxF(16f)) {
            sz -= 1.5f
            textPaint.textSize = sz
        }
        canvas.drawText(text, cx, baselineY, textPaint)
    }

    private fun drawFittedLabelCentered(
        canvas: Canvas,
        text: String,
        cx: Float,
        centerY: Float,
        maxWidth: Float,
        initialSize: Float,
        color: Int
    ) {
        textPaint.color = color
        var sz = initialSize
        textPaint.textSize = sz
        while (textPaint.measureText(text) > maxWidth && sz > ui.pxF(16f)) {
            sz -= 1.5f
            textPaint.textSize = sz
        }
        val fm = textPaint.fontMetrics
        val baseline = centerY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
    }
}

/**
 * Layered card for animal quizzes:
 * - Main 16:9 full-body image card at the bottom/back with full neumorphic shadow & focus glow.
 * - Smaller 1:1 close-up portrait card centered horizontally over the top edge, overlapping ~18%
 *   onto the 16:9 card and tilted slightly clockwise (+6.5 deg) for a playful sticker look.
 */
class AnimalLayeredCardView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val loadWideBitmap: ((Bitmap?) -> Unit) -> Unit,
    private val loadSquareBitmap: ((Bitmap?) -> Unit) -> Unit
) : NeumorphicCardView(context, ui, palette) {

    var wideBitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    var squareBitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    var revealedLabel: String? = null
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val clipPath = Path()
    private val wideRect = RectF()
    private val sqRect = RectF()
    private val innerRect = RectF()
    private val auxRect = RectF()
    private val drawDst = RectF()
    private var requested = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!requested) {
            requested = true
            if (wideBitmap == null) {
                loadWideBitmap { bmp ->
                    if (bmp != null) post { wideBitmap = bmp }
                }
            }
            if (squareBitmap == null) {
                loadSquareBitmap { bmp ->
                    if (bmp != null) post { squareBitmap = bmp }
                }
            }
        }
    }

    override fun drawCustomCard(canvas: Canvas, w: Float, h: Float): Boolean {
        val pad = ui.pxF(CHROME_PAD_REF)
        if (w <= pad * 2f || h <= pad * 2f) return true

        val pal = currentPalette()
        val availW = (w - pad * 2f).coerceAtLeast(1f)
        val availH = (h - pad * 2f).coerceAtLeast(1f)
        val wideW = min(availW, availH / LAYERED_HEIGHT_RATIO)
        val wideH = wideW * WIDE_ASPECT_INV
        val sqSide = wideW * SQ_SIZE_RATIO

        val wideLeft = (w - wideW) / 2f
        val wideTop = h - pad - wideH
        wideRect.set(wideLeft, wideTop, wideLeft + wideW, wideTop + wideH)

        val wideRad = maxOf(ui.pxF(16f), wideW * 0.032f)
        val off = ui.pxF(4.5f)

        // 1) Soft neumorphic shadow & highlight for the 16:9 main card
        auxRect.set(wideRect.left + off, wideRect.top + off, wideRect.right + off * 0.6f, wideRect.bottom + off * 0.6f)
        shadowPaint.color = withAlpha(pal.darkShadow, 150)
        canvas.drawRoundRect(auxRect, wideRad, wideRad, shadowPaint)

        auxRect.set(wideRect.left - off * 0.6f, wideRect.top - off * 0.6f, wideRect.right - off * 0.3f, wideRect.bottom - off * 0.3f)
        shadowPaint.color = withAlpha(pal.lightShadow, if (pal.dark) 80 else 210)
        canvas.drawRoundRect(auxRect, wideRad, wideRad, shadowPaint)

        // 2) Main 16:9 card body
        bodyPaint.color = fillColor ?: pal.surface
        canvas.drawRoundRect(wideRect, wideRad, wideRad, bodyPaint)

        rimPaint.strokeWidth = ui.pxF(2f)
        rimPaint.color = if (selectedState) YadoTheme.PASTEL_MINT else withAlpha(pal.lightShadow, if (pal.dark) 85 else 220)
        canvas.drawRoundRect(wideRect, wideRad, wideRad, rimPaint)

        val wideInset = maxOf(ui.pxF(6f), wideW * 0.013f)
        innerRect.set(wideRect.left + wideInset, wideRect.top + wideInset, wideRect.right - wideInset, wideRect.bottom - wideInset)
        val wideInnerRad = maxOf(ui.pxF(10f), wideRad - wideInset * 0.8f)

        val wb = wideBitmap
        if (wb != null && !wb.isRecycled) {
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(innerRect, wideInnerRad, wideInnerRad, Path.Direction.CW)
            canvas.clipPath(clipPath)
            drawCenterCrop(canvas, wb, innerRect)
            canvas.restore()
        }

        // 3) Celebratory mint flash overlay on the 16:9 card
        val pulseAlpha = currentPulseAlpha()
        if (pulseAlpha > 0.01f) {
            bodyPaint.color = withAlpha(YadoTheme.PASTEL_MINT, (pulseAlpha * 255).toInt())
            canvas.drawRoundRect(wideRect, wideRad, wideRad, bodyPaint)
        }

        // 4) TV focus / selection glow ring around the 16:9 card (drawn behind the overlapping 1:1 sticker)
        val focusProg = currentFocusProgress()
        val ringProg = maxOf(focusProg, if (selectedState) 0.78f else 0f)
        if (ringProg > 0.02f) {
            val ringColor = if (selectedState) YadoTheme.PASTEL_MINT else pal.focusRing
            focusPaint.strokeWidth = ui.pxF(5.5f)
            focusPaint.color = withAlpha(ringColor, (ringProg * 255).toInt())
            auxRect.set(
                wideRect.left - ui.pxF(2.5f),
                wideRect.top - ui.pxF(2.5f),
                wideRect.right + ui.pxF(2.5f),
                wideRect.bottom + ui.pxF(2.5f)
            )
            canvas.drawRoundRect(auxRect, wideRad + ui.pxF(2f), wideRad + ui.pxF(2f), focusPaint)
        }

        // 5) Smaller 1:1 portrait card, centered above and overlapping the top edge of the 16:9 card, tilted right
        val sqCx = wideRect.centerX()
        val sqCy = wideRect.top + sqSide * OVERLAP_RATIO - sqSide / 2f
        sqRect.set(sqCx - sqSide / 2f, sqCy - sqSide / 2f, sqCx + sqSide / 2f, sqCy + sqSide / 2f)
        val sqRad = maxOf(ui.pxF(10f), sqSide * 0.13f)
        val sqInset = maxOf(ui.pxF(4f), sqSide * 0.042f)
        val sqShDx = ui.pxF(3f)
        val sqShDy = ui.pxF(5f)

        canvas.save()
        canvas.rotate(ROTATION_DEG, sqCx, sqCy)

        // Sticker drop shadow
        auxRect.set(sqRect.left + sqShDx, sqRect.top + sqShDy, sqRect.right + sqShDx, sqRect.bottom + sqShDy)
        shadowPaint.color = withAlpha(if (pal.dark) Color.BLACK else Color.parseColor("#2B3A55"), if (pal.dark) 125 else 68)
        canvas.drawRoundRect(auxRect, sqRad, sqRad, shadowPaint)

        // Clean sticker frame
        bodyPaint.color = if (pal.dark) Color.parseColor("#2B3046") else Color.WHITE
        canvas.drawRoundRect(sqRect, sqRad, sqRad, bodyPaint)

        // 1:1 portrait bitmap inside rounded clip
        innerRect.set(sqRect.left + sqInset, sqRect.top + sqInset, sqRect.right - sqInset, sqRect.bottom - sqInset)
        val sqInnerRad = maxOf(ui.pxF(6f), sqRad - sqInset * 0.85f)
        val sb = squareBitmap
        if (sb != null && !sb.isRecycled) {
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(innerRect, sqInnerRad, sqInnerRad, Path.Direction.CW)
            canvas.clipPath(clipPath)
            drawCenterCrop(canvas, sb, innerRect)
            canvas.restore()
        }

        if (pulseAlpha > 0.01f) {
            bodyPaint.color = withAlpha(YadoTheme.PASTEL_MINT, (pulseAlpha * 180).toInt())
            canvas.drawRoundRect(sqRect, sqRad, sqRad, bodyPaint)
        }

        // Subtle rim (lights up harmoniously with focus / selected state)
        if (ringProg > 0.02f) {
            rimPaint.strokeWidth = ui.pxF(3.5f)
            rimPaint.color = withAlpha(if (selectedState) YadoTheme.PASTEL_MINT else pal.focusRing, (ringProg * 255).toInt())
        } else {
            rimPaint.strokeWidth = ui.pxF(2f)
            rimPaint.color = if (pal.dark) withAlpha(pal.lightShadow, 145) else withAlpha(pal.divider, 235)
        }
        canvas.drawRoundRect(sqRect, sqRad, sqRad, rimPaint)

        canvas.restore()

        // 6) Revealed name pill (shown immediately after correct answer in SOUND_TO_IMAGE)
        val lbl = revealedLabel
        if (!lbl.isNullOrEmpty()) {
            val pillMaxW = (wideRect.width() - ui.pxF(36f)).coerceAtLeast(ui.pxF(80f))
            val padX = maxOf(ui.pxF(18f), wideW * 0.045f)
            var sz = (wideH * 0.145f).coerceIn(ui.pxF(28f), ui.pxF(54f))
            textPaint.textSize = sz
            while (textPaint.measureText(lbl) > pillMaxW - padX * 2f && sz > ui.pxF(18f)) {
                sz -= 1.5f
                textPaint.textSize = sz
            }
            val textW = textPaint.measureText(lbl)
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val pillW = (textW + padX * 2f).coerceAtMost(pillMaxW)
            val pillH = textH + maxOf(ui.pxF(14f), sz * 0.36f)
            val pillBottom = wideRect.bottom - maxOf(ui.pxF(8f), wideInset * 1.15f)
            val pillLeft = wideRect.centerX() - pillW / 2f
            val pillRect = RectF(pillLeft, pillBottom - pillH, pillLeft + pillW, pillBottom)
            val pillRad = pillH / 2f

            // Subtle drop shadow
            auxRect.set(pillRect.left, pillRect.top + ui.pxF(3f), pillRect.right, pillRect.bottom + ui.pxF(3f))
            shadowPaint.color = withAlpha(if (pal.dark) Color.BLACK else Color.parseColor("#2B3A55"), if (pal.dark) 110 else 48)
            canvas.drawRoundRect(auxRect, pillRad, pillRad, shadowPaint)

            // Frosted pill body + mint rim
            bodyPaint.color = withAlpha(if (pal.dark) Color.parseColor("#222638") else Color.WHITE, 242)
            canvas.drawRoundRect(pillRect, pillRad, pillRad, bodyPaint)
            rimPaint.strokeWidth = ui.pxF(2.5f)
            rimPaint.color = withAlpha(YadoTheme.PASTEL_MINT, 235)
            canvas.drawRoundRect(pillRect, pillRad, pillRad, rimPaint)

            textPaint.color = pal.textPrimary
            val baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(lbl, pillRect.centerX(), baseline, textPaint)
        }
        return true
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        drawDst.set(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, null, drawDst, bmpPaint)
    }

    companion object {
        const val CHROME_PAD_REF = 10f
        const val WIDE_ASPECT_INV = 9f / 16f
        const val SQ_SIZE_RATIO = 0.30f
        const val OVERLAP_RATIO = 0.18f
        const val ROTATION_DEG = 6.5f
        // wideH/wideW + sqSide*(1-overlap)/wideW + rotated corner headroom
        const val LAYERED_HEIGHT_RATIO = WIDE_ASPECT_INV + SQ_SIZE_RATIO * (1f - OVERLAP_RATIO) + 0.068f * SQ_SIZE_RATIO
    }
}
