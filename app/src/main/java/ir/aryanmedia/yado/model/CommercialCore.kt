package ir.aryanmedia.yado.model

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.android.vending.billing.IInAppBillingService
import ir.aryanmedia.yado.BuildConfig
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Random
import java.util.concurrent.Executors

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
        title = "زیر ۳ سال (با همراهی والدین)",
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
 * Freemium & Cafe Bazaar commercial policy for YADO 2 (v3.1.0).
 * 4 popular starter groups (46 cards across 4 core domains) stay free forever with zero time limits.
 * A single lifetime purchase unlocks all 40 groups (541 cards) across phone and Android TV.
 */
object CommercialPolicy {
    const val APP_VERSION_DISPLAY = "3.1.0"
    const val PUBLISHER_FA = "آرین مدیا"
    const val PUBLISHER_EN = "Aryan Media"
    const val SUPPORT_EMAIL = "support@aryanmedia.ir"
    const val SUPPORT_WEBSITE = "https://aryanmedia.ir"

    const val BAZAAR_PACKAGE = "com.farsitel.bazaar"
    const val BAZAAR_BILLING_ACTION = "ir.cafebazaar.pardakht.InAppBillingService.BIND"
    const val FULL_UNLOCK_SKU = "yado_full_unlock"
    const val RC_BAZAAR_PURCHASE = 9401

    // Injected from CI secret YADO_BAZAAR_RSA_PUBLIC_KEY into BuildConfig (never hardcoded in repo)
    val BAZAAR_RSA_PUBLIC_KEY: String
        get() = BuildConfig.BAZAAR_RSA_PUBLIC_KEY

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
 * Cryptographic RSA-SHA1 verification for Cafe Bazaar In-App Billing v3 receipts.
 * Uses pure-Kotlin Base64 decoding so it works identically on Android API 21+ and JVM unit tests.
 */
object BazaarSecurity {
    private val B64_TABLE = IntArray(128) { -1 }.apply {
        for (i in 'A'..'Z') this[i.code] = i - 'A'
        for (i in 'a'..'z') this[i.code] = i - 'a' + 26
        for (i in '0'..'9') this[i.code] = i - '0' + 52
        this['+'.code] = 62
        this['/'.code] = 63
    }

