package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.*
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ir.aryanmedia.yado.model.AssetCache
import ir.aryanmedia.yado.model.CategoryGroup
import ir.aryanmedia.yado.model.ContentItem
import ir.aryanmedia.yado.model.Domain
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.*
import kotlin.math.ceil
import kotlin.math.min

/**
 * Final category item grid:
 * - 3 rows x 4 columns (12 items visible in viewport, smoothly scrollable for 13..20 items)
 * - Smaller than sub-menu cards, yet comfortably sized and legible on 10-foot TVs and mobile screens
 * - Optional tiny name label under each card (hideable in Settings for <2yr pre-readers)
 * - Large floating 3D claymorphism "اسلایدشو" Play button in the bottom-right corner
 * - Linked to [ScrollRailView] immediately beside the left sidebar
 */
class ItemGridView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val cache: AssetCache,
    private val prefs: Prefs,
    val group: CategoryGroup,
    private val scrollRail: ScrollRailView,
    private val onItemClick: (index: Int) -> Unit,
    private val onSlideshowClick: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private val cardViews = ArrayList<NeumorphicCardView>()
    private val titleView: TextView
    private val slideshowBtn: FloatingSlideshowButton
    private var maxScrollY = 0

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(20f), ui.px(12f), ui.px(20f), ui.px(12f))
        }

        val disabledSet = prefs.disabledItemIdsFor(group.id)
        val activeCount = group.items.count { it.id !in disabledSet }
        val isFiltered = disabledSet.isNotEmpty() && activeCount < group.items.size

        titleView = TextView(context).apply {
            text = if (isFiltered) {
                "${group.title}  •  ${QuizPlayView.toPersianDigits(activeCount)} از ${QuizPlayView.toPersianDigits(group.items.size)} کارت فعال در اسلایدشو و بازی"
            } else {
                group.title
            }
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(if (isFiltered) 36f else 44f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        // Calculate card size respecting user's gridCardScalePct setting (70%..130%)
        val scaleFactor = prefs.gridCardScalePct / 100f
        val cols = when {
            prefs.gridCardScalePct <= 82 -> 5
            prefs.gridCardScalePct >= 115 -> 3
            else -> 4
        }
        val availW = ui.widthPx - ui.sidebarReservedW - ui.mobileRightReserve - ui.px(48f)
        val availH = ui.heightPx - ui.safeY * 2 - ui.px(108f)
        val gap = ui.px(18f)
        val maxColW = (availW - gap * (cols - 1)) / cols
        val baseSide = min(((availW - gap * 3) / 4).coerceAtMost(ui.px(320f)), ((availH - gap * 2) / 3).coerceAtMost(ui.px(270f)))
        val side = (baseSide * scaleFactor).toInt().coerceIn(ui.px(130f), maxColW)
        val finalW = (side * 1.12f).toInt().coerceAtMost(maxColW)
        val finalH = side

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            isFocusable = false
        }

        val gridBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setGravity(Gravity.CENTER_HORIZONTAL)
            setPadding(0, ui.px(6f), 0, ui.px(96f)) // bottom room for floating slideshow button
        }

        val items = group.items
        val rows = ceil(items.size.toDouble() / cols).toInt()
        val showLabels = prefs.showGridLabels
        val singleShapeColor = YadoTheme.SINGLE_SHAPE_COLORS[
            prefs.shapesSingleColorIdx.coerceIn(0, YadoTheme.SINGLE_SHAPE_COLORS.lastIndex)
        ].color

        var idx = 0
        for (r in 0 until rows) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setGravity(Gravity.CENTER)
                layoutDirection = LAYOUT_DIRECTION_RTL
            }
            val rowItems = min(cols, items.size - idx)
            for (c in 0 until rowItems) {
                val itemIdx = idx
                val item = items[itemIdx]
                val isEnabled = item.id !in disabledSet
                val card: NeumorphicCardView = when (item.domain) {
                    Domain.COLORS, Domain.SHAPES -> {
                        val sc = if (prefs.shapesSingleColor) singleShapeColor
                        else YadoTheme.SHAPE_PASTELS[itemIdx % YadoTheme.SHAPE_PASTELS.size]
                        VectorItemCardView(context, ui, palette, item, sc, showLabels)
                    }
                    Domain.NUMBERS, Domain.ALPHABET -> {
                        val showSub = showLabels && item.displayText != null && item.name != item.displayText
                        TextItemCardView(context, ui, palette, item, showLabel = showSub)
                    }
                    else -> {
                        ImageCardView(context, ui, palette) { done ->
                            val asset = item.thumbAsset ?: item.imageAsset
                            if (asset != null) cache.loadAsync(asset, preferOpaque = true, onReady = done)
                            else done(null)
                        }.apply {
                            titleText = item.name
                            showBottomLabel = showLabels
                            fullImageAspect = false
                        }
                    }
                }
                card.cardRadius = ui.pxF(24f)
                card.setOnClickListener {
                    card.playPressBounce()
                    onItemClick(itemIdx)
                }
                card.setOnFocusChangeListener { v, hasFocus ->
                    if (hasFocus) {
                        scrollView.post {
                            val top = (v.parent as View).top - ui.px(24f)
                            scrollView.smoothScrollTo(0, top.coerceAtLeast(0))
                        }
                    }
                }
                val targetAlpha = if (isEnabled) 1f else 0.48f
                card.alpha = 0f
                card.translationY = ui.pxF(16f)
                card.animate()
                    .alpha(targetAlpha)
                    .translationY(0f)
                    .setStartDelay((itemIdx * 20L).coerceAtMost(260L))
                    .setDuration(220)
                    .start()

                cardViews.add(card)
                val lp = LinearLayout.LayoutParams(finalW, finalH)
                if (c < rowItems - 1) lp.marginEnd = gap
                rowLayout.addView(card, lp)
                idx++
            }
            val rlp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            if (r < rows - 1) rlp.bottomMargin = gap
            gridBox.addView(rowLayout, rlp)
        }

        scrollView.addView(gridBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Floating 3D claymorphism Slideshow button at bottom-right corner
        slideshowBtn = FloatingSlideshowButton(context, ui, palette) {
            onSlideshowClick()
        }
        val fabW = ui.px(134f)
        val fabH = ui.px(148f)
        val fabLp = LayoutParams(fabW, fabH, Gravity.BOTTOM or Gravity.RIGHT).apply {
            rightMargin = ui.px(30f)
            bottomMargin = ui.px(22f)
        }
        addView(slideshowBtn, fabLp)

        // Sync scroll rail
        scrollView.viewTreeObserver.addOnScrollChangedListener {
            updateRail()
        }
        scrollView.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                scrollView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                updateRail()
            }
        })
    }

    fun seekFraction(frac: Float) {
        if (maxScrollY > 0) {
            scrollView.scrollTo(0, (maxScrollY * frac).toInt())
        }
    }

    private fun updateRail() {
        val child = scrollView.getChildAt(0) ?: return
        maxScrollY = (child.height - scrollView.height).coerceAtLeast(0)
        scrollRail.updateScroll(scrollView.scrollY, maxScrollY, scrollView.height)
    }

    fun requestInitialFocus() {
        cardViews.firstOrNull()?.post { cardViews.firstOrNull()?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        titleView.setTextColor(p.textPrimary)
        cardViews.forEach { it.applyPalette(p) }
        slideshowBtn.applyPalette(p)
    }
}

