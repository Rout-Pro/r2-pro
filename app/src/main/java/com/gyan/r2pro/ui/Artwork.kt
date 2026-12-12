package com.gyan.r2pro.ui

import android.graphics.BitmapFactory
import android.graphics.Bitmap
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
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gyan.r2pro.R
import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.TitleItem
import com.gyan.r2pro.data.WatchProgress
import java.net.HttpURLConnection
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



/**
 * Bundled cinematic artwork (v2.1.0 redesign): the 7 WebP images shipped in
 * res/drawable-nodpi, mapped per catalog title by theme. Titles not in this
 * map (admin-added / imported) keep the procedural artwork below as fallback.
 * Crop alignment varies by artSeed so reused images do not look identical.
 */
private val bundledArt: Map<String, Int> = mapOf(
    "neon-ronin" to R.drawable.art_preview_hero,
    "crimson-dojo" to R.drawable.art_preview_hero,
    "the-glass-alchemist" to R.drawable.art_preview_hero,
    "moonfall-city" to R.drawable.art_preview_city,
    "midnight-harbor" to R.drawable.art_preview_city,
    "ghost-frequency" to R.drawable.art_preview_city,
    "the-ninth-precinct" to R.drawable.art_preview_city,
    "seoul-after-midnight" to R.drawable.art_preview_city,
    "the-silent-tide" to R.drawable.art_tide,
    "monsoon-letters" to R.drawable.art_tide,
    "spirit-line" to R.drawable.art_tide,
    "the-last-cartographer" to R.drawable.art_tide,
    "ashen-crown" to R.drawable.art_crown,
    "crown-of-salt" to R.drawable.art_crown,
    "paper-kingdoms" to R.drawable.art_crown,
    "iron-and-ivy" to R.drawable.art_crown,
    "velvet-heist" to R.drawable.art_heist,
    "laugh-track" to R.drawable.art_heist,
    "haunted-reel" to R.drawable.art_heist,
    "orbit-nine" to R.drawable.art_orbit,
    "starforge-academy" to R.drawable.art_orbit,
    "mecha-heart" to R.drawable.art_orbit,
    "desert-runner" to R.drawable.art_orbit,
    "sky-pirates-junior" to R.drawable.art_preview_wide
)

/** Wide landscape art used for hero/backdrop slots when available. */
private val bundledBackdrop: Map<String, Int> = mapOf(
    "neon-ronin" to R.drawable.art_preview_hero,
    "moonfall-city" to R.drawable.art_preview_wide,
    "sky-pirates-junior" to R.drawable.art_preview_wide
)

/**
 * Normalized (0..1) poster geometry for one seed, computed once and
 * remembered. Previously every Canvas draw re-ran Random and rebuilt all
 * star/building/window coordinates, which made scrolling rails redraw
 * hundreds of computed points per poster per frame.
 */
private class ArtGeometry(seed: Int, scene: Int) {
    // x, y, radius, alpha per star (fractions of width/height)
    val stars: FloatArray
    val moonFx: Float
    val moonFy: Float
    // Scene payloads; only the active scene's list is filled.
    val ridges: List<List<Offset>> = mutableListOf()
    val buildings: List<FloatArray> = mutableListOf() // x, w, h fractions
    val windows: List<Offset> = mutableListOf()       // x, y fractions
    val spires: List<FloatArray> = mutableListOf()    // x, w, h fractions

