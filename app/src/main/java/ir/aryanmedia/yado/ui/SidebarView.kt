package ir.aryanmedia.yado.ui

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.roundToInt

/**
 * Narrow, icon-only left control rail using Font Awesome Solid 900.
 * Topmost icon collapses/expands the rail; remaining icons provide Home, Settings (with 2s hold
 * or double-OK parental lock), Help, Mute/Unmute, and Dark/Light mode.
 */
class SidebarView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val onToggleCollapse: () -> Unit,
    private val onBack: () -> Unit,
    private val onHome: () -> Unit,
    private val onGroupSlideshow: () -> Unit,
    private val onSettingsUnlocked: () -> Unit,
    private val onSettingsLockedHint: () -> Unit,
    private val onHelp: () -> Unit,
    private val onToggleMute: () -> Unit,
    private val onToggleDark: () -> Unit
) : LinearLayout(context) {

    var collapsed: Boolean = false
        set(value) {
            field = value
            updateCollapsedState()
        }

    var showBackButton: Boolean = false
        set(value) {
            field = value
            updateCollapsedState()
        }

    var parentalLockEnabled: Boolean = true
    var isMuted: Boolean = false
        set(value) {
            field = value
            muteBtn.icon = if (value) FaIcons.VOLUME_MUTE else FaIcons.VOLUME_UP
            muteBtn.invalidate()
        }
    var isDark: Boolean = false
        set(value) {
            field = value
            darkBtn.icon = if (value) FaIcons.SUN else FaIcons.MOON
            darkBtn.invalidate()
        }

    private val collapseBtn: SidebarIconButton
    private val backBtn: SidebarIconButton
    private val homeBtn: SidebarIconButton
    private val slideshowBtn: SidebarIconButton
    private val settingsBtn: SidebarIconButton
    private val helpBtn: SidebarIconButton
    private val muteBtn: SidebarIconButton
    private val darkBtn: SidebarIconButton
    private val bodyButtons: List<SidebarIconButton>

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bgRect = RectF()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        setWillNotDraw(false)
        val padH = ui.px(10f)
        val padV = ui.px(if (ui.isTv) 14f else 10f)
        setPadding(padH, padV, padH, padV)

        collapseBtn = SidebarIconButton(context, ui, palette, FaIcons.ANGLE_DOUBLE_LEFT, YadoTheme.PASTEL_LAVENDER) {
            onToggleCollapse()
        }
        backBtn = SidebarIconButton(context, ui, palette, FaIcons.ARROW_RIGHT, YadoTheme.PASTEL_PEACH) {
            onBack()
        }
        homeBtn = SidebarIconButton(context, ui, palette, FaIcons.HOME, YadoTheme.PASTEL_BLUE) {
            onHome()
        }
        slideshowBtn = SidebarIconButton(context, ui, palette, FaIcons.PLAY, YadoTheme.PASTEL_LAVENDER) {
            onGroupSlideshow()
        }
        settingsBtn = SettingsLockButton(
            context, ui, palette,
            isLocked = { parentalLockEnabled },
            onUnlocked = onSettingsUnlocked,
            onLockedHint = onSettingsLockedHint
        )
        helpBtn = SidebarIconButton(context, ui, palette, FaIcons.QUESTION_CIRCLE, YadoTheme.PASTEL_MINT) {
            onHelp()
        }
        muteBtn = SidebarIconButton(context, ui, palette, FaIcons.VOLUME_UP, YadoTheme.PASTEL_CORAL) {
            onToggleMute()
        }
        darkBtn = SidebarIconButton(context, ui, palette, FaIcons.MOON, YadoTheme.PASTEL_YELLOW) {
            onToggleDark()
        }

        bodyButtons = listOf(homeBtn, slideshowBtn, settingsBtn, helpBtn, muteBtn, darkBtn)

        val btnSize = ui.sidebarBtnSize
        val gap = ui.sidebarGap
        fun addIcon(v: View, topGap: Int = gap) {
            val lp = LayoutParams(btnSize, btnSize)
            lp.topMargin = topGap
            addView(v, lp)
        }

        addIcon(collapseBtn, 0)
        addIcon(backBtn, ui.px(12f))
        addIcon(homeBtn, ui.px(if (ui.isTv) 18f else 12f))
        addIcon(slideshowBtn)
        addIcon(settingsBtn)
        addIcon(helpBtn)
        addIcon(muteBtn)
        addIcon(darkBtn)
        updateCollapsedState()
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        collapseBtn.applyPalette(p)
        backBtn.applyPalette(p)
        bodyButtons.forEach { it.applyPalette(p) }
        invalidate()
    }

    private fun updateCollapsedState() {
        collapseBtn.icon = if (collapsed) FaIcons.ANGLE_DOUBLE_RIGHT else FaIcons.ANGLE_DOUBLE_LEFT
        collapseBtn.invalidate()
        val vis = if (collapsed) GONE else VISIBLE
        backBtn.visibility = if (!collapsed && showBackButton) VISIBLE else GONE
        bodyButtons.forEach { it.visibility = vis }
        requestLayout()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = ui.pxF(26f)
        bgRect.set(ui.pxF(2f), ui.pxF(2f), w - ui.pxF(2f), h - ui.pxF(2f))
        bgPaint.color = NeumorphicCardView.withAlpha(palette.sidebarBg, if (collapsed) 215 else 242)
        canvas.drawRoundRect(bgRect, r, r, bgPaint)
        borderPaint.strokeWidth = ui.pxF(2f)
        borderPaint.color = palette.divider
        canvas.drawRoundRect(bgRect, r, r, borderPaint)
    }
}

