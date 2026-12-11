package com.gyan.r2pro

import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.PlanId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementManagerTest {

    private val now = 1_700_000_000_000L

    @Test
    fun activeAndNonExpiringPlansResolveToSelectedPlan() {
        assertEquals(
            PlanId.PREMIUM,
            EntitlementManager.resolvePlan(PlanId.PREMIUM, now + 1, now).id
        )
        assertEquals(
            PlanId.ULTIMATE,
            EntitlementManager.resolvePlan(PlanId.ULTIMATE, 0L, now).id
        )
    }

    @Test
    fun expiryAtOrBeforeNowFallsBackToFree() {
        assertTrue(EntitlementManager.isExpired(PlanId.PREMIUM, now, now))
        assertEquals(
            PlanId.FREE,
            EntitlementManager.resolvePlan(PlanId.PREMIUM, now, now).id
        )
        assertEquals(
            PlanId.FREE,
            EntitlementManager.resolvePlan(PlanId.ULTIMATE, now - 1, now).id
        )
        assertFalse(EntitlementManager.isExpired(PlanId.FREE, now - 1, now))
    }

    @Test
    fun freeQualityCapAllows720AndAutoButNot1080() {
        assertTrue(EntitlementManager.canUseQuality(PlanId.FREE, 0L, "720p", now))
        assertTrue(EntitlementManager.canUseQuality(PlanId.FREE, 0L, "Auto", now))
        assertFalse(EntitlementManager.canUseQuality(PlanId.FREE, 0L, "1080p", now))
    }

    @Test
    fun unknownQualityLabelsNeverPassEntitlementGate() {
        assertFalse(EntitlementManager.canUseQuality(PlanId.ULTIMATE, 0L, "4K", now))
        assertFalse(EntitlementManager.canUseQuality(PlanId.ULTIMATE, 0L, "2160p", now))
        assertFalse(EntitlementManager.canUseQuality(PlanId.ULTIMATE, 0L, "", now))
    }

    @Test
    fun premiumQualityCapAndExpiryAreEnforced() {
        assertTrue(
            EntitlementManager.canUseQuality(PlanId.PREMIUM, now + 1, "1080p", now)
        )
        assertFalse(
            EntitlementManager.canUseQuality(PlanId.PREMIUM, now, "1080p", now)
        )
        assertEquals(720, EntitlementManager.qualityCapHeight(PlanId.PREMIUM, now, now))
        assertEquals(1080, EntitlementManager.qualityCapHeight(PlanId.PREMIUM, now + 1, now))
    }

    @Test
    fun downloadWatchPartyAndProfileLimitsFollowEffectivePlan() {
        assertFalse(EntitlementManager.canDownload(PlanId.FREE, 0L, now))
        assertFalse(EntitlementManager.canWatchParty(PlanId.FREE, 0L, now))
        assertTrue(EntitlementManager.canDownload(PlanId.PREMIUM, now + 1, now))
        assertTrue(EntitlementManager.canWatchParty(PlanId.ULTIMATE, now + 1, now))
        assertFalse(EntitlementManager.canDownload(PlanId.PREMIUM, now, now))
        assertEquals(1, EntitlementManager.profilesLimit(PlanId.FREE, 0L, now))
        assertEquals(3, EntitlementManager.profilesLimit(PlanId.PREMIUM, now + 1, now))
        assertEquals(5, EntitlementManager.profilesLimit(PlanId.ULTIMATE, now + 1, now))
        assertEquals(1, EntitlementManager.profilesLimit(PlanId.ULTIMATE, now, now))
    }
}
