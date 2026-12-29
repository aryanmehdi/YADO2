package ir.aryanmedia.yado.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.DisplayMetrics
import kotlin.math.min
import kotlin.math.roundToInt

object Fonts {
    lateinit var koodak: Typeface
        private set
    lateinit var fa: Typeface
        private set

    fun init(context: Context) {
        koodak = Typeface.createFromAsset(context.assets, "fonts/koodak_bold.ttf")
        fa = Typeface.createFromAsset(context.assets, "fonts/fa_solid_900.ttf")
    }
}

object FaIcons {
    const val HOME = "\uf015"
    const val COG = "\uf013"
    const val QUESTION_CIRCLE = "\uf059"
    const val VOLUME_UP = "\uf028"
    const val VOLUME_MUTE = "\uf6a9"
    const val MOON = "\uf186"
    const val SUN = "\uf185"
    const val PLAY = "\uf04b"
    const val PAUSE = "\uf04c"
    const val CHEVRON_LEFT = "\uf053"
    const val CHEVRON_RIGHT = "\uf054"
    const val ANGLE_DOUBLE_LEFT = "\uf100"
    const val ANGLE_DOUBLE_RIGHT = "\uf101"
    const val LOCK = "\uf023"
    const val UNLOCK = "\uf09c"
    const val CHECK = "\uf00c"
    const val TIMES = "\uf00d"
    const val RANDOM = "\uf074"
    const val SORT_NUMERIC = "\uf162"
    const val FONT = "\uf031"
    const val PALETTE = "\uf53f"
    const val SHAPES = "\uf61f"
    const val BRIEFCASE = "\uf0b1"
    const val PAW = "\uf1b0"
    const val SEEDLING = "\uf4d8"
    const val APPLE = "\uf5d1"
    const val CARROT = "\uf787"
    const val STAR = "\uf005"
    const val TROPHY = "\uf091"
    const val SLIDERS = "\uf1de"
    const val ARROW_LEFT = "\uf060"
    const val ARROW_RIGHT = "\uf061"
    const val EYE = "\uf06e"
}

data class NamedColor(val name: String, val color: Int)

object YadoTheme {
    // Kids Claymorphism Brand Palette (playful puffy polymer-clay pastels + high-contrast navy text)
    val BRAND_CANVAS = Color.parseColor("#F4F0FA")
    val BRAND_NAVY = Color.parseColor("#23314D")
    val PASTEL_BLUE = Color.parseColor("#7EC4FF")
    val PASTEL_CORAL = Color.parseColor("#FF989C")
    val PASTEL_YELLOW = Color.parseColor("#FFDC6E")
    val PASTEL_MINT = Color.parseColor("#76DFAC")
    val PASTEL_LAVENDER = Color.parseColor("#C4B0FA")
    val PASTEL_PEACH = Color.parseColor("#FFB990")

    val SHAPE_PASTELS = intArrayOf(
        Color.parseColor("#65B2F5"),
        Color.parseColor("#F77E85"),
        Color.parseColor("#F7C844"),
        Color.parseColor("#57CF97"),
        Color.parseColor("#A688F2"),
        Color.parseColor("#FA9562"),
        Color.parseColor("#4BC6D9"),
        Color.parseColor("#F07BB5")
    )

    // 16 presets (brand default + 15 colors) for fullscreen title text
    val TEXT_COLOR_PRESETS = listOf(
        NamedColor("سرمه‌ای یادو (پیش‌فرض)", Color.parseColor("#23314D")),
        NamedColor("سفید", Color.parseColor("#FFFFFF")),
        NamedColor("مشکی", Color.parseColor("#181A20")),
        NamedColor("زرد آفتابی", Color.parseColor("#FFDC6E")),
        NamedColor("زرد طلایی", Color.parseColor("#FFD54F")),
        NamedColor("آبی آسمانی", Color.parseColor("#7EC4FF")),
        NamedColor("آبی تیره", Color.parseColor("#1565C0")),
        NamedColor("مرجانی پاستیلی", Color.parseColor("#FF989C")),
        NamedColor("قرمز روشن", Color.parseColor("#E53935")),
        NamedColor("سبز نعنایی", Color.parseColor("#76DFAC")),
        NamedColor("سبز جنگلی", Color.parseColor("#2E7D32")),
        NamedColor("نارنجی", Color.parseColor("#FB8C00")),
        NamedColor("بنفش یاسی", Color.parseColor("#9575CD")),
        NamedColor("صورتی", Color.parseColor("#F06292")),
        NamedColor("فیروزه‌ای", Color.parseColor("#26C6DA")),
        NamedColor("طوسی تیره", Color.parseColor("#455A64"))
    )

    // 16 presets (brand default + 15 colors) for fullscreen title pill background
    val BG_COLOR_PRESETS = listOf(
        NamedColor("یاسی روشن یادو (پیش‌فرض)", Color.parseColor("#F2F7F4FC")),
        NamedColor("سفید شفاف", Color.parseColor("#F2FFFFFF")),
        NamedColor("مشکی نیمه‌شفاف", Color.parseColor("#D8181A24")),
        NamedColor("سرمه‌ای تیره", Color.parseColor("#E623314D")),
        NamedColor("آبی پاستیلی", Color.parseColor("#EB7EC4FF")),
        NamedColor("مرجانی پاستیلی", Color.parseColor("#EBFF989C")),
        NamedColor("زرد پاستیلی", Color.parseColor("#EBFFDC6E")),
        NamedColor("نعنایی پاستیلی", Color.parseColor("#EB76DFAC")),
        NamedColor("یاسی ملایم", Color.parseColor("#EBD9CFF2")),
        NamedColor("هلویی ملایم", Color.parseColor("#EBFFD6C2")),
        NamedColor("کرم گرم", Color.parseColor("#EBFFF6E0")),
        NamedColor("سبز تیره", Color.parseColor("#DF1B5E20")),
        NamedColor("قرمز زرشکی", Color.parseColor("#DF880E4F")),
        NamedColor("بنفش تیره", Color.parseColor("#DF4A148C")),
        NamedColor("خاکستری روشن", Color.parseColor("#EBE5E8EF")),
        NamedColor("بدون کادر (شفاف)", Color.parseColor("#00000000"))
    )

