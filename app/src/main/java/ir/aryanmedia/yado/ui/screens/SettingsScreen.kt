package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.model.AgeProfile
import ir.aryanmedia.yado.model.BazaarBillingManager
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.*

/**
 * Simplified Parental Settings screen for YADO 2 styled in Kids Claymorphism:
 * - Top-level Quick Parent Controls (Age Profile, Gentle Screen-Time Timer, Calm Sensory Mode,
 *   Cafe Bazaar Full Unlock status, Audio/Theme/Device, Onboarding & Privacy).
 * - Collapsible "تنظیمات پیشرفته والدین" section holding granular typography, color, slideshow & card filter controls.
 */
class SettingsView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val prefs: Prefs,
    private val billing: BazaarBillingManager,
    private val scrollRail: ScrollRailView,
    private val onThemeChanged: () -> Unit,
    private val onDeviceModeChanged: () -> Unit,
    private val onScreenTimeChanged: () -> Unit,
    private val onOpenPaywall: () -> Unit,
    private val onReplayOnboarding: () -> Unit,
    private val onOpenAboutPrivacy: () -> Unit,
    private val onOpenCardFilters: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private val rows = ArrayList<View>()
    private var maxScrollY = 0
    private val titleView: TextView
    private var advancedExpanded = false

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(16f), ui.px(28f), ui.px(16f))
        }

        titleView = TextView(context).apply {
            text = "تنظیمات والدین (یادو ۲)"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(46f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(12f), ui.px(4f), ui.px(12f), ui.px(32f))
        }

        fun addSection(target: LinearLayout, title: String) {
            val tv = TextView(context).apply {
                text = title
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(33f))
                setTextColor(YadoTheme.PASTEL_BLUE)
                setPadding(ui.px(10f), ui.px(16f), ui.px(10f), ui.px(8f))
            }
            target.addView(tv)
        }

        fun addToggle(target: LinearLayout, label: String, get: () -> Boolean, set: (Boolean) -> Unit) {
            val row = SettingRowView(context, ui, palette, label, { if (get()) "روشن" else "خاموش" }) {
                set(!get())
            }
            rows.add(row)
            target.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(80f)).apply {
                bottomMargin = ui.px(10f)
            })
        }

        fun addCycle(target: LinearLayout, label: String, getText: () -> String, step: (Int) -> Unit) {
            val row = SettingRowView(context, ui, palette, label, getText) {
                step(+1)
            }
            rows.add(row)
            target.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(80f)).apply {
                bottomMargin = ui.px(10f)
            })
        }

        fun addAction(target: LinearLayout, label: String, badgeProvider: () -> String, onClick: () -> Unit) {
            val row = SettingRowView(context, ui, palette, label, badgeProvider) {
                onClick()
            }
            rows.add(row)
            target.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(80f)).apply {
                bottomMargin = ui.px(10f)
            })
        }

        fun addColorPicker(target: LinearLayout, label: String, presets: List<NamedColor>, getIdx: () -> Int, setIdx: (Int) -> Unit) {
            val picker = ColorSwatchRowView(context, ui, palette, label, presets, getIdx, setIdx)
            rows.add(picker)
            target.addView(picker, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(10f)
            })
        }

        // === TOP-LEVEL QUICK PARENT SETTINGS ===
        addSection(list, "تنظیمات سریع و هوشمند والدین")

        addCycle(list, "پروفایل سنی کودک (اعمال خودکار تنظیمات پیشنهادی)", {
            AgeProfile.fromKey(prefs.ageProfileKey).title
        }) {
            val all = AgeProfile.values()
            val curIdx = all.indexOf(AgeProfile.fromKey(prefs.ageProfileKey)).coerceAtLeast(0)
            val next = all[(curIdx + 1) % all.size]
            prefs.applyAgeProfile(next)
            Toast.makeText(context, "پروفایل «${next.title}» اعمال شد: ${next.shortSubtitle}", Toast.LENGTH_SHORT).show()
            rows.forEach { it.invalidate() }
        }

        addCycle(list, "تایمر ملایم پایان بازی (خداحافظی خودکار)", {
            val m = prefs.screenTimeLimitMin
            if (m <= 0) "خاموش" else "${QuizPlayView.toPersianDigits(m)} دقیقه"
        }) {
            val opts = CommercialPolicy.SCREEN_TIME_OPTIONS_MIN
            val curIdx = opts.indexOf(prefs.screenTimeLimitMin).let { if (it < 0) 0 else it }
            val next = opts[(curIdx + 1) % opts.size]
            prefs.screenTimeLimitMin = next
            onScreenTimeChanged()
            val msg = if (next <= 0) "تایمر پایان بازی خاموش شد." else "تایمر ملایم روی ${QuizPlayView.toPersianDigits(next)} دقیقه تنظیم شد."
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }

        addToggle(list, "حالت آرام (تک‌رنگ کردن شکل‌ها برای کودکان حساس به رنگ)", { prefs.shapesSingleColor }, {
            prefs.shapesSingleColor = it
        })

        addAction(list, "نسخه کامل و خرید کافه‌بازار", {
            if (billing.isFullUnlocked) "فعال (۴۰ دسته)" else "نسخه رایگان"
        }) {
            onOpenPaywall()
        }

        addToggle(list, "صدای گوینده", { prefs.narratorEnabled }, { prefs.narratorEnabled = it })
        addToggle(list, "تم تیره (دارک مود)", { prefs.darkMode }, {
            prefs.darkMode = it
            onThemeChanged()
        })
        addCycle(list, "حالت دستگاه (بهینه‌سازی اندازه و فونت‌ها)", {
            if (prefs.isTvMode) "حالت تلویزیون (TV)" else "حالت موبایل و تبلت"
        }) {
            prefs.isTvMode = !prefs.isTvMode
            onDeviceModeChanged()
        }
        addToggle(list, "قفل والدین (نگه‌داشتن ۲ ثانیه برای ورود به تنظیمات)", { prefs.parentalLockEnabled }, {
            prefs.parentalLockEnabled = it
        })

        addAction(list, "درباره یادو ۲، حریم خصوصی کودک و پشتیبانی", { "مشاهده" }) {
            onOpenAboutPrivacy()
        }
        addAction(list, "مشاهده مجدد راهنمای شروع سریع (۳ اسلاید)", { "پخش مجدد" }) {
            onReplayOnboarding()
        }

        // === COLLAPSIBLE ADVANCED PARENT SETTINGS ===
        val advancedContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        addAction(list, "تنظیمات پیشرفته والدین (فونت، رنگ، فیلتر کارت، اسلایدشو و کوییز)", {
            if (advancedExpanded) "بستن ▲" else "نمایش ▼"
        }) {
            advancedExpanded = !advancedExpanded
            advancedContainer.visibility = if (advancedExpanded) View.VISIBLE else View.GONE
            scrollView.post { updateRail() }
        }

        val scaleChoices = listOf(70, 80, 90, 100, 115, 130)
        fun scaleLabel(v: Int): String = if (v == 100) "۱۰۰٪ (پیش‌فرض)" else "${QuizPlayView.toPersianDigits(v)}٪"
        fun nextScale(cur: Int): Int {
            val idx = scaleChoices.indexOfFirst { it >= cur }.let { if (it < 0) 3 else it }
            return scaleChoices[(idx + 1) % scaleChoices.size]
        }

        addSection(advancedContainer, "نمایش نوشته‌ها و اندازه کارت‌ها")
        addToggle(advancedContainer, "نمایش نام زیر کارت‌ها در لیست", { prefs.showGridLabels }, { prefs.showGridLabels = it })
        addToggle(advancedContainer, "نمایش نام کارت در حالت تمام‌صفحه", { prefs.showFullscreenTitle }, { prefs.showFullscreenTitle = it })
        addCycle(advancedContainer, "اندازه کارت‌ها در لیست (گرید)", { scaleLabel(prefs.gridCardScalePct) }) {
            prefs.gridCardScalePct = nextScale(prefs.gridCardScalePct)
        }
        addCycle(advancedContainer, "اندازه کارت‌ها در پیش‌نمایش تمام‌صفحه", { scaleLabel(prefs.previewCardScalePct) }) {
            prefs.previewCardScalePct = nextScale(prefs.previewCardScalePct)
        }
        addCycle(advancedContainer, "اندازه نوشته تمام‌صفحه", {
            listOf("کوچک", "متوسط", "درشت (پیش‌فرض)", "خیلی درشت", "بسیار درشت", "بسیار بسیار درشت")[prefs.fullscreenTextSizeLevel.coerceIn(0, 5)]
        }) { prefs.fullscreenTextSizeLevel = (prefs.fullscreenTextSizeLevel + 1) % 6 }
        addColorPicker(advancedContainer, "رنگ نوشته تمام‌صفحه", YadoTheme.TEXT_COLOR_PRESETS, { prefs.fullscreenTextColorIdx }) {
            prefs.fullscreenTextColorIdx = it
        }
        addColorPicker(advancedContainer, "رنگ پس‌زمینه کادر نوشته تمام‌صفحه", YadoTheme.BG_COLOR_PRESETS, { prefs.fullscreenBgColorIdx }) {
            prefs.fullscreenBgColorIdx = it
        }
        addColorPicker(advancedContainer, "رنگ ثابت شکل‌ها (در حالت آرام)", YadoTheme.SINGLE_SHAPE_COLORS, { prefs.shapesSingleColorIdx }) {
            prefs.shapesSingleColorIdx = it
        }

        addSection(advancedContainer, "انتخاب کارت‌های فعال (اسلایدشو و کوییز)")
        addAction(advancedContainer, "انتخاب کارت‌های هر دسته (مثلاً محدود کردن به ۳ کارت)", { "مدیریت" }) {
            onOpenCardFilters()
        }

        addSection(advancedContainer, "تنظیمات اسلایدشو")
        addCycle(advancedContainer, "ترتیب پخش اسلایدشو", {
            if (prefs.slideshowRandom) "تصادفی" else "به ترتیب"
        }) { prefs.slideshowRandom = !prefs.slideshowRandom }
        addCycle(advancedContainer, "فاصله بین کارت‌ها (وقتی تکرار ۱ بار است)", {
            "${QuizPlayView.toPersianDigits(prefs.slideshowIntervalSec)} ثانیه"
        }) {
            val next = prefs.slideshowIntervalSec + 1
            prefs.slideshowIntervalSec = if (next > 15) 3 else next
        }
        addCycle(advancedContainer, "تعداد دفعات خواندن نام هر کارت", {
            "${QuizPlayView.toPersianDigits(prefs.slideshowRepeats)} بار"
        }) {
            val next = prefs.slideshowRepeats + 1
            prefs.slideshowRepeats = if (next > 10) 1 else next
        }
        addCycle(advancedContainer, "فاصله سکوت بین هر بار تکرار صدا", {
            "${QuizPlayView.toPersianDigits(prefs.slideshowRepeatPauseSec)} ثانیه"
        }) {
            val next = prefs.slideshowRepeatPauseSec + 1
            prefs.slideshowRepeatPauseSec = if (next > 5) 1 else next
        }

        addSection(advancedContainer, "تنظیمات سوال بازی (کوییز)")
        addCycle(advancedContainer, "تعداد گزینه‌های هر سوال", {
            "${QuizPlayView.toPersianDigits(prefs.quizChoiceCount)} گزینه"
        }) {
            val next = prefs.quizChoiceCount + 1
            prefs.quizChoiceCount = if (next > 6) 2 else next
        }
        addToggle(advancedContainer, "مدل کوییز: صدا به تصویر", { prefs.quizSoundEnabled }, {
            if (!it && !prefs.quizTextEnabled && !prefs.quizJobToolsEnabled && !prefs.quizSportsToolsEnabled && !prefs.quizAnimalSoundEnabled) return@addToggle
            prefs.quizSoundEnabled = it
        })
        addToggle(advancedContainer, "مدل کوییز: متن به تصویر", { prefs.quizTextEnabled }, {
            if (!it && !prefs.quizSoundEnabled && !prefs.quizJobToolsEnabled && !prefs.quizSportsToolsEnabled && !prefs.quizAnimalSoundEnabled) return@addToggle
            prefs.quizTextEnabled = it
        })
        addToggle(advancedContainer, "مدل کوییز: وسایل کدوم شغله؟", { prefs.quizJobToolsEnabled }, {
            if (!it && !prefs.quizSoundEnabled && !prefs.quizTextEnabled && !prefs.quizSportsToolsEnabled && !prefs.quizAnimalSoundEnabled) return@addToggle
            prefs.quizJobToolsEnabled = it
        })
        addToggle(advancedContainer, "مدل کوییز: وسایل کدوم ورزشه؟", { prefs.quizSportsToolsEnabled }, {
            if (!it && !prefs.quizSoundEnabled && !prefs.quizTextEnabled && !prefs.quizJobToolsEnabled && !prefs.quizAnimalSoundEnabled) return@addToggle
            prefs.quizSportsToolsEnabled = it
        })
        addToggle(advancedContainer, "مدل کوییز: صدای کدوم حیوانه؟", { prefs.quizAnimalSoundEnabled }, {
            if (!it && !prefs.quizSoundEnabled && !prefs.quizTextEnabled && !prefs.quizJobToolsEnabled && !prefs.quizSportsToolsEnabled) return@addToggle
            prefs.quizAnimalSoundEnabled = it
        })

        addSection(advancedContainer, "صداهای تکمیلی")
        addToggle(advancedContainer, "پخش صدای واقعی حیوانات", { prefs.animalSoundsEnabled }, { prefs.animalSoundsEnabled = it })
        addToggle(advancedContainer, "جلوه‌های صوتی و کلیک حبابی", { prefs.sfxEnabled }, { prefs.sfxEnabled = it })

        list.addView(advancedContainer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val closeBtn = SettingRowView(context, ui, palette, "بازگشت از تنظیمات", { "بستن" }) {
            onBack()
        }
        rows.add(closeBtn)
        list.addView(closeBtn, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ui.px(80f)).apply {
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
        rows.forEach {
            if (it is NeumorphicCardView) it.applyPalette(p)
        }
    }
}

