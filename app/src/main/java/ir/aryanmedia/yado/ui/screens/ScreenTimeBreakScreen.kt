package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import ir.aryanmedia.yado.model.ParentGateMath
import ir.aryanmedia.yado.ui.*

/**
 * Calm, non-punitive Screen-Time Break screen shown when the parental session timer finishes.
 * Extending play time by 10 minutes is strictly protected by the adult Parent Gate + 15s cooldown.
 */
class ScreenTimeBreakView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val onGoodbyeExit: () -> Unit,
    private val onExtendTenMinutes: () -> Unit
) : FrameLayout(context) {

    private val host: FrameLayout
    private var initialFocusView: View? = null
    private var gateLockedUntilMs: Long = 0L

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(palette.bg)
        host = FrameLayout(context)
        addView(host, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        showBreakContent()
    }

    private fun showBreakContent() {
        host.removeAllViews()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(40f), ui.px(24f), ui.px(40f), ui.px(24f))
        }

        val iconTv = TextView(context).apply {
            text = FaIcons.MOON
            typeface = Fonts.fa
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(64f))
            setTextColor(YadoTheme.PASTEL_LAVENDER)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(NeumorphicCardView.withAlpha(YadoTheme.PASTEL_LAVENDER, if (palette.dark) 55 else 75))
            }
        }
        val sz = ui.px(140f)
        root.addView(iconTv, LinearLayout.LayoutParams(sz, sz).apply { bottomMargin = ui.px(18f) })

        val titleTv = TextView(context).apply {
            text = "وقت استراحته! آفرین، امروز خیلی خوب یاد گرفتی"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        val subTv = TextView(context).apply {
            text = "یادو الان می‌خواد کمی استراحت کنه تا فردا دوباره با هم بازی کنیم."
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(subTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(28f)
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }

        val exitBtn = ActionPillButton(context, ui, palette, "خداحافظ یادو ۲ (خروج)", YadoTheme.PASTEL_MINT) {
            onGoodbyeExit()
        }
        val extendBtn = ActionPillButton(context, ui, palette, "تمدید ۱۰ دقیقه‌ای (والدین)", palette.surfaceAlt) {
            showExtendParentGate()
        }
        row.addView(exitBtn, LinearLayout.LayoutParams(ui.px(360f), ui.px(78f)).apply { marginEnd = ui.px(18f) })
        row.addView(extendBtn, LinearLayout.LayoutParams(ui.px(340f), ui.px(78f)))

        root.addView(row, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        host.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = exitBtn
        exitBtn.post { exitBtn.requestFocus() }
    }

    private fun showExtendParentGate() {
        host.removeAllViews()
        val challenge = ParentGateMath.generate()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.px(36f), ui.px(24f), ui.px(36f), ui.px(24f))
        }

        val header = TextView(context).apply {
            text = "تایید والدین برای تمدید ۱۰ دقیقه‌ای"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(38f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(header, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        val prompt = TextView(context).apply {
            text = "حاصل زیر را انتخاب کنید:   ${QuizPlayView.toPersianDigits(challenge.left)} ${challenge.operatorSymbol} ${QuizPlayView.toPersianDigits(challenge.right)} = ؟"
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
                        "لطفاً ${QuizPlayView.toPersianDigits(sec)} ثانیه صبر کنید.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@ActionPillButton
                }
                if (value == challenge.answer) {
                    onExtendTenMinutes()
                } else {
                    gateLockedUntilMs = now + ParentGateMath.WRONG_ATTEMPT_LOCKOUT_MS
                    Toast.makeText(context, "پاسخ درست نیست. ۱۵ ثانیه قفل شد.", Toast.LENGTH_SHORT).show()
                    showExtendParentGate()
                }
            }
            if (firstBtn == null) firstBtn = btn
            btnRow.addView(btn, LinearLayout.LayoutParams(ui.px(150f), ui.px(76f)).apply {
                if (i < challenge.choices.lastIndex) marginEnd = ui.px(14f)
            })
        }
        root.addView(btnRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(22f)
        })

        val cancelBtn = ActionPillButton(context, ui, palette, "بازگشت", palette.surfaceAlt) {
            showBreakContent()
        }
        root.addView(cancelBtn, LinearLayout.LayoutParams(ui.px(240f), ui.px(66f)))

        host.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = firstBtn ?: cancelBtn
        initialFocusView?.post { initialFocusView?.requestFocus() }
    }

    fun requestInitialFocus() {
        initialFocusView?.post { initialFocusView?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        setBackgroundColor(p.bg)
        showBreakContent()
    }
}
