package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.ui.*

/**
 * Dedicated Commercial Transparency, Child Privacy Policy & Parent Support screen styled in Kids Claymorphism.
 */
class AboutPrivacyView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val scrollRail: ScrollRailView,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private var maxScrollY = 0
    private val closeBtn: ActionPillButton

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(16f), ui.px(28f), ui.px(16f))
        }

        val titleTv = TextView(context).apply {
            text = "درباره یادو ۲، حریم خصوصی کودک و پشتیبانی"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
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
            setPadding(ui.px(12f), ui.px(4f), ui.px(12f), ui.px(28f))
        }

        fun addCard(icon: String, accent: Int, heading: String, body: String) {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ui.px(26f), ui.px(18f), ui.px(26f), ui.px(22f))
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
            val headerRow = LinearLayout(context).apply {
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
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(30f))
                setTextColor(palette.textPrimary)
                gravity = Gravity.RIGHT
            }
            val icSz = ui.px(54f)
            headerRow.addView(ic, LinearLayout.LayoutParams(icSz, icSz).apply {
                marginEnd = ui.px(12f)
            })
            headerRow.addView(h, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            card.addView(headerRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(10f)
            })

            val b = TextView(context).apply {
                text = body
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(24f))
                setTextColor(palette.textSecondary)
                gravity = Gravity.RIGHT
                setLineSpacing(ui.pxF(4f), 1.06f)
            }
            card.addView(b)
            list.addView(card, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(14f)
            })
        }

        addCard(
            FaIcons.LOCK,
            YadoTheme.PASTEL_MINT,
            "تعهد کامل به حریم خصوصی کودک",
            "یادو ۲ هیچ اطلاعاتی از کودک یا والدین جمع‌آوری، ذخیره یا ارسال نمی‌کند. این برنامه کاملاً بدون تبلیغات، بدون ردیاب (Analytics) و ۱۰۰٪ آفلاین است. ارتباط شبکه صرفاً هنگام خرید یا بازیابی نسخه کامل از طریق کافه‌بازار انجام می‌شود."
        )
        addCard(
            FaIcons.STAR,
            YadoTheme.PASTEL_BLUE,
            "بازیابی خودکار خرید روی موبایل و اندروید تی‌وی",
            "خرید نسخه کامل (شناسه ${CommercialPolicy.FULL_UNLOCK_SKU}) به‌صورت دائمی به حساب کافه‌بازار شما متصل است. اگر یادو ۲ را روی گوشی و تلویزیون هوشمند نصب کنید، کافی است با همان حساب کافه‌بازار وارد شوید و دکمه «بازیابی خرید» را بزنید."
        )
        addCard(
            FaIcons.PALETTE,
            YadoTheme.PASTEL_LAVENDER,
            "شفافیت محتوا و حقوق رسانه",
            "شامل ۵۴۱ کارت آموزشی در ۴۰ دسته و ۱٬۹۳۲ فایل تصویر و صوت بهینه‌شده برای پخش آفلاین. تمامی محتوای متنی، رابط کاربری و فایل‌های صوتی اختصاصی برای یادگیری ایمن کودکان فارسی‌زبان آماده شده‌اند."
        )
        addCard(
            FaIcons.QUESTION_CIRCLE,
            YadoTheme.PASTEL_PEACH,
            "ناشر و پشتیبانی والدین",
            "ناشر: ${CommercialPolicy.PUBLISHER_FA} (${CommercialPolicy.PUBLISHER_EN}) — نسخه ${CommercialPolicy.APP_VERSION_DISPLAY}\nایمیل پشتیبانی: ${CommercialPolicy.SUPPORT_EMAIL}\nوب‌سایت: ${CommercialPolicy.SUPPORT_WEBSITE}"
        )

        closeBtn = ActionPillButton(context, ui, palette, "بازگشت", YadoTheme.PASTEL_BLUE) {
            onBack()
        }
        list.addView(closeBtn, LinearLayout.LayoutParams(ui.px(260f), ui.px(76f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = ui.px(10f)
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
        closeBtn.post { closeBtn.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        closeBtn.applyPalette(p)
    }
}
