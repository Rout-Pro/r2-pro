package com.gyan.r2pro.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Playback progress for one title (and episode, for series/anime). */
data class WatchProgress(
    val titleId: String,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

data class HistoryEntry(val titleId: String, val episodeNumber: Int, val watchedAt: Long)

/** Stage 6 admin roles. Server-side enforcement arrives with Supabase RLS. */
enum class AdminRole(val label: String) {
    SUPER_ADMIN("Super Admin"),
    CONTENT_MANAGER("Content Manager"),
    MODERATOR("Moderator"),
    ANALYTICS_VIEWER("Analytics Viewer")
}

enum class Permission {
    MANAGE_CONTENT, MANAGE_GENRES, MANAGE_HOME, MODERATE_REPORTS, VIEW_ANALYTICS, VIEW_SYSTEM,
    /** Stage 9: plan prices, promo codes, payment records. Super Admin only. */
    MANAGE_PLANS,
    /** Stage 14: platform control center. Super Admin only. */
    MANAGE_PLATFORM
}

fun AdminRole.can(permission: Permission): Boolean = when (this) {
    AdminRole.SUPER_ADMIN -> true
    AdminRole.CONTENT_MANAGER -> permission in setOf(
        Permission.MANAGE_CONTENT, Permission.MANAGE_GENRES,
        Permission.MANAGE_HOME, Permission.VIEW_ANALYTICS
    )
    AdminRole.MODERATOR -> permission in setOf(
        Permission.MODERATE_REPORTS, Permission.VIEW_ANALYTICS
    )
    AdminRole.ANALYTICS_VIEWER -> permission == Permission.VIEW_ANALYTICS
}

data class ContentReport(
    val id: String,
    val titleId: String,
    val titleName: String,
    val reason: String,
    val createdAt: Long,
    val resolved: Boolean = false
)

data class PlaybackErrorEntry(
    val titleId: String,
    val titleName: String,
    val episodeNumber: Int,
    val message: String,
    val errorCode: Int,
    val at: Long
)

/** Configurable Home rails (Stage 6 home section configuration). */
enum class HomeSection(val label: String) {
    TRENDING_MOVIES("Trending Movies"),
    POPULAR_ANIME("Popular Anime"),
    RECENTLY_ADDED("Recently Added"),
    POPULAR_SERIES("Popular Series"),
    TOP_RATED("Top Rated"),
    RECOMMENDED("Recommended For You"),
    BECAUSE_YOU_WATCHED("Because You Watched"),
    RECENTLY_WATCHED("Recently Watched")
}

/**
 * Local user library + settings + admin catalog store.
 * Persistence is a JSON file in private storage. When Supabase is configured
 * and the user signed in with email, watchlist/progress/settings also sync
 * (best-effort, RLS-enforced server-side). Local data stays source of truth.
 */
interface UserLibraryRepository {
    val myList: List<String>
    val favorites: List<String>
    val progress: Map<String, WatchProgress>
    val history: List<HistoryEntry>
    val recentSearches: List<String>
}

class AppState(private val appContext: Context) : UserLibraryRepository {

    private val file = File(appContext.filesDir, "r2pro_library.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val metadataCache = MetadataCache(appContext)

    override var myList by mutableStateOf<List<String>>(emptyList())
        private set
    override var favorites by mutableStateOf<List<String>>(emptyList())
        private set
    override var progress by mutableStateOf<Map<String, WatchProgress>>(emptyMap())
        private set
    override var history by mutableStateOf<List<HistoryEntry>>(emptyList())
        private set
    override var recentSearches by mutableStateOf<List<String>>(emptyList())
        private set

    var catalogTitles by mutableStateOf<List<TitleItem>>(Catalog.titles)
        private set
    var genres by mutableStateOf<List<String>>(Catalog.genres)
        private set
    private var catalogModified = false

    var transientTitles by mutableStateOf<Map<String, TitleItem>>(emptyMap())
        private set

    val publishedTitles: List<TitleItem> get() = catalogTitles.filter { it.published }

    fun findTitle(id: String): TitleItem? =
        catalogTitles.firstOrNull { it.id == id } ?: transientTitles[id]

    fun registerTransient(items: List<TitleItem>) {
        transientTitles = transientTitles + items.associateBy { it.id }
    }

    fun similarTo(item: TitleItem, limit: Int = 8): List<TitleItem> =
        Catalog.similarTo(item, limit, visibleTitles)

    var signedIn by mutableStateOf(true)
    var language by mutableStateOf("Hindi")
    var subtitleLanguage by mutableStateOf("English")
    /** Stage 13: preferred audio track language (Original = no preference). */
    var audioLanguage by mutableStateOf("Original")
    var playbackQuality by mutableStateOf("Auto")
    var notificationsOn by mutableStateOf(true)
    var newEpisodeAlerts by mutableStateOf(true)
    var autoPlayNext by mutableStateOf(true)
    var personalizedRows by mutableStateOf(true)
    var shareWatchHistory by mutableStateOf(false)

    var authSession by mutableStateOf<AuthSession?>(null)
        private set
    var accountEmail by mutableStateOf<String?>(null)
        private set
    private var storedRefreshToken: String? = null
    var lastSyncStatus by mutableStateOf("Local only — backend NOT CONFIGURED")
        private set

    var adminMode by mutableStateOf(false)
    var adminRole by mutableStateOf(AdminRole.SUPER_ADMIN)
    var reports by mutableStateOf<List<ContentReport>>(emptyList())
        private set
    var playbackErrors by mutableStateOf<List<PlaybackErrorEntry>>(emptyList())
        private set
    var homeSectionOrder by mutableStateOf<List<HomeSection>>(HomeSection.values().toList())
        private set
    var homeSectionsEnabled by mutableStateOf<Set<HomeSection>>(HomeSection.values().toSet())
        private set

    // Stage 10 — personalization signals
    var likes by mutableStateOf<List<String>>(emptyList())
        private set
    var notInterested by mutableStateOf<List<String>>(emptyList())
        private set
    /** History older than this is ignored by recommendations after a reset. */
    var recResetAt by mutableStateOf(0L)
        private set
    /** Admin metadata-suggestion review states: suggestionId -> APPROVED/DISMISSED. */
    var suggestionStates by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    // Stage 9 — membership (local state; charging NOT CONFIGURED)
    var planId by mutableStateOf(PlanId.FREE)
        private set
    var planSource by mutableStateOf(PlanSource.FREE)
        private set
    var planExpiresAt by mutableStateOf(0L)
        private set
    var planPriceOverrides by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var planEnabled by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set
    var promoCodes by mutableStateOf<List<PromoCode>>(emptyList())
        private set
    var promoRedemptions by mutableStateOf<List<PromoRedemption>>(emptyList())
        private set
    var appliedPromo by mutableStateOf<PromoRedemption?>(null)
        private set
    var payments by mutableStateOf<List<PaymentRecord>>(emptyList())
        private set

    // =======================================================================
    // Stage 11 — Social & community (local-first)
    // =======================================================================

    var username by mutableStateOf("gyan")
        private set
    var bio by mutableStateOf("")
        private set
    var avatarSeed by mutableStateOf(0)
        private set
    /** Public / Friends / Private */
    var profileVisibility by mutableStateOf("Public")
        private set
    var showWatchlistPublic by mutableStateOf(true)
        private set
    var showHistoryPublic by mutableStateOf(false)
        private set

    var reviews by mutableStateOf<List<Review>>(emptyList())
        private set
    var collections by mutableStateOf<List<TitleCollection>>(emptyList())
        private set
    var friends by mutableStateOf<List<FriendEntry>>(emptyList())
        private set
    var watchParties by mutableStateOf<List<WatchParty>>(emptyList())
        private set
    var partyMessages by mutableStateOf<List<PartyMessage>>(emptyList())
        private set
    var notifications by mutableStateOf<List<AppNotification>>(emptyList())
        private set
    private var dismissedNotificationIds: Set<String> = emptySet()

    val unreadNotificationCount: Int get() = notifications.count { !it.read }

    fun updateSocialProfile(
        newUsername: String, newBio: String, newAvatarSeed: Int,
        visibility: String, showWatchlist: Boolean, showHistory: Boolean
    ): String? {
        val u = newUsername.trim().lowercase()
        if (u.length < 3 || u.length > 24) return "Username must be 3-24 characters"
        if (!u.all { it.isLetterOrDigit() || it == '_' || it == '.' }) {
            return "Username may only contain letters, numbers, _ and ."
        }
        if (newBio.length > 160) return "Bio must be 160 characters or less"
        username = u
        bio = newBio.trim()
        avatarSeed = newAvatarSeed
        profileVisibility = visibility
        showWatchlistPublic = showWatchlist
        showHistoryPublic = showHistory
        save()
        return null
    }

    fun reviewsFor(titleId: String): List<Review> =
        reviews.filter { it.titleId == titleId }.sortedByDescending { it.createdAt }

    fun averageStars(titleId: String): Double? {
        val list = reviews.filter { it.titleId == titleId }
        return if (list.isEmpty()) null else list.sumOf { it.stars }.toDouble() / list.size
    }

    fun myReview(titleId: String): Review? =
        reviews.firstOrNull { it.titleId == titleId && it.author == username }

    /** One review per user per title; re-rating updates it. */
    fun submitReview(titleId: String, stars: Int, text: String): String? {
        if (stars !in 1..5) return "Pick 1-5 stars"
        if (text.length > 1000) return "Review must be 1000 characters or less"
        val existing = myReview(titleId)
        val review = Review(
            id = existing?.id ?: "rev_${System.currentTimeMillis()}",
            titleId = titleId, author = username, stars = stars,
            text = text.trim(), createdAt = System.currentTimeMillis(),
            reported = existing?.reported ?: false
        )
        reviews = listOf(review) + reviews.filterNot { it.id == review.id }
        save()
        return null
    }

    fun deleteMyReview(titleId: String) {
        reviews = reviews.filterNot { it.titleId == titleId && it.author == username }
        save()
    }

    fun reportReview(reviewId: String) {
        reviews = reviews.map { if (it.id == reviewId) it.copy(reported = true) else it }
        val review = reviews.firstOrNull { it.id == reviewId }
        if (review != null) {
            findTitle(review.titleId)?.let {
                addReport(it, "Review reported by $username: \"${review.text.take(80)}\"")
            }
        }
        save()
    }

    // --- Collections ---------------------------------------------------------

    fun createCollection(name: String, titleIds: List<String>): String? {
        val n = name.trim()
        if (n.isEmpty() || n.length > 60) return "Collection name must be 1-60 characters"
        if (titleIds.isEmpty()) return "Add at least one title"
        collections = listOf(
            TitleCollection(
                id = "col_${System.currentTimeMillis()}",
                name = n, titleIds = titleIds.distinct(),
                createdAt = System.currentTimeMillis()
            )
        ) + collections
        save()
        return null
    }

    fun deleteCollection(id: String) {
        collections = collections.filterNot { it.id == id }
        save()
    }

    fun toggleInCollection(collectionId: String, titleId: String) {
        collections = collections.map { col ->
            if (col.id != collectionId) col
            else col.copy(
                titleIds = if (titleId in col.titleIds) col.titleIds - titleId
                else col.titleIds + titleId
            )
        }
        save()
    }

    fun collectionShareCode(collection: TitleCollection): String =
        CollectionShareCodec.encode(collection, username)

    /** Imports a shared collection code. Returns error or null on success. */
    fun importCollection(code: String): String? {
        val decoded = CollectionShareCodec.decode(code)
            ?: return "That does not look like an R2 PRO collection code"
        val (name, owner, ids) = decoded
        val known = ids.filter { findTitle(it) != null }
        if (known.isEmpty()) {
            return "None of the titles in this collection exist in your catalog"
        }
        collections = listOf(
            TitleCollection(
                id = "col_${System.currentTimeMillis()}",
                name = name, titleIds = known,
                createdAt = System.currentTimeMillis(),
                importedFrom = owner.ifBlank { null }
            )
        ) + collections
        save()
        return null
    }

    /** Adds every title in a collection to My List. Returns how many were new. */
    fun addCollectionToMyList(collection: TitleCollection): Int {
        val newOnes = collection.titleIds.filter { it !in myList && findTitle(it) != null }
        if (newOnes.isNotEmpty()) {
            myList = myList + newOnes
            save()
            newOnes.forEach { syncWatchlist(it, true) }
        }
        return newOnes.size
    }

    // --- Friends (local structure; requests sync when backend configured) ---

    fun addFriend(rawUsername: String): String? {
        val u = rawUsername.trim().lowercase().removePrefix("@")
        if (u.length < 3 || u.length > 24) return "Enter a valid username (3-24 characters)"
        if (!u.all { it.isLetterOrDigit() || it == '_' || it == '.' }) {
            return "Username may only contain letters, numbers, _ and ."
        }
        if (u == username) return "That is your own username"
        if (friends.any { it.username == u }) return "@$u is already in your list"
        friends = listOf(
            FriendEntry(u, FriendStatus.PENDING_OUTGOING, System.currentTimeMillis())
        ) + friends
        save()
        return null
    }

    fun removeFriend(usernameToRemove: String) {
        friends = friends.filterNot { it.username == usernameToRemove }
        save()
    }

    fun blockFriend(usernameToBlock: String) {
        friends = friends.map {
            if (it.username == usernameToBlock) it.copy(status = FriendStatus.BLOCKED) else it
        }
        save()
    }

    fun unblockFriend(usernameToUnblock: String) {
        friends = friends.map {
            if (it.username == usernameToUnblock) {
                it.copy(status = FriendStatus.PENDING_OUTGOING)
            } else it
        }
        save()
    }

    // --- Watch Party (local rooms; realtime sync NOT CONFIGURED) -------------

    /**
     * Creates a local Watch Party room. Playback synchronization and remote
     * participants need Supabase Realtime (NOT CONFIGURED) — the room, invite
     * code and chat are real local state and are labelled as such.
     */
    fun createWatchParty(item: TitleItem, episode: Int): Pair<WatchParty?, String?> {
        if (!EntitlementManager.canWatchParty(this)) {
            return null to "Watch Party hosting needs Premium or Ultimate. " +
                "See Membership in Profile."
        }
        if (!item.playable) {
            return null to (item.playBlockedReason ?: "This title is not playable yet")
        }
        val code = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }
            .joinToString("")
        val party = WatchParty(
            id = "party_${System.currentTimeMillis()}",
            inviteCode = code,
            titleId = item.id, titleName = item.title, episode = episode,
            hostUsername = username, createdAt = System.currentTimeMillis()
        )
        watchParties = listOf(party) + watchParties
        addNotification(
            NotificationKind.PARTY,
            "Watch Party created",
            "Invite code $code for ${item.title}. Friends join when realtime " +
                "sync is configured.",
            item.id
        )
        save()
        return party to null
    }

    fun endWatchParty(partyId: String) {
        watchParties = watchParties.map {
            if (it.id == partyId) it.copy(active = false) else it
        }
        save()
    }

    fun partyByCode(code: String): WatchParty? =
        watchParties.firstOrNull {
            it.active && it.inviteCode.equals(code.trim(), ignoreCase = true)
        }

    fun messagesForParty(partyId: String): List<PartyMessage> =
        partyMessages.filter { it.partyId == partyId }.sortedBy { it.createdAt }

    fun sendPartyMessage(partyId: String, text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return "Message is empty"
        if (t.length > 500) return "Message must be 500 characters or less"
        partyMessages = partyMessages + PartyMessage(
            id = "msg_${System.currentTimeMillis()}",
            partyId = partyId, author = username, text = t,
            createdAt = System.currentTimeMillis()
        )
        save()
        return null
    }

    // --- Notifications center -------------------------------------------------

    fun addNotification(
        kind: NotificationKind, title: String, body: String, titleId: String? = null
    ) {
        val id = "n_${kind.name}_${titleId ?: ""}_${System.currentTimeMillis()}"
        notifications = (listOf(
            AppNotification(id, kind, title, body, titleId, System.currentTimeMillis())
        ) + notifications).take(100)
    }

    /**
     * Derives real notifications from current state: fresh arrivals, new
     * episodes and plan expiry. Idempotent — deterministic ids, dismissed
     * ids are remembered.
     */
    fun refreshNotifications() {
        val existing = notifications.map { it.id }.toSet()
        val generated = mutableListOf<AppNotification>()
        if (notificationsOn) {
            publishedTitles.filter { it.addedDaysAgo <= 7 }
                .sortedBy { it.addedDaysAgo }
                .take(8)
                .forEach { item ->
                    val id = "arrival_${item.id}"
                    if (id in existing || id in dismissedNotificationIds) return@forEach
                    val isEpisode = item.isEpisodic && item.addedDaysAgo <= 3
                    if (isEpisode && !newEpisodeAlerts) return@forEach
                    generated += AppNotification(
                        id = id,
                        kind = if (isEpisode) NotificationKind.NEW_EPISODE
                        else NotificationKind.NEW_ARRIVAL,
                        title = if (isEpisode) "New episodes: ${item.title}"
                        else "Just added: ${item.title}",
                        body = when {
                            item.addedDaysAgo == 0 -> "Added today • ${item.genres.firstOrNull() ?: ""}"
                            item.addedDaysAgo == 1 -> "Added yesterday"
                            else -> "Added ${item.addedDaysAgo} days ago"
                        },
                        titleId = item.id,
                        createdAt = System.currentTimeMillis() -
                            item.addedDaysAgo * 86_400_000L
                    )
                }
            val expiry = planExpiresAt
            if (planId != PlanId.FREE && expiry > System.currentTimeMillis() &&
                expiry - System.currentTimeMillis() <= 7 * 86_400_000L
            ) {
                val id = "plan_expiry_$expiry"
                if (id !in existing && id !in dismissedNotificationIds) {
                    val days = ((expiry - System.currentTimeMillis()) / 86_400_000L)
                        .coerceAtLeast(0)
                    generated += AppNotification(
                        id = id,
                        kind = NotificationKind.PLAN_EXPIRY,
                        title = "${planId.label} plan expiring",
                        body = if (days == 0L) "Your plan expires today."
                        else "Your plan expires in $days day${if (days == 1L) "" else "s"}.",
                        createdAt = System.currentTimeMillis()
                    )
                }
            }
        }
        if (generated.isNotEmpty()) {
            notifications = (generated + notifications)
                .sortedByDescending { it.createdAt }.take(100)
            save()
        }
    }

    fun markNotificationRead(id: String) {
        notifications = notifications.map { if (it.id == id) it.copy(read = true) else it }
        save()
    }

    fun markAllNotificationsRead() {
        notifications = notifications.map { it.copy(read = true) }
        save()
    }

    fun dismissNotification(id: String) {
        dismissedNotificationIds = dismissedNotificationIds + id
        notifications = notifications.filterNot { it.id == id }
        save()
    }

    fun clearNotifications() {
        dismissedNotificationIds = dismissedNotificationIds + notifications.map { it.id }
        notifications = emptyList()
        save()
    }

    // =======================================================================
    // Stage 12 — Profiles, parental controls, downloads, devices
    // =======================================================================

    var profiles by mutableStateOf(
        listOf(LocalProfile(id = "p_main", name = "Gyan", avatarSeed = 0))
    )
        private set
    var activeProfileId by mutableStateOf("p_main")
        private set
    var profilePickerOnLaunch by mutableStateOf(false)
        private set
    private var profileSnapshots: MutableMap<String, JSONObject> = mutableMapOf()

    val activeProfile: LocalProfile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()

    /** Catalog as the active profile may browse it (age cap + territory). */
    val visibleTitles: List<TitleItem>
        get() = publishedTitles.filter {
            it.ageValue <= activeProfile.maxAge && it.availableInRegion(region)
        }

    fun ageBlocked(item: TitleItem): Boolean = item.ageValue > activeProfile.maxAge

    private fun snapshotLibrary(): JSONObject = JSONObject().apply {
        put("myList", JSONArray(myList))
        put("favorites", JSONArray(favorites))
        put("recentSearches", JSONArray(recentSearches))
        put("likes", JSONArray(likes))
        put("notInterested", JSONArray(notInterested))
        put("recResetAt", recResetAt)
        put("progress", JSONArray().apply {
            progress.values.forEach { wp ->
                put(JSONObject().apply {
                    put("titleId", wp.titleId); put("episode", wp.episodeNumber)
                    put("positionMs", wp.positionMs); put("durationMs", wp.durationMs)
                    put("updatedAt", wp.updatedAt)
                })
            }
        })
        put("history", JSONArray().apply {
            history.forEach { h ->
                put(JSONObject().apply {
                    put("titleId", h.titleId); put("episode", h.episodeNumber)
                    put("watchedAt", h.watchedAt)
                })
            }
        })
        put("language", language)
        put("subtitleLanguage", subtitleLanguage)
        put("audioLanguage", audioLanguage)
        put("playbackQuality", playbackQuality)
        put("autoPlayNext", autoPlayNext)
        put("personalizedRows", personalizedRows)
    }

    private fun applySnapshot(snapshot: JSONObject?) {
        if (snapshot == null) {
            myList = emptyList(); favorites = emptyList()
            recentSearches = emptyList(); likes = emptyList()
            notInterested = emptyList(); recResetAt = 0L
            progress = emptyMap(); history = emptyList()
            return
        }
        myList = snapshot.optJSONArray("myList").toStringList()
        favorites = snapshot.optJSONArray("favorites").toStringList()
        recentSearches = snapshot.optJSONArray("recentSearches").toStringList()
        likes = snapshot.optJSONArray("likes").toStringList()
        notInterested = snapshot.optJSONArray("notInterested").toStringList()
        recResetAt = snapshot.optLong("recResetAt", 0L)
        val prog = mutableMapOf<String, WatchProgress>()
        val progArr = snapshot.optJSONArray("progress")
        if (progArr != null) {
            for (i in 0 until progArr.length()) {
                val o = progArr.getJSONObject(i)
                val wp = WatchProgress(
                    o.optString("titleId"), o.optInt("episode", 0),
                    o.optLong("positionMs", 0), o.optLong("durationMs", 0),
                    o.optLong("updatedAt", 0)
                )
                if (wp.titleId.isNotBlank()) prog[wp.titleId] = wp
            }
        }
        progress = prog
        val hist = mutableListOf<HistoryEntry>()
        val histArr = snapshot.optJSONArray("history")
        if (histArr != null) {
            for (i in 0 until histArr.length()) {
                val o = histArr.getJSONObject(i)
                hist += HistoryEntry(
                    o.optString("titleId"), o.optInt("episode", 0), o.optLong("watchedAt", 0)
                )
            }
        }
        history = hist
        language = snapshot.optString("language", language)
        subtitleLanguage = snapshot.optString("subtitleLanguage", subtitleLanguage)
        audioLanguage = snapshot.optString("audioLanguage", audioLanguage)
        playbackQuality = snapshot.optString("playbackQuality", playbackQuality)
        autoPlayNext = snapshot.optBoolean("autoPlayNext", autoPlayNext)
        personalizedRows = snapshot.optBoolean("personalizedRows", personalizedRows)
    }

    fun switchProfile(profileId: String) {
        if (profileId == activeProfileId) return
        if (profiles.none { it.id == profileId }) return
        profileSnapshots[activeProfileId] = snapshotLibrary()
        activeProfileId = profileId
        applySnapshot(profileSnapshots[profileId])
        save()
    }

    fun createProfile(name: String, isChild: Boolean, maxAge: Int): String? {
        val n = name.trim()
        if (n.isEmpty() || n.length > 30) return "Profile name must be 1-30 characters"
        val limit = EntitlementManager.profilesLimit(this)
        if (profiles.size >= limit) {
            return "Your ${EntitlementManager.currentPlan(this).id.label} plan allows " +
                "$limit profile${if (limit == 1) "" else "s"}. Upgrade in Membership " +
                "to add more."
        }
        val profile = LocalProfile(
            id = "p_${System.currentTimeMillis()}",
            name = n,
            avatarSeed = profiles.size % 6,
            isChild = isChild,
            maxAge = if (isChild) maxAge.coerceIn(0, 18) else maxAge
        )
        profiles = profiles + profile
        save()
        return null
    }

    fun deleteProfile(profileId: String): String? {
        if (profiles.size <= 1) return "At least one profile is required"
        if (profileId == activeProfileId) {
            return "Switch to another profile before deleting this one"
        }
        profiles = profiles.filterNot { it.id == profileId }
        profileSnapshots.remove(profileId)
        save()
        return null
    }

    fun updateProfile(profile: LocalProfile): String? {
        if (profile.name.isBlank() || profile.name.length > 30) {
            return "Profile name must be 1-30 characters"
        }
        profiles = profiles.map { if (it.id == profile.id) profile else it }
        save()
        return null
    }

    fun updateProfilePickerOnLaunch(enabled: Boolean) {
        profilePickerOnLaunch = enabled
        save()
    }

    // --- Parental PIN ---------------------------------------------------------

    private var parentalPinHash: String? = null
    private var parentalPinSalt: String? = null
    var hasParentalPin by mutableStateOf(false)
        private set

    fun setParentalPin(pin: String): String? {
        if (pin.length !in 4..8 || !pin.all { it.isDigit() }) {
            return "PIN must be 4-8 digits"
        }
        val salt = PinHasher.newSalt()
        parentalPinSalt = salt
        parentalPinHash = PinHasher.hash(pin, salt)
        hasParentalPin = true
        save()
        return null
    }

    fun verifyParentalPin(pin: String): Boolean {
        val salt = parentalPinSalt ?: return false
        val hash = parentalPinHash ?: return false
        return PinHasher.hash(pin, salt) == hash
    }

    fun clearParentalPin(currentPin: String): String? {
        if (!hasParentalPin) return null
        if (!verifyParentalPin(currentPin)) return "Current PIN is incorrect"
        parentalPinHash = null
        parentalPinSalt = null
        hasParentalPin = false
        save()
        return null
    }

    // --- Downloads -------------------------------------------------------------

    val downloadEngine: DownloadEngine = DownloadEngine(
        appContext = appContext,
        scope = scope,
        onPersist = { save() },
        onCompleted = { record ->
            addNotification(
                NotificationKind.DOWNLOAD,
                "Download complete",
                "${record.titleName} is ready to watch offline.",
                record.titleId
            )
        }
    )

    val downloads: List<DownloadRecord> get() = downloadEngine.records

    /**
     * Starts a download after entitlement + availability checks.
     * Returns an error message, or null when started.
     */
    fun startDownload(item: TitleItem, episode: Int): String? {
        if (!EntitlementManager.canDownload(this)) {
            return "Offline downloads need Premium or Ultimate. " +
                "See Membership in Profile."
        }
        if (!item.playable) {
            return item.playBlockedReason ?: "No downloadable asset for this title"
        }
        if (ageBlocked(item)) return "Blocked by parental controls for this profile"
        val quality = when {
            downloadQuality != "Auto" &&
                EntitlementManager.canUseQuality(this, downloadQuality) -> downloadQuality
            else -> EntitlementManager.currentPlan(this).qualityCap
        }
        return downloadEngine.start(item, episode, quality, wifiOnlyDownloads)
    }

    // =======================================================================
    // Stage 13 — Premium UX settings
    // =======================================================================

    var reducedMotion by mutableStateOf(false)
        private set
    var highContrastText by mutableStateOf(false)
        private set
    var dataSaver by mutableStateOf(false)
        private set
    var wifiOnlyDownloads by mutableStateOf(true)
        private set
    var downloadQuality by mutableStateOf("Auto")
        private set
    /** Small / Medium / Large */
    var subtitleSize by mutableStateOf("Medium")
        private set
    var subtitleBackground by mutableStateOf(true)
        private set

    fun updateReducedMotion(value: Boolean) { reducedMotion = value; save() }
    fun updateHighContrastText(value: Boolean) { highContrastText = value; save() }
    fun updateDataSaver(value: Boolean) { dataSaver = value; save() }
    fun updateWifiOnlyDownloads(value: Boolean) { wifiOnlyDownloads = value; save() }
    fun updateDownloadQuality(value: String) { downloadQuality = value; save() }
    fun updateSubtitleSize(value: String) { subtitleSize = value; save() }
    fun updateSubtitleBackground(value: Boolean) { subtitleBackground = value; save() }

    // =======================================================================
    // Stage 14 — Platform control center
    // =======================================================================

    var maintenanceBanner by mutableStateOf("")
        private set
    var maintenanceBannerOn by mutableStateOf(false)
        private set
    var featuredRotationOn by mutableStateOf(true)
        private set
    var auditLog by mutableStateOf<List<AuditEntry>>(emptyList())
        private set
    var automationJobs by mutableStateOf(
        listOf(
            AutomationJob(
                "metadata-scan", "Metadata quality scan",
                "Checks every catalog title for missing metadata, duplicates " +
                    "and licensed-without-asset problems."
            ),
            AutomationJob(
                "catalog-integrity", "Catalog integrity check",
                "Verifies ids are unique, genres exist and episodic titles " +
                    "have episode metadata."
            ),
            AutomationJob(
                "storage-check", "Download storage check",
                "Compares download records with files on disk and reports " +
                    "orphans or missing files."
            )
        )
    )
        private set

    fun logAudit(action: String, detail: String) {
        auditLog = (listOf(
            AuditEntry(
                id = "audit_${System.currentTimeMillis()}",
                action = action, detail = detail,
                role = adminRole.label, at = System.currentTimeMillis()
            )
        ) + auditLog).take(300)
    }

    fun clearAuditLog() {
        if (!can(Permission.MANAGE_PLATFORM)) return
        auditLog = emptyList()
        logAudit("audit.clear", "Audit log cleared")
        save()
    }

    fun setMaintenanceBanner(text: String, on: Boolean): String? {
        if (!can(Permission.MANAGE_PLATFORM)) {
            return "No permission for role ${adminRole.label}"
        }
        if (text.length > 200) return "Banner must be 200 characters or less"
        maintenanceBanner = text.trim()
        maintenanceBannerOn = on && maintenanceBanner.isNotBlank()
        logAudit(
            "config.maintenance_banner",
            if (maintenanceBannerOn) "Banner ON: \"${maintenanceBanner.take(60)}\""
            else "Banner OFF"
        )
        save()
        return null
    }

    fun setFeaturedRotation(on: Boolean) {
        if (!can(Permission.MANAGE_PLATFORM)) return
        featuredRotationOn = on
        logAudit("config.featured_rotation", if (on) "Rotation ON" else "Rotation OFF")
        save()
    }

    /** Runs a local automation job for real and records the result. */
    fun runAutomationJob(jobId: String): String {
        val result = when (jobId) {
            "metadata-scan" -> {
                val issues = MetadataQuality.issues(catalogTitles)
                if (issues.isEmpty()) {
                    "PASS — no metadata issues in ${catalogTitles.size} titles"
                } else {
                    "Found ${issues.size} issue(s) across " +
                        "${issues.map { it.titleId }.distinct().size} title(s). " +
                        "See Admin Quality tab."
                }
            }
            "catalog-integrity" -> {
                val problems = mutableListOf<String>()
                val ids = catalogTitles.map { it.id }
                if (ids.size != ids.distinct().size) problems += "duplicate title ids"
                val unknownGenres = catalogTitles.flatMap { it.genres }
                    .filter { it !in genres }.distinct()
                if (unknownGenres.isNotEmpty()) {
                    problems += "unknown genres: ${unknownGenres.joinToString(", ")}"
                }
                val noEpisodes = catalogTitles.count { it.isEpisodic && it.episodes.isEmpty() }
                if (noEpisodes > 0) problems += "$noEpisodes episodic title(s) without episodes"
                if (problems.isEmpty()) {
                    "PASS — ${catalogTitles.size} titles, ids unique, genres valid"
                } else "Problems: ${problems.joinToString("; ")}"
            }
            "storage-check" -> {
                val dir = downloadEngine.downloadsDir
                val filesOnDisk = dir.listFiles()?.filter { it.isFile }
                    ?.map { it.name }?.toSet() ?: emptySet()
                val recorded = downloads.map { it.fileName }.toSet()
                val orphans = filesOnDisk - recorded
                val missing = downloads
                    .filter { it.status == DownloadStatus.COMPLETED && it.fileName !in filesOnDisk }
                when {
                    orphans.isEmpty() && missing.isEmpty() ->
                        "PASS — ${downloads.size} download record(s), " +
                            "${downloadEngine.storageBytes() / 1024} KB on disk"
                    else -> "Orphan files: ${orphans.size}, " +
                        "completed-but-missing: ${missing.size}"
                }
            }
            else -> "Unknown job"
        }
        automationJobs = automationJobs.map { job ->
            if (job.id == jobId) {
                job.copy(
                    lastRunAt = System.currentTimeMillis(),
                    lastResult = result,
                    runCount = job.runCount + 1
                )
            } else job
        }
        logAudit("automation.run", "$jobId — $result")
        save()
        return result
    }

    /** Full local-data backup as JSON (for share-sheet export). */
    fun exportBackupJson(): String {
        save()
        return runCatching { file.readText() }.getOrDefault("{}")
    }

    /**
     * Restores a backup produced by [exportBackupJson]. Validates before
     * writing; on any failure the current data is left untouched.
     */
    fun importBackupJson(json: String): String? {
        if (!can(Permission.MANAGE_PLATFORM)) {
            return "No permission for role ${adminRole.label}"
        }
        val parsed = runCatching { JSONObject(json.trim()) }.getOrNull()
            ?: return "Backup is not valid JSON"
        if (!parsed.has("settings") && !parsed.has("myList")) {
            return "This does not look like an R2 PRO backup"
        }
        val previous = runCatching { file.readText() }.getOrNull()
        return try {
            file.writeText(parsed.toString())
            load()
            logAudit("backup.import", "Local data restored from backup")
            save()
            null
        } catch (e: Exception) {
            if (previous != null) runCatching { file.writeText(previous) }
            runCatching { load() }
            "Import failed: ${e.message}. Your previous data was kept."
        }
    }

    // =======================================================================
    // Stage 15 — Language & region
    // =======================================================================

    /** UI language code ("en", "hi"; more structured, marked coming soon). */
    var appLanguage by mutableStateOf("en")
        private set
    /** Territory used for regional availability filtering. */
    var region by mutableStateOf("IN")
        private set

    fun setAppLanguage(code: String): String? {
        val language = AppLanguages.byCode(code)
        if (!language.available) {
            return "${language.label} translation is coming soon — " +
                "English and Hindi are available now."
        }
        appLanguage = code
        save()
        return null
    }

    fun updateRegion(code: String) {
        region = code.uppercase()
        save()
    }

    fun can(permission: Permission): Boolean = adminMode && adminRole.can(permission)

    init {
        load()
        restoreSession()
        refreshNotifications()
    }

    fun isInMyList(id: String): Boolean = id in myList
    fun toggleMyList(id: String) {
        val adding = id !in myList
        myList = if (adding) myList + id else myList - id
        save()
        syncWatchlist(id, adding)
    }

    fun isFavorite(id: String): Boolean = id in favorites
    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        save()
    }

    // --- Stage 10 personalization signals -----------------------------------

    fun isLiked(id: String): Boolean = id in likes
    fun toggleLike(id: String) {
        likes = if (id in likes) likes - id else likes + id
        if (id in likes) notInterested = notInterested - id
        save()
    }

    fun isNotInterested(id: String): Boolean = id in notInterested
    fun toggleNotInterested(id: String) {
        notInterested = if (id in notInterested) notInterested - id else notInterested + id
        if (id in notInterested) likes = likes - id
        save()
    }

    /** Clears like/not-interested signals and stops history feeding recommendations. */
    fun resetRecommendations() {
        likes = emptyList()
        notInterested = emptyList()
        recResetAt = System.currentTimeMillis()
        save()
    }

    fun setSuggestionState(suggestionId: String, status: String) {
        if (!can(Permission.MANAGE_CONTENT)) return
        suggestionStates = suggestionStates + (suggestionId to status)
        save()
    }

    // --- Stage 9 membership ---------------------------------------------------

    /**
     * Local preview-plan switcher for testing entitlements. This is NOT a
     * purchase: no money moves, and the UI labels it as preview everywhere.
     */
    fun setPreviewPlan(plan: PlanId) {
        if (plan == PlanId.FREE) {
            planId = PlanId.FREE
            planSource = PlanSource.FREE
            planExpiresAt = 0L
        } else {
            planId = plan
            planSource = PlanSource.PREVIEW
            planExpiresAt = System.currentTimeMillis() + 30L * 86_400_000L
        }
        save()
    }

    /** Cancels back to Free. For a future paid plan this must go through the
     *  server (Razorpay subscription cancel); locally it ends the preview. */
    fun cancelPlan() {
        planId = PlanId.FREE
        planSource = PlanSource.FREE
        planExpiresAt = 0L
        save()
    }

    fun isPlanEnabled(plan: PlanId): Boolean = planEnabled[plan.name] ?: true

    fun setPlanPrice(plan: PlanId, priceInr: Int): String? {
        if (!can(Permission.MANAGE_PLANS)) return "No permission for role ${adminRole.label}"
        if (priceInr < 0 || priceInr > 100_000) return "Price must be between 0 and 100000"
        planPriceOverrides = planPriceOverrides + (plan.name to priceInr)
        logAudit("plan.price", "${plan.name} = INR $priceInr")
        save()
        return null
    }

    fun setPlanEnabled(plan: PlanId, enabled: Boolean) {
        if (!can(Permission.MANAGE_PLANS)) return
        planEnabled = planEnabled + (plan.name to enabled)
        logAudit("plan.enabled", "${plan.name} enabled=$enabled")
        save()
    }

    fun upsertPromo(promo: PromoCode): String? {
        if (!can(Permission.MANAGE_PLANS)) return "No permission for role ${adminRole.label}"
        val code = promo.code.trim().uppercase()
        if (code.length < 3 || code.length > 24) return "Code must be 3-24 characters"
        if (!code.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
            return "Code may only contain letters, numbers, - and _"
        }
        if (promo.percentOff !in 1..90) return "Discount must be 1-90%"
        if (promo.maxRedemptions < 1) return "Max redemptions must be at least 1"
        if (promo.expiresAt <= System.currentTimeMillis()) return "Expiry must be in the future"
        val normalized = promo.copy(code = code)
        promoCodes = if (promoCodes.any { it.code == code }) {
            promoCodes.map { if (it.code == code) normalized else it }
        } else {
            promoCodes + normalized
        }
        save()
        return null
    }

    fun deletePromo(code: String) {
        if (!can(Permission.MANAGE_PLANS)) return
        promoCodes = promoCodes.filterNot { it.code == code }
        logAudit("promo.delete", code)
        save()
    }

    /**
     * Redeems a promo code locally: validates and records the redemption.
     * The discount applies at checkout once payments are configured; a promo
     * alone never grants a paid plan. Returns an error or null on success.
     */
    fun redeemPromo(rawCode: String): String? {
        val code = rawCode.trim().uppercase()
        if (code.isEmpty()) return "Enter a promo code"
        val promo = promoCodes.firstOrNull { it.code == code }
            ?: return "Promo code not found"
        if (!promo.active) return "This promo code is disabled"
        if (promo.expiresAt <= System.currentTimeMillis()) return "This promo code has expired"
        val used = promoRedemptions.count { it.code == code }
        if (used >= promo.maxRedemptions) return "This promo code is fully redeemed"
        if (promoRedemptions.any { it.code == code }) return "You already redeemed this code"
        val redemption = PromoRedemption(
            code = code, planId = promo.planId,
            percentOff = promo.percentOff, redeemedAt = System.currentTimeMillis()
        )
        promoRedemptions = promoRedemptions + redemption
        appliedPromo = redemption
        save()
        return null
    }

    fun progressFor(id: String): WatchProgress? = progress[id]

    fun saveProgress(titleId: String, episodeNumber: Int, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val entry = WatchProgress(titleId, episodeNumber, positionMs, durationMs, System.currentTimeMillis())
        progress = progress + (titleId to entry)
        save()
        syncProgress(entry)
    }

    fun recordWatch(titleId: String, episodeNumber: Int) {
        history = (listOf(HistoryEntry(titleId, episodeNumber, System.currentTimeMillis())) +
            history.filterNot { it.titleId == titleId }).take(50)
        save()
    }

    fun clearHistory() {
        history = emptyList()
        save()
    }

    fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        recentSearches = (listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(10)
        save()
    }

    fun clearRecentSearches() {
        recentSearches = emptyList()
        save()
    }

    fun saveSettings() {
        save()
        syncSettings()
    }

    fun addReport(item: TitleItem, reason: String) {
        reports = listOf(
            ContentReport(
                id = "r${System.currentTimeMillis()}",
                titleId = item.id, titleName = item.title,
                reason = reason, createdAt = System.currentTimeMillis()
            )
        ) + reports
        save()
    }

    fun resolveReport(id: String) {
        if (!can(Permission.MODERATE_REPORTS)) return
        reports = reports.map { if (it.id == id) it.copy(resolved = true) else it }
        logAudit("report.resolve", id)
        save()
    }

    fun logPlaybackError(item: TitleItem, episode: Int, message: String, errorCode: Int) {
        playbackErrors = (listOf(
            PlaybackErrorEntry(item.id, item.title, episode, message, errorCode, System.currentTimeMillis())
        ) + playbackErrors).take(100)
        save()
    }

    fun clearPlaybackErrors() {
        if (!can(Permission.VIEW_SYSTEM)) return
        playbackErrors = emptyList()
        logAudit("errors.clear", "Playback error log cleared")
        save()
    }

    /** Returns an error message, or null on success. Stage 7 input validation. */
    fun upsertTitle(item: TitleItem): String? {
        if (!can(Permission.MANAGE_CONTENT)) return "No permission for role ${adminRole.label}"
        if (item.title.isBlank()) return "Title is required"
        if (item.title.length > 120) return "Title is too long (max 120 characters)"
        if (item.description.length > 2000) return "Description is too long (max 2000 characters)"
        if (item.year !in 1900..2100) return "Year must be between 1900 and 2100"
        if (item.rating < 0.0 || item.rating > 10.0) return "Rating must be between 0 and 10"
        if (item.popularity !in 0..100) return "Popularity must be between 0 and 100"
        if (item.runtimeMin != null && item.runtimeMin <= 0) return "Runtime must be positive"
        if (item.seasons < 0) return "Seasons cannot be negative"
        if (item.genres.isEmpty()) return "At least one genre is required"
        val asset = item.videoAssetUrl
        if (!asset.isNullOrBlank() && !asset.startsWith("https://")) {
            return "Video asset URL must be https:// (cleartext is blocked)"
        }
        val existing = catalogTitles.any { it.id == item.id }
        catalogTitles = if (existing) {
            catalogTitles.map { if (it.id == item.id) item else it }
        } else {
            listOf(item) + catalogTitles
        }
        catalogModified = true
        logAudit("content.upsert", "${if (existing) "Edited" else "Added"} title ${item.id}")
        save()
        return null
    }

    fun deleteTitle(id: String): String? {
        if (!can(Permission.MANAGE_CONTENT)) return "No permission for role ${adminRole.label}"
        catalogTitles = catalogTitles.filterNot { it.id == id }
        logAudit("content.delete", "Deleted title $id")
        myList = myList - id
        favorites = favorites - id
        catalogModified = true
        save()
        return null
    }

    fun setPublished(id: String, published: Boolean) {
        if (!can(Permission.MANAGE_CONTENT)) return
        catalogTitles = catalogTitles.map { if (it.id == id) it.copy(published = published) else it }
        logAudit("content.publish", "$id published=$published")
        catalogModified = true
        save()
    }

    fun setFeatured(id: String, featured: Boolean) {
        if (!can(Permission.MANAGE_HOME)) return
        catalogTitles = catalogTitles.map { if (it.id == id) it.copy(featured = featured) else it }
        logAudit("content.featured", "$id featured=$featured")
        catalogModified = true
        save()
    }

    fun addGenre(name: String): String? {
        if (!can(Permission.MANAGE_GENRES)) return "No permission for role ${adminRole.label}"
        val g = name.trim()
        if (g.isEmpty()) return "Genre name is required"
        if (genres.any { it.equals(g, ignoreCase = true) }) return "Genre already exists"
        genres = genres + g
        logAudit("genre.add", g)
        save()
        return null
    }

    fun removeGenre(name: String) {
        if (!can(Permission.MANAGE_GENRES)) return
        genres = genres - name
        logAudit("genre.remove", name)
        save()
    }

    fun toggleHomeSection(section: HomeSection, enabled: Boolean) {
        if (!can(Permission.MANAGE_HOME)) return
        homeSectionsEnabled = if (enabled) homeSectionsEnabled + section else homeSectionsEnabled - section
        save()
    }

    fun moveHomeSection(section: HomeSection, up: Boolean) {
        if (!can(Permission.MANAGE_HOME)) return
        val list = homeSectionOrder.toMutableList()
        val index = list.indexOf(section)
        val target = if (up) index - 1 else index + 1
        if (index < 0 || target !in list.indices) return
        val tmp = list[target]; list[target] = list[index]; list[index] = tmp
        homeSectionOrder = list
        save()
    }

    fun resetCatalogToBundled() {
        if (!can(Permission.MANAGE_CONTENT)) return
        catalogTitles = Catalog.titles
        genres = Catalog.genres
        catalogModified = false
        logAudit("catalog.reset", "Catalog reset to bundled originals")
        save()
    }

    fun storageBytes(): Long =
        runCatching { appContext.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            .getOrDefault(0L)

    private fun restoreSession() {
        val token = storedRefreshToken ?: return
        if (!SupabaseClient.configured) return
        scope.launch {
            runCatching { SupabaseClient.refresh(token) }
                .onSuccess { session ->
                    authSession = session
                    accountEmail = session.email.ifBlank { accountEmail }
                    storedRefreshToken = session.refreshToken
                    signedIn = true
                    lastSyncStatus = "Cloud session restored"
                    save()
                }
                .onFailure { lastSyncStatus = "Cloud session expired — sign in again" }
        }
    }

    suspend fun signInEmail(email: String, password: String): Result<Unit> = runCatching {
        val session = SupabaseClient.signIn(email.trim(), password)
        authSession = session
        accountEmail = session.email
        storedRefreshToken = session.refreshToken
        signedIn = true
        lastSyncStatus = "Signed in — cloud sync active"
        save()
        syncAll()
    }

    suspend fun signUpEmail(email: String, password: String): Result<String> = runCatching {
        val session = SupabaseClient.signUp(email.trim(), password)
        if (session.accessToken.isBlank()) {
            "Account created. Verify your email, then sign in."
        } else {
            authSession = session
            accountEmail = session.email
            storedRefreshToken = session.refreshToken
            signedIn = true
            lastSyncStatus = "Signed in — cloud sync active"
            save()
            syncAll()
            "Account created and signed in."
        }
    }

    fun signOut() {
        val token = authSession?.accessToken
        authSession = null
        storedRefreshToken = null
        signedIn = false
        lastSyncStatus = if (SupabaseClient.configured) "Signed out" else "Local only — backend NOT CONFIGURED"
        save()
        if (token != null) scope.launch { SupabaseClient.signOut(token) }
    }

    private fun syncAll() {
        myList.forEach { syncWatchlist(it, true) }
        progress.values.forEach { syncProgress(it) }
        syncSettings()
    }

    private fun syncWatchlist(titleId: String, adding: Boolean) {
        val session = authSession ?: return
        if (!SupabaseClient.configured) return
        scope.launch {
            runCatching {
                if (adding) {
                    SupabaseClient.upsert(
                        "watchlist", session.accessToken,
                        JSONObject().put("user_id", session.userId).put("title_ref", titleId),
                        onConflict = "user_id,title_ref"
                    )
                } else {
                    SupabaseClient.delete(
                        "watchlist", session.accessToken,
                        "user_id=eq.${session.userId}&title_ref=eq.${Http.enc(titleId)}"
                    )
                }
            }.onSuccess { lastSyncStatus = "Cloud sync active" }
                .onFailure { lastSyncStatus = "Sync failed: ${it.message}" }
        }
    }

    private fun syncProgress(entry: WatchProgress) {
        val session = authSession ?: return
        if (!SupabaseClient.configured) return
        scope.launch {
            runCatching {
                SupabaseClient.upsert(
                    "watch_history", session.accessToken,
                    JSONObject()
                        .put("user_id", session.userId)
                        .put("title_ref", entry.titleId)
                        .put("episode_number", entry.episodeNumber)
                        .put("position_ms", entry.positionMs)
                        .put("duration_ms", entry.durationMs),
                    onConflict = "user_id,title_ref,episode_number"
                )
            }.onFailure { lastSyncStatus = "Sync failed: ${it.message}" }
        }
    }

    private fun syncSettings() {
        val session = authSession ?: return
        if (!SupabaseClient.configured) return
        scope.launch {
            runCatching {
                SupabaseClient.upsert(
                    "user_settings", session.accessToken,
                    JSONObject()
                        .put("user_id", session.userId)
                        .put("language", language)
                        .put("subtitle_language", subtitleLanguage)
                        .put("playback_quality", playbackQuality)
                        .put("autoplay_next", autoPlayNext)
                        .put("notifications_on", notificationsOn),
                    onConflict = "user_id"
                )
            }.onFailure { lastSyncStatus = "Sync failed: ${it.message}" }
        }
    }

    private fun load() {
        try {
            if (!file.exists()) {
                seedFirstRun()
                return
            }
            val root = JSONObject(file.readText())
            myList = root.optJSONArray("myList").toStringList()
            favorites = root.optJSONArray("favorites").toStringList()
            recentSearches = root.optJSONArray("recentSearches").toStringList()

            val prog = mutableMapOf<String, WatchProgress>()
            val progArr = root.optJSONArray("progress")
            if (progArr != null) {
                for (i in 0 until progArr.length()) {
                    val o = progArr.getJSONObject(i)
                    val wp = WatchProgress(
                        titleId = o.getString("titleId"),
                        episodeNumber = o.optInt("episode", 0),
                        positionMs = o.optLong("positionMs", 0),
                        durationMs = o.optLong("durationMs", 0),
                        updatedAt = o.optLong("updatedAt", 0)
                    )
                    prog[wp.titleId] = wp
                }
            }
            progress = prog

            val hist = mutableListOf<HistoryEntry>()
            val histArr = root.optJSONArray("history")
            if (histArr != null) {
                for (i in 0 until histArr.length()) {
                    val o = histArr.getJSONObject(i)
                    hist += HistoryEntry(o.getString("titleId"), o.optInt("episode", 0), o.optLong("watchedAt", 0))
                }
            }
            history = hist

            val adminCatalog = root.optJSONArray("adminCatalog")
            if (adminCatalog != null && adminCatalog.length() > 0) {
                catalogTitles = (0 until adminCatalog.length())
                    .mapNotNull { titleFromJson(adminCatalog.getJSONObject(it)) }
                catalogModified = true
            }
            val savedGenres = root.optJSONArray("genres").toStringList()
            if (savedGenres.isNotEmpty()) genres = savedGenres

            val repArr = root.optJSONArray("reports")
            if (repArr != null) {
                reports = (0 until repArr.length()).map { i ->
                    val o = repArr.getJSONObject(i)
                    ContentReport(
                        o.optString("id"), o.optString("titleId"), o.optString("titleName"),
                        o.optString("reason"), o.optLong("createdAt"), o.optBoolean("resolved")
                    )
                }
            }
            val errArr = root.optJSONArray("playbackErrors")
            if (errArr != null) {
                playbackErrors = (0 until errArr.length()).map { i ->
                    val o = errArr.getJSONObject(i)
                    PlaybackErrorEntry(
                        o.optString("titleId"), o.optString("titleName"), o.optInt("episode"),
                        o.optString("message"), o.optInt("errorCode"), o.optLong("at")
                    )
                }
            }

            val s = root.optJSONObject("settings")
            if (s != null) {
                signedIn = s.optBoolean("signedIn", true)
                language = s.optString("language", "Hindi")
                subtitleLanguage = s.optString("subtitleLanguage", "English")
                audioLanguage = s.optString("audioLanguage", "Original")
                playbackQuality = s.optString("playbackQuality", "Auto")
                notificationsOn = s.optBoolean("notificationsOn", true)
                newEpisodeAlerts = s.optBoolean("newEpisodeAlerts", true)
                autoPlayNext = s.optBoolean("autoPlayNext", true)
                personalizedRows = s.optBoolean("personalizedRows", true)
                shareWatchHistory = s.optBoolean("shareWatchHistory", false)
                adminMode = s.optBoolean("adminMode", false)
                adminRole = runCatching {
                    AdminRole.valueOf(s.optString("adminRole", AdminRole.SUPER_ADMIN.name))
                }.getOrDefault(AdminRole.SUPER_ADMIN)
                accountEmail = s.optString("accountEmail").takeIf { it.isNotBlank() }
                val encToken = s.optString("refreshTokenEnc").takeIf { it.isNotBlank() }
                storedRefreshToken = encToken?.let { SecureStore.decrypt(it) }
                val order = s.optJSONArray("homeSectionOrder").toStringList()
                    .mapNotNull { name -> runCatching { HomeSection.valueOf(name) }.getOrNull() }
                if (order.isNotEmpty()) {
                    homeSectionOrder = order + HomeSection.values().filter { it !in order }
                }
                val enabled = s.optJSONArray("homeSectionsEnabled").toStringList()
                    .mapNotNull { name -> runCatching { HomeSection.valueOf(name) }.getOrNull() }
                if (enabled.isNotEmpty()) {
                    // Sections added in newer versions default to enabled.
                    homeSectionsEnabled = enabled.toSet() +
                        HomeSection.values().filter { it !in order }
                }
            }

            // Stage 10 personalization signals
            likes = root.optJSONArray("likes").toStringList()
            notInterested = root.optJSONArray("notInterested").toStringList()
            recResetAt = root.optLong("recResetAt", 0L)
            val sugObj = root.optJSONObject("suggestionStates")
            if (sugObj != null) {
                val map = mutableMapOf<String, String>()
                sugObj.keys().forEach { key -> map[key] = sugObj.optString(key) }
                suggestionStates = map
            }

            // Stage 9 membership
            val m = root.optJSONObject("membership")
            if (m != null) {
                planId = runCatching {
                    PlanId.valueOf(m.optString("planId", PlanId.FREE.name))
                }.getOrDefault(PlanId.FREE)
                planSource = runCatching {
                    PlanSource.valueOf(m.optString("planSource", PlanSource.FREE.name))
                }.getOrDefault(PlanSource.FREE)
                planExpiresAt = m.optLong("planExpiresAt", 0L)
                val prices = m.optJSONObject("planPriceOverrides")
                if (prices != null) {
                    val map = mutableMapOf<String, Int>()
                    prices.keys().forEach { key -> map[key] = prices.optInt(key) }
                    planPriceOverrides = map
                }
                val enabledPlans = m.optJSONObject("planEnabled")
                if (enabledPlans != null) {
                    val map = mutableMapOf<String, Boolean>()
                    enabledPlans.keys().forEach { key -> map[key] = enabledPlans.optBoolean(key, true) }
                    planEnabled = map
                }
                val promoArr = m.optJSONArray("promoCodes")
                if (promoArr != null) {
                    promoCodes = (0 until promoArr.length()).map { i ->
                        val o = promoArr.getJSONObject(i)
                        PromoCode(
                            code = o.optString("code"),
                            percentOff = o.optInt("percentOff"),
                            planId = runCatching {
                                PlanId.valueOf(o.optString("planId", PlanId.PREMIUM.name))
                            }.getOrDefault(PlanId.PREMIUM),
                            expiresAt = o.optLong("expiresAt"),
                            maxRedemptions = o.optInt("maxRedemptions", 1),
                            active = o.optBoolean("active", true)
                        )
                    }
                }
                val redArr = m.optJSONArray("promoRedemptions")
                if (redArr != null) {
                    promoRedemptions = (0 until redArr.length()).map { i ->
                        val o = redArr.getJSONObject(i)
                        PromoRedemption(
                            code = o.optString("code"),
                            planId = runCatching {
                                PlanId.valueOf(o.optString("planId", PlanId.PREMIUM.name))
                            }.getOrDefault(PlanId.PREMIUM),
                            percentOff = o.optInt("percentOff"),
                            redeemedAt = o.optLong("redeemedAt")
                        )
                    }
                }
                val applied = m.optJSONObject("appliedPromo")
                if (applied != null) {
                    appliedPromo = PromoRedemption(
                        code = applied.optString("code"),
                        planId = runCatching {
                            PlanId.valueOf(applied.optString("planId", PlanId.PREMIUM.name))
                        }.getOrDefault(PlanId.PREMIUM),
                        percentOff = applied.optInt("percentOff"),
                        redeemedAt = applied.optLong("redeemedAt")
                    )
                }
                val payArr = m.optJSONArray("payments")
                if (payArr != null) {
                    payments = (0 until payArr.length()).map { i ->
                        val o = payArr.getJSONObject(i)
                        PaymentRecord(
                            id = o.optString("id"),
                            planId = runCatching {
                                PlanId.valueOf(o.optString("planId", PlanId.PREMIUM.name))
                            }.getOrDefault(PlanId.PREMIUM),
                            amountInr = o.optInt("amountInr"),
                            status = o.optString("status"),
                            provider = o.optString("provider"),
                            providerOrderId = o.optString("providerOrderId"),
                            createdAt = o.optLong("createdAt")
                        )
                    }
                }
            }
            // Stages 11-15 state
            val social = root.optJSONObject("social")
            if (social != null) {
                username = social.optString("username", username)
                bio = social.optString("bio", "")
                avatarSeed = social.optInt("avatarSeed", 0)
                profileVisibility = social.optString("profileVisibility", "Public")
                showWatchlistPublic = social.optBoolean("showWatchlistPublic", true)
                showHistoryPublic = social.optBoolean("showHistoryPublic", false)
            }
            val revArr = root.optJSONArray("reviews")
            if (revArr != null) {
                reviews = (0 until revArr.length()).map { i ->
                    val o = revArr.getJSONObject(i)
                    Review(
                        o.optString("id"), o.optString("titleId"), o.optString("author"),
                        o.optInt("stars"), o.optString("text"), o.optLong("createdAt"),
                        o.optBoolean("reported")
                    )
                }
            }
            val colArr = root.optJSONArray("collections")
            if (colArr != null) {
                collections = (0 until colArr.length()).map { i ->
                    val o = colArr.getJSONObject(i)
                    TitleCollection(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        titleIds = o.optJSONArray("titleIds").toStringList(),
                        createdAt = o.optLong("createdAt"),
                        importedFrom = o.optString("importedFrom").takeIf { it.isNotBlank() }
                    )
                }
            }
            val friendArr = root.optJSONArray("friends")
            if (friendArr != null) {
                friends = (0 until friendArr.length()).map { i ->
                    val o = friendArr.getJSONObject(i)
                    FriendEntry(
                        o.optString("username"),
                        runCatching {
                            FriendStatus.valueOf(o.optString("status", "PENDING_OUTGOING"))
                        }.getOrDefault(FriendStatus.PENDING_OUTGOING),
                        o.optLong("addedAt")
                    )
                }
            }
            val partyArr = root.optJSONArray("watchParties")
            if (partyArr != null) {
                watchParties = (0 until partyArr.length()).map { i ->
                    val o = partyArr.getJSONObject(i)
                    WatchParty(
                        o.optString("id"), o.optString("inviteCode"),
                        o.optString("titleId"), o.optString("titleName"),
                        o.optInt("episode"), o.optString("hostUsername"),
                        o.optLong("createdAt"), o.optBoolean("active", true)
                    )
                }
            }
            val msgArr = root.optJSONArray("partyMessages")
            if (msgArr != null) {
                partyMessages = (0 until msgArr.length()).map { i ->
                    val o = msgArr.getJSONObject(i)
                    PartyMessage(
                        o.optString("id"), o.optString("partyId"),
                        o.optString("author"), o.optString("text"), o.optLong("createdAt")
                    )
                }
            }
            val notifArr = root.optJSONArray("notifications")
            if (notifArr != null) {
                notifications = (0 until notifArr.length()).map { i ->
                    val o = notifArr.getJSONObject(i)
                    AppNotification(
                        id = o.optString("id"),
                        kind = runCatching {
                            NotificationKind.valueOf(o.optString("kind", "SYSTEM"))
                        }.getOrDefault(NotificationKind.SYSTEM),
                        title = o.optString("title"),
                        body = o.optString("body"),
                        titleId = o.optString("titleId").takeIf { it.isNotBlank() },
                        createdAt = o.optLong("createdAt"),
                        read = o.optBoolean("read")
                    )
                }
            }
            dismissedNotificationIds =
                root.optJSONArray("dismissedNotifications").toStringList().toSet()

            val profArr = root.optJSONArray("profiles")
            if (profArr != null && profArr.length() > 0) {
                profiles = (0 until profArr.length()).map { i ->
                    val o = profArr.getJSONObject(i)
                    LocalProfile(
                        id = o.optString("id"),
                        name = o.optString("name", "Profile"),
                        avatarSeed = o.optInt("avatarSeed", 0),
                        isChild = o.optBoolean("isChild"),
                        maxAge = o.optInt("maxAge", 99),
                        createdAt = o.optLong("createdAt")
                    )
                }
            }
            activeProfileId = root.optString("activeProfileId", activeProfileId)
            if (profiles.none { it.id == activeProfileId }) {
                activeProfileId = profiles.first().id
            }
            profilePickerOnLaunch = root.optBoolean("profilePickerOnLaunch", false)
            val snapObj = root.optJSONObject("profileSnapshots")
            if (snapObj != null) {
                val map = mutableMapOf<String, JSONObject>()
                snapObj.keys().forEach { key ->
                    snapObj.optJSONObject(key)?.let { map[key] = it }
                }
                profileSnapshots = map
            }
            val parental = root.optJSONObject("parental")
            if (parental != null) {
                parentalPinHash = parental.optString("pinHash").takeIf { it.isNotBlank() }
                parentalPinSalt = parental.optString("pinSalt").takeIf { it.isNotBlank() }
                hasParentalPin = parentalPinHash != null
            }
            val dlArr = root.optJSONArray("downloads")
            if (dlArr != null) {
                downloadEngine.restore((0 until dlArr.length()).map { i ->
                    val o = dlArr.getJSONObject(i)
                    DownloadRecord(
                        id = o.optString("id"),
                        titleId = o.optString("titleId"),
                        episode = o.optInt("episode"),
                        titleName = o.optString("titleName"),
                        url = o.optString("url"),
                        isSample = o.optBoolean("isSample", true),
                        quality = o.optString("quality", "Auto"),
                        status = runCatching {
                            DownloadStatus.valueOf(o.optString("status", "PAUSED"))
                        }.getOrDefault(DownloadStatus.PAUSED),
                        bytesDownloaded = o.optLong("bytesDownloaded"),
                        totalBytes = o.optLong("totalBytes"),
                        fileName = o.optString("fileName"),
                        createdAt = o.optLong("createdAt"),
                        error = o.optString("error").takeIf { it.isNotBlank() }
                    )
                })
            }
            val ux = root.optJSONObject("ux")
            if (ux != null) {
                reducedMotion = ux.optBoolean("reducedMotion", false)
                highContrastText = ux.optBoolean("highContrastText", false)
                dataSaver = ux.optBoolean("dataSaver", false)
                wifiOnlyDownloads = ux.optBoolean("wifiOnlyDownloads", true)
                downloadQuality = ux.optString("downloadQuality", "Auto")
                subtitleSize = ux.optString("subtitleSize", "Medium")
                subtitleBackground = ux.optBoolean("subtitleBackground", true)
                appLanguage = ux.optString("appLanguage", "en")
                region = ux.optString("region", "IN")
            }
            val platform = root.optJSONObject("platform")
            if (platform != null) {
                maintenanceBanner = platform.optString("maintenanceBanner", "")
                maintenanceBannerOn = platform.optBoolean("maintenanceBannerOn", false)
                featuredRotationOn = platform.optBoolean("featuredRotationOn", true)
                val auditArr = platform.optJSONArray("auditLog")
                if (auditArr != null) {
                    auditLog = (0 until auditArr.length()).map { i ->
                        val o = auditArr.getJSONObject(i)
                        AuditEntry(
                            o.optString("id"), o.optString("action"),
                            o.optString("detail"), o.optString("role"), o.optLong("at")
                        )
                    }
                }
                val jobArr = platform.optJSONArray("automationJobs")
                if (jobArr != null) {
                    val saved = (0 until jobArr.length()).map { i ->
                        val o = jobArr.getJSONObject(i)
                        o.optString("id") to Triple(
                            o.optLong("lastRunAt"), o.optString("lastResult", "Never run"),
                            o.optInt("runCount")
                        )
                    }.toMap()
                    automationJobs = automationJobs.map { job ->
                        val s = saved[job.id]
                        if (s == null) job else job.copy(
                            lastRunAt = s.first, lastResult = s.second, runCount = s.third
                        )
                    }
                }
            }
            if (!SupabaseClient.configured) {
                lastSyncStatus = "Local only — backend NOT CONFIGURED"
            }
        } catch (e: Exception) {
            seedFirstRun()
        }
    }

    private fun seedFirstRun() {
        val now = System.currentTimeMillis()
        myList = listOf("the-glass-alchemist", "midnight-harbor", "monsoon-letters")
        favorites = listOf("neon-ronin", "spirit-line")
        progress = mapOf(
            "neon-ronin" to WatchProgress("neon-ronin", 4, 14 * 60_000L, 24 * 60_000L, now - 3_600_000),
            "midnight-harbor" to WatchProgress("midnight-harbor", 2, 31 * 60_000L, 52 * 60_000L, now - 7_200_000),
            "moonfall-city" to WatchProgress("moonfall-city", 0, 46 * 60_000L, 128 * 60_000L, now - 86_400_000)
        )
        history = listOf(
            HistoryEntry("neon-ronin", 4, now - 3_600_000),
            HistoryEntry("midnight-harbor", 2, now - 7_200_000),
            HistoryEntry("moonfall-city", 0, now - 86_400_000),
            HistoryEntry("spirit-line", 1, now - 172_800_000)
        )
        save()
    }

    private fun save() {
        try {
            val root = JSONObject()
            root.put("myList", JSONArray(myList))
            root.put("favorites", JSONArray(favorites))
            root.put("recentSearches", JSONArray(recentSearches))
            root.put("progress", JSONArray().apply {
                progress.values.forEach { wp ->
                    put(JSONObject().apply {
                        put("titleId", wp.titleId)
                        put("episode", wp.episodeNumber)
                        put("positionMs", wp.positionMs)
                        put("durationMs", wp.durationMs)
                        put("updatedAt", wp.updatedAt)
                    })
                }
            })
            root.put("history", JSONArray().apply {
                history.forEach { h ->
                    put(JSONObject().apply {
                        put("titleId", h.titleId)
                        put("episode", h.episodeNumber)
                        put("watchedAt", h.watchedAt)
                    })
                }
            })
            if (catalogModified) {
                root.put("adminCatalog", JSONArray().apply {
                    catalogTitles.forEach { put(titleToJson(it)) }
                })
            }
            root.put("genres", JSONArray(genres))
            root.put("reports", JSONArray().apply {
                reports.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id); put("titleId", r.titleId); put("titleName", r.titleName)
                        put("reason", r.reason); put("createdAt", r.createdAt); put("resolved", r.resolved)
                    })
                }
            })
            root.put("playbackErrors", JSONArray().apply {
                playbackErrors.forEach { e ->
                    put(JSONObject().apply {
                        put("titleId", e.titleId); put("titleName", e.titleName)
                        put("episode", e.episodeNumber); put("message", e.message)
                        put("errorCode", e.errorCode); put("at", e.at)
                    })
                }
            })
            root.put("settings", JSONObject().apply {
                put("signedIn", signedIn)
                put("language", language)
                put("subtitleLanguage", subtitleLanguage)
                put("audioLanguage", audioLanguage)
                put("playbackQuality", playbackQuality)
                put("notificationsOn", notificationsOn)
                put("newEpisodeAlerts", newEpisodeAlerts)
                put("autoPlayNext", autoPlayNext)
                put("personalizedRows", personalizedRows)
                put("shareWatchHistory", shareWatchHistory)
                put("adminMode", adminMode)
                put("adminRole", adminRole.name)
                put("accountEmail", accountEmail ?: "")
                put("refreshTokenEnc", storedRefreshToken?.let { SecureStore.encrypt(it) } ?: "")
                put("homeSectionOrder", JSONArray(homeSectionOrder.map { it.name }))
                put("homeSectionsEnabled", JSONArray(homeSectionsEnabled.map { it.name }))
            })
            // Stage 10 personalization signals
            root.put("likes", JSONArray(likes))
            root.put("notInterested", JSONArray(notInterested))
            root.put("recResetAt", recResetAt)
            root.put("suggestionStates", JSONObject().apply {
                suggestionStates.forEach { (k, v) -> put(k, v) }
            })
            // Stage 9 membership
            root.put("membership", JSONObject().apply {
                put("planId", planId.name)
                put("planSource", planSource.name)
                put("planExpiresAt", planExpiresAt)
                put("planPriceOverrides", JSONObject().apply {
                    planPriceOverrides.forEach { (k, v) -> put(k, v) }
                })
                put("planEnabled", JSONObject().apply {
                    planEnabled.forEach { (k, v) -> put(k, v) }
                })
                put("promoCodes", JSONArray().apply {
                    promoCodes.forEach { p ->
                        put(JSONObject().apply {
                            put("code", p.code); put("percentOff", p.percentOff)
                            put("planId", p.planId.name); put("expiresAt", p.expiresAt)
                            put("maxRedemptions", p.maxRedemptions); put("active", p.active)
                        })
                    }
                })
                put("promoRedemptions", JSONArray().apply {
                    promoRedemptions.forEach { r ->
                        put(JSONObject().apply {
                            put("code", r.code); put("planId", r.planId.name)
                            put("percentOff", r.percentOff); put("redeemedAt", r.redeemedAt)
                        })
                    }
                })
                appliedPromo?.let { r ->
                    put("appliedPromo", JSONObject().apply {
                        put("code", r.code); put("planId", r.planId.name)
                        put("percentOff", r.percentOff); put("redeemedAt", r.redeemedAt)
                    })
                }
                put("payments", JSONArray().apply {
                    payments.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id); put("planId", p.planId.name)
                            put("amountInr", p.amountInr); put("status", p.status)
                            put("provider", p.provider)
                            put("providerOrderId", p.providerOrderId)
                            put("createdAt", p.createdAt)
                        })
                    }
                })
            })
            // Stages 11-15 state
            root.put("social", JSONObject().apply {
                put("username", username); put("bio", bio)
                put("avatarSeed", avatarSeed)
                put("profileVisibility", profileVisibility)
                put("showWatchlistPublic", showWatchlistPublic)
                put("showHistoryPublic", showHistoryPublic)
            })
            root.put("reviews", JSONArray().apply {
                reviews.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id); put("titleId", r.titleId)
                        put("author", r.author); put("stars", r.stars)
                        put("text", r.text); put("createdAt", r.createdAt)
                        put("reported", r.reported)
                    })
                }
            })
            root.put("collections", JSONArray().apply {
                collections.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("name", c.name)
                        put("titleIds", JSONArray(c.titleIds))
                        put("createdAt", c.createdAt)
                        put("importedFrom", c.importedFrom ?: "")
                    })
                }
            })
            root.put("friends", JSONArray().apply {
                friends.forEach { f ->
                    put(JSONObject().apply {
                        put("username", f.username); put("status", f.status.name)
                        put("addedAt", f.addedAt)
                    })
                }
            })
            root.put("watchParties", JSONArray().apply {
                watchParties.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("inviteCode", p.inviteCode)
                        put("titleId", p.titleId); put("titleName", p.titleName)
                        put("episode", p.episode); put("hostUsername", p.hostUsername)
                        put("createdAt", p.createdAt); put("active", p.active)
                    })
                }
            })
            root.put("partyMessages", JSONArray().apply {
                partyMessages.takeLast(500).forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id); put("partyId", m.partyId)
                        put("author", m.author); put("text", m.text)
                        put("createdAt", m.createdAt)
                    })
                }
            })
            root.put("notifications", JSONArray().apply {
                notifications.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id); put("kind", n.kind.name)
                        put("title", n.title); put("body", n.body)
                        put("titleId", n.titleId ?: "")
                        put("createdAt", n.createdAt); put("read", n.read)
                    })
                }
            })
            root.put("dismissedNotifications", JSONArray(dismissedNotificationIds.toList()))
            root.put("profiles", JSONArray().apply {
                profiles.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("name", p.name)
                        put("avatarSeed", p.avatarSeed); put("isChild", p.isChild)
                        put("maxAge", p.maxAge); put("createdAt", p.createdAt)
                    })
                }
            })
            root.put("activeProfileId", activeProfileId)
            root.put("profilePickerOnLaunch", profilePickerOnLaunch)
            // Keep the active profile's snapshot in sync with live library state.
            profileSnapshots[activeProfileId] = snapshotLibrary()
            root.put("profileSnapshots", JSONObject().apply {
                profileSnapshots.forEach { (k, v) -> put(k, v) }
            })
            root.put("parental", JSONObject().apply {
                put("pinHash", parentalPinHash ?: "")
                put("pinSalt", parentalPinSalt ?: "")
            })
            root.put("downloads", JSONArray().apply {
                downloadEngine.records.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id); put("titleId", d.titleId)
                        put("episode", d.episode); put("titleName", d.titleName)
                        put("url", d.url); put("isSample", d.isSample)
                        put("quality", d.quality); put("status", d.status.name)
                        put("bytesDownloaded", d.bytesDownloaded)
                        put("totalBytes", d.totalBytes); put("fileName", d.fileName)
                        put("createdAt", d.createdAt); put("error", d.error ?: "")
                    })
                }
            })
            root.put("ux", JSONObject().apply {
                put("reducedMotion", reducedMotion)
                put("highContrastText", highContrastText)
                put("dataSaver", dataSaver)
                put("wifiOnlyDownloads", wifiOnlyDownloads)
                put("downloadQuality", downloadQuality)
                put("subtitleSize", subtitleSize)
                put("subtitleBackground", subtitleBackground)
                put("appLanguage", appLanguage)
                put("region", region)
            })
            root.put("platform", JSONObject().apply {
                put("maintenanceBanner", maintenanceBanner)
                put("maintenanceBannerOn", maintenanceBannerOn)
                put("featuredRotationOn", featuredRotationOn)
                put("auditLog", JSONArray().apply {
                    auditLog.forEach { a ->
                        put(JSONObject().apply {
                            put("id", a.id); put("action", a.action)
                            put("detail", a.detail); put("role", a.role)
                            put("at", a.at)
                        })
                    }
                })
                put("automationJobs", JSONArray().apply {
                    automationJobs.forEach { j ->
                        put(JSONObject().apply {
                            put("id", j.id); put("lastRunAt", j.lastRunAt)
                            put("lastResult", j.lastResult); put("runCount", j.runCount)
                        })
                    }
                })
            })
            file.writeText(root.toString())
        } catch (e: Exception) {
            // Best-effort persistence; never crash the UI on a save failure.
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { getString(it) }
    }
}

