package ir.aryanmedia.yado.model

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

enum class Domain(val key: String) {
    ANIMALS("animals"),
    JOBS("jobs"),
    FRUITS("fruits"),
    VEG("veg"),
    FOODS("foods"),
    VEHICLES("vehicles"),
    CLOTHES("clothes"),
    SPORTS("sports"),
    COLORS("colors"),
    SHAPES("shapes"),
    NUMBERS("numbers"),
    ALPHABET("alphabet");

    companion object {
        fun fromKey(k: String): Domain = values().first { it.key == k }
    }
}

enum class QuizMode(val key: String, val title: String, val iconChar: String) {
    SOUND_TO_IMAGE("sound", "صدا به تصویر", "\uf028"),
    TEXT_TO_IMAGE("text", "متن به تصویر", "\uf031"),
    JOB_TOOLS("tools", "وسایل کدوم شغله؟", "\uf0b1"),
    SPORTS_TOOLS("sports_tools", "وسایل کدوم ورزشه؟", "\uf091"),
    ANIMAL_SOUND("animal_sound", "صدای کدوم حیوانه؟", "\uf1b0")
}

data class ContentItem(
    val id: String,
    val name: String,
    val voiceClip: String,
    val animalSoundAsset: String?,
    val thumbAsset: String?,
    val imageAsset: String?,
    val wideAsset: String?,
    val colorHex: String?,
    val colorHex2: String?,
    val colorFamily: String?,
    val shapeKind: String?,
    val displayText: String?,
    val groupId: String,
    val domain: Domain,
    val level: Int
)

data class CategoryGroup(
    val id: String,
    val title: String,
    val domain: Domain,
    val level: Int,
    val cardAsset: String,
    val quizCardAsset: String,
    val voiceClip: String,
    val quizVoiceClip: String,
    val items: List<ContentItem>
) {
    fun displayLabel(): String = when (domain) {
        Domain.ANIMALS -> title
        Domain.JOBS -> "شغل‌ها — $title"
        Domain.FRUITS -> "میوه‌ها — $title"
        Domain.VEG -> "سبزیجات و صیفی‌جات — $title"
        Domain.FOODS -> "غذاها — $title"
        Domain.VEHICLES -> "وسایل نقلیه — $title"
        Domain.CLOTHES -> "لباس‌ها — $title"
        Domain.SPORTS -> "ورزش‌ها — $title"
        Domain.COLORS -> "رنگ‌ها — $title"
        Domain.SHAPES -> "شکل‌ها — $title"
        Domain.NUMBERS -> "اعداد — $title"
        Domain.ALPHABET -> "الفبا — $title"
    }
}

data class Catalog(
    val welcomeClip: String,
    val goodbyeClip: String,
    val quizMenuClip: String,
    val seeAndHearClip: String,
    val welcomeClips: List<String>,
    val goodbyeClips: List<String>,
    val seeAndHearClips: List<String>,
    val quizCompleteClips: List<String>,
    val quizMenuClips: Map<String, String>,
    val generalQuestions: List<String>,
    val jobQuestions: List<String>,
    val sportsQuestions: List<String>,
    val correctClips: List<String>,
    val wrongClips: List<String>,
    val clickSfx: List<String>,
    val wrongSfx: String,
    val correctSfx: String,
    val transitionSfx: String,
    val fanfareSfx: String,
    val groups: List<CategoryGroup>
) {
    fun pickWelcome(rng: java.util.Random? = null): String {
        if (welcomeClips.isEmpty()) return welcomeClip
        val i = rng?.nextInt(welcomeClips.size) ?: kotlin.random.Random.nextInt(welcomeClips.size)
        return welcomeClips[i]
    }

    fun pickGoodbye(rng: java.util.Random? = null): String {
        if (goodbyeClips.isEmpty()) return goodbyeClip
        val i = rng?.nextInt(goodbyeClips.size) ?: kotlin.random.Random.nextInt(goodbyeClips.size)
        return goodbyeClips[i]
    }

    fun pickSeeAndHear(rng: java.util.Random? = null): String {
        if (seeAndHearClips.isEmpty()) return seeAndHearClip
        val i = rng?.nextInt(seeAndHearClips.size) ?: kotlin.random.Random.nextInt(seeAndHearClips.size)
        return seeAndHearClips[i]
    }

    fun pickQuizComplete(rng: java.util.Random? = null): String? {
        if (quizCompleteClips.isEmpty()) return null
        val i = rng?.nextInt(quizCompleteClips.size) ?: kotlin.random.Random.nextInt(quizCompleteClips.size)
        return quizCompleteClips[i]
    }
    fun groupsForDomain(domain: Domain): List<CategoryGroup> =
        groups.filter { it.domain == domain }

    fun quizPoolFor(group: CategoryGroup, prefs: Prefs, forAnimalSound: Boolean = false): List<ContentItem> {
        val disabled = prefs.disabledItemIdsFor(group.id)
        val basePool = if (disabled.isNotEmpty()) {
            // If parent filtered this category, strictly restrict distractors to the selected active cards
            prefs.activeItemsFor(group)
        } else if (group.level > 0) {
            groups.filter { it.domain == group.domain && it.level in 1..group.level }
                .flatMap { prefs.activeItemsFor(it) }
        } else {
            prefs.activeItemsFor(group)
        }
        return if (forAnimalSound) basePool.filter { !it.animalSoundAsset.isNullOrEmpty() } else basePool
    }
}

