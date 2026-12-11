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
    MANAGE_PLANS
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
        Catalog.similarTo(item, limit, publishedTitles)

    var signedIn by mutableStateOf(true)
    var language by mutableStateOf("Hindi")
    var subtitleLanguage by mutableStateOf("English")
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

    fun can(permission: Permission): Boolean = adminMode && adminRole.can(permission)

    init {
        load()
        restoreSession()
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
        save()
        return null
    }

    fun setPlanEnabled(plan: PlanId, enabled: Boolean) {
        if (!can(Permission.MANAGE_PLANS)) return
        planEnabled = planEnabled + (plan.name to enabled)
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
        save()
        return null
    }

    fun deleteTitle(id: String): String? {
        if (!can(Permission.MANAGE_CONTENT)) return "No permission for role ${adminRole.label}"
        catalogTitles = catalogTitles.filterNot { it.id == id }
        myList = myList - id
        favorites = favorites - id
        catalogModified = true
        save()
        return null
    }

    fun setPublished(id: String, published: Boolean) {
        if (!can(Permission.MANAGE_CONTENT)) return
        catalogTitles = catalogTitles.map { if (it.id == id) it.copy(published = published) else it }
        catalogModified = true
        save()
    }

    fun setFeatured(id: String, featured: Boolean) {
        if (!can(Permission.MANAGE_HOME)) return
        catalogTitles = catalogTitles.map { if (it.id == id) it.copy(featured = featured) else it }
        catalogModified = true
        save()
    }

    fun addGenre(name: String): String? {
        if (!can(Permission.MANAGE_GENRES)) return "No permission for role ${adminRole.label}"
        val g = name.trim()
        if (g.isEmpty()) return "Genre name is required"
        if (genres.any { it.equals(g, ignoreCase = true) }) return "Genre already exists"
        genres = genres + g
        save()
        return null
    }

    fun removeGenre(name: String) {
        if (!can(Permission.MANAGE_GENRES)) return
        genres = genres - name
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
        artSeed = o.optInt("artSeed", 7)
    )
}.getOrNull()
