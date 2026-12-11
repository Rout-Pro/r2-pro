package com.gyan.r2pro.data

import android.content.Context
import android.security.keystore.KeyProperties
import android.security.keystore.KeyGenParameterSpec
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stage 3/4/5 remote integration layer.
 *
 * Everything here is real client code against the real public APIs, but it
 * only activates when credentials are configured in [BackendConfig]:
 *  - Supabase (Auth + PostgREST + Edge Functions): NOT CONFIGURED until a
 *    project URL + anon key are supplied. The anon key is safe to ship;
 *    the service-role key must NEVER be embedded in the app.
 *  - TMDB: NOT CONFIGURED until an API key is supplied. Metadata only —
 *    TMDB never grants streaming rights.
 *  - AniList: public GraphQL, no key required.
 *
 * No new heavy dependencies: HttpURLConnection + org.json + coroutines.
 */

class ApiException(val status: Int, message: String) : Exception(message)

internal object Http {
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            // Bounded read: an unbounded readText() OOMs on a huge/malicious
            // response. Metadata/auth payloads are far below this cap.
            val text = stream?.use { input ->
                val limit = 8 * 1024 * 1024
                val buffer = ByteArray(32 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > limit) {
                        throw ApiException(status, "Response too large")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            } ?: ""
            status to text
        } finally {
            conn.disconnect()
        }
    }

    fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}

private fun apiError(status: Int, body: String): ApiException {
    val message = try {
        val o = JSONObject(body)
        o.optString("msg").ifBlank { o.optString("message") }
            .ifBlank { o.optString("error_description") }
            .ifBlank { o.optString("error") }
            .ifBlank { "Request failed (HTTP $status)" }
    } catch (e: Exception) {
        "Request failed (HTTP $status)"
    }
    return ApiException(status, message)
}

/**
 * Disk + memory cache for metadata responses (Stage 4).
 * Thread-safe (clients call from IO coroutines), memory-capped LRU,
 * SHA-256 file names (the old 32-bit hashCode names collided across
 * different search queries and returned the wrong payload), atomic disk
 * writes, and disk pruning so per-query files cannot grow forever.
 * Callers must invoke get/put off the main thread (clients wrap in IO).
 */
class MetadataCache(context: Context) {
    private val dir = File(context.cacheDir, "metadata_cache").apply { mkdirs() }
    private val memory = object : LinkedHashMap<String, Pair<Long, String>>(
        64, 0.75f, true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Pair<Long, String>>
        ): Boolean = size > 64
    }

    private fun fileFor(key: String): File {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        return File(dir, digest.joinToString("") { "%02x".format(it) } + ".json")
    }

    fun get(key: String, ttlMs: Long = 6 * 60 * 60 * 1000L): String? {
        val now = System.currentTimeMillis()
        synchronized(memory) {
            memory[key]?.let { (at, value) -> if (now - at < ttlMs) return value }
        }
        val file = fileFor(key)
        if (file.exists() && now - file.lastModified() < ttlMs) {
            val text = runCatching { file.readText() }.getOrNull()
            if (text != null) {
                synchronized(memory) { memory[key] = file.lastModified() to text }
                return text
            }
        }
        return null
    }

    fun put(key: String, value: String) {
        synchronized(memory) { memory[key] = System.currentTimeMillis() to value }
        runCatching {
            val target = fileFor(key)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeText(value)
            if (!tmp.renameTo(target)) {
                target.writeText(value)
                tmp.delete()
            }
            // Prune oldest files beyond the cap (one file per search query).
            val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }
            if (files != null && files.size > 100) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - 100).forEach { it.delete() }
            }
        }
    }

    fun evict(key: String) {
        synchronized(memory) { memory.remove(key) }
        runCatching { fileFor(key).delete() }
    }
}

/** Encrypts small secrets (session refresh token) with Android Keystore. */
object SecureStore {
    private const val ALIAS = "r2pro_session_key"

    // Cached: loading the KeyStore on every encrypt/decrypt (which happens
    // on every state save) is needless main-thread-adjacent work.
    @Volatile private var cachedKey: SecretKey? = null

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            cachedKey = it.secretKey
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey().also { cachedKey = it }
    }

    fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val data = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        "$iv:$data"
    }.getOrNull()

    fun decrypt(stored: String): String? = runCatching {
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE, key(),
            GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP))
        )
        String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()
}

// ---------------------------------------------------------------------------
// Supabase (Stage 3) — Auth + PostgREST + Edge Functions
// ---------------------------------------------------------------------------

data class AuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String
)

