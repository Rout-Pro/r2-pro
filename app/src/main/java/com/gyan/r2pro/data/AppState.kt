package com.gyan.r2pro.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Playback progress for one title (and episode, for series/anime). */
data class WatchProgress(
    val titleId: String,
    val episodeNumber: Int,      // 0 for movies
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

data class HistoryEntry(val titleId: String, val episodeNumber: Int, val watchedAt: Long)

/**
 * Local user library + settings store.
 *
 * Stage 1/2 persistence is a JSON file in the app's private storage, so My
 * List, favorites, progress, history, recent searches and settings all
 * survive restarts. Stage 3 swaps this implementation for Supabase sync
 * behind the same interface — no UI changes needed.
 */
interface UserLibraryRepository {
    val myList: List<String>
    val favorites: List<String>
    val progress: Map<String, WatchProgress>
    val history: List<HistoryEntry>
    val recentSearches: List<String>
}

class AppState(context: Context) : UserLibraryRepository {

    private val file = File(context.filesDir, "r2pro_library.json")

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

    // Settings
    var signedIn by mutableStateOf(true)
    var language by mutableStateOf("Hindi")
    var subtitleLanguage by mutableStateOf("English")
    var playbackQuality by mutableStateOf("Auto")
    var notificationsOn by mutableStateOf(true)
    var newEpisodeAlerts by mutableStateOf(true)
    var autoPlayNext by mutableStateOf(true)
    var personalizedRows by mutableStateOf(true)
    var shareWatchHistory by mutableStateOf(false)

    init {
        load()
    }

    // ---- My List / favorites -------------------------------------------------
    fun isInMyList(id: String): Boolean = id in myList
    fun toggleMyList(id: String) {
        myList = if (id in myList) myList - id else myList + id
        save()
    }

    fun isFavorite(id: String): Boolean = id in favorites
    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        save()
    }

    // ---- Progress / history --------------------------------------------------
    fun progressFor(id: String): WatchProgress? = progress[id]

    fun saveProgress(titleId: String, episodeNumber: Int, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val entry = WatchProgress(titleId, episodeNumber, positionMs, durationMs, System.currentTimeMillis())
        progress = progress + (titleId to entry)
        save()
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

    // ---- Search --------------------------------------------------------------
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

    fun saveSettings() = save()

    // ---- Persistence ---------------------------------------------------------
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
            }
        } catch (e: Exception) {
            // Corrupt store: start clean rather than crash.
            seedFirstRun()
        }
    }

    /** First-run seed so Continue Watching / Recently Watched feel alive. */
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
