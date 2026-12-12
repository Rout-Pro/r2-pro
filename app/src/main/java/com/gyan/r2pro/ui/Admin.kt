package com.gyan.r2pro.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.BackendConfig
import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.Episode
import com.gyan.r2pro.data.MetadataQuality
import com.gyan.r2pro.data.PaymentsConfig
import com.gyan.r2pro.data.Permission
import com.gyan.r2pro.data.PlanId
import com.gyan.r2pro.data.Plans
import com.gyan.r2pro.data.PromoCode
import com.gyan.r2pro.data.TitleItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Stage 6 in-app Admin Panel.
 *
 * Role-gated structure with real permission checks in code. Until Supabase
 * admin_roles + RLS are configured this is a clearly labelled LOCAL preview:
 * changes persist on-device and reflect immediately across the app. It never
 * pretends to be server authorization.
 */

private enum class AdminTab(val label: String, val permission: Permission) {
    OVERVIEW("Overview", Permission.VIEW_ANALYTICS),
    TITLES("Titles", Permission.MANAGE_CONTENT),
    GENRES("Genres", Permission.MANAGE_GENRES),
    HOME("Home", Permission.MANAGE_HOME),
    REPORTS("Reports", Permission.MODERATE_REPORTS),
    PLANS("Plans", Permission.MANAGE_PLANS),
    QUALITY("Quality", Permission.MANAGE_CONTENT),
    ERRORS("Errors", Permission.VIEW_SYSTEM),
    SYSTEM("System", Permission.VIEW_SYSTEM),
    CONTROL("Control", Permission.MANAGE_PLATFORM)
}