    init {
        val rnd = Random(seed * 7919)
        stars = FloatArray(46 * 4)
        for (i in 0 until 46) {
            stars[i * 4] = rnd.nextFloat()
            stars[i * 4 + 1] = rnd.nextFloat() * 0.55f
            stars[i * 4 + 2] = 0.8f + rnd.nextFloat() * 1.8f
            stars[i * 4 + 3] = 0.25f + rnd.nextFloat() * 0.55f
        }
        moonFx = 0.22f + rnd.nextFloat() * 0.56f
        moonFy = 0.16f + rnd.nextFloat() * 0.14f
        when (scene) {
            0 -> {
                val out = ridges as MutableList<List<Offset>>
                listOf(0.62f, 0.76f).forEach { top ->
                    val pts = mutableListOf<Offset>()
                    var x = 0f
                    while (x < 1f) {
                        pts += Offset(x + 0.09f, top - rnd.nextFloat() * 0.16f)
                        pts += Offset(x + 0.18f, top + rnd.nextFloat() * 0.05f)
                        x += 0.18f
                    }
                    out += pts
                }
            }
            1 -> {
                val outB = buildings as MutableList<FloatArray>
                val outW = windows as MutableList<Offset>
                var x = -0.02f
                while (x < 1f) {
                    val bw = 0.10f + rnd.nextFloat() * 0.10f
                    val bh = 0.22f + rnd.nextFloat() * 0.34f
                    outB += floatArrayOf(x, bw, bh)
                    var wy = 0.98f - bh + 0.03f
                    while (wy < 0.98f - 0.03f) {
                        var wx = x + bw * 0.18f
                        while (wx < x + bw * 0.85f) {
                            if (rnd.nextFloat() > 0.45f) outW += Offset(wx, wy)
                            wx += bw * 0.24f
                        }
                        wy += 0.045f
                    }
                    x += bw + 0.015f
                }
            }
            3 -> {
                val out = spires as MutableList<FloatArray>
                var x = 0.04f
                while (x < 0.95f) {
                    val tw = 0.07f + rnd.nextFloat() * 0.06f
                    val th = 0.30f + rnd.nextFloat() * 0.38f
                    out += floatArrayOf(x, tw, th)
                    x += tw + (0.05f + rnd.nextFloat() * 0.08f)
                }
            }
            else -> Unit // waves are a closed-form sine, nothing to store
        }
    }
}

