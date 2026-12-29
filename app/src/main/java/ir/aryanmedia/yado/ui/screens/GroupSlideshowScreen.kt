package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.model.*
import ir.aryanmedia.yado.ui.*
import java.util.Collections

/**
 * Group Slideshow picker allowing selection of any subset of categories across all domains
 * (animals, fruits, vegetables, jobs, colors, shapes) and choosing sequential vs random playback.
 * The local random toggle applies ONLY to this group slideshow and overrides prefs.slideshowRandom.
 */
class GroupSlideshowPickerView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val catalog: Catalog,
    private val prefs: Prefs,
    private val scrollRail: ScrollRailView,
    initialSelectedIds: Set<String>,
    initialRandom: Boolean,
    private val onStartSlideshow: (selectedIds: Set<String>, items: List<ContentItem>, isRandom: Boolean) -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val allGroups: List<CategoryGroup>
    private val selectedIds = LinkedHashSet<String>()
    private var localRandom = initialRandom

    private val scrollView: ScrollView
    private val titleView: TextView
    private val subtitleView: TextView
    private val orderBtn: GroupActionPill
    private val startBtn: GroupActionPill
    private val selectAllBtn: GroupActionPill
    private val clearBtn: GroupActionPill
    private val rowViews = ArrayList<GroupSelectRow>()
    private var maxScrollY = 0

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val orderedDomains = listOf(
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
        allGroups = orderedDomains.flatMap { (dom, _) -> catalog.groupsForDomain(dom) }
        val validIds = allGroups.map { it.id }.toHashSet()
        selectedIds.addAll(initialSelectedIds.filter { it in validIds })

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(26f), ui.px(14f), ui.px(26f), ui.px(14f))
        }

        titleView = TextView(context).apply {
            text = "اسلایدشو گروهی"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        subtitleView = TextView(context).apply {
            text = "دسته‌های دلخواه را انتخاب کنید؛ ترتیب انتخاب‌شده اینجا مستقل از تنظیمات است"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(24f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(subtitleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(2f)
            bottomMargin = ui.px(12f)
        })

        // Top controls row: Start | Order (Sequential/Random) | Select All | Clear
        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setGravity(Gravity.CENTER)
        }
        startBtn = GroupActionPill(context, ui, palette, "", FaIcons.PLAY, YadoTheme.PASTEL_MINT) {
            if (selectedIds.isEmpty()) {
                Toast.makeText(context, "حداقل یک دسته‌بندی انتخاب کنید", Toast.LENGTH_SHORT).show()
                return@GroupActionPill
            }
            val combined = ArrayList<ContentItem>()
            for (g in allGroups) {
                if (g.id in selectedIds) {
                    val active = prefs.activeItemsFor(g).ifEmpty { g.items }
                    combined.addAll(active)
                }
            }
            if (combined.isEmpty()) {
                Toast.makeText(context, "کارتی برای پخش پیدا نشد", Toast.LENGTH_SHORT).show()
                return@GroupActionPill
            }
            if (localRandom) {
                Collections.shuffle(combined)
            }
            onStartSlideshow(LinkedHashSet(selectedIds), combined, localRandom)
        }
        orderBtn = GroupActionPill(context, ui, palette, "", FaIcons.SORT_NUMERIC, YadoTheme.PASTEL_YELLOW) {
            localRandom = !localRandom
            saveSelections()
            refreshHeaderButtons()
        }
        selectAllBtn = GroupActionPill(context, ui, palette, "همه", FaIcons.CHECK, YadoTheme.PASTEL_BLUE) {
            selectedIds.addAll(allGroups.map { it.id })
            rowViews.forEach { it.checked = true }
            saveSelections()
            refreshHeaderButtons()
        }
        clearBtn = GroupActionPill(context, ui, palette, "هیچ‌کدام", FaIcons.TIMES, YadoTheme.PASTEL_CORAL) {
            selectedIds.clear()
            rowViews.forEach { it.checked = false }
            saveSelections()
            refreshHeaderButtons()
        }
        val pillH = ui.px(64f)
        controlsRow.addView(startBtn, LinearLayout.LayoutParams(ui.px(320f), pillH).apply { marginEnd = ui.px(12f) })
        controlsRow.addView(orderBtn, LinearLayout.LayoutParams(ui.px(290f), pillH).apply { marginEnd = ui.px(12f) })
        controlsRow.addView(selectAllBtn, LinearLayout.LayoutParams(ui.px(160f), pillH).apply { marginEnd = ui.px(12f) })
        controlsRow.addView(clearBtn, LinearLayout.LayoutParams(ui.px(190f), pillH))

        root.addView(controlsRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(10f), ui.px(4f), ui.px(10f), ui.px(24f))
        }

        for ((dom, heading) in orderedDomains) {
            val groups = catalog.groupsForDomain(dom)
            if (groups.isEmpty()) continue
            val hTv = TextView(context).apply {
                text = heading
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(30f))
                setTextColor(YadoTheme.PASTEL_BLUE)
                setPadding(ui.px(10f), ui.px(12f), ui.px(10f), ui.px(6f))
            }
            list.addView(hTv)

            for (g in groups) {
                val activeCount = prefs.activeItemsFor(g).ifEmpty { g.items }.size
                val badge = "${QuizPlayView.toPersianDigits(activeCount)} کارت"
                val row = GroupSelectRow(
                    context = context,
                    ui = ui,
                    palette = palette,
                    title = g.displayLabel(),
                    badgeText = badge,
                    initialChecked = g.id in selectedIds
                ) { isNowChecked ->
                    if (isNowChecked) selectedIds.add(g.id) else selectedIds.remove(g.id)
                    saveSelections()
                    refreshHeaderButtons()
                }
                rowViews.add(row)
                list.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(70f)).apply {
                    bottomMargin = ui.px(8f)
                })
            }
        }

        val backBtn = GroupActionPill(context, ui, palette, "بازگشت", FaIcons.ARROW_RIGHT, YadoTheme.PASTEL_PEACH) {
            onBack()
        }
        list.addView(backBtn, LinearLayout.LayoutParams(ui.px(240f), ui.px(62f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = ui.px(12f)
        })

        scrollView.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        refreshHeaderButtons()
        scrollView.viewTreeObserver.addOnScrollChangedListener { updateRail() }
        scrollView.post { updateRail() }
    }

    private fun saveSelections() {
        prefs.groupSlideshowIds = LinkedHashSet(selectedIds)
        prefs.groupSlideshowRandom = localRandom
    }

    private fun refreshHeaderButtons() {
        val count = selectedIds.size
        startBtn.label = if (count > 0) {
            "شروع پخش (${QuizPlayView.toPersianDigits(count)} دسته)"
        } else {
            "شروع اسلایدشو"
        }
        if (localRandom) {
            orderBtn.label = "ترتیب: تصادفی"
            orderBtn.icon = FaIcons.RANDOM
            orderBtn.accent = YadoTheme.PASTEL_LAVENDER
        } else {
            orderBtn.label = "ترتیب: به ترتیب"
            orderBtn.icon = FaIcons.SORT_NUMERIC
            orderBtn.accent = YadoTheme.PASTEL_YELLOW
        }
        startBtn.invalidate()
        orderBtn.invalidate()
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
        (rowViews.firstOrNull() ?: startBtn).post { (rowViews.firstOrNull() ?: startBtn).requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        titleView.setTextColor(p.textPrimary)
        subtitleView.setTextColor(p.textSecondary)
        startBtn.applyPalette(p)
        orderBtn.applyPalette(p)
        selectAllBtn.applyPalette(p)
        clearBtn.applyPalette(p)
        rowViews.forEach { it.applyPalette(p) }
    }
}

