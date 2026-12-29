package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.model.*
import ir.aryanmedia.yado.ui.*
import kotlin.math.ceil
import kotlin.math.min

/**
 * Lists all categories so parents can choose which cards are active in Slideshow and Quiz
 * for each category (e.g. restricting a 12-card category to only 3 cards for a toddler).
 */
class CategoryFilterListView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val catalog: Catalog,
    private val prefs: Prefs,
    private val scrollRail: ScrollRailView,
    private val onPickCategory: (CategoryGroup) -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private val rows = ArrayList<NeumorphicCardView>()
    private val titleView: TextView
    private val subtitleView: TextView
    private var maxScrollY = 0

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(16f), ui.px(28f), ui.px(16f))
        }

        titleView = TextView(context).apply {
            text = "انتخاب کارت‌های فعال هر دسته"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(46f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        subtitleView = TextView(context).apply {
            text = "تعیین کنید در اسلایدشو و کوییز هر دسته کدام کارت‌ها نمایش داده شوند"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(subtitleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(4f)
            bottomMargin = ui.px(14f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(12f), ui.px(4f), ui.px(12f), ui.px(28f))
        }

        val domains = listOf(
            Domain.ANIMALS to "حیوانات",
            Domain.FRUITS to "میوه‌ها",
            Domain.VEG to "سبزیجات و صیفی‌جات",
            Domain.FOODS to "غذاها",
            Domain.VEHICLES to "وسایل نقلیه",
            Domain.CLOTHES to "لباس‌ها",
            Domain.JOBS to "شغل‌ها",
            Domain.SPORTS to "ورزش‌ها",
            Domain.COLORS to "رنگ‌ها",
            Domain.SHAPES to "شکل‌ها",
            Domain.NUMBERS to "اعداد",
            Domain.ALPHABET to "الفبا"
        )

        for ((dom, heading) in domains) {
            val hTv = TextView(context).apply {
                text = heading
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(32f))
                setTextColor(YadoTheme.PASTEL_BLUE)
                setPadding(ui.px(10f), ui.px(14f), ui.px(10f), ui.px(8f))
            }
            list.addView(hTv)

            for (g in catalog.groupsForDomain(dom)) {
                val activeCount = prefs.activeItemsFor(g).size
                val totalCount = g.items.size
                val isFiltered = activeCount < totalCount
                val badge = "${QuizPlayView.toPersianDigits(activeCount)} از ${QuizPlayView.toPersianDigits(totalCount)} فعال"
                val row = FilterCategoryRow(context, ui, palette, g.displayLabel(), badge, isFiltered) {
                    onPickCategory(g)
                }
                rows.add(row)
                list.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(74f)).apply {
                    bottomMargin = ui.px(10f)
                })
            }
        }

        val backRow = FilterCategoryRow(context, ui, palette, "بازگشت به تنظیمات", "بستن", false) {
            onBack()
        }
        rows.add(backRow)
        list.addView(backRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(74f)).apply {
            topMargin = ui.px(12f)
        })

        scrollView.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        scrollView.viewTreeObserver.addOnScrollChangedListener { updateRail() }
        scrollView.post { updateRail() }
    }

    fun seekFraction(frac: Float) {
        if (maxScrollY > 0) scrollView.scrollTo(0, (maxScrollY * frac).toInt())
    }

    private fun updateRail() {
        val child = scrollView.getChildAt(0) ?: return
        maxScrollY = (child.height - scrollView.height).coerceAtLeast(0)
        scrollRail.updateScroll(scrollView.scrollY, maxScrollY, scrollView.height)
    }

    fun requestInitialFocus() {
        rows.firstOrNull()?.post { rows.firstOrNull()?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        titleView.setTextColor(p.textPrimary)
        subtitleView.setTextColor(p.textSecondary)
        rows.forEach { it.applyPalette(p) }
    }
}

private class FilterCategoryRow(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val title: String,
    private val badgeText: String,
    private val highlighted: Boolean,
    private val onTap: () -> Unit
) : NeumorphicCardView(context, ui, palette) {

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.RIGHT
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillRect = RectF()

    init {
        cardRadius = ui.pxF(20f)
        setOnClickListener {
            playPressBounce()
            onTap()
        }
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val pal = currentPalette()
        titlePaint.color = pal.textPrimary
        titlePaint.textSize = ui.pxF(26f)
        val fm = titlePaint.fontMetrics
        canvas.drawText(title, bounds.right - ui.pxF(24f), bounds.centerY() - (fm.ascent + fm.descent) / 2f, titlePaint)

        badgePaint.textSize = ui.pxF(22f)
        val tw = badgePaint.measureText(badgeText)
        val pillW = maxOf(ui.pxF(164f), tw + ui.pxF(40f))
        val pillH = ui.pxF(44f)
        pillRect.set(
            bounds.left + ui.pxF(22f),
            bounds.centerY() - pillH / 2f,
            bounds.left + ui.pxF(22f) + pillW,
            bounds.centerY() + pillH / 2f
        )
        pillPaint.color = if (highlighted) YadoTheme.PASTEL_CORAL else YadoTheme.PASTEL_MINT
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
        badgePaint.color = YadoTheme.BRAND_NAVY
        val bfm = badgePaint.fontMetrics
        canvas.drawText(badgeText, pillRect.centerX(), pillRect.centerY() - (bfm.ascent + bfm.descent) / 2f, badgePaint)
    }
}

