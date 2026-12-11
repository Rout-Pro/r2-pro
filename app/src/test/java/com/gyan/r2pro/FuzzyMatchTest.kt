package com.gyan.r2pro

import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.FuzzyMatch
import com.gyan.r2pro.data.ParsedQuery
import com.gyan.r2pro.data.SmartSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatchTest {

    @Test
    fun editDistance_countsSubstitutionsInsertionsAndDeletions() {
        assertEquals(0, FuzzyMatch.editDistance("ronin", "ronin"))
        assertEquals(1, FuzzyMatch.editDistance("ronn", "ronin"))
        assertEquals(3, FuzzyMatch.editDistance("kitten", "sitting"))
    }

    @Test
    fun matches_acceptsExactPrefixAndOneTypo() {
        assertTrue(FuzzyMatch.matches("neon", "Neon"))
        assertTrue(FuzzyMatch.matches("ron", "Ronin"))
        assertTrue(FuzzyMatch.matches("ronn", "Ronin"))
        assertTrue(FuzzyMatch.matches("animaton", "Animation"))
    }

    @Test
    fun matches_rejectsShortTokenTypoAndUnrelatedWord() {
        assertFalse(FuzzyMatch.matches("ab", "ac"))
        assertFalse(FuzzyMatch.matches("galaxy", "Ronin"))
    }

    @Test
    fun smartSearch_typoFreeTextFindsTitle() {
        val ronin = testTitle("neon-ronin", title = "Neon Ronin", type = ContentType.ANIME)
        val other = testTitle("moonfall", title = "Moonfall City")

        val results = SmartSearch.search(
            listOf(other, ronin),
            ParsedQuery(freeText = listOf("ronn"))
        )

        assertEquals(listOf("neon-ronin"), results.map { it.id })
    }

    @Test
    fun smartSearch_appliesTypeGenreLanguageAndRuntimeFilters() {
        val match = testTitle(
            "match", type = ContentType.ANIME, genres = listOf("Drama"),
            language = "Hindi", runtimeMin = 80, dubbed = true
        )
        val wrongType = testTitle(
            "wrong-type", type = ContentType.MOVIE, genres = listOf("Drama"),
            language = "Hindi", runtimeMin = 80, dubbed = true
        )
        val tooLong = testTitle(
            "too-long", type = ContentType.ANIME, genres = listOf("Drama"),
            language = "Hindi", runtimeMin = 140, dubbed = true
        )

        val results = SmartSearch.search(
            listOf(wrongType, tooLong, match),
            ParsedQuery(
                type = ContentType.ANIME,
                genres = setOf("Drama"),
                language = "Hindi",
                dubbed = true,
                maxRuntimeMin = 90
            )
        )

        assertEquals(listOf("match"), results.map { it.id })
    }
}