object SupabaseClient {
    val configured: Boolean get() = BackendConfig.supabaseConfigured
    private val base: String get() = BackendConfig.SUPABASE_URL.trimEnd('/')

    private fun headers(accessToken: String? = null): Map<String, String> = mapOf(
        "apikey" to BackendConfig.SUPABASE_ANON_KEY,
        "Authorization" to "Bearer ${accessToken ?: BackendConfig.SUPABASE_ANON_KEY}"
    )

    private fun requireConfigured() {
        if (!configured) throw ApiException(0, "Supabase NOT CONFIGURED — add project URL + anon key")
    }

    private fun parseSession(
        body: String, fallbackEmail: String, requireToken: Boolean = false
    ): AuthSession {
        val o = try {
            JSONObject(body)
        } catch (e: Exception) {
            throw ApiException(0, "Unexpected response from auth server")
        }
        if (requireToken && o.optString("access_token").isBlank()) {
            throw ApiException(0, "Auth server returned no session token")
        }
        val user = o.optJSONObject("user")
        return AuthSession(
            userId = user?.optString("id") ?: "",
            email = user?.optString("email")?.ifBlank { fallbackEmail } ?: fallbackEmail,
            accessToken = o.optString("access_token"),
            refreshToken = o.optString("refresh_token")
        )
    }

    suspend fun signUp(email: String, password: String): AuthSession {
        requireConfigured()
        val (status, body) = Http.request(
            "POST", "$base/auth/v1/signup", headers(),
            JSONObject().put("email", email).put("password", password).toString()
        )
        if (status !in 200..299) throw apiError(status, body)
        return parseSession(body, email)
    }

    suspend fun signIn(email: String, password: String): AuthSession {
        requireConfigured()
        val (status, body) = Http.request(
            "POST", "$base/auth/v1/token?grant_type=password", headers(),
            JSONObject().put("email", email).put("password", password).toString()
        )
        if (status !in 200..299) throw apiError(status, body)
        return parseSession(body, email, requireToken = true)
    }

    suspend fun refresh(refreshToken: String): AuthSession {
        requireConfigured()
        val (status, body) = Http.request(
            "POST", "$base/auth/v1/token?grant_type=refresh_token", headers(),
            JSONObject().put("refresh_token", refreshToken).toString()
        )
        if (status !in 200..299) throw apiError(status, body)
        return parseSession(body, "", requireToken = true)
    }

    suspend fun signOut(accessToken: String) {
        if (!configured) return
        runCatching { Http.request("POST", "$base/auth/v1/logout", headers(accessToken), "{}") }
    }

    /** PostgREST upsert. RLS on the server enforces per-user ownership. */
    suspend fun upsert(table: String, accessToken: String, row: JSONObject, onConflict: String) {
        requireConfigured()
        val (status, body) = Http.request(
            "POST", "$base/rest/v1/$table?on_conflict=${Http.enc(onConflict)}",
            headers(accessToken) + ("Prefer" to "resolution=merge-duplicates,return=minimal"),
            row.toString()
        )
        if (status !in 200..299) throw apiError(status, body)
    }

    suspend fun delete(table: String, accessToken: String, filterQuery: String) {
        requireConfigured()
        val (status, body) = Http.request(
            "DELETE", "$base/rest/v1/$table?$filterQuery",
            headers(accessToken) + ("Prefer" to "return=minimal")
        )
        if (status !in 200..299) throw apiError(status, body)
    }

    suspend fun select(table: String, accessToken: String, query: String): JSONArray {
        requireConfigured()
        val (status, body) = Http.request("GET", "$base/rest/v1/$table?$query", headers(accessToken))
        if (status !in 200..299) throw apiError(status, body)
        return try {
            JSONArray(body)
        } catch (e: Exception) {
            throw ApiException(status, "Unexpected response from server")
        }
    }

    /**
     * Ask the signed-playback-url Edge Function for a temporary signed URL.
     * The function (backend/supabase/functions) verifies entitlement and
     * license server-side; the app never holds provider credentials.
     */
    suspend fun signedPlaybackUrl(accessToken: String, titleId: String, episode: Int): VideoSource {
        requireConfigured()
        val (status, body) = Http.request(
            "POST", "$base/functions/v1/${BackendConfig.SIGNED_URL_FUNCTION}",
            headers(accessToken),
            JSONObject().put("titleId", titleId).put("episode", episode).toString()
        )
        if (status !in 200..299) throw apiError(status, body)
        val o = try {
            JSONObject(body)
        } catch (e: Exception) {
            throw ApiException(status, "Unexpected response from playback service")
        }
        val url = o.optString("url")
        if (url.isBlank()) throw ApiException(status, "No licensed playback asset for this title")
        if (!url.startsWith("https://")) {
            throw ApiException(status, "Licensed playback URL must be https://")
        }
        return VideoSource(url = url, isSample = false, label = "Licensed stream")
    }
}