open class SidebarIconButton(
    context: Context,
    protected val ui: UiScale,
    protected var palette: YadoTheme.Palette,
    var icon: String,
    private val accent: Int,
    private val onClickAction: () -> Unit
) : View(context) {

    private var hovered = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setOnClickListener { onClickAction() }
        setOnHoverListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> { hovered = true; invalidate(); true }
                MotionEvent.ACTION_HOVER_EXIT -> { hovered = false; invalidate(); true }
                else -> false
            }
        }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        animate().scaleX(if (gainFocus) 1.08f else 1f).scaleY(if (gainFocus) 1.08f else 1f).setDuration(130).start()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val pad = ui.pxF(4f)
        val r = ui.pxF(18f)
        rect.set(pad, pad, width - pad, height - pad)

        paint.color = if (isFocused || hovered) palette.surfaceAlt else palette.surface
        canvas.drawRoundRect(rect, r, r, paint)

        ringPaint.strokeWidth = ui.pxF(if (isFocused || hovered) 3.5f else 1.5f)
        ringPaint.color = if (isFocused || hovered) accent else palette.divider
        canvas.drawRoundRect(rect, r, r, ringPaint)

        iconPaint.color = if (isFocused || hovered) accent else palette.textPrimary
        iconPaint.textSize = minOf(width, height) * 0.40f
        val fm = iconPaint.fontMetrics
        val cy = height / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(icon, width / 2f, cy, iconPaint)

        drawExtra(canvas, rect)
    }

    protected open fun drawExtra(canvas: Canvas, rect: RectF) {}
}

/**
 * Settings icon supporting 2-second hold (D-pad OK, Air Mouse, or touch) OR quick double-tap/OK press
 * to bypass accidental child access while staying effortless for parents.
 */
