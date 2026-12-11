package com.gyan.r2pro.data

import kotlin.math.abs

/**
 * Stage 10 — AI personalization & smart discovery, catalog-based and real.
 *
 * Everything here runs over the actual R2 PRO catalog: natural-language
 * query parsing, typo-tolerant matching, score-based recommendations and
 * the "Ask R2" catalog assistant. It never invents titles. A server-side AI
 * provider can plug in later (see [AiDiscoveryConfig]); until credentials
 * exist the local engine below is the active fallback and is labelled as such.
 */

object AiDiscoveryConfig {
    /** Server AI provider (e.g. an Edge Function proxy). NOT CONFIGURED. */
    const val AI_PROVIDER_ENDPOINT = "" // NOT CONFIGURED — Stage 10
    val configured: Boolean get() = AI_PROVIDER_ENDPOINT.isNotBlank()
    val status: String
        get() = if (configured) "Server AI configured"
        else "Local catalog engine (server AI NOT CONFIGURED)"
}

// ---------------------------------------------------------------------------
// Natural-language query parsing
// ---------------------------------------------------------------------------

/** One interpreted filter, shown as a removable chip in Search. */
data class InterpretedFilter(val kind: String, val label: String)

data class ParsedQuery(
    val type: ContentType? = null,
    val genres: Set<String> = emptySet(),
    val language: String? = null,
    val dubbed: Boolean = false,
    val subbed: Boolean = false,
    val year: Int? = null,
    val minYear: Int? = null,
    val minRating: Double = 0.0,
    val maxRuntimeMin: Int? = null,
    val recentOnly: Boolean = false,
    val sortByRating: Boolean = false,
    val freeText: List<String> = emptyList(),
    val filters: List<InterpretedFilter> = emptyList()
) {
    fun without(kind: String): ParsedQuery = when (kind) {
        "type" -> copy(type = null, filters = filters.filterNot { it.kind == kind })
        "genre" -> copy(genres = emptySet(), filters = filters.filterNot { it.kind == kind })
        "language" -> copy(language = null, filters = filters.filterNot { it.kind == kind })
        "dubbed" -> copy(dubbed = false, filters = filters.filterNot { it.kind == kind })
        "subbed" -> copy(subbed = false, filters = filters.filterNot { it.kind == kind })
        "year" -> copy(year = null, minYear = null, filters = filters.filterNot { it.kind == kind })
        "rating" -> copy(minRating = 0.0, sortByRating = false, filters = filters.filterNot { it.kind == kind })
        "runtime" -> copy(maxRuntimeMin = null, filters = filters.filterNot { it.kind == kind })
        "recent" -> copy(recentOnly = false, filters = filters.filterNot { it.kind == kind })
        else -> this
    }
}

object QueryParser {

    // Hoisted: parse() is called from composition on every keystroke, and
    // compiling Regexes / building token sets per call caused jank.
    private val nonTokenChars = Regex("[^a-z0-9\\- ]")
    private val whitespace = Regex("\\s+")
    private val underHoursRegex =
        Regex("(under|less than|below)\\s+(\\d+)\\s*(hours|hour|hrs|hr|h)\\b")
    private val underMinutesRegex =
        Regex("(under|less than|below)\\s+(\\d+)\\s*(minutes|minute|mins|min)\\b")
    private val seriesWords = setOf("series", "show", "shows", "webseries")
    private val movieWords = setOf("movie", "movies", "film", "films")
    private val dubbedWords = setOf("dubbed", "dub")
    private val subbedWords = setOf("subbed", "subtitled", "subtitles", "subs")
    private val recentWords = setOf("new", "latest", "recent", "recently")

    private val moodGenres = mapOf(
        "sad" to listOf("Drama", "Romance"),
        "emotional" to listOf("Drama"),
        "funny" to listOf("Comedy"),
        "hilarious" to listOf("Comedy"),
        "scary" to listOf("Horror"),
        "creepy" to listOf("Horror", "Thriller"),
        "romantic" to listOf("Romance"),
        "love" to listOf("Romance", "Drama"),
        "thrilling" to listOf("Thriller"),
        "exciting" to listOf("Action", "Adventure"),
        "family" to listOf("Animation", "Adventure"),
        "kids" to listOf("Animation", "Adventure"),
        "children" to listOf("Animation", "Adventure"),
        "magical" to listOf("Fantasy"),
        "space" to listOf("Sci-Fi"),
        "futuristic" to listOf("Sci-Fi")
    )