internal fun titleToJson(item: TitleItem): JSONObject = JSONObject().apply {
    put("id", item.id)
    put("type", item.type.name)
    put("title", item.title)
    put("description", item.description)
    put("year", item.year)
    put("genres", JSONArray(item.genres))
    put("rating", item.rating)
    put("runtimeMin", item.runtimeMin ?: JSONObject.NULL)
    put("seasons", item.seasons)
    put("episodes", JSONArray().apply {
        item.episodes.forEach { e ->
            put(JSONObject().apply {
                put("number", e.number); put("title", e.title)
                put("durationMin", e.durationMin)
                put("audioLanguages", JSONArray(e.audioLanguages))
                put("subtitles", JSONArray(e.subtitles))
                put("season", e.season)
                put("introStartSec", e.introStartSec ?: JSONObject.NULL)
                put("introEndSec", e.introEndSec ?: JSONObject.NULL)
            })
        }
    })
    put("language", item.language)
    put("ageRating", item.ageRating)
    put("cast", JSONArray(item.cast))
    put("popularity", item.popularity)
    put("addedDaysAgo", item.addedDaysAgo)
    put("dubbed", item.dubbed)
    put("subbed", item.subbed)
    put("availability", item.availability.name)
    put("videoAssetUrl", item.videoAssetUrl ?: JSONObject.NULL)
    put("published", item.published)
    put("featured", item.featured)
    put("posterUrl", item.posterUrl ?: JSONObject.NULL)
    put("backdropUrl", item.backdropUrl ?: JSONObject.NULL)
    put("metadataSource", item.metadataSource)
    put("externalId", item.externalId ?: JSONObject.NULL)
    put("artSeed", item.artSeed)
    put("regions", JSONArray(item.regions))
    put("trailerUrl", item.trailerUrl ?: JSONObject.NULL)
}

