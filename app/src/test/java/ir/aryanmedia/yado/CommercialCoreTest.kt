package ir.aryanmedia.yado

import ir.aryanmedia.yado.model.AgeProfile
import ir.aryanmedia.yado.model.BazaarSecurity
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.model.ParentGateMath
import ir.aryanmedia.yado.model.ScreenTimeTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.Random

class CommercialCoreTest {

    @Test
    fun ageProfilesProgressInQuizDifficultyAndTextVisibility() {
        val under3 = AgeProfile.UNDER_3.preset()
        val age35 = AgeProfile.AGE_3_5.preset()
        val age57 = AgeProfile.AGE_5_7.preset()

        assertEquals(2, under3.quizChoiceCount)
        assertEquals(3, age35.quizChoiceCount)
        assertEquals(4, age57.quizChoiceCount)

        assertFalse(under3.showGridLabels)
        assertFalse(under3.showFullscreenTitle)
        assertTrue(age35.showFullscreenTitle)
        assertTrue(age57.showGridLabels)
        assertTrue(age57.quizTextEnabled)
        assertTrue(under3.gridCardScalePct > age35.gridCardScalePct)
    }

    @Test
    fun freemiumPolicyAllowsFourStarterGroupsAndLocksRest() {
        assertEquals(4, CommercialPolicy.FREE_STARTER_GROUP_IDS.size)
        assertTrue(CommercialPolicy.isGroupAccessible("animals_pets", isFullUnlocked = false))
        assertTrue(CommercialPolicy.isGroupAccessible("fruits_1", isFullUnlocked = false))
        assertTrue(CommercialPolicy.isGroupAccessible("colors_1", isFullUnlocked = false))
        assertTrue(CommercialPolicy.isGroupAccessible("numbers_0_9", isFullUnlocked = false))

        assertFalse(CommercialPolicy.isGroupAccessible("animals_dino", isFullUnlocked = false))
        assertFalse(CommercialPolicy.isGroupAccessible("jobs_1", isFullUnlocked = false))
        assertEquals(36, CommercialPolicy.lockedGroupCount(40, isFullUnlocked = false))

        assertTrue(CommercialPolicy.isGroupAccessible("animals_dino", isFullUnlocked = true))
        assertEquals(0, CommercialPolicy.lockedGroupCount(40, isFullUnlocked = true))
    }

    @Test
    fun screenTimeTrackerPersistsAcrossAppRestartAndWarnsBeforeExpiry() {
        val t0 = 10_000_000L
        var savedStart = 0L
        var savedExtra = 0L

        val firstSession = ScreenTimeTracker(
            limitMinutes = 10,
            nowMs = t0,
            onStateChanged = { s, e ->
                savedStart = s
                savedExtra = e
            }
        )
        assertEquals(t0, savedStart)
        assertFalse(firstSession.isNearExpiry(t0 + 8 * 60_000L))
        assertTrue(firstSession.isNearExpiry(t0 + 9 * 60_000L + 30_000L))

        // Simulate force-closing and reopening app at minute 9: timer MUST NOT reset!
        val restartedSession = ScreenTimeTracker(
            limitMinutes = 10,
            nowMs = t0 + 9 * 60_000L,
            savedSessionStartMs = savedStart,
            savedExtraMillis = savedExtra,
            onStateChanged = { s, e ->
                savedStart = s
                savedExtra = e
            }
        )
        assertEquals(60_000L, restartedSession.remainingMillis(t0 + 9 * 60_000L))
        assertTrue(restartedSession.isExpired(t0 + 10 * 60_000L))

        // Extend by 10 minutes and verify persisted state
        val expiredAt = t0 + 10 * 60_000L
        restartedSession.extendMinutes(10, expiredAt)
        assertFalse(restartedSession.isExpired(expiredAt + 5 * 60_000L))
        assertTrue(restartedSession.isExpired(expiredAt + 10 * 60_000L))
    }

    @Test
    fun parentGateMathGeneratesAdultDifficultyAndFourUniqueChoices() {
        val rng = Random(42L)
        repeat(50) {
            val ch = ParentGateMath.generate(rng)
            assertEquals(4, ch.choices.size)
            assertEquals(4, ch.choices.toSet().size)
            assertTrue(ch.choices.contains(ch.answer))
            assertTrue("Expected adult-level answer >= 27, got ${ch.answer}", ch.answer >= 27)
            assertTrue(ch.operatorSymbol == "×" || ch.operatorSymbol == "+")
        }
    }

    @Test
    fun parentGateLockoutEnforcesFifteenSecondCooldown() {
        val now = 5_000_000L
        val lockedUntil = now + ParentGateMath.WRONG_ATTEMPT_LOCKOUT_MS
        assertTrue(ParentGateMath.isLockedOut(lockedUntil, now + 5_000L))
        assertEquals(10, ParentGateMath.remainingLockoutSeconds(lockedUntil, now + 5_000L))
        assertFalse(ParentGateMath.isLockedOut(lockedUntil, lockedUntil))
        assertEquals(0, ParentGateMath.remainingLockoutSeconds(lockedUntil, lockedUntil))
    }

    @Test
    fun bazaarSecurityVerifiesValidRsaSignatureAndRejectsTampering() {
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048)
        val kp = keyGen.generateKeyPair()
        val pubBase64 = Base64.getEncoder().encodeToString(kp.public.encoded)

        val purchaseJson = """{"orderId":"BZ-12345","packageName":"ir.aryanmedia.yado2","productId":"yado_full_unlock","purchaseTime":1798558000000,"purchaseState":0,"purchaseToken":"tok_abc"}"""
        val signer = Signature.getInstance("SHA1withRSA")
        signer.initSign(kp.private)
        signer.update(purchaseJson.toByteArray(Charsets.UTF_8))
        val sigBase64 = Base64.getEncoder().encodeToString(signer.sign())

        assertTrue(BazaarSecurity.verifyPurchase(pubBase64, purchaseJson, sigBase64))
        assertFalse(BazaarSecurity.verifyPurchase(pubBase64, purchaseJson.replace("BZ-12345", "BZ-99999"), sigBase64))
        assertFalse(BazaarSecurity.verifyPurchase(pubBase64, purchaseJson, sigBase64.reversed()))
        assertFalse(BazaarSecurity.verifyPurchase("", purchaseJson, sigBase64))
    }

    @Test
    fun bazaarSecurityValidatesSkuPackageAndPurchaseState() {
        val valid = """{"packageName":"ir.aryanmedia.yado2","productId":"yado_full_unlock","purchaseState":0}"""
        val wrongSku = """{"packageName":"ir.aryanmedia.yado2","productId":"other_sku","purchaseState":0}"""
        val wrongPkg = """{"packageName":"com.fake.app","productId":"yado_full_unlock","purchaseState":0}"""
        val canceled = """{"packageName":"ir.aryanmedia.yado2","productId":"yado_full_unlock","purchaseState":1}"""

        assertTrue(BazaarSecurity.isValidPurchasePayload(valid, "yado_full_unlock", "ir.aryanmedia.yado2"))
        assertFalse(BazaarSecurity.isValidPurchasePayload(wrongSku, "yado_full_unlock", "ir.aryanmedia.yado2"))
        assertFalse(BazaarSecurity.isValidPurchasePayload(wrongPkg, "yado_full_unlock", "ir.aryanmedia.yado2"))
        assertFalse(BazaarSecurity.isValidPurchasePayload(canceled, "yado_full_unlock", "ir.aryanmedia.yado2"))
    }
}
