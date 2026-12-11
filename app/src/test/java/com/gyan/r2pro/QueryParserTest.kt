package com.gyan.r2pro

import com.gyan.r2pro.data.Catalog
import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.QueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryParserTest {

    private fun parse(query: String) = QueryParser.parse(query, Catalog.genres)

    @Test
    fun sadAnimeHindiDubbed_extractsTypeMoodLanguageAndDub() {
        val parsed = parse("sad anime hindi dubbed")

        assertEquals(ContentType.ANIME, parsed.type)
        assertEquals(setOf("Drama", "Romance"), parsed.genres)
        assertEquals("Hindi", parsed.language)
        assertTrue(parsed.dubbed)
        assertTrue(parsed.freeText.isEmpty())
    }

    @Test
    fun actionSeries_extractsYearRatingAndRuntime() {
        val parsed = parse("action series 2024 top rated under 90 minutes")

        assertEquals(ContentType.SERIES, parsed.type)
        assertEquals(setOf("Action"), parsed.genres)
        assertEquals(2024, parsed.year)
        assertEquals(8.5, parsed.minRating, 0.0)
        assertTrue(parsed.sortByRating)
        assertEquals(90, parsed.maxRuntimeMin)
    }

    @Test
    fun englishMovieUnderTwoHours_convertsHoursToMinutes() {
        val parsed = parse("english movie under 2 hours")

        assertEquals(ContentType.MOVIE, parsed.type)
        assertEquals("English", parsed.language)
        assertEquals(120, parsed.maxRuntimeMin)
    }

    @Test
    fun newKoreanThriller_extractsRecencyLanguageAndGenre() {
        val parsed = parse("new korean thriller")

        assertTrue(parsed.recentOnly)
        assertEquals(2025, parsed.minYear)
        assertEquals("Korean", parsed.language)
        assertEquals(setOf("Thriller"), parsed.genres)
    }

    @Test
    fun synonymsAndMoods_mapToCatalogGenres() {
        assertEquals(setOf("Sci-Fi"), parse("sci-fi film").genres)
        assertEquals(setOf("Comedy", "Animation"), parse("funny cartoon").genres)
    }

    @Test
    fun plainTitleWords_remainFreeText() {
        val parsed = parse("neon ronin")

        assertEquals(listOf("neon", "ronin"), parsed.freeText)
        assertTrue(parsed.filters.isEmpty())
    }

    @Test
    fun without_removesOnlyRequestedFilterKind() {
        val parsed = parse("sad anime hindi dubbed")
        val withoutGenre = parsed.without("genre")
        val withoutType = parsed.without("type")

        assertTrue(withoutGenre.genres.isEmpty())
        assertEquals(ContentType.ANIME, withoutGenre.type)
        assertNull(withoutType.type)
        assertEquals(setOf("Drama", "Romance"), withoutType.genres)
    }
}