private class FloatingSlideshowButton(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val onClickAction: () -> Unit
) : View(context) {

    private var hovered = false
    private var pressedFrac = 0f
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val orbRect = RectF()
    private val pillRect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setOnClickListener {
            animate().cancel()
            scaleX = 1.08f
            scaleY = 0.89f
            animate()
                .scaleX(if (isFocused) 1.07f else 1f)
                .scaleY(if (isFocused) 1.07f else 1f)
                .setDuration(240)
                .setInterpolator(OvershootInterpolator(2.3f))
                .start()
            onClickAction()
        }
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
        animate().scaleX(if (gainFocus) 1.07f else 1f).scaleY(if (gainFocus) 1.07f else 1f).setDuration(140).start()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressedFrac = 1f; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { pressedFrac = 0f; invalidate() }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val r = ui.pxF(45f)
        val cy = ui.pxF(52f)
        val active = isFocused || hovered

        orbRect.set(cx - r, cy - r, cx + r, cy + r)
        val orbFill = if (active) YadoTheme.PASTEL_CORAL else YadoTheme.PASTEL_BLUE
        val lip = ui.pxF(6.5f)
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = orbRect,
            radius = r,
            fillColor = orbFill,
            palette = palette,
            ui = ui,
            lipDepth = lip,
            pressedFraction = pressedFrac,
            showSpecularPill = true
        )
        if (active) {
            ClayDraw.drawClayFocusHalo(canvas, orbRect, r, palette.focusRing, 1f, ui)
        }

        iconPaint.color = YadoTheme.BRAND_NAVY
        iconPaint.textSize = ui.pxF(32f)
        val fm = iconPaint.fontMetrics
        val shiftY = (lip * 0.65f) * pressedFrac - lip * 0.45f
        canvas.drawText(FaIcons.PLAY, cx + ui.pxF(3f), cy + shiftY - (fm.ascent + fm.descent) / 2f, iconPaint)

        // Puffy clay pill behind "اسلایدشو" label
        val label = "اسلایدشو"
        labelPaint.textSize = ui.pxF(21f)
        val tw = labelPaint.measureText(label) + ui.pxF(26f)
        val ly = cy + r + ui.pxF(25f)
        pillRect.set(cx - tw / 2f, ly - ui.pxF(22f), cx + tw / 2f, ly + ui.pxF(12f))
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = pillRect,
            radius = ui.pxF(16f),
            fillColor = palette.surface,
            palette = palette,
            ui = ui,
            lipDepth = ui.pxF(3.5f),
            showSpecularPill = false
        )

        labelPaint.color = palette.textPrimary
        val lfm = labelPaint.fontMetrics
        canvas.drawText(label, cx, (pillRect.centerY() - ui.pxF(1.5f)) - (lfm.ascent + lfm.descent) / 2f, labelPaint)
    }
}
