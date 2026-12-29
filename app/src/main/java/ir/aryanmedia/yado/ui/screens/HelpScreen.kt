package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ir.aryanmedia.yado.ui.*

/**
 * In-app Help screen summarizing every learning & quiz section, controls (D-pad, Air Mouse, & Touch),
 * slideshow behavior, parental settings access, and open/personal audio credits loaded from assets/asfx/CREDITS.txt.
 */
class HelpView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val scrollRail: ScrollRailView,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val scrollView: ScrollView
    private val cardViews = ArrayList<NeumorphicCardView>()
    private val bodyViews = ArrayList<TextView>()
    private val titleView: TextView
    private val closeBtn: HelpCloseCard
    private var maxScrollY = 0

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(16f), ui.px(28f), ui.px(14f))
        }

        titleView = TextView(context).apply {
            text = "راهنمای اپلیکیشن یادو"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(48f))
            setTextColor(palette.textPrimary)
            gravity = Gravity.CENTER
        }
        root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(12f)
        })

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(12f), ui.px(6f), ui.px(12f), ui.px(24f))
        }

        val sections = listOf(
            "بخش‌های آموزشی" to
                "• حیوانات: شامل ۸ دسته (خانگی، مزرعه، وحشی، جنگل، دریایی، پرندگان، حشرات و دایناسورها) با تصویرهای ۱:۱ و تمام‌صفحه ۱۶:۹. صداهای دایناسورها به‌دلیل نبود صدای واقعی، نمایشی/تخیلی هستند.\n" +
                "• گیاهان: شامل میوه‌ها (۳ سطح) و سبزیجات و صیفی‌جات (۳ سطح).\n" +
                "• غذاها، وسایل نقلیه و لباس‌ها: غذاها در ۳ سطح، وسایل نقلیه در ۳ سطح و لباس‌ها در ۲ سطح.\n" +
                "• شغل‌ها و ورزش‌ها: شغل‌ها در ۴ سطح و ورزش‌ها در ۳ سطح؛ در نمایش تمام‌صفحه و اسلایدشو، تصویر ۱:۱ فرد یا ورزشکار در سمت چپ با همپوشانی زیبا روی تصویر ۱۶:۹ وسایل در سمت راست قرار می‌گیرد.\n" +
                "• شکل‌ها و رنگ‌ها: رنگ‌ها در ۳ سطح و شکل‌ها در ۲ سطح به صورت برداری و باکیفیت رسم می‌شوند.\n" +
                "• اعداد و الفبا: اعداد در ۴ سطح (۰ تا ۹۰) و الفبای فارسی و انگلیسی با کارت‌های برداری واضح و خوانش نام.",
            "نمایش تمام‌صفحه و اسلایدشو" to
                "• با لمس یا کلیک هر کارت، نام آن همراه با افکت ستاره‌ای ملایم خوانده می‌شود و برای حیوانات دارای صدا، صدای حیوان نیز پخش می‌شود.\n" +
                "• در تمام‌صفحه و اسلایدشو با فلش‌ها، ریموت، کشیدن انگشت به چپ/راست یا لمس لبه‌های صفحه می‌توان ورق زد و با لمس وسط صفحه صدا دوباره پخش می‌شود.\n" +
                "• در بخش اسلایدشو گروهی، ترکیب دسته‌های انتخاب‌شده به‌صورت خودکار در حافظه ذخیره می‌شود تا در مراجعه‌های بعدی آماده باشد.\n" +
                "• در تنظیمات والدین می‌توانید اندازه کارت‌ها در لیست و پیش‌نمایش را تغییر دهید و برای هر دسته مشخص کنید در اسلایدشو و کوییز فقط کارت‌های دلخواه نمایش داده شوند.",
            "سوال بازی (کوییز)" to
                "• مدل «صدا به تصویر»: گوینده نام کارت را می‌گوید و کودک تصویر درست را انتخاب می‌کند.\n" +
                "• مدل «متن به تصویر»: نام کارت در پایین صفحه نوشته می‌شود.\n" +
                "• مدل «وسایل کدوم شغله؟» (مخصوص شغل‌ها) و «وسایل کدوم ورزشه؟» (مخصوص ورزش‌ها): تصویر وسایل در پایین نمایش داده می‌شود.\n" +
                "• مدل «صدای کدوم حیوانه؟» (مخصوص حیوانات دارای صدا): صدای حیوان پخش می‌شود تا کودک تصویر درست را حدس بزند.",
            "حالت تلویزیون و موبایل، کنترل و قفل تنظیمات" to
                "• برنامه در اولین اجرا به‌صورت خودکار تلویزیون یا موبایل بودن دستگاه را تشخیص می‌دهد و اندازه کارت‌ها و نوشته‌ها را متناسب تنظیم می‌کند. در بخش تنظیمات می‌توانید هر زمان بین حالت تلویزیون و حالت موبایل جابه‌جا شوید.\n" +
                "• همه‌چیز با ریموت تلویزیون، ایرموس و لمس موبایل و تبلت کار می‌کند.\n" +
                "• برای جلوگیری از خروج ناگهانی کودک، دکمه Back در منوی اصلی با دو بار زدن سریع برنامه را می‌بندد (یا از کارت «خداحافظ» استفاده کنید).\n" +
                "• برای ورود به تنظیمات والدین، آیکون چرخ‌دنده را ۲ ثانیه نگه دارید یا ۲ بار پشت‌سرهم کلید OK / لمس بزنید."
        )

        for ((heading, body) in sections) {
            list.addView(buildCard(heading, body, ltrBody = false), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(14f)
            })
        }

        val creditsText = try {
            context.assets.open("asfx/CREDITS.txt").bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
        } catch (_: Throwable) {
            "فهرست منابع صداها در دسترس نبود."
        }
        val creditsIntro = "تصاویر کارت‌ها و پس‌زمینه‌ها توسط مجموعه یادو و تصاویر اختصاصی تهیه‌شده برای این اپلیکیشن طراحی شده‌اند. فایل‌های صوتی حیوانات برای پخش سریع و آفلاین کوتاه (حداکثر حدود ۳.۲ ثانیه) و هم‌ترازسازی صدا شده‌اند. فهرست کامل سازندگان و مجوزها:"
        list.addView(
            buildCard("منابع صداها و تصاویر", creditsIntro, ltrBody = false, extraLtrText = creditsText),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(12f)
            }
        )

        scrollView.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        closeBtn = HelpCloseCard(context, ui, palette, onBack)
        val footer = FrameLayout(context).apply {
            setPadding(0, ui.px(10f), 0, 0)
            addView(closeBtn, LayoutParams(ui.px(260f), ui.px(64f), Gravity.CENTER))
        }
        root.addView(footer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        scrollView.viewTreeObserver.addOnScrollChangedListener { updateRail() }
        scrollView.post {
            scrollView.scrollTo(0, 0)
            updateRail()
        }
    }

    private fun buildCard(heading: String, body: String, ltrBody: Boolean, extraLtrText: String? = null): FrameLayout {
        val box = FrameLayout(context)
        val card = NeumorphicCardView(context, ui, palette).apply {
            isFocusable = false
            isClickable = false
            cardRadius = ui.pxF(24f)
        }
        cardViews.add(card)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(28f), ui.px(20f), ui.px(28f), ui.px(20f))
        }
        val hTv = TextView(context).apply {
            text = heading
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(36f))
            setTextColor(YadoTheme.PASTEL_BLUE)
        }
        val bTv = TextView(context).apply {
            text = body
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(28f))
            setLineSpacing(ui.pxF(6f), 1.08f)
            setTextColor(palette.textPrimary)
            if (ltrBody) textDirection = TEXT_DIRECTION_LTR
        }
        bodyViews.add(bTv)
        content.addView(hTv)
        content.addView(bTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(8f)
        })
        if (extraLtrText != null) {
            val cTv = TextView(context).apply {
                text = extraLtrText
                typeface = Typeface.MONOSPACE
                textDirection = TEXT_DIRECTION_LTR
                gravity = Gravity.LEFT
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(18f))
                setLineSpacing(ui.pxF(4f), 1.1f)
                setTextColor(palette.textSecondary)
            }
            bodyViews.add(cTv)
            content.addView(cTv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = ui.px(12f)
            })
        }
        box.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        box.addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        return box
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val step = ui.px(240f)
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (scrollView.scrollY < maxScrollY) {
                        scrollView.smoothScrollBy(0, step)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (scrollView.scrollY > 0) {
                        scrollView.smoothScrollBy(0, -step)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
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
        titleView.setTextColor(p.textPrimary)
        cardViews.forEach { it.applyPalette(p) }
        bodyViews.forEachIndexed { idx, tv ->
            tv.setTextColor(if (tv.typeface == Typeface.MONOSPACE) p.textSecondary else p.textPrimary)
            if (idx >= 0) tv.invalidate()
        }
        closeBtn.applyPalette(p)
    }

    private class HelpCloseCard(
        context: Context,
        private val ui: UiScale,
        palette: YadoTheme.Palette,
        onClick: () -> Unit
    ) : NeumorphicCardView(context, ui, palette) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.koodak
            textAlign = android.graphics.Paint.Align.CENTER
        }
        init {
            cardRadius = ui.pxF(22f)
            setOnClickListener {
                playPressBounce()
                onClick()
            }
        }
        override fun drawCardContent(canvas: android.graphics.Canvas, bounds: android.graphics.RectF) {
            paint.color = currentPalette().textPrimary
            paint.textSize = ui.pxF(24f)
            val fm = paint.fontMetrics
            canvas.drawText("بازگشت", bounds.centerX(), bounds.centerY() - (fm.ascent + fm.descent) / 2f, paint)
        }
    }
}