    private val genreSynonyms = mapOf(
        "scifi" to "Sci-Fi", "sci-fi" to "Sci-Fi", "science" to "Sci-Fi",
        "animated" to "Animation", "cartoon" to "Animation"
    )

    private val stopWords = setOf(
        "a", "an", "the", "me", "show", "find", "give", "want", "watch",
        "please", "some", "any", "with", "in", "of", "for", "to", "and",
        "or", "is", "are", "i", "suggest", "recommend", "movie", "movies",
        "film", "films", "title", "titles", "something", "good", "nice"
    )

    fun parse(raw: String, knownGenres: List<String>): ParsedQuery {
        // Cap pasted input so a huge string cannot stall the main thread.
        val text = " " + raw.take(200).lowercase().replace(nonTokenChars, " ") + " "
        val tokens = text.split(whitespace).filter { it.isNotBlank() }
        val consumed = mutableSetOf<String>()
        val filters = mutableListOf<InterpretedFilter>()

        var type: ContentType? = null
        var language: String? = null
        var dubbed = false
        var subbed = false
        var year: Int? = null
        var minYear: Int? = null
        var minRating = 0.0
        var maxRuntime: Int? = null
        var recentOnly = false
        var sortByRating = false
        val genres = mutableSetOf<String>()

        // Type
        when {
            "anime" in tokens -> { type = ContentType.ANIME; consumed += "anime" }
            tokens.any { it in seriesWords } -> {
                type = ContentType.SERIES
                consumed += tokens.filter { it in seriesWords }
            }
            tokens.any { it in movieWords } -> {
                type = ContentType.MOVIE
                consumed += tokens.filter { it in movieWords }
            }
        }
        type?.let { filters += InterpretedFilter("type", it.label) }

        // Genres (exact + synonyms + moods)
        knownGenres.forEach { genre ->
            if (genre.lowercase() in tokens) {
                genres += genre
                consumed += genre.lowercase()
            }
        }
        genreSynonyms.forEach { (word, genre) ->
            if (word in tokens && genre in knownGenres) {
                genres += genre
                consumed += word
                if (word == "science") consumed += "fiction"
            }
        }
        moodGenres.forEach { (word, mapped) ->
            if (word in tokens) {
                genres += mapped.filter { it in knownGenres }
                consumed += word
            }
        }
        if (genres.isNotEmpty()) {
            filters += InterpretedFilter("genre", genres.joinToString(" / "))
        }

        // Language + dub/sub
        Catalog.languages.forEach { lang ->
            if (lang.lowercase() in tokens) {
                language = lang
                consumed += lang.lowercase()
            }
        }
        if (tokens.any { it in dubbedWords }) {
            dubbed = true
            consumed += tokens.filter { it in dubbedWords }
            filters += InterpretedFilter("dubbed", "Dubbed")
        }
        if (tokens.any { it in subbedWords }) {
            subbed = true
            consumed += tokens.filter { it in subbedWords }
            filters += InterpretedFilter("subbed", "Subbed")
        }
        language?.let { filters += InterpretedFilter("language", "$it language") }

        // Year
        tokens.forEach { token ->
            val asYear = token.toIntOrNull()
            if (asYear != null && asYear in 1990..2030) {
                year = asYear
                consumed += token
            }
        }
        year?.let { filters += InterpretedFilter("year", "Year $it") }

        // Rating intent
        if (text.contains(" top rated ") || text.contains(" best ") ||
            text.contains(" highest rated ")
        ) {
            minRating = 8.5
            sortByRating = true
            consumed += setOf("top", "rated", "best", "highest")
            filters += InterpretedFilter("rating", "Top rated (8.5+)")
        }

        // Runtime intent: "under 2 hours", "less than 90 minutes", "short"
        val underHours = underHoursRegex.find(text)
        val underMinutes = underMinutesRegex.find(text)
        when {
            underHours != null -> {
                // toInt() here crashed on "under 999999999 hours".
                maxRuntime = underHours.groupValues[2].toLongOrNull()
                    ?.times(60)?.coerceIn(1, 100_000)?.toInt()
                consumed += underHours.value.split(whitespace)
            }
            underMinutes != null -> {
                maxRuntime = underMinutes.groupValues[2].toLongOrNull()
                    ?.coerceIn(1, 100_000)?.toInt()
                consumed += underMinutes.value.split(whitespace)
            }
            "short" in tokens -> {
                maxRuntime = 105
                consumed += "short"
            }
        }
        maxRuntime?.let { filters += InterpretedFilter("runtime", "Under ${it} min") }

        // Recency intent
        if (tokens.any { it in recentWords }) {
            recentOnly = true
            minYear = 2025
            consumed += tokens.filter { it in recentWords }
            filters += InterpretedFilter("recent", "Recently added")
        }

        val freeText = tokens.filter { it !in consumed && it !in stopWords && it.length > 1 }

        return ParsedQuery(
            type = type, genres = genres, language = language,
            dubbed = dubbed, subbed = subbed, year = year, minYear = minYear,
            minRating = minRating, maxRuntimeMin = maxRuntime,
            recentOnly = recentOnly, sortByRating = sortByRating,
            freeText = freeText, filters = filters
        )
    }
}