private class SettingsLockButton(
    context: Context,
    ui: UiScale,
    palette: YadoTheme.Palette,
    private val isLocked: () -> Boolean,
    private val onUnlocked: () -> Unit,
    private val onLockedHint: () -> Unit
) : SidebarIconButton(context, ui, palette, FaIcons.COG, YadoTheme.PASTEL_BLUE, {}) {

    private val handler = Handler(Looper.getMainLooper())
    private var holding = false
    private var holdStartMs = 0L
    private var unlockedByHold = false
    private var lastTapMs = 0L
    private var holdProgress = 0f

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcRect = RectF()

    private val tick = object : Runnable {
        override fun run() {
            if (!holding) return
            val elapsed = System.currentTimeMillis() - holdStartMs
            holdProgress = (elapsed / 2000f).coerceIn(0f, 1f)
            invalidate()
            if (elapsed >= 2000L) {
                holding = false
                holdProgress = 0f
                unlockedByHold = true
                invalidate()
                onUnlocked()
            } else {
                handler.postDelayed(this, 30L)
            }
        }
    }

    private fun startHold() {
        if (!isLocked()) {
            onUnlocked()
            return
        }
        if (holding) return
        holding = true
        unlockedByHold = false
        holdStartMs = System.currentTimeMillis()
        holdProgress = 0f
        handler.post(tick)
    }

    private fun cancelOrTap() {
        if (!holding) return
        holding = false
        handler.removeCallbacks(tick)
        holdProgress = 0f
        invalidate()
        if (unlockedByHold) return
        val now = System.currentTimeMillis()
        if (now - lastTapMs <= 600L) {
            lastTapMs = 0L
            onUnlocked()
        } else {
            lastTapMs = now
            onLockedHint()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isLocked()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                startHold()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                cancelOrTap()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (!isLocked()) {
                onUnlocked()
                return true
            }
            if (event.repeatCount == 0) startHold()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (isLocked()) {
                cancelOrTap()
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun drawExtra(canvas: Canvas, rect: RectF) {
        if (holdProgress <= 0.01f) return
        arcPaint.strokeWidth = ui.pxF(5f)
        arcPaint.color = YadoTheme.PASTEL_MINT
        val m = ui.pxF(6f)
        arcRect.set(rect.left + m, rect.top + m, rect.right - m, rect.bottom - m)
        canvas.drawArc(arcRect, -90f, 360f * holdProgress, false, arcPaint)
    }
}

/**
 * Vertical scrollbar / drag slider positioned immediately to the right of the left sidebar
 * so Air Mouse users can drag or jump anywhere in long item grids, and D-pad users see scroll progress.
 */
class ScrollRailView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val onSeekFraction: (Float) -> Unit
) : View(context) {

    private var thumbFraction = 0f
    private var thumbExtent = 0.4f
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var dragging = false

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        invalidate()
    }

    fun updateScroll(scrollY: Int, maxScroll: Int, viewportH: Int) {
        if (maxScroll <= 0) {
            visibility = GONE
            return
        }
        visibility = VISIBLE
        val total = maxScroll + viewportH
        thumbExtent = (viewportH.toFloat() / total.toFloat()).coerceIn(0.16f, 0.85f)
        thumbFraction = (scrollY.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                dragging = true
                val pad = ui.pxF(12f)
                val usable = (height - pad * 2f).coerceAtLeast(1f)
                val frac = ((event.y - pad) / usable).coerceIn(0f, 1f)
                onSeekFraction(frac)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val trackW = ui.pxF(12f)
        val cx = w / 2f
        val pad = ui.pxF(10f)
        rect.set(cx - trackW / 2f, pad, cx + trackW / 2f, h - pad)
        trackPaint.color = NeumorphicCardView.withAlpha(palette.divider, 180)
        canvas.drawRoundRect(rect, trackW / 2f, trackW / 2f, trackPaint)

        val usable = rect.height()
        val thumbH = (usable * thumbExtent).coerceAtLeast(ui.pxF(56f))
        val top = rect.top + (usable - thumbH) * thumbFraction
        val thumbW = if (dragging) ui.pxF(16f) else ui.pxF(12f)
        rect.set(cx - thumbW / 2f, top, cx + thumbW / 2f, top + thumbH)
        thumbPaint.color = if (dragging) YadoTheme.PASTEL_CORAL else YadoTheme.PASTEL_BLUE
        canvas.drawRoundRect(rect, thumbW / 2f, thumbW / 2f, thumbPaint)
    }
}

/**
 * Fixed top-right pastel neumorphic Back button visible in Mobile Mode so users can navigate
 * back comfortably with their right thumb across every screen.
 */
class MobileBackButton(
    context: Context,
    private val ui: UiScale,
    private var curPalette: YadoTheme.Palette,
    private val onBackAction: () -> Unit
) : NeumorphicCardView(context, ui, curPalette) {

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = true
        cardRadius = ui.pxF(24f)
        setOnClickListener {
            playPressBounce()
            onBackAction()
        }
    }

    override fun applyPalette(p: YadoTheme.Palette) {
        curPalette = p
        super.applyPalette(p)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val innerR = minOf(width, height) * 0.34f
        badgePaint.color = withAlpha(YadoTheme.PASTEL_PEACH, if (curPalette.dark) 62 else 90)
        canvas.drawCircle(cx, cy, innerR, badgePaint)
        ringPaint.color = YadoTheme.PASTEL_PEACH
        ringPaint.strokeWidth = ui.pxF(2.5f)
        canvas.drawCircle(cx, cy, innerR, ringPaint)

        iconPaint.color = if (curPalette.dark) YadoTheme.PASTEL_PEACH else curPalette.textPrimary
        iconPaint.textSize = minOf(width, height) * 0.40f
        val fm = iconPaint.fontMetrics
        val textY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(FaIcons.ARROW_RIGHT, cx, textY, iconPaint)
    }
}
