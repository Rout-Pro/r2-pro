package com.gyan.r2pro.ui

import androidx.compose.ui.res.stringResource
import com.gyan.r2pro.R
import com.gyan.r2pro.data.AppLanguages
import com.gyan.r2pro.data.Regions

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AdminRole
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.SupabaseClient
import com.gyan.r2pro.data.BackendConfig
import com.gyan.r2pro.data.Catalog
import com.gyan.r2pro.data.ContentType
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.PlanId
import com.gyan.r2pro.data.PlanSource
import com.gyan.r2pro.data.TitleItem
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// MY LIST
// ---------------------------------------------------------------------------

@Composable
fun MyListScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onDownloads: () -> Unit = {},
    onCommunity: () -> Unit = {}
) {
    // Derived once per input change; distinctBy also protects the
    // LazyRow keys from duplicate ids in imported/restored data.
    val byId = remember(state.catalogTitles, state.transientTitles) {
        (state.catalogTitles + state.transientTitles.values).associateBy { it.id }
    }
    val watchlist = remember(state.myList, byId) {
        state.myList.mapNotNull { byId[it] }.distinctBy { it.id }
    }
    val favorites = remember(state.favorites, byId) {
        state.favorites.mapNotNull { byId[it] }.distinctBy { it.id }
    }
    val favMovies = remember(favorites) {
        favorites.filter { it.type == ContentType.MOVIE }
    }
    val favAnime = remember(favorites) {
        favorites.filter { it.type == ContentType.ANIME }
    }
    val favSeries = remember(favorites) {
        favorites.filter { it.type == ContentType.SERIES }
    }
    val savedSeries = remember(watchlist) {
        watchlist.filter { it.type == ContentType.SERIES }
    }
    val continueWatching = remember(state.progress, byId) {
        state.progress.values
            .sortedByDescending { it.updatedAt }
            .mapNotNull { p -> byId[p.titleId]?.let { it to p } }
    }

    val myListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    LazyColumn(
        state = myListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(stringResource(R.string.my_list_title), color = R2.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.my_list_subtitle),
                    color = R2.TextSecondary, fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (watchlist.isEmpty() && favorites.isEmpty() &&
            continueWatching.isEmpty() && state.collections.isEmpty()
        ) {
            item(key = "empty") {
                EmptyState(
                    "Your list is empty",
                    "Tap \"Add to My List\" on any movie, anime or series and it will live here."
                )
            }
        }

        item(key = "collections") {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                // Stage 12 downloads entry + Stage 11 collections.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = stringResource(R.string.profile_downloads),
                        icon = Icons.Filled.Download,
                        onClick = onDownloads,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = stringResource(R.string.profile_community),
                        icon = Icons.Filled.Groups,
                        onClick = onCommunity,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CollectionsBookmark, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Collections", color = R2.TextPrimary, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    var showCreateCollection by remember { mutableStateOf(false) }
                    GlassButton(
                        text = "New",
                        icon = Icons.Filled.Add,
                        onClick = { showCreateCollection = true }
                    )
                    if (showCreateCollection) {
                        var collectionName by remember { mutableStateOf("") }
                        var collectionError by remember { mutableStateOf<String?>(null) }
                        Dialog(onDismissRequest = { showCreateCollection = false }) {
                            GlassCard(
                                cornerRadius = 20.dp, strong = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        "New Collection", color = R2.TextPrimary,
                                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    MetaText(
                                        "Starts with your My List titles. Share it " +
                                            "with a code from Community."
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    GlassTextField(
                                        value = collectionName,
                                        onValueChange = {
                                            collectionName = it.take(60)
                                            collectionError = null
                                        },
                                        label = "Collection name"
                                    )
                                    collectionError?.let { error ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            error, color = Color(0xFFFF9D9D),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    GlassButton(
                                        text = "Create Collection",
                                        filled = true,
                                        onClick = {
                                            val error = state.createCollection(
                                                collectionName, state.myList
                                            )
                                            if (error == null) {
                                                showCreateCollection = false
                                            } else collectionError = error
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    GlassButton(
                                        text = "Cancel",
                                        onClick = { showCreateCollection = false },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (state.collections.isEmpty()) {
                    MetaText(
                        "No collections yet. Create one from My List and share " +
                            "it with friends using a share code."
                    )
                } else {
                    state.collections.forEach { collection ->
                        CollectionRow(state, collection, onOpen)
                        Spacer(Modifier.height(10.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continue") {
                SectionHeader("Continue Watching")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(continueWatching, key = { it.first.id }) { (item, prog) ->
                        ContinueCard(
                            item = item, progress = prog,
                            onPlay = { onPlay(item, prog.episodeNumber) },
                            onOpen = { onOpen(item) }
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "rails") {
            RemovableRail("Watchlist", watchlist, onOpen) { state.toggleMyList(it.id) }
            RemovableRail("Favorite Movies", favMovies, onOpen) { state.toggleFavorite(it.id) }
            RemovableRail("Favorite Anime", favAnime, onOpen) { state.toggleFavorite(it.id) }
            // Favorite series previously had no rail and were invisible here.
            RemovableRail("Favorite Series", favSeries, onOpen) { state.toggleFavorite(it.id) }
            RemovableRail("Saved Series", savedSeries, onOpen) { state.toggleMyList(it.id) }
        }
    }
}

@Composable
private fun RemovableRail(
    title: String,
    items: List<TitleItem>,
    onOpen: (TitleItem) -> Unit,
    onRemove: (TitleItem) -> Unit
) {
    if (items.isEmpty()) return
    SectionHeader(title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(items, key = { it.id }) { item ->
            Box {
                PosterCard(item, onClick = { onOpen(item) })
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x80000000))
                        .border(1.dp, R2.GlassBorder, CircleShape)
                        .clickable { onRemove(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Close, contentDescription = "Remove ${item.title}",
                        tint = Color.White, modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

// ---------------------------------------------------------------------------
// PROFILE / SETTINGS
// ---------------------------------------------------------------------------

@Composable
fun ProfileScreen(
    state: AppState,
    onOpen: (TitleItem) -> Unit,
    onSignOut: () -> Unit,
    onAdmin: () -> Unit = {},
    onMembership: () -> Unit = {},
    onCommunity: () -> Unit = {},
    onDownloads: () -> Unit = {},
    onProfiles: () -> Unit = {}
) {
    val historyItems = remember(
        state.history, state.catalogTitles, state.transientTitles
    ) {
        val byId = (state.catalogTitles + state.transientTitles.values)
            .associateBy { it.id }
        state.history.mapNotNull { h -> byId[h.titleId]?.let { it to h } }
            .distinctBy { it.first.id }
    }
    var qualityNotice by remember { mutableStateOf<String?>(null) }
    var downloadQualityNotice by remember { mutableStateOf<String?>(null) }
    var personalizationNotice by remember { mutableStateOf<String?>(null) }
    val currentPlan = remember(
        state.planId, state.planSource, state.planExpiresAt
    ) { EntitlementManager.currentPlan(state) }

    val profileListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    LazyColumn(
        state = profileListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item(key = "account") {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(stringResource(R.string.profile_title), color = R2.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(18.dp))

                // Account card
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, strong = true) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassAvatar(state.activeProfile.name, size = 60.dp, seed = state.avatarSeed)
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.activeProfile.name, color = R2.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            MetaText(
                                state.accountEmail
                                    ?: "@${state.username} • ${state.activeProfile.ageCapLabel}" +
                                        if (state.activeProfile.isChild) " • Child profile" else "",
                                size = 13
                            )
                            Spacer(Modifier.height(3.dp))
                            MetaText(
                                "Supabase: ${BackendConfig.supabaseStatus} • ${state.lastSyncStatus}",
                                color = R2.TextMuted, size = 11
                            )
                        }
                        Text(
                            "PRO", color = R2.OnAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(R2.Accent)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Stage 11/12 entry points. Community is hidden for child
                // profiles (parental restriction).
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!state.activeProfile.isChild) {
                        GlassButton(
                            text = stringResource(R.string.profile_community),
                            icon = Icons.Filled.Groups,
                            onClick = onCommunity,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    GlassButton(
                        text = stringResource(R.string.profile_downloads),
                        icon = Icons.Filled.Download,
                        onClick = onDownloads,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = stringResource(R.string.profile_profiles),
                        icon = Icons.Filled.SwitchAccount,
                        onClick = onProfiles,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (state.activeProfile.isChild) {
                    Spacer(Modifier.height(14.dp))
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.ChildCare, contentDescription = null,
                                tint = Color(0xFFFFD479), modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            MetaText(
                                "Child profile: only titles up to " +
                                    "${state.activeProfile.ageCapLabel} are shown. " +
                                    "Membership, Community and Admin are restricted; " +
                                    "a parent PIN is needed to switch profiles.",
                                size = 12
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Membership (Stage 9)
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.WorkspacePremium, contentDescription = null,
                                tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Membership — ${currentPlan.id.label}",
                                    color = R2.TextPrimary,
                                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                                )
                                MetaText(
                                    when {
                                        EntitlementManager.planExpired(state) ->
                                            "Plan expired — you are on Free."
                                        state.planSource == PlanSource.PREVIEW &&
                                            state.planId != PlanId.FREE ->
                                            "Preview plan (testing) • quality up to ${currentPlan.qualityCap}"
                                        else ->
                                            "Quality up to ${currentPlan.qualityCap} • " +
                                                "payments NOT CONFIGURED yet"
                                    },
                                    color = R2.TextMuted, size = 11
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        GlassButton(
                            text = if (state.activeProfile.isChild) {
                                "Restricted on Child Profile"
                            } else stringResource(R.string.membership_view_plans),
                            icon = Icons.Filled.WorkspacePremium,
                            filled = !state.activeProfile.isChild,
                            onClick = {
                                if (!state.activeProfile.isChild) onMembership()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Admin (Stage 6) — local preview mode until backend roles exist
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.AdminPanelSettings, contentDescription = null,
                                tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Admin Panel", color = R2.TextPrimary,
                                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                                )
                                MetaText(
                                    "Local preview mode — server roles arrive with Supabase.",
                                    color = R2.TextMuted, size = 11
                                )
                            }
                            Switch(
                                checked = state.adminMode && !state.activeProfile.isChild,
                                enabled = !state.activeProfile.isChild,
                                onCheckedChange = {
                                    state.adminMode = it
                                    state.saveSettings()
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
                        if (state.adminMode && !state.activeProfile.isChild) {
                            Spacer(Modifier.height(8.dp))
                            SettingChoiceRow(
                                icon = Icons.Filled.Person,
                                title = "Admin Role",
                                value = state.adminRole.label,
                                options = AdminRole.values().map { it.label }
                            ) { label ->
                                AdminRole.values()
                                    .firstOrNull { it.label == label }
                                    ?.let { role ->
                                        state.adminRole = role
                                        state.saveSettings()
                                    }
                            }
                            Spacer(Modifier.height(12.dp))
                            GlassButton(
                                text = "Open Admin Panel",
                                icon = Icons.Filled.AdminPanelSettings,
                                filled = true,
                                onClick = onAdmin,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        if (historyItems.isNotEmpty()) {
            item(key = "history") {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Watch History", color = R2.TextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { state.clearHistory() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", color = R2.TextSecondary, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(historyItems, key = { it.first.id }) { (item, entry) ->
                        Column(modifier = Modifier.width(118.dp)) {
                            PosterCard(item, onClick = { onOpen(item) })
                            Spacer(Modifier.height(4.dp))
                            MetaText(
                                if (entry.episodeNumber > 0) "Watched E${entry.episodeNumber}" else "Watched",
                                color = R2.TextMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "preferences") {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(stringResource(R.string.profile_preferences), color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        SettingChoiceRow(
                            icon = Icons.Filled.Language,
                            title = "Language",
                            value = state.language,
                            options = Catalog.languages
                        ) { state.language = it; state.saveSettings() }
                        SettingDivider()
                        SettingChoiceRow(
                            icon = Icons.Filled.Subtitles,
                            title = "Subtitle Language",
                            value = state.subtitleLanguage,
                            options = listOf("English", "Hindi", "Japanese", "Korean", "Off")
                        ) { state.subtitleLanguage = it; state.saveSettings() }
                        SettingDivider()
                        SettingChoiceRow(
                            icon = Icons.Filled.HighQuality,
                            title = "Playback Quality",
                            value = state.playbackQuality,
                            options = listOf("Auto", "1080p", "720p", "480p", "360p")
                        ) { chosen ->
                            // Stage 9 entitlement gate: plan quality cap.
                            if (EntitlementManager.canUseQuality(state, chosen)) {
                                state.playbackQuality = chosen
                                qualityNotice = null
                                state.saveSettings()
                            } else {
                                qualityNotice =
                                    EntitlementManager.qualityGateMessage(state, chosen)
                            }
                        }
                        qualityNotice?.let { notice ->
                            Text(
                                notice,
                                color = Color(0xFFFFD479), fontSize = 12.sp, lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.PlayArrow,
                            title = "Auto-play Next Episode",
                            checked = state.autoPlayNext
                        ) { state.autoPlayNext = it; state.saveSettings() }
                        SettingDivider()
                        // Stage 15: app language (English/Hindi ship;
                        // more languages structured as coming soon).
                        var languageNotice by remember { mutableStateOf<String?>(null) }
                        SettingChoiceRow(
                            icon = Icons.Filled.Language,
                            title = stringResource(R.string.settings_app_language),
                            value = AppLanguages.byCode(state.appLanguage).label,
                            options = AppLanguages.all.map { language ->
                                if (language.available) language.label
                                else "${language.label} (coming soon)"
                            }
                        ) { chosen ->
                            val language = AppLanguages.all.firstOrNull {
                                chosen == it.label ||
                                    chosen == "${it.label} (coming soon)"
                            }
                            if (language != null) {
                                languageNotice = state.setAppLanguage(language.code)
                            }
                        }
                        languageNotice?.let { notice ->
                            Text(
                                notice,
                                color = Color(0xFFFFD479), fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(
                                    horizontal = 18.dp, vertical = 8.dp
                                )
                            )
                        }
                        SettingDivider()
                        // Stage 15: region / territory filter.
                        SettingChoiceRow(
                            icon = Icons.Filled.Language,
                            title = stringResource(R.string.settings_region),
                            value = "${Regions.label(state.region)} (${state.region})",
                            options = Regions.all.map { (code, label) ->
                                "$label ($code)"
                            }
                        ) { chosen ->
                            val code = chosen.substringAfterLast("(")
                                .substringBefore(")")
                            state.updateRegion(code)
                        }
                        SettingDivider()
                        SettingChoiceRow(
                            icon = Icons.Filled.PlayArrow,
                            title = stringResource(R.string.settings_audio_language),
                            value = state.audioLanguage,
                            options = listOf(
                                "Original", "English", "Hindi", "Japanese"
                            )
                        ) { state.audioLanguage = it; state.saveSettings() }
                        SettingDivider()
                        SettingChoiceRow(
                            icon = Icons.Filled.Subtitles,
                            title = stringResource(R.string.settings_subtitle_size),
                            value = state.subtitleSize,
                            options = listOf("Small", "Medium", "Large")
                        ) { state.updateSubtitleSize(it) }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.Subtitles,
                            title = stringResource(R.string.settings_subtitle_bg),
                            checked = state.subtitleBackground
                        ) { state.updateSubtitleBackground(it) }
                        SettingDivider()
                        SettingChoiceRow(
                            icon = Icons.Filled.Download,
                            title = stringResource(R.string.settings_download_quality),
                            value = state.downloadQuality,
                            options = listOf("1080p", "720p", "480p", "360p")
                        ) { chosen ->
                            downloadQualityNotice = if (
                                EntitlementManager.canUseQuality(state, chosen)
                            ) {
                                state.updateDownloadQuality(chosen)
                                null
                            } else {
                                EntitlementManager.qualityGateMessage(state, chosen)
                            }
                        }
                        downloadQualityNotice?.let { notice ->
                            Text(
                                notice,
                                color = Color(0xFFFFD479), fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(
                                    horizontal = 18.dp, vertical = 8.dp
                                )
                            )
                        }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.Download,
                            title = stringResource(R.string.settings_wifi_only),
                            checked = state.wifiOnlyDownloads
                        ) { state.updateWifiOnlyDownloads(it) }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.HighQuality,
                            title = stringResource(R.string.settings_data_saver),
                            checked = state.dataSaver
                        ) { state.updateDataSaver(it) }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.AutoAwesome,
                            title = stringResource(R.string.settings_reduced_motion),
                            checked = state.reducedMotion
                        ) { state.updateReducedMotion(it) }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.Info,
                            title = stringResource(R.string.settings_high_contrast),
                            checked = state.highContrastText
                        ) { state.updateHighContrastText(it) }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.profile_notifications), color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        SettingToggleRow(
                            icon = Icons.Filled.Notifications,
                            title = "Notifications",
                            checked = state.notificationsOn
                        ) { state.notificationsOn = it; state.saveSettings() }
                        SettingDivider()
                        SettingToggleRow(
                            icon = Icons.Filled.Bookmark,
                            title = "New Episode Alerts",
                            checked = state.newEpisodeAlerts
                        ) { state.newEpisodeAlerts = it; state.saveSettings() }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.profile_privacy), color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        SettingToggleRow(
                            icon = Icons.Filled.PrivacyTip,
                            title = "Share Watch History",
                            checked = state.shareWatchHistory
                        ) { state.shareWatchHistory = it; state.saveSettings() }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("Smart Discovery", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        SettingToggleRow(
                            icon = Icons.Filled.AutoAwesome,
                            title = "Personalized Recommendations",
                            checked = state.personalizedRows
                        ) { state.personalizedRows = it; state.saveSettings() }
                        SettingDivider()
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                            MetaText(
                                "Signals on this device: ${state.likes.size} likes, " +
                                    "${state.notInterested.size} hidden, " +
                                    "${state.favorites.size} favorites. Long-press any " +
                                    "poster to Like or hide it. Ask R2 (sparkle icon) " +
                                    "searches the real catalog — it never invents titles.",
                                size = 12
                            )
                            personalizationNotice?.let { notice ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    notice, color = Color(0xFF9AE6B4),
                                    fontSize = 12.sp, lineHeight = 17.sp
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            GlassButton(
                                text = "Reset Recommendation History",
                                icon = Icons.Filled.AutoAwesome,
                                onClick = {
                                    state.resetRecommendations()
                                    personalizationNotice =
                                        "Recommendation signals cleared. Your watch " +
                                            "history and My List are untouched."
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            GlassButton(
                                text = "Clear Watch History",
                                icon = Icons.Filled.Delete,
                                onClick = {
                                    state.clearHistory()
                                    personalizationNotice = "Watch history cleared."
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("About R2 Pro", color = R2.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "R2 PRO — YOUR CINEMA. YOUR WORLD.",
                            color = R2.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Version 2.1.0. Premium cinematic streaming with a black Liquid Glass interface. " +
                                "Catalog titles are original R2 PRO previews with a labelled sample stream; " +
                                "Supabase sync, TMDB metadata, licensed streaming and Razorpay payments " +
                                "activate when their credentials are configured — nothing pretends to " +
                                "be connected before it is.",
                            color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                GlassButton(
                    text = stringResource(R.string.profile_sign_out),
                    icon = Icons.Filled.Logout,
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = R2.TextMuted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    MetaText("Your library stays saved on this device.", color = R2.TextMuted)
                }
            }
        }
    }
}

@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.07f))
    )
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, color = R2.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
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

@Composable
private fun SettingChoiceRow(
    icon: ImageVector,
    title: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember(title) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = R2.TextSecondary, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(14.dp))
            Text(title, color = R2.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = R2.TextSecondary, fontSize = 14.sp)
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
                            color = if (option == value) Color.White else R2.TextSecondary,
                            fontWeight = if (option == value) FontWeight.Bold else FontWeight.Normal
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
}

// ---------------------------------------------------------------------------
// SIGN IN (local-only, honest)
// ---------------------------------------------------------------------------

@Composable
fun SignInScreen(state: AppState, onSignIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(state.accountEmail ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val configured = SupabaseClient.configured

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "R2 PRO", color = R2.TextPrimary, fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, letterSpacing = 4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "YOUR CINEMA. YOUR WORLD.", color = R2.TextSecondary, fontSize = 12.sp,
                fontWeight = FontWeight.Medium, letterSpacing = 3.sp
            )
            Spacer(Modifier.height(24.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, strong = true) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassAvatar("Gyan", size = 56.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Welcome back, Gyan", color = R2.TextPrimary,
                        fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (configured) {
                            "Sign in with your R2 PRO account to sync your library."
                        } else {
                            "Cloud sign-in is NOT CONFIGURED yet (Supabase project needed). " +
                                "Email fields below activate once it is connected — " +
                                "until then, continue with your local profile."
                        },
                        color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    GlassTextField(
                        value = email, onValueChange = { email = it },
                        label = "Email", modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        value = password, onValueChange = { password = it },
                        label = "Password", password = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    status?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    GlassButton(
                        text = if (busy) "Please wait..." else "Sign In with Email",
                        icon = Icons.Filled.Person,
                        filled = configured,
                        onClick = {
                            val validationError = validateCredentials(email, password)
                            if (validationError != null) {
                                status = validationError
                            } else if (!configured) {
                                status = "Supabase NOT CONFIGURED — add project URL + anon key first."
                            } else if (!busy) {
                                busy = true
                                scope.launch {
                                    state.signInEmail(email.trim(), password)
                                        .onSuccess { onSignIn() }
                                        .onFailure { status = it.message ?: "Sign in failed" }
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassButton(
                        text = "Create Account",
                        onClick = {
                            val validationError = validateCredentials(email, password)
                            if (validationError != null) {
                                status = validationError
                            } else if (!configured) {
                                status = "Supabase NOT CONFIGURED — add project URL + anon key first."
                            } else if (!busy) {
                                busy = true
                                scope.launch {
                                    state.signUpEmail(email.trim(), password)
                                        .onSuccess { message ->
                                            status = message
                                            if (state.authSession != null) onSignIn()
                                        }
                                        .onFailure { status = it.message ?: "Sign up failed" }
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassButton(
                        text = "Continue as Gyan (Local)",
                        filled = !configured,
                        onClick = { if (!busy) onSignIn() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}


/** Stage 7 input validation for auth forms. Returns an error or null. */
private fun validateCredentials(email: String, password: String): String? {
    val trimmed = email.trim()
    if (trimmed.isEmpty()) return "Enter your email address."
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
        return "That email address does not look valid."
    }
    if (password.length < 6) return "Password must be at least 6 characters."
    if (password.length > 128) return "Password is too long."
    return null
}
