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
 * Playful Kids Claymorphism surface card supporting D-pad focus halo, Air Mouse hover,
 * tactile 3D bottom clay lip, and Disney Squash & Stretch press bounce without BlurMaskFilter cost.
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
    private var pressScaleX = 1f
    private var pressScaleY = 1f
    private var pressedFraction = 0f
    private var focusScale = 1f
    private var focusProgress = 0f
    private var shakeOffset = 0f
    private var pulseOverlayAlpha = 0f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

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
    protected fun currentPressedFraction(): Float = pressedFraction

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        animateFocus(gainFocus || isAirHovered)
    }

    private fun animateFocus(active: Boolean) {
        val targetScale = if (active) 1.045f else 1f
        val targetProg = if (active) 1f else 0f
        animate()
            .scaleX(targetScale * pressScaleX)
            .scaleY(targetScale * pressScaleY)
            .setDuration(160)
            .setInterpolator(DecelerateInterpolator())
            .start()
        focusScale = targetScale
        ValueAnimator.ofFloat(focusProgress, targetProg).apply {
            duration = 160
            addUpdateListener {
                focusProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private var lastTouchRawX = -1f
    private var lastTouchRawY = -1f

    /** Disney Squash & Stretch tactile clay squish followed by elastic spring-back. */
    fun playPressBounce() {
        animate().cancel()
        scaleX = focusScale * 1.06f
        scaleY = focusScale * 0.91f
        pressedFraction = 1f
        invalidate()
        animate()
            .scaleX(focusScale)
            .scaleY(focusScale)
            .setDuration(260)
            .setInterpolator(OvershootInterpolator(2.3f))
            .withEndAction {
                pressedFraction = 0f
                invalidate()
            }
            .start()
        if (lastTouchRawX >= 0f && lastTouchRawY >= 0f) {
            SparkleBus.emitScreen(lastTouchRawX, lastTouchRawY)
        } else {
            SparkleBus.emitViewCenter(this)
        }
    }

    /** Playful cartoon tilt-wiggle for wrong quiz choices (gentle, non-punitive). */
    fun playWrongShake() {
        ValueAnimator.ofFloat(0f, -18f, 18f, -12f, 12f, -6f, 0f).apply {
            duration = 380
            addUpdateListener {
                shakeOffset = it.animatedValue as Float
                translationX = shakeOffset
                rotation = (shakeOffset / 18f) * 3.8f
            }
            start()
        }
        alpha = 0.54f
    }

    /** Joyful elastic pop + mint sparkle burst for correct quiz answers. */
    fun playCorrectPop() {
        animate().cancel()
        animate()
            .scaleX(1.12f)
            .scaleY(1.12f)
            .setDuration(200)
            .setInterpolator(OvershootInterpolator(2.4f))
            .withEndAction {
                animate().scaleX(1.03f).scaleY(1.03f).setDuration(170).start()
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
                pressScaleX = 1.045f
                pressScaleY = 0.925f
                pressedFraction = 1f
                invalidate()
                animate()
                    .scaleX(focusScale * pressScaleX)
                    .scaleY(focusScale * pressScaleY)
                    .setDuration(80)
                    .start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pressScaleX = 1f
                pressScaleY = 1f
                pressedFraction = 0f
                invalidate()
                animate()
                    .scaleX(focusScale)
                    .scaleY(focusScale)
                    .setDuration(180)
                    .setInterpolator(OvershootInterpolator(1.9f))
                    .start()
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

        val skipPlate = shouldSkipBackingPlate()
        rect.set(pad, pad * 0.7f, w - pad, h - pad * 1.15f)
        val lipDepth = ui.pxF(6.5f)

        if (!skipPlate) {
            ClayDraw.drawClaySurface(
                canvas = canvas,
                bounds = rect,
                radius = cardRadius,
                fillColor = fillColor ?: palette.surface,
                palette = palette,
                ui = ui,
                lipDepth = lipDepth,
                pressedFraction = pressedFraction,
                accentBorderColor = if (selectedState) accentTint else null,
                showSpecularPill = true
            )
        }

        // Content rect sits neatly inside the top face of the clay block (above the 3D bottom lip)
        val contentRect = if (skipPlate) {
            rect
        } else {
            val pressShift = (lipDepth * 0.65f) * pressedFraction
            val effLip = (lipDepth - pressShift).coerceAtLeast(ui.pxF(1.5f))
            RectF(rect.left, rect.top + pressShift, rect.right, rect.bottom - effLip)
        }

        drawCardContent(canvas, contentRect)

        // Celebratory mint tint flash
        if (pulseOverlayAlpha > 0.01f) {
            bodyPaint.color = withAlpha(YadoTheme.PASTEL_MINT, (pulseOverlayAlpha * 255).toInt())
            canvas.drawRoundRect(contentRect, cardRadius, cardRadius, bodyPaint)
        }

        // Double-layered clay TV focus / Air Mouse hover halo
        if (focusProgress > 0.02f || selectedState) {
            val p = maxOf(focusProgress, if (selectedState) 0.80f else 0f)
            val ringCol = if (selectedState) YadoTheme.PASTEL_MINT else palette.focusRing
            ClayDraw.drawClayFocusHalo(canvas, rect, cardRadius, ringCol, p, ui)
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
 * Draws an image card (menu 3D clay WebP or item thumbnail) inside a soft puffy clay frame,
 * or renders a clean native pastel clay card with Font Awesome icon + Koodak Bold Persian label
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
    var showQuizBadge: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val lockBadgeRect = RectF()
    private val quizBadgeRect = RectF()
    private val medallionRect = RectF()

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
            // Native pastel claymorphism menu card (for missing PNGs or fallback)
            val pal = currentPalette()
            val cx = bounds.centerX()
            val cy = bounds.centerY() - ui.pxF(20f)
            val medSide = min(bounds.width(), bounds.height()) * 0.44f
            medallionRect.set(cx - medSide / 2f, cy - medSide / 2f, cx + medSide / 2f, cy + medSide / 2f)
            val medFill = YadoTheme.blendColor(pal.surface, accentTint, if (pal.dark) 0.34f else 0.42f)
            ClayDraw.drawClaySurface(
                canvas = canvas,
                bounds = medallionRect,
                radius = medSide * 0.36f,
                fillColor = medFill,
                palette = pal,
                ui = ui,
                lipDepth = ui.pxF(4.5f),
                showSpecularPill = true
            )

            if (!fallbackIcon.isNullOrEmpty()) {
                iconPaint.color = if (pal.dark) accentTint else YadoTheme.BRAND_NAVY
                iconPaint.textSize = medSide * 0.46f
                val fm = iconPaint.fontMetrics
                val ty = (cy - ui.pxF(2f)) - (fm.ascent + fm.descent) / 2f
                canvas.drawText(fallbackIcon!!, cx, ty, iconPaint)
            }

            drawFittedLabel(
                canvas,
                titleText!!,
                cx,
                bounds.bottom - ui.pxF(24f),
                bounds.width() - ui.pxF(36f),
                ui.pxF(34f),
                pal.textPrimary
            )
        }
        if (showQuizBadge) drawQuizBadge(canvas, bounds)
        if (locked) drawLockBadge(canvas, bounds)
    }

    private fun drawQuizBadge(canvas: Canvas, bounds: RectF) {
        val pal = currentPalette()
        val badgeSize = (min(bounds.width(), bounds.height()) * 0.21f).coerceIn(ui.pxF(36f), ui.pxF(60f))
        val margin = ui.pxF(12f)
        quizBadgeRect.set(
            bounds.right - margin - badgeSize,
            bounds.top + margin,
            bounds.right - margin,
            bounds.top + margin + badgeSize
        )
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = quizBadgeRect,
            radius = badgeSize * 0.44f,
            fillColor = YadoTheme.PASTEL_CORAL,
            palette = pal,
            ui = ui,
            lipDepth = ui.pxF(3.5f),
            accentBorderColor = withAlpha(Color.WHITE, 210),
            showSpecularPill = false
        )
        iconPaint.color = Color.parseColor("#FFF4B8")
        iconPaint.textSize = badgeSize * 0.48f
        val fm = iconPaint.fontMetrics
        val ty = (quizBadgeRect.centerY() - ui.pxF(1.5f)) - (fm.ascent + fm.descent) / 2f
        canvas.drawText(FaIcons.STAR, quizBadgeRect.centerX(), ty, iconPaint)
    }

    private fun drawLockBadge(canvas: Canvas, bounds: RectF) {
        val pal = currentPalette()
        val badgeSize = (min(bounds.width(), bounds.height()) * 0.22f).coerceIn(ui.pxF(42f), ui.pxF(68f))
        val margin = ui.pxF(12f)
        lockBadgeRect.set(
            bounds.left + margin,
            bounds.top + margin,
            bounds.left + margin + badgeSize,
            bounds.top + margin + badgeSize
        )
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = lockBadgeRect,
            radius = badgeSize * 0.38f,
            fillColor = Color.parseColor("#30385E"),
            palette = pal,
            ui = ui,
            lipDepth = ui.pxF(4f),
            accentBorderColor = withAlpha(YadoTheme.PASTEL_YELLOW, 220),
            showSpecularPill = false
        )

        iconPaint.color = YadoTheme.PASTEL_YELLOW
        iconPaint.textSize = badgeSize * 0.46f
        val fm = iconPaint.fontMetrics
        val ty = (lockBadgeRect.centerY() - ui.pxF(1.5f)) - (fm.ascent + fm.descent) / 2f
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
 * Layered clay card for animal quizzes:
 * - Main 16:9 full-body image card at the bottom/back with full puffy clay lip & focus halo.
 * - Smaller 1:1 close-up portrait clay sticker centered horizontally over the top edge,
 *   overlapping ~18% onto the 16:9 card and tilted slightly clockwise (+6.5 deg).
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
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val clipPath = Path()
    private val wideRect = RectF()
    private val sqRect = RectF()
    private val innerRect = RectF()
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

        val wideRad = maxOf(ui.pxF(18f), wideW * 0.036f)
        val wideLip = ui.pxF(6f)

        // 1) Main 16:9 puffy clay card
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = wideRect,
            radius = wideRad,
            fillColor = fillColor ?: pal.surface,
            palette = pal,
            ui = ui,
            lipDepth = wideLip,
            pressedFraction = currentPressedFraction(),
            accentBorderColor = if (selectedState) YadoTheme.PASTEL_MINT else null,
            showSpecularPill = false
        )

        val wideInset = maxOf(ui.pxF(6f), wideW * 0.013f)
        innerRect.set(
            wideRect.left + wideInset,
            wideRect.top + wideInset,
            wideRect.right - wideInset,
            wideRect.bottom - wideLip - wideInset
        )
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

        // 2) Celebratory mint flash overlay on the 16:9 card
        val pulseAlpha = currentPulseAlpha()
        if (pulseAlpha > 0.01f) {
            bodyPaint.color = withAlpha(YadoTheme.PASTEL_MINT, (pulseAlpha * 255).toInt())
            canvas.drawRoundRect(wideRect, wideRad, wideRad, bodyPaint)
        }

        // 3) TV focus / selection clay halo around the 16:9 card (drawn behind the overlapping 1:1 sticker)
        val focusProg = currentFocusProgress()
        val ringProg = maxOf(focusProg, if (selectedState) 0.78f else 0f)
        if (ringProg > 0.02f) {
            val ringColor = if (selectedState) YadoTheme.PASTEL_MINT else pal.focusRing
            ClayDraw.drawClayFocusHalo(canvas, wideRect, wideRad, ringColor, ringProg, ui)
        }

        // 4) Smaller 1:1 portrait clay sticker, centered above and overlapping the top edge of the 16:9 card
        val sqCx = wideRect.centerX()
        val sqCy = wideRect.top + sqSide * OVERLAP_RATIO - sqSide / 2f
        sqRect.set(sqCx - sqSide / 2f, sqCy - sqSide / 2f, sqCx + sqSide / 2f, sqCy + sqSide / 2f)
        val sqRad = maxOf(ui.pxF(12f), sqSide * 0.16f)
        val sqInset = maxOf(ui.pxF(4.5f), sqSide * 0.048f)
        val sqLip = ui.pxF(4f)

        canvas.save()
        canvas.rotate(ROTATION_DEG, sqCx, sqCy)

        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = sqRect,
            radius = sqRad,
            fillColor = if (pal.dark) Color.parseColor("#2B304D") else Color.WHITE,
            palette = pal,
            ui = ui,
            lipDepth = sqLip,
            accentBorderColor = if (ringProg > 0.02f) {
                withAlpha(if (selectedState) YadoTheme.PASTEL_MINT else pal.focusRing, (ringProg * 255).toInt())
            } else null,
            showSpecularPill = false
        )

        // 1:1 portrait bitmap inside rounded clip
        innerRect.set(sqRect.left + sqInset, sqRect.top + sqInset, sqRect.right - sqInset, sqRect.bottom - sqLip - sqInset)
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

        canvas.restore()

        // 5) Revealed name clay pill (shown immediately after correct answer in SOUND_TO_IMAGE)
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
            val pillH = textH + maxOf(ui.pxF(16f), sz * 0.40f)
            val pillBottom = wideRect.bottom - wideLip - maxOf(ui.pxF(8f), wideInset * 1.15f)
            val pillLeft = wideRect.centerX() - pillW / 2f
            val pillRect = RectF(pillLeft, pillBottom - pillH, pillLeft + pillW, pillBottom)
            val pillRad = pillH / 2f

            ClayDraw.drawClaySurface(
                canvas = canvas,
                bounds = pillRect,
                radius = pillRad,
                fillColor = if (pal.dark) Color.parseColor("#262B47") else Color.WHITE,
                palette = pal,
                ui = ui,
                lipDepth = ui.pxF(4f),
                accentBorderColor = withAlpha(YadoTheme.PASTEL_MINT, 240),
                showSpecularPill = false
            )

            textPaint.color = pal.textPrimary
            val baseline = (pillRect.centerY() - ui.pxF(1.5f)) - (fm.ascent + fm.descent) / 2f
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
        const val LAYERED_HEIGHT_RATIO = WIDE_ASPECT_INV + SQ_SIZE_RATIO * (1f - OVERLAP_RATIO) + 0.068f * SQ_SIZE_RATIO
    }
}
