package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ir.aryanmedia.yado.model.AgeProfile
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.*

/**
 * First-run 3-slide visual onboarding for parents (also replayable from Help/Settings).
 * Slide 1: 100% offline, zero ads, child-safe (phone + Android TV, 4 free starter groups).
 * Slide 2: Parental lock (2s hold / double OK), gentle screen-time timer & calm sensory mode.
 * Slide 3: Quick child age-profile picker applying balanced card & quiz defaults in one tap.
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
            setPadding(ui.px(36f), ui.px(20f), ui.px(36f), ui.px(20f))
        }

        // Top step indicator dots
        val dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        for (i in 0 until 3) {
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette.divider)
                }
            }
            dotViews.add(dot)
            val sz = ui.px(16f)
            dotsRow.addView(dot, LinearLayout.LayoutParams(sz, sz).apply {
                leftMargin = ui.px(8f)
                rightMargin = ui.px(8f)
            })
        }
        root.addView(dotsRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(18f)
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

        actionsRow.addView(primaryBtn, LinearLayout.LayoutParams(ui.px(280f), ui.px(74f)).apply {
            marginEnd = ui.px(18f)
        })
        actionsRow.addView(skipBtn, LinearLayout.LayoutParams(ui.px(210f), ui.px(74f)))

        root.addView(actionsRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(16f)
        })

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        renderSlide()
    }

    private fun renderSlide() {
        slideHost.removeAllViews()
        dotViews.forEachIndexed { idx, v ->
            val gd = v.background as? GradientDrawable
            gd?.setColor(if (idx == currentSlide) YadoTheme.PASTEL_BLUE else palette.divider)
            v.scaleX = if (idx == currentSlide) 1.35f else 1f
            v.scaleY = if (idx == currentSlide) 1.35f else 1f
        }

        when (currentSlide) {
            0 -> {
                primaryBtn.label = "بعدی"
                skipBtn.visibility = View.VISIBLE
                slideHost.addView(
                    buildInfoSlide(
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
        icon: String,
        accent: Int,
        title: String,
        subtitle: String,
        bullets: List<String>
    ): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(24f), ui.px(10f), ui.px(24f), ui.px(10f))
        }

        val badge = TextView(context).apply {
            text = icon
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(58f))
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(NeumorphicCardView.withAlpha(accent, if (palette.dark) 55 else 75))
            }
        }
        val bSz = ui.px(124f)
        box.addView(badge, LinearLayout.LayoutParams(bSz, bSz).apply { bottomMargin = ui.px(14f) })

        val titleTv = TextView(context).apply {
            text = title
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(48f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        box.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        val subTv = TextView(context).apply {
            text = subtitle
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        box.addView(subTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(18f)
        })

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(18f), ui.px(28f), ui.px(18f))
            background = GradientDrawable().apply {
                cornerRadius = ui.pxF(24f)
                setColor(palette.surface)
                setStroke(ui.px(2f), palette.divider)
            }
        }
        bullets.forEach { b ->
            val row = TextView(context).apply {
                text = "•  $b"
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(26f))
                setTextColor(palette.textPrimary)
                gravity = Gravity.RIGHT
                setLineSpacing(ui.pxF(4f), 1.05f)
            }
            card.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(10f)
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
                isSelectedCard = (profile == selectedProfile)
            ) {
                selectedProfile = profile
                cards.forEachIndexed { j, cardView ->
                    cardView.setChosen(AgeProfile.values()[j] == selectedProfile)
                }
            }
            cards.add(c)
            row.addView(c, LinearLayout.LayoutParams(0, ui.px(230f), 1f).apply {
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
 * Reusable TV-focusable & touch-friendly pill button for Onboarding, Paywall, Break, and About screens.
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
    var label: String = initialLabel
        set(value) {
            field = value
            tv.text = value
        }

    init {
        isFocusable = true
        isClickable = true
        tv = TextView(context).apply {
            text = initialLabel
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            gravity = Gravity.CENTER
            setPadding(ui.px(20f), ui.px(8f), ui.px(20f), ui.px(8f))
        }
        addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        updateVisual(false)
        setOnFocusChangeListener { _, hasFocus -> updateVisual(hasFocus) }
        setOnClickListener { onClickAction() }
    }

    private fun updateVisual(focused: Boolean) {
        val isLightTint = pillTint == YadoTheme.PASTEL_BLUE ||
            pillTint == YadoTheme.PASTEL_MINT ||
            pillTint == YadoTheme.PASTEL_YELLOW ||
            pillTint == YadoTheme.PASTEL_CORAL ||
            pillTint == YadoTheme.PASTEL_LAVENDER ||
            pillTint == YadoTheme.PASTEL_PEACH
        tv.setTextColor(if (isLightTint) Color.parseColor("#2B3A55") else palette.textPrimary)
        background = GradientDrawable().apply {
            cornerRadius = ui.pxF(36f)
            setColor(pillTint)
            setStroke(
                if (focused) ui.px(5f) else ui.px(2f),
                if (focused) palette.focusRing else palette.divider
            )
        }
        scaleX = if (focused) 1.04f else 1f
        scaleY = if (focused) 1.04f else 1f
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        updateVisual(isFocused)
    }
}

/**
 * Reusable TV-focusable option card (used for Age Profile selection in Onboarding).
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
        setPadding(ui.px(20f), ui.px(18f), ui.px(20f), ui.px(18f))

        checkTv = TextView(context).apply {
            text = FaIcons.CHECK
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(accentColor)
            gravity = Gravity.CENTER
        }
        addView(checkTv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(6f)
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
        setOnClickListener { onPick() }
        refreshBg()
    }

    fun setChosen(v: Boolean) {
        chosen = v
        refreshBg()
    }

    private fun refreshBg() {
        checkTv.alpha = if (chosen) 1f else 0.18f
        background = GradientDrawable().apply {
            cornerRadius = ui.pxF(26f)
            setColor(
                if (chosen) NeumorphicCardView.withAlpha(accentColor, if (palette.dark) 62 else 55)
                else palette.surface
            )
            setStroke(
                if (isFocused) ui.px(5f) else if (chosen) ui.px(3f) else ui.px(2f),
                if (isFocused) palette.focusRing else if (chosen) accentColor else palette.divider
            )
        }
        scaleX = if (isFocused) 1.03f else 1f
        scaleY = if (isFocused) 1.03f else 1f
    }
}
