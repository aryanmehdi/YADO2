package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.BuildConfig
import ir.aryanmedia.yado.model.BazaarBillingManager
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.model.ParentGateMath
import ir.aryanmedia.yado.ui.*

/**
 * Parent-Gated Freemium Paywall screen for YADO 2 (v3.2.0).
 * Styled in puffy Kids Claymorphism with bespoke 3D clay illustrations for Parent Gate & Treasure Chest.
 * - Adult-level math gate (multiplication / 2-digit addition, 4 choices) + 15s cooldown on wrong answer.
 * - Real Cafe Bazaar AIDL v3 purchase & cross-device restore (Phone + Android TV).
 * - Preview unlock button is strictly stripped from Release builds (BuildConfig.DEBUG only).
 */
class PaywallView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val billing: BazaarBillingManager,
    private val blockedGroupTitle: String?,
    private val bypassParentGate: Boolean,
    private val onStartPurchase: () -> Unit,
    private val onUnlocked: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val host: FrameLayout
    private var initialFocusView: View? = null
    private var gateLockedUntilMs: Long = 0L
    private var statusTvRef: TextView? = null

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
        val challenge = ParentGateMath.generate()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(36f), ui.px(20f), ui.px(36f), ui.px(20f))
        }

        val heroLock = ClayHeroIllustrationView(
            context = context,
            ui = ui,
            palette = palette,
            assetPath = "ui/clay_parents.webp",
            fallbackIcon = FaIcons.LOCK,
            accentTint = YadoTheme.PASTEL_YELLOW
        )
        val hSz = ui.px(164f)
        root.addView(heroLock, LinearLayout.LayoutParams(hSz, hSz).apply {
            bottomMargin = ui.px(12f)
        })

        val header = TextView(context).apply {
            text = if (!blockedGroupTitle.isNullOrBlank()) {
                "دسته «$blockedGroupTitle» در نسخه کامل باز است"
            } else {
                "بخش مخصوص والدین — باز کردن نسخه کامل"
            }
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(38f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(header, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(10f)
        })

        val prompt = TextView(context).apply {
            text = "برای ورود والدین، حاصل زیر را انتخاب کنید:   ${QuizPlayView.toPersianDigits(challenge.left)} ${challenge.operatorSymbol} ${QuizPlayView.toPersianDigits(challenge.right)} = ؟"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(30f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(prompt, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(22f)
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        var firstBtn: View? = null
        challenge.choices.forEachIndexed { i, value ->
            val btn = ActionPillButton(
                context, ui, palette,
                QuizPlayView.toPersianDigits(value),
                YadoTheme.PASTEL_BLUE
            ) {
                val now = System.currentTimeMillis()
                if (ParentGateMath.isLockedOut(gateLockedUntilMs, now)) {
                    val sec = ParentGateMath.remainingLockoutSeconds(gateLockedUntilMs, now)
                    Toast.makeText(
                        context,
                        "لطفاً ${QuizPlayView.toPersianDigits(sec)} ثانیه صبر کنید و دوباره امتحان کنید.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@ActionPillButton
                }
                if (value == challenge.answer) {
                    showOfferContent()
                } else {
                    gateLockedUntilMs = now + ParentGateMath.WRONG_ATTEMPT_LOCKOUT_MS
                    Toast.makeText(
                        context,
                        "پاسخ درست نیست. برای امنیت کودک ۱۵ ثانیه قفل شد.",
                        Toast.LENGTH_SHORT
                    ).show()
                    showParentGate()
                }
            }
            if (firstBtn == null) firstBtn = btn
            btnRow.addView(btn, LinearLayout.LayoutParams(ui.px(154f), ui.px(80f)).apply {
                if (i < challenge.choices.lastIndex) marginEnd = ui.px(14f)
            })
        }
        root.addView(btnRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(20f)
        })

        val backBtn = ActionPillButton(context, ui, palette, "بازگشت به دسته‌های رایگان", palette.surfaceAlt) {
            onBack()
        }
        root.addView(backBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(72f)))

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
            setPadding(ui.px(32f), ui.px(14f), ui.px(32f), ui.px(28f))
        }

        val heroTreasure = ClayHeroIllustrationView(
            context = context,
            ui = ui,
            palette = palette,
            assetPath = "ui/clay_treasure.webp",
            fallbackIcon = FaIcons.STAR,
            accentTint = YadoTheme.PASTEL_YELLOW
        )
        val tSz = ui.px(144f)
        root.addView(heroTreasure, LinearLayout.LayoutParams(tSz, tSz).apply {
            bottomMargin = ui.px(8f)
        })

        val titleTv = TextView(context).apply {
            text = "نسخه کامل یادو ۲ — یک‌بار خرید، برای همیشه"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(40f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(6f)
        })

        val statusTv = TextView(context).apply {
            text = "وضعیت فعلی: ${billing.statusLabelFa()}"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(24f))
            setTextColor(YadoTheme.PASTEL_BLUE)
            gravity = Gravity.CENTER
        }
        statusTvRef = statusTv
        root.addView(statusTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        // Two-column clay comparison cards (Free vs Full)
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
                    "۱۰۰٪ آفلاین، بدون اینترنت و بدون تبلیغات"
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
            bottomMargin = ui.px(14f)
        })

        val trustNote = TextView(context).apply {
            text = "پرداخت امن درون‌برنامه‌ای کافه‌بازار (${CommercialPolicy.FULL_UNLOCK_SKU}) — بدون اشتراک ماهانه. روی تلویزیون بدون کافه‌بازار می‌توانید با همین حساب روی گوشی بخرید و بعد بازیابی کنید. پشتیبانی: ${CommercialPolicy.SUPPORT_EMAIL}"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(20f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(trustNote, LinearLayout.LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(16f)
        })

        // Primary commercial action buttons
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        val buyBtn = ActionPillButton(context, ui, palette, "خرید دائمی از کافه‌بازار", YadoTheme.PASTEL_YELLOW) {
            onStartPurchase()
        }
        val restoreBtn = ActionPillButton(context, ui, palette, "بازیابی خرید (موبایل و TV)", YadoTheme.PASTEL_BLUE) {
            statusTv.text = "در حال استعلام خرید قبلی از کافه‌بازار..."
            billing.restorePurchases { res ->
                statusTv.text = "وضعیت فعلی: ${billing.statusLabelFa()}"
                Toast.makeText(context, res.messageFa, Toast.LENGTH_LONG).show()
                if (res.success && billing.isFullUnlocked) {
                    onUnlocked()
                }
            }
        }
        row1.addView(buyBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(78f)).apply { marginEnd = ui.px(16f) })
        row1.addView(restoreBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(78f)))
        root.addView(row1, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(14f)
        })

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        // STRICTLY DEBUG-ONLY: never exists in Release APK
        if (BuildConfig.DEBUG) {
            val previewLabel = if (billing.isFullUnlocked) {
                "[DEBUG] بازگشت به حالت رایگان"
            } else {
                "[DEBUG] پیش‌نمایش نسخه کامل"
            }
            val previewBtn = ActionPillButton(context, ui, palette, previewLabel, YadoTheme.PASTEL_MINT) {
                val next = !billing.isFullUnlocked
                billing.setPreviewUnlocked(next)
                val msg = if (next) "حالت پیش‌نمایش Debug فعال شد." else "حالت رایگان فعال شد."
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onUnlocked()
            }
            row2.addView(previewBtn, LinearLayout.LayoutParams(ui.px(420f), ui.px(70f)).apply { marginEnd = ui.px(16f) })
        }

        val closeBtn = ActionPillButton(context, ui, palette, "بازگشت", palette.surfaceAlt) {
            onBack()
        }
        row2.addView(closeBtn, LinearLayout.LayoutParams(ui.px(240f), ui.px(70f)))
        root.addView(row2, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        scroll.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        host.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = buyBtn
        buyBtn.post { buyBtn.requestFocus() }
    }

    fun refreshStatus() {
        statusTvRef?.text = "وضعیت فعلی: ${billing.statusLabelFa()}"
    }

    private fun buildTierBox(title: String, accent: Int, items: List<String>): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(26f), ui.px(20f), ui.px(26f), ui.px(24f))
            background = ClayDraw.drawable(
                ui = ui,
                palette = palette,
                fillColor = palette.surface,
                cornerRadius = ui.pxF(28f),
                lipDepth = ui.pxF(7f),
                accentBorderColor = accent,
                showSpecularPill = true
            )
        }
        val h = TextView(context).apply {
            text = title
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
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
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(22f))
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
