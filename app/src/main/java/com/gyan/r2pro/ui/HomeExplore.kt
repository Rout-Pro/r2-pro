package com.gyan.r2pro.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.gyan.r2pro.R
import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.Regions
import kotlinx.coroutines.delay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gyan.r2pro.data.AniListClient
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.BackendConfig
import com.gyan.r2pro.data.HomeSection
import com.gyan.r2pro.data.TmdbClient
import com.gyan.r2pro.data.Catalog
import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.ParsedQuery
import com.gyan.r2pro.data.QueryParser
import com.gyan.r2pro.data.RecommendationEngine
import com.gyan.r2pro.data.SmartSearch
import com.gyan.r2pro.data.TitleItem
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// HOME
// ---------------------------------------------------------------------------

@Composable
fun HomeScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onExplore: () -> Unit
) {
    val titles = state.visibleTitles
    val featuredPool = remember(titles) {
        val flagged = titles.filter { it.featured }
        (flagged + titles.sortedByDescending { it.popularity })
            .distinctBy { it.id }.take(3)
    }
    var featuredIndex by remember { mutableIntStateOf(0) }
    val featured = featuredPool.getOrNull(featuredIndex) ?: featuredPool.firstOrNull()

    // Stage 14 global config: featured rotation (admin-controlled).
    LaunchedEffect(state.featuredRotationOn, state.reducedMotion, featuredPool.size) {
        if (state.featuredRotationOn && !state.reducedMotion && featuredPool.size > 1) {
            while (true) {
                delay(7000)
                featuredIndex = (featuredIndex + 1) % featuredPool.size
            }
        }
    }

    val continueWatching = state.progress.values
        .sortedByDescending { it.updatedAt }
        .mapNotNull { p -> titles.firstOrNull { it.id == p.titleId }?.let { it to p } }
    val recentlyWatched = state.history.mapNotNull { h -> titles.firstOrNull { it.id == h.titleId } }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }
    var showAskR2 by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "R2 PRO", color = R2.TextPrimary, fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.home_greeting, state.activeProfile.name),
                        color = R2.TextSecondary, fontSize = 13.sp
                    )
                }
                GlassIconButton(
                    icon = Icons.Filled.AutoAwesome,
                    contentDescription = "Ask R2",
                    onClick = { showAskR2 = true }
                )
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    icon = Icons.Filled.Notifications,
                    contentDescription = "Notifications",
                    onClick = onNotifications,
                    badge = state.unreadNotificationCount > 0
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.clickable { onProfile() }) {
                    GlassAvatar(state.activeProfile.name, size = 44.dp, seed = state.avatarSeed)
                }
            }
        }

        if (state.maintenanceBannerOn && state.maintenanceBanner.isNotBlank()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    cornerRadius = 20.dp,
                    strong = true
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Info, contentDescription = null,
                            tint = Color(0xFFFFD479), modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            state.maintenanceBanner, color = R2.TextPrimary,
                            fontSize = 13.sp, lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        if (featured != null) item {
            // Featured floating glass panel
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                cornerRadius = 30.dp,
                strong = true
            ) {
                Column {
                    Box {
                        TitleArtwork(
                            featured,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f),
                            showTitle = false,
                            cornerRadius = 0,
                            preferBackdrop = true
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC050609)),
                                        startY = 120f
                                    )
                                )
                        )
                        // Circular play control over the artwork
                        GlassIconButton(
                            icon = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${featured.title}",
                            onClick = {
                                if (featured.playable) {
                                    val ep = state.progressFor(featured.id)?.episodeNumber
                                        ?: if (featured.isEpisodic) 1 else 0
                                    onPlay(featured, ep)
                                } else onOpen(featured)
                            },
                            size = 64.dp, iconSize = 32.dp, filled = true,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        Text(
                            text = if (featured.isEpisodic) "NEW SEASON" else "FEATURED",
                            color = R2.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x66000000))
                                .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Text(
                            featured.title, color = R2.TextPrimary, fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD479), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            MetaText(
                                "${featured.rating}  •  ${featured.year}  •  ${featured.genres.joinToString(" / ")}  •  ${featured.ageRating}",
                                size = 13
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        AvailabilityBadge(featured.availability)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            featured.description, color = R2.TextSecondary, fontSize = 14.sp,
                            lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(16.dp))
                        Row {
                            GlassButton(
                                text = if (featured.playable) stringResource(R.string.home_watch_now)
                                    else featured.playBlockedReason ?: "Unavailable",
                                icon = Icons.Filled.PlayArrow,
                                filled = featured.playable,
                                onClick = {
                                    if (featured.playable) {
                                        val ep = state.progressFor(featured.id)?.episodeNumber
                                            ?: if (featured.isEpisodic) 1 else 0
                                        onPlay(featured, ep)
                                    } else onOpen(featured)
                                }
                            )
                            Spacer(Modifier.width(10.dp))
                            GlassButton(
                                text = stringResource(R.string.home_more_info),
                                icon = Icons.Filled.Info,
                                onClick = { onOpen(featured) }
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        // Pagination indicators
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            featuredPool.forEachIndexed { i, _ ->
                                Box(
                                    modifier = Modifier
                                        .height(4.dp)
                                        .width(if (i == featuredIndex) 26.dp else 10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (i == featuredIndex) R2.Accent else Color.White.copy(alpha = 0.25f))
                                        .clickable { featuredIndex = i }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        if (continueWatching.isNotEmpty()) {
            item {
                SectionHeader(stringResource(R.string.home_continue_watching))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(continueWatching, key = { it.first.id }) { (item, prog) ->
                        ContinueCard(
                            item = item,
                            progress = prog,
                            onPlay = { onPlay(item, prog.episodeNumber) },
                            onOpen = { onOpen(item) }
                        )
                    }
                }
                Spacer(Modifier.height(26.dp))
            }
        }

        item {
            state.homeSectionOrder
                .filter { it in state.homeSectionsEnabled }
                .forEach { section ->
                    when (section) {
                        HomeSection.TRENDING_MOVIES -> PosterRail(
                            stringResource(R.string.home_trending_movies),
                            titles.filter { it.type == ContentType.MOVIE }.sortedByDescending { it.popularity },
                            onOpen, onSeeAll = onExplore,
                            onLongPress = { cardActionsFor = it }
                        )
                        HomeSection.POPULAR_ANIME -> PosterRail(
                            stringResource(R.string.home_popular_anime),
                            titles.filter { it.type == ContentType.ANIME }.sortedByDescending { it.popularity },
                            onOpen, onSeeAll = onExplore,
                            onLongPress = { cardActionsFor = it }
                        )
                        HomeSection.RECENTLY_ADDED -> PosterRail(
                            stringResource(R.string.home_recently_added),
                            titles.sortedBy { it.addedDaysAgo }.take(10),
                            onOpen, onSeeAll = onExplore,
                            onLongPress = { cardActionsFor = it }
                        )
                        HomeSection.POPULAR_SERIES -> PosterRail(
                            stringResource(R.string.home_popular_series),
                            titles.filter { it.type == ContentType.SERIES }.sortedByDescending { it.popularity },
                            onOpen, onSeeAll = onExplore,
                            onLongPress = { cardActionsFor = it }
                        )
                        HomeSection.TOP_RATED -> PosterRail(
                            stringResource(R.string.home_top_rated),
                            titles.sortedByDescending { it.rating }.take(10),
                            onOpen, onSeeAll = onExplore,
                            onLongPress = { cardActionsFor = it }
                        )
                        HomeSection.RECOMMENDED -> if (state.personalizedRows) {
                            // Stage 10 score-based engine: favorites, likes,
                            // recency-weighted history, language, popularity.
                            PosterRail(
                                stringResource(R.string.home_recommended),
                                RecommendationEngine.recommended(state),
                                onOpen, onSeeAll = onExplore,
                                onLongPress = { cardActionsFor = it }
                            )
                        }
                        HomeSection.BECAUSE_YOU_WATCHED -> {
                            val because = RecommendationEngine.becauseYouWatched(state)
                            if (because != null) {
                                PosterRail(
                                    "Because you watched ${because.first.title}",
                                    because.second,
                                    onOpen,
                                    onLongPress = { cardActionsFor = it }
                                )
                            }
                        }
                        HomeSection.RECENTLY_WATCHED -> if (recentlyWatched.isNotEmpty()) {
                            PosterRail(
                                stringResource(R.string.home_recently_watched), recentlyWatched, onOpen,
                                onLongPress = { cardActionsFor = it }
                            )
                        }
                    }
                }
        }
    }

    cardActionsFor?.let { item ->
        CardActionSheet(
            item = item,
            state = state,
            onDismiss = { cardActionsFor = null },
            onOpen = { cardActionsFor = null; onOpen(it) }
        )
    }
    if (showAskR2) {
        AskR2Sheet(
            state = state,
            onDismiss = { showAskR2 = false },
            onOpen = onOpen
        )
    }
    }
}

