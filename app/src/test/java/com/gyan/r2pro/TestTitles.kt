package com.gyan.r2pro

import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.TitleItem

internal fun testTitle(
    id: String,
    title: String = id,
    type: ContentType = ContentType.MOVIE,
    genres: List<String> = listOf("Action"),
    language: String = "Hindi",
    year: Int = 2025,
    rating: Double = 8.0,
    popularity: Int = 50,
    runtimeMin: Int? = 100,
    ageRating: String = "13+",
    availability: Availability = Availability.SAMPLE_PREVIEW,
    videoAssetUrl: String? = null,
    published: Boolean = true,
    regions: List<String> = listOf("GLOBAL"),
    addedDaysAgo: Int = 30,
    dubbed: Boolean = false,
    subbed: Boolean = false,
    cast: List<String> = emptyList()
): TitleItem = TitleItem(
    id = id,
    type = type,
    title = title,
    description = "Test description for $title",
    year = year,
    genres = genres,
    rating = rating,
    runtimeMin = runtimeMin,
    seasons = if (type == ContentType.MOVIE) 0 else 1,
    episodes = emptyList(),
    language = language,
    ageRating = ageRating,
    cast = cast,
    popularity = popularity,
    addedDaysAgo = addedDaysAgo,
    dubbed = dubbed,
    subbed = subbed,
    availability = availability,
    videoAssetUrl = videoAssetUrl,
    published = published,
    artSeed = id.hashCode(),
    regions = regions
)
