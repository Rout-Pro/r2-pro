package com.gyan.r2pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.DownloadRecord
import com.gyan.r2pro.data.DownloadStatus
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.TitleItem
import java.util.Locale

/**
 * Stage 12 — Offline downloads screen + storage management.
 * Real files in app-private storage; completed downloads play offline.
 */

fun formatBytes(rawBytes: Long): String {
    val bytes = rawBytes.coerceAtLeast(0L)
    return when {
    bytes >= 1024L * 1024 * 1024 ->
        String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 ->
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
    }
}

@Composable
fun DownloadsScreen(
    state: AppState,
    onBack: () -> Unit,
    onOpen: (TitleItem) -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onMembership: () -> Unit
) {
    var notice by remember { mutableStateOf<String?>(null) }
    var errorNotice by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val downloads = state.downloads
    // storageBytes() lists files on disk and isOnWifi() queries the
    // ConnectivityManager; both ran on EVERY recomposition, and this screen
    // recomposes on every download-progress tick. Refresh only when the set
    // of downloads / their statuses changes (progress bars show live bytes).
    val storageKey = downloads.joinToString(",") { "${it.id}:${it.status}" }
    val storage = remember(storageKey) { state.downloadEngine.storageBytes() }
    val onWifi = remember(storageKey) { state.downloadEngine.isOnWifi() }
    val canDownload = EntitlementManager.canDownload(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Filled.Download, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Downloads", color = R2.TextPrimary,
                        fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                MetaText(
                    "Downloaded titles play offline from this device. Only " +
                        "sample or licensed assets can be downloaded — never " +
                        "unauthorized sources.",
                    size = 12
                )
                Spacer(Modifier.height(18.dp))

                // Storage management
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Storage, contentDescription = null,
                                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(
                                "Storage", color = R2.TextPrimary,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                formatBytes(storage), color = R2.TextPrimary,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        MetaText(
                            "${downloads.count { it.status == DownloadStatus.COMPLETED }} " +
                                "completed • ${downloads.size} total • " +
                                "quality ${state.downloadQuality} • " +
                                if (state.wifiOnlyDownloads) "Wi-Fi only" else "any network",
                            color = R2.TextMuted, size = 12
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Wifi, contentDescription = null,
                                tint = R2.TextMuted, modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            MetaText(
                                if (onWifi) {
                                    "On Wi-Fi now"
                                } else "Not on Wi-Fi now",
                                color = R2.TextMuted, size = 12
                            )
                        }
                        if (downloads.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            GlassButton(
                                text = "Delete All Downloads",
                                icon = Icons.Filled.Delete,
                                onClick = { confirmDeleteAll = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (!canDownload) {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Lock, contentDescription = null,
                                    tint = R2.TextSecondary, modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Downloads need Premium or Ultimate",
                                    color = R2.TextPrimary, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            GlassButton(
                                text = "View Plans", filled = true,
                                onClick = onMembership, modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                notice?.let {
                    Text(it, color = R2.TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        if (downloads.isEmpty()) {
            item {
                EmptyState(
                    "No downloads yet",
                    "Open any title and tap Download. Completed downloads " +
                        "play offline, even without internet."
                )
            }
        }

        items(downloads, key = { it.id }) { record ->
            DownloadRow(
                record = record,
                state = state,
                onOpen = {
                    val title = state.findTitle(record.titleId)
                    if (title != null) onOpen(title)
                    else errorNotice =
                        "\"${record.titleName}\" is no longer in the catalog. " +
                            "You can delete this download below."
                },
                onPlay = {
                    val title = state.findTitle(record.titleId)
                    if (title != null) onPlay(title, record.episode)
                    else errorNotice =
                        "\"${record.titleName}\" is no longer in the catalog, " +
                            "so it cannot be played. Delete the download to " +
                            "free the space."
                },
                onNotice = { errorNotice = it }
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (confirmDeleteAll) {
        Dialog(onDismissRequest = { confirmDeleteAll = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete all downloads?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "This deletes ${downloads.size} download(s) " +
                            "(${formatBytes(storage)}) from this device. " +
                            "Titles stay in your library."
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete All", filled = true,
                            onClick = {
                                state.downloadEngine.deleteAll()
                                confirmDeleteAll = false
                                notice = "All downloads deleted."
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmDeleteAll = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Errors (e.g. resume blocked by Wi-Fi-only) show as a dialog: the old
    // inline notice sat at the top of the list, off-screen when the user
    // tapped Resume on a row further down, so the button looked dead.
    errorNotice?.let { message ->
        Dialog(onDismissRequest = { errorNotice = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Downloads", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(18.dp))
                    GlassButton(
                        text = "Got It", filled = true,
                        onClick = { errorNotice = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    state: AppState,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onNotice: (String) -> Unit
) {
    val item = state.findTitle(record.titleId)
    var confirmDelete by remember(record.id) { mutableStateOf(false) }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item != null) {
                Box(modifier = Modifier.clickable(role = Role.Button) { onOpen() }) {
                    TitleArtwork(
                        item,
                        modifier = Modifier.width(50.dp).height(72.dp),
                        showTitle = false, cornerRadius = 12
                    )
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    record.titleName, color = R2.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                MetaText(
                    (if (record.episode > 0) "Episode ${record.episode} • " else "") +
                        "${record.quality}" +
                        if (record.isSample) " • sample asset" else " • licensed asset",
                    color = R2.TextMuted, size = 12
                )
                Spacer(Modifier.height(8.dp))
                // Progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                if (record.status == DownloadStatus.COMPLETED) 1f
                                else if (record.fraction.isNaN()) 0f
                                else record.fraction.coerceIn(0f, 1f)
                            )
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (record.status == DownloadStatus.FAILED) {
                                    Color(0xFFFF9E9E)
                                } else R2.Accent
                            )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (record.status == DownloadStatus.COMPLETED) {
                        Icon(
                            Icons.Filled.CheckCircle, contentDescription = null,
                            tint = Color(0xFF9AE6B4), modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    MetaText(
                        when (record.status) {
                            DownloadStatus.COMPLETED ->
                                "Downloaded • ${formatBytes(record.bytesDownloaded)} • offline ready"
                            DownloadStatus.DOWNLOADING ->
                                "Downloading ${formatBytes(record.bytesDownloaded)}" +
                                    if (record.totalBytes > 0) {
                                        " of ${formatBytes(record.totalBytes)} " +
                                            "(${(record.fraction.coerceIn(0f, 1f) * 100).toInt()}%)"
                                    } else ""
                            DownloadStatus.QUEUED -> "Queued"
                            DownloadStatus.PAUSED ->
                                "Paused • ${formatBytes(record.bytesDownloaded)}" +
                                    if (record.totalBytes > 0) {
                                        " of ${formatBytes(record.totalBytes)}"
                                    } else ""
                            DownloadStatus.FAILED -> "Failed"
                        },
                        color = if (record.status == DownloadStatus.FAILED) {
                            Color(0xFFFF9E9E)
                        } else R2.TextSecondary,
                        size = 12
                    )
                }
                record.error?.let { error ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        error, color = Color(0xFFFF9E9E),
                        fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (record.status) {
                    DownloadStatus.COMPLETED -> GlassIconButton(
                        icon = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${record.titleName} offline",
                        filled = true, size = 42.dp, iconSize = 20.dp,
                        onClick = onPlay
                    )
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> GlassIconButton(
                        icon = Icons.Filled.Pause,
                        contentDescription = "Pause download",
                        size = 42.dp, iconSize = 20.dp,
                        onClick = { state.downloadEngine.pause(record.id) }
                    )
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> GlassIconButton(
                        icon = Icons.Filled.Download,
                        contentDescription = "Resume download",
                        filled = true, size = 42.dp, iconSize = 20.dp,
                        onClick = {
                            val error = state.downloadEngine.resume(
                                record.id, state.wifiOnlyDownloads
                            )
                            if (error != null) onNotice(error)
                        }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0x80000000))
                        .border(1.dp, R2.GlassBorder, CircleShape)
                        .clickable(role = Role.Button) { confirmDelete = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Delete download ${record.titleName}",
                        tint = Color.White, modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        Dialog(onDismissRequest = { confirmDelete = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete this download?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "\"${record.titleName}\" will be removed from this " +
                            "device. You can download it again later."
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                confirmDelete = false
                                state.downloadEngine.delete(record.id)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmDelete = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

}