// ---------------------------------------------------------------------------
// TMDB (Stage 4) — metadata only, never streaming rights
// ---------------------------------------------------------------------------

object TmdbClient {
    val configured: Boolean get() = BackendConfig.tmdbConfigured
    private const val BASE = "https://api.themoviedb.org/3"
    private const val IMG = "https://image.tmdb.org/t/p"

    private val genreNames = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
        80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
        14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
        9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
        10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action", 10762 to "Kids", 10763 to "News", 10764 to "Reality",
        10765 to "Sci-Fi", 10766 to "Soap", 10767 to "Talk", 10768 to "War"
    )

    private suspend fun get(path: String, cache: MetadataCache?): JSONObject {
        if (!configured) throw ApiException(0, "TMDB NOT CONFIGURED — add a TMDB API key")
        val cacheKey = "tmdb:$path"
        // Cache disk IO must not run on the caller's (main) thread, and a
        // corrupt cache entry must fall through to the network, not crash.
        if (cache != null) {
            val cached = withContext(Dispatchers.IO) { cache.get(cacheKey) }
            if (cached != null) {
                try {
                    return JSONObject(cached)
                } catch (e: Exception) {
                    withContext(Dispatchers.IO) { cache.evict(cacheKey) }
                }
            }
        }
        val sep = if (path.contains("?")) "&" else "?"
        val (status, body) = Http.request(
            "GET", "$BASE$path${sep}api_key=${Http.enc(BackendConfig.TMDB_API_KEY)}"
        )
        if (status !in 200..299) throw apiError(status, body)
        val parsed = try {
            JSONObject(body)
        } catch (e: Exception) {
            throw ApiException(status, "Unexpected response from TMDB")
        }
        if (cache != null) withContext(Dispatchers.IO) { cache.put(cacheKey, body) }
        return parsed
    }

    private fun mapResult(o: JSONObject, forcedType: ContentType?): TitleItem? {
        val mediaType = o.optString("media_type")
        val type = forcedType ?: when (mediaType) {
            "movie" -> ContentType.MOVIE
            "tv" -> ContentType.SERIES
            else -> return null
        }
        val id = o.optInt("id")
        if (id <= 0) return null
        val title = o.optString("title").ifBlank { o.optString("name") }
        if (title.isBlank()) return null
        val date = o.optString("release_date").ifBlank { o.optString("first_air_date") }
        val genreIds = o.optJSONArray("genre_ids")
        val genres = if (genreIds != null) {
            (0 until genreIds.length()).mapNotNull { genreNames[genreIds.optInt(it)] }
        } else {
            o.optJSONArray("genres")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }
            } ?: emptyList()
        }
        val poster = o.optString("poster_path")
        val backdrop = o.optString("backdrop_path")
        return TitleItem(
            id = "tmdb-${type.name.lowercase()}-$id",
            type = type,
            title = title,
            description = o.optString("overview").ifBlank { "No synopsis available from TMDB." },
            year = date.take(4).toIntOrNull() ?: 0,
            genres = genres.ifEmpty { listOf("Drama") },
            rating = ((o.optDouble("vote_average", 0.0).takeIf { it.isFinite() } ?: 0.0)
                .coerceIn(0.0, 10.0) * 10).toInt() / 10.0,
            runtimeMin = o.optInt("runtime").takeIf { it > 0 },
            seasons = o.optInt("number_of_seasons").coerceAtLeast(0),
            episodes = emptyList(),
            language = o.optString("original_language", "en").uppercase(),
            ageRating = if (o.optBoolean("adult")) "18+" else "13+",
            cast = emptyList(),
            popularity = o.optDouble("popularity", 0.0).toInt().coerceIn(0, 100),
            addedDaysAgo = 0,
            availability = Availability.METADATA_ONLY,
            posterUrl = if (poster.isNotBlank()) "$IMG/w500$poster" else null,
            backdropUrl = if (backdrop.isNotBlank()) "$IMG/w780$backdrop" else null,
            metadataSource = "TMDB",
            externalId = id.toString(),
            artSeed = id % 997
        )
    }

    private fun mapResults(root: JSONObject, forcedType: ContentType?): List<TitleItem> {
        val results = root.optJSONArray("results") ?: return emptyList()
        // optJSONObject: one malformed element must not crash the whole page.
        return (0 until results.length()).mapNotNull { i ->
            results.optJSONObject(i)?.let { mapResult(it, forcedType) }
        }
    }

    suspend fun trending(cache: MetadataCache? = null): List<TitleItem> =
        mapResults(get("/trending/all/week", cache), null)

    suspend fun popularMovies(cache: MetadataCache? = null): List<TitleItem> =
        mapResults(get("/movie/popular", cache), ContentType.MOVIE)

    suspend fun popularSeries(cache: MetadataCache? = null): List<TitleItem> =
        mapResults(get("/tv/popular", cache), ContentType.SERIES)

    suspend fun discoverMovies(genreId: Int? = null, cache: MetadataCache? = null): List<TitleItem> {
        val path = if (genreId != null) "/discover/movie?with_genres=$genreId&sort_by=popularity.desc"
        else "/discover/movie?sort_by=popularity.desc"
        return mapResults(get(path, cache), ContentType.MOVIE)
    }

    suspend fun search(query: String, cache: MetadataCache? = null): List<TitleItem> =
        mapResults(get("/search/multi?query=${Http.enc(query)}&include_adult=false", cache), null)

    /** Full details incl. cast and (for TV) season/episode structure. */
    suspend fun details(item: TitleItem, cache: MetadataCache? = null): TitleItem {
        val external = item.externalId ?: return item
        return if (item.type == ContentType.MOVIE) {
            val root = get("/movie/$external?append_to_response=credits", cache)
            val base = mapResult(root, ContentType.MOVIE) ?: item
            val castArr = root.optJSONObject("credits")?.optJSONArray("cast")
            val cast = if (castArr != null) {
                (0 until minOf(castArr.length(), 10)).mapNotNull {
                    castArr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() }
                }
            } else emptyList()
            base.copy(cast = cast, runtimeMin = root.optInt("runtime").takeIf { it > 0 })
        } else {
            val root = get("/tv/$external?append_to_response=credits", cache)
            val base = mapResult(root, ContentType.SERIES) ?: item
            val castArr = root.optJSONObject("credits")?.optJSONArray("cast")
            val cast = if (castArr != null) {
                (0 until minOf(castArr.length(), 10)).mapNotNull {
                    castArr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() }
                }
            } else emptyList()
            val seasonCount = root.optInt("number_of_seasons")
            val episodes = mutableListOf<Episode>()
            for (season in 1..minOf(seasonCount, 5)) {
                val seasonRoot = runCatching { get("/tv/$external/season/$season", cache) }.getOrNull()
                    ?: continue
                val eps = seasonRoot.optJSONArray("episodes") ?: continue
                for (i in 0 until eps.length()) {
                    val e = eps.optJSONObject(i) ?: continue
                    episodes += Episode(
                        number = e.optInt("episode_number", i + 1),
                        title = e.optString("name").ifBlank { "Episode ${i + 1}" },
                        durationMin = e.optInt("runtime").takeIf { it > 0 } ?: 45,
                        audioLanguages = listOf(item.language),
                        subtitles = emptyList(),
                        season = season
                    )
                }
            }
            base.copy(cast = cast, seasons = seasonCount, episodes = episodes)
        }
    }

    suspend fun similar(item: TitleItem, cache: MetadataCache? = null): List<TitleItem> {
        val external = item.externalId ?: return emptyList()
        val kind = if (item.type == ContentType.MOVIE) "movie" else "tv"
        return mapResults(get("/$kind/$external/similar", cache), item.type)
    }
}