    fun decodeBase64(input: String): ByteArray? {
        val clean = buildString(input.length) {
            for (ch in input) {
                if (!ch.isWhitespace()) append(ch)
            }
        }
        if (clean.isEmpty() || clean.length % 4 == 1) return null
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val out = ByteArray((padded.length / 4) * 3)
        var outIdx = 0
        var i = 0
        while (i < padded.length) {
            val c0 = padded[i].code
            val c1 = padded[i + 1].code
            val c2 = padded[i + 2].code
            val c3 = padded[i + 3].code
            if (c0 >= 128 || c1 >= 128 || c2 >= 128 || c3 >= 128) return null
            val v0 = B64_TABLE[c0]
            val v1 = B64_TABLE[c1]
            if (v0 < 0 || v1 < 0) return null
            val p2 = padded[i + 2] == '='
            val p3 = padded[i + 3] == '='
            val v2 = if (p2) 0 else B64_TABLE[c2]
            val v3 = if (p3) 0 else B64_TABLE[c3]
            if (v2 < 0 || v3 < 0) return null
            val triple = (v0 shl 18) or (v1 shl 12) or (v2 shl 6) or v3
            out[outIdx++] = ((triple shr 16) and 0xFF).toByte()
            if (!p2) out[outIdx++] = ((triple shr 8) and 0xFF).toByte()
            if (!p3) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out.copyOf(outIdx)
    }

    fun verifyPurchase(
        base64PublicKey: String,
        signedData: String,
        signatureBase64: String
    ): Boolean {
        if (base64PublicKey.isBlank() || signedData.isBlank() || signatureBase64.isBlank()) {
            return false
        }
        return try {
            val keyBytes = decodeBase64(base64PublicKey) ?: return false
            val sigBytes = decodeBase64(signatureBase64) ?: return false
            val keyFactory = KeyFactory.getInstance("RSA")
            val pubKey = keyFactory.generatePublic(X509EncodedKeySpec(keyBytes))
            val sig = Signature.getInstance("SHA1withRSA")
            sig.initVerify(pubKey)
            sig.update(signedData.toByteArray(Charsets.UTF_8))
            sig.verify(sigBytes)
        } catch (_: Throwable) {
            false
        }
    }

    private val SKU_REGEX = Regex("\"productId\"\\s*:\\s*\"([^\"]+)\"")
    private val PKG_REGEX = Regex("\"packageName\"\\s*:\\s*\"([^\"]+)\"")
    private val STATE_REGEX = Regex("\"purchaseState\"\\s*:\\s*(\\d+)")

    fun isValidPurchasePayload(
        purchaseDataJson: String,
        expectedSku: String,
        expectedPackage: String
    ): Boolean {
        if (purchaseDataJson.isBlank()) return false
        val sku = SKU_REGEX.find(purchaseDataJson)?.groupValues?.getOrNull(1) ?: return false
        if (sku != expectedSku) return false
        val pkg = PKG_REGEX.find(purchaseDataJson)?.groupValues?.getOrNull(1)
        if (!pkg.isNullOrBlank() && pkg != expectedPackage) return false
        val state = STATE_REGEX.find(purchaseDataJson)?.groupValues?.getOrNull(1)?.toIntOrNull()
        // purchaseState 0 = Purchased (1 = Canceled, 2 = Refunded); absent defaults to purchased on legacy responses
        if (state != null && state != 0) return false
        return true
    }
}

/**
 * Adult-level Persian Parent Gate challenge + 15-second cooldown lockout on wrong answer.
 * Uses multiplication (6..9 x 7..9) or two-digit addition (14..28 + 13..27) with 4 choices
 * so children aged 2-7 cannot solve or brute-force it.
 */
data class ParentGateChallenge(
    val left: Int,
    val right: Int,
    val operatorSymbol: String,
    val answer: Int,
    val choices: List<Int>
)

object ParentGateMath {
    const val WRONG_ATTEMPT_LOCKOUT_MS = 15_000L

    fun generate(rng: Random = Random()): ParentGateChallenge {
        val useMultiply = rng.nextBoolean()
        val left: Int
        val right: Int
        val op: String
        val answer: Int
        if (useMultiply) {
            left = 6 + rng.nextInt(4)   // 6..9
            right = 7 + rng.nextInt(3)  // 7..9
            op = "×"
            answer = left * right       // 42..81
        } else {
            left = 14 + rng.nextInt(15) // 14..28
            right = 13 + rng.nextInt(15)// 13..27
            op = "+"
            answer = left + right       // 27..55
        }
        val set = linkedSetOf(answer)
        val offsets = listOf(-9, -7, -4, -3, -2, 2, 3, 4, 7, 9, 10)
        var guard = 0
        while (set.size < 4 && guard < 40) {
            guard++
            val delta = offsets[rng.nextInt(offsets.size)]
            val cand = (answer + delta).coerceAtLeast(10)
            set.add(cand)
        }
        var fallback = answer + 1
        while (set.size < 4) {
            set.add(fallback++)
        }
        return ParentGateChallenge(
            left = left,
            right = right,
            operatorSymbol = op,
            answer = answer,
            choices = set.toList().shuffled(rng)
        )
    }

    fun isLockedOut(lockedUntilMs: Long, nowMs: Long): Boolean = nowMs < lockedUntilMs

