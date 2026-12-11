package com.gyan.r2pro.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.TitleItem
import com.gyan.r2pro.data.WatchProgress
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural cinematic poster artwork.
 *
 * Every catalog title is an original fictional work, so its artwork is drawn
 * in Compose from a deterministic seed: layered night-sky gradients, a moon,
 * fog banks, and a silhouette scene (ridges / skyline / waves / spires)
 * unique to the title. Zero bundled image bytes, always crisp, and it keeps
 * the black cinematic identity consistent across the whole catalog.
 * Stage 4 swaps this for TMDB poster/backdrop URLs behind the same composable.
 */

private data class Palette(val sky: List<Color>, val glow: Color, val silhouette: Color)

private val palettes = listOf(
    Palette(listOf(Color(0xFF1B2A4A), Color(0xFF0A0F1E), Color(0xFF050609)), Color(0xFF8FB7FF), Color(0xFF060A14)),
    Palette(listOf(Color(0xFF3A1E3F), Color(0xFF160B22), Color(0xFF050609)), Color(0xFFFF9EC6), Color(0xFF0D0614)),
    Palette(listOf(Color(0xFF0E3A3A), Color(0xFF07201F), Color(0xFF050609)), Color(0xFF7FE8D4), Color(0xFF04120F)),
    Palette(listOf(Color(0xFF4A2A14), Color(0xFF221106), Color(0xFF050609)), Color(0xFFFFC98A), Color(0xFF140A03)),
    Palette(listOf(Color(0xFF232946), Color(0xFF0E1128), Color(0xFF050609)), Color(0xFFB8C1FF), Color(0xFF070A18)),
    Palette(listOf(Color(0xFF3F1620), Color(0xFF1C0A10), Color(0xFF050609)), Color(0xFFFF8A8A), Color(0xFF12050A)),
    Palette(listOf(Color(0xFF14342B), Color(0xFF081A14), Color(0xFF050609)), Color(0xFF9AE6B4), Color(0xFF04100B)),
    Palette(listOf(Color(0xFF2E2A4A), Color(0xFF12101F), Color(0xFF050609)), Color(0xFFD6BCFA), Color(0xFF0A0914))
)

