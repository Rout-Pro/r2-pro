package com.gyan.r2pro

import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.CatalogVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailabilityVisibilityTest {

    @Test
    fun sampleAndLicensedWithAssetArePlayable() {
        assertTrue(testTitle("sample").playable)
        assertTrue(
            testTitle(
                "licensed",
                availability = Availability.LICENSED_AVAILABLE,
                videoAssetUrl = "https://cdn.example.test/movie.m3u8"
            ).playable
        )
    }

    @Test
    fun licensedWithoutAssetIsBlockedWithReason() {
        val item = testTitle(
            "licensed-missing",
            availability = Availability.LICENSED_AVAILABLE,
            videoAssetUrl = " "
        )

        assertFalse(item.playable)
        assertEquals("Licensed asset not connected", item.playBlockedReason)
    }

    @Test
    fun metadataComingSoonAndUnavailableAreNeverPlayable() {
        val metadata = testTitle("metadata", availability = Availability.METADATA_ONLY)
        val comingSoon = testTitle("soon", availability = Availability.COMING_SOON)
        val unavailable = testTitle("gone", availability = Availability.UNAVAILABLE)

        assertFalse(metadata.playable)
        assertEquals("Metadata only — no licensed video", metadata.playBlockedReason)
        assertFalse(comingSoon.playable)
        assertEquals("Coming Soon", comingSoon.playBlockedReason)
        assertFalse(unavailable.playable)
        assertEquals("Unavailable", unavailable.playBlockedReason)
        assertNull(testTitle("sample").playBlockedReason)
    }

    @Test
    fun ageCapBoundaryIsInclusive() {
        val teen = testTitle("teen", ageRating = "13+")
        val adult = testTitle("adult", ageRating = "18+")

        assertFalse(CatalogVisibility.ageBlocked(teen, maxAge = 13))
        assertTrue(CatalogVisibility.ageBlocked(adult, maxAge = 13))
        assertEquals(
            listOf("teen"),
            CatalogVisibility.visible(listOf(teen, adult), maxAge = 13, region = "IN")
                .map { it.id }
        )
    }

    @Test
    fun visibilityFiltersRegionAndUnpublishedTitles() {
        val global = testTitle("global", regions = listOf("GLOBAL"))
        val indiaOnly = testTitle("india", regions = listOf("IN"))
        val japanOnly = testTitle("japan", regions = listOf("JP"))
        val draft = testTitle("draft", published = false)

        val visible = CatalogVisibility.visible(
            listOf(global, indiaOnly, japanOnly, draft),
            maxAge = 99,
            region = "in"
        )

        assertEquals(listOf("global", "india"), visible.map { it.id })
    }
}
