package com.gyan.r2pro.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Stage 12 offline downloads — a real download engine.
 *
 * Downloads the labelled sample asset today and any licensed asset URL when
 * one is connected, into app-private storage, with HTTP Range resume,
 * pause/cancel/delete and progress. Entitlement (Premium+) and asset
 * availability are checked by the caller before a download is created;
 * only playable (sample or licensed) titles can be downloaded. The engine
 * never fetches unauthorized sources — the URL always comes from
 * [StreamingConfig] / the title's licensed asset reference.
 *
 * Threading: start/pause/cancel are called from the UI thread while the
 * transfer runs on IO. All record mutations go through [update] under
 * [lock] (read-modify-write of the records list was previously racy: a
 * progress update could resurrect a just-paused download), and the
 * job/connection maps are concurrent. Cancellation is tracked per launch
 * token so a cancelled writer that finishes late deletes its partial file
 * instead of leaving an orphan or marking a deleted record completed.
 */

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED }

data class DownloadRecord(
    val id: String,
    val titleId: String,
    val episode: Int,
    val titleName: String,
    val url: String,
    val isSample: Boolean,
    val quality: String,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val fileName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val error: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
        else 0f
}

class DownloadEngine(
    private val appContext: Context,
    private val scope: CoroutineScope,
    /** Persist metadata after status transitions (progress itself is live). */
    private val onPersist: () -> Unit,
    private val onCompleted: (DownloadRecord) -> Unit
) {
    var records by mutableStateOf<List<DownloadRecord>>(emptyList())
        private set

    private val lock = Any()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val connections = ConcurrentHashMap<String, HttpURLConnection>()
    /** Launch tokens cancelled by cancel/delete/deleteAll/stopAll. */
    private val cancelledTokens = ConcurrentHashMap.newKeySet<Any>()
    private val activeTokens = ConcurrentHashMap<String, Any>()

    val downloadsDir: File
        get() = File(appContext.filesDir, "downloads").apply { mkdirs() }

    /** File for a record, guaranteed inside [downloadsDir] (no traversal). */
    private fun safeFile(record: DownloadRecord): File {
        val dir = downloadsDir
        val name = File(record.fileName).name
        val file = File(dir, name.ifBlank { "${record.id}.mp4" })
        return if (file.canonicalFile.parentFile == dir.canonicalFile) file
        else File(dir, "${record.id}.mp4")
    }

    private fun sanitizeFileName(titleId: String, episode: Int): String =
        titleId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80) + "_e$episode.mp4"

    fun restore(saved: List<DownloadRecord>) {
        // Anything mid-flight when the app died becomes PAUSED (resumable),
        // never silently "completed". A COMPLETED record whose file is gone
        // becomes FAILED so it can be downloaded again instead of being
        // stuck on "Already downloaded" forever. Byte counts are re-synced
        // from disk because live progress is not persisted.
        val seen = mutableSetOf<String>()
        val restored = saved.mapNotNull { record ->
            if (record.id.isBlank() || !seen.add(record.id)) return@mapNotNull null
            val clean = record.copy(
                fileName = File(record.fileName).name
                    .ifBlank { sanitizeFileName(record.titleId, record.episode) }
            )
            val file = safeFile(clean)
            val onDisk = if (file.exists()) file.length() else 0L
            when {
                clean.status == DownloadStatus.COMPLETED && onDisk <= 0L ->
                    clean.copy(
                        status = DownloadStatus.FAILED, bytesDownloaded = 0L,
                        error = "Downloaded file is missing — download again"
                    )
                clean.status == DownloadStatus.DOWNLOADING ||
                    clean.status == DownloadStatus.QUEUED ->
                    clean.copy(status = DownloadStatus.PAUSED, bytesDownloaded = onDisk)
                clean.status == DownloadStatus.PAUSED ||
                    clean.status == DownloadStatus.FAILED ->
                    clean.copy(bytesDownloaded = onDisk)
                else -> clean
            }
        }
        synchronized(lock) { records = restored }
    }

    fun recordFor(titleId: String, episode: Int): DownloadRecord? =
        records.firstOrNull { it.titleId == titleId && it.episode == episode }

    fun completedFile(titleId: String, episode: Int): File? {
        val record = recordFor(titleId, episode) ?: return null
        if (record.status != DownloadStatus.COMPLETED) return null
        val file = safeFile(record)
        return if (file.exists() && file.length() > 0) file else null
    }

    // Cached: called from composition, listFiles() is disk IO on main.
    @Volatile private var storageCacheAt = 0L
    @Volatile private var storageCacheBytes = 0L

    fun storageBytes(): Long {
        val now = System.currentTimeMillis()
        if (now - storageCacheAt < 3_000) return storageCacheBytes
        val bytes = runCatching {
            downloadsDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        }.getOrDefault(0L)
        storageCacheAt = now
        storageCacheBytes = bytes
        return bytes
    }

    fun isOnWifi(): Boolean = runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(false)

    /**
     * Creates (or returns the existing) record and starts downloading.
     * Returns an error message, or null when the download started.
     */
    fun start(
        item: TitleItem,
        episode: Int,
        quality: String,
        wifiOnly: Boolean
    ): String? {
        if (jobs["dl_${item.id}_$episode"]?.isActive == true &&
            recordFor(item.id, episode) == null
        ) {
            return "Previous download is still finishing — try again in a moment"
        }
        val existing = recordFor(item.id, episode)
        if (existing != null) {
            return when (existing.status) {
                DownloadStatus.COMPLETED ->
                    if (completedFile(item.id, episode) != null) "Already downloaded"
                    else resume(existing.id, wifiOnly) // file vanished: re-download
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                    "Download already in progress"
                DownloadStatus.PAUSED, DownloadStatus.FAILED -> resume(existing.id, wifiOnly)
            }
        }
        val source = when {
            item.availability == Availability.SAMPLE_PREVIEW -> StreamingConfig.sampleSource
            item.availability == Availability.LICENSED_AVAILABLE &&
                !item.videoAssetUrl.isNullOrBlank() ->
                VideoSource(item.videoAssetUrl, isSample = false, label = "Licensed asset")
            else -> return item.playBlockedReason ?: "No downloadable asset for this title"
        }
        if (!source.url.startsWith("https://")) {
            return "Download blocked: asset URL must be https://"
        }
        val record = DownloadRecord(
            id = "dl_${item.id}_$episode",
            titleId = item.id,
            episode = episode,
            titleName = item.title,
            url = source.url,
            isSample = source.isSample,
            quality = quality,
            fileName = sanitizeFileName(item.id, episode)
        )
        synchronized(lock) { records = listOf(record) + records }
        onPersist()
        launchDownload(record.id, wifiOnly)
        return null
    }

    fun resume(id: String, wifiOnly: Boolean): String? {
        val record = records.firstOrNull { it.id == id } ?: return "Download not found"
        if (record.status == DownloadStatus.COMPLETED &&
            completedFile(record.titleId, record.episode) != null
        ) return "Already downloaded"
        if (!record.url.startsWith("https://")) {
            return "Download blocked: asset URL must be https://"
        }
        // Previously resume() during an active transfer flipped the record to
        // QUEUED while the old job kept running, leaving status stuck wrong.
        if (jobs[id]?.isActive == true) return "Download already in progress"
        update(id) { it.copy(status = DownloadStatus.QUEUED, error = null) }
        onPersist()
        launchDownload(id, wifiOnly)
        return null
    }

    fun pause(id: String) {
        connections.remove(id)?.disconnect()
        // Keep the job registered until it truly finishes (its finally
        // unregisters); otherwise an instant resume starts a second writer
        // on the same file while the old one is still flushing.
        jobs[id]?.cancel()
        update(id) {
            if (it.status == DownloadStatus.COMPLETED) it
            else it.copy(
                status = DownloadStatus.PAUSED, error = null,
                bytesDownloaded = safeFile(it).let { f ->
                    if (f.exists()) f.length() else it.bytesDownloaded
                }
            )
        }
        onPersist()
    }

    fun cancel(id: String) {
        activeTokens[id]?.let { cancelledTokens += it }
        connections.remove(id)?.disconnect()
        jobs[id]?.cancel() // unregistered by the job's finally
        val record = records.firstOrNull { it.id == id } ?: return
        runCatching { safeFile(record).delete() }
        synchronized(lock) { records = records.filterNot { it.id == id } }
        storageCacheAt = 0L
        onPersist()
    }

    fun delete(id: String) = cancel(id)

    fun deleteAll() {
        activeTokens.values.forEach { cancelledTokens += it }
        connections.values.forEach { it.disconnect() }
        connections.clear()
        jobs.values.forEach { it.cancel() } // unregistered by each finally
        runCatching { downloadsDir.listFiles()?.forEach { it.delete() } }
        synchronized(lock) { records = emptyList() }
        storageCacheAt = 0L
        onPersist()
    }

    /** Stops transfers without deleting files/records (backup import). */
    fun stopAll() {
        activeTokens.values.forEach { cancelledTokens += it }
        connections.values.forEach { it.disconnect() }
        connections.clear()
        jobs.values.forEach { it.cancel() } // unregistered by each finally
    }

    fun hasActiveJobs(): Boolean = jobs.values.any { it.isActive }

    private fun update(id: String, transform: (DownloadRecord) -> DownloadRecord) {
        synchronized(lock) {
            records = records.map { if (it.id == id) transform(it) else it }
        }
    }

    private fun launchDownload(id: String, wifiOnly: Boolean) {
        val token = Any()
        synchronized(lock) {
            if (jobs[id]?.isActive == true) return
            activeTokens[id] = token
        }
        val job = scope.launch(Dispatchers.IO) {
            val record = records.firstOrNull { it.id == id } ?: return@launch
            if (wifiOnly && !isOnWifi()) {
                update(id) {
                    it.copy(
                        status = DownloadStatus.PAUSED,
                        error = "Waiting for Wi-Fi (Wi-Fi-only downloads is on)"
                    )
                }
                withContext(Dispatchers.Main) { onPersist() }
                return@launch
            }
            update(id) { it.copy(status = DownloadStatus.DOWNLOADING, error = null) }
            val file = safeFile(record)
            var connection: HttpURLConnection? = null
            var stoppedForWifi = false
            try {
                // Up to two attempts: a 416 (stale/oversized partial file)
                // restarts fresh instead of failing every resume forever.
                var attempt = 0
                var completedTotal = -1L
                while (attempt < 2 && completedTotal < 0) {
                    attempt++
                    val existingBytes = if (file.exists()) file.length() else 0L
                    val conn = (URL(record.url).openConnection() as HttpURLConnection).apply {
                        connections[id] = this
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        if (existingBytes > 0) {
                            setRequestProperty("Range", "bytes=$existingBytes-")
                        }
                    }
                    connection = conn
                    val code = conn.responseCode
                    if (code == 416 && existingBytes > 0 && attempt < 2) {
                        conn.disconnect()
                        runCatching { file.delete() }
                        continue
                    }
                    val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0
                    if (code != HttpURLConnection.HTTP_OK && !append) {
                        throw IllegalStateException("Server returned HTTP $code")
                    }
                    val contentType = conn.contentType?.lowercase().orEmpty()
                    if (contentType.startsWith("text/html")) {
                        throw IllegalStateException(
                            "Server returned a web page instead of a video file"
                        )
                    }
                    val total = when {
                        append && conn.contentLengthLong > 0 ->
                            existingBytes + conn.contentLengthLong
                        conn.contentLengthLong > 0 -> conn.contentLengthLong
                        else -> record.totalBytes
                    }
                    if (total > 0) {
                        val remaining = total - if (append) existingBytes else 0L
                        val usable = runCatching { downloadsDir.usableSpace }
                            .getOrDefault(Long.MAX_VALUE)
                        if (usable in 1 until remaining) {
                            throw IOException(
                                "Not enough storage space for this download"
                            )
                        }
                    }
                    update(id) {
                        it.copy(
                            totalBytes = total,
                            bytesDownloaded = if (append) existingBytes else 0L
                        )
                    }
                    var downloaded = if (append) existingBytes else 0L
                    var lastUiUpdate = 0L
                    var lastWifiCheck = System.currentTimeMillis()
                    conn.inputStream.use { input ->
                        FileOutputStream(file, append).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (token in cancelledTokens) {
                                    throw CancellationException("Download cancelled")
                                }
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (wifiOnly && now - lastWifiCheck > 5_000) {
                                    lastWifiCheck = now
                                    if (!isOnWifi()) {
                                        stoppedForWifi = true
                                        break
                                    }
                                }
                                if (now - lastUiUpdate > 400) {
                                    lastUiUpdate = now
                                    val snapshot = downloaded
                                    withContext(Dispatchers.Main) {
                                        update(id) { it.copy(bytesDownloaded = snapshot) }
                                    }
                                }
                            }
                        }
                    }
                    if (stoppedForWifi) break
                    val finalSize = file.length()
                    if (total > 0 && finalSize < total) {
                        throw IllegalStateException(
                            "Download incomplete ($finalSize of $total bytes) — resume to continue"
                        )
                    }
                    completedTotal = if (total > 0) total else finalSize
                }
                if (stoppedForWifi) {
                    withContext(Dispatchers.Main) {
                        update(id) {
                            if (it.status == DownloadStatus.DOWNLOADING) it.copy(
                                status = DownloadStatus.PAUSED,
                                bytesDownloaded = if (file.exists()) file.length()
                                else it.bytesDownloaded,
                                error = "Waiting for Wi-Fi (Wi-Fi-only downloads is on)"
                            ) else it
                        }
                        onPersist()
                    }
                    return@launch
                }
                if (token in cancelledTokens) return@launch
                val finalSize = file.length()
                withContext(Dispatchers.Main) {
                    if (token !in cancelledTokens) {
                        update(id) {
                            it.copy(
                                status = DownloadStatus.COMPLETED,
                                bytesDownloaded = finalSize,
                                totalBytes = if (completedTotal > 0) completedTotal
                                else finalSize,
                                error = null
                            )
                        }
                        records.firstOrNull { it.id == id }?.let(onCompleted)
                        storageCacheAt = 0L
                        onPersist()
                    }
                }
            } catch (e: CancellationException) {
                // Pause/cancel: status already set by the caller. Rethrow so
                // the coroutine actually ends cancelled.
                throw e
            } catch (e: Exception) {
                if (token in cancelledTokens) return@launch
                withContext(Dispatchers.Main) {
                    // Re-check on Main: pause() may have run while the IO
                    // error was in flight; never overwrite PAUSED with FAILED.
                    val current = records.firstOrNull { it.id == id }
                    if (current != null &&
                        current.status == DownloadStatus.DOWNLOADING
                    ) {
                        update(id) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                bytesDownloaded = if (file.exists()) file.length()
                                else it.bytesDownloaded,
                                error = when {
                                    e.message?.contains("No space", ignoreCase = true) == true ->
                                        "Not enough storage space for this download"
                                    else -> e.message ?: "Download failed"
                                }
                            )
                        }
                        onPersist()
                    }
                }
            } finally {
                connection?.disconnect()
                connection?.let { connections.remove(id, it) }
                val self = currentCoroutineContext()[Job]
                if (self != null) jobs.remove(id, self)
                val superseded = activeTokens[id]?.let { it !== token } == true
                activeTokens.remove(id, token)
                if (token in cancelledTokens && !superseded) {
                    // Writer may have (re)created the file after cancel()
                    // deleted it; remove the orphan. Keep the token until
                    // here so completion above stays suppressed.
                    runCatching { file.delete() }
                    cancelledTokens -= token
                    storageCacheAt = 0L
                }
            }
        }
        synchronized(lock) {
            // A pause/cancel may have raced the launch; only register if the
            // token is still the active one.
            if (activeTokens[id] === token) jobs[id] = job else job.cancel()
        }
    }
}