// ---------------------------------------------------------------------------
// AniList (Stage 4) — public GraphQL anime metadata, no key required
// ---------------------------------------------------------------------------

object AniListClient {
    private const val QUERY = """
        query (${'$'}page: Int, ${'$'}search: String) {
          Page(page: ${'$'}page, perPage: 24) {
            media(type: ANIME, sort: TRENDING_DESC, search: ${'$'}search) {
              id
              title { romaji english }
              description(asHtml: false)
              coverImage { large }
              bannerImage
              averageScore
              seasonYear
              genres
              episodes
              duration
              isAdult
            }
          }
        }
    """

    private suspend fun fetch(search: String?, cache: MetadataCache?): List<TitleItem> {
        val cacheKey = "anilist:${search ?: "trending"}"
        val cached = if (cache != null) {
            withContext(Dispatchers.IO) { cache.get(cacheKey) }
        } else null
        val body = if (cached != null) cached else {
            val variables = JSONObject().put("page", 1)
            if (!search.isNullOrBlank()) variables.put("search", search)
            val payload = JSONObject().put("query", QUERY).put("variables", variables)
            val (status, text) = Http.request(
                "POST", BackendConfig.ANILIST_ENDPOINT, emptyMap(), payload.toString()
            )
            if (status !in 200..299) throw apiError(status, text)
            if (cache != null) withContext(Dispatchers.IO) { cache.put(cacheKey, text) }
            text
        }
        val media = try {
            JSONObject(body).optJSONObject("data")
                ?.optJSONObject("Page")?.optJSONArray("media")
        } catch (e: Exception) {
            if (cache != null && cached != null) {
                withContext(Dispatchers.IO) { cache.evict(cacheKey) }
            }
            throw ApiException(0, "Unexpected response from AniList")
        } ?: return emptyList()
        return (0 until media.length()).mapNotNull { i ->
            val o = media.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optInt("id")
            if (id <= 0) return@mapNotNull null
            val titleObj = o.optJSONObject("title")
            val title = titleObj?.optString("english")?.takeIf { it.isNotBlank() }
                ?: titleObj?.optString("romaji") ?: return@mapNotNull null
            val epCount = o.optInt("episodes")
            val duration = o.optInt("duration").takeIf { it > 0 } ?: 24
            val genreArr = o.optJSONArray("genres")
            val genres = if (genreArr != null) {
                (0 until genreArr.length()).map { genreArr.optString(it) }.filter { it.isNotBlank() }
            } else emptyList()
            TitleItem(
                id = "anilist-$id",
                type = ContentType.ANIME,
                title = title,
                description = o.optString("description")
                    .replace(Regex("<[^>]*>"), "").trim()
                    .ifBlank { "No synopsis available from AniList." },
                year = o.optInt("seasonYear"),
                genres = (listOf("Animation") + genres).distinct().take(4),
                rating = (o.optInt("averageScore") / 10.0).coerceIn(0.0, 10.0),
                runtimeMin = null,
                seasons = 1,
                episodes = (1..minOf(epCount, 50)).map { n ->
                    Episode(n, "Episode $n", duration, listOf("Japanese"), listOf("English"), season = 1)
                },
                language = "Japanese",
                ageRating = if (o.optBoolean("isAdult")) "18+" else "13+",
                cast = emptyList(),
                popularity = 80,
                addedDaysAgo = 0,
                subbed = true,
                availability = Availability.METADATA_ONLY,
                posterUrl = o.optJSONObject("coverImage")?.optString("large")?.takeIf { it.isNotBlank() },
                backdropUrl = o.optString("bannerImage").takeIf { it.isNotBlank() },
                metadataSource = "AniList",
                externalId = id.toString(),
                artSeed = id % 997
            )
        }
    }

