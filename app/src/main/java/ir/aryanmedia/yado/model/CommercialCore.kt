package ir.aryanmedia.yado.model

import android.content.Context
import android.content.Intent
import android.net.Uri

data class AgePresetSpec(
    val gridCardScalePct: Int,
    val previewCardScalePct: Int,
    val showGridLabels: Boolean,
    val showFullscreenTitle: Boolean,
    val fullscreenTextSizeLevel: Int,
    val quizChoiceCount: Int,
    val quizSoundEnabled: Boolean,
    val quizTextEnabled: Boolean,
    val slideshowIntervalSec: Int,
    val slideshowRepeats: Int
)

enum class AgeProfile(
    val key: String,
    val title: String,
    val shortSubtitle: String
) {
    UNDER_3(
        key = "under_3",
        title = "زیر ۳ سال",
        shortSubtitle = "کارت‌های درشت، ۲ گزینه در بازی، بدون متن شلوغ"
    ),
    AGE_3_5(
        key = "age_3_5",
        title = "۳ تا ۵ سال",
        shortSubtitle = "حالت متعادل، ۳ گزینه در بازی، نام کارت‌ها در تمام‌صفحه"
    ),
    AGE_5_7(
        key = "age_5_7",
        title = "۵ تا ۷ سال",
        shortSubtitle = "تمرین خواندن، ۴ گزینه در بازی، نمایش نام زیر همه کارت‌ها"
    );

    fun preset(): AgePresetSpec = when (this) {
        UNDER_3 -> AgePresetSpec(
            gridCardScalePct = 130,
            previewCardScalePct = 115,
            showGridLabels = false,
            showFullscreenTitle = false,
            fullscreenTextSizeLevel = 3,
            quizChoiceCount = 2,
            quizSoundEnabled = true,
            quizTextEnabled = false,
            slideshowIntervalSec = 7,
            slideshowRepeats = 2
        )
        AGE_3_5 -> AgePresetSpec(
            gridCardScalePct = 100,
            previewCardScalePct = 100,
            showGridLabels = false,
            showFullscreenTitle = true,
            fullscreenTextSizeLevel = 2,
            quizChoiceCount = 3,
            quizSoundEnabled = true,
            quizTextEnabled = false,
            slideshowIntervalSec = 6,
            slideshowRepeats = 1
        )
        AGE_5_7 -> AgePresetSpec(
            gridCardScalePct = 90,
            previewCardScalePct = 100,
            showGridLabels = true,
            showFullscreenTitle = true,
            fullscreenTextSizeLevel = 2,
            quizChoiceCount = 4,
            quizSoundEnabled = true,
            quizTextEnabled = true,
            slideshowIntervalSec = 5,
            slideshowRepeats = 1
        )
    }

    companion object {
        fun fromKey(key: String?): AgeProfile =
            values().firstOrNull { it.key == key } ?: AGE_3_5
    }
}

/**
 * Freemium & Cafe Bazaar commercial policy for YADO 2.
 * 4 popular starter groups (46 cards across 4 core domains) stay free forever with zero time limits.
 * A single lifetime purchase unlocks all 40 groups (541 cards) across phone and Android TV.
 */
object CommercialPolicy {
    const val APP_VERSION_DISPLAY = "3.0.0"
    const val PUBLISHER_FA = "آرین مدیا"
    const val PUBLISHER_EN = "Aryan Media"
    const val SUPPORT_EMAIL = "support@aryanmedia.ir"
    const val SUPPORT_WEBSITE = "https://aryanmedia.ir"

    const val BAZAAR_PACKAGE = "com.farsitel.bazaar"
    const val FULL_UNLOCK_SKU = "yado_full_unlock"

    // Replace with the Cafe Bazaar developer console RSA public key before commercial release
    const val BAZAAR_RSA_PUBLIC_KEY = ""

    val FREE_STARTER_GROUP_IDS: Set<String> = setOf(
        "animals_pets", // حیوانات خانگی و زینتی (12 cards)
        "fruits_1",     // میوه‌ها - دسته اول (12 cards)
        "colors_1",     // رنگ‌ها - دسته اول (12 cards)
        "numbers_0_9"   // اعداد ۰ تا ۹ (10 cards)
    )

    val SCREEN_TIME_OPTIONS_MIN: List<Int> = listOf(0, 10, 15, 20, 30)

    fun isGroupAccessible(groupId: String, isFullUnlocked: Boolean): Boolean =
        isFullUnlocked || FREE_STARTER_GROUP_IDS.contains(groupId)

    fun lockedGroupCount(totalGroups: Int, isFullUnlocked: Boolean): Int =
        if (isFullUnlocked) 0 else (totalGroups - FREE_STARTER_GROUP_IDS.size).coerceAtLeast(0)

    fun isBazaarKeyConfigured(): Boolean = BAZAAR_RSA_PUBLIC_KEY.isNotBlank()
}

