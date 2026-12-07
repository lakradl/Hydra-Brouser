package com.example.download

import android.Manifest
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.BrowserSettingsStore
import com.example.data.DownloadDao
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.vpn.WireGuardVpnManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Reliable HTTP(S) & data: download engine for Hydra Browser.
 *
 * Guarantees:
 * - Saves into Downloads/SecureBrowser via MediaStore (API 29-35) or legacy storage (< API 29).
 * - Retries MediaStore insert with a unique timestamped filename on failure.
 * - Falls back to Android's system DownloadManager if MediaStore fails completely — never fails silently.
 * - Follows HTTP/HTTPS cross-protocol redirects cleanly with profile cookies & headers.
 * - Automatically retries once on transient network timeouts / connection resets.
 * - Detects active built-in WireGuard VPN connectivity issues and surfaces clear, specific errors.
 */
class DownloadEngine(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val vpnManager: WireGuardVpnManager,
    private val settingsStore: BrowserSettingsStore
) {

    interface ProgressCallback {
        fun onProgress(downloadId: Long, fileName: String, downloadedBytes: Long, totalBytes: Long)
    }

    suspend fun execute(
        item: DownloadEntity,
        callback: ProgressCallback? = null
    ) = withContext(Dispatchers.IO) {
        try {
            val settings = settingsStore.settingsFlow.first()
            if (vpnManager.isKillSwitchBlocking(settings.vpnKillSwitch)) {
                downloadDao.markFailed(
                    item.id,
                    "Download blocked by VPN Kill Switch. Connect WireGuard VPN or disable Kill Switch in VPN settings."
                )
                return@withContext
            }

            val trimmedUrl = item.url.trim()
            if (trimmedUrl.startsWith("data:", ignoreCase = true)) {
                handleDataUrlDownload(item, trimmedUrl)
                return@withContext
            }

            if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
                !trimmedUrl.startsWith("https://", ignoreCase = true)
            ) {
                val scheme = Uri.parse(trimmedUrl).scheme ?: "unknown"
                downloadDao.markFailed(
                    item.id,
                    "Unsupported download scheme '$scheme'. Only HTTP(S) and data downloads are supported."
                )
                return@withContext
            }

            downloadDao.updateProgress(item.id, DownloadStatus.DOWNLOADING, 0L, item.totalBytes)

            var lastError: Throwable? = null
            val maxAttempts = 2 // Initial attempt + 1 automatic retry on transient timeout/reset
            for (attempt in 1..maxAttempts) {
                try {
                    performHttpDownload(item, callback)
                    return@withContext
                } catch (ce: CancellationException) {
                    downloadDao.markCancelled(item.id)
                    throw ce
                } catch (e: TransientNetworkException) {
                    lastError = e.cause ?: e
                    Log.w(TAG, "Transient download error (attempt $attempt/$maxAttempts) for ${item.url}: ${e.message}")
                    if (attempt < maxAttempts) {
                        delay(1200L)
                    }
                } catch (e: Throwable) {
                    lastError = e
                    break
                }
            }

            val specificError = buildSpecificErrorMessage(lastError, vpnManager.isVpnConnected())
            Log.e(TAG, "Download #${item.id} failed: $specificError", lastError)
            downloadDao.markFailed(item.id, specificError)
        } catch (ce: CancellationException) {
            downloadDao.markCancelled(item.id)
            throw ce
        } catch (e: Throwable) {
            val specificError = buildSpecificErrorMessage(e, vpnManager.isVpnConnected())
            downloadDao.markFailed(item.id, specificError)
        }
    }

    private suspend fun performHttpDownload(
        item: DownloadEntity,
        callback: ProgressCallback?
    ) {
        val openResult = openConnectionFollowingRedirects(
            initialUrl = item.url,
            userAgent = item.userAgent,
            cookies = item.cookies,
            referer = item.referer
        )

        val connection = openResult.connection
        val finalUrl = openResult.finalUrl
        var pendingMediaStoreUri: Uri? = null

        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw HttpStatusException(responseCode, connection.responseMessage ?: "")
            }

            val serverMime = connection.contentType?.substringBefore(";")?.trim()
                ?.takeIf { it.isNotBlank() } ?: item.mimeType
            val serverDisposition = connection.getHeaderField("Content-Disposition")
            val resolvedFileName = if (item.fileName.isNotBlank() && !item.fileName.startsWith("download_")) {
                DownloadFilenameUtils.sanitize(item.fileName)
            } else {
                DownloadFilenameUtils.resolveFileName(finalUrl, serverDisposition, serverMime)
            }
            val totalBytes = connection.contentLengthLong

            downloadDao.updateProgress(item.id, DownloadStatus.DOWNLOADING, 0L, totalBytes)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val target = openMediaStoreTarget(resolvedFileName, serverMime)
                if (target != null) {
                    pendingMediaStoreUri = target.uri
                    val written = copyStreamWithProgress(
                        input = connection.inputStream,
                        output = target.outputStream,
                        downloadId = item.id,
                        fileName = target.actualFileName,
                        totalBytes = totalBytes,
                        callback = callback
                    )
                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    context.contentResolver.update(target.uri, finalizeValues, null, null)
                    pendingMediaStoreUri = null
                    downloadDao.markCompleted(
                        id = item.id,
                        size = written,
                        fileName = target.actualFileName,
                        contentUri = target.uri.toString(),
                        filePath = "Downloads/SecureBrowser/${target.actualFileName}"
                    )
                } else {
                    // Fallback to system DownloadManager if MediaStore failed even after timestamped retry
                    connection.disconnect()
                    fallbackToSystemDownloadManager(item, finalUrl, resolvedFileName, serverMime)
                    return
                }
            } else {
                val target = openLegacyStorageTarget(resolvedFileName)
                val written = copyStreamWithProgress(
                    input = connection.inputStream,
                    output = target.outputStream,
                    downloadId = item.id,
                    fileName = target.file.name,
                    totalBytes = totalBytes,
                    callback = callback
                )
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(target.file.absolutePath),
                    arrayOf(serverMime),
                    null
                )
                downloadDao.markCompleted(
                    id = item.id,
                    size = written,
                    fileName = target.file.name,
                    contentUri = null,
                    filePath = target.file.absolutePath
                )
            }
        } catch (ce: CancellationException) {
            pendingMediaStoreUri?.let { deletePendingMediaStoreUri(it) }
            throw ce
        } catch (e: SocketTimeoutException) {
            pendingMediaStoreUri?.let { deletePendingMediaStoreUri(it) }
            throw TransientNetworkException("Connection timed out", e)
        } catch (e: ConnectException) {
            pendingMediaStoreUri?.let { deletePendingMediaStoreUri(it) }
            throw TransientNetworkException("Connection refused or reset", e)
        } catch (e: EOFException) {
            pendingMediaStoreUri?.let { deletePendingMediaStoreUri(it) }
            throw TransientNetworkException("Connection closed unexpectedly by server", e)
        } catch (e: Throwable) {
            pendingMediaStoreUri?.let { deletePendingMediaStoreUri(it) }
            throw e
        } finally {
            try {
                connection.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private data class OpenConnectionResult(
        val connection: HttpURLConnection,
        val finalUrl: String
    )

    private fun openConnectionFollowingRedirects(
        initialUrl: String,
        userAgent: String,
        cookies: String,
        referer: String
    ): OpenConnectionResult {
        var currentUrl = initialUrl
        var redirects = 0
        val maxRedirects = 10

        while (redirects <= maxRedirects) {
            val urlObj = try {
                URL(currentUrl)
            } catch (e: MalformedURLException) {
                throw IllegalArgumentException("Invalid download URL: $currentUrl", e)
            }

            val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty(
                    "User-Agent",
                    userAgent.ifBlank { DEFAULT_USER_AGENT }
                )
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                if (cookies.isNotBlank()) {
                    setRequestProperty("Cookie", cookies)
                }
                if (referer.isNotBlank()) {
                    setRequestProperty("Referer", referer)
                }
            }

            try {
                conn.connect()
            } catch (e: SocketTimeoutException) {
                conn.disconnect()
                throw TransientNetworkException("Connection timed out", e)
            } catch (e: ConnectException) {
                conn.disconnect()
                throw TransientNetworkException("Could not connect to server", e)
            }

            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Server returned HTTP $code redirect without Location header")
                }
                currentUrl = URL(urlObj, location).toExternalForm()
                redirects++
            } else {
                return OpenConnectionResult(conn, currentUrl)
            }
        }
        throw IOException("Too many redirects (exceeded $maxRedirects hops)")
    }

    private data class MediaStoreTarget(
        val uri: Uri,
        val outputStream: OutputStream,
        val actualFileName: String
    )

    private fun openMediaStoreTarget(
        fileName: String,
        mimeType: String
    ): MediaStoreTarget? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/SecureBrowser"

        // Attempt 1: requested filename
        val firstAttempt = tryInsertMediaStore(fileName, mimeType, relativePath)
        if (firstAttempt != null) return firstAttempt

        // Attempt 2: retry with unique timestamped filename
        val uniqueName = DownloadFilenameUtils.withTimestamp(fileName)
        Log.w(TAG, "MediaStore insert failed for '$fileName'; retrying with '$uniqueName'")
        return tryInsertMediaStore(uniqueName, mimeType, relativePath)
    }

    private fun tryInsertMediaStore(
        fileName: String,
        mimeType: String,
        relativePath: String
    ): MediaStoreTarget? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return try {
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val stream = resolver.openOutputStream(uri)
            if (stream == null) {
                deletePendingMediaStoreUri(uri)
                null
            } else {
                MediaStoreTarget(uri, stream, fileName)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "MediaStore insert/open failed for '$fileName': ${e.message}")
            null
        }
    }

    private fun deletePendingMediaStoreUri(uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
        } catch (_: Throwable) {
        }
    }

    private data class LegacyStorageTarget(
        val file: File,
        val outputStream: OutputStream
    )

    private fun openLegacyStorageTarget(fileName: String): LegacyStorageTarget {
        val hasLegacyWritePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        val dir = if (hasLegacyWritePermission) {
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "SecureBrowser"
            )
        } else {
            // Safe fallback on API 26-28 if user denied legacy storage permission
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "SecureBrowser")
        }

        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Unable to create download directory: ${dir.absolutePath}")
        }

        var target = File(dir, fileName)
        if (target.exists()) {
            target = File(dir, DownloadFilenameUtils.withTimestamp(fileName))
        }
        return LegacyStorageTarget(target, FileOutputStream(target))
    }

    private suspend fun fallbackToSystemDownloadManager(
        item: DownloadEntity,
        finalUrl: String,
        fileName: String,
        mimeType: String
    ) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: throw IOException("MediaStore failed and Android system DownloadManager is unavailable")

        val uniqueName = DownloadFilenameUtils.withTimestamp(fileName)
        val request = DownloadManager.Request(Uri.parse(finalUrl)).apply {
            setTitle(uniqueName)
            setDescription("Hydra Browser download (system fallback)")
            setMimeType(mimeType.ifBlank { "application/octet-stream" })
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            if (item.userAgent.isNotBlank()) addRequestHeader("User-Agent", item.userAgent)
            if (item.cookies.isNotBlank()) addRequestHeader("Cookie", item.cookies)
            if (item.referer.isNotBlank()) addRequestHeader("Referer", item.referer)
            setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                "SecureBrowser/$uniqueName"
            )
        }

        val systemId = dm.enqueue(request)
        val updated = item.copy(
            fileName = uniqueName,
            systemDownloadId = systemId,
            status = DownloadStatus.DOWNLOADING,
            updatedAt = System.currentTimeMillis()
        )
        downloadDao.update(updated)

        // Poll DownloadManager status cleanly until completion or failure
        val query = DownloadManager.Query().setFilterById(systemId)
        while (true) {
            delay(800L)
            dm.query(query)?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    downloadDao.markFailed(item.id, "System DownloadManager job was removed before completion")
                    return
                }
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                val localUriCol = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

                val status = if (statusCol >= 0) cursor.getInt(statusCol) else -1
                val downloaded = if (downloadedCol >= 0) cursor.getLong(downloadedCol) else 0L
                val total = if (totalCol >= 0) cursor.getLong(totalCol) else -1L

                when (status) {
                    DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> {
                        downloadDao.updateProgress(item.id, DownloadStatus.DOWNLOADING, downloaded, total)
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val uriStr = if (localUriCol >= 0) cursor.getString(localUriCol) else null
                        downloadDao.markCompleted(
                            id = item.id,
                            size = if (downloaded > 0) downloaded else total.coerceAtLeast(0L),
                            fileName = uniqueName,
                            contentUri = uriStr,
                            filePath = "Downloads/SecureBrowser/$uniqueName"
                        )
                        return
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = if (reasonCol >= 0) cursor.getInt(reasonCol) else -1
                        val vpnNote = if (vpnManager.isVpnConnected()) {
                            " Built-in WireGuard VPN is active and may be disrupting connectivity — try turning VPN off."
                        } else ""
                        downloadDao.markFailed(
                            item.id,
                            "System DownloadManager failed (code $reason).$vpnNote"
                        )
                        return
                    }
                }
            } ?: run {
                downloadDao.markFailed(item.id, "Unable to query system DownloadManager status")
                return
            }
        }
    }

    private suspend fun handleDataUrlDownload(item: DownloadEntity, dataUrl: String) {
        val commaIndex = dataUrl.indexOf(',')
        if (commaIndex == -1) {
            downloadDao.markFailed(item.id, "Malformed data: URL (missing payload delimiter)")
            return
        }
        val header = dataUrl.substring(5, commaIndex)
        val payload = dataUrl.substring(commaIndex + 1)
        val mime = header.substringBefore(";").ifBlank { item.mimeType }
        val bytes = if (header.contains(";base64", ignoreCase = true)) {
            Base64.decode(payload, Base64.DEFAULT)
        } else {
            Uri.decode(payload).toByteArray(Charsets.UTF_8)
        }

        val name = DownloadFilenameUtils.resolveFileName(
            url = "https://local/${item.fileName.ifBlank { "file" }}",
            contentDisposition = null,
            mimeType = mime
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val target = openMediaStoreTarget(name, mime)
                ?: throw IOException("Could not create MediaStore entry for data URL download")
            target.outputStream.use { it.write(bytes) }
            val finalizeValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            context.contentResolver.update(target.uri, finalizeValues, null, null)
            downloadDao.markCompleted(
                id = item.id,
                size = bytes.size.toLong(),
                fileName = target.actualFileName,
                contentUri = target.uri.toString(),
                filePath = "Downloads/SecureBrowser/${target.actualFileName}"
            )
        } else {
            val target = openLegacyStorageTarget(name)
            target.outputStream.use { it.write(bytes) }
            downloadDao.markCompleted(
                id = item.id,
                size = bytes.size.toLong(),
                fileName = target.file.name,
                contentUri = null,
                filePath = target.file.absolutePath
            )
        }
    }

    private suspend fun copyStreamWithProgress(
        input: InputStream,
        output: OutputStream,
        downloadId: Long,
        fileName: String,
        totalBytes: Long,
        callback: ProgressCallback?
    ): Long {
        var totalRead = 0L
        var lastEmit = 0L
        val buffer = ByteArray(16 * 1024)
        input.use { ins ->
            output.use { outs ->
                while (true) {
                    val read = ins.read(buffer)
                    if (read == -1) break
                    outs.write(buffer, 0, read)
                    totalRead += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 350L) {
                        lastEmit = now
                        downloadDao.updateProgress(downloadId, DownloadStatus.DOWNLOADING, totalRead, totalBytes)
                        callback?.onProgress(downloadId, fileName, totalRead, totalBytes)
                    }
                }
                outs.flush()
            }
        }
        callback?.onProgress(downloadId, fileName, totalRead, totalRead)
        return totalRead
    }

    class TransientNetworkException(message: String, cause: Throwable? = null) : IOException(message, cause)

    class HttpStatusException(val code: Int, val serverMessage: String) :
        IOException("HTTP $code $serverMessage".trim())

    companion object {
        private const val TAG = "DownloadEngine"
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 HydraBrowser/2.4"

        fun buildSpecificErrorMessage(error: Throwable?, vpnActive: Boolean): String {
            val vpnSuffix = if (vpnActive) {
                " Built-in WireGuard VPN is connected and may be blocking/dropping traffic — disconnect VPN and retry."
            } else {
                ""
            }

            return when (error) {
                is HttpStatusException -> when (error.code) {
                    401 -> "Authentication required (HTTP 401). Sign in to the website and retry."
                    403 -> "Access denied by server (HTTP 403). The link may have expired or require login."
                    404 -> "File not found on server (HTTP 404)."
                    429 -> "Rate limited by server (HTTP 429). Wait a moment and retry."
                    in 500..599 -> "Server error (HTTP ${error.code}). The remote host failed to serve the file."
                    else -> "HTTP error ${error.code} (${error.serverMessage.ifBlank { "request rejected" }})."
                }
                is UnknownHostException ->
                    "Could not resolve server address (${error.message ?: "DNS failure"}). Check internet connection.$vpnSuffix"
                is SocketTimeoutException ->
                    "Connection timed out after retry.${vpnSuffix}"
                is ConnectException ->
                    "Could not connect to server (${error.localizedMessage ?: "connection refused"}).$vpnSuffix"
                is SSLException ->
                    "Secure TLS/SSL handshake failed (${error.localizedMessage ?: "certificate error"}).$vpnSuffix"
                is SecurityException ->
                    "Storage permission denied: ${error.localizedMessage ?: "grant storage permission and retry"}."
                is IllegalArgumentException ->
                    error.localizedMessage ?: "Invalid download request."
                is IOException -> {
                    val detail = error.localizedMessage ?: error.javaClass.simpleName
                    "Network/storage I/O error: $detail.$vpnSuffix"
                }
                null -> "Unknown download error occurred.$vpnSuffix"
                else -> "Error: ${error.localizedMessage ?: error.javaClass.simpleName}.$vpnSuffix"
            }
        }
    }
}
