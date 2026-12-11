package com.gyan.r2pro.ui

import android.app.Activity
import android.content.pm.ActivityInfo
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
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.Catalog
import com.gyan.r2pro.data.StreamingConfig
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
    var season by remember { mutableIntStateOf(1) }
    val progress = state.progressFor(item.id)
    val resumeEpisode = progress?.episodeNumber ?: if (item.isEpisodic) 1 else 0
    val inList = state.isInMyList(item.id)
    val favorite = state.isFavorite(item.id)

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
                    cornerRadius = 0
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
                if (item.isEpisodic) {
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
                            item.title, color = R2.TextPrimary, fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD479), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            MetaText("${item.rating}  •  ${item.year}  •  ${item.runtimeLabel}  •  ${item.ageRating}", size = 13)
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(item.genres) { genre ->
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
                Text(item.description, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                Spacer(Modifier.height(20.dp))

                // Wide continue / play button
                GlassButton(
                    text = when {
                        progress != null && item.isEpisodic -> "Continue Watching  •  S1 E${progress.episodeNumber}"
                        progress != null -> "Continue Watching"
                        item.isEpisodic -> "Play S1 E1"
                        else -> "Play Now"
                    },
                    icon = Icons.Filled.PlayArrow,
                    filled = true,
                    onClick = { onPlay(item, resumeEpisode) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (inList) "In My List" else "Add to My List",
                        icon = if (inList) Icons.Filled.Check else Icons.Filled.Add,
                        onClick = { state.toggleMyList(item.id) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = if (favorite) "Favorited" else "Favorite",
                        icon = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        onClick = { state.toggleFavorite(item.id) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(28.dp))
                Text("Cast", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(item.cast) { name ->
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

        if (item.isEpisodic) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text("Episodes", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    if (item.seasons > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((1..item.seasons).toList()) { s ->
                                GlassChip("Season $s", season == s, { season = s })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
            items(item.episodes, key = { it.number }) { episode ->
                val epProgress = progress?.takeIf { it.episodeNumber == episode.number }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 5.dp),
                    cornerRadius = 20.dp,
                    onClick = { onPlay(item, episode.number) }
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
                                "S$season E${episode.number} • ${episode.title}",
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
                Text("More Details", color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        DetailRow("Type", item.type.label)
                        DetailRow("Release Year", item.year.toString())
                        DetailRow("Language", item.language)
                        DetailRow("Age Classification", item.ageRating)
                        DetailRow("Runtime", item.runtimeLabel)
                        if (item.type.name == "ANIME") {
                            DetailRow("Dubbed", if (item.dubbed) "Yes" else "No")
                            DetailRow("Subbed", if (item.subbed) "Yes" else "No")
                        }
                        DetailRow("Genres", item.genres.joinToString(", "), last = true)
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
            PosterRail("Similar Titles", Catalog.similarTo(item), onOpen)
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
// PLAYER
// ---------------------------------------------------------------------------

@Composable
fun PlayerScreen(
    item: TitleItem,
    startEpisode: Int,
    state: AppState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val source = remember(item.id) { StreamingConfig.sourceFor(item.id) }

    var episode by remember { mutableIntStateOf(startEpisode) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableStateOf(0f) }
    var speed by remember { mutableStateOf(1f) }
    var quality by remember { mutableStateOf(state.playbackQuality) }
    var audioLanguage by remember { mutableStateOf(state.language) }
    var subtitlesOn by remember { mutableStateOf(true) }
    var landscape by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(source.url))
            prepare()
            playWhenReady = true
        }
    }

    val episodeItem = item.episodes.firstOrNull { it.number == episode }
    val hasNext = item.isEpisodic && episode < item.episodes.size

    fun saveProgressNow() {
        val dur = player.duration
        if (dur > 0) {
            state.saveProgress(item.id, episode, player.currentPosition, dur)
        }
    }

    fun goNextEpisode() {
        if (!hasNext) return
        saveProgressNow()
        episode += 1
        player.setMediaItem(MediaItem.fromUri(source.url))
        player.prepare()
        player.seekTo(0)
        player.playWhenReady = true
        state.recordWatch(item.id, episode)
    }

    // Resume + record watch once
    LaunchedEffect(Unit) {
        val saved = state.progressFor(item.id)
        if (saved != null && saved.episodeNumber == startEpisode && saved.positionMs > 5_000) {
            player.seekTo(saved.positionMs)
        }
        state.recordWatch(item.id, startEpisode)
    }

    // Player state listener (ended -> autoplay next)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) saveProgressNow()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    saveProgressNow()
                    if (state.autoPlayNext && hasNext) goNextEpisode()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            saveProgressNow()
            player.removeListener(listener)
            player.release()
        }
    }

    // Position polling
    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) {
                positionMs = player.currentPosition.coerceAtLeast(0)
            }
            durationMs = player.duration.coerceAtLeast(0)
            bufferedMs = player.bufferedPosition.coerceAtLeast(0)
            delay(400)
        }
    }

    // Auto-hide controls
    LaunchedEffect(controlsVisible, lastInteraction, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(3500)
            if (System.currentTimeMillis() - lastInteraction >= 3400) {
                controlsVisible = false
            }
        }
    }

    // Immersive mode while playing
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Sample caption line (honest placeholder until licensed subtitles arrive)
        if (subtitlesOn && isPlaying) {
            Text(
                text = "[ Sample captions • ${state.subtitleLanguage} ]",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (controlsVisible) 132.dp else 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // Skip intro (first 90 seconds)
        if (positionMs in 1..90_000 && durationMs > 180_000) {
            GlassButton(
                text = "Skip Intro",
                onClick = {
                    poke()
                    player.seekTo(90_000)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = if (controlsVisible) 150.dp else 40.dp)
            )
        }

        if (controlsVisible) {
            // Top bar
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
                            "S1 E${episodeItem.number} • ${episodeItem.title}",
                            color = R2.TextSecondary, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (source.isSample) {
                        Text(source.label, color = R2.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Center transport controls
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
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
            }

            // Bottom controls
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
                        MetaText(
                            "Buffered ${formatTime(bufferedMs)}",
                            color = R2.TextMuted, size = 11
                        )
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
                    PlayerMenuButton(
                        icon = Icons.Filled.HighQuality,
                        label = quality,
                        options = listOf("Auto", "1080p", "720p", "480p", "360p"),
                        selected = quality,
                        onSelect = { q ->
                            poke()
                            quality = q
                            state.playbackQuality = q
                            state.saveSettings()
                        }
                    )
                    PlayerMenuButton(
                        icon = Icons.Filled.Language,
                        label = audioLanguage,
                        options = listOf("Hindi", "English", "Japanese", "Korean"),
                        selected = audioLanguage,
                        onSelect = { lang ->
                            poke()
                            audioLanguage = lang
                        }
                    )
                    GlassIconButton(
                        icon = Icons.Filled.ClosedCaption,
                        contentDescription = "Subtitles ${if (subtitlesOn) "on" else "off"}",
                        onClick = {
                            poke()
                            subtitlesOn = !subtitlesOn
                        },
                        size = 42.dp, iconSize = 20.dp,
                        filled = subtitlesOn
                    )
                    if (hasNext) {
                        Spacer(Modifier.width(6.dp))
                        GlassIconButton(
                            icon = Icons.Filled.SkipNext,
                            contentDescription = "Next episode",
                            onClick = {
                                poke()
                                goNextEpisode()
                            },
                            size = 42.dp, iconSize = 22.dp
                        )
                    }
                    Spacer(Modifier.width(6.dp))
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
                    if (source.isSample) {
                        Spacer(Modifier.weight(1f))
                        MetaText("Quality applies to licensed streams", color = R2.TextMuted, size = 10)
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
                            color = if (option == selected) Color.White else R2.TextSecondary,
                            fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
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
