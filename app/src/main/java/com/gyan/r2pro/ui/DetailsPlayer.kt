package com.gyan.r2pro.ui

import androidx.compose.ui.res.stringResource
import com.gyan.r2pro.R
import com.gyan.r2pro.data.DownloadStatus
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.Regions

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.core.app.PictureInPictureModeChangedInfo
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.Rational
import android.content.pm.ActivityInfo
import android.util.TypedValue
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.TmdbClient
import com.gyan.r2pro.data.PlaybackProviders
import com.gyan.r2pro.data.TitleItem
import java.util.Locale
import androidx.core.util.Consumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

// ---------------------------------------------------------------------------
// DETAILS
// ---------------------------------------------------------------------------

@Composable
fun DetailsScreen(
    item: TitleItem,
    state: AppState,
    onBack: () -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    var currentItem by remember(item.id) { mutableStateOf(item) }
    var showReport by remember(item.id) { mutableStateOf(false) }
    var reportSent by remember(item.id) { mutableStateOf(false) }
    var playNotice by remember(item.id) { mutableStateOf<String?>(null) }
    var episodeNotice by remember(item.id) { mutableStateOf<String?>(null) }
    // Stage 4: enrich TMDB metadata (cast/episodes) when configured.
    LaunchedEffect(item.id) {
        if (item.metadataSource == "TMDB" && item.cast.isEmpty() && TmdbClient.configured) {
            try {
                val enriched = TmdbClient.details(item, state.metadataCache)
                if (isActive) {
                    currentItem = enriched
                    state.registerTransient(listOf(enriched))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Enrichment is best-effort; base metadata stays on screen.
            }
        }
    }
    var season by rememberSaveable(item.id) { mutableIntStateOf(1) }
    val safeSeason = season.coerceIn(1, currentItem.seasons.coerceAtLeast(1))
    val seasonEpisodes = remember(currentItem.episodes, safeSeason) {
        currentItem.episodes.filter { it.season == safeSeason }
    }
    val similarTitles = remember(
        currentItem.id, state.catalogTitles, state.transientTitles,
        state.profiles, state.activeProfileId, state.region
    ) { state.similarTo(currentItem).distinctBy { it.id } }
    val progress = state.progressFor(item.id)
    val resumeEpisode = progress?.episodeNumber ?: if (currentItem.isEpisodic) 1 else 0
    val inList = state.isInMyList(currentItem.id)
    val favorite = state.isFavorite(currentItem.id)

    val detailsListState = rememberSaveable(item.id, saver = LazyListState.Saver) {
        LazyListState()
    }
    LazyColumn(
        state = detailsListState,
        modifier = Modifier.fillMaxSize(),
        // Clear the floating dock, which overlays the bottom of Details.
        contentPadding = PaddingValues(bottom = 108.dp)
    ) {
        item(key = "header") {
            // Preview-style hero: full-bleed artwork, title/meta/actions
            // overlaid on the bottom gradient.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            ) {
                TitleArtwork(
                    currentItem,
                    modifier = Modifier.fillMaxSize(),
                    showTitle = false,
                    cornerRadius = 0,
                    preferBackdrop = true
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x59050609),
                                0.38f to Color.Transparent,
                                0.72f to Color(0x80050609),
                                1f to R2.Bg
                            )
                        )
                )
                GlassIconButton(
                    icon = Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(start = 18.dp, top = 10.dp)
                        .align(Alignment.TopStart),
                    size = 40.dp, iconSize = 19.dp
                )
                if (currentItem.isEpisodic) {
                    Text(
                        text = "NEW SEASON",
                        color = R2.TextPrimary, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(end = 18.dp, top = 16.dp)
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x59000000))
                            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = ("${currentItem.type.label}  •  " +
                            currentItem.availability.label)
                            .uppercase(Locale.US),
                        color = R2.TextSecondary, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        currentItem.title, color = R2.TextPrimary,
                        fontSize = 29.sp, lineHeight = 32.sp,
                        fontFamily = R2.DisplayFont,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Star, contentDescription = null,
                            tint = Color(0xFFFFD479),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        MetaText(
                            "${currentItem.rating}  •  ${currentItem.year}  •  " +
                                "${currentItem.runtimeLabel}  •  " +
                                currentItem.ageRating,
                            color = R2.TextPrimary, size = 12
                        )
                    }
                    if (currentItem.genres.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            currentItem.genres.distinct().joinToString("  •  ") +
                                "  •  Source: ${currentItem.metadataSource}",
                            color = R2.TextSecondary, fontSize = 11.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassIconButton(
                            icon = Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            onClick = {
                                if (currentItem.playable) {
                                    onPlay(currentItem, resumeEpisode)
                                } else {
                                    playNotice = currentItem.playBlockedReason
                                        ?: "Playback is not available for " +
                                            "this title yet."
                                }
                            },
                            size = 52.dp, iconSize = 26.dp,
                            filled = currentItem.playable
                        )
                        GlassButton(
                            text = when {
                                !currentItem.playable -> "Unavailable"
                                progress != null && currentItem.isEpisodic ->
                                    "Continue  •  S1 E${progress.episodeNumber}"
                                progress != null -> "Continue Watching"
                                currentItem.isEpisodic -> "Play S1 E1"
                                else -> "Watch Now"
                            },
                            filled = currentItem.playable,
                            onClick = {
                                if (currentItem.playable) {
                                    onPlay(currentItem, resumeEpisode)
                                } else {
                                    playNotice = currentItem.playBlockedReason
                                        ?: "Playback is not available for " +
                                            "this title yet."
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassIconButton(
                            icon = if (inList) {
                                Icons.Filled.Check
                            } else Icons.Filled.Add,
                            contentDescription = if (inList) {
                                "In My List"
                            } else "Add to My List",
                            onClick = { state.toggleMyList(currentItem.id) },
                            size = 44.dp, iconSize = 20.dp,
                            filled = inList
                        )
                        GlassIconButton(
                            icon = if (favorite) {
                                Icons.Filled.Favorite
                            } else Icons.Filled.FavoriteBorder,
                            contentDescription = if (favorite) {
                                "Favorited"
                            } else "Favorite",
                            onClick = { state.toggleFavorite(currentItem.id) },
                            size = 44.dp, iconSize = 20.dp,
                            filled = favorite
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(16.dp))
                Text(
                    currentItem.description, color = R2.TextSecondary,
                    fontSize = 13.5.sp, lineHeight = 20.sp
                )
                if (!currentItem.playable) {
                    Spacer(Modifier.height(10.dp))
                    MetaText(
                        playNotice ?: currentItem.playBlockedReason
                            ?: "Play activates only when a licensed video " +
                                "asset is connected. Metadata alone never " +
                                "enables playback.",
                        color = if (playNotice != null) {
                            Color(0xFFFFD479)
                        } else R2.TextMuted,
                        size = 12
                    )
                }
                Spacer(Modifier.height(14.dp))
                // Stage 10 feedback: Like / Not Interested tune recommendations.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        text = if (state.isLiked(currentItem.id)) "Liked" else "Like",
                        icon = Icons.Filled.ThumbUp,
                        filled = state.isLiked(currentItem.id),
                        onClick = { state.toggleLike(currentItem.id) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = if (state.isNotInterested(currentItem.id)) {
                            "Hidden"
                        } else {
                            "Not Interested"
                        },
                        icon = Icons.Filled.ThumbDown,
                        filled = state.isNotInterested(currentItem.id),
                        onClick = { state.toggleNotInterested(currentItem.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (state.isNotInterested(currentItem.id)) {
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "This title is excluded from your recommendations.",
                        color = R2.TextMuted, size = 12
                    )
                }
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = if (reportSent) "Report Sent" else "Report Content",
                    icon = Icons.Filled.Flag,
                    onClick = { if (!reportSent) showReport = true },
                    modifier = Modifier.fillMaxWidth()
                )
                if (showReport) {
                    androidx.compose.ui.window.Dialog(onDismissRequest = { showReport = false }) {
                        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(18.dp)
                            ) {
                                Text(
                                    "Report ${currentItem.title}", color = R2.TextPrimary,
                                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                MetaText("Reports go to the admin moderation queue on this device.")
                                Spacer(Modifier.height(14.dp))
                                listOf(
                                    "Wrong metadata", "Playback problem",
                                    "Inappropriate content", "Copyright concern", "Other"
                                ).forEach { reason ->
                                    GlassButton(
                                        text = reason,
                                        onClick = {
                                            state.addReport(currentItem, reason)
                                            reportSent = true
                                            showReport = false
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                                GlassButton(
                                    text = "Cancel",
                                    onClick = { showReport = false },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                // Stage 12 download + Stage 11 collection actions.
                var downloadNotice by remember(currentItem.id) { mutableStateOf<String?>(null) }
                val download = state.downloadEngine.recordFor(currentItem.id, resumeEpisode)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        text = when (download?.status) {
                            DownloadStatus.COMPLETED -> "Downloaded"
                            DownloadStatus.DOWNLOADING ->
                                "Downloading ${(download.fraction * 100).toInt()}%"
                            DownloadStatus.PAUSED -> "Download Paused"
                            DownloadStatus.FAILED -> "Retry Download"
                            else -> stringResource(R.string.details_download)
                        },
                        icon = Icons.Filled.Download,
                        filled = download?.status == DownloadStatus.COMPLETED,
                        onClick = {
                            when (download?.status) {
                                DownloadStatus.COMPLETED ->
                                    downloadNotice =
                                        "Saved offline. Play it any time from Downloads."
                                DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                                    state.downloadEngine.resume(
                                        download.id, state.wifiOnlyDownloads
                                    )
                                    downloadNotice = "Download resumed."
                                }
                                DownloadStatus.DOWNLOADING ->
                                    downloadNotice =
                                        "Downloading — manage it in Downloads."
                                else -> {
                                    val error = state.startDownload(
                                        currentItem, resumeEpisode
                                    )
                                    downloadNotice = error
                                        ?: "Download started (${state.downloadQuality})."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    var showCollections by remember(currentItem.id) {
                        mutableStateOf(false)
                    }
                    GlassButton(
                        text = "Collections",
                        icon = Icons.Filled.Add,
                        onClick = { showCollections = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (showCollections) {
                        androidx.compose.ui.window.Dialog(
                            onDismissRequest = { showCollections = false }
                        ) {
                            GlassCard(
                                cornerRadius = 20.dp, strong = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(18.dp)
                                ) {
                                    Text(
                                        "Add to Collection", color = R2.TextPrimary,
                                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    MetaText(
                                        "Collections can be shared with a code " +
                                            "from Community."
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    if (state.collections.isEmpty()) {
                                        MetaText(
                                            "No collections yet — create one in " +
                                                "My List or Community."
                                        )
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    state.collections.forEach { collection ->
                                        val inCollection =
                                            currentItem.id in collection.titleIds
                                        GlassButton(
                                            text = if (inCollection) {
                                                "${collection.name} (added)"
                                            } else collection.name,
                                            icon = if (inCollection) {
                                                Icons.Filled.Check
                                            } else Icons.Filled.Add,
                                            filled = inCollection,
                                            onClick = {
                                                state.toggleInCollection(
                                                    collection.id, currentItem.id
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    GlassButton(
                                        text = "Done",
                                        onClick = { showCollections = false },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
                downloadNotice?.let { notice ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        notice, color = Color(0xFFFFD479),
                        fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
                if (!currentItem.availableInRegion(state.region)) {
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "Not available in ${Regions.label(state.region)} yet. " +
                            "Licensed regions: ${currentItem.regions.joinToString(", ")}.",
                        color = Color(0xFFFFD479), size = 12
                    )
                }

                // Stage 13 trailer slot: structure only, no fake trailers.
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.details_trailer),
                    color = R2.TextPrimary, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (currentItem.trailerUrl != null) {
                            MetaText(
                                "Licensed trailer attached. Trailer playback " +
                                    "activates with the streaming provider."
                            )
                        } else {
                            MetaText(
                                "No trailer yet. Trailers appear here only when " +
                                    "a licensed trailer asset is attached — " +
                                    "nothing is faked."
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("Cast", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(
                        currentItem.cast,
                        key = { index, name -> "$index-$name" }
                    ) { _, name ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(64.dp)
                        ) {
                            GlassAvatar(name, size = 52.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                name, color = R2.TextSecondary, fontSize = 11.sp,
                                textAlign = TextAlign.Center, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, lineHeight = 14.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        if (currentItem.isEpisodic) {
            item(key = "episodes-header") {
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Text("Episodes", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    if (currentItem.seasons > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((1..currentItem.seasons).toList(), key = { it }) { s ->
                                GlassChip("Season $s", safeSeason == s, { season = s })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    episodeNotice?.let { notice ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            notice, color = Color(0xFFFFD479),
                            fontSize = 12.sp, lineHeight = 17.sp
                        )
                    }
                }
            }
            if (seasonEpisodes.isEmpty()) {
                item(key = "episodes-empty") {
                    EmptyState(
                        "No episodes for Season $safeSeason yet",
                        "Episode metadata for this season has not been added."
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
            items(seasonEpisodes, key = { it.season * 1000 + it.number }) { episode ->
                val epProgress = progress?.takeIf { it.episodeNumber == episode.number }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    cornerRadius = 18.dp,
                    onClick = {
                        if (currentItem.playable) {
                            onPlay(currentItem, episode.number)
                        } else {
                            episodeNotice = currentItem.playBlockedReason
                                ?: "Playback is not available for this title yet."
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            TitleArtwork(
                                currentItem,
                                modifier = Modifier
                                    .width(96.dp)
                                    .aspectRatio(16f / 9f),
                                showTitle = false,
                                cornerRadius = 12
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x59000000))
                                    .border(1.dp, R2.GlassBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "S${episode.season} E${episode.number} • ${episode.title}",
                                color = R2.TextPrimary, fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${episode.durationMin} min  •  Audio: " +
                                    episode.audioLanguages.joinToString(", "),
                                color = R2.TextSecondary, fontSize = 11.5.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Subtitles: " +
                                    episode.subtitles.joinToString(", "),
                                color = R2.TextMuted, fontSize = 11.5.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (epProgress != null) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(epProgress.fraction)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(R2.Accent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "episodes-end") { Spacer(Modifier.height(18.dp)) }
        }

        item(key = "reviews") {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                ReviewsSection(currentItem, state)
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "more-details") {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text("More Details", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        DetailRow("Type", currentItem.type.label)
                        DetailRow("Availability", currentItem.availability.label)
                        DetailRow("Metadata Source", currentItem.metadataSource)
                        DetailRow("Release Year", currentItem.year.toString())
                        DetailRow("Language", currentItem.language)
                        DetailRow("Age Classification", currentItem.ageRating)
                        DetailRow("Runtime", currentItem.runtimeLabel)
                        if (currentItem.type.name == "ANIME") {
                            DetailRow("Dubbed", if (currentItem.dubbed) "Yes" else "No")
                            DetailRow("Subbed", if (currentItem.subbed) "Yes" else "No")
                        }
                        DetailRow(
                            "Regions",
                            if (currentItem.regions.contains("GLOBAL")) {
                                "Global"
                            } else currentItem.regions.joinToString(", ")
                        )
                        DetailRow("Genres", currentItem.genres.joinToString(", "), last = true)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            PosterRail(stringResource(R.string.details_similar), similarTitles, onOpen)
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, last: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = R2.TextMuted, fontSize = 12.5.sp, modifier = Modifier.width(132.dp))
        Text(value, color = R2.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
    if (!last) Spacer(Modifier.height(8.dp))
}

// ---------------------------------------------------------------------------
// PLAYER (Stage 5 hardened)
// ---------------------------------------------------------------------------

/** Bridge so MainActivity can enter PiP / toggle playback from PiP actions. */
object PlayerSession {
    @Volatile var isPlaying: Boolean = false
    @Volatile var toggle: (() -> Unit)? = null
    @Volatile var enterPip: (() -> Unit)? = null
    const val ACTION_TOGGLE = "com.gyan.r2pro.PIP_TOGGLE"
}

/** Unwraps localized/config wrappers to find the host Activity, if any. */
private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return ctx as? Activity
}

private data class TrackOption(
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val selected: Boolean,
    val height: Int = 0
)

@Composable
fun PlayerScreen(
    item: TitleItem,
    startEpisode: Int,
    state: AppState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    // Clamp to a real episode: progress/metadata can point at an episode
    // that no longer exists, which used to resolve a bogus source.
    var episode by remember(item.id, startEpisode) {
        mutableIntStateOf(
            if (!item.isEpisodic || item.episodes.isEmpty()) {
                if (item.isEpisodic) startEpisode.coerceAtLeast(1) else 0
            } else {
                item.episodes.minByOrNull {
                    kotlin.math.abs(it.number - startEpisode)
                }?.number ?: startEpisode
            }
        )
    }
    var retryKey by remember(item.id) { mutableIntStateOf(0) }
    var inPip by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sourceLabel by remember { mutableStateOf<String?>(null) }
    var isSample by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableStateOf(0f) }
    var speed by remember(item.id) { mutableStateOf(1f) }
    var videoTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var audioTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var qualityLabel by remember(item.id) { mutableStateOf(state.playbackQuality) }
    var qualityAppliedFor by remember(item.id) { mutableStateOf<Int?>(null) }
    var recordedFor by remember(item.id) { mutableStateOf<Int?>(null) }

    val player = remember { ExoPlayer.Builder(context).build() }
    val episodeItem = item.episodes.firstOrNull { it.number == episode }
    // Next/previous are the nearest real episodes, not episode +/- 1
    // (numbering can have gaps).
    val nextEpisode = if (item.isEpisodic) {
        item.episodes.map { it.number }.filter { it > episode }.minOrNull()
    } else null
    val prevEpisode = if (item.isEpisodic) {
        item.episodes.map { it.number }.filter { it < episode }.maxOrNull()
    } else null
    val hasNext = nextEpisode != null
    val hasPrev = prevEpisode != null
    // The player listener is registered once; it must read current values
    // through these refs, not first-composition captures (which saved
    // progress / auto-advanced against the starting episode forever).
    val currentEpisode by rememberUpdatedState(episode)
    val currentNextEpisode by rememberUpdatedState(nextEpisode)

    fun saveProgressNow() {
        val dur = player.duration
        if (dur <= 0) return
        val pos = player.currentPosition.coerceIn(0, dur)
        // Never wipe a real resume point with a near-zero position from a
        // player that was opened and closed before playback got going.
        val existing = state.progressFor(item.id)
        if (pos < 2_000 && existing != null &&
            existing.episodeNumber == currentEpisode && existing.positionMs > 5_000
        ) {
            return
        }
        state.saveProgress(item.id, currentEpisode, pos, dur)
    }

    fun applyTrackOverride(type: Int, option: TrackOption?) {
        val groups = player.currentTracks.groups
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.clearOverridesOfType(type)
            if (type == C.TRACK_TYPE_TEXT) builder.setTrackTypeDisabled(type, true)
        } else {
            if (type == C.TRACK_TYPE_TEXT) builder.setTrackTypeDisabled(type, false)
            val group = groups.getOrNull(option.groupIndex) ?: return
            // Track groups can change under a stale option; never apply an
            // override to a group of the wrong type or a missing track.
            if (group.type != type || option.trackIndex !in 0 until group.length) return
            builder.setOverrideForType(
                TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
            )
        }
        player.trackSelectionParameters = builder.build()
    }

    fun refreshTracks() {
        val videos = mutableListOf<TrackOption>()
        val audios = mutableListOf<TrackOption>()
        val texts = mutableListOf<TrackOption>()
        player.currentTracks.groups.forEachIndexed { groupIndex, group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val selected = group.isTrackSelected(i)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        val height = format.height
                        val label = when {
                            height > 0 -> "${height}p"
                            format.bitrate > 0 -> "${format.bitrate / 1000} kbps"
                            else -> "Video ${videos.size + 1}"
                        }
                        videos += TrackOption(label, groupIndex, i, selected, height.coerceAtLeast(0))
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        val label = format.label ?: format.language?.uppercase()
                            ?: "Audio ${audios.size + 1}"
                        audios += TrackOption(label, groupIndex, i, selected)
                    }
                    C.TRACK_TYPE_TEXT -> {
                        val label = format.label ?: format.language?.uppercase()
                            ?: "Subtitles ${texts.size + 1}"
                        texts += TrackOption(label, groupIndex, i, selected)
                    }
                }
            }
        }
        videoTracks = videos
        audioTracks = audios
        textTracks = texts
        // The Profile quality choice must actually take effect, not only
        // when re-picked from the player menu.
        if (qualityLabel != "Auto" && qualityAppliedFor != currentEpisode) {
            videos.firstOrNull {
                it.label == qualityLabel &&
                    it.height <= EntitlementManager.qualityCapHeight(state)
            }?.let { match ->
                qualityAppliedFor = currentEpisode
                applyTrackOverride(C.TRACK_TYPE_VIDEO, match)
            }
        }
    }

    fun seekToResumePoint(forEpisode: Int) {
        val saved = state.progressFor(item.id) ?: return
        if (saved.episodeNumber != forEpisode || saved.positionMs <= 5_000) return
        // A finished title resumes from the start, not 1s before the end
        // (which instantly re-triggered Ended / auto-next).
        if (saved.durationMs > 0 && saved.positionMs >= saved.durationMs - 15_000) return
        player.seekTo(saved.positionMs)
    }

    // Resolve the playback source: downloaded offline file first, then the
    // licensed provider (signed URL when configured, else labeled sample).
    LaunchedEffect(item.id, episode, retryKey) {
        buffering = true
        errorMessage = null
        scrubbing = false
        positionMs = 0
        durationMs = 0
        bufferedMs = 0
        sourceLabel = null
        videoTracks = emptyList()
        audioTracks = emptyList()
        textTracks = emptyList()
        // Stage 13: audio/subtitle language preferences -> track selection.
        val paramsBuilder = player.trackSelectionParameters.buildUpon()
        // Plan quality cap is enforced in track selection, not only in the
        // Profile picker: Auto must not silently select above the cap.
        paramsBuilder.setMaxVideoSize(
            Int.MAX_VALUE,
            if (state.dataSaver) {
                minOf(EntitlementManager.qualityCapHeight(state), 480)
            } else {
                EntitlementManager.qualityCapHeight(state)
            }
        )
        when (state.audioLanguage) {
            "English" -> paramsBuilder.setPreferredAudioLanguage("en")
            "Hindi" -> paramsBuilder.setPreferredAudioLanguage("hi")
            "Japanese" -> paramsBuilder.setPreferredAudioLanguage("ja")
        }
        when (state.subtitleLanguage) {
            "English" -> paramsBuilder.setPreferredTextLanguage("en")
            "Hindi" -> paramsBuilder.setPreferredTextLanguage("hi")
            "Japanese" -> paramsBuilder.setPreferredTextLanguage("ja")
            "Korean" -> paramsBuilder.setPreferredTextLanguage("ko")
            "Off" -> paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        }
        player.trackSelectionParameters = paramsBuilder.build()

        val offlineFile = state.downloadEngine.completedFile(item.id, episode)
        if (offlineFile != null) {
            sourceLabel = "Downloaded • Offline"
            isSample = false
            player.setMediaItem(
                MediaItem.fromUri(android.net.Uri.fromFile(offlineFile))
            )
            player.prepare()
            seekToResumePoint(episode)
            player.setPlaybackSpeed(speed)
            player.playWhenReady = true
            return@LaunchedEffect
        }
        // runCatching would swallow cancellation and let a stale episode's
        // source overwrite the current one; handle it explicitly.
        val source = try {
            PlaybackProviders.current()
                .resolve(item, episode, state.authSession?.accessToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isActive) {
                buffering = false
                errorMessage = e.message ?: "Could not resolve playback source"
                state.logPlaybackError(
                    item, episode, errorMessage ?: "Source error", -1
                )
            }
            return@LaunchedEffect
        }
        if (!isActive) return@LaunchedEffect
        if (source == null) {
            buffering = false
            errorMessage = item.playBlockedReason
                ?: "No licensed playback asset is available for this title."
        } else {
            sourceLabel = source.label
            isSample = source.isSample
            player.setMediaItem(MediaItem.fromUri(source.url))
            player.prepare()
            seekToResumePoint(episode)
            player.setPlaybackSpeed(speed)
            player.playWhenReady = true
        }
    }

    fun goEpisode(target: Int) {
        saveProgressNow()
        episode = target
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                PlayerSession.isPlaying = playing
                if (playing) {
                    if (recordedFor != currentEpisode) {
                        recordedFor = currentEpisode
                        state.recordWatch(item.id, currentEpisode)
                    }
                } else {
                    saveProgressNow()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    saveProgressNow()
                    val next = currentNextEpisode
                    if (state.autoPlayNext && next != null) goEpisode(next)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks()
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                errorMessage = error.message ?: "Playback error"
                state.logPlaybackError(
                    item, currentEpisode,
                    errorMessage ?: "Playback error", error.errorCode
                )
            }
        }
        player.addListener(listener)
        PlayerSession.toggle = {
            if (player.isPlaying) player.pause() else player.play()
        }
        PlayerSession.enterPip = {
            val activity = context.findActivity()
            if (activity != null) {
                val playingNow = player.isPlaying
                val action = RemoteAction(
                    Icon.createWithResource(
                        context,
                        if (playingNow) {
                            android.R.drawable.ic_media_pause
                        } else {
                            android.R.drawable.ic_media_play
                        }
                    ),
                    if (playingNow) "Pause" else "Play",
                    if (playingNow) "Pause playback" else "Resume playback",
                    PendingIntent.getBroadcast(
                        context, 0,
                        Intent(PlayerSession.ACTION_TOGGLE).setPackage(context.packageName),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
                // Real video aspect, clamped to the range PiP accepts.
                val videoSize = player.videoSize
                val ratio = if (videoSize.width > 0 && videoSize.height > 0) {
                    (videoSize.width.toFloat() / videoSize.height)
                        .coerceIn(0.42f, 2.38f)
                } else {
                    16f / 9f
                }
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                    .setActions(listOf(action))
                    .build()
                runCatching { activity.enterPictureInPictureMode(params) }
            }
        }
        onDispose {
            saveProgressNow()
            PlayerSession.toggle = null
            PlayerSession.enterPip = null
            PlayerSession.isPlaying = false
            player.removeListener(listener)
            player.release()
        }
    }

    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val componentActivity = activity as? ComponentActivity
        if (activity == null || componentActivity == null) {
            onDispose { }
        } else {
            inPip = activity.isInPictureInPictureMode
            val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
                inPip = info.isInPictureInPictureMode
                if (inPip) controlsVisible = false
            }
            componentActivity.addOnPictureInPictureModeChangedListener(listener)
            onDispose {
                componentActivity.removeOnPictureInPictureModeChangedListener(listener)
            }
        }
    }

    // Position polling: 250ms keeps the seek bar smooth; progress is also
    // checkpointed periodically so a kill/crash mid-playback keeps the
    // resume point. Polling pauses while an error card is up.
    var lastProgressSaveAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, errorMessage != null) {
        if (errorMessage != null) return@LaunchedEffect
        while (true) {
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            bufferedMs = player.bufferedPosition.coerceAtLeast(0)
            val now = System.currentTimeMillis()
            if (player.isPlaying && now - lastProgressSaveAt >= 10_000) {
                lastProgressSaveAt = now
                saveProgressNow()
            }
            delay(250)
        }
    }

    LaunchedEffect(controlsVisible, lastInteraction, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(3500)
            if (System.currentTimeMillis() - lastInteraction >= 3400) {
                controlsVisible = false
            }
        }
    }

    DisposableEffect(activity, view) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun poke() {
        val now = System.currentTimeMillis()
        // Slider drags call this per move event; don't churn state for it.
        if (!controlsVisible) controlsVisible = true
        if (now - lastInteraction > 500) lastInteraction = now
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { if (controlsVisible) controlsVisible = false else poke() }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    // Stage 13 subtitle appearance (size + background).
                    subtitleView?.let { captions ->
                        captions.setFixedTextSize(
                            TypedValue.COMPLEX_UNIT_SP,
                            when (state.subtitleSize) {
                                "Small" -> 14f
                                "Large" -> 22f
                                else -> 18f
                            }
                        )
                        captions.setStyle(
                            CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                if (state.subtitleBackground) {
                                    0xB3000000.toInt()
                                } else android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                android.graphics.Color.BLACK,
                                null
                            )
                        )
                    }
                }
            },
            update = { playerView ->
                if (playerView.player !== player) playerView.player = player
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && errorMessage == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).size(44.dp)
            )
        }

        if (errorMessage != null && !inPip) {
            GlassCard(
                cornerRadius = 20.dp, strong = true,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Playback unavailable", color = Color.White,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        errorMessage ?: "", color = R2.TextSecondary,
                        fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Retry", filled = true,
                            onClick = {
                                // Re-run source resolution: prepare() alone
                                // is a no-op when no media item was set and
                                // cannot refresh an expired signed URL.
                                errorMessage = null
                                buffering = true
                                retryKey++
                            }
                        )
                        GlassButton(text = "Back", onClick = onBack)
                    }
                }
            }
        }

        // Skip intro — only when timing metadata exists for this episode.
        val introEnd = episodeItem?.introEndSec
        val introStart = episodeItem?.introStartSec ?: 0
        if (introEnd != null && errorMessage == null && !inPip &&
            positionMs >= introStart * 1000L && positionMs < introEnd * 1000L
        ) {
            GlassButton(
                text = "Skip Intro",
                onClick = {
                    poke()
                    val target = introEnd * 1000L
                    player.seekTo(
                        if (durationMs > 0) target.coerceAtMost(durationMs) else target
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = if (controlsVisible) 136.dp else 32.dp)
            )
        }

        if (controlsVisible && !inPip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = {
                    saveProgressNow()
                    onBack()
                }, size = 40.dp, iconSize = 19.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title, color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (episodeItem != null) {
                        Text(
                            "S${episodeItem.season} E${episodeItem.number} • ${episodeItem.title}",
                            color = R2.TextSecondary, fontSize = 11.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    sourceLabel?.let {
                        Text(it, color = R2.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                GlassIconButton(
                    icon = Icons.Filled.PictureInPictureAlt,
                    contentDescription = "Picture in picture",
                    onClick = {
                        poke()
                        PlayerSession.enterPip?.invoke()
                    },
                    size = 40.dp, iconSize = 19.dp
                )
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (hasPrev) {
                    GlassIconButton(
                        Icons.Filled.SkipPrevious, "Previous episode",
                        onClick = { poke(); prevEpisode?.let { goEpisode(it) } },
                        size = 44.dp, iconSize = 24.dp
                    )
                }
                GlassIconButton(
                    Icons.Filled.Replay10, "Back 10 seconds",
                    onClick = {
                        poke()
                        player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                    },
                    size = 48.dp, iconSize = 24.dp
                )
                GlassIconButton(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (isPlaying) "Pause" else "Play",
                    onClick = {
                        poke()
                        if (isPlaying) player.pause() else player.play()
                    },
                    size = 64.dp, iconSize = 32.dp, filled = true
                )
                GlassIconButton(
                    Icons.Filled.Forward10, "Forward 10 seconds",
                    onClick = {
                        poke()
                        val target = player.currentPosition + 10_000
                        player.seekTo(
                            if (durationMs > 0) target.coerceAtMost(durationMs)
                            else target
                        )
                    },
                    size = 48.dp, iconSize = 24.dp
                )
                if (hasNext) {
                    GlassIconButton(
                        Icons.Filled.SkipNext, "Next episode",
                        onClick = { poke(); nextEpisode?.let { goEpisode(it) } },
                        size = 44.dp, iconSize = 24.dp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                val fraction = when {
                    scrubbing -> scrubFraction
                    durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    else -> 0f
                }
                Slider(
                    value = fraction,
                    enabled = durationMs > 0,
                    onValueChange = { f ->
                        poke()
                        scrubbing = true
                        scrubFraction = f.coerceIn(0f, 1f)
                        positionMs = (scrubFraction * durationMs).toLong()
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0) {
                            player.seekTo(
                                (scrubFraction * durationMs).toLong()
                                    .coerceIn(0, durationMs)
                            )
                        }
                        scrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetaText(
                        "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                        color = Color.White, size = 12
                    )
                    if (bufferedMs > 0 && durationMs > 0) {
                        Spacer(Modifier.width(8.dp))
                        MetaText("Buffered ${formatTime(bufferedMs)}", color = R2.TextMuted, size = 11)
                    }
                    Spacer(Modifier.weight(1f))

                    PlayerMenuButton(
                        icon = Icons.Filled.Speed,
                        label = "${speed}x",
                        options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { "${it}x" },
                        selected = "${speed}x",
                        onSelect = { label ->
                            poke()
                            speed = label.removeSuffix("x").toFloat()
                            player.setPlaybackSpeed(speed)
                        }
                    )
                    // Quality from actual video tracks (sample = single quality).
                    val qualityOptions = remember(videoTracks) {
                        listOf("Auto") + videoTracks.map { it.label }.distinct()
                    }
                    val lockedQualityOptions = remember(
                        videoTracks, state.planId, state.planExpiresAt
                    ) {
                        val cap = EntitlementManager.qualityCapHeight(state)
                        videoTracks.filter { it.height > cap }
                            .map { it.label }.toSet()
                    }
                    PlayerMenuButton(
                        icon = Icons.Filled.HighQuality,
                        label = if (videoTracks.size <= 1 && videoTracks.isNotEmpty()) {
                            videoTracks.first().label
                        } else qualityLabel,
                        options = qualityOptions,
                        disabledOptions = lockedQualityOptions,
                        selected = qualityLabel,
                        onSelect = { q ->
                            poke()
                            qualityLabel = q
                            qualityAppliedFor = episode
                            state.playbackQuality = q
                            state.saveSettings()
                            if (q == "Auto") {
                                applyTrackOverride(C.TRACK_TYPE_VIDEO, null)
                            } else {
                                videoTracks.firstOrNull {
                                    it.label == q &&
                                        it.height <= EntitlementManager.qualityCapHeight(state)
                                }?.let { applyTrackOverride(C.TRACK_TYPE_VIDEO, it) }
                            }
                        }
                    )
                    // Audio from actual tracks.
                    PlayerMenuButton(
                        icon = Icons.Filled.Language,
                        label = audioTracks.firstOrNull { it.selected }?.label
                            ?: if (audioTracks.isEmpty()) "Audio" else audioTracks.first().label,
                        options = if (audioTracks.isEmpty()) listOf("No audio tracks")
                            else audioTracks.map { it.label }.distinct(),
                        disabledOptions = if (audioTracks.isEmpty()) {
                            setOf("No audio tracks")
                        } else emptySet(),
                        selected = audioTracks.firstOrNull { it.selected }?.label ?: "",
                        onSelect = { label ->
                            poke()
                            audioTracks.firstOrNull { it.label == label }
                                ?.let { applyTrackOverride(C.TRACK_TYPE_AUDIO, it) }
                        }
                    )
                    // Subtitles from actual text tracks.
                    PlayerMenuButton(
                        icon = Icons.Filled.ClosedCaption,
                        label = textTracks.firstOrNull { it.selected }?.label ?: "CC Off",
                        options = listOf("Off") + if (textTracks.isEmpty()) {
                            listOf("No subtitle tracks")
                        } else textTracks.map { it.label }.distinct(),
                        disabledOptions = if (textTracks.isEmpty()) {
                            setOf("No subtitle tracks")
                        } else emptySet(),
                        selected = textTracks.firstOrNull { it.selected }?.label ?: "Off",
                        onSelect = { label ->
                            poke()
                            if (label == "Off") {
                                applyTrackOverride(C.TRACK_TYPE_TEXT, null)
                            } else {
                                textTracks.firstOrNull { it.label == label }
                                    ?.let { applyTrackOverride(C.TRACK_TYPE_TEXT, it) }
                            }
                        }
                    )
                    val isLandscape = LocalConfiguration.current.orientation ==
                        Configuration.ORIENTATION_LANDSCAPE
                    GlassIconButton(
                        icon = if (isLandscape) {
                            Icons.Filled.FullscreenExit
                        } else Icons.Filled.Fullscreen,
                        contentDescription = "Toggle fullscreen orientation",
                        onClick = {
                            poke()
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        },
                        size = 40.dp, iconSize = 19.dp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetaText(
                        "Auto-play next: ${if (state.autoPlayNext) "On" else "Off"}",
                        color = R2.TextSecondary, size = 11
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Change",
                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(R2.GlassStrong)
                            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                            .clickable {
                                poke()
                                state.autoPlayNext = !state.autoPlayNext
                                state.saveSettings()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                    if (isSample) {
                        Spacer(Modifier.weight(1f))
                        MetaText(
                            if (videoTracks.size <= 1) "Sample stream: single quality"
                            else "Sample stream",
                            color = R2.TextMuted, size = 10
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerMenuButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    options: List<String>,
    selected: String,
    disabledOptions: Set<String> = emptySet(),
    onSelect: (String) -> Unit
) {
    var expanded by remember(icon) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(R2.Glass)
                .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                .clickable { expanded = true }
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xF2141A24)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            option,
                            color = when {
                                option in disabledOptions -> R2.TextMuted
                                option == selected -> Color.White
                                else -> R2.TextSecondary
                            },
                            fontSize = 13.sp,
                            fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    enabled = option !in disabledOptions,
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
    Spacer(Modifier.width(6.dp))
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}
