package ir.aryanmedia.yado

import ir.aryanmedia.yado.model.AgeProfile
import ir.aryanmedia.yado.model.CommercialPolicy
import ir.aryanmedia.yado.model.ScreenTimeTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun screenTimeTrackerHandlesCountdownExpirationAndExtension() {
        val t0 = 1_000_000L
        val tracker = ScreenTimeTracker(limitMinutes = 10, startTimeMs = t0)
        assertTrue(tracker.isEnabled())
        assertFalse(tracker.isExpired(t0 + 9 * 60_000L))
        assertEquals(60_000L, tracker.remainingMillis(t0 + 9 * 60_000L))

        val expiredAt = t0 + 10 * 60_000L
        assertTrue(tracker.isExpired(expiredAt))

        tracker.extendMinutes(10, expiredAt)
        assertFalse(tracker.isExpired(expiredAt + 5 * 60_000L))
        assertTrue(tracker.isExpired(expiredAt + 10 * 60_000L))

        tracker.updateLimitMinutes(0, expiredAt)
        assertFalse(tracker.isEnabled())
        assertFalse(tracker.isExpired(expiredAt + 999_999_999L))
    }
}