    suspend fun trendingAnime(cache: MetadataCache? = null): List<TitleItem> = fetch(null, cache)
    suspend fun searchAnime(query: String, cache: MetadataCache? = null): List<TitleItem> =
        fetch(query, cache)
}

// ---------------------------------------------------------------------------
// Playback source providers (Stage 5)
// ---------------------------------------------------------------------------

/** Resolves a playable source for a title/episode, or null if unavailable. */
interface PlaybackSourceProvider {
    suspend fun resolve(item: TitleItem, episode: Int, accessToken: String?): VideoSource?
}

/** Local provider: labelled sample for sample titles, direct licensed URL otherwise. */
object LocalPlaybackProvider : PlaybackSourceProvider {
    override suspend fun resolve(item: TitleItem, episode: Int, accessToken: String?): VideoSource? =
        when {
            item.availability == Availability.SAMPLE_PREVIEW -> StreamingConfig.sampleSource
            item.availability == Availability.LICENSED_AVAILABLE &&
                item.videoAssetUrl?.startsWith("https://") == true ->
                VideoSource(item.videoAssetUrl, isSample = false, label = "Licensed stream")
            else -> null
        }
}

/**
 * Signed-URL provider: licensed titles get a temporary signed URL from the
 * Supabase Edge Function (entitlement checked server-side). Falls back to
 * the local provider for sample titles / unconfigured backend.
 */
object SignedUrlPlaybackProvider : PlaybackSourceProvider {
    override suspend fun resolve(item: TitleItem, episode: Int, accessToken: String?): VideoSource? {
        if (item.availability == Availability.LICENSED_AVAILABLE &&
            SupabaseClient.configured && !accessToken.isNullOrBlank()
        ) {
            return SupabaseClient.signedPlaybackUrl(accessToken, item.id, episode)
        }
        return LocalPlaybackProvider.resolve(item, episode, accessToken)
    }
}

object PlaybackProviders {
    fun current(): PlaybackSourceProvider =
        if (SupabaseClient.configured) SignedUrlPlaybackProvider else LocalPlaybackProvider
}