@Composable
fun TitleArtwork(
    item: TitleItem,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    cornerRadius: Int = 18,
    preferBackdrop: Boolean = false
) {
    // mod(), not %: a negative artSeed (bad import / admin data) made the
    // palette index negative and crashed composition.
    val palette = palettes[item.artSeed.mod(palettes.size)]
    val scene = item.artSeed.mod(4)
    val geometry = remember(item.artSeed, scene) { ArtGeometry(item.artSeed, scene) }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius.dp) }
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, R2.GlassBorder, shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Night sky
            drawRect(Brush.verticalGradient(palette.sky, startY = 0f, endY = h))

            // Stars (precomputed normalized geometry)
            val stars = geometry.stars
            for (i in 0 until 46) {
                drawCircle(
                    Color.White.copy(alpha = stars[i * 4 + 3]),
                    stars[i * 4 + 2],
                    Offset(stars[i * 4] * w, stars[i * 4 + 1] * h)
                )
            }

            // Moon + halo
            val moonX = w * geometry.moonFx
            val moonY = h * geometry.moonFy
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
                    geometry.ridges.forEachIndexed { layer, points ->
                        val path = Path().apply {
                            moveTo(0f, base)
                            points.forEach { lineTo(it.x * w, it.y * h) }
                            lineTo(w, base)
                            close()
                        }
                        drawPath(
                            path,
                            palette.silhouette.copy(alpha = if (layer == 0) 0.55f else 1f)
                        )
                    }
                }
                1 -> { // City skyline with lit windows
                    geometry.buildings.forEach { b ->
                        drawRect(
                            palette.silhouette,
                            Offset(b[0] * w, base - b[2] * h),
                            androidx.compose.ui.geometry.Size(b[1] * w, b[2] * h)
                        )
                    }
                    geometry.windows.forEach { win ->
                        drawRect(
                            palette.glow.copy(alpha = 0.75f),
                            Offset(win.x * w, win.y * h),
                            androidx.compose.ui.geometry.Size(w * 0.012f, h * 0.012f)
                        )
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
                    geometry.spires.forEach { sp ->
                        val x = sp[0] * w
                        val tw = sp[1] * w
                        val th = sp[2] * h
                        val path = Path().apply {
                            moveTo(x, base)
                            lineTo(x, base - th)
                            lineTo(x + tw / 2f, base - th - h * 0.10f)
                            lineTo(x + tw, base - th)
                            lineTo(x + tw, base)
                            close()
                        }
                        drawPath(path, palette.silhouette)
                        drawCircle(
                            palette.glow.copy(alpha = 0.9f), w * 0.012f,
                            Offset(x + tw / 2f, base - th * 0.72f)
                        )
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

        // Bundled cinematic artwork overlays the procedural scene; the
        // procedural canvas stays underneath as the instant placeholder.
        val bundledRes = if (preferBackdrop) {
            bundledBackdrop[item.id] ?: bundledArt[item.id]
        } else {
            bundledArt[item.id]
        }
        if (bundledRes != null) {
            val hBias = ((item.artSeed.mod(5)) - 2) * 0.22f
            val vBias = if (preferBackdrop) -0.35f else ((item.artSeed.mod(3)) - 1) * 0.25f
            Image(
                painter = painterResource(bundledRes),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(hBias, vBias),
                modifier = Modifier.fillMaxSize()
            )
            // Bottom shade so overlay typography stays legible on real art.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x99000000)),
                            startY = 240f
                        )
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
                    .padding(10.dp)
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
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = R2.DisplayFont,
                    lineHeight = 17.sp,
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
    width: Int = 116,
    onLongClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(width.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${item.title}, ${item.type.label}, " +
                    "rated ${item.rating}, ${item.year}, age ${item.ageRating}"
            }
            .pressScale(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shadow(8.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
        ) {
            TitleArtwork(item, modifier = Modifier.fillMaxSize())
            if (item.availability != Availability.SAMPLE_PREVIEW) {
                AvailabilityBadge(
                    item.availability,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = item.title,
            color = R2.TextPrimary,
            fontSize = 12.5.sp,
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
        modifier = modifier.width(228.dp),
        cornerRadius = 18.dp,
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
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0x59000000))
                        .border(1.dp, R2.GlassBorder, CircleShape)
                        .clickable(role = Role.Button) { onPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Resume ${item.title}", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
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
                            .fillMaxWidth(
                                // Guard NaN / out-of-range fractions from
                                // corrupt saved progress: fillMaxWidth(NaN)
                                // crashes layout.
                                if (progress.fraction.isNaN()) 0f
                                else progress.fraction.coerceIn(0f, 1f)
                            )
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
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.id }) { item ->
            PosterCard(
                item,
                onClick = { onOpen(item) },
                onLongClick = onLongPress?.let { handler -> { handler(item) } }
            )
        }
    }
    Spacer(Modifier.height(22.dp))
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
        color = fg, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg.copy(alpha = 0.88f))
            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

/**
 * Bounded poster cache. The old unbounded, unsynchronized HashMap grew
 * forever with full-size bitmaps (OOM risk on long sessions) and was
 * mutated from IO threads while the main thread read it.
 */
private val posterMemoryCache =
    object : LinkedHashMap<String, androidx.compose.ui.graphics.ImageBitmap>(
        48, 0.75f, true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, androidx.compose.ui.graphics.ImageBitmap>
        ): Boolean = size > 48
    }

private fun cachedPoster(url: String) =
    synchronized(posterMemoryCache) { posterMemoryCache[url] }

private fun storePoster(url: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) {
    synchronized(posterMemoryCache) { posterMemoryCache[url] = bitmap }
}

/** Downloads + downsamples a poster; null on any failure (procedural art shows). */
private fun fetchPoster(url: String): androidx.compose.ui.graphics.ImageBitmap? {
    if (!url.startsWith("https://")) return null
    var connection: HttpURLConnection? = null
    return runCatching {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
        }
        if (connection!!.responseCode !in 200..299) return null
        // Cap the payload so a hostile/huge image cannot OOM the app:
        // read at most 8 MB + 1 byte and reject anything larger.
        val bytes = connection!!.inputStream.use { input ->
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > 8 * 1024 * 1024) return null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 360 &&
            bounds.outHeight / (sample * 2) >= 540
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull().also { connection?.disconnect() }
}

/** Minimal remote poster loader (no extra dependency); procedural art is the fallback. */
@Composable
private fun RemotePosterImage(url: String, title: String) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = cachedPoster(url), key1 = url
    ) {
        if (value == null) {
            value = cachedPoster(url) ?: withContext(Dispatchers.IO) {
                fetchPoster(url)?.also { storePoster(url, it) }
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
