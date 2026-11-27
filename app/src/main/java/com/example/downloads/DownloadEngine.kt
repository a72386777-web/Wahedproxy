package com.example.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.SettingsPreferences
import com.example.network.ConnectionState
import com.example.network.ProxyConnectionManager
import com.example.network.ProxyTunnelEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DownloadStatus {
    QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED;

    companion object {
        fun fromRaw(raw: String): DownloadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FAILED
    }
}

class DownloadManagerRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val proxyConnectionManager: ProxyConnectionManager,
    private val settingsPreferences: SettingsPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    val downloadsFlow: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    private fun downloadDir(): File {
        val ext = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val dir = ext ?: File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun enqueueDownload(
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L
    ) {
        scope.launch {
            val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "download_${System.currentTimeMillis()}" }
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                ?: guessMimeType(guessedName)
            val targetFile = uniqueFile(downloadDir(), guessedName)
            val proxyLabel = when (val st = proxyConnectionManager.connectionState.value) {
                is ConnectionState.Connected -> "${st.proxy.name} (${st.proxy.protocol.label})"
                else -> "Direct"
            }
            val now = System.currentTimeMillis()
            val entity = DownloadEntity(
                fileName = targetFile.name,
                url = url,
                mimeType = resolvedMime,
                filePath = targetFile.absolutePath,
                totalBytes = contentLength,
                downloadedBytes = 0L,
                status = DownloadStatus.QUEUED.name,
                supportsRange = false,
                proxyProfileName = proxyLabel,
                createdAt = now,
                updatedAt = now
            )
            val id = downloadDao.insert(entity)
            startDownloadJob(id)
        }
    }

    fun pauseDownload(id: Long) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        scope.launch {
            val item = downloadDao.getById(id) ?: return@launch
            downloadDao.updateProgress(
                id = id,
                status = DownloadStatus.PAUSED.name,
                downloadedBytes = item.downloadedBytes,
                totalBytes = item.totalBytes,
                supportsRange = item.supportsRange,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun resumeDownload(id: Long) {
        startDownloadJob(id)
    }

    fun cancelDownload(id: Long) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        scope.launch {
            val item = downloadDao.getById(id) ?: return@launch
            try { File(item.filePath).delete() } catch (_: Exception) {}
            downloadDao.updateProgress(
                id = id,
                status = DownloadStatus.CANCELLED.name,
                downloadedBytes = 0L,
                totalBytes = item.totalBytes,
                supportsRange = item.supportsRange,
                errorMessage = "Cancelled by user",
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun deleteDownload(id: Long) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        scope.launch {
            val item = downloadDao.getById(id)
            if (item != null) {
                try { File(item.filePath).delete() } catch (_: Exception) {}
                downloadDao.deleteById(id)
            }
        }
    }

    private fun startDownloadJob(id: Long) {
        if (activeJobs[id]?.isActive == true) return
        val job = scope.launch {
            val item = downloadDao.getById(id) ?: return@launch
            val settings = settingsPreferences.settingsFlow.first()
            val activeProxy = proxyConnectionManager.getActiveProxyForClient()

            if (settings.proxyModeEnabled && activeProxy == null) {
                downloadDao.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    downloadedBytes = item.downloadedBytes,
                    totalBytes = item.totalBytes,
                    supportsRange = item.supportsRange,
                    errorMessage = "Proxy Mode is active, but no proxy is connected.",
                    updatedAt = System.currentTimeMillis()
                )
                return@launch
            }

            val proxiedHandle = if (activeProxy != null) {
                ProxyTunnelEngine.createProxiedOkHttpClient(
                    proxy = activeProxy,
                    timeoutMs = settings.connectTimeoutSeconds * 1000,
                    remoteDnsEnabled = settings.remoteDnsEnabled
                )
            } else {
                null
            }
            val client: OkHttpClient = proxiedHandle?.client ?: OkHttpClient.Builder()
                .connectTimeout(settings.connectTimeoutSeconds.toLong(), TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()

            val file = File(item.filePath)
            file.parentFile?.mkdirs()
            val existingSize = if (file.exists() && item.supportsRange) file.length() else 0L

            try {
                downloadDao.updateProgress(
                    id = id,
                    status = DownloadStatus.DOWNLOADING.name,
                    downloadedBytes = existingSize,
                    totalBytes = item.totalBytes,
                    supportsRange = item.supportsRange,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )

                val reqBuilder = Request.Builder()
                    .url(item.url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) ZeXaNProxyBrowser/1.0")
                if (existingSize > 0L) {
                    reqBuilder.header("Range", "bytes=$existingSize-")
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        downloadDao.updateProgress(
                            id = id,
                            status = DownloadStatus.FAILED.name,
                            downloadedBytes = existingSize,
                            totalBytes = item.totalBytes,
                            supportsRange = item.supportsRange,
                            errorMessage = "HTTP ${response.code}: ${response.message}",
                            updatedAt = System.currentTimeMillis()
                        )
                        return@launch
                    }

                    val body = response.body ?: run {
                        downloadDao.updateProgress(
                            id = id,
                            status = DownloadStatus.FAILED.name,
                            downloadedBytes = existingSize,
                            totalBytes = item.totalBytes,
                            supportsRange = item.supportsRange,
                            errorMessage = "Empty download response",
                            updatedAt = System.currentTimeMillis()
                        )
                        return@launch
                    }

                    val isPartial = response.code == 206
                    val acceptRanges = response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true || isPartial
                    val append = isPartial && existingSize > 0L
                    val contentLen = body.contentLength()
                    val totalSize = when {
                        isPartial && contentLen > 0L -> existingSize + contentLen
                        contentLen > 0L -> contentLen
                        else -> item.totalBytes
                    }

                    var written = if (append) existingSize else 0L
                    var lastDbUpdate = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(file, append).use { output ->
                            val buffer = ByteArray(16384)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                written += read
                                val now = System.currentTimeMillis()
                                if (now - lastDbUpdate >= 350L) {
                                    lastDbUpdate = now
                                    downloadDao.updateProgress(
                                        id = id,
                                        status = DownloadStatus.DOWNLOADING.name,
                                        downloadedBytes = written,
                                        totalBytes = totalSize,
                                        supportsRange = acceptRanges,
                                        errorMessage = null,
                                        updatedAt = now
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    downloadDao.updateProgress(
                        id = id,
                        status = DownloadStatus.COMPLETED.name,
                        downloadedBytes = written,
                        totalBytes = if (totalSize > 0) totalSize else written,
                        supportsRange = acceptRanges,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                downloadDao.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    downloadedBytes = if (file.exists()) file.length() else item.downloadedBytes,
                    totalBytes = item.totalBytes,
                    supportsRange = item.supportsRange,
                    errorMessage = e.message ?: "Download failed",
                    updatedAt = System.currentTimeMillis()
                )
            } finally {
                try { proxiedHandle?.close() } catch (_: Exception) {}
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    fun getShareableUri(filePath: String): Uri? {
        val file = File(filePath)
        if (!file.exists()) return null
        return try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun openFileIntent(item: DownloadEntity): Intent? {
        val uri = getShareableUri(item.filePath) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareFileIntent(item: DownloadEntity): Intent? {
        val uri = getShareableUri(item.filePath) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dotIdx = name.lastIndexOf('.')
        val base = if (dotIdx > 0) name.substring(0, dotIdx) else name
        val ext = if (dotIdx > 0) name.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown"
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format("%.2f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}
