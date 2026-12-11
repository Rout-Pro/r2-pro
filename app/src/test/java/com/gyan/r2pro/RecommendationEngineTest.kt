package com.gyan.r2pro

import com.gyan.r2pro.data.HistoryEntry
import com.gyan.r2pro.data.RecommendationEngine
import com.gyan.r2pro.data.RecommendationInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RecommendationEngineTest {

    private val favorite = testTitle(
        "favorite-action", genres = listOf("Action"), popularity = 40
    )
    private val actionCandidate = testTitle(
        "action-candidate", genres = listOf("Action"), popularity = 50, rating = 8.0
    )
    private val comedyCandidate = testTitle(
        "comedy-candidate", genres = listOf("Comedy"), popularity = 60, rating = 8.0
    )
    private val hidden = testTitle(
        "hidden", genres = listOf("Action"), popularity = 100, rating = 10.0
    )
    private val catalog = listOf(favorite, actionCandidate, comedyCandidate, hidden)

    private fun input(
        personalized: Boolean = true,
        favorites: List<String> = listOf(favorite.id),
        history: List<HistoryEntry> = emptyList(),
        recResetAt: Long = 0L,
        now: Long = 1_000_000L
    ) = RecommendationInput(
        titles = catalog,
        catalog = catalog,
        favorites = favorites,
        likes = emptyList(),
        myList = emptyList(),
        history = history,
        notInterested = listOf(hidden.id),
        personalizedRows = personalized,
        language = "Hindi",
        recResetAt = recResetAt,
        now = now
    )

    @Test
    fun favoritesBoostMatchingGenreAboveHigherPopularity() {
        val results = RecommendationEngine.recommended(input())

        assertEquals("action-candidate", results.first().id)
    }

    @Test
    fun notInterestedAndAlreadyFavoritedTitlesAreExcluded() {
        val ids = RecommendationEngine.recommended(input()).map { it.id }

        assertFalse(hidden.id in ids)
        assertFalse(favorite.id in ids)
    }

    @Test
    fun personalizationOff_usesPopularityButStillExcludesNotInterested() {
        val results = RecommendationEngine.recommended(
            input(personalized = false, favorites = emptyList())
        )

        assertEquals("comedy-candidate", results.first().id)
        assertFalse(hidden.id in results.map { it.id })
    }

    @Test
    fun historyBeforeResetDoesNotBoostRecommendations() {
        val now = 100L * 86_400_000L
        val results = RecommendationEngine.recommended(
            input(
                favorites = emptyList(),
                history = listOf(HistoryEntry(favorite.id, 0, now - 1_000L)),
                recResetAt = now,
                now = now
            )
        )

        // Without the reset, the recent Action history would boost the
        // Action candidate; after reset, plain score keeps Comedy first.
        assertEquals("comedy-candidate", results.first().id)
    }
}