internal fun titleFromJson(o: JSONObject): TitleItem? = runCatching {
    fun strings(name: String): List<String> {
        val arr = o.optJSONArray(name) ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
    val epsArr = o.optJSONArray("episodes")
    val episodes = if (epsArr != null) {
        (0 until epsArr.length()).map { i ->
            val e = epsArr.getJSONObject(i)
            fun eStrings(name: String): List<String> {
                val arr = e.optJSONArray(name) ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
            }
            Episode(
                number = e.optInt("number", i + 1),
                title = e.optString("title"),
                durationMin = e.optInt("durationMin", 24),
                audioLanguages = eStrings("audioLanguages"),
                subtitles = eStrings("subtitles"),
                season = e.optInt("season", 1),
                introStartSec = if (e.isNull("introStartSec")) null else e.optInt("introStartSec"),
                introEndSec = if (e.isNull("introEndSec")) null else e.optInt("introEndSec")
            )
        }
    } else emptyList()
    TitleItem(
        id = o.getString("id"),
        type = ContentType.valueOf(o.optString("type", "MOVIE")),
        title = o.optString("title"),
        description = o.optString("description"),
        year = o.optInt("year"),
        genres = strings("genres"),
        rating = o.optDouble("rating"),
        runtimeMin = if (o.isNull("runtimeMin")) null else o.optInt("runtimeMin").takeIf { it > 0 },
        seasons = o.optInt("seasons"),
        episodes = episodes,
        language = o.optString("language", "English"),
        ageRating = o.optString("ageRating", "13+"),
        cast = strings("cast"),
        popularity = o.optInt("popularity"),
        addedDaysAgo = o.optInt("addedDaysAgo"),
        dubbed = o.optBoolean("dubbed"),
        subbed = o.optBoolean("subbed"),
        availability = runCatching {
            Availability.valueOf(o.optString("availability", "SAMPLE_PREVIEW"))
        }.getOrDefault(Availability.SAMPLE_PREVIEW),
        videoAssetUrl = if (o.isNull("videoAssetUrl")) null else o.optString("videoAssetUrl").takeIf { it.isNotBlank() },
        published = o.optBoolean("published", true),
        featured = o.optBoolean("featured"),
        posterUrl = if (o.isNull("posterUrl")) null else o.optString("posterUrl").takeIf { it.isNotBlank() },
        backdropUrl = if (o.isNull("backdropUrl")) null else o.optString("backdropUrl").takeIf { it.isNotBlank() },
        metadataSource = o.optString("metadataSource", "R2 PRO Original"),
        externalId = if (o.isNull("externalId")) null else o.optString("externalId").takeIf { it.isNotBlank() },
        artSeed = o.optInt("artSeed", 7),
        regions = strings("regions").ifEmpty { listOf("GLOBAL") },
        trailerUrl = if (o.isNull("trailerUrl")) null
            else o.optString("trailerUrl").takeIf { it.isNotBlank() }
    )
}.getOrNull()
