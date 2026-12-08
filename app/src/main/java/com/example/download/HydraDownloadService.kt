package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.HydraApplication
import com.example.MainActivity
import com.example.R
import com.example.data.DownloadDao
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent foreground service (foregroundServiceType="dataSync") that processes the Room
 * download queue so downloads reliably survive the app being backgrounded.
 */
class HydraDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var coordinator: HydraDownloadCoordinator

    override fun onCreate() {
        super.onCreate()
        coordinator = (application as HydraApplication).downloadCoordinator
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel(this)
        val notification = buildForegroundNotification(
            title = "Hydra Browser Downloads",
            content = "Processing download queue…",
            progress = 0,
            max = 0,
            indeterminate = true
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to promote HydraDownloadService to foreground: ${e.message}", e)
            coordinator.emitNotice("Background download notification restricted by OS; download continuing in app.")
        }

        serviceScope.launch {
            try {
                coordinator.drainQueue(
                    onProgress = { _, fileName, downloaded, total ->
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                        val updated = buildForegroundNotification(
                            title = "Downloading $fileName",
                            content = if (total > 0) "$pct% complete" else "Downloading…",
                            progress = pct,
                            max = 100,
                            indeterminate = total <= 0
                        )
                        nm?.notify(NOTIFICATION_ID, updated)
                    }
                )
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildForegroundNotification(
        title: String,
        content: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_DOWNLOADS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setProgress(max, progress, indeterminate)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "HydraDownloadService"
        const val CHANNEL_ID = "hydra_downloads_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_OPEN_DOWNLOADS = "com.securebrowser.hydra.ACTION_OPEN_DOWNLOADS"

        fun ensureNotificationChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active file downloads from Hydra Browser"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}

/**
 * Coordinates the persistent download queue, foreground service launch (without ever silently
 * swallowing startService failures), concurrency control, and user cancellation/retries.
 */
class HydraDownloadCoordinator(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val engine: DownloadEngine,
    private val appScope: CoroutineScope
) {
    private val semaphore = Semaphore(permits = 3)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    fun emitNotice(message: String) {
        _notices.tryEmit(message)
    }

    suspend fun enqueueDownload(
        url: String,
        suggestedFileName: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        userAgent: String,
        cookies: String,
        referer: String
    ): Long {
        val resolvedName = if (!suggestedFileName.isNullOrBlank()) {
            DownloadFilenameUtils.sanitize(suggestedFileName)
        } else {
            DownloadFilenameUtils.resolveFileName(url, contentDisposition, mimeType)
        }

        val entity = DownloadEntity(
            url = url.trim(),
            fileName = resolvedName,
            mimeType = mimeType?.substringBefore(";")?.trim()?.ifBlank { "application/octet-stream" }
                ?: "application/octet-stream",
            totalBytes = contentLength,
            downloadedBytes = 0L,
            status = DownloadStatus.QUEUED,
            userAgent = userAgent,
            cookies = cookies,
            referer = referer
        )
        val id = downloadDao.insert(entity)
        triggerQueueExecution()
        return id
    }

    suspend fun retryDownload(downloadId: Long) {
        val existing = downloadDao.getById(downloadId) ?: return
        downloadDao.update(
            existing.copy(
                status = DownloadStatus.QUEUED,
                downloadedBytes = 0L,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )
        triggerQueueExecution()
    }

    suspend fun cancelDownload(downloadId: Long) {
        activeJobs.remove(downloadId)?.cancel()
        downloadDao.markCancelled(downloadId)
    }

    suspend fun resumePendingOnStartup() {
        val pending = downloadDao.getPendingQueue()
        if (pending.isNotEmpty()) {
            // Reset any previously interrupted DOWNLOADING items back to QUEUED
            pending.filter { it.status == DownloadStatus.DOWNLOADING }.forEach {
                downloadDao.updateProgress(it.id, DownloadStatus.QUEUED, 0L, it.totalBytes)
            }
            triggerQueueExecution()
        }
    }

    /**
     * Starts HydraDownloadService cleanly. If the OS rejects foreground service start, never
     * swallows the failure silently — emits a clear notice AND falls back to app-scoped worker
     * so the download still executes immediately.
     */
    fun triggerQueueExecution() {
        val intent = Intent(context, HydraDownloadService::class.java)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Throwable) {
            Log.e(TAG, "startForegroundService failed: ${e.message}", e)
            emitNotice("Background service start restricted (${e.javaClass.simpleName}); running download in-app.")
            appScope.launch(Dispatchers.IO) {
                drainQueue(onProgress = null)
            }
        }
    }

    suspend fun drainQueue(
        onProgress: ((Long, String, Long, Long) -> Unit)?
    ) {
        val callback = onProgress?.let { cb ->
            object : DownloadEngine.ProgressCallback {
                override fun onProgress(downloadId: Long, fileName: String, downloadedBytes: Long, totalBytes: Long) {
                    cb(downloadId, fileName, downloadedBytes, totalBytes)
                }
            }
        }

        while (true) {
            val pending = downloadDao.getPendingQueue()
                .filter { !activeJobs.containsKey(it.id) }
            if (pending.isEmpty()) {
                // Wait for any currently running downloads before returning
                val running = activeJobs.values.toList()
                if (running.isEmpty()) break
                running.forEach { it.join() }
                // Re-check queue in case new items arrived while waiting
                val more = downloadDao.getPendingQueue().filter { !activeJobs.containsKey(it.id) }
                if (more.isEmpty()) break
                continue
            }

            pending.forEach { item ->
                val job = appScope.launch(Dispatchers.IO) {
                    try {
                        semaphore.withPermit {
                            engine.execute(item, callback)
                        }
                    } finally {
                        activeJobs.remove(item.id)
                    }
                }
                activeJobs[item.id] = job
            }
            activeJobs.values.toList().forEach { it.join() }
        }
    }

    companion object {
        private const val TAG = "HydraDownloadCoord"
    }
}