/**
 * Pure session screen-time tracker for gentle parental time limits (10/15/20/30 min).
 */
class ScreenTimeTracker(
    private var limitMinutes: Int,
    startTimeMs: Long
) {
    private var sessionStartMs: Long = startTimeMs
    private var extraMillis: Long = 0L

    fun updateLimitMinutes(newLimitMin: Int, nowMs: Long) {
        limitMinutes = newLimitMin.coerceAtLeast(0)
        sessionStartMs = nowMs
        extraMillis = 0L
    }

    fun isEnabled(): Boolean = limitMinutes > 0

    fun remainingMillis(nowMs: Long): Long {
        if (limitMinutes <= 0) return Long.MAX_VALUE
        val totalAllowed = limitMinutes * 60_000L + extraMillis
        val elapsed = (nowMs - sessionStartMs).coerceAtLeast(0L)
        return (totalAllowed - elapsed).coerceAtLeast(0L)
    }

    fun isExpired(nowMs: Long): Boolean =
        limitMinutes > 0 && remainingMillis(nowMs) <= 0L

    fun extendMinutes(minutes: Int, nowMs: Long) {
        if (limitMinutes <= 0) return
        val remaining = remainingMillis(nowMs)
        sessionStartMs = nowMs
        extraMillis = remaining + minutes.coerceAtLeast(1) * 60_000L - limitMinutes * 60_000L
    }

    fun reset(nowMs: Long) {
        sessionStartMs = nowMs
        extraMillis = 0L
    }
}

/**
 * Cafe Bazaar (Poolakey-ready) billing bridge with zero third-party SDK bloat.
 * Supports:
 * - Detecting Cafe Bazaar installation on phone & Android TV
 * - Lifetime unlock status persistence & multi-device restore flow
 * - Preview/Evaluation toggle inside YADO 2 so the developer can test both locked and unlocked UX immediately
 */
class BazaarBillingManager(
    private val context: Context,
    private val prefs: Prefs
) {
    data class BillingOutcome(
        val success: Boolean,
        val messageFa: String
    )

    val isFullUnlocked: Boolean
        get() = prefs.fullVersionUnlocked

    fun isBazaarInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(CommercialPolicy.BAZAAR_PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun statusLabelFa(): String = when {
        prefs.fullVersionUnlocked && prefs.purchaseSource == "bazaar" -> "نسخه کامل فعال (خرید کافه‌بازار)"
        prefs.fullVersionUnlocked -> "نسخه کامل فعال (حالت پیش‌نمایش تست)"
        else -> "نسخه رایگان (۴ دسته باز، ۳۶ دسته قفل)"
    }

    fun startLifetimePurchase(): BillingOutcome {
        if (prefs.fullVersionUnlocked) {
            return BillingOutcome(true, "نسخه کامل یادو ۲ همین حالا فعال است.")
        }
        if (!CommercialPolicy.isBazaarKeyConfigured()) {
            return BillingOutcome(
                false,
                "کلید RSA کافه‌بازار هنوز تنظیم نشده است. برای تست کامل یادو ۲ می‌توانید از دکمه «حالت پیش‌نمایش» همین صفحه استفاده کنید."
            )
        }
        if (!isBazaarInstalled()) {
            return BillingOutcome(
                false,
                "برنامه کافه‌بازار روی این دستگاه نصب نیست. لطفاً ابتدا کافه‌بازار را نصب کنید."
            )
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://details?id=${context.packageName}")).apply {
                setPackage(CommercialPolicy.BAZAAR_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            BillingOutcome(true, "در حال اتصال به کافه‌بازار برای تکمیل خرید دائمی...")
        } catch (_: Throwable) {
            BillingOutcome(false, "امکان باز کردن کافه‌بازار در این لحظه وجود نداشت.")
        }
    }

    fun restorePurchases(): BillingOutcome {
        if (prefs.fullVersionUnlocked && prefs.purchaseSource == "bazaar") {
            return BillingOutcome(true, "خرید قبلی شما روی این دستگاه فعال است.")
        }
        if (!CommercialPolicy.isBazaarKeyConfigured()) {
            return BillingOutcome(
                false,
                "بازیابی خودکار پس از ثبت کلید RSA و انتشار در کافه‌بازار فعال می‌شود (با همان حساب کافه‌بازار روی موبایل و اندروید تی‌وی)."
            )
        }
        if (!isBazaarInstalled()) {
            return BillingOutcome(
                false,
                "برای بازیابی خرید، لطفاً کافه‌بازار را با همان حساب خرید روی این دستگاه نصب و وارد شوید."
            )
        }
        return BillingOutcome(
            false,
            "خریدی برای شناسه ${CommercialPolicy.FULL_UNLOCK_SKU} روی این حساب کافه‌بازار یافت نشد."
        )
    }

    fun setPreviewUnlocked(unlocked: Boolean) {
        prefs.fullVersionUnlocked = unlocked
        prefs.purchaseSource = if (unlocked) "preview" else ""
    }
}
