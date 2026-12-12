package com.gyan.r2pro.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.FriendStatus
import com.gyan.r2pro.data.RealtimeConfig
import com.gyan.r2pro.data.TitleCollection
import com.gyan.r2pro.data.TitleItem
import com.gyan.r2pro.data.WatchParty
import java.util.Locale

/**
 * Stage 11 — Community: social profile, friends, shareable collections and
 * Watch Party rooms. Local-first and honest: cross-device requests, party
 * sync and remote participants need Supabase Realtime (NOT CONFIGURED) and
 * are labelled as such everywhere. No fake people, no fake sync.
 */

/**
 * Opens the system share sheet. Returns false when no app can handle it
 * (or the payload is too large for an intent) so callers can tell the user
 * instead of the button appearing dead.
 */
fun shareText(context: Context, subject: String, text: String): Boolean {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    return runCatching {
        context.startActivity(Intent.createChooser(intent, subject))
    }.isSuccess
}

@Composable
fun CommunityScreen(
    state: AppState,
    onBack: () -> Unit,
    onOpen: (TitleItem) -> Unit,
    onPlay: (TitleItem, Int) -> Unit,
    onMembership: () -> Unit
) {
    var openPartyId by remember { mutableStateOf<String?>(null) }
    val openParty = state.watchParties.firstOrNull { it.id == openPartyId && it.active }

    if (openParty != null) {
        WatchPartyRoom(
            party = openParty,
            state = state,
            onBack = { openPartyId = null },
            onPlay = onPlay
        )
        return
    }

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
                        Icons.Filled.Groups, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Community", color = R2.TextPrimary,
                        fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                MetaText(
                    "Realtime sync: ${RealtimeConfig.status}. Friends, party sync " +
                        "and remote participants activate when Supabase Realtime " +
                        "is configured. Everything below is real local state.",
                    size = 12
                )
                Spacer(Modifier.height(20.dp))
            }
        }
        item { SocialProfileCard(state) }
        item { FriendsCard(state) }
        item { CollectionsHeader(state) }
        // Each collection is its own lazy item (with its poster LazyRow);
        // previously all collections composed at once inside one item.
        items(state.collections, key = { it.id }) { collection ->
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                CollectionRow(state, collection, onOpen)
                Spacer(Modifier.height(14.dp))
            }
        }
        item {
            WatchPartyCard(
                state = state,
                onOpenParty = { openPartyId = it },
                onMembership = onMembership
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Social profile
// ---------------------------------------------------------------------------

@Composable
private fun SocialProfileCard(state: AppState) {
    var editing by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, strong = true) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassAvatar(state.activeProfile.name, size = 56.dp, seed = state.avatarSeed)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.activeProfile.name, color = R2.TextPrimary,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText("@${state.username} • ${state.profileVisibility} profile", size = 13)
                        if (state.bio.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                state.bio, color = R2.TextSecondary,
                                fontSize = 13.sp, lineHeight = 18.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val myReviewCount = remember(state.reviews, state.username) {
                    state.reviews.count { it.author == state.username }
                }
                MetaText(
                    "Watchlist ${if (state.showWatchlistPublic) "visible" else "hidden"} • " +
                        "History ${if (state.showHistoryPublic) "visible" else "hidden"} • " +
                        "$myReviewCount review(s) • " +
                        "${state.collections.size} collection(s)",
                    color = R2.TextMuted, size = 12
                )
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "Edit Social Profile",
                    icon = Icons.Filled.RateReview,
                    onClick = { editing = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    if (editing) {
        EditSocialProfileDialog(state) { editing = false }
    }
}

@Composable
private fun EditSocialProfileDialog(state: AppState, onDismiss: () -> Unit) {
    var username by remember { mutableStateOf(state.username) }
    var bio by remember { mutableStateOf(state.bio) }
    var seed by remember { mutableIntStateOf(state.avatarSeed) }
    var visibility by remember { mutableStateOf(state.profileVisibility) }
    var showWatchlist by remember { mutableStateOf(state.showWatchlistPublic) }
    var showHistory by remember { mutableStateOf(state.showHistoryPublic) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    "Social Profile", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassAvatar(state.activeProfile.name, size = 52.dp, seed = seed)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        MetaText("Avatar style", color = R2.TextMuted, size = 11)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (0..5).forEach { s ->
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .border(
                                            if (seed == s) 2.dp else 1.dp,
                                            if (seed == s) R2.Accent else R2.GlassBorder,
                                            CircleShape
                                        )
                                        .semantics {
                                            contentDescription = "Avatar style ${s + 1}"
                                            selected = seed == s
                                        }
                                        .clickable(role = Role.Button) { seed = s },
                                    contentAlignment = Alignment.Center
                                ) {
                                    GlassAvatar(state.activeProfile.name, size = 34.dp, seed = s)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassTextField(username, { username = it.take(24) }, "Username")
                Spacer(Modifier.height(12.dp))
                GlassTextField(bio, { bio = it.take(160) }, "Bio (160 characters)", singleLine = false)
                Spacer(Modifier.height(14.dp))
                MetaText("Profile visibility", color = R2.TextMuted, size = 11)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Public", "Friends", "Private").forEach { option ->
                        GlassChip(option, visibility == option, { visibility = option })
                    }
                }
                Spacer(Modifier.height(8.dp))
                SocialToggleRow("Show watchlist on profile", showWatchlist) { showWatchlist = it }
                SocialToggleRow("Show watch history on profile", showHistory) { showHistory = it }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Save", filled = true,
                        onClick = {
                            error = state.updateSocialProfile(
                                username, bio, seed, visibility, showWatchlist, showHistory
                            )
                            if (error == null) onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun SocialToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, color = R2.TextPrimary, fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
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
// Friends
// ---------------------------------------------------------------------------

@Composable
private fun FriendsCard(state: AppState) {
    var newFriend by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Text("Friends", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        MetaText(
            "Requests are stored on this device and will sync when the backend " +
                "is configured (${RealtimeConfig.status}). Incoming requests " +
                "appear here once realtime is live — none are faked.",
            size = 12
        )
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(newFriend, { newFriend = it.take(25) }, "Friend username")
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassIconButton(
                        icon = Icons.Filled.PersonAdd,
                        contentDescription = "Send friend request",
                        filled = true,
                        onClick = {
                            val error = state.addFriend(newFriend)
                            notice = error ?: "Request saved locally for " +
                                "@${newFriend.trim().lowercase(Locale.ROOT).removePrefix("@")} — " +
                                "it syncs when the backend is configured."
                            if (error == null) newFriend = ""
                        }
                    )
                }
                notice?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = R2.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
                if (state.friends.isEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    MetaText("No friends yet. Add a username above.", color = R2.TextMuted)
                }
                state.friends.forEach { friend ->
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassAvatar(friend.username, size = 42.dp, seed = friend.username.length)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "@${friend.username}", color = R2.TextPrimary,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            MetaText(
                                when (friend.status) {
                                    FriendStatus.PENDING_OUTGOING ->
                                        "Request pending — syncs when backend configured"
                                    FriendStatus.ACCEPTED_LOCAL -> "Friend"
                                    FriendStatus.BLOCKED -> "Blocked"
                                },
                                color = R2.TextMuted, size = 12
                            )
                        }
                        if (friend.status == FriendStatus.BLOCKED) {
                            GlassButton(
                                text = "Unblock",
                                onClick = { state.unblockFriend(friend.username) }
                            )
                        } else {
                            GlassIconButton(
                                icon = Icons.Filled.Block,
                                contentDescription = "Block ${friend.username}",
                                size = 40.dp, iconSize = 18.dp,
                                onClick = {
                                    confirmAction = "Block @${friend.username}? " +
                                        "They will be marked blocked on this device." to
                                        { state.blockFriend(friend.username) }
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            GlassIconButton(
                                icon = Icons.Filled.Close,
                                contentDescription = "Remove ${friend.username}",
                                size = 40.dp, iconSize = 18.dp,
                                onClick = {
                                    confirmAction = "Remove @${friend.username} " +
                                        "from your friends list?" to
                                        { state.removeFriend(friend.username) }
                                }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    confirmAction?.let { (message, action) ->
        Dialog(onDismissRequest = { confirmAction = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Friends", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Confirm", filled = true,
                            onClick = {
                                action()
                                confirmAction = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmAction = null },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Collections
// ---------------------------------------------------------------------------

@Composable
private fun CollectionsHeader(state: AppState) {
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.CollectionsBookmark, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Collections", color = R2.TextPrimary, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        MetaText(
            "Group titles and share them with a code through any app. " +
                "Importing a code adds the collection here.",
            size = 12
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                text = "New Collection", icon = Icons.Filled.Add, filled = true,
                onClick = { showCreate = true }, modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = "Import Code", icon = Icons.Filled.Share,
                onClick = { showImport = true }, modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))
        if (state.collections.isEmpty()) {
            EmptyState(
                "No collections yet",
                "Create one from your My List titles, or import a friend's share code."
            )
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(8.dp))
    }
    if (showCreate) CreateCollectionDialog(state) { showCreate = false }
    if (showImport) ImportCollectionDialog(state) { showImport = false }
}

@Composable
internal fun CollectionRow(
    state: AppState,
    collection: TitleCollection,
    onOpen: (TitleItem) -> Unit
) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember(collection.id) { mutableStateOf(false) }
    val items = remember(collection.titleIds, state.catalogTitles) {
        collection.titleIds.mapNotNull { state.findTitle(it) }
    }
    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        collection.name, color = R2.TextPrimary,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    MetaText(
                        "${items.size} title(s)" +
                            (collection.importedFrom?.let { " • shared by @$it" } ?: ""),
                        color = R2.TextMuted, size = 12
                    )
                }
                GlassIconButton(
                    icon = Icons.Filled.Share,
                    contentDescription = "Share ${collection.name}",
                    size = 40.dp, iconSize = 18.dp,
                    onClick = {
                        if (items.isEmpty()) {
                            notice = "This collection has no titles in the " +
                                "current catalog, so there is nothing to share."
                        } else {
                            val shared = shareText(
                                context,
                                "R2 PRO collection: ${collection.name}",
                                "Check out my R2 PRO collection \"${collection.name}\":\n" +
                                    items.joinToString("\n") { "- ${it.title}" } +
                                    "\n\nImport code:\n${state.collectionShareCode(collection)}"
                            )
                            if (!shared) {
                                notice = "No app available to share with."
                            }
                        }
                    }
                )
                Spacer(Modifier.width(8.dp))
                GlassIconButton(
                    icon = Icons.Filled.Delete,
                    contentDescription = "Delete ${collection.name}",
                    size = 40.dp, iconSize = 18.dp,
                    onClick = { confirmDelete = true }
                )
            }
            if (items.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items, key = { it.id }) { item ->
                        PosterCard(item, onClick = { onOpen(item) }, width = 92)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "Add All to My List",
                icon = Icons.Filled.Add,
                onClick = {
                    if (items.isEmpty()) {
                        notice = "No titles from this collection exist in " +
                            "the current catalog."
                    } else {
                        val added = state.addCollectionToMyList(collection)
                        notice = if (added == 0) "Everything is already in your list."
                        else "Added $added title(s) to My List."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            notice?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFF9AE6B4), fontSize = 12.sp)
            }
        }
    }
    if (confirmDelete) {
        Dialog(onDismissRequest = { confirmDelete = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete \"${collection.name}\"?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("The collection will be removed from this device. Titles stay in your library.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                confirmDelete = false
                                state.deleteCollection(collection.id)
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

@Composable
private fun CreateCollectionDialog(state: AppState, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    val candidates = remember(state.myList, state.favorites, state.catalogTitles) {
        (state.myList + state.favorites).distinct()
            .mapNotNull { state.findTitle(it) }
            .ifEmpty { state.visibleTitles.take(12) }
    }

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "New Collection", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                GlassTextField(name, { name = it.take(60) }, "Collection name")
                Spacer(Modifier.height(14.dp))
                MetaText("Pick titles", color = R2.TextMuted, size = 11)
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(232.dp)) {
                    items(candidates, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .semantics { this.selected = item.id in selected }
                                .clickable(role = Role.Button) {
                                    selected = if (item.id in selected) {
                                        selected - item.id
                                    } else selected + item.id
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (item.id in selected) R2.Accent else R2.Glass
                                    )
                                    .border(1.dp, R2.GlassBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.id in selected) {
                                    Icon(
                                        Icons.Filled.Check, contentDescription = "Selected",
                                        tint = R2.OnAccent, modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title, color = R2.TextPrimary, fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MetaText("${item.type.label} • ${item.year}", color = R2.TextMuted)
                            }
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Create (${selected.size})", filled = true,
                        onClick = {
                            error = state.createCollection(name, selected.toList())
                            if (error == null) onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ImportCollectionDialog(state: AppState, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Import Collection", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                MetaText("Paste an R2 PRO collection share code.")
                Spacer(Modifier.height(14.dp))
                GlassTextField(code, { code = it.take(8000) }, "Share code", singleLine = false)
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Import", filled = true,
                        onClick = {
                            error = state.importCollection(code.trim())
                            if (error == null) onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Watch Party
// ---------------------------------------------------------------------------

@Composable
private fun WatchPartyCard(
    state: AppState,
    onOpenParty: (String) -> Unit,
    onMembership: () -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var joinCode by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    val canHost = EntitlementManager.canWatchParty(state)

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Text("Watch Party", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        MetaText(
            "Create a room and share the invite code. Synchronized playback " +
                "and remote participants need Supabase Realtime " +
                "(${RealtimeConfig.status}) — until then the room, code and " +
                "chat live on this device and are labelled honestly.",
            size = 12
        )
        Spacer(Modifier.height(12.dp))
        if (!canHost) {
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Lock, contentDescription = null,
                            tint = R2.TextSecondary, modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Hosting needs Premium or Ultimate",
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
            Spacer(Modifier.height(14.dp))
        } else {
            GlassButton(
                text = "Create Watch Party", icon = Icons.Filled.Groups, filled = true,
                onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(joinCode, { joinCode = it.uppercase(Locale.ROOT).take(12) }, "Invite code")
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassButton(
                        text = "Join",
                        onClick = {
                            if (joinCode.isBlank()) {
                                notice = "Enter an invite code first."
                                return@GlassButton
                            }
                            val party = state.partyByCode(joinCode)
                            if (party != null) {
                                notice = null
                                onOpenParty(party.id)
                            } else {
                                notice = "No local party with that code. Joining a " +
                                    "friend's party needs realtime sync " +
                                    "(${RealtimeConfig.status})."
                            }
                        }
                    )
                }
                notice?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = R2.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }

        val active = remember(state.watchParties) { state.watchParties.filter { it.active } }
        if (active.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            MetaText("Your active parties", color = R2.TextMuted, size = 12)
            active.forEach { party ->
                Spacer(Modifier.height(10.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp,
                    onClick = { onOpenParty(party.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                party.titleName, color = R2.TextPrimary,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            MetaText(
                                "Code ${party.inviteCode} • host @${party.hostUsername}",
                                color = R2.TextMuted, size = 12
                            )
                        }
                        GlassButton(text = "Open", onClick = { onOpenParty(party.id) })
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    if (showCreate) {
        CreatePartyDialog(
            state = state,
            onDismiss = { showCreate = false },
            onCreated = { party ->
                showCreate = false
                onOpenParty(party.id)
            }
        )
    }
}

@Composable
private fun CreatePartyDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onCreated: (WatchParty) -> Unit
) {
    var error by remember { mutableStateOf<String?>(null) }
    val candidates = remember(state.catalogTitles, state.activeProfileId) {
        state.visibleTitles.filter { it.playable }
            .sortedByDescending { it.popularity }.take(15)
    }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Create Watch Party", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                MetaText("Pick what the party will watch.")
                Spacer(Modifier.height(14.dp))
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(candidates, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) {
                                    val episode = if (item.isEpisodic) 1 else 0
                                    val (party, err) = state.createWatchParty(item, episode)
                                    if (party != null) onCreated(party) else error = err
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TitleArtwork(
                                item,
                                modifier = Modifier.width(40.dp).height(56.dp),
                                showTitle = false, cornerRadius = 10
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title, color = R2.TextPrimary, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MetaText(
                                    "${item.type.label} • ${item.year} • ${item.availability.label}",
                                    color = R2.TextMuted
                                )
                            }
                            Icon(
                                Icons.Filled.Groups, contentDescription = "Create party",
                                tint = R2.TextSecondary, modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(14.dp))
                GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WatchPartyRoom(
    party: WatchParty,
    state: AppState,
    onBack: () -> Unit,
    onPlay: (TitleItem, Int) -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    // Separate notices: a share/play error at the top must not render at
    // the chat box far below (and vice versa) where it looks like a dead
    // button.
    var topNotice by remember { mutableStateOf<String?>(null) }
    var chatNotice by remember { mutableStateOf<String?>(null) }
    var confirmEnd by remember { mutableStateOf(false) }
    val item = state.findTitle(party.titleId)
    val messages = remember(state.partyMessages, party.id) {
        state.messagesForParty(party.id)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Watch Party", color = R2.TextPrimary,
                            fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText(
                            "${party.titleName}" +
                                if (party.episode > 0) " • Episode ${party.episode}" else "",
                            size = 13
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, strong = true) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        MetaText("INVITE CODE", color = R2.TextMuted, size = 11)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            party.inviteCode, color = R2.TextPrimary,
                            fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont,
                            letterSpacing = 4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        MetaText(
                            "Participants: @${party.hostUsername} (host, you). " +
                                "Friends appear here when realtime sync is " +
                                "configured (${RealtimeConfig.status}).",
                            size = 12
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassButton(
                                text = "Share Invite", icon = Icons.Filled.Share,
                                onClick = {
                                    val shared = shareText(
                                        context,
                                        "R2 PRO Watch Party",
                                        "Join my R2 PRO Watch Party for " +
                                            "\"${party.titleName}\" with code " +
                                            "${party.inviteCode}."
                                    )
                                    if (!shared) {
                                        topNotice = "No app available to share with."
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = "End Party",
                                onClick = { confirmEnd = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                // Host controls: local playback works; sync is NOT CONFIGURED.
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Host Controls", color = R2.TextPrimary,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        MetaText(
                            "You can start playback on this device now. " +
                                "Synchronized play/pause/seek for everyone needs " +
                                "Supabase Realtime (${RealtimeConfig.status}).",
                            size = 12
                        )
                        Spacer(Modifier.height(12.dp))
                        GlassButton(
                            text = "Play on This Device",
                            icon = Icons.Filled.PlayArrow, filled = true,
                            onClick = {
                                if (item != null) onPlay(item, party.episode)
                                else topNotice = "Title no longer in catalog."
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                topNotice?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Party Chat", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                MetaText(
                    "Messages are stored on this device and will sync to the " +
                        "party when realtime is configured.",
                    size = 12
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        if (messages.isEmpty()) {
            item {
                EmptyState(
                    "No messages yet",
                    "Say hello — your messages are saved in this room."
                )
                Spacer(Modifier.height(16.dp))
            }
        }
        items(messages, key = { it.id }) { message ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                GlassAvatar(message.author, size = 34.dp, seed = message.author.length)
                Spacer(Modifier.width(10.dp))
                GlassCard(cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        MetaText("@${message.author}", color = R2.TextMuted, size = 11)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            message.text, color = R2.TextPrimary,
                            fontSize = 14.sp, lineHeight = 19.sp
                        )
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(draft, { draft = it.take(500) }, "Message the party")
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassIconButton(
                        icon = Icons.Filled.Send,
                        contentDescription = "Send message",
                        filled = true,
                        onClick = {
                            chatNotice = state.sendPartyMessage(party.id, draft)
                            if (chatNotice == null) draft = ""
                        }
                    )
                }
                chatNotice?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 12.sp)
                }
            }
        }
    }
    if (confirmEnd) {
        Dialog(onDismissRequest = { confirmEnd = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "End this Watch Party?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("The invite code ${party.inviteCode} will stop working on this device.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "End Party", filled = true,
                            onClick = {
                                confirmEnd = false
                                state.endWatchParty(party.id)
                                onBack()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmEnd = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Reviews section (used on Details)
// ---------------------------------------------------------------------------

@Composable
fun ReviewsSection(item: TitleItem, state: AppState) {
    val reviews = state.reviewsFor(item.id)
    val average = state.averageStars(item.id)
    val mine = state.myReview(item.id)
    // Keyed by username as well: switching profile on this screen used to
    // keep the previous profile's stars/text in the form.
    var stars by remember(item.id, state.username) { mutableIntStateOf(mine?.stars ?: 0) }
    var text by remember(item.id, state.username) { mutableStateOf(mine?.text ?: "") }
    var notice by remember(item.id, state.username) { mutableStateOf<String?>(null) }
    var confirmDeleteReview by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.RateReview, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Reviews", color = R2.TextPrimary, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
            )
            if (average != null) {
                Icon(
                    Icons.Filled.Star, contentDescription = null,
                    tint = Color(0xFFFFD479), modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    String.format(Locale.US, "%.1f", average) + " (${reviews.size})",
                    color = R2.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        MetaText(
            "Reviews are stored on this device and sync when the backend is " +
                "configured. Catalog rating ${item.rating} is separate.",
            color = R2.TextMuted, size = 12
        )
        Spacer(Modifier.height(14.dp))

        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    if (mine == null) "Rate this title" else "Your review",
                    color = R2.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { value ->
                        Icon(
                            imageVector = if (value <= stars) Icons.Filled.Star
                            else Icons.Filled.StarBorder,
                            contentDescription = "Rate $value stars",
                            tint = if (value <= stars) Color(0xFFFFD479) else R2.TextMuted,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .semantics { selected = value == stars }
                                .clickable(role = Role.Button) { stars = value }
                                .padding(6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    text, { text = it.take(1000) },
                    "Write a review (optional)", singleLine = false
                )
                notice?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = R2.TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (mine == null) "Post Review" else "Update Review",
                        icon = Icons.Filled.RateReview, filled = true,
                        onClick = {
                            notice = state.submitReview(item.id, stars, text)
                                ?: "Review saved on this device."
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (mine != null) {
                        GlassButton(
                            text = "Delete",
                            icon = Icons.Filled.Delete,
                            onClick = { confirmDeleteReview = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (reviews.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            MetaText("No reviews yet — be the first.", color = R2.TextMuted)
        }
        reviews.forEach { review ->
            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassAvatar(review.author, size = 36.dp, seed = review.author.length)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "@${review.author}" +
                                    if (review.author == state.username) " (you)" else "",
                                color = R2.TextPrimary, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row {
                                (1..5).forEach { value ->
                                    Icon(
                                        imageVector = if (value <= review.stars) {
                                            Icons.Filled.Star
                                        } else Icons.Filled.StarBorder,
                                        contentDescription = null,
                                        tint = if (value <= review.stars) {
                                            Color(0xFFFFD479)
                                        } else R2.TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        if (review.author != state.username) {
                            GlassIconButton(
                                icon = Icons.Filled.Flag,
                                contentDescription = "Report review by ${review.author}",
                                size = 40.dp, iconSize = 17.dp,
                                onClick = {
                                    state.reportReview(review.id)
                                    notice = "Review reported to moderation."
                                }
                            )
                        }
                    }
                    if (review.text.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            review.text, color = R2.TextSecondary,
                            fontSize = 14.sp, lineHeight = 20.sp
                        )
                    }
                    if (review.reported) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Visibility, contentDescription = null,
                                tint = R2.TextMuted, modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            MetaText("Reported — in the moderation queue", color = R2.TextMuted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (confirmDeleteReview) {
        Dialog(onDismissRequest = { confirmDeleteReview = false }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete your review?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText("Your rating and review for this title will be removed from this device.")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                confirmDeleteReview = false
                                state.deleteMyReview(item.id)
                                stars = 0
                                text = ""
                                notice = "Your review was deleted."
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { confirmDeleteReview = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

}