/**
 * Per-category item toggle grid allowing parents to pick exact cards (or quick presets like
 * "۳ تای اول" / "۵ تای اول" / "همه") for Slideshow and Quiz.
 */
class CategoryCardPickerView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val cache: AssetCache,
    private val prefs: Prefs,
    private val group: CategoryGroup,
    private val scrollRail: ScrollRailView,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private val titleView: TextView
    private val statusView: TextView
    private val disabledSet = HashSet<String>(prefs.disabledItemIdsFor(group.id))
    private val cardHolders = ArrayList<ToggleCardHolder>()
    private val actionChips = ArrayList<ActionChipView>()
    private var maxScrollY = 0

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(24f), ui.px(14f), ui.px(24f), ui.px(14f))
        }

        titleView = TextView(context).apply {
            text = group.displayLabel()
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        statusView = TextView(context).apply {
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(statusView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(4f)
            bottomMargin = ui.px(10f)
        })

        // Quick preset chips
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFocusable = false
        }
        val chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setGravity(Gravity.CENTER)
        }
        fun addChip(label: String, color: Int, action: () -> Unit) {
            val chip = ActionChipView(context, ui, palette, label, color, action)
            actionChips.add(chip)
            chipRow.addView(chip, LinearLayout.LayoutParams(ui.px(178f), ui.px(58f)).apply {
                marginEnd = ui.px(12f)
            })
        }
        addChip("همه کارت‌ها", YadoTheme.PASTEL_MINT) {
            disabledSet.clear()
            saveAndRefresh()
        }
        addChip("فقط ۳ تای اول", YadoTheme.PASTEL_YELLOW) {
            disabledSet.clear()
            group.items.drop(3).forEach { disabledSet.add(it.id) }
            saveAndRefresh()
        }
        addChip("فقط ۵ تای اول", YadoTheme.PASTEL_BLUE) {
            disabledSet.clear()
            group.items.drop(5).forEach { disabledSet.add(it.id) }
            saveAndRefresh()
        }
        addChip("ذخیره و بازگشت", YadoTheme.PASTEL_CORAL) {
            onBack()
        }
        chipScroll.addView(chipRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        root.addView(chipScroll, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = ui.px(12f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val gridBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setGravity(Gravity.CENTER_HORIZONTAL)
            setPadding(0, ui.px(6f), 0, ui.px(28f))
        }

        val cols = 4
        val availW = ui.widthPx - ui.sidebarReservedW - ui.mobileRightReserve - ui.px(60f)
        val gap = ui.px(16f)
        val cardSize = ((availW - gap * (cols - 1)) / cols).coerceAtMost(ui.px(250f))
        val items = group.items
        val rows = ceil(items.size.toDouble() / cols).toInt()
        val singleShapeColor = YadoTheme.SINGLE_SHAPE_COLORS[
            prefs.shapesSingleColorIdx.coerceIn(0, YadoTheme.SINGLE_SHAPE_COLORS.lastIndex)
        ].color

        var idx = 0
        for (r in 0 until rows) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = LAYOUT_DIRECTION_RTL
                setGravity(Gravity.CENTER)
            }
            val count = min(cols, items.size - idx)
            for (c in 0 until count) {
                val itemIdx = idx
                val item = items[itemIdx]
                val card: NeumorphicCardView = when (item.domain) {
                    Domain.COLORS, Domain.SHAPES -> {
                        val sc = if (prefs.shapesSingleColor) singleShapeColor
                        else YadoTheme.SHAPE_PASTELS[itemIdx % YadoTheme.SHAPE_PASTELS.size]
                        VectorItemCardView(context, ui, palette, item, sc, showLabel = true)
                    }
                    Domain.NUMBERS, Domain.ALPHABET -> {
                        val showSub = item.displayText != null && item.name != item.displayText
                        TextItemCardView(context, ui, palette, item, showLabel = showSub)
                    }
                    else -> {
                        ImageCardView(context, ui, palette) { done ->
                            val asset = item.thumbAsset ?: item.imageAsset
                            if (asset != null) cache.loadAsync(asset, preferOpaque = true, onReady = done)
                            else done(null)
                        }.apply {
                            titleText = item.name
                            showBottomLabel = true
                        }
                    }
                }
                val holder = FrameLayout(context)
                val badge = CheckBadgeView(context, ui)
                holder.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                holder.addView(badge, LayoutParams(ui.px(44f), ui.px(44f), Gravity.TOP or Gravity.RIGHT).apply {
                    topMargin = ui.px(10f)
                    rightMargin = ui.px(10f)
                })
                card.cardRadius = ui.pxF(22f)
                card.setOnClickListener {
                    card.playPressBounce()
                    toggleItem(item.id)
                }
                card.setOnFocusChangeListener { v, hasFocus ->
                    if (hasFocus) {
                        scrollView.post {
                            val top = (v.parent.parent as View).top - ui.px(24f)
                            scrollView.smoothScrollTo(0, top.coerceAtLeast(0))
                        }
                    }
                }

                cardHolders.add(ToggleCardHolder(item.id, card, badge))
                val lp = LinearLayout.LayoutParams(cardSize, cardSize)
                if (c < count - 1) lp.marginEnd = gap
                rowLayout.addView(holder, lp)
                idx++
            }
            val rlp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            if (r < rows - 1) rlp.bottomMargin = gap
            gridBox.addView(rowLayout, rlp)
        }

        scrollView.addView(gridBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        refreshStates()
        scrollView.viewTreeObserver.addOnScrollChangedListener { updateRail() }
        scrollView.post { updateRail() }
    }

    private fun toggleItem(itemId: String) {
        if (itemId in disabledSet) {
            disabledSet.remove(itemId)
        } else {
            val activeNow = group.items.size - disabledSet.size
            if (activeNow <= 1) {
                Toast.makeText(context, "حداقل باید ۱ کارت در این دسته فعال بماند", Toast.LENGTH_SHORT).show()
                return
            }
            disabledSet.add(itemId)
        }
        saveAndRefresh()
    }

    private fun saveAndRefresh() {
        prefs.setDisabledItemIdsFor(group.id, disabledSet)
        refreshStates()
    }

    private fun refreshStates() {
        val activeCount = group.items.count { it.id !in disabledSet }
        val total = group.items.size
        statusView.text = "فعال برای اسلایدشو و کوییز: ${QuizPlayView.toPersianDigits(activeCount)} از ${QuizPlayView.toPersianDigits(total)}"
        for (h in cardHolders) {
            val enabled = h.itemId !in disabledSet
            h.card.selectedState = enabled
            h.card.alpha = if (enabled) 1f else 0.42f
            h.badge.checked = enabled
            h.badge.invalidate()
        }
    }

    fun seekFraction(frac: Float) {
        if (maxScrollY > 0) scrollView.scrollTo(0, (maxScrollY * frac).toInt())
    }

    private fun updateRail() {
        val child = scrollView.getChildAt(0) ?: return
        maxScrollY = (child.height - scrollView.height).coerceAtLeast(0)
        scrollRail.updateScroll(scrollView.scrollY, maxScrollY, scrollView.height)
    }

    fun requestInitialFocus() {
        actionChips.firstOrNull()?.post { actionChips.firstOrNull()?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        titleView.setTextColor(p.textPrimary)
        statusView.setTextColor(p.textSecondary)
        actionChips.forEach { it.applyPalette(p) }
        cardHolders.forEach { it.card.applyPalette(p) }
    }

    private data class ToggleCardHolder(
        val itemId: String,
        val card: NeumorphicCardView,
        val badge: CheckBadgeView
    )
}