@Composable
fun TitleArtwork(
    item: TitleItem,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    cornerRadius: Int = 18,
    preferBackdrop: Boolean = false
) {
    val palette = palettes[item.artSeed % palettes.size]
    val scene = item.artSeed % 4
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius.dp))
            .border(1.dp, R2.GlassBorder, RoundedCornerShape(cornerRadius.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val rnd = Random(item.artSeed * 7919)

            // Night sky
            drawRect(Brush.verticalGradient(palette.sky, startY = 0f, endY = h))

            // Stars
            repeat(46) {
                val x = rnd.nextFloat() * w
                val y = rnd.nextFloat() * h * 0.55f
                val r = 0.8f + rnd.nextFloat() * 1.8f
                drawCircle(Color.White.copy(alpha = 0.25f + rnd.nextFloat() * 0.55f), r, Offset(x, y))
            }

            // Moon + halo
            val moonX = w * (0.22f + rnd.nextFloat() * 0.56f)
            val moonY = h * (0.16f + rnd.nextFloat() * 0.14f)
            val moonR = w * 0.11f
            drawCircle(
                Brush.radialGradient(
                    listOf(palette.glow.copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(moonX, moonY), radius = moonR * 3.4f
                ),
                radius = moonR * 3.4f, center = Offset(moonX, moonY)
            )
            drawCircle(Color(0xFFF4F7FC), moonR, Offset(moonX, moonY))
            drawCircle(palette.sky[0].copy(alpha = 0.55f), moonR * 0.82f, Offset(moonX + moonR * 0.45f, moonY - moonR * 0.18f))

            // Fog banks
            repeat(3) { i ->
                val fy = h * (0.42f + i * 0.16f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFB9C9DE).copy(alpha = 0.13f), Color.Transparent),
                        center = Offset(w * (0.25f + 0.25f * i), fy), radius = w * 0.7f
                    ),
                    radius = w * 0.7f, center = Offset(w * (0.25f + 0.25f * i), fy)
                )
            }

            // Silhouette scene
            val base = h * 0.98f
            when (scene) {
                0 -> { // Mountain ridges, two depths
                    listOf(0.62f to 0.55f, 0.76f to 1f).forEach { (top, alpha) ->
                        val path = Path().apply {
                            moveTo(0f, base)
                            var x = 0f
                            while (x < w) {
                                val peakY = h * top - rnd.nextFloat() * h * 0.16f
                                lineTo(x + w * 0.09f, peakY)
                                lineTo(x + w * 0.18f, h * top + rnd.nextFloat() * h * 0.05f)
                                x += w * 0.18f
                            }
                            lineTo(w, base)
                            close()
                        }
                        drawPath(path, palette.silhouette.copy(alpha = alpha))
                    }
                }
                1 -> { // City skyline with lit windows
                    var x = -w * 0.02f
                    while (x < w) {
                        val bw = w * (0.10f + rnd.nextFloat() * 0.10f)
                        val bh = h * (0.22f + rnd.nextFloat() * 0.34f)
                        drawRect(palette.silhouette, Offset(x, base - bh), androidx.compose.ui.geometry.Size(bw, bh))
                        // windows
                        var wy = base - bh + h * 0.03f
                        while (wy < base - h * 0.03f) {
                            var wx = x + bw * 0.18f
                            while (wx < x + bw * 0.85f) {
                                if (rnd.nextFloat() > 0.45f) {
                                    drawRect(
                                        palette.glow.copy(alpha = 0.75f),
                                        Offset(wx, wy),
                                        androidx.compose.ui.geometry.Size(w * 0.012f, h * 0.012f)
                                    )
                                }
                                wx += bw * 0.24f
                            }
                            wy += h * 0.045f
                        }
                        x += bw + w * 0.015f
                    }
                }
                2 -> { // Ocean waves
                    repeat(4) { layer ->
                        val top = h * (0.58f + layer * 0.11f)
                        val path = Path().apply {
                            moveTo(0f, base)
                            var x = 0f
                            while (x <= w) {
                                val y = top + sin((x / w) * 6.28f * (1.2f + layer * 0.35f) + layer * 1.7f) * h * 0.022f
                                lineTo(x, y)
                                x += w * 0.04f
                            }
                            lineTo(w, base)
                            close()
                        }
                        drawPath(path, palette.silhouette.copy(alpha = 0.45f + layer * 0.18f))
                    }
                    // Moon reflection
                    drawRect(
                        Brush.verticalGradient(
                            listOf(palette.glow.copy(alpha = 0.35f), Color.Transparent),
                            startY = h * 0.58f, endY = base
                        ),
                        Offset(moonX - w * 0.035f, h * 0.58f),
                        androidx.compose.ui.geometry.Size(w * 0.07f, base - h * 0.58f)
                    )
                }
                else -> { // Spires / towers
                    var x = w * 0.04f
                    while (x < w * 0.95f) {
                        val tw = w * (0.07f + rnd.nextFloat() * 0.06f)
                        val th = h * (0.30f + rnd.nextFloat() * 0.38f)
                        val path = Path().apply {
                            moveTo(x, base)
                            lineTo(x, base - th)
                            lineTo(x + tw / 2f, base - th - h * 0.10f)
                            lineTo(x + tw, base - th)
                            lineTo(x + tw, base)
                            close()
                        }
                        drawPath(path, palette.silhouette)
                        drawCircle(palette.glow.copy(alpha = 0.9f), w * 0.012f, Offset(x + tw / 2f, base - th * 0.72f))
                        x += tw + w * (0.05f + rnd.nextFloat() * 0.08f)
                    }
                }
            }

            // Bottom shade for typography legibility
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xB3000000)),
                    startY = h * 0.55f, endY = h
                )
            )
        }

        // Remote metadata artwork (TMDB/AniList) overlays procedural art.
        val remoteUrl = if (preferBackdrop) item.backdropUrl ?: item.posterUrl else item.posterUrl
        // Data saver: never download remote artwork; procedural art only.
        if (!remoteUrl.isNullOrBlank() && !LocalDataSaver.current) {
            RemotePosterImage(remoteUrl, item.title)
        }

        if (showTitle) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = item.type.label.uppercase(),
                    color = palette.glow,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.title,
                    color = R2.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Premium poster card used in every rail and grid.
 *  Long-press opens Like / Not Interested actions when [onLongClick] is set. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    item: TitleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Int = 132,
    onLongClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(width.dp)
            .semantics {
                contentDescription = "${item.title}, ${item.type.label}, " +
                    "rated ${item.rating}, ${item.year}, age ${item.ageRating}"
            }
            .pressScale(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shadow(14.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black, spotColor = Color.Black)
        ) {
            TitleArtwork(item, modifier = Modifier.fillMaxSize())
            if (item.availability != Availability.SAMPLE_PREVIEW) {
                AvailabilityBadge(
                    item.availability,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = R2.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD479), modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            MetaText("${item.rating}  •  ${item.year}  •  ${item.genres.firstOrNull() ?: ""}")
        }
    }
}