private class SettingRowView(
    context: Context,
    private val ui: UiScale,
    palette: YadoTheme.Palette,
    private val title: String,
    private val valueProvider: () -> String,
    private val onToggle: () -> Unit
) : NeumorphicCardView(context, ui, palette) {

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.RIGHT
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.koodak
        textAlign = Paint.Align.CENTER
    }
    private val pillRect = RectF()

    init {
        cardRadius = ui.pxF(22f)
        setOnClickListener {
            playPressBounce()
            onToggle()
            invalidate()
        }
    }

    override fun drawCardContent(canvas: Canvas, bounds: RectF) {
        val pal = currentPalette()
        titlePaint.color = pal.textPrimary
        titlePaint.textSize = ui.pxF(26f)
        val fm = titlePaint.fontMetrics
        val cy = bounds.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(title, bounds.right - ui.pxF(26f), cy, titlePaint)

        val valStr = valueProvider()
        valuePaint.textSize = ui.pxF(23f)
        val tw = valuePaint.measureText(valStr)
        val pillW = maxOf(ui.pxF(146f), tw + ui.pxF(46f))
        val pillH = ui.pxF(46f)
        pillRect.set(
            bounds.left + ui.pxF(22f),
            bounds.centerY() - pillH / 2f,
            bounds.left + ui.pxF(22f) + pillW,
            bounds.centerY() + pillH / 2f
        )
        val pillFill = when (valStr) {
            "خاموش" -> pal.surfaceAlt
            "روشن" -> YadoTheme.PASTEL_MINT
            else -> YadoTheme.PASTEL_BLUE
        }
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = pillRect,
            radius = pillH / 2f,
            fillColor = pillFill,
            palette = pal,
            ui = ui,
            lipDepth = ui.pxF(4f),
            showSpecularPill = false
        )

        valuePaint.color = if (valStr == "خاموش") pal.textSecondary else YadoTheme.BRAND_NAVY
        val vfm = valuePaint.fontMetrics
        canvas.drawText(valStr, pillRect.centerX(), (pillRect.centerY() - ui.pxF(1.5f)) - (vfm.ascent + vfm.descent) / 2f, valuePaint)
    }
}