private class ActionChipView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val label: String,
    private val tint: Int,
    onTap: () -> Unit
) : NeumorphicCardView(context, ui, palette) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }

    init {
        cardRadius = ui.pxF(24f)
        fillColor = tint
        setOnClickListener {
            playPressBounce()
            onTap()
        }
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        textPaint.color = YadoTheme.BRAND_NAVY
        textPaint.textSize = ui.pxF(22f)
        val fm = textPaint.fontMetrics
        canvas.drawText(label, bounds.centerX(), bounds.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)
    }
}

private class CheckBadgeView(
    context: Context,
    private val ui: UiScale
) : View(context) {
    var checked = true
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.42f
        bg.color = if (checked) YadoTheme.PASTEL_MINT else Color.parseColor("#B0BEC5")
        canvas.drawCircle(cx, cy, r, bg)
        border.strokeWidth = ui.pxF(2.5f)
        border.color = Color.WHITE
        canvas.drawCircle(cx, cy, r, border)
        icon.color = if (checked) YadoTheme.BRAND_NAVY else Color.WHITE
        icon.textSize = r * 1.15f
        val fm = icon.fontMetrics
        canvas.drawText(if (checked) FaIcons.CHECK else FaIcons.TIMES, cx, cy - (fm.ascent + fm.descent) / 2f, icon)
    }
}
