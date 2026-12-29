package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ir.aryanmedia.yado.model.AgeProfile
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.*

/**
 * First-run 3-slide visual onboarding for parents (also replayable from Help/Settings).
 * Styled in puffy Kids Claymorphism with bespoke 3D clay hero illustrations.
 */
class OnboardingView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val prefs: Prefs,
    private val onFinish: (AgeProfile) -> Unit
) : FrameLayout(context) {

    private var currentSlide = 0
    private var selectedProfile: AgeProfile = AgeProfile.fromKey(prefs.ageProfileKey)
    private val slideHost: FrameLayout
    private val dotViews = ArrayList<View>()
    private val primaryBtn: ActionPillButton
    private val skipBtn: ActionPillButton
    private var focusTarget: View? = null

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(palette.bg)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(36f), ui.px(18f), ui.px(36f), ui.px(18f))
        }

        // Top puffy clay step indicator pills
        val dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        for (i in 0 until 3) {
            val dot = View(context)
            dotViews.add(dot)
            val sz = ui.px(18f)
            dotsRow.addView(dot, LinearLayout.LayoutParams(sz, sz).apply {
                leftMargin = ui.px(8f)
                rightMargin = ui.px(8f)
            })
        }
        root.addView(dotsRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        slideHost = FrameLayout(context)
        root.addView(slideHost, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom controls
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        primaryBtn = ActionPillButton(context, ui, palette, "بعدی", YadoTheme.PASTEL_BLUE) {
            if (currentSlide < 2) {
                currentSlide++
                renderSlide()
            } else {
                prefs.applyAgeProfile(selectedProfile)
                prefs.onboardingCompleted = true
                onFinish(selectedProfile)
            }
        }
        skipBtn = ActionPillButton(context, ui, palette, "رد کردن", palette.surfaceAlt) {
            prefs.onboardingCompleted = true
            onFinish(selectedProfile)
        }

        actionsRow.addView(primaryBtn, LinearLayout.LayoutParams(ui.px(290f), ui.px(78f)).apply {
            marginEnd = ui.px(18f)
        })
        actionsRow.addView(skipBtn, LinearLayout.LayoutParams(ui.px(210f), ui.px(78f)))

        root.addView(actionsRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(14f)
        })

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        renderSlide()
    }

    private fun renderSlide() {
        slideHost.removeAllViews()
        dotViews.forEachIndexed { idx, v ->
            val active = idx == currentSlide
            val lp = v.layoutParams as LinearLayout.LayoutParams
            lp.width = if (active) ui.px(44f) else ui.px(20f)
            lp.height = ui.px(20f)
            v.layoutParams = lp
            v.background = ClayDraw.drawable(
                ui = ui,
                palette = palette,
                fillColor = if (active) YadoTheme.PASTEL_BLUE else palette.divider,
                cornerRadius = ui.pxF(12f),
                lipDepth = ui.pxF(3f),
                showSpecularPill = false
            )
        }

        when (currentSlide) {
            0 -> {
                primaryBtn.label = "بعدی"
                skipBtn.visibility = View.VISIBLE
                slideHost.addView(
                    buildInfoSlide(
                        heroAsset = "ui/clay_welcome.webp",
                        icon = FaIcons.STAR,
                        accent = YadoTheme.PASTEL_MINT,
                        title = "خوش آمدید به یادو ۲",
                        subtitle = "محیطی ۱۰۰٪ آفلاین، بدون تبلیغات و امن برای یادگیری کودک روی موبایل و اندروید تی‌وی",
                        bullets = listOf(
                            "۴ دسته محبوب (۴۶ کارت) برای همیشه رایگان و بدون محدودیت زمانی باز است.",
                            "هیچ تبلیغ، ردیاب یا خرید ناخواسته‌ای در محیط کودک وجود ندارد.",
                            "صدای گوینده فارسی، تصویرهای واقعی و ۵ مدل سوال‌بازی شاد."
                        )
                    ),
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                )
                focusTarget = primaryBtn
            }
            1 -> {
                primaryBtn.label = "انتخاب رده سنی"
                skipBtn.visibility = View.VISIBLE
                slideHost.addView(
                    buildInfoSlide(
                        heroAsset = "ui/clay_parents.webp",
                        icon = FaIcons.LOCK,
                        accent = YadoTheme.PASTEL_LAVENDER,
                        title = "کنترل هوشمند و بی‌دردسر برای والدین",
                        subtitle = "طراحی‌شده برای آرامش خیال شما، هم با لمس و هم با ریموت تلویزیون",
                        bullets = listOf(
                            "قفل ۲ ثانیه‌ای تنظیمات: برای ورود به تنظیمات، آیکون چرخ‌دنده را ۲ ثانیه نگه دارید یا ۲ بار OK بزنید.",
                            "تایمر ملایم پایان بازی: زمان بازی (۱۰ تا ۳۰ دقیقه) را تنظیم کنید تا کودک با خداحافظی آرام بازی را تمام کند.",
                            "حالت آرام (مناسب کودکان حساس به رنگ): از بالای تنظیمات والدین همیشه در دسترس است."
                        )
                    ),
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                )
                focusTarget = primaryBtn
            }
            else -> {
                primaryBtn.label = "شروع یادو ۲"
                skipBtn.visibility = View.GONE
                slideHost.addView(buildAgePickerSlide(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            }
        }
        focusTarget?.post { focusTarget?.requestFocus() }
    }

    private fun buildInfoSlide(
        heroAsset: String,
        icon: String,
        accent: Int,
        title: String,
        subtitle: String,
        bullets: List<String>
    ): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(24f), ui.px(6f), ui.px(24f), ui.px(6f))
        }

        val hero = ClayHeroIllustrationView(context, ui, palette, heroAsset, icon, accent)
        val hSz = ui.px(164f)
        box.addView(hero, LinearLayout.LayoutParams(hSz, hSz).apply { bottomMargin = ui.px(10f) })

        val titleTv = TextView(context).apply {
            text = title
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(46f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        box.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(6f)
        })

        val subTv = TextView(context).apply {
            text = subtitle
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(27f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        box.addView(subTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(32f), ui.px(22f), ui.px(32f), ui.px(24f))
            background = ClayDraw.drawable(
                ui = ui,
                palette = palette,
                fillColor = palette.surface,
                cornerRadius = ui.pxF(28f),
                lipDepth = ui.pxF(7f),
                accentBorderColor = NeumorphicCardView.withAlpha(accent, if (palette.dark) 120 else 110)
            )
        }
        bullets.forEach { b ->
            val row = TextView(context).apply {
                text = "•  $b"
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(25f))
                setTextColor(palette.textPrimary)
                gravity = Gravity.RIGHT
                setLineSpacing(ui.pxF(4f), 1.05f)
            }
            card.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(8f)
            })
        }
        box.addView(card, LinearLayout.LayoutParams(ui.px(1180f).coerceAtMost(ui.widthPx - ui.px(120f)), LayoutParams.WRAP_CONTENT))
        return box
    }

    private fun buildAgePickerSlide(): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(16f), ui.px(8f), ui.px(16f), ui.px(8f))
        }

        val titleTv = TextView(context).apply {
            text = "رده سنی کودک شما کدام است؟"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(46f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        box.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        val subTv = TextView(context).apply {
            text = "اندازه کارت‌ها، نمایش متن و سختی سوال‌بازی به‌صورت خودکار تنظیم می‌شود (بعداً قابل تغییر است)."
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(25f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        box.addView(subTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(22f)
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        val accents = listOf(YadoTheme.PASTEL_CORAL, YadoTheme.PASTEL_BLUE, YadoTheme.PASTEL_MINT)
        val cards = ArrayList<SelectableOptionCard>()
        AgeProfile.values().forEachIndexed { idx, profile ->
            val c = SelectableOptionCard(
                context = context,
                ui = ui,
                palette = palette,
                title = profile.title,
                subtitle = profile.shortSubtitle,
                accentColor = accents[idx % accents.size],
                chosen = (profile == selectedProfile)
            ) {
                selectedProfile = profile
                cards.forEachIndexed { j, cardView ->
                    cardView.setChosen(AgeProfile.values()[j] == selectedProfile)
                }
            }
            cards.add(c)
            row.addView(c, LinearLayout.LayoutParams(0, ui.px(240f), 1f).apply {
                if (idx < 2) marginEnd = ui.px(18f)
            })
        }
        focusTarget = cards.getOrNull(AgeProfile.values().indexOf(selectedProfile)) ?: primaryBtn
        box.addView(row, LinearLayout.LayoutParams(ui.px(1240f).coerceAtMost(ui.widthPx - ui.px(100f)), LayoutParams.WRAP_CONTENT))
        return box
    }

    fun requestInitialFocus() {
        (focusTarget ?: primaryBtn).post { (focusTarget ?: primaryBtn).requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        setBackgroundColor(p.bg)
        primaryBtn.applyPalette(p)
        skipBtn.applyPalette(p)
        renderSlide()
    }
}

/**
 * Reusable TV-focusable & touch-friendly 3D tactile clay pill button (Lingo bevel + Claymorphism gloss
 * + Disney Squash & Stretch press bounce).
 */
class ActionPillButton(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    initialLabel: String,
    private val pillTint: Int,
    private val onClickAction: () -> Unit
) : FrameLayout(context) {

    private val tv: TextView
    private var hovered = false
    private var pressedFrac = 0f
    private val rect = RectF()

    var label: String = initialLabel
        set(value) {
            field = value
            tv.text = value
        }

    init {
        isFocusable = true
        isClickable = true
        setWillNotDraw(false)
        tv = TextView(context).apply {
            text = initialLabel
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            gravity = Gravity.CENTER
            setPadding(ui.px(22f), ui.px(6f), ui.px(22f), ui.px(12f))
        }
        addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        updateTextColor()
        setOnHoverListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> { hovered = true; invalidate(); true }
                MotionEvent.ACTION_HOVER_EXIT -> { hovered = false; invalidate(); true }
                else -> false
            }
        }
        setOnClickListener {
            animate().cancel()
            scaleX = 1.055f
            scaleY = 0.91f
            animate()
                .scaleX(if (isFocused) 1.045f else 1f)
                .scaleY(if (isFocused) 1.045f else 1f)
                .setDuration(240)
                .setInterpolator(OvershootInterpolator(2.2f))
                .start()
            onClickAction()
        }
    }

    private fun updateTextColor() {
        val isLightTint = pillTint == YadoTheme.PASTEL_BLUE ||
            pillTint == YadoTheme.PASTEL_MINT ||
            pillTint == YadoTheme.PASTEL_YELLOW ||
            pillTint == YadoTheme.PASTEL_CORAL ||
            pillTint == YadoTheme.PASTEL_LAVENDER ||
            pillTint == YadoTheme.PASTEL_PEACH
        tv.setTextColor(if (isLightTint) YadoTheme.BRAND_NAVY else palette.textPrimary)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        animate()
            .scaleX(if (gainFocus) 1.045f else 1f)
            .scaleY(if (gainFocus) 1.045f else 1f)
            .setDuration(140)
            .start()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedFrac = 1f
                tv.translationY = ui.pxF(3.5f)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pressedFrac = 0f
                tv.translationY = 0f
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val pad = ui.pxF(5f)
        rect.set(pad, pad * 0.6f, width - pad, height - pad * 1.15f)
        val rad = minOf(rect.height() * 0.48f, ui.pxF(36f))
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = rect,
            radius = rad,
            fillColor = pillTint,
            palette = palette,
            ui = ui,
            lipDepth = ui.pxF(7f),
            pressedFraction = pressedFrac,
            showSpecularPill = true
        )
        if (isFocused || hovered) {
            ClayDraw.drawClayFocusHalo(canvas, rect, rad, palette.focusRing, 1f, ui)
        }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        updateTextColor()
        invalidate()
    }
}

/**
 * Reusable TV-focusable claymorphism option card (used for Age Profile selection in Onboarding).
 */
class SelectableOptionCard(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    title: String,
    subtitle: String,
    private val accentColor: Int,
    private var chosen: Boolean,
    private val onPick: () -> Unit
) : LinearLayout(context) {

    private val titleTv: TextView
    private val subTv: TextView
    private val checkTv: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        setPadding(ui.px(22f), ui.px(18f), ui.px(22f), ui.px(22f))

        checkTv = TextView(context).apply {
            text = FaIcons.CHECK
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(24f))
            setTextColor(YadoTheme.BRAND_NAVY)
            gravity = Gravity.CENTER
        }
        val ckSz = ui.px(52f)
        addView(checkTv, LayoutParams(ckSz, ckSz).apply {
            bottomMargin = ui.px(10f)
        })

        titleTv = TextView(context).apply {
            text = title
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(34f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        addView(titleTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        subTv = TextView(context).apply {
            text = subtitle
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(22f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        addView(subTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        setOnFocusChangeListener { _, _ -> refreshBg() }
        setOnClickListener {
            animate().cancel()
            scaleX = 1.05f
            scaleY = 0.92f
            animate()
                .scaleX(if (isFocused) 1.04f else 1f)
                .scaleY(if (isFocused) 1.04f else 1f)
                .setDuration(240)
                .setInterpolator(OvershootInterpolator(2.2f))
                .start()
            onPick()
        }
        refreshBg()
    }

    fun setChosen(v: Boolean) {
        chosen = v
        refreshBg()
    }

    private fun refreshBg() {
        checkTv.alpha = if (chosen) 1f else 0.25f
        checkTv.background = ClayDraw.drawable(
            ui = ui,
            palette = palette,
            fillColor = if (chosen) accentColor else palette.surfaceAlt,
            cornerRadius = ui.pxF(26f),
            lipDepth = ui.pxF(4f),
            showSpecularPill = false
        )
        val cardFill = if (chosen) {
            YadoTheme.blendColor(palette.surface, accentColor, if (palette.dark) 0.26f else 0.22f)
        } else {
            palette.surface
        }
        background = ClayDraw.drawable(
            ui = ui,
            palette = palette,
            fillColor = cardFill,
            cornerRadius = ui.pxF(28f),
            lipDepth = ui.pxF(7f),
            accentBorderColor = if (chosen) accentColor else null,
            focusRingColor = if (isFocused) palette.focusRing else null,
            showSpecularPill = true
        )
        animate()
            .scaleX(if (isFocused) 1.04f else 1f)
            .scaleY(if (isFocused) 1.04f else 1f)
            .setDuration(140)
            .start()
    }
}