    // Single-color options for Shapes (autism-friendly mode)
    val SINGLE_SHAPE_COLORS = listOf(
        NamedColor("آبی آسمانی", Color.parseColor("#5DA9E9")),
        NamedColor("سرمه‌ای یادو", Color.parseColor("#23314D")),
        NamedColor("سبز نعنایی", Color.parseColor("#52C28F")),
        NamedColor("مرجانی ملایم", Color.parseColor("#EE7D82")),
        NamedColor("زرد طلایی", Color.parseColor("#ECC148")),
        NamedColor("بنفش یاسی", Color.parseColor("#9B82DC")),
        NamedColor("نارنجی ملایم", Color.parseColor("#EE945C")),
        NamedColor("سفید", Color.parseColor("#FFFFFF"))
    )

    data class Palette(
        val dark: Boolean,
        val bg: Int,
        val surface: Int,
        val surfaceAlt: Int,
        val lightShadow: Int,
        val darkShadow: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val focusRing: Int,
        val accent: Int,
        val sidebarBg: Int,
        val divider: Int
    )

    fun palette(dark: Boolean): Palette = if (!dark) {
        Palette(
            dark = false,
            bg = Color.parseColor("#F4F0FA"),
            surface = Color.parseColor("#FFFFFF"),
            surfaceAlt = Color.parseColor("#ECE5F8"),
            lightShadow = Color.parseColor("#F2FFFFFF"),
            darkShadow = Color.parseColor("#FFC9BCE2"),
            textPrimary = Color.parseColor("#23314D"),
            textSecondary = Color.parseColor("#5B6B8A"),
            focusRing = Color.parseColor("#56A8FF"),
            accent = Color.parseColor("#6BB8FF"),
            sidebarBg = Color.parseColor("#FAF7FF"),
            divider = Color.parseColor("#DDD3F0")
        )
    } else {
        Palette(
            dark = true,
            bg = Color.parseColor("#1A1E30"),
            surface = Color.parseColor("#282E49"),
            surfaceAlt = Color.parseColor("#323959"),
            lightShadow = Color.parseColor("#4B5580"),
            darkShadow = Color.parseColor("#FF0E101C"),
            textPrimary = Color.parseColor("#F6F3FC"),
            textSecondary = Color.parseColor("#BAC4DE"),
            focusRing = Color.parseColor("#7EC4FF"),
            accent = Color.parseColor("#7EC4FF"),
            sidebarBg = Color.parseColor("#222740"),
            divider = Color.parseColor("#3B4368")
        )
    }

    /** Darkens [color] toward black by [fraction] (0f..1f) while preserving alpha. */
    fun shadeColor(color: Int, fraction: Float): Int {
        val f = (1f - fraction.coerceIn(0f, 1f))
        val a = Color.alpha(color)
        val r = (Color.red(color) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    /** Lightens [color] toward white by [fraction] (0f..1f) while preserving alpha. */
    fun tintColor(color: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val a = Color.alpha(color)
        val r = (Color.red(color) + (255 - Color.red(color)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    /** Blends two opaque RGB colors by [ratio] (0f = a, 1f = b). */
    fun blendColor(a: Int, b: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val r = (Color.red(a) * inv + Color.red(b) * t).roundToInt().coerceIn(0, 255)
        val g = (Color.green(a) * inv + Color.green(b) * t).roundToInt().coerceIn(0, 255)
        val bl = (Color.blue(a) * inv + Color.blue(b) * t).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, bl)
    }
}

/**
 * Scales 1080p reference design coordinates uniformly across any TV or mobile Android screen.
 * Keeps a ~4.5% overscan safe margin on TVs and tighter touch-friendly margins on phones/tablets.
 */
class UiScale(metrics: DisplayMetrics, val isTv: Boolean = true) {
    val widthPx: Int = metrics.widthPixels
    val heightPx: Int = metrics.heightPixels
    val density: Float = metrics.density
    val scale: Float = min(widthPx / 1920f, heightPx / 1080f)

    fun px(ref1080: Float): Int = (ref1080 * scale).roundToInt()
    fun pxF(ref1080: Float): Float = ref1080 * scale

    // Text size in pixels anchored to the 1080p canvas so high-density phones don't blow up headers,
    // while giving mobile touch screens a modest legibility boost when Mobile Mode is active.
    fun textPx(ref1080: Float): Float = if (isTv) ref1080 * scale else ref1080 * scale * 1.12f

    val safeX: Int = (widthPx * if (isTv) 0.042f else 0.016f).roundToInt()
    val safeY: Int = (heightPx * if (isTv) 0.045f else 0.018f).roundToInt()

    val sidebarBtnSize: Int = if (isTv) {
        px(64f)
    } else {
        min(px(88f), ((heightPx - safeY * 2 - px(116f)) / 8f).roundToInt()).coerceAtLeast(px(54f))
    }
    val sidebarGap: Int = if (isTv) px(12f) else px(9f)
    val sidebarReservedW: Int = safeX * 2 + sidebarBtnSize + px(28f) + px(34f)
    val mobileRightReserve: Int = if (isTv) 0 else px(88f)
    val arrowW: Int = if (isTv) px(74f) else px(88f)
    val arrowH: Int = if (isTv) px(110f) else px(136f)
}
