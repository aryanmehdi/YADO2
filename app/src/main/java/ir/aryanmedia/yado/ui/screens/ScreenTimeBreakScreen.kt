package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ir.aryanmedia.yado.ui.*

/**
 * Calm, non-punitive Screen-Time Break screen shown when the parental session timer finishes.
 * Extension is intentionally omitted: the child exits cleanly and the next fresh launch starts a new session.
 */
class ScreenTimeBreakView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val onGoodbyeExit: () -> Unit
) : FrameLayout(context) {

    private val host: FrameLayout
    private var initialFocusView: View? = null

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
            text = "یادو الان می‌خواد کمی استراحت کنه تا دوباره با هم بازی کنیم."
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
        }
        root.addView(subTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(28f)
        })

        val exitBtn = ActionPillButton(context, ui, palette, "خداحافظ یادو ۲ (خروج)", YadoTheme.PASTEL_MINT) {
            onGoodbyeExit()
        }
        root.addView(exitBtn, LinearLayout.LayoutParams(ui.px(380f), ui.px(80f)))

        host.addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        initialFocusView = exitBtn
        exitBtn.post { exitBtn.requestFocus() }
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