object CatalogLoader {
    fun load(context: Context): Catalog {
        val text = context.assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val phrases = root.getJSONObject("phrases")
        val qmObj = root.getJSONObject("quizMenuClips")
        val qmMap = HashMap<String, String>()
        qmObj.keys().forEach { k -> qmMap[k] = qmObj.getString(k) }

        val qq = root.getJSONObject("quizQuestions")
        val qf = root.getJSONObject("quizFeedback")
        val sfx = root.getJSONObject("sfx")

        fun JSONArray.toStrings(): List<String> = List(length()) { i -> getString(i) }

        val groupsJson = root.getJSONArray("groups")
        val groups = ArrayList<CategoryGroup>(groupsJson.length())
        for (i in 0 until groupsJson.length()) {
            val g = groupsJson.getJSONObject(i)
            val gid = g.getString("id")
            val dom = Domain.fromKey(g.getString("domain"))
            val lvl = g.getInt("level")
            val itemsJson = g.getJSONArray("items")
            val items = ArrayList<ContentItem>(itemsJson.length())
            for (j in 0 until itemsJson.length()) {
                val it = itemsJson.getJSONObject(j)
                items.add(
                    ContentItem(
                        id = it.getString("id"),
                        name = it.getString("name"),
                        voiceClip = it.getString("voiceClip"),
                        animalSoundAsset = it.optStringOrNull("animalSoundAsset"),
                        thumbAsset = it.optStringOrNull("thumbAsset"),
                        imageAsset = it.optStringOrNull("imageAsset"),
                        wideAsset = it.optStringOrNull("wideAsset"),
                        colorHex = it.optStringOrNull("colorHex"),
                        colorHex2 = it.optStringOrNull("colorHex2"),
                        colorFamily = it.optStringOrNull("colorFamily"),
                        shapeKind = it.optStringOrNull("shapeKind"),
                        displayText = it.optStringOrNull("displayText"),
                        groupId = gid,
                        domain = dom,
                        level = lvl
                    )
                )
            }
            groups.add(
                CategoryGroup(
                    id = gid,
                    title = g.getString("title"),
                    domain = dom,
                    level = lvl,
                    cardAsset = g.getString("cardAsset"),
                    quizCardAsset = g.getString("quizCardAsset"),
                    voiceClip = g.getString("voiceClip"),
                    quizVoiceClip = g.getString("quizVoiceClip"),
                    items = items
                )
            )
        }

        fun JSONObject.optStringArrayOrSingle(arrKey: String, fallback: String): List<String> {
            val arr = optJSONArray(arrKey) ?: return listOf(fallback)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty()) list.add(s)
            }
            return if (list.isNotEmpty()) list else listOf(fallback)
        }
        val welcomeSingle = phrases.getString("welcome")
        val goodbyeSingle = phrases.getString("goodbye")
        val seeAndHearSingle = phrases.getString("see_and_hear")
        val quizCompleteArr = phrases.optJSONArray("quizCompletePool")
        val quizCompleteList = ArrayList<String>().apply {
            if (quizCompleteArr != null) {
                for (i in 0 until quizCompleteArr.length()) {
                    val s = quizCompleteArr.optString(i, "")
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        val sportsQList = if (qq.has("sports")) qq.getJSONArray("sports").toStrings() else emptyList()

        return Catalog(
            welcomeClip = welcomeSingle,
            goodbyeClip = goodbyeSingle,
            quizMenuClip = phrases.getString("quiz_menu"),
            seeAndHearClip = seeAndHearSingle,
            welcomeClips = phrases.optStringArrayOrSingle("welcomePool", welcomeSingle),
            goodbyeClips = phrases.optStringArrayOrSingle("goodbyePool", goodbyeSingle),
            seeAndHearClips = phrases.optStringArrayOrSingle("seeAndHearPool", seeAndHearSingle),
            quizCompleteClips = quizCompleteList,
            quizMenuClips = qmMap,
            generalQuestions = qq.getJSONArray("general").toStrings(),
            jobQuestions = qq.getJSONArray("jobs").toStrings(),
            sportsQuestions = sportsQList,
            correctClips = qf.getJSONArray("correct").toStrings(),
            wrongClips = qf.getJSONArray("wrong").toStrings(),
            clickSfx = sfx.getJSONArray("clicks").toStrings(),
            wrongSfx = sfx.getString("wrong"),
            correctSfx = sfx.getString("correct"),
            transitionSfx = sfx.getString("transition"),
            fanfareSfx = sfx.getString("fanfare"),
            groups = groups
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val s = optString(key, "")
        return if (s.isEmpty() || s == "null") null else s
    }
}

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("yado_prefs", Context.MODE_PRIVATE)

    var darkMode: Boolean
        get() = sp.getBoolean("dark_mode", false)
        set(v) = sp.edit().putBoolean("dark_mode", v).apply()

    var muted: Boolean
        get() = sp.getBoolean("muted", false)
        set(v) = sp.edit().putBoolean("muted", v).apply()

    var narratorEnabled: Boolean
        get() = sp.getBoolean("narrator_enabled", true)
        set(v) = sp.edit().putBoolean("narrator_enabled", v).apply()

    var sfxEnabled: Boolean
        get() = sp.getBoolean("sfx_enabled", true)
        set(v) = sp.edit().putBoolean("sfx_enabled", v).apply()

    var sidebarCollapsed: Boolean
        get() = sp.getBoolean("sidebar_collapsed", false)
        set(v) = sp.edit().putBoolean("sidebar_collapsed", v).apply()

    var showGridLabels: Boolean
        get() = sp.getBoolean("show_grid_labels", true)
        set(v) = sp.edit().putBoolean("show_grid_labels", v).apply()

    var showFullscreenTitle: Boolean
        get() = sp.getBoolean("show_fs_title", true)
        set(v) = sp.edit().putBoolean("show_fs_title", v).apply()

    var fullscreenTextSizeLevel: Int // 0=کوچک, 1=متوسط, 2=درشت (پیش‌فرض), 3=خیلی درشت, 4=بسیار درشت (۲×), 5=بسیار بسیار درشت (۳×)
        get() = sp.getInt("fs_text_size", 2)
        set(v) = sp.edit().putInt("fs_text_size", v.coerceIn(0, 5)).apply()

    var fullscreenTextColorIdx: Int
        get() = sp.getInt("fs_text_color", 0) // 0 = Brand Slate-Navy (#2B3A55)
        set(v) = sp.edit().putInt("fs_text_color", v).apply()

    var fullscreenBgColorIdx: Int
        get() = sp.getInt("fs_bg_color", 0) // 0 = Brand Lavender-White (#F2EFF7)
        set(v) = sp.edit().putInt("fs_bg_color", v).apply()

    var slideshowRandom: Boolean
        get() = sp.getBoolean("slide_random", false)
        set(v) = sp.edit().putBoolean("slide_random", v).apply()

    var slideshowIntervalSec: Int // 3..15s, default 6s
        get() = sp.getInt("slide_interval", 6)
        set(v) = sp.edit().putInt("slide_interval", v.coerceIn(3, 15)).apply()

    var slideshowRepeats: Int // 1..10, default 1
        get() = sp.getInt("slide_repeats", 1)
        set(v) = sp.edit().putInt("slide_repeats", v.coerceIn(1, 10)).apply()

    var slideshowRepeatPauseSec: Int // 1..5s, default 3s
        get() = sp.getInt("slide_repeat_pause", 3)
        set(v) = sp.edit().putInt("slide_repeat_pause", v.coerceIn(1, 5)).apply()

    var quizChoiceCount: Int // 2..6, default 2
        get() = sp.getInt("quiz_choices", 2)
        set(v) = sp.edit().putInt("quiz_choices", v.coerceIn(2, 6)).apply()

    var quizSoundEnabled: Boolean
        get() = sp.getBoolean("quiz_sound", true)
        set(v) = sp.edit().putBoolean("quiz_sound", v).apply()

    var quizTextEnabled: Boolean
        get() = sp.getBoolean("quiz_text", true)
        set(v) = sp.edit().putBoolean("quiz_text", v).apply()

    var quizJobToolsEnabled: Boolean
        get() = sp.getBoolean("quiz_tools", true)
        set(v) = sp.edit().putBoolean("quiz_tools", v).apply()

    var quizSportsToolsEnabled: Boolean
        get() = sp.getBoolean("quiz_sports_tools", true)
        set(v) = sp.edit().putBoolean("quiz_sports_tools", v).apply()

    var groupSlideshowIds: Set<String>
        get() = sp.getStringSet("group_slideshow_ids", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("group_slideshow_ids", HashSet(v)).apply()

    var groupSlideshowRandom: Boolean
        get() = sp.getBoolean("group_slideshow_random", false)
        set(v) = sp.edit().putBoolean("group_slideshow_random", v).apply()

    var isTvMode: Boolean
        get() = sp.getBoolean("device_is_tv", true)
        set(v) = sp.edit().putBoolean("device_is_tv", v).apply()

    fun resolveIsTv(config: android.content.res.Configuration, pm: android.content.pm.PackageManager): Boolean {
        if (sp.contains("device_is_tv")) return sp.getBoolean("device_is_tv", true)
        val uiModeTv = (config.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = pm.hasSystemFeature("android.software.leanback")
        val hasTvType = pm.hasSystemFeature("android.hardware.type.television")
        val noTouch = !pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
        val detected = uiModeTv || hasLeanback || hasTvType || noTouch
        sp.edit().putBoolean("device_is_tv", detected).apply()
        return detected
    }

    var quizAnimalSoundEnabled: Boolean
        get() = sp.getBoolean("quiz_animal_sound", true)
        set(v) = sp.edit().putBoolean("quiz_animal_sound", v).apply()

    var animalSoundsEnabled: Boolean
        get() = sp.getBoolean("animal_sounds_enabled", true)
        set(v) = sp.edit().putBoolean("animal_sounds_enabled", v).apply()

    var gridCardScalePct: Int // 70, 80, 90, 100, 115, 130
        get() = sp.getInt("grid_card_scale_pct", 100)
        set(v) = sp.edit().putInt("grid_card_scale_pct", v.coerceIn(70, 130)).apply()

    var previewCardScalePct: Int // 70, 80, 90, 100, 115, 130
        get() = sp.getInt("preview_card_scale_pct", 100)
        set(v) = sp.edit().putInt("preview_card_scale_pct", v.coerceIn(70, 130)).apply()

    var shapesSingleColor: Boolean
        get() = sp.getBoolean("shapes_single_color", false)
        set(v) = sp.edit().putBoolean("shapes_single_color", v).apply()

    var shapesSingleColorIdx: Int
        get() = sp.getInt("shapes_color_idx", 1) // default Sky Blue
        set(v) = sp.edit().putInt("shapes_color_idx", v).apply()

    var parentalLockEnabled: Boolean
        get() = sp.getBoolean("parental_lock", true)
        set(v) = sp.edit().putBoolean("parental_lock", v).apply()

    var onboardingCompleted: Boolean
        get() = sp.getBoolean("onboarding_completed", false)
        set(v) = sp.edit().putBoolean("onboarding_completed", v).apply()

    var ageProfileKey: String
        get() = sp.getString("age_profile", AgeProfile.AGE_3_5.key) ?: AgeProfile.AGE_3_5.key
        set(v) = sp.edit().putString("age_profile", v).apply()

    var screenTimeLimitMin: Int
        get() = sp.getInt("screen_time_limit_min", 0)
        set(v) = sp.edit().putInt("screen_time_limit_min", v.coerceAtLeast(0)).apply()

    var bazaarPurchaseData: String
        get() = sp.getString("bazaar_purchase_data", "") ?: ""
        set(v) = sp.edit().putString("bazaar_purchase_data", v).apply()

    var bazaarPurchaseSignature: String
        get() = sp.getString("bazaar_purchase_signature", "") ?: ""
        set(v) = sp.edit().putString("bazaar_purchase_signature", v).apply()

    // Strictly honored only when BuildConfig.DEBUG == true
    var debugPreviewUnlocked: Boolean
        get() = sp.getBoolean("debug_preview_unlocked", false)
        set(v) = sp.edit().putBoolean("debug_preview_unlocked", v).apply()

    var screenTimeSessionStartMs: Long
        get() = sp.getLong("screen_time_session_start_ms", 0L)
        set(v) = sp.edit().putLong("screen_time_session_start_ms", v).apply()

    var screenTimeExtraMs: Long
        get() = sp.getLong("screen_time_extra_ms", 0L)
        set(v) = sp.edit().putLong("screen_time_extra_ms", v).apply()

    fun applyAgeProfile(profile: AgeProfile) {
        val p = profile.preset()
        ageProfileKey = profile.key
        gridCardScalePct = p.gridCardScalePct
        previewCardScalePct = p.previewCardScalePct
        showGridLabels = p.showGridLabels
        showFullscreenTitle = p.showFullscreenTitle
        fullscreenTextSizeLevel = p.fullscreenTextSizeLevel
        quizChoiceCount = p.quizChoiceCount
        quizSoundEnabled = p.quizSoundEnabled
        quizTextEnabled = p.quizTextEnabled
        slideshowIntervalSec = p.slideshowIntervalSec
        slideshowRepeats = p.slideshowRepeats
    }

    fun disabledItemIdsFor(groupId: String): Set<String> {
        return sp.getStringSet("disabled_items_$groupId", emptySet())?.toSet() ?: emptySet()
    }

    fun setDisabledItemIdsFor(groupId: String, ids: Set<String>) {
        sp.edit().putStringSet("disabled_items_$groupId", HashSet(ids)).apply()
    }

    fun activeItemsFor(group: CategoryGroup): List<ContentItem> {
        val disabled = disabledItemIdsFor(group.id)
        if (disabled.isEmpty()) return group.items
        val active = group.items.filter { it.id !in disabled }
        return if (active.isNotEmpty()) active else listOf(group.items.first())
    }
}

/**
 * Bounded memory LRU cache for decoded WebP bitmaps, sized safely for 1.5 GB RAM TVs.
 */
class AssetCache(private val context: Context) {
    private val cacheSizeKb: Int = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxKb / 6).coerceIn(12 * 1024, 36 * 1024)
    }

    private val cache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount / 1024
        }
    }

    private val io = Executors.newFixedThreadPool(2)

    fun getSync(assetPath: String, preferOpaque: Boolean = true): Bitmap? {
        cache.get(assetPath)?.let { if (!it.isRecycled) return it }
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = if (preferOpaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            context.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }?.also { bmp ->
                cache.put(assetPath, bmp)
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun loadAsync(
        assetPath: String,
        preferOpaque: Boolean = true,
        onReady: (Bitmap?) -> Unit
    ) {
        cache.get(assetPath)?.let {
            if (!it.isRecycled) {
                onReady(it)
                return
            }
        }
        io.execute {
            val bmp = getSync(assetPath, preferOpaque)
            onReady(bmp)
        }
    }

    fun preload(assetPath: String?, preferOpaque: Boolean = true) {
        if (assetPath == null) return
        if (cache.get(assetPath) != null) return
        io.execute { getSync(assetPath, preferOpaque) }
    }
}