private class ColorSwatchRowView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val title: String,
    private val presets: List<NamedColor>,
    private val getIdx: () -> Int,
    private val setIdx: (Int) -> Unit
) : LinearLayout(context) {

    private val titleTv: TextView
    private val swatchBtns = ArrayList<SwatchDot>()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        setPadding(ui.px(20f), ui.px(10f), ui.px(20f), ui.px(10f))

        titleTv = TextView(context).apply {
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(29f))
            setTextColor(palette.textPrimary)
        }
        updateTitle()
        addView(titleTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFocusable = false
        }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setGravity(Gravity.CENTER_VERTICAL)
            setPadding(ui.px(4f), ui.px(4f), ui.px(4f), ui.px(4f))
        }
        val dotSize = if (ui.isTv) ui.px(48f) else ui.px(58f)
        presets.forEachIndexed { idx, nc ->
            val dot = SwatchDot(context, ui, palette, nc.color) {
                setIdx(idx)
                updateTitle()
                refreshDots()
            }
            dot.isChosen = (idx == getIdx())
            swatchBtns.add(dot)
            val lp = LayoutParams(dotSize, dotSize)
            if (idx < presets.lastIndex) lp.marginEnd = ui.px(10f)
            row.addView(dot, lp)
        }
        hScroll.addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(hScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun updateTitle() {
        val chosen = presets[getIdx().coerceIn(0, presets.lastIndex)]
        titleTv.text = "$title: ${chosen.name}"
    }

    private fun refreshDots() {
        val cur = getIdx()
        swatchBtns.forEachIndexed { i, d -> d.isChosen = (i == cur); d.invalidate() }
    }
}