// ---------------------------------------------------------------------------
// Typo-tolerant matching
// ---------------------------------------------------------------------------

object FuzzyMatch {

    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > 2) return 3
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /** True when [token] matches [word] exactly, as a prefix, or with typos. */
    fun matches(token: String, word: String): Boolean {
        val t = token.lowercase()
        val w = word.lowercase()
        if (t == w) return true
        // Substring matching needs a minimum length both ways, otherwise a
        // 1-2 letter word ("of", "a") matches almost any token containing it.
        if (t.length >= 3 && w.length >= 3 && (w.contains(t) || t.contains(w))) return true
        val allowed = when {
            t.length >= 7 -> 2
            t.length >= 4 -> 1
            else -> 0
        }
        return allowed > 0 && editDistance(t, w) <= allowed
    }

    private val wordSplit = Regex("[^A-Za-z0-9]+")

    /** Searchable words for a title; computed once per search, not per token. */
    fun wordsOf(item: TitleItem): List<String> =
        (item.title.split(wordSplit) +
            item.genres + item.cast.flatMap { it.split(" ") } +
            listOf(item.type.label, item.language))
            .filter { it.isNotBlank() }

    fun tokenMatchesTitle(token: String, item: TitleItem): Boolean =
        wordsOf(item).any { matches(token, it) }
}

/** Smart search: parsed filters first, typo-tolerant free text second. */
object SmartSearch {

    fun search(titles: List<TitleItem>, parsed: ParsedQuery): List<TitleItem> {
        // Words were re-split for every (title x free-text token) pair.
        val wordsById: Map<String, List<String>> =
            if (parsed.freeText.isEmpty()) emptyMap()
            else titles.associate { it.id to FuzzyMatch.wordsOf(it) }
        val filtered = titles.filter { item ->
            (parsed.type == null || item.type == parsed.type) &&
                (parsed.genres.isEmpty() || item.genres.any { it in parsed.genres }) &&
                (parsed.language == null || item.language == parsed.language ||
                    (parsed.dubbed && item.episodes.any { ep ->
                        ep.audioLanguages.any { it == parsed.language }
                    })) &&
                (!parsed.dubbed || item.dubbed) &&
                (!parsed.subbed || item.subbed) &&
                (parsed.year == null || item.year == parsed.year) &&
                (parsed.minYear == null || item.year >= parsed.minYear) &&
                item.rating >= parsed.minRating &&
                (parsed.maxRuntimeMin == null || runtimeOf(item) <= parsed.maxRuntimeMin) &&
                (!parsed.recentOnly || item.addedDaysAgo <= 30) &&
                parsed.freeText.all { token ->
                    wordsById[item.id]?.any { FuzzyMatch.matches(token, it) } == true
                }
        }
        return if (parsed.sortByRating) {
            filtered.sortedWith(compareByDescending<TitleItem> { it.rating }
                .thenByDescending { it.popularity })
        } else {
            filtered.sortedByDescending { it.popularity }
        }
    }