    fun remainingLockoutSeconds(lockedUntilMs: Long, nowMs: Long): Int {
        val rem = (lockedUntilMs - nowMs).coerceAtLeast(0L)
        return ((rem + 999L) / 1000L).toInt()
    }
}

/**
 * Persistent session screen-time tracker for gentle parental time limits (10/15/20/30 min).
 * Survives app force-close and Activity recreation via onStateChanged persistence callback.
 */
class ScreenTimeTracker(
    private var limitMinutes: Int,
    nowMs: Long,
    savedSessionStartMs: Long = 0L,
    savedExtraMillis: Long = 0L,
    private val onStateChanged: ((startMs: Long, extraMs: Long) -> Unit)? = null
) {
    private var sessionStartMs: Long
    private var extraMillis: Long

    init {
        if (limitMinutes > 0 && savedSessionStartMs > 0L && savedSessionStartMs <= nowMs) {
            // Preserve persisted session across app restarts within the same 6-hour window
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (nowMs - savedSessionStartMs < sixHoursMs) {
                sessionStartMs = savedSessionStartMs
                extraMillis = savedExtraMillis
            } else {
                sessionStartMs = nowMs
                extraMillis = 0L
                onStateChanged?.invoke(sessionStartMs, extraMillis)
            }
        } else {
            sessionStartMs = nowMs
            extraMillis = 0L
            onStateChanged?.invoke(sessionStartMs, extraMillis)
        }
    }

    fun currentSessionStartMs(): Long = sessionStartMs
    fun currentExtraMillis(): Long = extraMillis

    fun updateLimitMinutes(newLimitMin: Int, nowMs: Long) {
        limitMinutes = newLimitMin.coerceAtLeast(0)
        sessionStartMs = nowMs
        extraMillis = 0L
        onStateChanged?.invoke(sessionStartMs, extraMillis)
    }

    fun isEnabled(): Boolean = limitMinutes > 0

    fun remainingMillis(nowMs: Long): Long {
        if (limitMinutes <= 0) return Long.MAX_VALUE
        val totalAllowed = limitMinutes * 60_000L + extraMillis
        val elapsed = (nowMs - sessionStartMs).coerceAtLeast(0L)
        return (totalAllowed - elapsed).coerceAtLeast(0L)
    }

    fun isNearExpiry(nowMs: Long, warningWindowMs: Long = 60_000L): Boolean {
        if (limitMinutes <= 0) return false
        val rem = remainingMillis(nowMs)
        return rem in 1L..warningWindowMs
    }

    fun isExpired(nowMs: Long): Boolean =
        limitMinutes > 0 && remainingMillis(nowMs) <= 0L

    fun extendMinutes(minutes: Int, nowMs: Long) {
        if (limitMinutes <= 0) return
        val remaining = remainingMillis(nowMs)
        sessionStartMs = nowMs
        extraMillis = remaining + minutes.coerceAtLeast(1) * 60_000L - limitMinutes * 60_000L
        onStateChanged?.invoke(sessionStartMs, extraMillis)
    }

    fun reset(nowMs: Long) {
        sessionStartMs = nowMs
        extraMillis = 0L
        onStateChanged?.invoke(sessionStartMs, extraMillis)
    }
}

/**
 * Native Cafe Bazaar In-App Billing v3 (AIDL IPC) manager with RSA-SHA1 receipt verification.
 * - Zero third-party SDK bloat & zero INTERNET permission needed inside YADO 2.
 * - Verifies signed receipts cryptographically on every unlock & read (no bare boolean trust).
 * - Automatically restores lifetime purchases across phone & Android TV on startup.
 * - Preview unlock toggle is strictly stripped in Release builds (BuildConfig.DEBUG only).
 */
class BazaarBillingManager(
    private val context: Context,
    private val prefs: Prefs
) {
    data class BillingOutcome(
        val success: Boolean,
        val messageFa: String,
        val errorCode: String? = null
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var billingService: IInAppBillingService? = null

    @Volatile
    private var serviceBound: Boolean = false

    private var autoUnlockCallback: (() -> Unit)? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            billingService = IInAppBillingService.Stub.asInterface(service)
            serviceBound = true
            if (!hasVerifiedBazaarReceipt() && CommercialPolicy.isBazaarKeyConfigured()) {
                restorePurchases { outcome ->
                    if (outcome.success) {
                        autoUnlockCallback?.invoke()
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            billingService = null
            serviceBound = false
        }
    }

    fun connect(onAutoUnlocked: (() -> Unit)? = null) {
        autoUnlockCallback = onAutoUnlocked
        if (serviceBound && billingService != null) return
        if (!isBazaarInstalled()) return
        try {
            val intent = Intent(CommercialPolicy.BAZAAR_BILLING_ACTION).apply {
                setPackage(CommercialPolicy.BAZAAR_PACKAGE)
            }
            serviceBound = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        } catch (_: Throwable) {
            serviceBound = false
        }
    }

    fun disconnect() {
        autoUnlockCallback = null
        if (serviceBound) {
            try {
                context.unbindService(serviceConnection)
            } catch (_: Throwable) {
            }
            serviceBound = false
            billingService = null
        }
    }

    fun hasVerifiedBazaarReceipt(): Boolean {
        val data = prefs.bazaarPurchaseData
        val sig = prefs.bazaarPurchaseSignature
        if (data.isBlank() || sig.isBlank()) return false
        if (!CommercialPolicy.isBazaarKeyConfigured()) return false
        return BazaarSecurity.verifyPurchase(CommercialPolicy.BAZAAR_RSA_PUBLIC_KEY, data, sig) &&
            BazaarSecurity.isValidPurchasePayload(data, CommercialPolicy.FULL_UNLOCK_SKU, context.packageName)
    }

    val isFullUnlocked: Boolean
        get() = hasVerifiedBazaarReceipt() || (BuildConfig.DEBUG && prefs.debugPreviewUnlocked)

    fun isBazaarInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(CommercialPolicy.BAZAAR_PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun statusLabelFa(): String = when {
        hasVerifiedBazaarReceipt() -> "نسخه کامل فعال (خرید تاییدشده کافه‌بازار)"
        BuildConfig.DEBUG && prefs.debugPreviewUnlocked -> "نسخه کامل فعال (پیش‌نمایش آزمایشی Debug)"
        else -> "نسخه رایگان (۴ دسته باز، ۳۶ دسته قفل)"
    }

    fun startLifetimePurchase(activity: Activity): BillingOutcome {
        if (isFullUnlocked) {
            return BillingOutcome(true, "نسخه کامل یادو ۲ همین حالا روی این دستگاه فعال است.")
        }
        if (!CommercialPolicy.isBazaarKeyConfigured()) {
            return BillingOutcome(
                false,
                "کلید RSA پرداخت کافه‌بازار در این بیلد تنظیم نشده است. (کد: ERR-KEY | پشتیبانی: ${CommercialPolicy.SUPPORT_EMAIL})",
                "ERR-KEY"
            )
        }
        if (!isBazaarInstalled()) {
            return BillingOutcome(
                false,
                "برنامه کافه‌بازار روی این دستگاه نصب نیست. اگر روی تلویزیون هستید، کافه‌بازار را نصب کنید یا با حساب کافه‌بازار خود روی گوشی بخرید و بعد روی تلویزیون بازیابی کنید. (کد: ERR-NO-BAZAAR)",
                "ERR-NO-BAZAAR"
            )
        }
        val svc = billingService
        if (svc == null) {
            connect()
            return BillingOutcome(
                false,
                "در حال اتصال به سرویس پرداخت کافه‌بازار... لطفاً ۲ ثانیه صبر کنید و دوباره دکمه خرید را بزنید. (کد: ERR-BIND)",
                "ERR-BIND"
            )
        }
        return try {
            val supported = svc.isBillingSupported(3, context.packageName, "inapp")
            if (supported != 0) {
                return BillingOutcome(
                    false,
                    "لطفاً ابتدا برنامه کافه‌بازار را به‌روزرسانی کنید و وارد حساب کاربری خود شوید. (کد: ERR-UNSUPPORTED-$supported)",
                    "ERR-UNSUPPORTED-$supported"
                )
            }
            val payload = "yado2:${context.packageName}:${CommercialPolicy.FULL_UNLOCK_SKU}"
            val bundle = svc.getBuyIntent(
                3,
                context.packageName,
                CommercialPolicy.FULL_UNLOCK_SKU,
                "inapp",
                payload
            )
            val responseCode = bundle?.getInt("RESPONSE_CODE", -1) ?: -1
            if (responseCode == 7) {
                // BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED
                return BillingOutcome(
                    false,
                    "این نسخه قبلاً روی حساب کافه‌بازار شما خریداری شده است. لطفاً دکمه «بازیابی خرید» را بزنید. (کد: ALREADY-OWNED)",
                    "ALREADY-OWNED"
                )
            }
            if (responseCode != 0) {
                return BillingOutcome(
                    false,
                    "کافه‌بازار امکان شروع پرداخت را نداد. اتصال اینترنت و ورود به حساب کافه‌بازار را بررسی کنید. (کد: ERR-BUY-$responseCode)",
                    "ERR-BUY-$responseCode"
                )
            }
            @Suppress("DEPRECATION")
            val pendingIntent = bundle?.getParcelable<PendingIntent>("BUY_INTENT")
            if (pendingIntent == null) {
                return BillingOutcome(
                    false,
                    "درگاه پرداخت کافه‌بازار پاسخ ناقص برگرداند. لطفاً دوباره تلاش کنید. (کد: ERR-INTENT)",
                    "ERR-INTENT"
                )
            }
            activity.startIntentSenderForResult(
                pendingIntent.intentSender,
                CommercialPolicy.RC_BAZAAR_PURCHASE,
                Intent(),
                0,
                0,
                0
            )
            BillingOutcome(true, "در حال انتقال به صفحه پرداخت امن کافه‌بازار...")
        } catch (_: Throwable) {
            BillingOutcome(
                false,
                "خطا در ارتباط با سرویس پرداخت کافه‌بازار. پشتیبانی: ${CommercialPolicy.SUPPORT_EMAIL} (کد: ERR-IPC)",
                "ERR-IPC"
            )
        }
    }

    fun handleActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        onResult: (BillingOutcome) -> Unit
    ): Boolean {
        if (requestCode != CommercialPolicy.RC_BAZAAR_PURCHASE) return false
        if (resultCode != Activity.RESULT_OK || data == null) {
            onResult(BillingOutcome(false, "پرداخت تکمیل نشد یا توسط شما لغو شد. (کد: ERR-CANCEL)", "ERR-CANCEL"))
            return true
        }
        val responseCode = data.getIntExtra("RESPONSE_CODE", -1)
        if (responseCode != 0) {
            onResult(BillingOutcome(false, "پرداخت توسط کافه‌بازار تایید نشد. (کد: ERR-RES-$responseCode)", "ERR-RES-$responseCode"))
            return true
        }
        val purchaseData = data.getStringExtra("INAPP_PURCHASE_DATA") ?: ""
        val signature = data.getStringExtra("INAPP_DATA_SIGNATURE") ?: ""
        val verified = BazaarSecurity.verifyPurchase(CommercialPolicy.BAZAAR_RSA_PUBLIC_KEY, purchaseData, signature) &&
            BazaarSecurity.isValidPurchasePayload(purchaseData, CommercialPolicy.FULL_UNLOCK_SKU, context.packageName)
        if (!verified) {
            onResult(
                BillingOutcome(
                    false,
                    "امضای دیجیتال رسید پرداخت معتبر نیست. در صورت کسر وجه، با پشتیبانی ${CommercialPolicy.SUPPORT_EMAIL} تماس بگیرید. (کد: ERR-SIG)",
                    "ERR-SIG"
                )
            )
            return true
        }
        prefs.bazaarPurchaseData = purchaseData
        prefs.bazaarPurchaseSignature = signature
        onResult(BillingOutcome(true, "خرید شما با موفقیت تایید شد! هر ۴۰ دسته (۵۴۱ کارت) برای همیشه باز شد."))
        return true
    }

    fun restorePurchases(onResult: (BillingOutcome) -> Unit) {
        if (hasVerifiedBazaarReceipt()) {
            onResult(BillingOutcome(true, "خرید تاییدشده کافه‌بازار شما روی این دستگاه فعال است."))
            return
        }
        if (!CommercialPolicy.isBazaarKeyConfigured()) {
            onResult(
                BillingOutcome(
                    false,
                    "کلید RSA کافه‌بازار در این بیلد تنظیم نشده است. (کد: ERR-KEY)",
                    "ERR-KEY"
                )
            )
            return
        }
        if (!isBazaarInstalled()) {
            onResult(
                BillingOutcome(
                    false,
                    "برای بازیابی خرید، لطفاً برنامه کافه‌بازار را با همان حساب خرید روی این دستگاه نصب و وارد شوید. (کد: ERR-NO-BAZAAR)",
                    "ERR-NO-BAZAAR"
                )
            )
            return
        }
        val svc = billingService
        if (svc == null) {
            connect()
            onResult(
                BillingOutcome(
                    false,
                    "در حال اتصال به کافه‌بازار... لطفاً ۲ ثانیه دیگر دوباره «بازیابی خرید» را بزنید. (کد: ERR-BIND)",
                    "ERR-BIND"
                )
            )
            return
        }
        ioExecutor.execute {
            val outcome = try {
                val owned = svc.getPurchases(3, context.packageName, "inapp", null)
                val rc = owned?.getInt("RESPONSE_CODE", -1) ?: -1
                if (rc != 0) {
                    BillingOutcome(
                        false,
                        "خطا در استعلام خریدهای قبلی از کافه‌بازار. وارد حساب کافه‌بازار شوید و دوباره امتحان کنید. (کد: ERR-RESTORE-$rc)",
                        "ERR-RESTORE-$rc"
                    )
                } else {
                    val dataList = owned.getStringArrayList("INAPP_PURCHASE_DATA_LIST") ?: arrayListOf()
                    val sigList = owned.getStringArrayList("INAPP_DATA_SIGNATURE_LIST") ?: arrayListOf()
                    var matched = false
                    for (i in 0 until minOf(dataList.size, sigList.size)) {
                        val pData = dataList[i] ?: continue
                        val pSig = sigList[i] ?: continue
                        if (
                            BazaarSecurity.isValidPurchasePayload(pData, CommercialPolicy.FULL_UNLOCK_SKU, context.packageName) &&
                            BazaarSecurity.verifyPurchase(CommercialPolicy.BAZAAR_RSA_PUBLIC_KEY, pData, pSig)
                        ) {
                            prefs.bazaarPurchaseData = pData
                            prefs.bazaarPurchaseSignature = pSig
                            matched = true
                            break
                        }
                    }
                    if (matched) {
                        BillingOutcome(true, "خرید قبلی شما با موفقیت بازیابی و تایید شد! هر ۴۰ دسته باز شد.")
                    } else {
                        BillingOutcome(
                            false,
                            "خریدی برای شناسه ${CommercialPolicy.FULL_UNLOCK_SKU} روی این حساب کافه‌بازار یافت نشد. مطمئن شوید با همان شماره/حساب خرید وارد کافه‌بازار شده‌اید.",
                            "ERR-NOT-FOUND"
                        )
                    }
                }
            } catch (_: Throwable) {
                BillingOutcome(
                    false,
                    "امکان ارتباط با سرویس بازیابی کافه‌بازار وجود نداشت. پشتیبانی: ${CommercialPolicy.SUPPORT_EMAIL} (کد: ERR-RESTORE-IPC)",
                    "ERR-RESTORE-IPC"
                )
            }
            mainHandler.post { onResult(outcome) }
        }
    }

    fun setPreviewUnlocked(unlocked: Boolean) {
        if (!BuildConfig.DEBUG) return
        prefs.debugPreviewUnlocked = unlocked
    }
}