private class SwatchDot(
    context: Context,
    private val ui: UiScale,
    private val palette: YadoTheme.Palette,
    private val swatchColor: Int,
    private val onPick: () -> Unit
) : View(context) {
    var isChosen = false
    private var hovered = false
    private val dotRect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setOnClickListener { onPick() }
        setOnHoverListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> { hovered = true; invalidate(); true }
                MotionEvent.ACTION_HOVER_EXIT -> { hovered = false; invalidate(); true }
                else -> false
            }
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        animate().scaleX(if (gainFocus) 1.18f else 1f).scaleY(if (gainFocus) 1.18f else 1f).setDuration(120).start()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val pad = ui.pxF(5f)
        dotRect.set(pad, pad, width - pad, height - pad)
        val rad = minOf(dotRect.width(), dotRect.height()) / 2f
        val fillCol = if (Color.alpha(swatchColor) == 0) palette.surfaceAlt else swatchColor
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = dotRect,
            radius = rad,
            fillColor = fillCol,
            palette = palette,
            ui = ui,
            lipDepth = ui.pxF(3.5f),
            accentBorderColor = if (isChosen) YadoTheme.PASTEL_MINT else null,
            showSpecularPill = false
        )
        if (isFocused || hovered) {
            ClayDraw.drawClayFocusHalo(canvas, dotRect, rad, palette.focusRing, 1f, ui)
        }
    }
}