/** Continue Watching card: wide artwork, progress bar, play button. */
@Composable
fun ContinueCard(
    item: TitleItem,
    progress: WatchProgress,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    GlassCard(
        modifier = modifier.width(248.dp),
        cornerRadius = 22.dp,
        onClick = onOpen
    ) {
        Column {
            Box {
                TitleArtwork(
                    item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f),
                    showTitle = false,
                    cornerRadius = 0
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0x59000000))
                        .border(1.dp, R2.GlassBorder, CircleShape)
                        .clickable { onPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Resume ${item.title}", tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    item.title, color = R2.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val epLabel = if (progress.episodeNumber > 0) {
                    val ep = item.episodes.firstOrNull { it.number == progress.episodeNumber }
                    "S1 E${progress.episodeNumber}" + (ep?.let { " • ${it.title}" } ?: "")
                } else {
                    "${item.year} • ${item.runtimeLabel}"
                }
                MetaText(epLabel)
                Spacer(Modifier.height(10.dp))
                // Progress track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(R2.Accent)
                    )
                }
                Spacer(Modifier.height(6.dp))
                val remainMin = ((progress.durationMs - progress.positionMs) / 60000).coerceAtLeast(0)
                MetaText("$remainMin min left", color = R2.TextMuted)
            }
        }
    }
}

/** Horizontal poster rail with section header. */
@Composable
fun PosterRail(
    title: String,
    items: List<TitleItem>,
    onOpen: (TitleItem) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    onLongPress: ((TitleItem) -> Unit)? = null
) {
    if (items.isEmpty()) return
    SectionHeader(title, onSeeAll = onSeeAll)
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
    ) {
        items(items, key = { it.id }) { item ->
            PosterCard(
                item,
                onClick = { onOpen(item) },
                onLongClick = onLongPress?.let { handler -> { handler(item) } }
            )
        }
    }
    Spacer(Modifier.height(26.dp))
}

/** Honest availability badge (Stage 4): metadata never implies streaming. */
@Composable
fun AvailabilityBadge(availability: Availability, modifier: Modifier = Modifier) {
    val (bg, fg) = when (availability) {
        Availability.LICENSED_AVAILABLE -> Color(0xFF1E4634) to Color(0xFF9AE6B4)
        Availability.COMING_SOON -> Color(0xFF4A3A14) to Color(0xFFFFD479)
        Availability.UNAVAILABLE -> Color(0xFF4A1E24) to Color(0xFFFF9E9E)
        Availability.METADATA_ONLY -> Color(0xFF232B3A) to Color(0xFFB8C6DB)
        Availability.SAMPLE_PREVIEW -> Color(0xFF2A2A33) to Color(0xFFD8DCE6)
    }
    Text(
        text = availability.label.uppercase(),
        color = fg, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg.copy(alpha = 0.88f))
            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

private val posterMemoryCache = mutableMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()

/** Minimal remote poster loader (no extra dependency); procedural art is the fallback. */
@Composable
private fun RemotePosterImage(url: String, title: String) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = posterMemoryCache[url], key1 = url
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openStream().use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()?.also { posterMemoryCache[url] = it }
            }
        }
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