// ---------------------------------------------------------------------------
// EXPLORE
// ---------------------------------------------------------------------------

private enum class SortMode(val label: String) {
    POPULARITY("Popularity"), RATING("Rating"), YEAR("Year")
}

@Composable
fun ExploreScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit
) {
    var typeFilter by remember { mutableStateOf<ContentType?>(null) }
    var genreFilter by remember { mutableStateOf<String?>(null) }
    var yearFilter by remember { mutableStateOf<Int?>(null) } // minimum year
    var languageFilter by remember { mutableStateOf<String?>(null) }
    var minRating by remember { mutableStateOf(0.0) }
    var sortMode by remember { mutableStateOf(SortMode.POPULARITY) }
    var animeKind by remember { mutableStateOf<String?>(null) } // Dubbed / Subbed
    // Stage 13 advanced filters
    var durationFilter by remember { mutableStateOf<String?>(null) }
    var availabilityFilter by remember { mutableStateOf<Availability?>(null) }
    var playableOnly by remember { mutableStateOf(false) }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }

    val filtersActive = typeFilter != null || genreFilter != null || yearFilter != null ||
        languageFilter != null || minRating > 0.0 || animeKind != null ||
        durationFilter != null || availabilityFilter != null || playableOnly

    fun durationOf(item: TitleItem): Int =
        item.runtimeMin ?: item.episodes.firstOrNull()?.durationMin ?: 0

    val results = state.visibleTitles.filter { item ->
        (typeFilter == null || item.type == typeFilter) &&
            (genreFilter == null || genreFilter in item.genres) &&
            (yearFilter == null || item.year >= yearFilter!!) &&
            (languageFilter == null || item.language == languageFilter) &&
            item.rating >= minRating &&
            (animeKind == null ||
                (animeKind == "Dubbed" && item.dubbed) ||
                (animeKind == "Subbed" && item.subbed)) &&
            (durationFilter == null || when (durationFilter) {
                "Under 30m" -> durationOf(item) in 1..29
                "30-90m" -> durationOf(item) in 30..90
                "90m+" -> durationOf(item) > 90
                else -> true
            }) &&
            (availabilityFilter == null || item.availability == availabilityFilter) &&
            (!playableOnly || item.playable)
    }.let { list ->
        when (sortMode) {
            SortMode.POPULARITY -> list.sortedByDescending { it.popularity }
            SortMode.RATING -> list.sortedByDescending { it.rating }
            SortMode.YEAR -> list.sortedByDescending { it.year }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(stringResource(R.string.explore_title), color = R2.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.explore_subtitle), color = R2.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(3.dp))
                MetaText(
                    "Region: ${Regions.label(state.region)} (${state.region}) • " +
                        "age cap ${state.activeProfile.ageCapLabel}",
                    color = R2.TextMuted, size = 11
                )
            }

            // Type selector
            ChipRow {
                GlassChip("All", typeFilter == null && animeKind == null, { typeFilter = null; animeKind = null })
                GlassChip("Movies", typeFilter == ContentType.MOVIE, { typeFilter = ContentType.MOVIE; animeKind = null })
                GlassChip("Anime", typeFilter == ContentType.ANIME && animeKind == null, { typeFilter = ContentType.ANIME; animeKind = null })
                GlassChip("Series", typeFilter == ContentType.SERIES, { typeFilter = ContentType.SERIES; animeKind = null })
                GlassChip("Dubbed Anime", animeKind == "Dubbed", { typeFilter = ContentType.ANIME; animeKind = "Dubbed" })
                GlassChip("Subbed Anime", animeKind == "Subbed", { typeFilter = ContentType.ANIME; animeKind = "Subbed" })
            }
            Spacer(Modifier.height(10.dp))
            // Genre selector
            ChipRow {
                GlassChip("All Genres", genreFilter == null, { genreFilter = null })
                state.genres.forEach { g ->
                    GlassChip(g, genreFilter == g, { genreFilter = if (genreFilter == g) null else g })
                }
            }
            Spacer(Modifier.height(10.dp))
            // Year / language / rating / sort
            ChipRow {
                GlassChip("Any Year", yearFilter == null, { yearFilter = null })
                GlassChip("2025", yearFilter == 2025, { yearFilter = 2025 })
                GlassChip("2024+", yearFilter == 2024, { yearFilter = 2024 })
                GlassChip("2023+", yearFilter == 2023, { yearFilter = 2023 })
                Catalog.languages.forEach { lang ->
                    GlassChip(lang, languageFilter == lang, {
                        languageFilter = if (languageFilter == lang) null else lang
                    })
                }
            }
            Spacer(Modifier.height(10.dp))
            ChipRow {
                GlassChip("Any Rating", minRating == 0.0, { minRating = 0.0 })
                GlassChip("8.5+", minRating == 8.5, { minRating = 8.5 })
                GlassChip("9.0+", minRating == 9.0, { minRating = 9.0 })
                SortMode.values().forEach { mode ->
                    GlassChip("Sort: ${mode.label}", sortMode == mode, { sortMode = mode })
                }
            }
            Spacer(Modifier.height(10.dp))
            // Stage 13: duration + availability filters
            ChipRow {
                GlassChip("Any Duration", durationFilter == null, { durationFilter = null })
                listOf("Under 30m", "30-90m", "90m+").forEach { d ->
                    GlassChip(d, durationFilter == d, {
                        durationFilter = if (durationFilter == d) null else d
                    })
                }
                GlassChip("Playable Now", playableOnly, { playableOnly = !playableOnly })
                Availability.values().forEach { availability ->
                    GlassChip(
                        availability.label,
                        availabilityFilter == availability,
                        {
                            availabilityFilter =
                                if (availabilityFilter == availability) null else availability
                        }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        item { MetadataSourcesPanel(state = state, onOpen = onOpen) }

        if (filtersActive) {
            item {
                SectionHeader("${results.size} result${if (results.size == 1) "" else "s"}")
                if (results.isEmpty()) {
                    EmptyState(
                        "Nothing matches those filters",
                        "Try removing a genre or lowering the minimum rating."
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
            items(results.chunked(3)) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowItems.forEach { item ->
                        PosterCard(
                            item,
                            onClick = { onOpen(item) },
                            width = 104,
                            onLongClick = { cardActionsFor = item }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        } else {
            item {
                val movies = state.visibleTitles.filter { it.type == ContentType.MOVIE }
                val anime = state.visibleTitles.filter { it.type == ContentType.ANIME }
                Text(
                    "MOVIES", color = R2.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp, modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(14.dp))
                PosterRail("Latest Movies", movies.sortedByDescending { it.year }, onOpen)
                PosterRail("Trending Movies", movies.sortedByDescending { it.popularity }, onOpen)
                PosterRail("Popular Movies", movies.sortedByDescending { it.popularity }.reversed(), onOpen)
                PosterRail("Top Rated Movies", movies.sortedByDescending { it.rating }, onOpen)
                listOf("Action", "Adventure", "Comedy", "Horror", "Thriller", "Romance", "Sci-Fi", "Animation")
                    .forEach { genre ->
                        PosterRail(
                            genre,
                            state.visibleTitles.filter { genre in it.genres }.sortedByDescending { it.popularity },
                            onOpen
                        )
                    }

                Text(
                    "ANIME", color = R2.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp, modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(14.dp))
                PosterRail("Trending Anime", anime.sortedByDescending { it.popularity }, onOpen)
                PosterRail("Popular Anime", anime.sortedByDescending { it.rating }, onOpen)
                PosterRail("Recently Updated", anime.sortedBy { it.addedDaysAgo }, onOpen)
                PosterRail("New Episodes", anime.filter { it.addedDaysAgo <= 7 }, onOpen)
                PosterRail("Top Rated Anime", anime.sortedByDescending { it.rating }, onOpen)
                PosterRail(
                    "Dubbed Anime", anime.filter { it.dubbed }, onOpen,
                    onLongPress = { cardActionsFor = it }
                )
                PosterRail(
                    "Subbed Anime", anime.filter { it.subbed }, onOpen,
                    onLongPress = { cardActionsFor = it }
                )
            }
        }
    }

    cardActionsFor?.let { item ->
        CardActionSheet(
            item = item,
            state = state,
            onDismiss = { cardActionsFor = null },
            onOpen = { cardActionsFor = null; onOpen(it) }
        )
    }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

// ---------------------------------------------------------------------------
// SEARCH
// ---------------------------------------------------------------------------

@Composable
fun SearchScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var genreFilter by remember { mutableStateOf<String?>(null) }
    // Stage 10: natural-language parsing with removable interpreted chips.
    var parsedOverride by remember { mutableStateOf<ParsedQuery?>(null) }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }
    var showAskR2 by remember { mutableStateOf(false) }

    // Stage 13 voice search (Android SpeechRecognizer, graceful fallback).
    val context = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }
    DisposableEffect(recognizer) {
        onDispose { runCatching { recognizer?.destroy() } }
    }
    fun startListening() {
        val rec = recognizer
        if (rec == null) {
            voiceNotice = "Voice search is not available on this device."
            return
        }
        voiceNotice = null
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                voiceNotice = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        "Could not understand that — try again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission is needed for voice search."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Voice search needs a network connection on this device."
                    else -> "Voice search stopped (error $error)."
                }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val matches = results?.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                )
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                if (spoken.isNotEmpty()) {
                    query = spoken
                    parsedOverride = null
                    state.addRecentSearch(spoken)
                } else {
                    voiceNotice = "Could not understand that — try again."
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.appLanguage)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a title, genre or mood")
        }
        runCatching { rec.startListening(intent) }
            .onFailure {
                listening = false
                voiceNotice = "Voice search could not start on this device."
            }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else voiceNotice = "Microphone permission is needed for voice search."
    }

    val parsed = parsedOverride ?: QueryParser.parse(query, state.genres)
    val results = SmartSearch.search(state.visibleTitles, parsed)
        .filter { genreFilter == null || genreFilter in it.genres }
    val suggestions = if (query.isNotBlank()) {
        SmartSearch.suggestions(state.visibleTitles, query)
            .filterNot { it.equals(query.trim(), ignoreCase = true) }
    } else {
        emptyList()
    }

    val trendingSearches = listOf(
        "Neon Ronin", "sad anime hindi dubbed", "top rated series",
        "Horror", "funny movie under 2 hours", "Sci-Fi", "Moonfall City"
    )

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.search_title), color = R2.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        MetaText(
                            "Try \"sad anime hindi dubbed\" or \"action series 2024 top rated\"",
                            color = R2.TextMuted, size = 12
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Filled.Mic,
                        contentDescription = if (listening) {
                            "Listening... tap to stop"
                        } else "Voice search",
                        filled = listening,
                        onClick = {
                            if (listening) {
                                recognizer?.stopListening()
                                listening = false
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                    Spacer(Modifier.width(10.dp))
                    GlassIconButton(
                        icon = Icons.Filled.AutoAwesome,
                        contentDescription = "Ask R2",
                        onClick = { showAskR2 = true }
                    )
                }
                if (listening) {
                    Spacer(Modifier.height(8.dp))
                    MetaText("Listening... speak now.", color = R2.TextPrimary, size = 13)
                }
                voiceNotice?.let { notice ->
                    Spacer(Modifier.height(8.dp))
                    Text(notice, color = Color(0xFFFFD479), fontSize = 12.sp, lineHeight = 17.sp)
                }
                Spacer(Modifier.height(16.dp))
                // Large glass search field
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(R2.GlassStrong)
                        .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(stringResource(R.string.search_hint), color = R2.TextMuted, fontSize = 15.sp)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                parsedOverride = null
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = R2.TextPrimary, fontSize = 15.sp),
                            cursorBrush = SolidColor(R2.Accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Filled.Close, contentDescription = "Clear search",
                            tint = R2.TextSecondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    state.addRecentSearch(query)
                                    query = ""
                                    parsedOverride = null
                                }
                        )
                    }
                }
            }

            // Interpreted natural-language filters (removable)
            if (parsed.filters.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    MetaText("Understood as — tap a chip to remove it:", color = R2.TextMuted, size = 11)
                    Spacer(Modifier.height(8.dp))
                }
                ChipRow {
                    parsed.filters.forEach { filter ->
                        GlassChip(
                            text = filter.label + "  x",
                            selected = true,
                            onClick = { parsedOverride = parsed.without(filter.kind) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Live suggestions while typing
            if (suggestions.isNotEmpty()) {
                ChipRow {
                    suggestions.forEach { suggestion ->
                        GlassChip(suggestion, false, {
                            query = suggestion
                            parsedOverride = null
                        })
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            ChipRow {
                GlassChip("All Genres", genreFilter == null, { genreFilter = null })
                state.genres.forEach { g ->
                    GlassChip(g, genreFilter == g, { genreFilter = if (genreFilter == g) null else g })
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        if (query.isBlank() && genreFilter == null) {
            if (state.recentSearches.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.search_recent), color = R2.TextPrimary, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                        )
                        Text(
                            "Clear", color = R2.TextSecondary, fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { state.clearRecentSearches() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ChipRow {
                        state.recentSearches.forEach { recent ->
                            GlassChip(recent, false, { query = recent; parsedOverride = null })
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.search_trending), color = R2.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    trendingSearches.forEach { t ->
                        GlassChip(t, false, { query = t; parsedOverride = null })
                    }
                }
                Spacer(Modifier.height(26.dp))
                PosterRail(
                    "Trending Now",
                    state.visibleTitles.sortedByDescending { it.popularity }.take(10),
                    onOpen,
                    onLongPress = { cardActionsFor = it }
                )
            }
        } else {
            item {
                SectionHeader("${results.size} result${if (results.size == 1) "" else "s"}")
                if (results.isEmpty()) {
                    EmptyState(
                        "No matches for \"$query\"",
                        "Spelling is forgiving here — try fewer words, a genre, " +
                            "or ask Ask R2 (sparkle button) for a recommendation."
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
            items(results.chunked(3)) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowItems.forEach { item ->
                        PosterCard(
                            item,
                            onClick = {
                                state.addRecentSearch(query)
                                onOpen(item)
                            },
                            width = 104,
                            onLongClick = { cardActionsFor = item }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    cardActionsFor?.let { item ->
        CardActionSheet(
            item = item,
            state = state,
            onDismiss = { cardActionsFor = null },
            onOpen = { cardActionsFor = null; onOpen(it) }
        )
    }
    if (showAskR2) {
        AskR2Sheet(
            state = state,
            onDismiss = { showAskR2 = false },
            onOpen = onOpen
        )
    }
    }
}

/**
 * Stage 4 metadata sources. AniList is live (public GraphQL, no key);
 * TMDB activates when a key is configured. Results are METADATA ONLY —
 * opening one never implies a licensed stream exists.
 */
@Composable
private fun MetadataSourcesPanel(state: AppState, onOpen: (TitleItem) -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<TitleItem>>(emptyList()) }
    var sourceLabel by remember { mutableStateOf("") }

    fun load(label: String, block: suspend () -> List<TitleItem>) {
        loading = true
        error = null
        scope.launch {
            runCatching { block() }
                .onSuccess { items ->
                    results = items
                    sourceLabel = label
                    state.registerTransient(items)
                }
                .onFailure { error = it.message ?: "Metadata request failed" }
            loading = false
        }
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Metadata Sources", color = R2.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "AniList: live anime metadata (no key needed). " +
                        "TMDB: ${BackendConfig.tmdbStatus}" +
                        if (BackendConfig.tmdbConfigured) "." else " — add a TMDB API key to enable movie/TV metadata."
                )
                Spacer(Modifier.height(4.dp))
                MetaText(
                    "Metadata only — a poster here never means licensed video is available.",
                    color = R2.TextMuted
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (loading) "Loading..." else "AniList Trending",
                        onClick = {
                            if (!loading) load("AniList Trending Anime") {
                                AniListClient.trendingAnime(state.metadataCache)
                            }
                        }
                    )
                    GlassButton(
                        text = "TMDB Trending",
                        onClick = {
                            if (!loading) load("TMDB Trending") {
                                TmdbClient.trending(state.metadataCache)
                            }
                        }
                    )
                }
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
    }
    if (results.isNotEmpty()) {
        PosterRail(sourceLabel, results, onOpen)
    }
}