    private fun runtimeOf(item: TitleItem): Int =
        item.runtimeMin ?: item.episodes.firstOrNull()?.durationMin ?: Int.MAX_VALUE

    // Single-entry pool cache keyed by list identity: suggestions() runs in
    // composition per keystroke and rebuilding the pool each time is waste.
    private var cachedPoolTitles: List<TitleItem>? = null
    private var cachedPool: List<String> = emptyList()

    /** Live suggestions while typing: titles, genres and cast, typo-aware. */
    fun suggestions(titles: List<TitleItem>, query: String, limit: Int = 6): List<String> {
        if (limit <= 0) return emptyList()
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val lastToken = q.split(Regex("\\s+")).last()
        val pool = synchronized(this) {
            if (cachedPoolTitles === titles) cachedPool
            else (titles.map { it.title } +
                titles.flatMap { it.genres } +
                titles.flatMap { it.cast } +
                listOf("top rated", "hindi dubbed", "under 2 hours", "new anime"))
                .distinct()
                .also { cachedPoolTitles = titles; cachedPool = it }
        }
        return pool.filter { candidate ->
            candidate.lowercase().contains(q) ||
                candidate.split(" ").any { FuzzyMatch.matches(lastToken, it) }
        }.sortedBy { it.length }.take(limit)
    }
}

// ---------------------------------------------------------------------------
// Recommendations
// ---------------------------------------------------------------------------

/** Pure inputs for recommendation scoring (no Android/AppState dependency). */
data class RecommendationInput(
    val titles: List<TitleItem>,
    val catalog: List<TitleItem>,
    val favorites: List<String>,
    val likes: List<String>,
    val myList: List<String>,
    val history: List<HistoryEntry>,
    val notInterested: List<String>,
    val personalizedRows: Boolean,
    val language: String,
    val recResetAt: Long,
    val now: Long
)

object RecommendationEngine {

