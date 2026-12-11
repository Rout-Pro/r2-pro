package com.gyan.r2pro.ui

import androidx.compose.ui.res.stringResource
import com.gyan.r2pro.R
import com.gyan.r2pro.data.DownloadStatus
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.Regions

import android.app.Activity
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import kotlinx.coroutines.delay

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
    var showReport by remember { mutableStateOf(false) }
    var reportSent by remember { mutableStateOf(false) }
    // Stage 4: enrich TMDB metadata (cast/episodes) when configured.
    LaunchedEffect(item.id) {
        if (item.metadataSource == "TMDB" && item.cast.isEmpty() && TmdbClient.configured) {
            runCatching { TmdbClient.details(item, state.metadataCache) }
                .onSuccess { enriched ->
                    currentItem = enriched
                    state.registerTransient(listOf(enriched))
                }
        }
    }
    var season by remember { mutableIntStateOf(1) }
    val progress = state.progressFor(item.id)
    val resumeEpisode = progress?.episodeNumber ?: if (currentItem.isEpisodic) 1 else 0
    val inList = state.isInMyList(currentItem.id)
    val favorite = state.isFavorite(currentItem.id)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        item {
            Box {
                TitleArtwork(
                    item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f),
                    showTitle = false,
                    cornerRadius = 0,
                    preferBackdrop = true
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x66050609), Color.Transparent, R2.Bg),
                                startY = 0f, endY = 900f
                            )
                        )
                )
                GlassIconButton(
                    icon = Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(16.dp)
                        .align(Alignment.TopStart)
                )
                if (currentItem.isEpisodic) {
                    Text(
                        text = "NEW SEASON",
                        color = R2.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x66000000))
                            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    TitleArtwork(
                        item,
                        modifier = Modifier
                            .width(104.dp)
                            .aspectRatio(2f / 3f),
                        showTitle = false
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            currentItem.title, color = R2.TextPrimary, fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD479), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            MetaText("${currentItem.rating}  •  ${currentItem.year}  •  ${currentItem.runtimeLabel}  •  ${currentItem.ageRating}", size = 13)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvailabilityBadge(currentItem.availability)
                            Spacer(Modifier.width(8.dp))
                            MetaText("Source: ${currentItem.metadataSource}", color = R2.TextMuted, size = 11)
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(currentItem.genres) { genre ->
                                Text(
                                    genre, color = R2.TextSecondary, fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(R2.Glass)
                                        .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(currentItem.description, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                Spacer(Modifier.height(20.dp))

                // Wide continue / play button
                GlassButton(
                    text = when {
                        !currentItem.playable -> currentItem.playBlockedReason ?: "Unavailable"
                        progress != null && currentItem.isEpisodic -> "Continue Watching  •  S1 E${progress.episodeNumber}"
                        progress != null -> "Continue Watching"
                        currentItem.isEpisodic -> "Play S1 E1"
                        else -> "Play Now"
                    },
                    icon = Icons.Filled.PlayArrow,
                    filled = currentItem.playable,
                    onClick = { if (currentItem.playable) onPlay(currentItem, resumeEpisode) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (!currentItem.playable) {
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "Play activates only when a licensed video asset is connected. " +
                            "Metadata alone never enables playback.",
                        color = R2.TextMuted, size = 12
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (inList) "In My List" else "Add to My List",
                        icon = if (inList) Icons.Filled.Check else Icons.Filled.Add,
                        onClick = { state.toggleMyList(currentItem.id) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = if (favorite) "Favorited" else "Favorite",
                        icon = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        onClick = { state.toggleFavorite(currentItem.id) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                // Stage 10 feedback: Like / Not Interested tune recommendations.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        GlassCard(cornerRadius = 26.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    "Report ${currentItem.title}", color = R2.TextPrimary,
                                    fontSize = 17.sp, fontWeight = FontWeight.Bold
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
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                // Stage 12 download + Stage 11 collection actions.
                var downloadNotice by remember(currentItem.id) { mutableStateOf<String?>(null) }
                val download = state.downloadEngine.recordFor(currentItem.id, resumeEpisode)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                DownloadStatus.PAUSED, DownloadStatus.FAILED ->
                                    state.downloadEngine.resume(download.id, state.wifiOnlyDownloads)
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
                                cornerRadius = 26.dp, strong = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        "Add to Collection", color = R2.TextPrimary,
                                        fontSize = 17.sp, fontWeight = FontWeight.Bold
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
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.details_trailer),
                    color = R2.TextPrimary, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp)) {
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

                Spacer(Modifier.height(28.dp))
                Text("Cast", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(currentItem.cast) { name ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp)
                        ) {
                            GlassAvatar(name, size = 60.dp)
                            Spacer(Modifier.height(7.dp))
                            Text(
                                name, color = R2.TextSecondary, fontSize = 11.sp,
                                textAlign = TextAlign.Center, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, lineHeight = 14.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }

        if (currentItem.isEpisodic) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text("Episodes", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    if (currentItem.seasons > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((1..currentItem.seasons).toList()) { s ->
                                GlassChip("Season $s", season == s, { season = s })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
            if (currentItem.episodes.none { it.season == season }) {
                item {
                    EmptyState(
                        "No episodes for Season $season yet",
                        "Episode metadata for this season has not been added."
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
            items(currentItem.episodes.filter { it.season == season }, key = { it.season * 1000 + it.number }) { episode ->
                val epProgress = progress?.takeIf { it.episodeNumber == episode.number }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 5.dp),
                    cornerRadius = 20.dp,
                    onClick = { if (currentItem.playable) onPlay(currentItem, episode.number) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            TitleArtwork(
                                item,
                                modifier = Modifier
                                    .width(96.dp)
                                    .aspectRatio(16f / 9f),
                                showTitle = false,
                                cornerRadius = 12
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x59000000))
                                    .border(1.dp, R2.GlassBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "S${episode.season} E${episode.number} • ${episode.title}",
                                color = R2.TextPrimary, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            MetaText(
                                "${episode.durationMin} min  •  Audio: ${episode.audioLanguages.joinToString(", ")}"
                            )
                            Spacer(Modifier.height(2.dp))
                            MetaText("Subtitles: ${episode.subtitles.joinToString(", ")}", color = R2.TextMuted)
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
            item { Spacer(Modifier.height(22.dp)) }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                ReviewsSection(currentItem, state)
                Spacer(Modifier.height(28.dp))
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("More Details", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp)) {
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
                Spacer(Modifier.height(28.dp))
            }
            PosterRail(stringResource(R.string.details_similar), state.similarTo(currentItem), onOpen)
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, last: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = R2.TextMuted, fontSize = 13.sp, modifier = Modifier.width(150.dp))
        Text(value, color = R2.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
    if (!last) Spacer(Modifier.height(10.dp))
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

    var episode by remember { mutableIntStateOf(startEpisode) }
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
    var speed by remember { mutableStateOf(1f) }
    var landscape by remember { mutableStateOf(false) }
    var videoTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var audioTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var qualityLabel by remember { mutableStateOf(state.playbackQuality) }

    val player = remember { ExoPlayer.Builder(context).build() }
    val episodeItem = item.episodes.firstOrNull { it.number == episode }
    val hasNext = item.isEpisodic && episode < (item.episodes.maxOfOrNull { it.number } ?: 0)
    val hasPrev = item.isEpisodic && episode > 1

    fun saveProgressNow() {
        val dur = player.duration
        if (dur > 0) state.saveProgress(item.id, episode, player.currentPosition, dur)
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
            builder.setOverrideForType(
                TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
            )
        }
        player.trackSelectionParameters = builder.build()
    }

    // Resolve the playback source: downloaded offline file first, then the
    // licensed provider (signed URL when configured, else labeled sample).
    LaunchedEffect(item.id, episode) {
        buffering = true
        errorMessage = null
        // Stage 13: audio/subtitle language preferences -> track selection.
        val paramsBuilder = player.trackSelectionParameters.buildUpon()
        // Plan quality cap is enforced in track selection, not only in the
        // Profile picker: Auto must not silently select above the cap.
        paramsBuilder.setMaxVideoSize(
            Int.MAX_VALUE,
            EntitlementManager.qualityCapHeight(state)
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
            val savedOffline = state.progressFor(item.id)
            if (savedOffline != null && savedOffline.episodeNumber == episode &&
                savedOffline.positionMs > 5_000
            ) {
                player.seekTo(savedOffline.positionMs)
            }
            player.playWhenReady = true
            state.recordWatch(item.id, episode)
            return@LaunchedEffect
        }
        val resolved = runCatching {
            PlaybackProviders.current().resolve(item, episode, state.authSession?.accessToken)
        }
        resolved.onSuccess { source ->
            if (source == null) {
                buffering = false
                errorMessage = item.playBlockedReason
                    ?: "No licensed playback asset is available for this title."
            } else {
                sourceLabel = source.label
                isSample = source.isSample
                player.setMediaItem(MediaItem.fromUri(source.url))
                player.prepare()
                val saved = state.progressFor(item.id)
                if (saved != null && saved.episodeNumber == episode && saved.positionMs > 5_000) {
                    player.seekTo(saved.positionMs)
                }
                player.playWhenReady = true
                state.recordWatch(item.id, episode)
            }
        }.onFailure { e ->
            buffering = false
            errorMessage = e.message ?: "Could not resolve playback source"
            state.logPlaybackError(item, episode, errorMessage ?: "Source error", -1)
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
                if (!playing) saveProgressNow()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    saveProgressNow()
                    if (state.autoPlayNext && hasNext) goEpisode(episode + 1)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks()
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                errorMessage = error.message ?: "Playback error"
                state.logPlaybackError(
                    item, episode, errorMessage ?: "Playback error", error.errorCode
                )
            }
        }
        player.addListener(listener)
        PlayerSession.toggle = {
            if (player.isPlaying) player.pause() else player.play()
        }
        PlayerSession.enterPip = {
            val activity = context as? Activity
            if (activity != null && player.isPlaying) {
                val action = RemoteAction(
                    Icon.createWithResource(
                        context, android.R.drawable.ic_media_pause
                    ),
                    "Pause", "Pause playback",
                    PendingIntent.getBroadcast(
                        context, 0,
                        Intent(PlayerSession.ACTION_TOGGLE).setPackage(context.packageName),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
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

    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            bufferedMs = player.bufferedPosition.coerceAtLeast(0)
            delay(400)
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

    DisposableEffect(Unit) {
        val activity = context as? Activity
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
        controlsVisible = true
        lastInteraction = System.currentTimeMillis()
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
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && errorMessage == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).size(52.dp)
            )
        }

        if (errorMessage != null) {
            GlassCard(
                cornerRadius = 26.dp, strong = true,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Playback unavailable", color = Color.White,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        errorMessage ?: "", color = R2.TextSecondary,
                        fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Retry", filled = true,
                            onClick = {
                                errorMessage = null
                                buffering = true
                                player.prepare()
                                player.playWhenReady = true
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
        if (introEnd != null && errorMessage == null &&
            positionMs >= introStart * 1000L && positionMs < introEnd * 1000L
        ) {
            GlassButton(
                text = "Skip Intro",
                onClick = {
                    poke()
                    player.seekTo(introEnd * 1000L)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = if (controlsVisible) 150.dp else 40.dp)
            )
        }

        if (controlsVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = {
                    saveProgressNow()
                    onBack()
                })
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title, color = Color.White, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (episodeItem != null) {
                        Text(
                            "S${episodeItem.season} E${episodeItem.number} • ${episodeItem.title}",
                            color = R2.TextSecondary, fontSize = 12.sp,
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
                    size = 42.dp, iconSize = 20.dp
                )
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (hasPrev) {
                    GlassIconButton(
                        Icons.Filled.SkipPrevious, "Previous episode",
                        onClick = { poke(); goEpisode(episode - 1) },
                        size = 48.dp, iconSize = 26.dp
                    )
                }
                GlassIconButton(
                    Icons.Filled.Replay10, "Back 10 seconds",
                    onClick = {
                        poke()
                        player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                    },
                    size = 54.dp, iconSize = 28.dp
                )
                GlassIconButton(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (isPlaying) "Pause" else "Play",
                    onClick = {
                        poke()
                        if (isPlaying) player.pause() else player.play()
                    },
                    size = 72.dp, iconSize = 38.dp, filled = true
                )
                GlassIconButton(
                    Icons.Filled.Forward10, "Forward 10 seconds",
                    onClick = {
                        poke()
                        player.seekTo(player.currentPosition + 10_000)
                    },
                    size = 54.dp, iconSize = 28.dp
                )
                if (hasNext) {
                    GlassIconButton(
                        Icons.Filled.SkipNext, "Next episode",
                        onClick = { poke(); goEpisode(episode + 1) },
                        size = 48.dp, iconSize = 26.dp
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
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val fraction = when {
                    scrubbing -> scrubFraction
                    durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    else -> 0f
                }
                Slider(
                    value = fraction,
                    onValueChange = { f ->
                        poke()
                        scrubbing = true
                        scrubFraction = f
                        positionMs = (f * durationMs).toLong()
                    },
                    onValueChangeFinished = {
                        player.seekTo((scrubFraction * durationMs).toLong())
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
                    val qualityOptions = listOf("Auto") + videoTracks.map { it.label }.distinct()
                    val lockedQualityOptions = videoTracks
                        .filter {
                            it.height > EntitlementManager.qualityCapHeight(state)
                        }
                        .map { it.label }
                        .toSet()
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
                    GlassIconButton(
                        icon = if (landscape) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = "Toggle fullscreen orientation",
                        onClick = {
                            poke()
                            landscape = !landscape
                            (context as? Activity)?.requestedOrientation =
                                if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        },
                        size = 42.dp, iconSize = 20.dp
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
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(R2.Glass)
                .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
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
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
