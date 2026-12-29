package ir.aryanmedia.yado.ui

import android.content.Context
import android.graphics.*
import android.view.View
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight 2-second star & pastel confetti celebration overlay for Quiz completion.
 * Uses preallocated particle objects so there is zero GC churn on low-RAM TVs.
 */
class ConfettiOverlayView(
    context: Context,
    private val ui: UiScale
) : View(context) {

    private class Particle {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var size = 0f
        var rot = 0f
        var vrot = 0f
        var color = 0
        var isStar = false
    }

    private val particles = Array(55) { Particle() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPath = Path()
    private val rng = Random()
    private var running = false
    private var startMs = 0L

    fun startCelebration() {
        val w = if (width > 0) width.toFloat() else ui.widthPx.toFloat()
        val h = if (height > 0) height.toFloat() else ui.heightPx.toFloat()
        val colors = YadoTheme.SHAPE_PASTELS
        for (p in particles) {
            p.x = w * (0.15f + rng.nextFloat() * 0.70f)
            p.y = h * (0.20f + rng.nextFloat() * 0.25f)
            p.vx = (rng.nextFloat() - 0.5f) * ui.pxF(18f)
            p.vy = -ui.pxF(6f + rng.nextFloat() * 14f)
            p.size = ui.pxF(12f + rng.nextFloat() * 14f)
            p.rot = rng.nextFloat() * 360f
            p.vrot = (rng.nextFloat() - 0.5f) * 14f
            p.color = colors[rng.nextInt(colors.size)]
            p.isStar = rng.nextBoolean()
        }
        running = true
        startMs = System.currentTimeMillis()
        visibility = VISIBLE
        invalidate()
    }

    fun stopCelebration() {
        running = false
        visibility = GONE
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val elapsed = System.currentTimeMillis() - startMs
        if (elapsed > 2200L) {
            running = false
            visibility = GONE
            return
        }
        val fade = if (elapsed > 1500L) (1f - (elapsed - 1500L) / 700f).coerceIn(0f, 1f) else 1f
        val gravity = ui.pxF(0.45f)

        for (p in particles) {
            p.x += p.vx
            p.y += p.vy
            p.vy += gravity
            p.rot += p.vrot

            paint.color = NeumorphicCardView.withAlpha(p.color, (240 * fade).toInt())
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rot)
            if (p.isStar) {
                drawStar(canvas, p.size)
            } else {
                canvas.drawRoundRect(
                    -p.size * 0.6f, -p.size * 0.35f,
                    p.size * 0.6f, p.size * 0.35f,
                    ui.pxF(4f), ui.pxF(4f), paint
                )
            }
            canvas.restore()
        }
        postInvalidateOnAnimation()
    }

    private fun drawStar(canvas: Canvas, r: Float) {
        starPath.reset()
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) r else r * 0.45f
            val a = -PI / 2.0 + i * (PI / 5.0)
            val x = (rad * cos(a)).toFloat()
            val y = (rad * sin(a)).toFloat()
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
        canvas.drawPath(starPath, paint)
    }
}

/**
 * Lightweight global bridge so any card or viewer can emit a gentle pastel sparkle burst
 * at a tapped screen position without threading overlay references everywhere.
 */
object SparkleBus {
    var listener: ((rawX: Float, rawY: Float) -> Unit)? = null

    fun emitScreen(rawX: Float, rawY: Float) {
        listener?.invoke(rawX, rawY)
    }

    fun emitViewCenter(view: android.view.View) {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        listener?.invoke(loc[0] + view.width / 2f, loc[1] + view.height / 2f)
    }
}

/**
 * Gentle, short (~520ms) pastel star sparkle overlay triggered on taps.
 * Preallocated particle pool avoids GC churn on low-RAM Android TVs.
 */
class SparkleOverlayView(
    context: Context,
    private val ui: UiScale
) : View(context) {

    private class Spark {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var size = 0f
        var rot = 0f
        var vrot = 0f
        var color = 0
        var isStar = true
        var startMs = 0L
        var lifeMs = 500L
    }

    private val sparks = Array(32) { Spark() }
    private var cursor = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPath = Path()
    private val rng = Random()
    private val loc = IntArray(2)
    private var anyActive = false

    init {
        isClickable = false
        isFocusable = false
    }

    fun burstAtScreen(rawX: Float, rawY: Float, count: Int = 10) {
        getLocationOnScreen(loc)
        val cx = rawX - loc[0]
        val cy = rawY - loc[1]
        val now = System.currentTimeMillis()
        val colors = YadoTheme.SHAPE_PASTELS

        for (i in 0 until count.coerceAtMost(14)) {
            val s = sparks[cursor]
            cursor = (cursor + 1) % sparks.size
            val ang = (2.0 * PI * i / count) + (rng.nextDouble() - 0.5) * 0.45
            val speed = ui.pxF(3.2f + rng.nextFloat() * 4.8f)
            s.active = true
            s.x = cx
            s.y = cy
            s.vx = (cos(ang) * speed).toFloat()
            s.vy = (sin(ang) * speed).toFloat() - ui.pxF(1.1f)
            s.size = ui.pxF(8f + rng.nextFloat() * 9f)
            s.rot = rng.nextFloat() * 360f
            s.vrot = (rng.nextFloat() - 0.5f) * 12f
            s.color = colors[rng.nextInt(colors.size)]
            s.isStar = i % 3 != 0
            s.startMs = now
            s.lifeMs = 420L + rng.nextInt(160)
        }
        anyActive = true
        visibility = VISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!anyActive) return
        val now = System.currentTimeMillis()
        var alive = false

        for (s in sparks) {
            if (!s.active) continue
            val elapsed = now - s.startMs
            if (elapsed >= s.lifeMs) {
                s.active = false
                continue
            }
            alive = true
            val t = elapsed.toFloat() / s.lifeMs.toFloat()
            s.x += s.vx
            s.y += s.vy
            s.vx *= 0.94f
            s.vy *= 0.94f
            s.vy += ui.pxF(0.14f)
            s.rot += s.vrot

            val fade = (1f - t * t).coerceIn(0f, 1f)
            val curSize = s.size * (0.85f + 0.35f * (1f - t))
            paint.color = NeumorphicCardView.withAlpha(s.color, (235 * fade).toInt())
            canvas.save()
            canvas.translate(s.x, s.y)
            canvas.rotate(s.rot)
            if (s.isStar) {
                drawStar(canvas, curSize)
            } else {
                canvas.drawCircle(0f, 0f, curSize * 0.52f, paint)
            }
            canvas.restore()
        }

        if (alive) {
            postInvalidateOnAnimation()
        } else {
            anyActive = false
            visibility = GONE
        }
    }

    private fun drawStar(canvas: Canvas, r: Float) {
        starPath.reset()
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) r else r * 0.45f
            val a = -PI / 2.0 + i * (PI / 5.0)
            val x = (rad * cos(a)).toFloat()
            val y = (rad * sin(a)).toFloat()
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
        canvas.drawPath(starPath, paint)
    }
}