    /**
     * Score-based recommendations from favorites, likes, watch history
     * (recency-weighted), language preference, rating and popularity.
     * Not-interested titles are always excluded. When personalization is
     * off this degrades to plain popularity order.
     */
    fun recommended(input: RecommendationInput, limit: Int = 10): List<TitleItem> {
        if (limit <= 0) return emptyList()
        val excluded = input.notInterested.toSet()
        if (!input.personalizedRows) {
            return input.titles.filter { it.id !in excluded }
                .sortedByDescending { it.popularity }.take(limit)
        }

        val byId = input.catalog.associateBy { it.id }
        val genreAffinity = mutableMapOf<String, Double>()
        val typeAffinity = mutableMapOf<ContentType, Double>()
        fun addSignal(item: TitleItem?, weight: Double) {
            if (item == null) return
            item.genres.forEach { g -> genreAffinity[g] = (genreAffinity[g] ?: 0.0) + weight }
            typeAffinity[item.type] = (typeAffinity[item.type] ?: 0.0) + weight
        }
        input.favorites.forEach { addSignal(byId[it], 3.0) }
        input.likes.forEach { addSignal(byId[it], 2.5) }
        input.myList.forEach { addSignal(byId[it], 1.0) }
        input.history
            .filter { it.watchedAt >= input.recResetAt }
            .forEach { entry ->
                val ageDays = ((input.now - entry.watchedAt) / 86_400_000.0).coerceAtLeast(0.0)
                val decay = 1.0 / (1.0 + ageDays / 7.0)
                addSignal(byId[entry.titleId], 2.0 * decay)
            }
        input.notInterested.forEach { addSignal(byId[it], -4.0) }

        val seen = (input.favorites + input.likes).toSet()
        return input.titles
            .filter { it.id !in excluded && it.id !in seen }
            .map { item ->
                var score = item.popularity * 0.6 + item.rating * 4.0
                score += item.genres.sumOf { genreAffinity[it] ?: 0.0 } * 6.0
                score += (typeAffinity[item.type] ?: 0.0) * 3.0
                if (item.language == input.language) score += 5.0
                if (item.addedDaysAgo <= 7) score += 4.0
                item to score
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    // Single-entry cache for the Home row: recommended(state) is called in
    // composition, and scoring rebuilt the catalog list + affinity maps on
    // every recomposition. All inputs are immutable lists replaced (never
    // mutated) on change, so identity checks are a sound cache key. The
    // 60s bucket bounds history-decay staleness.
    private class RecCache(
        val titles: List<TitleItem>, val catalog: List<TitleItem>,
        val transient: Map<String, TitleItem>,
        val favorites: List<String>, val likes: List<String>,
        val myList: List<String>, val history: List<HistoryEntry>,
        val notInterested: List<String>, val personalized: Boolean,
        val language: String, val recResetAt: Long, val limit: Int,
        val minuteBucket: Long, val result: List<TitleItem>
    )
    private var recCache: RecCache? = null

    fun recommended(state: AppState, limit: Int = 10): List<TitleItem> {
        if (limit <= 0) return emptyList()
        val titles = state.visibleTitles
        val catalog = state.catalogTitles
        val transient = state.transientTitles
        val minuteBucket = System.currentTimeMillis() / 60_000L
        synchronized(this) {
            recCache?.let { c ->
                if (c.titles === titles && c.catalog === catalog &&
                    c.transient === transient &&
                    c.favorites === state.favorites && c.likes === state.likes &&
                    c.myList === state.myList && c.history === state.history &&
                    c.notInterested === state.notInterested &&
                    c.personalized == state.personalizedRows &&
                    c.language == state.language &&
                    c.recResetAt == state.recResetAt && c.limit == limit &&
                    c.minuteBucket == minuteBucket
                ) return c.result
            }
        }
        val result = recommended(
            RecommendationInput(
                titles = titles,
                catalog = catalog + transient.values,
                favorites = state.favorites,
                likes = state.likes,
                myList = state.myList,
                history = state.history,
                notInterested = state.notInterested,
                personalizedRows = state.personalizedRows,
                language = state.language,
                recResetAt = state.recResetAt,
                now = System.currentTimeMillis()
            ),
            limit
        )
        synchronized(this) {
            recCache = RecCache(
                titles, catalog, transient, state.favorites, state.likes,
                state.myList, state.history, state.notInterested,
                state.personalizedRows, state.language, state.recResetAt,
                limit, minuteBucket, result
            )
        }
        return result
    }

    /** Most recent watched title + similar picks (not-interested excluded). */
    fun becauseYouWatched(state: AppState, limit: Int = 10): Pair<TitleItem, List<TitleItem>>? {
        if (limit <= 0 || !state.personalizedRows) return null
        // Most recent by timestamp (imported history may not be sorted).
        val last = state.history
            .filter { it.watchedAt >= state.recResetAt }
            .maxByOrNull { it.watchedAt } ?: return null
        val anchor = state.findTitle(last.titleId) ?: return null
        // Never surface an age-blocked anchor title on a child profile
        // (e.g. cap was lowered after the title was watched).
        if (state.ageBlocked(anchor)) return null
        val picks = state.similarTo(anchor, limit + state.notInterested.size)
            .filter { it.id !in state.notInterested }
            .take(limit)
        return if (picks.isEmpty()) null else anchor to picks
    }
}

// ---------------------------------------------------------------------------
// Ask R2 — catalog assistant (local engine, never invents titles)
// ---------------------------------------------------------------------------

data class AssistantReply(val text: String, val titles: List<TitleItem>)

object AskR2 {

    fun answer(state: AppState, rawQuery: String): AssistantReply {
        val titles = state.visibleTitles
        val q = rawQuery.take(200).lowercase().trim()
        if (q.isBlank()) {
            return AssistantReply(
                "Ask me for a recommendation, e.g. \"sad anime hindi dubbed\" " +
                    "or \"something like Neon Ronin\". I only suggest titles that " +
                    "really exist in the R2 PRO catalog.",
                emptyList()
            )
        }

        // Similar-to intent: "like X", "similar to X"
        val similarMarker = listOf("similar to ", "like ", "more like ")
            .firstOrNull { q.contains(it) }
        if (similarMarker != null) {
            val namePart = q.substringAfter(similarMarker).trim()
            val anchor = titles.firstOrNull { item ->
                namePart.split(Regex("\\s+")).filter { it.length > 2 }
                    .any { token -> FuzzyMatch.tokenMatchesTitle(token, item) }
            }
            if (anchor != null) {
                val picks = state.similarTo(anchor, 8)
                    .filter { it.id !in state.notInterested }
                return AssistantReply(
                    "Because you like ${anchor.title} (${anchor.genres.joinToString(", ")}), " +
                        "try these from the catalog:",
                    picks
                )
            }
            return AssistantReply(
                "I could not find \"$namePart\" in the R2 PRO catalog, so I will not " +
                    "invent a match. Try a title from Home or Explore.",
                emptyList()
            )
        }

        // Recommendation intent without specifics
        if (q in setOf("recommend", "suggest", "what should i watch", "surprise me") ||
            q.startsWith("recommend something") || q.startsWith("suggest something")
        ) {
            val picks = RecommendationEngine.recommended(state, 6)
            return AssistantReply(
                if (state.personalizedRows) {
                    "Picked for you from your favorites, likes and watch history:"
                } else {
                    "Personalization is off, so here is what is trending in the catalog:"
                },
                picks
            )
        }

        // Everything else: natural-language catalog search
        val parsed = QueryParser.parse(rawQuery, state.genres)
        val results = SmartSearch.search(titles, parsed)
            .filter { it.id !in state.notInterested }
            .take(8)
        return if (results.isEmpty()) {
            AssistantReply(
                "Nothing in the current catalog matches \"$rawQuery\". " +
                    "I only suggest real catalog titles — try a genre, a language " +
                    "or \"top rated anime\".",
                emptyList()
            )
        } else {
            val understood = parsed.filters.joinToString(", ") { it.label }
            AssistantReply(
                if (understood.isNotBlank()) {
                    "Understood: $understood. Here is what the catalog has:"
                } else {
                    "Here is what the catalog has for \"$rawQuery\":"
                },
                results
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Metadata quality checks (Stage 10 admin)
// ---------------------------------------------------------------------------

data class MetadataIssue(val titleId: String, val titleName: String, val issue: String) {
    val suggestionId: String get() = "$titleId:${issue.hashCode()}"
}

object MetadataQuality {

    fun issues(titles: List<TitleItem>): List<MetadataIssue> {
        val out = mutableListOf<MetadataIssue>()
        val seenNames = mutableSetOf<String>()
        titles.forEach { item ->
            fun add(issue: String) { out += MetadataIssue(item.id, item.title, issue) }
            if (item.description.isBlank() || item.description.length < 40) {
                add("Description missing or too short")
            }
            if (item.cast.isEmpty()) add("Cast is empty")
            if (item.genres.isEmpty()) add("No genres assigned")
            if (item.rating <= 0.0) add("Rating is missing")
            if (item.year <= 0) add("Release year is missing")
            if (item.isEpisodic && item.episodes.isEmpty()) {
                add("Episodic title has no episodes")
            }
            if (item.availability == Availability.LICENSED_AVAILABLE &&
                item.videoAssetUrl.isNullOrBlank()
            ) {
                add("Marked Licensed Available but no video asset connected")
            }
            if (item.metadataSource != "R2 PRO Original" && item.posterUrl.isNullOrBlank()) {
                add("Metadata title has no poster artwork")
            }
            if (!seenNames.add(item.title.lowercase())) {
                add("Possible duplicate title name")
            }
        }
        return out
    }
}