private class GroupActionPill(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    var label: String,
    var icon: String,
    var accent: Int,
    private val onTap: () -> Unit
) : NeumorphicCardView(context, ui, palette) {

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }

    init {
        cardRadius = ui.pxF(22f)
        fillColor = accent
        setOnClickListener {
            playPressBounce()
            onTap()
        }
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        fillColor = accent
        iconPaint.color = YadoTheme.BRAND_NAVY
        textPaint.color = YadoTheme.BRAND_NAVY
        iconPaint.textSize = ui.pxF(24f)
        textPaint.textSize = ui.pxF(24f)

        val iw = iconPaint.measureText(icon)
        val tw = textPaint.measureText(label)
        val gap = ui.pxF(12f)
        val totalW = iw + gap + tw
        val startRight = bounds.centerX() + totalW / 2f
        val ifm = iconPaint.fontMetrics
        val tfm = textPaint.fontMetrics
        canvas.drawText(icon, startRight - iw / 2f, bounds.centerY() - (ifm.ascent + ifm.descent) / 2f, iconPaint)
        canvas.drawText(label, startRight - iw - gap - tw / 2f, bounds.centerY() - (tfm.ascent + tfm.descent) / 2f, textPaint)
    }
}

private class GroupSelectRow(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val title: String,
    private val badgeText: String,
    initialChecked: Boolean,
    private val onToggle: (Boolean) -> Unit
) : NeumorphicCardView(context, ui, palette) {

    var checked: Boolean = initialChecked
        set(value) {
            field = value
            invalidate()
        }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.RIGHT
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val checkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val checkIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val checkRect = RectF()
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillRect = RectF()

    init {
        cardRadius = ui.pxF(18f)
        setOnClickListener {
            playPressBounce()
            checked = !checked
            onToggle(checked)
        }
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val pal = currentPalette()
        val boxSize = ui.pxF(36f)
        checkRect.set(
            bounds.right - ui.pxF(20f) - boxSize,
            bounds.centerY() - boxSize / 2f,
            bounds.right - ui.pxF(20f),
            bounds.centerY() + boxSize / 2f
        )
        checkBgPaint.color = if (checked) YadoTheme.PASTEL_MINT else pal.surfaceAlt
        canvas.drawRoundRect(checkRect, ui.pxF(10f), ui.pxF(10f), checkBgPaint)
        if (checked) {
            checkIconPaint.color = YadoTheme.BRAND_NAVY
            checkIconPaint.textSize = ui.pxF(20f)
            val cfm = checkIconPaint.fontMetrics
            canvas.drawText(FaIcons.CHECK, checkRect.centerX(), checkRect.centerY() - (cfm.ascent + cfm.descent) / 2f, checkIconPaint)
        }

        titlePaint.color = pal.textPrimary
        titlePaint.textSize = ui.pxF(25f)
        val fm = titlePaint.fontMetrics
        canvas.drawText(title, checkRect.left - ui.pxF(16f), bounds.centerY() - (fm.ascent + fm.descent) / 2f, titlePaint)

        badgePaint.textSize = ui.pxF(21f)
        val tw = badgePaint.measureText(badgeText)
        val pillW = maxOf(ui.pxF(110f), tw + ui.pxF(32f))
        val pillH = ui.pxF(38f)
        pillRect.set(
            bounds.left + ui.pxF(20f),
            bounds.centerY() - pillH / 2f,
            bounds.left + ui.pxF(20f) + pillW,
            bounds.centerY() + pillH / 2f
        )
        pillPaint.color = if (checked) YadoTheme.PASTEL_BLUE else pal.surfaceAlt
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
        badgePaint.color = if (checked) YadoTheme.BRAND_NAVY else pal.textSecondary
        val bfm = badgePaint.fontMetrics
        canvas.drawText(badgeText, pillRect.centerX(), pillRect.centerY() - (bfm.ascent + bfm.descent) / 2f, badgePaint)
    }
}
