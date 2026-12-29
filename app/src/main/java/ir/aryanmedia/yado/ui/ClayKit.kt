package ir.aryanmedia.yado.ui

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * Hardware-friendly Kids Claymorphism renderer (zero BlurMaskFilter overhead for 60fps on 1.5 GB RAM TVs).
 * Combines:
 * - Soft hue-tinted outer cushion shadows
 * - Tactile 3D bottom clay lip/bevel (Lingo-style squeezable depth)
 * - Diagonal puffy polymer-clay body gradient
 * - Inner top-left glossy highlight rim + subtle clay specular sheen
 * - Double-layered TV focus / hover halo
 */
object ClayDraw {

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val workRect = RectF()
    private val bodyRect = RectF()

    fun drawClaySurface(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        fillColor: Int,
        palette: YadoTheme.Palette,
        ui: UiScale,
        lipDepth: Float = ui.pxF(6f),
        pressedFraction: Float = 0f,
        accentBorderColor: Int? = null,
        showSpecularPill: Boolean = true
    ) {
        if (bounds.width() <= 2f || bounds.height() <= 2f) return

        val baseAlpha = Color.alpha(fillColor)
        if (baseAlpha == 0) return

        val pressShift = (lipDepth * 0.65f) * pressedFraction.coerceIn(0f, 1f)
        val effLip = (lipDepth - pressShift).coerceAtLeast(ui.pxF(1.5f))
        val r = min(radius, min(bounds.width(), bounds.height()) * 0.48f)

        // 1) Hue-tinted outer cushion shadow (soft, airy drop shadow beneath the clay lip)
        val isNeutralSurface = (fillColor == palette.surface || fillColor == palette.surfaceAlt || fillColor == palette.sidebarBg)
        val shadowBase = if (palette.dark) {
            Color.parseColor("#0B0D18")
        } else if (isNeutralSurface) {
            palette.darkShadow
        } else {
            YadoTheme.shadeColor(fillColor, 0.34f)
        }

        // Wide ambient shadow pass
        val ambDy = ui.pxF(7f) - pressShift * 0.5f
        val ambDx = ui.pxF(2.5f)
        workRect.set(
            bounds.left + ambDx,
            bounds.top + ambDy,
            bounds.right + ambDx,
            bounds.bottom + ambDy + ui.pxF(2f)
        )
        shadowPaint.color = NeumorphicCardView.withAlpha(shadowBase, if (palette.dark) 115 else 78)
        canvas.drawRoundRect(workRect, r, r, shadowPaint)

        // Closer contact shadow pass
        val ctDy = ui.pxF(4f) - pressShift * 0.4f
        workRect.set(
            bounds.left + ui.pxF(1f),
            bounds.top + ctDy,
            bounds.right + ui.pxF(1f),
            bounds.bottom + ctDy
        )
        shadowPaint.color = NeumorphicCardView.withAlpha(shadowBase, if (palette.dark) 155 else 115)
        canvas.drawRoundRect(workRect, r, r, shadowPaint)

        // 2) Tactile 3D bottom clay lip / bevel (darker clay shade peeking underneath)
        val lipColor = if (palette.dark) {
            YadoTheme.shadeColor(fillColor, if (isNeutralSurface) 0.32f else 0.28f)
        } else if (isNeutralSurface) {
            YadoTheme.blendColor(fillColor, palette.darkShadow, 0.52f)
        } else {
            YadoTheme.shadeColor(fillColor, 0.18f)
        }
        workRect.set(bounds.left, bounds.top + pressShift, bounds.right, bounds.bottom)
        lipPaint.color = NeumorphicCardView.withAlpha(lipColor, baseAlpha)
        canvas.drawRoundRect(workRect, r, r, lipPaint)

        // 3) Puffy main clay body shifted up by effLip so the 3D bottom bevel is clearly visible
        bodyRect.set(bounds.left, bounds.top + pressShift, bounds.right, bounds.bottom - effLip)
        if (bodyRect.height() < 2f) bodyRect.set(bounds)
        val bodyR = min(r, min(bodyRect.width(), bodyRect.height()) * 0.48f)

        val topTint = if (palette.dark) {
            YadoTheme.tintColor(fillColor, if (isNeutralSurface) 0.09f else 0.14f)
        } else {
            YadoTheme.tintColor(fillColor, if (isNeutralSurface) 0.05f else 0.22f)
        }
        val botShade = if (palette.dark) {
            YadoTheme.shadeColor(fillColor, 0.10f)
        } else if (isNeutralSurface) {
            YadoTheme.blendColor(fillColor, palette.surfaceAlt, 0.28f)
        } else {
            YadoTheme.shadeColor(fillColor, 0.05f)
        }

        bodyPaint.shader = LinearGradient(
            bodyRect.left,
            bodyRect.top,
            bodyRect.right,
            bodyRect.bottom,
            intArrayOf(
                NeumorphicCardView.withAlpha(topTint, baseAlpha),
                NeumorphicCardView.withAlpha(fillColor, baseAlpha),
                NeumorphicCardView.withAlpha(botShade, baseAlpha)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(bodyRect, bodyR, bodyR, bodyPaint)
        bodyPaint.shader = null

        // 4) Inner glossy highlight rim (signature puffy clay puffiness)
        val rimInset = ui.pxF(2f)
        workRect.set(
            bodyRect.left + rimInset,
            bodyRect.top + rimInset,
            bodyRect.right - rimInset,
            bodyRect.bottom - rimInset
        )
        if (workRect.width() > 4f && workRect.height() > 4f) {
            val innerR = (bodyR - rimInset).coerceAtLeast(ui.pxF(4f))
            rimPaint.strokeWidth = ui.pxF(2.5f)
            if (accentBorderColor != null) {
                rimPaint.color = accentBorderColor
            } else {
                rimPaint.shader = LinearGradient(
                    workRect.left,
                    workRect.top,
                    workRect.left,
                    workRect.bottom,
                    NeumorphicCardView.withAlpha(Color.WHITE, if (palette.dark) 62 else 210),
                    NeumorphicCardView.withAlpha(lipColor, if (palette.dark) 80 else 75),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(workRect, innerR, innerR, rimPaint)
            rimPaint.shader = null
        }

        // 5) Soft top-left clay specular sheen pill (subtle polymer-clay gloss)
        if (showSpecularPill && bodyRect.width() >= ui.pxF(56f) && bodyRect.height() >= ui.pxF(44f)) {
            val sheenW = (bodyRect.width() * 0.24f).coerceIn(ui.pxF(16f), ui.pxF(54f))
            val sheenH = (bodyRect.height() * 0.11f).coerceIn(ui.pxF(5f), ui.pxF(10f))
            val sx = bodyRect.left + maxOf(bodyR * 0.55f, ui.pxF(14f))
            val sy = bodyRect.top + ui.pxF(6.5f)
            if (sx + sheenW < bodyRect.right - ui.pxF(14f)) {
                workRect.set(sx, sy, sx + sheenW, sy + sheenH)
                sheenPaint.color = NeumorphicCardView.withAlpha(Color.WHITE, if (palette.dark) 36 else 135)
                canvas.drawRoundRect(workRect, sheenH / 2f, sheenH / 2f, sheenPaint)
            }
        }
    }

    fun drawClayFocusHalo(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        ringColor: Int,
        progress: Float,
        ui: UiScale
    ) {
        if (progress <= 0.02f) return
        val p = progress.coerceIn(0f, 1f)

        // Outer airy halo
        haloPaint.strokeWidth = ui.pxF(9f)
        haloPaint.color = NeumorphicCardView.withAlpha(ringColor, (p * 88).toInt())
        workRect.set(
            bounds.left - ui.pxF(3.5f),
            bounds.top - ui.pxF(3.5f),
            bounds.right + ui.pxF(3.5f),
            bounds.bottom + ui.pxF(3.5f)
        )
        canvas.drawRoundRect(workRect, radius + ui.pxF(3.5f), radius + ui.pxF(3.5f), haloPaint)

        // Crisp inner focus ring
        haloPaint.strokeWidth = ui.pxF(5f)
        haloPaint.color = NeumorphicCardView.withAlpha(ringColor, (p * 255).toInt())
        workRect.set(
            bounds.left - ui.pxF(1.5f),
            bounds.top - ui.pxF(1.5f),
            bounds.right + ui.pxF(1.5f),
            bounds.bottom + ui.pxF(1.5f)
        )
        canvas.drawRoundRect(workRect, radius + ui.pxF(1.5f), radius + ui.pxF(1.5f), haloPaint)
    }

    /** Creates a reusable claymorphism Drawable for ViewGroups, cards, badges, and buttons. */
    fun drawable(
        ui: UiScale,
        palette: YadoTheme.Palette,
        fillColor: Int = palette.surface,
        cornerRadius: Float = ui.pxF(26f),
        lipDepth: Float = ui.pxF(6f),
        accentBorderColor: Int? = null,
        focusRingColor: Int? = null,
        showSpecularPill: Boolean = true
    ): Drawable = ClaySurfaceDrawable(
        ui = ui,
        palette = palette,
        fillColor = fillColor,
        cornerRadius = cornerRadius,
        lipDepth = lipDepth,
        accentBorderColor = accentBorderColor,
        focusRingColor = focusRingColor,
        showSpecularPill = showSpecularPill
    )
}

/**
 * Lightweight Drawable backed by [ClayDraw.drawClaySurface] so any LinearLayout/FrameLayout/TextView
 * immediately gets authentic 3D puffy clay rendering without custom View boilerplate.
 */
class ClaySurfaceDrawable(
    private val ui: UiScale,
    private val palette: YadoTheme.Palette,
    private val fillColor: Int,
    private val cornerRadius: Float,
    private val lipDepth: Float = ui.pxF(6f),
    private val accentBorderColor: Int? = null,
    private val focusRingColor: Int? = null,
    private val showSpecularPill: Boolean = true
) : Drawable() {

    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val pad = ui.pxF(6f)
        rect.set(
            b.left + pad,
            b.top + pad * 0.6f,
            b.right - pad,
            b.bottom - pad * 1.3f
        )
        if (rect.width() <= 2f || rect.height() <= 2f) return
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = rect,
            radius = cornerRadius,
            fillColor = fillColor,
            palette = palette,
            ui = ui,
            lipDepth = lipDepth,
            accentBorderColor = accentBorderColor,
            showSpecularPill = showSpecularPill
        )
        if (focusRingColor != null) {
            ClayDraw.drawClayFocusHalo(canvas, rect, cornerRadius, focusRingColor, 1f, ui)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Displays a bespoke 3D claymorphism WebP illustration from `assets/ui/...` inside a raised
 * puffy clay medallion frame with bouncy entrance animation and safe icon fallback.
 */
class ClayHeroIllustrationView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val assetPath: String,
    private val fallbackIcon: String,
    private val accentTint: Int
) : View(context) {

    private var bitmap: Bitmap? = null
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val innerRect = RectF()
    private val clipPath = Path()

    init {
        bitmap = try {
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
        } catch (_: Throwable) {
            null
        }
        scaleX = 0.78f
        scaleY = 0.78f
        alpha = 0f
        animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(420)
            .setInterpolator(OvershootInterpolator(1.8f))
            .start()
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return

        val pad = ui.pxF(10f)
        rect.set(pad, pad * 0.7f, w - pad, h - pad * 1.4f)
        val rad = min(rect.width(), rect.height()) * 0.28f
        val lip = ui.pxF(8f)

        val plateColor = if (palette.dark) palette.surface else Color.parseColor("#FFFFFF")
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = rect,
            radius = rad,
            fillColor = plateColor,
            palette = palette,
            ui = ui,
            lipDepth = lip,
            accentBorderColor = NeumorphicCardView.withAlpha(accentTint, if (palette.dark) 180 else 155),
            showSpecularPill = true
        )

        val inset = ui.pxF(10f)
        innerRect.set(
            rect.left + inset,
            rect.top + inset,
            rect.right - inset,
            rect.bottom - lip - inset
        )
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled && innerRect.width() > 4f && innerRect.height() > 4f) {
            val innerR = (rad - inset * 0.75f).coerceAtLeast(ui.pxF(12f))
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(innerRect, innerR, innerR, Path.Direction.CW)
            canvas.clipPath(clipPath)
            val s = maxOf(innerRect.width() / bmp.width, innerRect.height() / bmp.height)
            val dw = bmp.width * s
            val dh = bmp.height * s
            val dst = RectF(
                innerRect.centerX() - dw / 2f,
                innerRect.centerY() - dh / 2f,
                innerRect.centerX() + dw / 2f,
                innerRect.centerY() + dh / 2f
            )
            canvas.drawBitmap(bmp, null, dst, bmpPaint)
            canvas.restore()
        } else {
            iconPaint.color = accentTint
            iconPaint.textSize = min(innerRect.width(), innerRect.height()) * 0.46f
            val fm = iconPaint.fontMetrics
            canvas.drawText(
                fallbackIcon,
                innerRect.centerX(),
                innerRect.centerY() - (fm.ascent + fm.descent) / 2f,
                iconPaint
            )
        }
    }
}
