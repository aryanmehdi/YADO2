package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.model.BazaarBillingManager
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.ui.*
import java.util.Random

/**
 * Parent-Gated Freemium Paywall screen for YADO 2.
 * Step 1: Lightweight Persian parent math gate so kids never accidentally reach purchase controls.
 * Step 2: Transparent Free vs Full Lifetime Unlock breakdown, Cafe Bazaar checkout,
 *         Phone + Android TV automatic purchase restoration, and a clearly marked Preview Unlock toggle for testing.
 */
class PaywallView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val billing: BazaarBillingManager,
    private val blockedGroupTitle: String?,
    private val bypassParentGate: Boolean,
    private val onUnlocked: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val host: FrameLayout
    private var initialFocusView: View? = null

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(palette.bg)
        host = FrameLayout(context)
        addView(host, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (bypassParentGate || billing.isFullUnlocked) {
            showOfferContent()
        } else {
            showParentGate()
        }
    }

    private fun showParentGate() {
        host.removeAllViews()
        val rng = Random()
        val a = 2 + rng.nextInt(5)
        val b = 2 + rng.nextInt(4)
        val answer = a + b
        val choices = linkedSetOf(answer)
        while (choices.size < 3) {
            val cand = (answer - 2 + rng.nextInt(5)).coerceAtLeast(1)
            choices.add(cand)
        }
        val shuffled = choices.toList().shuffled(rng)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(36f), ui.px(24f), ui.px(36f), ui.px(24f))
        }

        val lockIcon = TextView(context).apply {
            text = FaIcons.LOCK
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(52f))
            setTextColor(YadoTheme.PASTEL_YELLOW)
            gravity = Gravity.CENTER
        }
        root.addView(lockIcon, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        val header = TextView(context).apply {
            text = if (!blockedGroupTitle.isNullOrBlank()) {
                "دسته «$blockedGroupTitle» در نسخه کامل باز است"
            } else {
                "بخش مخصوص والدین — باز کردن نسخه کامل"
            }
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(40f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(header, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(10f)
        })

        val prompt = TextView(context).apply {
            text = "برای ورود والدین، حاصل جمع زیر را انتخاب کنید:   ${QuizPlayView.toPersianDigits(a)} + ${QuizPlayView.toPersianDigits(b)} = ؟"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(30f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(prompt, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(24f)
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        var firstBtn: View? = null
        shuffled.forEachIndexed { i, value ->
            val btn = ActionPillButton(
                context, ui, palette,
                QuizPlayView.toPersianDigits(value),
                YadoTheme.PASTEL_BLUE
            ) {
                if (value == answer) {
                    showOfferContent()
                } else {
                    Toast.makeText(context, "پاسخ درست نیست، دوباره امتحان کنید.", Toast.LENGTH_SHORT).show()
                    showParentGate()
                }
            }
            if (firstBtn == null) firstBtn = btn
            btnRow.addView(btn, LinearLayout.LayoutParams(ui.px(170f), ui.px(78f)).apply {
                if (i < shuffled.lastIndex) marginEnd = ui.px(18f)
            })
        }
        root.addView(btnRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(22f)
        })

        val backBtn = ActionPillButton(context, ui, palette, "بازگشت به دسته‌های رایگان", palette.surfaceAlt) {
            onBack()
        }
        root.addView(backBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(68f)))

        host.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = firstBtn ?: backBtn
        initialFocusView?.post { initialFocusView?.requestFocus() }
    }

    private fun showOfferContent() {
        host.removeAllViews()
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.px(32f), ui.px(18f), ui.px(32f), ui.px(28f))
        }

        val titleTv = TextView(context).apply {
            text = "نسخه کامل یادو ۲ — یک‌بار خرید، برای همیشه"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        val statusTv = TextView(context).apply {
            text = "وضعیت فعلی: ${billing.statusLabelFa()}"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(25f))
            setTextColor(YadoTheme.PASTEL_BLUE)
            gravity = Gravity.CENTER
        }
        root.addView(statusTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(16f)
        })

        // Two-column comparison card (Free vs Full)
        val cardsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        cardsRow.addView(
            buildTierBox(
                title = "نسخه رایگان (همیشه باز)",
                accent = YadoTheme.PASTEL_MINT,
                items = listOf(
                    "۴ دسته محبوب (حیوانات خانگی، میوه‌ها، رنگ‌ها، اعداد ۰ تا ۹)",
                    "۴۶ کارت آموزشی با صدای گوینده و سوال‌بازی",
                    "۱۰۰٪ آفلاین و بدون تبلیغات"
                )
            ),
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = ui.px(16f) }
        )

        cardsRow.addView(
            buildTierBox(
                title = "نسخه کامل دائمی (کافه‌بازار)",
                accent = YadoTheme.PASTEL_YELLOW,
                items = listOf(
                    "باز شدن هر ۴۰ دسته (۵۴۱ کارت + ۱٬۹۳۲ فایل رسانه)",
                    "هر ۵ مدل سوال‌بازی + اسلایدشو چنددسته",
                    "بازیابی خودکار روی موبایل و اندروید تی‌وی با یک حساب کافه‌بازار"
                )
            ),
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )

        val maxW = ui.px(1240f).coerceAtMost(ui.widthPx - ui.px(100f))
        root.addView(cardsRow, LinearLayout.LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(18f)
        })

        val trustNote = TextView(context).apply {
            text = "پرداخت امن از طریق کافه‌بازار (${CommercialPolicy.FULL_UNLOCK_SKU}) — بدون اشتراک ماهانه و بدون تمدید خودکار."
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(22f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(trustNote, LinearLayout.LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(18f)
        })

        // Action buttons
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        val buyBtn = ActionPillButton(context, ui, palette, "خرید دائمی از کافه‌بازار", YadoTheme.PASTEL_YELLOW) {
            val res = billing.startLifetimePurchase()
            Toast.makeText(context, res.messageFa, Toast.LENGTH_LONG).show()
            if (billing.isFullUnlocked) onUnlocked()
        }
        val restoreBtn = ActionPillButton(context, ui, palette, "بازیابی خرید (موبایل و TV)", YadoTheme.PASTEL_BLUE) {
            val res = billing.restorePurchases()
            Toast.makeText(context, res.messageFa, Toast.LENGTH_LONG).show()
            if (billing.isFullUnlocked) onUnlocked()
        }
        row1.addView(buyBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(74f)).apply { marginEnd = ui.px(16f) })
        row1.addView(restoreBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(74f)))
        root.addView(row1, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        val previewLabel = if (billing.isFullUnlocked) {
            "بازگشت به حالت رایگان (قفل کردن برای تست)"
        } else {
            "فعال‌سازی پیش‌نمایش نسخه کامل (برای تست یادو ۲)"
        }
        val previewBtn = ActionPillButton(context, ui, palette, previewLabel, YadoTheme.PASTEL_MINT) {
            val next = !billing.isFullUnlocked
            billing.setPreviewUnlocked(next)
            val msg = if (next) "نسخه کامل در حالت پیش‌نمایش باز شد (همه ۴۰ دسته در دسترس است)." else "حالت نسخه رایگان فعال شد (۴ دسته باز، ۳۶ دسته قفل)."
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onUnlocked()
        }
        val closeBtn = ActionPillButton(context, ui, palette, "بازگشت", palette.surfaceAlt) {
            onBack()
        }
        row2.addView(previewBtn, LinearLayout.LayoutParams(ui.px(510f), ui.px(68f)).apply { marginEnd = ui.px(16f) })
        row2.addView(closeBtn, LinearLayout.LayoutParams(ui.px(210f), ui.px(68f)))
        root.addView(row2, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        scroll.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        host.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = previewBtn
        previewBtn.post { previewBtn.requestFocus() }
    }

    private fun buildTierBox(title: String, accent: Int, items: List<String>): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(22f), ui.px(16f), ui.px(22f), ui.px(16f))
            background = GradientDrawable().apply {
                cornerRadius = ui.pxF(22f)
                setColor(palette.surface)
                setStroke(ui.px(3f), accent)
            }
        }
        val h = TextView(context).apply {
            text = title
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(29f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.RIGHT
        }
        box.addView(h, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(10f)
        })
        items.forEach { line ->
            val tv = TextView(context).apply {
                text = "✓  $line"
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(23f))
                setTextColor(palette.textSecondary)
                gravity = Gravity.RIGHT
            }
            box.addView(tv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(8f)
            })
        }
        return box
    }

    fun requestInitialFocus() {
        initialFocusView?.post { initialFocusView?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        setBackgroundColor(p.bg)
        if (bypassParentGate || billing.isFullUnlocked) showOfferContent() else showParentGate()
    }
}
