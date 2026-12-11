package com.gyan.r2pro.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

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

    private val jobs = mutableMapOf<String, Job>()
    private val connections = mutableMapOf<String, HttpURLConnection>()

    val downloadsDir: File
        get() = File(appContext.filesDir, "downloads").apply { mkdirs() }

    fun restore(saved: List<DownloadRecord>) {
        // Anything mid-flight when the app died becomes PAUSED (resumable),
        // never silently "completed".
        records = saved.map {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                it.copy(status = DownloadStatus.PAUSED)
            } else it
        }
    }

    fun recordFor(titleId: String, episode: Int): DownloadRecord? =
        records.firstOrNull { it.titleId == titleId && it.episode == episode }

    fun completedFile(titleId: String, episode: Int): File? {
        val record = recordFor(titleId, episode) ?: return null
        if (record.status != DownloadStatus.COMPLETED) return null
        val file = File(downloadsDir, record.fileName)
        return if (file.exists() && file.length() > 0) file else null
    }

    fun storageBytes(): Long =
        runCatching {
            downloadsDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        }.getOrDefault(0L)

    fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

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
        val existing = recordFor(item.id, episode)
        if (existing != null) {
            return when (existing.status) {
                DownloadStatus.COMPLETED -> "Already downloaded"
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> "Download already in progress"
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
            fileName = "${item.id}_e$episode.mp4"
        )
        records = listOf(record) + records
        onPersist()
        launchDownload(record.id, wifiOnly)
        return null
    }

    fun resume(id: String, wifiOnly: Boolean): String? {
        val record = records.firstOrNull { it.id == id } ?: return "Download not found"
        if (record.status == DownloadStatus.COMPLETED) return "Already downloaded"
        update(id) { it.copy(status = DownloadStatus.QUEUED, error = null) }
        onPersist()
        launchDownload(id, wifiOnly)
        return null
    }

    fun pause(id: String) {
        connections.remove(id)?.disconnect()
        jobs.remove(id)?.cancel()
        update(id) {
            if (it.status == DownloadStatus.COMPLETED) it
            else it.copy(status = DownloadStatus.PAUSED, error = null)
        }
        onPersist()
    }

    fun cancel(id: String) {
        connections.remove(id)?.disconnect()
        jobs.remove(id)?.cancel()
        val record = records.firstOrNull { it.id == id } ?: return
        runCatching { File(downloadsDir, record.fileName).delete() }
        records = records.filterNot { it.id == id }
        onPersist()
    }

    fun delete(id: String) = cancel(id)

    fun deleteAll() {
        connections.values.forEach { it.disconnect() }
        connections.clear()
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        runCatching { downloadsDir.listFiles()?.forEach { it.delete() } }
        records = emptyList()
        onPersist()
    }

    private fun update(id: String, transform: (DownloadRecord) -> DownloadRecord) {
        records = records.map { if (it.id == id) transform(it) else it }
    }

    private fun launchDownload(id: String, wifiOnly: Boolean) {
        if (jobs[id]?.isActive == true) return
        jobs[id] = scope.launch(Dispatchers.IO) {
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
            val file = File(downloadsDir, record.fileName)
            var connection: HttpURLConnection? = null
            try {
                val existingBytes = if (file.exists()) file.length() else 0L
                connection = (URL(record.url).openConnection() as HttpURLConnection).apply {
                    connections[id] = this
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    if (existingBytes > 0) setRequestProperty("Range", "bytes=$existingBytes-")
                }
                val code = connection.responseCode
                val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0
                if (code != HttpURLConnection.HTTP_OK && !append) {
                    throw IllegalStateException("Server returned HTTP $code")
                }
                val total = when {
                    append && connection.contentLengthLong > 0 ->
                        existingBytes + connection.contentLengthLong
                    connection.contentLengthLong > 0 -> connection.contentLengthLong
                    else -> record.totalBytes
                }
                update(id) {
                    it.copy(
                        totalBytes = total,
                        bytesDownloaded = if (append) existingBytes else 0L
                    )
                }
                var downloaded = if (append) existingBytes else 0L
                var lastUiUpdate = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(file, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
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
                val finalSize = file.length()
                if (total > 0 && finalSize < total) {
                    throw IllegalStateException(
                        "Download incomplete ($finalSize of $total bytes) — resume to continue"
                    )
                }
                withContext(Dispatchers.Main) {
                    update(id) {
                        it.copy(
                            status = DownloadStatus.COMPLETED,
                            bytesDownloaded = finalSize,
                            totalBytes = if (total > 0) total else finalSize,
                            error = null
                        )
                    }
                    records.firstOrNull { it.id == id }?.let(onCompleted)
                    onPersist()
                }
            } catch (e: Exception) {
                // Cancellation (pause) also lands here via IO interruption on
                // some devices; only mark FAILED when still marked downloading.
                val current = records.firstOrNull { it.id == id }
                if (current != null && current.status == DownloadStatus.DOWNLOADING) {
                    withContext(Dispatchers.Main) {
                        update(id) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                bytesDownloaded = if (file.exists()) file.length() else it.bytesDownloaded,
                                error = e.message ?: "Download failed"
                            )
                        }
                        onPersist()
                    }
                }
            } finally {
                connection?.disconnect()
                connections.remove(id)
                jobs.remove(id)
            }
        }
    }
}
