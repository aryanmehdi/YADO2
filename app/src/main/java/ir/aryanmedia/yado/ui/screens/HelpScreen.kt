package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ir.aryanmedia.yado.ui.*

/**
 * Visual claymorphism card-based Help & Parent Quick-Guide screen.
 * Provides one-tap replay of the 3-slide Onboarding and direct access to Privacy & Support.
 */
class HelpView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val scrollRail: ScrollRailView,
    private val onReplayOnboarding: () -> Unit,
    private val onOpenAboutPrivacy: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private var maxScrollY = 0
    private val onboardingBtn: ActionPillButton
    private val privacyBtn: ActionPillButton
    private val closeBtn: ActionPillButton

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(16f), ui.px(28f), ui.px(16f))
        }

        val titleTv = TextView(context).apply {
            text = "راهنمای سریع یادو ۲"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(46f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(10f), ui.px(4f), ui.px(10f), ui.px(28f))
        }

        fun addPairRow(
            icon1: String, accent1: Int, title1: String, desc1: String,
            icon2: String, accent2: Int, title2: String, desc2: String
        ) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = LAYOUT_DIRECTION_RTL
            }
            row.addView(buildCard(icon1, accent1, title1, desc1), LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = ui.px(14f)
            })
            row.addView(buildCard(icon2, accent2, title2, desc2), LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            list.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(14f)
            })
        }

        addPairRow(
            FaIcons.LOCK, YadoTheme.PASTEL_LAVENDER,
            "قفل ۲ ثانیه‌ای والدین",
            "برای ورود به تنظیمات والدین، آیکون چرخ‌دنده نوار کناری را ۲ ثانیه نگه دارید یا ۲ بار پشت‌سرهم OK / لمس بزنید.",
            FaIcons.SLIDERS, YadoTheme.PASTEL_BLUE,
            "پروفایل سنی و تایمر ملایم",
            "در تنظیمات والدین می‌توانید رده سنی کودک (زیر ۳، ۳ تا ۵، ۵ تا ۷ سال) و تایمر ۱۰ تا ۳۰ دقیقه‌ای پایان بازی را فعال کنید."
        )

        addPairRow(
            FaIcons.PALETTE, YadoTheme.PASTEL_MINT,
            "حالت آرام (حساس به رنگ)",
            "اگر کودک به تنوع رنگ حساس است، از بالای تنظیمات والدین گزینه «حالت آرام شکل‌ها» را روشن کنید تا شکل‌ها تک‌رنگ شوند.",
            FaIcons.STAR, YadoTheme.PASTEL_YELLOW,
            "نسخه رایگان و خرید دائمی",
            "۴ دسته محبوب (۴۶ کارت) برای همیشه رایگان است. خرید دائمی کافه‌بازار روی موبایل و اندروید تی‌وی با یک حساب بازیابی می‌شود."
        )

        addPairRow(
            FaIcons.PLAY, YadoTheme.PASTEL_CORAL,
            "اسلایدشو و سوال‌بازی",
            "از دکمه پخش نوار کناری می‌توانید چند دسته را برای اسلایدشو خودکار ترکیب کنید یا ۵ مدل سوال‌بازی را امتحان کنید.",
            FaIcons.VOLUME_UP, YadoTheme.PASTEL_PEACH,
            "ریموت تلویزیون و لمس موبایل",
            "تمام دکمه‌ها با جهت‌های ریموت TV و لمس موبایل کار می‌کنند. در تمام‌صفحه با چپ/راست یا کشیدن انگشت بین کارت‌ها بروید."
        )

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        onboardingBtn = ActionPillButton(context, ui, palette, "مشاهده مجدد راهنمای شروع (۳ اسلاید)", YadoTheme.PASTEL_BLUE) {
            onReplayOnboarding()
        }
        privacyBtn = ActionPillButton(context, ui, palette, "درباره ما، حریم خصوصی و پشتیبانی", YadoTheme.PASTEL_MINT) {
            onOpenAboutPrivacy()
        }
        closeBtn = ActionPillButton(context, ui, palette, "بازگشت", palette.surfaceAlt) {
            onBack()
        }

        btnRow.addView(onboardingBtn, LinearLayout.LayoutParams(ui.px(420f), ui.px(76f)).apply { marginEnd = ui.px(14f) })
        btnRow.addView(privacyBtn, LinearLayout.LayoutParams(ui.px(400f), ui.px(76f)).apply { marginEnd = ui.px(14f) })
        btnRow.addView(closeBtn, LinearLayout.LayoutParams(ui.px(180f), ui.px(76f)))

        list.addView(btnRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(8f)
        })

        scrollView.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        scrollView.viewTreeObserver.addOnScrollChangedListener { updateRail() }
        scrollView.post { updateRail() }
    }

    private fun buildCard(icon: String, accent: Int, heading: String, desc: String): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(24f), ui.px(18f), ui.px(24f), ui.px(22f))
            background = ClayDraw.drawable(
                ui = ui,
                palette = palette,
                fillColor = palette.surface,
                cornerRadius = ui.pxF(26f),
                lipDepth = ui.pxF(6.5f),
                accentBorderColor = NeumorphicCardView.withAlpha(accent, if (palette.dark) 120 else 100),
                showSpecularPill = true
            )
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        val ic = TextView(context).apply {
            text = icon
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(24f))
            setTextColor(if (palette.dark) accent else YadoTheme.BRAND_NAVY)
            gravity = Gravity.CENTER
            background = ClayDraw.drawable(
                ui = ui,
                palette = palette,
                fillColor = YadoTheme.blendColor(palette.surface, accent, if (palette.dark) 0.34f else 0.55f),
                cornerRadius = ui.pxF(18f),
                lipDepth = ui.pxF(3.5f),
                showSpecularPill = false
            )
        }
        val h = TextView(context).apply {
            text = heading
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.RIGHT
        }
        val icSz = ui.px(54f)
        top.addView(ic, LinearLayout.LayoutParams(icSz, icSz).apply {
            marginEnd = ui.px(12f)
        })
        top.addView(h, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        card.addView(top, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(10f)
        })

        val d = TextView(context).apply {
            text = desc
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(23f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.RIGHT
            setLineSpacing(ui.pxF(3f), 1.05f)
        }
        card.addView(d)
        return card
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
        onboardingBtn.post { onboardingBtn.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        onboardingBtn.applyPalette(p)
        privacyBtn.applyPalette(p)
        closeBtn.applyPalette(p)
    }
}
