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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// HOME
// ---------------------------------------------------------------------------

private enum class HomeTab { EPISODES, SEASONS, MOVIES }

@Composable
fun HomeScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onExplore: () -> Unit
) {
    // visibleTitles re-filters the catalog on every read; cache it against
    // the inputs that can actually change it so recompositions stay cheap
    // and downstream remember() keys are stable.
    val titles = remember(
        state.catalogTitles, state.profiles, state.activeProfileId, state.region
    ) { state.visibleTitles }

    // Preview segmented tabs: Episodes = episodic titles, Seasons =
    // multi-season episodic titles, Movies = films. Hero + rails follow.
    var homeTab by rememberSaveable { mutableStateOf(HomeTab.EPISODES) }
    val tabTitles = remember(titles, homeTab) {
        when (homeTab) {
            HomeTab.EPISODES -> titles.filter { it.isEpisodic }
            HomeTab.SEASONS -> titles.filter { it.isEpisodic && it.seasons >= 2 }
                .ifEmpty { titles.filter { it.isEpisodic } }
            HomeTab.MOVIES -> titles.filter { it.type == ContentType.MOVIE }
        }
    }
    val featuredPool = remember(tabTitles) {
        val flagged = tabTitles.filter { it.featured }
        (flagged + tabTitles.sortedByDescending { it.popularity })
            .distinctBy { it.id }.take(3)
    }
    var featuredIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeFeaturedIndex =
        if (featuredPool.isEmpty()) 0 else featuredIndex.coerceIn(0, featuredPool.lastIndex)
    val featured = featuredPool.getOrNull(safeFeaturedIndex)

    // Stage 14 global config: featured rotation (admin-controlled).
    LaunchedEffect(
        state.featuredRotationOn, state.reducedMotion,
        featuredPool.size, featuredIndex
    ) {
        if (state.featuredRotationOn && !state.reducedMotion && featuredPool.size > 1) {
            while (true) {
                delay(7000)
                featuredIndex = (featuredIndex + 1) % featuredPool.size
            }
        }
    }

    val continueWatching = remember(titles, state.progress) {
        val byId = titles.associateBy { it.id }
        state.progress.values
            .sortedByDescending { it.updatedAt }
            .mapNotNull { p -> byId[p.titleId]?.let { it to p } }
    }
    val recentlyWatched = remember(tabTitles, state.history) {
        val byId = tabTitles.associateBy { it.id }
        state.history.mapNotNull { byId[it.titleId] }.distinctBy { it.id }
    }
    // Rail data is derived once per input change, not on every recomposition
    // (the recommendation engine is the expensive part).
    val sectionRails = remember(
        tabTitles, state.homeSectionOrder, state.homeSectionsEnabled,
        state.personalizedRows, state.likes, state.notInterested,
        state.favorites, state.myList, state.history, state.language,
        state.recResetAt, recentlyWatched
    ) {
        val tabIds = tabTitles.map { it.id }.toSet()
        state.homeSectionOrder
            .filter { it in state.homeSectionsEnabled }
            .mapNotNull { section ->
                when (section) {
                    HomeSection.TRENDING_MOVIES -> Triple(
                        section,
                        tabTitles.filter { it.type == ContentType.MOVIE }
                            .sortedByDescending { it.popularity },
                        null
                    )
                    HomeSection.POPULAR_ANIME -> Triple(
                        section,
                        tabTitles.filter { it.type == ContentType.ANIME }
                            .sortedByDescending { it.popularity },
                        null
                    )
                    HomeSection.RECENTLY_ADDED -> Triple(
                        section, tabTitles.sortedBy { it.addedDaysAgo }.take(10), null
                    )
                    HomeSection.POPULAR_SERIES -> Triple(
                        section,
                        tabTitles.filter { it.type == ContentType.SERIES }
                            .sortedByDescending { it.popularity },
                        null
                    )
                    HomeSection.TOP_RATED -> Triple(
                        section, tabTitles.sortedByDescending { it.rating }.take(10), null
                    )
                    HomeSection.RECOMMENDED -> if (state.personalizedRows) {
                        Triple(
                            section,
                            RecommendationEngine.recommended(state)
                                .filter { it.id in tabIds },
                            null
                        )
                    } else null
                    HomeSection.BECAUSE_YOU_WATCHED -> {
                        val because = RecommendationEngine.becauseYouWatched(state)
                        because?.let {
                            Triple(
                                section,
                                it.second.filter { item -> item.id in tabIds },
                                it.first.title
                            )
                        }
                    }
                    HomeSection.RECENTLY_WATCHED -> if (recentlyWatched.isNotEmpty()) {
                        Triple(section, recentlyWatched, null)
                    } else null
                }
            }
            .map { (section, items, anchor) ->
                Triple(section, items.distinctBy { it.id }, anchor)
            }
    }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }
    var showAskR2 by remember { mutableStateOf(false) }

    val homeListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // Preview look: the whole screen lives inside one big rounded glass
    // panel floating over the cinematic background; the dock overlaps it.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x1FFFFFFF), Color(0x0DFFFFFF), Color(0x08FFFFFF))
                )
            )
            .border(1.dp, R2.GlassBorder, RoundedCornerShape(28.dp))
    ) {
    LazyColumn(
        state = homeListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item(key = "header") {
            // Logo row: serif wordmark + tagline, bell + avatar circles.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "R2 PRO", color = R2.TextPrimary, fontSize = 20.sp,
                        fontFamily = R2.DisplayFont, fontWeight = FontWeight.SemiBold,
                        letterSpacing = 4.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "YOUR CINEMA · YOUR WORLD", color = R2.TextMuted,
                        fontSize = 8.5.sp, letterSpacing = 2.5.sp
                    )
                }
                GlassIconButton(
                    icon = Icons.Filled.Notifications,
                    contentDescription = "Notifications",
                    onClick = onNotifications,
                    badge = state.unreadNotificationCount > 0
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.clickable { onProfile() }) {
                    GlassAvatar(state.activeProfile.name, size = 42.dp, seed = state.avatarSeed)
                }
            }
            Spacer(Modifier.height(18.dp))
            // Greeting + subtitle, Ask R2 pill on the right.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.home_greeting, state.activeProfile.name),
                        color = R2.TextPrimary, fontSize = 23.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(R.string.home_subtitle),
                        color = R2.TextSecondary, fontSize = 13.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(R2.GlassStrong)
                        .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                        .clickable { showAskR2 = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Ask R2", color = R2.TextPrimary, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // Segmented pill tabs (Episodes | Seasons | Movies).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x14FFFFFF))
                    .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    HomeTab.EPISODES to R.string.home_tab_episodes,
                    HomeTab.SEASONS to R.string.home_tab_seasons,
                    HomeTab.MOVIES to R.string.home_tab_movies
                ).forEach { (tab, labelRes) ->
                    val selected = homeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) Color(0x2EFFFFFF) else Color.Transparent
                            )
                            .clickable {
                                homeTab = tab
                                featuredIndex = 0
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(labelRes),
                            color = if (selected) R2.TextPrimary else R2.TextMuted,
                            fontSize = 13.sp,
                            fontWeight = if (selected) {
                                FontWeight.SemiBold
                            } else FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (state.maintenanceBannerOn && state.maintenanceBanner.isNotBlank()) {
            item(key = "maintenance") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    cornerRadius = 18.dp,
                    strong = true
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Info, contentDescription = null,
                            tint = Color(0xFFFFD479), modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            state.maintenanceBanner, color = R2.TextPrimary,
                            fontSize = 12.5.sp, lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        if (featured != null) item(key = "featured") {
            // Hero card: full-bleed artwork, all text overlaid on the image
            // over a bottom gradient — exactly like the preview.
            val heroProgress = state.progressFor(featured.id)
            val heroEpisode = if (featured.isEpisodic) {
                val epNumber = heroProgress?.episodeNumber ?: 1
                featured.episodes.firstOrNull { it.number == epNumber }
                    ?: featured.episodes.firstOrNull()
            } else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .aspectRatio(0.84f)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, R2.GlassBorder, RoundedCornerShape(24.dp))
                    .clickable { onOpen(featured) }
            ) {
                TitleArtwork(
                    featured,
                    modifier = Modifier.fillMaxSize(),
                    showTitle = false,
                    cornerRadius = 24,
                    preferBackdrop = true
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color(0xB3050609),
                                    Color(0xF2050609)
                                )
                            )
                        )
                )
                AvailabilityBadge(
                    featured.availability,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (featured.isEpisodic) "NEW SEASON" else "FEATURED",
                            color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.Star, contentDescription = null,
                            tint = Color(0xFFFFD479), modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "${featured.rating}", color = Color.White,
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        featured.title, color = R2.TextPrimary, fontSize = 30.sp,
                        fontFamily = R2.DisplayFont, fontWeight = FontWeight.SemiBold,
                        lineHeight = 34.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        if (heroEpisode != null) {
                            "S${heroEpisode.season} E${heroEpisode.number} · " +
                                "${heroEpisode.title} · ${featured.year} · " +
                                featured.genres.firstOrNull().orEmpty()
                        } else {
                            "${featured.year} · ${featured.runtimeLabel} · " +
                                featured.genres.joinToString(" / ")
                        },
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        featured.description,
                        color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp,
                        lineHeight = 18.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Round glass play button.
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0x33000000))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clickable {
                                    if (featured.playable) {
                                        val ep = heroProgress?.episodeNumber
                                            ?: if (featured.isEpisodic) 1 else 0
                                        onPlay(featured, ep)
                                    } else onOpen(featured)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Play ${featured.title}",
                                tint = Color.White, modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x33000000))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .clickable { onOpen(featured) }
                                .padding(horizontal = 18.dp, vertical = 13.dp)
                        ) {
                            Text(
                                stringResource(R.string.home_more_info),
                                color = Color.White, fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        // Page dots, right side like the preview.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            featuredPool.forEachIndexed { i, _ ->
                                Box(
                                    modifier = Modifier
                                        .clickable { featuredIndex = i }
                                        .padding(vertical = 8.dp, horizontal = 1.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(4.dp)
                                            .width(if (i == safeFeaturedIndex) 18.dp else 5.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (i == safeFeaturedIndex) Color.White
                                                else Color.White.copy(alpha = 0.35f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                    if (!featured.playable) {
                        featured.playBlockedReason?.let { reason ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                reason, color = Color(0xFFFFD479), fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continue") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.home_continue_watching),
                        color = R2.TextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(
                            R.string.home_in_progress, continueWatching.size
                        ),
                        color = R2.TextMuted, fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                Spacer(Modifier.height(22.dp))
            }
        }

        item(key = "sections") {
            sectionRails.forEach { (section, railItems, anchorTitle) ->
                when (section) {
                    HomeSection.TRENDING_MOVIES -> PosterRail(
                        stringResource(R.string.home_trending_movies),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.POPULAR_ANIME -> PosterRail(
                        stringResource(R.string.home_popular_anime),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.RECENTLY_ADDED -> PosterRail(
                        stringResource(R.string.home_recently_added),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.POPULAR_SERIES -> PosterRail(
                        stringResource(R.string.home_popular_series),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.TOP_RATED -> PosterRail(
                        stringResource(R.string.home_top_rated),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.RECOMMENDED -> PosterRail(
                        stringResource(R.string.home_recommended),
                        railItems, onOpen, onSeeAll = onExplore,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.BECAUSE_YOU_WATCHED -> PosterRail(
                        "Because you watched ${anchorTitle ?: ""}",
                        railItems, onOpen,
                        onLongPress = { cardActionsFor = it }
                    )
                    HomeSection.RECENTLY_WATCHED -> PosterRail(
                        stringResource(R.string.home_recently_watched),
                        railItems, onOpen,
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
            onOpen = { showAskR2 = false; onOpen(it) }
        )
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
    onOpen: (TitleItem) -> Unit,
    onSearch: () -> Unit = {}
) {
    var typeFilter by rememberSaveable { mutableStateOf<ContentType?>(null) }
    var genreFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var yearFilter by rememberSaveable { mutableStateOf<Int?>(null) } // minimum year
    var languageFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var minRating by rememberSaveable { mutableStateOf(0.0) }
    var sortMode by rememberSaveable { mutableStateOf(SortMode.POPULARITY) }
    var animeKind by rememberSaveable { mutableStateOf<String?>(null) } // Dubbed / Subbed
    // Stage 13 advanced filters
    var durationFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var availabilityFilter by rememberSaveable { mutableStateOf<Availability?>(null) }
    var playableOnly by rememberSaveable { mutableStateOf(false) }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }

    val filtersActive = typeFilter != null || genreFilter != null || yearFilter != null ||
        languageFilter != null || minRating > 0.0 || animeKind != null ||
        durationFilter != null || availabilityFilter != null || playableOnly ||
        sortMode != SortMode.POPULARITY

    fun durationOf(item: TitleItem): Int =
        item.runtimeMin ?: item.episodes.firstOrNull()?.durationMin ?: 0

    val titles = remember(
        state.catalogTitles, state.profiles, state.activeProfileId, state.region
    ) { state.visibleTitles }
    val results = remember(
        titles, typeFilter, genreFilter, yearFilter, languageFilter,
        minRating, animeKind, durationFilter, availabilityFilter,
        playableOnly, sortMode
    ) {
        titles.filter { item ->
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
    }
    val resultRows = remember(results) { results.chunked(3) }
    // Unfiltered rails, derived once instead of on every recomposition.
    // (rail title, items, long-press actions enabled)
    val exploreRails = remember(titles) {
        val movies = titles.filter { it.type == ContentType.MOVIE }
        val anime = titles.filter { it.type == ContentType.ANIME }
        fun rail(
            title: String, items: List<TitleItem>, longPress: Boolean = false
        ) = Triple(title, items.distinctBy { it.id }, longPress)
        val movieRails = listOf(
            rail("Latest Movies", movies.sortedByDescending { it.year }),
            rail("Trending Movies", movies.sortedByDescending { it.popularity }),
            rail("Popular Movies", movies.sortedByDescending { it.popularity }),
            rail("Top Rated Movies", movies.sortedByDescending { it.rating })
        ) + listOf(
            "Action", "Adventure", "Comedy", "Horror",
            "Thriller", "Romance", "Sci-Fi", "Animation"
        ).map { genre ->
            rail(
                genre,
                titles.filter { genre in it.genres }
                    .sortedByDescending { it.popularity }
            )
        }
        val animeRails = listOf(
            rail("Trending Anime", anime.sortedByDescending { it.popularity }),
            rail("Popular Anime", anime.sortedByDescending { it.rating }),
            rail("Recently Updated", anime.sortedBy { it.addedDaysAgo }),
            rail("New Episodes", anime.filter { it.addedDaysAgo <= 7 }),
            rail("Top Rated Anime", anime.sortedByDescending { it.rating }),
            rail("Dubbed Anime", anime.filter { it.dubbed }, longPress = true),
            rail("Subbed Anime", anime.filter { it.subbed }, longPress = true)
        )
        movieRails to animeRails
    }

    val exploreListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // 3 posters + 40dp page padding + 2x14dp gaps must fit narrow phones.
    val gridCardWidth = ((maxWidth - 68.dp) / 3).coerceAtMost(104.dp)
    LazyColumn(
        state = exploreListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item(key = "filters") {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    stringResource(R.string.explore_title), color = R2.TextPrimary,
                    fontSize = 22.sp, fontFamily = R2.DisplayFont,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(stringResource(R.string.explore_subtitle), color = R2.TextSecondary, fontSize = 12.5.sp)
                Spacer(Modifier.height(3.dp))
                MetaText(
                    "Region: ${Regions.label(state.region)} (${state.region}) • " +
                        "age cap ${state.activeProfile.ageCapLabel}",
                    color = R2.TextMuted, size = 11
                )
                Spacer(Modifier.height(14.dp))
                // Search entry (the dock is 4 items now; search opens from here).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(R2.GlassStrong)
                        .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                        .clickable { onSearch() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Search, contentDescription = null,
                        tint = R2.TextSecondary, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        stringResource(R.string.search_hint),
                        color = R2.TextMuted, fontSize = 13.5.sp
                    )
                }
            }

            // Type selector
            ChipRow("explore-type") {
                GlassChip("All", typeFilter == null && animeKind == null, { typeFilter = null; animeKind = null })
                GlassChip("Movies", typeFilter == ContentType.MOVIE, { typeFilter = ContentType.MOVIE; animeKind = null })
                GlassChip("Anime", typeFilter == ContentType.ANIME && animeKind == null, { typeFilter = ContentType.ANIME; animeKind = null })
                GlassChip("Series", typeFilter == ContentType.SERIES, { typeFilter = ContentType.SERIES; animeKind = null })
                GlassChip("Dubbed Anime", animeKind == "Dubbed", { typeFilter = ContentType.ANIME; animeKind = "Dubbed" })
                GlassChip("Subbed Anime", animeKind == "Subbed", { typeFilter = ContentType.ANIME; animeKind = "Subbed" })
            }
            Spacer(Modifier.height(10.dp))
            // Genre selector
            ChipRow("explore-genre") {
                GlassChip("All Genres", genreFilter == null, { genreFilter = null })
                state.genres.forEach { g ->
                    GlassChip(g, genreFilter == g, { genreFilter = if (genreFilter == g) null else g })
                }
            }
            Spacer(Modifier.height(10.dp))
            // Year / language / rating / sort
            ChipRow("explore-year") {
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
            ChipRow("explore-rating") {
                GlassChip("Any Rating", minRating == 0.0, { minRating = 0.0 })
                GlassChip("8.5+", minRating == 8.5, { minRating = 8.5 })
                GlassChip("9.0+", minRating == 9.0, { minRating = 9.0 })
                SortMode.values().forEach { mode ->
                    GlassChip("Sort: ${mode.label}", sortMode == mode, { sortMode = mode })
                }
            }
            Spacer(Modifier.height(10.dp))
            // Stage 13: duration + availability filters
            ChipRow("explore-duration") {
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

        item(key = "metadata") { MetadataSourcesPanel(state = state, onOpen = onOpen) }

        if (filtersActive) {
            item(key = "results-header") {
                SectionHeader("${results.size} result${if (results.size == 1) "" else "s"}")
                if (results.isEmpty()) {
                    EmptyState(
                        "Nothing matches those filters",
                        "Try removing a genre or lowering the minimum rating."
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
            items(resultRows, key = { it.first().id }) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { item ->
                        PosterCard(
                            item,
                            onClick = { onOpen(item) },
                            width = gridCardWidth.value.toInt(),
                            onLongClick = { cardActionsFor = item }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        } else {
            item(key = "rails") {
                val (movieRails, animeRails) = exploreRails
                Text(
                    "MOVIES", color = R2.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp, modifier = Modifier.padding(horizontal = 18.dp)
                )
                Spacer(Modifier.height(14.dp))
                movieRails.forEach { (title, railItems, _) ->
                    PosterRail(title, railItems, onOpen)
                }
                Text(
                    "ANIME", color = R2.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp, modifier = Modifier.padding(horizontal = 18.dp)
                )
                Spacer(Modifier.height(14.dp))
                animeRails.forEach { (title, railItems, longPress) ->
                    PosterRail(
                        title, railItems, onOpen,
                        onLongPress = if (longPress) {
                            { cardActionsFor = it }
                        } else null
                    )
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
    }
}

@Composable
private fun ChipRow(rowKey: String, content: @Composable () -> Unit) {
    key(rowKey) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) { content() }
    }
}

// ---------------------------------------------------------------------------
// SEARCH
// ---------------------------------------------------------------------------

private val trendingSearches = listOf(
    "Neon Ronin", "sad anime hindi dubbed", "top rated series",
    "Horror", "funny movie under 2 hours", "Sci-Fi", "Moonfall City"
)

@Composable
fun SearchScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var genreFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // Stage 10: natural-language parsing with removable interpreted chips.
    var parsedOverride by remember { mutableStateOf<ParsedQuery?>(null) }
    var cardActionsFor by remember { mutableStateOf<TitleItem?>(null) }
    var showAskR2 by remember { mutableStateOf(false) }

    // Stage 13 voice search (Android SpeechRecognizer, graceful fallback).
    val context = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var voiceBusy by remember { mutableStateOf(false) }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    val recognizer = remember {
        runCatching {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            } else null
        }.getOrNull()
    }
    DisposableEffect(recognizer) {
        onDispose {
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
        }
    }
    LaunchedEffect(voiceBusy) {
        if (voiceBusy) {
            delay(20_000)
            // Recognizer never called back: unwedge the mic button.
            runCatching { recognizer?.cancel() }
            listening = false
            voiceBusy = false
        }
    }
    fun startListening() {
        val rec = recognizer
        if (rec == null) {
            voiceNotice = "Voice search is not available on this device."
            return
        }
        voiceNotice = null
        voiceBusy = true
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                voiceBusy = false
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
                voiceBusy = false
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
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                if (state.appLanguage == "hi") "hi-IN" else "en-IN"
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a title, genre or mood")
        }
        runCatching { rec.startListening(intent) }
            .onFailure {
                listening = false
                voiceBusy = false
                voiceNotice = "Voice search could not start on this device."
            }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            voiceBusy = false
            voiceNotice = "Microphone permission is needed for voice search. " +
                "If you denied it permanently, enable it in system Settings > Apps > R2 PRO."
        }
    }

    val titles = remember(
        state.catalogTitles, state.profiles, state.activeProfileId, state.region
    ) { state.visibleTitles }
    val parsed = remember(query, parsedOverride, state.genres) {
        parsedOverride ?: QueryParser.parse(query, state.genres)
    }
    val results = remember(titles, parsed, genreFilter) {
        SmartSearch.search(titles, parsed)
            .filter { genreFilter == null || genreFilter in it.genres }
            .distinctBy { it.id }
    }
    val resultRows = remember(results) { results.chunked(3) }
    val suggestions = remember(titles, query) {
        if (query.isNotBlank()) {
            SmartSearch.suggestions(titles, query)
                .filterNot { it.equals(query.trim(), ignoreCase = true) }
                .distinct()
        } else {
            emptyList()
        }
    }
    val trendingRail = remember(titles) {
        titles.sortedByDescending { it.popularity }.take(10)
    }

    val searchListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val gridCardWidth = ((maxWidth - 68.dp) / 3).coerceAtMost(104.dp)
    LazyColumn(
        state = searchListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item(key = "search-header") {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.search_title), color = R2.TextPrimary, fontSize = 22.sp, fontFamily = R2.DisplayFont, fontWeight = FontWeight.SemiBold)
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
                            when {
                                listening -> {
                                    recognizer?.stopListening()
                                    listening = false
                                }
                                voiceBusy -> Unit // start already in flight
                                recognizer == null -> startListening()
                                else -> {
                                    voiceBusy = true
                                    micPermissionLauncher.launch(
                                        Manifest.permission.RECORD_AUDIO
                                    )
                                }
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(stringResource(R.string.search_hint), color = R2.TextMuted, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it.take(200)
                                parsedOverride = null
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { state.addRecentSearch(query) }
                            ),
                            textStyle = TextStyle(color = R2.TextPrimary, fontSize = 14.sp),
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
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    MetaText("Understood as — tap a chip to remove it:", color = R2.TextMuted, size = 11)
                    Spacer(Modifier.height(8.dp))
                }
                ChipRow("search-parsed") {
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
                ChipRow("search-suggestions") {
                    suggestions.forEach { suggestion ->
                        GlassChip(suggestion, false, {
                            query = suggestion
                            parsedOverride = null
                        })
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            ChipRow("search-genre") {
                GlassChip("All Genres", genreFilter == null, { genreFilter = null })
                state.genres.forEach { g ->
                    GlassChip(g, genreFilter == g, { genreFilter = if (genreFilter == g) null else g })
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        if (query.isBlank() && genreFilter == null) {
            if (state.recentSearches.isNotEmpty()) {
                item(key = "recent") {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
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
                    ChipRow("search-recent") {
                        state.recentSearches.forEach { recent ->
                            GlassChip(recent, false, { query = recent; parsedOverride = null })
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }
            item(key = "trending") {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.search_trending), color = R2.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                ChipRow("search-trending") {
                    trendingSearches.forEach { t ->
                        GlassChip(t, false, { query = t; parsedOverride = null })
                    }
                }
                Spacer(Modifier.height(26.dp))
                PosterRail(
                    "Trending Now",
                    trendingRail,
                    onOpen,
                    onLongPress = { cardActionsFor = it }
                )
            }
        } else {
            item(key = "results-header") {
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
            items(resultRows, key = { it.first().id }) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { item ->
                        PosterCard(
                            item,
                            onClick = {
                                state.addRecentSearch(query)
                                onOpen(item)
                            },
                            width = gridCardWidth.value.toInt(),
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
            onOpen = { showAskR2 = false; onOpen(it) }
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

    var loadGeneration by remember { mutableIntStateOf(0) }
    fun load(label: String, block: suspend () -> List<TitleItem>) {
        if (loading) return
        loading = true
        error = null
        val generation = ++loadGeneration
        scope.launch {
            try {
                val items = block().distinctBy { it.id }
                if (generation == loadGeneration) {
                    results = items
                    sourceLabel = label
                    state.registerTransient(items)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == loadGeneration) {
                    error = e.message ?: "Metadata request failed"
                }
            } finally {
                if (generation == loadGeneration) loading = false
            }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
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
                            load("AniList Trending Anime") {
                                AniListClient.trendingAnime(state.metadataCache)
                            }
                        }
                    )
                    GlassButton(
                        text = if (loading) "Loading..." else "TMDB Trending",
                        onClick = {
                            load("TMDB Trending") {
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
