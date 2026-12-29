package ir.aryanmedia.yado.ui

import android.content.Context
import android.graphics.*
import ir.aryanmedia.yado.model.ContentItem
import ir.aryanmedia.yado.model.Domain
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Vector card for Colors (all 36 colors, including metallic gradients for gold/silver/bronze)
 * and Shapes (all 24 shapes, including solid donut ring and 5-sided cut diamond).
 */
class VectorItemCardView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    val item: ContentItem,
    private val shapeColor: Int,
    showLabel: Boolean
) : NeumorphicCardView(context, ui, palette) {

    var showLabel: Boolean = showLabel
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var emphasizeLabel: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val drawRect = RectF()

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val lblInitSize = if (emphasizeLabel) {
            (bounds.height() * 0.095f).coerceIn(ui.pxF(28f), ui.pxF(52f))
        } else {
            ui.pxF(26f)
        }
        val labelSpace = if (showLabel) {
            if (emphasizeLabel) lblInitSize * 1.55f else ui.pxF(44f)
        } else {
            0f
        }
        val inset = ui.pxF(16f)
        drawRect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset - labelSpace
        )

        if (item.domain == Domain.COLORS) {
            drawColorSwatch(canvas, drawRect, item)
        } else {
            drawShapeVector(canvas, drawRect, item.shapeKind ?: "circle", shapeColor, currentPalette())
        }

        if (showLabel) {
            textPaint.color = currentPalette().textPrimary
            var sz = lblInitSize
            textPaint.textSize = sz
            val maxW = bounds.width() - ui.pxF(28f)
            while (textPaint.measureText(item.name) > maxW && sz > ui.pxF(16f)) {
                sz -= 1.5f
                textPaint.textSize = sz
            }
            if (emphasizeLabel) {
                val fm = textPaint.fontMetrics
                val cy = bounds.bottom - labelSpace / 2f - ui.pxF(4f)
                val baseline = cy - (fm.ascent + fm.descent) / 2f
                canvas.drawText(item.name, bounds.centerX(), baseline, textPaint)
            } else {
                canvas.drawText(item.name, bounds.centerX(), bounds.bottom - ui.pxF(16f), textPaint)
            }
        }
    }

    private fun drawColorSwatch(canvas: Canvas, area: RectF, item: ContentItem) {
        val c1 = Color.parseColor(item.colorHex ?: "#8EC5FC")
        val c2Hex = item.colorHex2
        val radius = ui.pxF(22f)
        val inner = RectF(area.left + ui.pxF(6f), area.top + ui.pxF(6f), area.right - ui.pxF(6f), area.bottom - ui.pxF(6f))
        if (c2Hex != null) {
            val c2 = Color.parseColor(c2Hex)
            fillPaint.shader = LinearGradient(
                inner.left, inner.top, inner.right, inner.bottom,
                intArrayOf(lighten(c1, 0.25f), c1, c2),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            fillPaint.shader = null
            fillPaint.color = c1
        }
        canvas.drawRoundRect(inner, radius, radius, fillPaint)
        fillPaint.shader = null

        // Subtle rim so white/cream/black swatches read crisply on both light and dark surfaces
        strokePaint.strokeWidth = ui.pxF(2.5f)
        strokePaint.color = withAlpha(currentPalette().textPrimary, 45)
        canvas.drawRoundRect(inner, radius, radius, strokePaint)
    }

    companion object {
        fun drawColorFullscreen(canvas: Canvas, area: RectF, item: ContentItem) {
            val c1 = Color.parseColor(item.colorHex ?: "#8EC5FC")
            val c2Hex = item.colorHex2
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (c2Hex != null) {
                val c2 = Color.parseColor(c2Hex)
                p.shader = LinearGradient(
                    area.left, area.top, area.right, area.bottom,
                    intArrayOf(lighten(c1, 0.28f), c1, c2),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                p.color = c1
            }
            val r = min(area.width(), area.height()) * 0.08f
            canvas.drawRoundRect(area, r, r, p)
        }

        fun drawShapeVector(
            canvas: Canvas,
            area: RectF,
            shapeKind: String,
            color: Int,
            palette: YadoTheme.Palette
        ) {
            val cx = area.centerX()
            val cy = area.centerY()
            val r = min(area.width(), area.height()) * 0.40f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = color
            }
            val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = min(area.width(), area.height()) * 0.018f
                this.color = withAlpha(palette.textPrimary, 45)
            }
            val path = Path()

            when (shapeKind) {
                "circle" -> {
                    canvas.drawCircle(cx, cy, r, paint)
                    canvas.drawCircle(cx, cy, r, outline)
                }
                "square" -> {
                    val s = r * 0.88f
                    val box = RectF(cx - s, cy - s, cx + s, cy + s)
                    val cr = s * 0.10f
                    canvas.drawRoundRect(box, cr, cr, paint)
                    canvas.drawRoundRect(box, cr, cr, outline)
                }
                "rectangle" -> {
                    val w = r * 1.15f
                    val h = r * 0.68f
                    val box = RectF(cx - w, cy - h, cx + w, cy + h)
                    val cr = h * 0.12f
                    canvas.drawRoundRect(box, cr, cr, paint)
                    canvas.drawRoundRect(box, cr, cr, outline)
                }
                "oval" -> {
                    val box = RectF(cx - r * 1.12f, cy - r * 0.72f, cx + r * 1.12f, cy + r * 0.72f)
                    canvas.drawOval(box, paint)
                    canvas.drawOval(box, outline)
                }
                "egg" -> {
                    path.moveTo(cx, cy - r)
                    path.cubicTo(cx + r * 0.62f, cy - r, cx + r * 0.82f, cy + r * 0.05f, cx + r * 0.74f, cy + r * 0.50f)
                    path.cubicTo(cx + r * 0.64f, cy + r * 0.96f, cx + r * 0.30f, cy + r, cx, cy + r)
                    path.cubicTo(cx - r * 0.30f, cy + r, cx - r * 0.64f, cy + r * 0.96f, cx - r * 0.74f, cy + r * 0.50f)
                    path.cubicTo(cx - r * 0.82f, cy + r * 0.05f, cx - r * 0.62f, cy - r, cx, cy - r)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "triangle" -> {
                    path.moveTo(cx, cy - r * 0.95f)
                    path.lineTo(cx + r * 0.92f, cy + r * 0.82f)
                    path.lineTo(cx - r * 0.92f, cy + r * 0.82f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "star" -> {
                    for (i in 0 until 10) {
                        val rad = if (i % 2 == 0) r else r * 0.44f
                        val ang = (-PI / 2.0) + i * (PI / 5.0)
                        val x = cx + (rad * cos(ang)).toFloat()
                        val y = cy + (rad * sin(ang)).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "heart" -> {
                    path.moveTo(cx, cy + r * 0.88f)
                    path.cubicTo(cx - r * 1.15f, cy + r * 0.20f, cx - r * 0.98f, cy - r * 0.85f, cx, cy - r * 0.30f)
                    path.cubicTo(cx + r * 0.98f, cy - r * 0.85f, cx + r * 1.15f, cy + r * 0.20f, cx, cy + r * 0.88f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "moon" -> {
                    val outer = Path().apply { addCircle(cx, cy, r * 0.92f, Path.Direction.CW) }
                    val cutout = Path().apply { addCircle(cx + r * 0.42f, cy - r * 0.16f, r * 0.78f, Path.Direction.CW) }
                    path.op(outer, cutout, Path.Op.DIFFERENCE)
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "drop" -> {
                    path.moveTo(cx, cy - r)
                    path.cubicTo(cx + r * 0.50f, cy - r * 0.20f, cx + r * 0.84f, cy + r * 0.25f, cx + r * 0.68f, cy + r * 0.62f)
                    path.cubicTo(cx + r * 0.50f, cy + r, cx + r * 0.22f, cy + r, cx, cy + r)
                    path.cubicTo(cx - r * 0.22f, cy + r, cx - r * 0.50f, cy + r, cx - r * 0.68f, cy + r * 0.62f)
                    path.cubicTo(cx - r * 0.84f, cy + r * 0.25f, cx - r * 0.50f, cy - r * 0.20f, cx, cy - r)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "cloud" -> {
                    val p1 = Path().apply {
                        addCircle(cx - r * 0.46f, cy + r * 0.15f, r * 0.42f, Path.Direction.CW)
                        addCircle(cx + r * 0.46f, cy + r * 0.15f, r * 0.40f, Path.Direction.CW)
                        addCircle(cx - r * 0.12f, cy - r * 0.18f, r * 0.48f, Path.Direction.CW)
                        addCircle(cx + r * 0.26f, cy - r * 0.08f, r * 0.36f, Path.Direction.CW)
                        addRect(cx - r * 0.46f, cy + r * 0.08f, cx + r * 0.46f, cy + r * 0.57f, Path.Direction.CW)
                    }
                    canvas.drawPath(p1, paint)
                }
                "ring" -> {
                    // Solid donut ring (spec #13)
                    path.fillType = Path.FillType.EVEN_ODD
                    path.addCircle(cx, cy, r * 0.94f, Path.Direction.CW)
                    path.addCircle(cx, cy, r * 0.44f, Path.Direction.CCW)
                    canvas.drawPath(path, paint)
                    canvas.drawCircle(cx, cy, r * 0.94f, outline)
                    canvas.drawCircle(cx, cy, r * 0.44f, outline)
                }
                "diamond_cut" -> {
                    // 5-sided cut gem with flat top (spec #13 — distinct from rhombus)
                    path.moveTo(cx - r * 0.56f, cy - r * 0.72f)
                    path.lineTo(cx + r * 0.56f, cy - r * 0.72f)
                    path.lineTo(cx + r * 0.98f, cy - r * 0.18f)
                    path.lineTo(cx, cy + r * 0.94f)
                    path.lineTo(cx - r * 0.98f, cy - r * 0.18f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                    // Subtle facet lines for gem clarity
                    val facet = Paint(outline).apply { this.color = withAlpha(Color.WHITE, 95) }
                    canvas.drawLine(cx - r * 0.98f, cy - r * 0.18f, cx + r * 0.98f, cy - r * 0.18f, facet)
                    canvas.drawLine(cx - r * 0.56f, cy - r * 0.72f, cx - r * 0.34f, cy - r * 0.18f, facet)
                    canvas.drawLine(cx + r * 0.56f, cy - r * 0.72f, cx + r * 0.34f, cy - r * 0.18f, facet)
                    canvas.drawLine(cx - r * 0.34f, cy - r * 0.18f, cx, cy + r * 0.94f, facet)
                    canvas.drawLine(cx + r * 0.34f, cy - r * 0.18f, cx, cy + r * 0.94f, facet)
                }
                "rhombus" -> {
                    path.moveTo(cx, cy - r * 0.96f)
                    path.lineTo(cx + r * 0.72f, cy)
                    path.lineTo(cx, cy + r * 0.96f)
                    path.lineTo(cx - r * 0.72f, cy)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "arrow" -> {
                    path.moveTo(cx - r * 0.95f, cy - r * 0.32f)
                    path.lineTo(cx + r * 0.12f, cy - r * 0.32f)
                    path.lineTo(cx + r * 0.12f, cy - r * 0.74f)
                    path.lineTo(cx + r * 0.98f, cy)
                    path.lineTo(cx + r * 0.12f, cy + r * 0.74f)
                    path.lineTo(cx + r * 0.12f, cy + r * 0.32f)
                    path.lineTo(cx - r * 0.95f, cy + r * 0.32f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "semicircle" -> {
                    val box = RectF(cx - r, cy - r * 0.45f, cx + r, cy + r * 1.45f)
                    path.arcTo(box, 180f, 180f, true)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "trapezoid" -> {
                    path.moveTo(cx - r * 0.56f, cy - r * 0.65f)
                    path.lineTo(cx + r * 0.56f, cy - r * 0.65f)
                    path.lineTo(cx + r * 0.98f, cy + r * 0.65f)
                    path.lineTo(cx - r * 0.98f, cy + r * 0.65f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "parallelogram" -> {
                    path.moveTo(cx - r * 0.58f, cy - r * 0.62f)
                    path.lineTo(cx + r * 0.98f, cy - r * 0.62f)
                    path.lineTo(cx + r * 0.58f, cy + r * 0.62f)
                    path.lineTo(cx - r * 0.98f, cy + r * 0.62f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawPath(path, outline)
                }
                "pentagon" -> drawPolygon(canvas, path, cx, cy, r * 0.95f, 5, -PI / 2.0, paint, outline)
                "hexagon" -> drawPolygon(canvas, path, cx, cy, r * 0.95f, 6, -PI / 2.0, paint, outline)
                "octagon" -> drawPolygon(canvas, path, cx, cy, r * 0.95f, 8, -PI / 8.0, paint, outline)
                else -> {
                    canvas.drawCircle(cx, cy, r, paint)
                    canvas.drawCircle(cx, cy, r, outline)
                }
            }
        }

        private fun drawPolygon(
            canvas: Canvas,
            path: Path,
            cx: Float,
            cy: Float,
            r: Float,
            sides: Int,
            startAngle: Double,
            paint: Paint,
            outline: Paint
        ) {
            for (i in 0 until sides) {
                val a = startAngle + i * (2.0 * PI / sides)
                val x = cx + (r * cos(a)).toFloat()
                val y = cy + (r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, paint)
            canvas.drawPath(path, outline)
        }

        private fun lighten(color: Int, factor: Float): Int {
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)
            return Color.rgb(
                (r + (255 - r) * factor).toInt().coerceIn(0, 255),
                (g + (255 - g) * factor).toInt().coerceIn(0, 255),
                (b + (255 - b) * factor).toInt().coerceIn(0, 255)
            )
        }
    }
}

/**
 * Large typographic pastel card for Numbers (Persian digits ۰..۱۰۰) and Alphabet (Persian & English).
 * Uses Fonts.koodak, a unique soft pastel background per card, and crisp navy ink that pops cleanly
 * in both light and dark modes.
 */
class TextItemCardView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    val item: ContentItem,
    showLabel: Boolean = false
) : NeumorphicCardView(context, ui, palette) {

    var showLabel: Boolean = showLabel
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var emphasizeLabel: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val drawRect = RectF()
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val showSub = showLabel && item.name.isNotEmpty()
        val lblInitSize = if (emphasizeLabel) {
            (bounds.height() * 0.095f).coerceIn(ui.pxF(28f), ui.pxF(50f))
        } else {
            ui.pxF(24f)
        }
        val labelSpace = if (showSub) {
            if (emphasizeLabel) lblInitSize * 1.50f else ui.pxF(40f)
        } else {
            0f
        }
        val inset = maxOf(ui.pxF(8f), min(bounds.width(), bounds.height()) * 0.045f)
        drawRect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset - labelSpace
        )

        drawTextCardSurface(canvas, drawRect, item, cornerRadius = maxOf(ui.pxF(14f), cardRadius - inset * 0.8f))

        if (showSub) {
            labelPaint.color = currentPalette().textPrimary
            var sz = lblInitSize
            labelPaint.textSize = sz
            val maxW = bounds.width() - ui.pxF(26f)
            while (labelPaint.measureText(item.name) > maxW && sz > ui.pxF(16f)) {
                sz -= 1.5f
                labelPaint.textSize = sz
            }
            if (emphasizeLabel) {
                val fm = labelPaint.fontMetrics
                val cy = bounds.bottom - labelSpace / 2f - ui.pxF(4f)
                val baseline = cy - (fm.ascent + fm.descent) / 2f
                canvas.drawText(item.name, bounds.centerX(), baseline, labelPaint)
            } else {
                canvas.drawText(item.name, bounds.centerX(), bounds.bottom - ui.pxF(14f), labelPaint)
            }
        }
    }

    companion object {
        fun drawTextFullscreen(canvas: Canvas, area: RectF, item: ContentItem) {
            val r = min(area.width(), area.height()) * 0.08f
            drawTextCardSurface(canvas, area, item, cornerRadius = r)
        }

        private fun drawTextCardSurface(canvas: Canvas, area: RectF, item: ContentItem, cornerRadius: Float) {
            val bgBase = try {
                Color.parseColor(item.colorHex ?: "#DDE8FF")
            } catch (_: Throwable) {
                Color.parseColor("#DDE8FF")
            }
            val bgTop = blendWithWhite(bgBase, 0.28f)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    area.left, area.top, area.right, area.bottom,
                    intArrayOf(bgTop, bgBase),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(area, cornerRadius, cornerRadius, fillPaint)
            fillPaint.shader = null

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(2f, min(area.width(), area.height()) * 0.012f)
                color = withAlpha(Color.WHITE, 145)
            }
            canvas.drawRoundRect(area, cornerRadius, cornerRadius, rimPaint)

            val glyph = item.displayText ?: item.name
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Fonts.koodak
                textAlign = Paint.Align.CENTER
            }
            val maxW = area.width() * 0.78f
            val maxH = area.height() * 0.72f
            val targetRatio = when (glyph.length) {
                1 -> 0.58f
                2 -> 0.48f
                else -> 0.38f
            }
            var sz = min(area.width(), area.height()) * targetRatio
            textPaint.textSize = sz
            val glyphBounds = Rect()
            while (sz > 18f) {
                textPaint.getTextBounds(glyph, 0, glyph.length, glyphBounds)
                val tw = maxOf(textPaint.measureText(glyph), glyphBounds.width().toFloat())
                val th = glyphBounds.height().toFloat()
                if (tw <= maxW && th <= maxH) break
                sz *= 0.92f
                textPaint.textSize = sz
            }
            textPaint.getTextBounds(glyph, 0, glyph.length, glyphBounds)
            val baseline = area.centerY() - (glyphBounds.top + glyphBounds.bottom) / 2f

            // Subtle tactile highlight shadow beneath glyph
            textPaint.color = withAlpha(Color.WHITE, 130)
            canvas.drawText(glyph, area.centerX(), baseline + maxOf(1.5f, sz * 0.025f), textPaint)

            // Crisp dark-navy glyph ink for high contrast on every pastel card
            textPaint.color = YadoTheme.BRAND_NAVY
            canvas.drawText(glyph, area.centerX(), baseline, textPaint)
        }

        private fun blendWithWhite(color: Int, factor: Float): Int {
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)
            return Color.rgb(
                (r + (255 - r) * factor).toInt().coerceIn(0, 255),
                (g + (255 - g) * factor).toInt().coerceIn(0, 255),
                (b + (255 - b) * factor).toInt().coerceIn(0, 255)
            )
        }
    }
}