@Composable
fun AdminScreen(
    state: AppState,
    onBack: () -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    var tab by remember { mutableStateOf(AdminTab.OVERVIEW) }
    // Defense in depth: child profiles must never reach admin actions,
    // even if navigation somehow lands here.
    val childProfile = state.profiles.isNotEmpty() && state.activeProfile.isChild

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Icon(
                    Icons.Filled.AdminPanelSettings, contentDescription = null,
                    tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Admin Panel", color = R2.TextPrimary,
                        fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    MetaText(
                        "${state.adminRole.label} • Local preview mode",
                        color = R2.TextMuted, size = 12
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            MetaText(
                "Changes save on this device and appear across Home, Explore, " +
                    "Search and Details immediately. Server roles + RLS activate " +
                    "when Supabase is configured (${BackendConfig.supabaseStatus}).",
                size = 12
            )
            Spacer(Modifier.height(16.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AdminTab.values().toList(), key = { it.name }) { t ->
                    GlassChip(t.label, tab == t, { tab = t })
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        when {
            childProfile -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                EmptyState(
                    "No permission",
                    "Admin is not available on a child profile. Switch to " +
                        "an adult profile to continue."
                )
            }
            !state.can(tab.permission) -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                EmptyState(
                    "No permission",
                    "Role ${state.adminRole.label} cannot access ${tab.label}. " +
                        "Switch role in Profile to preview other permission sets."
                )
            }
            // Titles gets its own LazyColumn: previously the whole tab was
            // one LazyColumn item, so every title card + artwork composed
            // at once and search typing recomposed all of them.
            tab == AdminTab.TITLES -> Box(modifier = Modifier.weight(1f)) {
                AdminTitles(state, onOpen)
            }
            tab == AdminTab.HOME -> Box(modifier = Modifier.weight(1f)) {
                AdminHome(state)
            }
            else -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                when (tab) {
                    AdminTab.OVERVIEW -> AdminOverview(state)
                    AdminTab.GENRES -> AdminGenres(state)
                    AdminTab.HOME -> Unit // handled above
                    AdminTab.REPORTS -> AdminReports(state, onOpen)
                    AdminTab.PLANS -> AdminPlans(state)
                    AdminTab.QUALITY -> AdminQuality(state, onOpen)
                    AdminTab.ERRORS -> AdminErrors(state)
                    AdminTab.SYSTEM -> AdminSystem(state)
                    AdminTab.CONTROL -> AdminControlCenter(state)
                    AdminTab.TITLES -> Unit // handled above
                }
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(value, color = R2.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            MetaText(label, color = R2.TextMuted, size = 11)
        }
    }
}

@Composable
private fun AdminOverview(state: AppState) {
    val titles = state.catalogTitles
    // Count once per catalog change instead of ~15 full scans per recomposition.
    val counts = remember(titles) {
        listOf(
            titles.count { it.published },
            titles.count { !it.published },
            titles.count { it.type == ContentType.MOVIE },
            titles.count { it.type == ContentType.ANIME },
            titles.count { it.type == ContentType.SERIES }
        )
    }
    val availabilityCounts = remember(titles) {
        Availability.values().associateWith { a -> titles.count { it.availability == a } }
    }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        MetaText("Local platform stats — real numbers from this device only.", size = 12)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Total titles", titles.size.toString(), Modifier.weight(1f))
            StatCard("Published", counts[0].toString(), Modifier.weight(1f))
            StatCard("Unpublished", counts[1].toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Movies", counts[2].toString(), Modifier.weight(1f))
            StatCard("Anime", counts[3].toString(), Modifier.weight(1f))
            StatCard("Series", counts[4].toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Genres", state.genres.size.toString(), Modifier.weight(1f))
            StatCard("In My List", state.myList.size.toString(), Modifier.weight(1f))
            StatCard("History entries", state.history.size.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                "Open reports",
                state.reports.count { !it.resolved }.toString(), Modifier.weight(1f)
            )
            StatCard("Playback errors", state.playbackErrors.size.toString(), Modifier.weight(1f))
            StatCard(
                "Continue watching",
                state.progress.size.toString(), Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text("Availability breakdown", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Availability.values().forEach { availability ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvailabilityBadge(availability)
                        Spacer(Modifier.weight(1f))
                        Text(
                            (availabilityCounts[availability] ?: 0).toString(),
                            color = R2.TextPrimary, fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                MetaText("Sync: ${state.lastSyncStatus}", color = R2.TextMuted, size = 12)
            }
        }
    }
}

@Composable
private fun AdminTitles(state: AppState, onOpen: (TitleItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<TitleItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TitleItem?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val results = remember(query, state.catalogTitles) {
        state.catalogTitles.filter {
            query.isBlank() || it.title.contains(query, ignoreCase = true) ||
                it.type.label.contains(query, ignoreCase = true)
        }
    }
    // setFeatured() requires MANAGE_HOME in the data layer; hide the toggle
    // for roles without it instead of showing a button that does nothing.
    val canFeature = state.can(Permission.MANAGE_HOME)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)
    ) {
        item {
            GlassTextField(query, { query = it.take(80) }, "Search titles", Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "Add Title", icon = Icons.Filled.Add, filled = true,
                onClick = { creating = true }, modifier = Modifier.fillMaxWidth()
            )
            message?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = R2.TextSecondary, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
        }

        items(results, key = { it.id }) { item ->
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .aspectRatio(2f / 3f)
                            .clickable(role = Role.Button) { onOpen(item) }
                    ) {
                        TitleArtwork(item, modifier = Modifier.fillMaxSize(), showTitle = false, cornerRadius = 10)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title, color = R2.TextPrimary, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        MetaText(
                            "${item.type.label} • ${item.year} • " +
                                if (item.published) "Published" else "Unpublished",
                            size = 11
                        )
                        Spacer(Modifier.height(6.dp))
                        AvailabilityBadge(item.availability)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row {
                            if (canFeature) {
                                GlassIconButton(
                                    icon = if (item.featured) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = "Toggle featured ${item.title}",
                                    onClick = { state.setFeatured(item.id, !item.featured) },
                                    size = 40.dp, iconSize = 19.dp, filled = item.featured
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            GlassIconButton(
                                icon = Icons.Filled.Edit,
                                contentDescription = "Edit ${item.title}",
                                onClick = { editing = item },
                                size = 40.dp, iconSize = 19.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            GlassIconButton(
                                icon = Icons.Filled.Delete,
                                contentDescription = "Delete ${item.title}",
                                onClick = { deleteTarget = item },
                                size = 40.dp, iconSize = 19.dp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MetaText("Published", size = 11)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = item.published,
                                onCheckedChange = { state.setPublished(item.id, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = R2.OnAccent,
                                    checkedTrackColor = R2.Accent,
                                    uncheckedThumbColor = R2.TextSecondary,
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                    uncheckedBorderColor = R2.GlassBorder
                                )
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (results.isEmpty()) {
            item {
                EmptyState("No titles match", "Try another search, or add a new title.")
            }
        }
        // Repeat the result message at the end of the list: deleting a
        // title far down used to report at the top, off-screen.
        message?.let { msg ->
            item {
                Spacer(Modifier.height(6.dp))
                Text(msg, color = R2.TextSecondary, fontSize = 13.sp)
            }
        }
    }

    if (creating || editing != null) {
        TitleEditorDialog(
            state = state,
            existing = editing,
            onDismiss = { creating = false; editing = null },
            onSaved = { msg ->
                message = msg
                creating = false
                editing = null
            }
        )
    }

    deleteTarget?.let { target ->
        Dialog(onDismissRequest = { deleteTarget = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete ${target.title}?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("This removes the title from the local catalog immediately.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                message = state.deleteTitle(target.id)
                                    ?: "Deleted ${target.title}"
                                deleteTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { deleteTarget = null },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminGenres(state: AppState) {
    var newGenre by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var removeTarget by remember { mutableStateOf<String?>(null) }
    // One pass over the catalog instead of a full scan per genre row.
    val genreCounts = remember(state.catalogTitles) {
        state.catalogTitles.flatMap { it.genres }.groupingBy { it }.eachCount()
    }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            GlassTextField(newGenre, { newGenre = it.take(40) }, "New genre", Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            GlassButton(
                text = "Add", icon = Icons.Filled.Add, filled = true,
                onClick = {
                    message = state.addGenre(newGenre) ?: "Genre added"
                    if (message == "Genre added") newGenre = ""
                }
            )
        }
        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = R2.TextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        state.genres.forEach { genre ->
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(genre, color = R2.TextPrimary, fontWeight = FontWeight.SemiBold)
                        MetaText(
                            "${genreCounts[genre] ?: 0} titles",
                            color = R2.TextMuted, size = 11
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Filled.Delete,
                        contentDescription = "Remove genre $genre",
                        onClick = { removeTarget = genre },
                        size = 40.dp, iconSize = 19.dp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    removeTarget?.let { genre ->
        Dialog(onDismissRequest = { removeTarget = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Remove genre \"$genre\"?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "${genreCounts[genre] ?: 0} title(s) use this genre. " +
                            "They keep the genre tag; it only leaves the genre list."
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Remove", filled = true,
                            onClick = {
                                state.removeGenre(genre)
                                message = "Genre \"$genre\" removed."
                                removeTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { removeTarget = null },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminHome(state: AppState) {
    val featuredCandidates = remember(state.catalogTitles) {
        state.publishedTitles.sortedByDescending { it.popularity }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)
    ) {
        item {
            Text("Home sections", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MetaText("Toggle and reorder the rails shown on Home. Continue Watching always shows when progress exists.")
            Spacer(Modifier.height(14.dp))
        }
        items(state.homeSectionOrder, key = { it.name }) { section ->
            val index = state.homeSectionOrder.indexOf(section)
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        section.label, color = R2.TextPrimary,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    GlassIconButton(
                        Icons.Filled.ArrowUpward, "Move ${section.label} up",
                        onClick = { state.moveHomeSection(section, true) },
                        size = 40.dp, iconSize = 18.dp,
                        enabled = index > 0
                    )
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(
                        Icons.Filled.ArrowDownward, "Move ${section.label} down",
                        onClick = { state.moveHomeSection(section, false) },
                        size = 40.dp, iconSize = 18.dp,
                        enabled = index < state.homeSectionOrder.lastIndex
                    )
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = section in state.homeSectionsEnabled,
                        onCheckedChange = { state.toggleHomeSection(section, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = R2.OnAccent,
                            checkedTrackColor = R2.Accent,
                            uncheckedThumbColor = R2.TextSecondary,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                            uncheckedBorderColor = R2.GlassBorder
                        )
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        item {
            Spacer(Modifier.height(16.dp))
            Text("Featured / banner titles", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MetaText("Featured titles lead the Home hero panel. With none flagged, top popularity is used.")
            Spacer(Modifier.height(14.dp))
        }
        items(featuredCandidates, key = { it.id }) { item ->
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title, color = R2.TextPrimary, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText("${item.type.label} • Popularity ${item.popularity}", size = 11)
                    }
                    GlassIconButton(
                        icon = if (item.featured) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "Toggle featured ${item.title}",
                        onClick = { state.setFeatured(item.id, !item.featured) },
                        size = 40.dp, iconSize = 20.dp, filled = item.featured
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AdminReports(state: AppState, onOpen: (TitleItem) -> Unit) {
    val format = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        if (state.reports.isEmpty()) {
            EmptyState(
                "No content reports",
                "Reports submitted from a title's details page will appear here."
            )
        }
        state.reports.forEach { report ->
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                report.titleName, color = R2.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            MetaText(
                                "${report.reason} • ${format.format(Date(report.createdAt))}" +
                                    if (report.resolved) " • Resolved" else " • Open",
                                size = 11
                            )
                        }
                        if (!report.resolved) {
                            GlassIconButton(
                                Icons.Filled.Check, "Resolve report",
                                onClick = { state.resolveReport(report.id) },
                                size = 40.dp, iconSize = 20.dp, filled = true
                            )
                        }
                    }
                    state.findTitle(report.titleId)?.let { item ->
                        Spacer(Modifier.height(10.dp))
                        GlassButton(text = "Open Title", onClick = { onOpen(item) })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AdminErrors(state: AppState) {
    val format = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        if (state.playbackErrors.isEmpty()) {
            EmptyState(
                "No playback errors recorded",
                "Player errors on this device will be logged here with their error codes."
            )
        } else {
            GlassButton(
                text = "Clear Error Log", icon = Icons.Filled.Delete,
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            state.playbackErrors.forEach { entry ->
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            entry.titleName +
                                if (entry.episodeNumber > 0) " • E${entry.episodeNumber}" else "",
                            color = R2.TextPrimary, fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        MetaText(
                            "${format.format(Date(entry.at))} • Code ${entry.errorCode}",
                            color = R2.TextMuted, size = 11
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(entry.message, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (confirmClear) {
        Dialog(onDismissRequest = { confirmClear = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Clear playback error log?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("${state.playbackErrors.size} recorded error(s) will be removed from this device.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Clear", filled = true,
                            onClick = {
                                state.clearPlaybackErrors()
                                confirmClear = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmClear = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSystem(state: AppState) {
    var confirmReset by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // storageBytes() walks the whole files dir; it ran on every recomposition.
    val storageMb = remember(state.catalogTitles, state.downloads.size) {
        state.storageBytes() / (1024.0 * 1024.0)
    }
    // Read the real installed version instead of a hardcoded string that
    // goes stale on the next release.
    val appVersion = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            "${info.versionName} ($code)"
        }.getOrDefault("Unknown")
    }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("System health (real local checks)", color = R2.TextPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                HealthRow("App version", appVersion)
                HealthRow("Local storage used", String.format(Locale.US, "%.2f MB", storageMb))
                HealthRow("Catalog titles", state.catalogTitles.size.toString())
                HealthRow("Supabase backend", BackendConfig.supabaseStatus)
                HealthRow("TMDB metadata", BackendConfig.tmdbStatus)
                HealthRow("AniList metadata", "Live (no key required)")
                HealthRow("Cloud sync", state.lastSyncStatus)
                HealthRow("Signed in account", state.accountEmail ?: "Local profile")
                HealthRow("Admin role", state.adminRole.label + " (local preview)")
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "The Supabase service-role key is never embedded in the app. " +
                        "Privileged operations run server-side via RLS + Edge Functions.",
                    color = R2.TextMuted, size = 12
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        GlassButton(
            text = "Reset Catalog to Bundled Originals",
            icon = Icons.Filled.Close,
            // resetCatalogToBundled() requires MANAGE_CONTENT in the data
            // layer; disable instead of silently doing nothing.
            enabled = state.can(Permission.MANAGE_CONTENT),
            onClick = { confirmReset = true },
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (confirmReset) {
        Dialog(onDismissRequest = { confirmReset = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Reset catalog?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("Admin title/genre edits on this device will be discarded.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Reset", filled = true,
                            onClick = {
                                state.resetCatalogToBundled()
                                confirmReset = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmReset = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = R2.TextMuted, fontSize = 12.sp, modifier = Modifier.width(128.dp))
        Text(value, color = R2.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(10.dp))
}

// ---------------------------------------------------------------------------
// Stage 14: Platform Control Center
// ---------------------------------------------------------------------------

/**
 * Real local metrics + truthful integration status + global config +
 * audit log + backup/restore + manually runnable local automation jobs.
 * Nothing here invents server numbers: every value is counted on-device,
 * and unconfigured integrations say NOT CONFIGURED with their unblocker.
 */
@Composable
private fun AdminControlCenter(state: AppState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val format = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }
    var bannerDraft by remember(state.maintenanceBanner) {
        mutableStateOf(state.maintenanceBanner)
    }
    var showImport by remember { mutableStateOf(false) }
    var importNotice by remember { mutableStateOf<String?>(null) }
    var jobNotice by remember { mutableStateOf<String?>(null) }
    var bannerNotice by remember { mutableStateOf<String?>(null) }
    var confirmClearAudit by remember { mutableStateOf(false) }
    // File-system walks, remembered instead of running per recomposition.
    val downloadStorage = remember(state.downloads.size, state.downloads.count { it.status.name == "COMPLETED" }) {
        state.downloadEngine.storageBytes()
    }
    val localStorageMb = remember(state.catalogTitles, state.downloads.size) {
        state.storageBytes() / (1024.0 * 1024.0)
    }

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Text(
            "Platform Control Center", color = R2.TextPrimary,
            fontSize = 17.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        MetaText(
            "Local preview mode: metrics are counted on this device. Server " +
                "metrics activate with Supabase (NOT CONFIGURED)."
        )
        Spacer(Modifier.height(16.dp))

        // Real local metrics
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Local metrics", color = R2.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                HealthRow("Catalog titles", state.catalogTitles.size.toString())
                HealthRow(
                    "Published / playable",
                    "${state.publishedTitles.size} / " +
                        state.catalogTitles.count { it.playable }.toString()
                )
                HealthRow("Local profiles", state.profiles.size.toString())
                HealthRow("Friends (local)", state.friends.size.toString())
                HealthRow("Reviews (local)", state.reviews.size.toString())
                HealthRow("Collections", state.collections.size.toString())
                HealthRow(
                    "Downloads",
                    "${state.downloadEngine.records.count { it.status.name == "COMPLETED" }} " +
                        "completed • ${formatBytes(downloadStorage)}"
                )
                HealthRow("Playback errors", state.playbackErrors.size.toString())
                HealthRow("Open reports", state.reports.count { !it.resolved }.toString())
                HealthRow(
                    "Unread notifications",
                    state.unreadNotificationCount.toString()
                )
                HealthRow(
                    "Local storage",
                    String.format(Locale.US, "%.2f MB", localStorageMb)
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // Integration status — truthful CONFIGURED / NOT CONFIGURED
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Integrations", color = R2.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                HealthRow("Supabase backend", BackendConfig.supabaseStatus)
                HealthRow("TMDB metadata", BackendConfig.tmdbStatus)
                HealthRow("AniList metadata", "Live (no key required)")
                HealthRow("Razorpay payments", PaymentsConfig.status)
                HealthRow(
                    "Licensed streaming",
                    if (BackendConfig.supabaseConfigured) {
                        "Signed URLs via Supabase"
                    } else "NOT CONFIGURED (labeled sample only)"
                )
                HealthRow(
                    "Realtime (Watch Party)",
                    if (BackendConfig.supabaseConfigured) {
                        "Configured"
                    } else "NOT CONFIGURED (needs Supabase Realtime)"
                )
                HealthRow("Server AI (Ask R2)", "NOT CONFIGURED (local engine live)")
                HealthRow("Push notifications", "NOT CONFIGURED (needs FCM)")
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "Unblockers: Supabase project URL + anon key, TMDB API key, " +
                        "Razorpay account + Edge Functions, licensed streaming " +
                        "provider, FCM project. See docs/ENV_CHECKLIST.md.",
                    color = R2.TextMuted, size = 12
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // Global config
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Global config", color = R2.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Maintenance banner", color = R2.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.Medium
                        )
                        MetaText("Shown on Home when on.", size = 12)
                    }
                    Switch(
                        checked = state.maintenanceBannerOn,
                        onCheckedChange = { on ->
                            // Turning on with an empty message silently
                            // snapped back off in the data layer.
                            if (on && bannerDraft.isBlank()) {
                                bannerNotice = "Type a banner message first, then save it."
                            } else {
                                bannerNotice = state.setMaintenanceBanner(bannerDraft, on)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = R2.OnAccent,
                            checkedTrackColor = R2.Accent,
                            uncheckedThumbColor = R2.TextSecondary,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                            uncheckedBorderColor = R2.GlassBorder
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = bannerDraft,
                    onValueChange = { bannerDraft = it.take(200) },
                    label = "Banner message, e.g. New anime drops Friday"
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = "Save Banner Message",
                    icon = Icons.Filled.Check,
                    onClick = {
                        bannerNotice = state.setMaintenanceBanner(
                            bannerDraft, state.maintenanceBannerOn
                        ) ?: "Banner message saved."
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                bannerNotice?.let { notice ->
                    Spacer(Modifier.height(8.dp))
                    Text(notice, color = R2.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Featured rotation", color = R2.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.Medium
                        )
                        MetaText(
                            "Auto-rotate the Home hero every 7 seconds.",
                            size = 12
                        )
                    }
                    Switch(
                        checked = state.featuredRotationOn,
                        onCheckedChange = { state.setFeaturedRotation(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = R2.OnAccent,
                            checkedTrackColor = R2.Accent,
                            uncheckedThumbColor = R2.TextSecondary,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                            uncheckedBorderColor = R2.GlassBorder
                        )
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Automation jobs (real local jobs, manually runnable)
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Automation jobs", color = R2.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "Local jobs run for real on this device. Scheduled/server " +
                        "jobs activate with the backend (NOT CONFIGURED).",
                    size = 12
                )
                Spacer(Modifier.height(14.dp))
                state.automationJobs.forEach { job ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                job.name, color = R2.TextPrimary,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            MetaText(
                                if (job.lastRunAt == 0L) {
                                    "Never run"
                                } else {
                                    "Last run ${format.format(Date(job.lastRunAt))} • " +
                                        job.lastResult
                                },
                                size = 11
                            )
                        }
                        GlassButton(
                            text = "Run",
                            icon = Icons.Filled.PlayArrow,
                            onClick = { jobNotice = state.runAutomationJob(job.id) }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                jobNotice?.let { notice ->
                    Text(
                        notice,
                        // Only PASS results are green; problems were
                        // previously shown in success green too.
                        color = if (notice.startsWith("PASS")) {
                            Color(0xFF9AE6B4)
                        } else Color(0xFFFFD479),
                        fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Backup / restore
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Backup & restore", color = R2.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "Export all local R2 PRO data as JSON via the share sheet. " +
                        "Import validates the backup before restoring.",
                    size = 12
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Export Backup",
                        icon = Icons.Filled.Share,
                        onClick = {
                            val shared = shareText(
                                context,
                                "R2 PRO backup",
                                state.exportBackupJson()
                            )
                            if (!shared) {
                                importNotice = "Export failed: no app could " +
                                    "receive the backup (it may be too large " +
                                    "for the share sheet)."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Import Backup",
                        icon = Icons.Filled.Download,
                        onClick = { showImport = true },
                        modifier = Modifier.weight(1f)
                    )
                }
                importNotice?.let { notice ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        notice, color = Color(0xFFFFD479),
                        fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Audit log
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Audit log", color = R2.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.auditLog.isNotEmpty()) {
                        GlassButton(
                            text = "Clear",
                            icon = Icons.Filled.Delete,
                            onClick = { confirmClearAudit = true }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (state.auditLog.isEmpty()) {
                    MetaText(
                        "No admin actions recorded yet. Title, genre, plan, " +
                            "config and backup actions are logged here."
                    )
                } else {
                    state.auditLog.take(30).forEach { entry ->
                        Text(
                            entry.action, color = R2.TextPrimary,
                            fontSize = 13.sp, fontWeight = FontWeight.Medium
                        )
                        MetaText(
                            "${format.format(Date(entry.at))} • ${entry.role}" +
                                if (entry.detail.isNotBlank()) " • ${entry.detail}" else "",
                            color = R2.TextMuted, size = 11
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (confirmClearAudit) {
        Dialog(onDismissRequest = { confirmClearAudit = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Clear audit log?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("Recorded admin actions on this device will be removed.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Clear", filled = true,
                            onClick = {
                                state.clearAuditLog()
                                confirmClearAudit = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmClearAudit = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showImport) {
        var importText by remember { mutableStateOf("") }
        var importError by remember { mutableStateOf<String?>(null) }
        var confirming by remember { mutableStateOf(false) }
        Dialog(onDismissRequest = { showImport = false }) {
            GlassCard(
                cornerRadius = 20.dp, strong = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        "Import Backup", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    MetaText(
                        "Paste a backup JSON exported from R2 PRO. This " +
                            "replaces local data after validation."
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassTextField(
                        value = importText,
                        onValueChange = {
                            importText = it
                            confirming = false
                            importError = null
                        },
                        label = "Paste backup JSON",
                        singleLine = false
                    )
                    importError?.let { error ->
                        Spacer(Modifier.height(10.dp))
                        Text(error, color = Color(0xFFFF9E9E), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    if (confirming) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "This replaces ALL local R2 PRO data on this " +
                                "device. Tap \"Replace Data\" to confirm.",
                            color = Color(0xFFFFD479), fontSize = 13.sp, lineHeight = 18.sp
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = if (confirming) "Replace Data" else "Validate & Restore",
                            icon = Icons.Filled.Check,
                            filled = true,
                            enabled = importText.isNotBlank(),
                            onClick = {
                                if (!confirming) {
                                    confirming = true
                                } else {
                                    // Keep the dialog (and the pasted text)
                                    // open on failure so the user can fix
                                    // it instead of re-pasting everything.
                                    val error = state.importBackupJson(importText)
                                    if (error == null) {
                                        importNotice = "Backup restored successfully."
                                        showImport = false
                                    } else {
                                        importError = error
                                        confirming = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { showImport = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Title editor
// ---------------------------------------------------------------------------

@Composable
private fun TitleEditorDialog(
    state: AppState,
    existing: TitleItem?,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: ContentType.MOVIE) }
    var year by remember { mutableStateOf((existing?.year ?: 2025).toString()) }
    var rating by remember { mutableStateOf((existing?.rating ?: 8.0).toString()) }
    var runtime by remember { mutableStateOf(existing?.runtimeMin?.toString() ?: "") }
    var seasons by remember { mutableStateOf((existing?.seasons ?: 1).toString()) }
    var language by remember { mutableStateOf(existing?.language ?: "Hindi") }
    var ageRating by remember { mutableStateOf(existing?.ageRating ?: "13+") }
    var genresCsv by remember { mutableStateOf(existing?.genres?.joinToString(", ") ?: "") }
    var castCsv by remember { mutableStateOf(existing?.cast?.joinToString(", ") ?: "") }
    var popularity by remember { mutableStateOf((existing?.popularity ?: 50).toString()) }
    var availability by remember { mutableStateOf(existing?.availability ?: Availability.COMING_SOON) }
    var videoAssetUrl by remember { mutableStateOf(existing?.videoAssetUrl ?: "") }
    var published by remember { mutableStateOf(existing?.published ?: true) }
    var featured by remember { mutableStateOf(existing?.featured ?: false) }
    var dubbed by remember { mutableStateOf(existing?.dubbed ?: false) }
    var subbed by remember { mutableStateOf(existing?.subbed ?: false) }
    var episodes by remember { mutableStateOf(existing?.episodes ?: emptyList()) }
    // Stable per-row keys so episode text fields keep their own state when
    // rows are added/deleted (index-keyed state shifted onto the wrong row).
    var episodeKeys by remember {
        mutableStateOf((existing?.episodes ?: emptyList()).indices.map { it.toLong() })
    }
    var nextEpisodeKey by remember {
        mutableLongStateOf((existing?.episodes?.size ?: 0).toLong())
    }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            cornerRadius = 20.dp, strong = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (existing == null) "Add Title" else "Edit Title",
                        color = R2.TextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    GlassIconButton(Icons.Filled.Close, "Close", onClick = onDismiss, size = 40.dp, iconSize = 19.dp)
                }
                Spacer(Modifier.height(16.dp))

                GlassTextField(title, { title = it.take(120) }, "Title", Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    description, { description = it.take(2000) }, "Description",
                    Modifier.fillMaxWidth(), singleLine = false
                )
                Spacer(Modifier.height(14.dp))
                MetaText("Type", color = R2.TextMuted, size = 11)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ContentType.values().toList()) { t ->
                        GlassChip(t.label, type == t, { type = t })
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(year, { year = it.filter { c -> c.isDigit() }.take(4) }, "Year", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    GlassTextField(rating, { v -> rating = v.filter { c -> c.isDigit() || c == '.' }.take(4) }, "Rating", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                    GlassTextField(popularity, { popularity = it.filter { c -> c.isDigit() }.take(3) }, "Popularity", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (type == ContentType.MOVIE) {
                        GlassTextField(runtime, { runtime = it.filter { c -> c.isDigit() }.take(4) }, "Runtime (min)", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    } else {
                        GlassTextField(seasons, { seasons = it.filter { c -> c.isDigit() }.take(3) }, "Seasons", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    }
                    GlassTextField(language, { language = it.take(40) }, "Language", Modifier.weight(1f))
                    GlassTextField(ageRating, { ageRating = it.take(4) }, "Age rating", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                GlassTextField(genresCsv, { genresCsv = it.take(500) }, "Genres (comma separated)", Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                GlassTextField(castCsv, { castCsv = it.take(1000) }, "Cast (comma separated)", Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                MetaText("Availability", color = R2.TextMuted, size = 11)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Availability.values().toList()) { a ->
                        GlassChip(a.label, availability == a, { availability = a })
                    }
                }
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    videoAssetUrl, { videoAssetUrl = it.trim().take(500) },
                    "Licensed video asset URL / reference", Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "Only add assets R2 PRO owns or is licensed to stream. " +
                        "Licensed Available without an asset keeps Play disabled.",
                    color = R2.TextMuted, size = 11
                )
                Spacer(Modifier.height(14.dp))
                EditorToggle("Published", published) { published = it }
                EditorToggle("Featured on Home", featured) { featured = it }
                if (type == ContentType.ANIME) {
                    EditorToggle("Dubbed", dubbed) { dubbed = it }
                    EditorToggle("Subbed", subbed) { subbed = it }
                }

                if (type != ContentType.MOVIE) {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Episodes (${episodes.size})", color = R2.TextPrimary,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Add Episode", icon = Icons.Filled.Add,
                            onClick = {
                                val nextNumber = (episodes.maxOfOrNull { it.number } ?: 0) + 1
                                episodeKeys = episodeKeys + nextEpisodeKey
                                nextEpisodeKey++
                                episodes = episodes + Episode(
                                    number = nextNumber,
                                    title = "Episode $nextNumber",
                                    durationMin = 24,
                                    audioLanguages = listOf(language.trim().ifBlank { "English" }),
                                    subtitles = listOf("English"),
                                    season = 1,
                                    introStartSec = 5,
                                    introEndSec = 85
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    episodes.forEachIndexed { index, ep ->
                        key(episodeKeys.getOrElse(index) { index.toLong() }) {
                            EpisodeEditorRow(
                                episode = ep,
                                onChange = { updated ->
                                    episodes = episodes.mapIndexed { i, e ->
                                        if (i == index) updated else e
                                    }
                                },
                                onDelete = {
                                    episodes = episodes.filterIndexed { i, _ -> i != index }
                                    episodeKeys = episodeKeys.filterIndexed { i, _ -> i != index }
                                }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Save Title", icon = Icons.Filled.Check, filled = true,
                        onClick = {
                            // Validate here instead of silently substituting
                            // defaults (bad year became 2025, bad rating
                            // became 0.0, "NaN" rating passed the data
                            // layer's range check and corrupted the entry,
                            // and a duplicate name silently overwrote the
                            // existing title with the same slug id).
                            val slug = title.lowercase(Locale.ROOT)
                                .replace(Regex("[^a-z0-9]+"), "-").trim('-')
                            val id = existing?.id
                                ?: slug.ifBlank { "title-${System.currentTimeMillis()}" }
                            val parsedYear = year.toIntOrNull()
                            val parsedRating = rating.toDoubleOrNull()
                            val parsedPopularity = popularity.toIntOrNull()
                            val parsedRuntime = runtime.toIntOrNull()
                            val parsedSeasons = seasons.toIntOrNull()
                            val genreList = genresCsv.split(",")
                                .map { it.trim() }.filter { it.isNotEmpty() }
                                .distinctBy { it.lowercase(Locale.ROOT) }
                            val castList = castCsv.split(",")
                                .map { it.trim() }.filter { it.isNotEmpty() }
                                .distinctBy { it.lowercase(Locale.ROOT) }
                            val ageMatch = Regex("^(\\d{1,2})\\+$")
                                .matchEntire(ageRating.trim())
                            val duplicateEpisode = episodes
                                .groupBy { it.season to it.number }
                                .any { it.value.size > 1 }
                            error = when {
                                title.isBlank() -> "Title is required."
                                existing == null &&
                                    state.catalogTitles.any { it.id == id } ->
                                    "A title with this name already exists " +
                                        "(id \"$id\"). Edit that title instead " +
                                        "of creating a duplicate."
                                parsedYear == null || parsedYear !in 1900..2100 ->
                                    "Year must be between 1900 and 2100."
                                parsedRating == null || !parsedRating.isFinite() ||
                                    parsedRating !in 0.0..10.0 ->
                                    "Rating must be a number between 0 and 10."
                                parsedPopularity == null ||
                                    parsedPopularity !in 0..100 ->
                                    "Popularity must be between 0 and 100."
                                type == ContentType.MOVIE &&
                                    (parsedRuntime == null ||
                                        parsedRuntime !in 1..1000) ->
                                    "Runtime (minutes) is required for a movie " +
                                        "and must be 1-1000."
                                type != ContentType.MOVIE &&
                                    (parsedSeasons == null ||
                                        parsedSeasons !in 1..100) ->
                                    "Seasons must be between 1 and 100."
                                type != ContentType.MOVIE && episodes.isEmpty() ->
                                    "Add at least one episode for a series/anime."
                                episodes.any { it.title.isBlank() } ->
                                    "Every episode needs a title."
                                episodes.any {
                                    it.season !in 1..100 ||
                                        it.number !in 1..10000 ||
                                        it.durationMin !in 1..1000
                                } ->
                                    "Episode season (1-100), number and " +
                                        "duration (1-1000 min) must be valid."
                                episodes.any {
                                    val intro = it.introEndSec
                                    intro != null &&
                                        (intro < 0 || intro > it.durationMin * 60)
                                } ->
                                    "Intro end must be within the episode duration."
                                duplicateEpisode ->
                                    "Two episodes share the same season + number."
                                genreList.isEmpty() ->
                                    "At least one genre is required."
                                genreList.size > 10 || genreList.any { it.length > 40 } ->
                                    "Use at most 10 genres, each 40 characters or less."
                                castList.size > 20 || castList.any { it.length > 60 } ->
                                    "Use at most 20 cast names, each 60 characters or less."
                                ageMatch == null ||
                                    ageMatch.groupValues[1].toInt() !in 0..21 ->
                                    "Age rating must look like 7+, 13+, 16+ or 18+ " +
                                    "(a free-text value would bypass parental age caps)."
                                videoAssetUrl.isNotBlank() &&
                                    (!videoAssetUrl.startsWith("https://") ||
                                        videoAssetUrl.any { it.isWhitespace() }) ->
                                    "Video asset URL must be a valid https:// URL."
                                else -> null
                            }
                            if (error == null) {
                                val item = TitleItem(
                                    id = id,
                                    type = type,
                                    title = title.trim(),
                                    description = description.trim(),
                                    year = parsedYear!!,
                                    genres = genreList,
                                    rating = parsedRating!!,
                                    runtimeMin = if (type == ContentType.MOVIE) {
                                        parsedRuntime
                                    } else null,
                                    seasons = if (type == ContentType.MOVIE) {
                                        0
                                    } else parsedSeasons!!,
                                    episodes = if (type == ContentType.MOVIE) {
                                        emptyList()
                                    } else episodes.map {
                                        it.copy(title = it.title.trim())
                                    },
                                    language = language.trim().ifBlank { "English" },
                                    ageRating = ageRating.trim(),
                                    cast = castList,
                                    popularity = parsedPopularity!!,
                                    addedDaysAgo = existing?.addedDaysAgo ?: 0,
                                    dubbed = if (type == ContentType.ANIME) dubbed else false,
                                    subbed = if (type == ContentType.ANIME) subbed else false,
                                    availability = availability,
                                    videoAssetUrl = videoAssetUrl.trim()
                                        .takeIf { it.isNotEmpty() },
                                    published = published,
                                    featured = featured,
                                    posterUrl = existing?.posterUrl,
                                    backdropUrl = existing?.backdropUrl,
                                    metadataSource = existing?.metadataSource
                                        ?: "R2 PRO Original",
                                    externalId = existing?.externalId,
                                    artSeed = existing?.artSeed
                                        ?: (id.hashCode() and 0x7fffffff) % 997,
                                    regions = existing?.regions ?: listOf("GLOBAL"),
                                    trailerUrl = existing?.trailerUrl
                                )
                                val result = state.upsertTitle(item)
                                if (result != null) error = result
                                else onSaved(
                                    if (existing == null) "Title added" else "Title saved"
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Cancel", onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}


/**
 * One episode's editor fields. Numeric fields keep local text state:
 * binding them straight to Int.toString() made clearing a field snap the
 * old digit back, so retyping "2" over "1" produced "12".
 */
@Composable
private fun EpisodeEditorRow(
    episode: Episode,
    onChange: (Episode) -> Unit,
    onDelete: () -> Unit
) {
    var seasonText by remember { mutableStateOf(episode.season.toString()) }
    var numberText by remember { mutableStateOf(episode.number.toString()) }
    var durationText by remember { mutableStateOf(episode.durationMin.toString()) }
    var introText by remember {
        mutableStateOf(episode.introEndSec?.toString() ?: "")
    }
    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetaText(
                    "S${episode.season} E${episode.number}",
                    color = R2.TextPrimary, size = 12
                )
                Spacer(Modifier.weight(1f))
                GlassIconButton(
                    Icons.Filled.Delete, "Delete episode ${episode.number}",
                    onClick = onDelete,
                    size = 40.dp, iconSize = 18.dp
                )
            }
            Spacer(Modifier.height(8.dp))
            GlassTextField(
                episode.title,
                { v -> onChange(episode.copy(title = v.take(120))) },
                "Episode title", Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    seasonText,
                    { v ->
                        seasonText = v.filter { c -> c.isDigit() }.take(3)
                        seasonText.toIntOrNull()?.let { onChange(episode.copy(season = it)) }
                    },
                    "Season", Modifier.weight(1f), keyboardType = KeyboardType.Number
                )
                GlassTextField(
                    numberText,
                    { v ->
                        numberText = v.filter { c -> c.isDigit() }.take(5)
                        numberText.toIntOrNull()?.let { onChange(episode.copy(number = it)) }
                    },
                    "Number", Modifier.weight(1f), keyboardType = KeyboardType.Number
                )
                GlassTextField(
                    durationText,
                    { v ->
                        durationText = v.filter { c -> c.isDigit() }.take(4)
                        durationText.toIntOrNull()?.let {
                            onChange(episode.copy(durationMin = it))
                        }
                    },
                    "Minutes", Modifier.weight(1f), keyboardType = KeyboardType.Number
                )
                GlassTextField(
                    introText,
                    { v ->
                        introText = v.filter { c -> c.isDigit() }.take(5)
                        onChange(episode.copy(introEndSec = introText.toIntOrNull()))
                    },
                    "Intro ends (s)", Modifier.weight(1f), keyboardType = KeyboardType.Number
                )
            }
        }
    }
}

@Composable
private fun EditorToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = R2.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = R2.OnAccent,
                checkedTrackColor = R2.Accent,
                uncheckedThumbColor = R2.TextSecondary,
                uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                uncheckedBorderColor = R2.GlassBorder
            )
        )
    }
}


// ---------------------------------------------------------------------------
// Stage 9 — Plans, promo codes, payment records (Super Admin)
// ---------------------------------------------------------------------------

@Composable
private fun AdminPlans(state: AppState) {
    var status by remember { mutableStateOf<String?>(null) }
    var promoCode by remember { mutableStateOf("") }
    var promoPercent by remember { mutableStateOf("20") }
    var promoPlan by remember { mutableStateOf(PlanId.PREMIUM) }
    var promoDays by remember { mutableStateOf("30") }
    var promoMax by remember { mutableStateOf("100") }
    var deletePromoTarget by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        MetaText(
            "Plan prices and promo codes save on this device and apply to the " +
                "Membership screen immediately. Razorpay: ${PaymentsConfig.status} — " +
                "real charging needs the create-order + razorpay-webhook Edge " +
                "Functions and server-side secrets.",
            size = 12
        )
        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(18.dp))

        Text("Plan Configuration", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Plans.definitions.forEach { plan ->
            var priceText by remember(plan.id, state.planPriceOverrides[plan.id.name]) {
                mutableStateOf(
                    (state.planPriceOverrides[plan.id.name] ?: plan.defaultPriceInr).toString()
                )
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                plan.id.label, color = R2.TextPrimary,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                            MetaText(
                                "Quality cap ${plan.qualityCap} • up to " +
                                    "${plan.profilesLimit} profiles",
                                color = R2.TextMuted, size = 11
                            )
                        }
                        if (plan.id == PlanId.FREE) {
                            // Disabling Free would leave non-paying users
                            // with no plan at all; it is always on.
                            MetaText("Always on", color = R2.TextMuted, size = 11)
                        } else Switch(
                            checked = state.isPlanEnabled(plan.id),
                            onCheckedChange = { state.setPlanEnabled(plan.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = R2.OnAccent,
                                checkedTrackColor = R2.Accent,
                                uncheckedThumbColor = R2.TextSecondary,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                uncheckedBorderColor = R2.GlassBorder
                            )
                        )
                    }
                    if (plan.id != PlanId.FREE) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = priceText,
                                    onValueChange = { priceText = it.filter { c -> c.isDigit() }.take(6) },
                                    label = "Monthly price (INR)",
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            GlassButton(
                                text = "Save",
                                icon = Icons.Filled.Check,
                                onClick = {
                                    val price = priceText.toIntOrNull()
                                    status = if (price == null || price <= 0) {
                                        "Price for ${plan.id.label} must be at " +
                                            "least ₹1 (0 would make a paid plan free)."
                                    } else {
                                        state.setPlanPrice(plan.id, price)
                                            ?: "${plan.id.label} price set to ₹$price/month."
                                    }
                                }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(10.dp))
        Text("Promo Codes", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                GlassTextField(
                    value = promoCode,
                    onValueChange = { v ->
                        promoCode = v.uppercase(Locale.ROOT)
                            .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                            .take(24)
                    },
                    label = "Code (e.g. LAUNCH20)",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Plans.definitions.filter { it.id != PlanId.FREE }.forEach { plan ->
                        GlassChip(plan.id.label, promoPlan == plan.id, { promoPlan = plan.id })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = promoPercent,
                            onValueChange = { promoPercent = it.filter { c -> c.isDigit() }.take(2) },
                            label = "Percent off",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = promoDays,
                            onValueChange = { promoDays = it.filter { c -> c.isDigit() }.take(4) },
                            label = "Valid days",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = promoMax,
                            onValueChange = { promoMax = it.filter { c -> c.isDigit() }.take(6) },
                            label = "Max uses",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (state.promoCodes.any {
                        it.code == promoCode.trim().uppercase(Locale.ROOT)
                    } && promoCode.isNotBlank()
                ) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "This code already exists — creating it again " +
                            "replaces its discount, expiry and max uses.",
                        color = Color(0xFFFFD479), fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "Create Promo Code",
                    icon = Icons.Filled.Add,
                    filled = true,
                    onClick = {
                        val percent = promoPercent.toIntOrNull()
                        val days = promoDays.toIntOrNull()
                        val maxUses = promoMax.toIntOrNull()
                        status = when {
                            promoCode.trim().length < 3 ->
                                "Code must be 3-24 characters."
                            percent == null || days == null || maxUses == null ->
                                "Percent, valid days and max uses must be numbers."
                            percent !in 1..90 -> "Percent off must be 1-90."
                            days < 1 || days > 3650 ->
                                "Valid days must be between 1 and 3650."
                            maxUses < 1 -> "Max uses must be at least 1."
                            else -> state.upsertPromo(
                                PromoCode(
                                    code = promoCode,
                                    percentOff = percent,
                                    planId = promoPlan,
                                    expiresAt = System.currentTimeMillis() +
                                        days * 86_400_000L,
                                    maxRedemptions = maxUses
                                )
                            ) ?: "Promo code ${promoCode.trim().uppercase(Locale.ROOT)} created."
                        }
                        if (status?.endsWith("created.") == true) promoCode = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (state.promoCodes.isEmpty()) {
            EmptyState(
                "No promo codes yet",
                "Create one above; users redeem it on the Membership screen. " +
                    "The discount applies at checkout once payments are configured."
            )
        } else {
            state.promoCodes.forEach { promo ->
                val used = state.promoRedemptions.count { it.code == promo.code }
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${promo.code} — ${promo.percentOff}% off ${promo.planId.label}",
                                color = R2.TextPrimary, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            MetaText(
                                "Used $used/${promo.maxRedemptions} • expires " +
                                    SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
                                        .format(Date(promo.expiresAt)) +
                                    if (promo.active) "" else " • disabled",
                                color = R2.TextMuted, size = 11
                            )
                        }
                        GlassIconButton(
                            Icons.Filled.Delete, "Delete ${promo.code}",
                            onClick = { deletePromoTarget = promo.code },
                            size = 40.dp, iconSize = 18.dp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        // Repeat status here: the copy at the top is off-screen when
        // creating/deleting promos further down the tab.
        status?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text("Payment Records", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (state.payments.isEmpty()) {
            EmptyState(
                "No payment records",
                "Records appear only from verified Razorpay webhooks. " +
                    "Current local plan: ${EntitlementManager.currentPlan(state).id.label} " +
                    "(${state.planSource.name.lowercase()})."
            )
        } else {
            state.payments.forEach { payment ->
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${payment.planId.label} • ${payment.status}",
                                color = R2.TextPrimary, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            MetaText(
                                "${payment.provider} • ${payment.providerOrderId}",
                                color = R2.TextMuted, size = 11
                            )
                        }
                        Text(
                            "₹${payment.amountInr}",
                            color = R2.TextPrimary, fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    deletePromoTarget?.let { code ->
        Dialog(onDismissRequest = { deletePromoTarget = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete promo code $code?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("Users will no longer be able to redeem this code.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                state.deletePromo(code)
                                status = "Promo code $code deleted."
                                deletePromoTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { deletePromoTarget = null },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Stage 10 — Metadata quality checks + suggestion review queue
// ---------------------------------------------------------------------------

@Composable
private fun AdminQuality(state: AppState, onOpen: (TitleItem) -> Unit) {
    val issues = remember(state.catalogTitles) {
        MetadataQuality.issues(state.catalogTitles)
    }
    val pending = issues.filter { state.suggestionStates[it.suggestionId] == null }
    val reviewed = issues.filter { state.suggestionStates[it.suggestionId] != null }

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        MetaText(
            "Automated checks over the real catalog. Suggestions need human " +
                "review before anything changes — approving only marks the " +
                "suggestion reviewed; edit the title to fix it.",
            size = 12
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Open issues", pending.size.toString(), Modifier.weight(1f))
            StatCard("Reviewed", reviewed.size.toString(), Modifier.weight(1f))
            StatCard("Titles checked", state.catalogTitles.size.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))

        if (issues.isEmpty()) {
            EmptyState(
                "Catalog looks clean",
                "No metadata issues found: descriptions, cast, genres, ratings, " +
                    "episodes and availability all pass the checks."
            )
        }

        pending.forEach { issue ->
            val item = state.findTitle(issue.titleId)
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        issue.titleName, color = R2.TextPrimary,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    MetaText(issue.issue, size = 13)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(
                            text = "Approve",
                            icon = Icons.Filled.Check,
                            onClick = { state.setSuggestionState(issue.suggestionId, "APPROVED") },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Dismiss",
                            icon = Icons.Filled.Close,
                            onClick = { state.setSuggestionState(issue.suggestionId, "DISMISSED") },
                            modifier = Modifier.weight(1f)
                        )
                        if (item != null) {
                            GlassButton(
                                text = "Open",
                                icon = Icons.Filled.Edit,
                                onClick = { onOpen(item) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (reviewed.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Reviewed", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            reviewed.forEach { issue ->
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                issue.titleName, color = R2.TextSecondary,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            MetaText(issue.issue, color = R2.TextMuted, size = 12)
                        }
                        MetaText(
                            state.suggestionStates[issue.suggestionId] ?: "",
                            color = R2.TextMuted, size = 11
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
