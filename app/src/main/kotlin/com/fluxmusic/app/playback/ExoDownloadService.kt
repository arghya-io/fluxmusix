/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.fluxmusic.app.MainActivity
import com.fluxmusic.app.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ExoDownloadService : DownloadService(
    NOTIFICATION_ID,
    1000L,
    CHANNEL_ID,
    R.string.downloading,
    0
) {
    @Inject
    lateinit var downloadUtil: DownloadUtil

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            REMOVE_ALL_PENDING_DOWNLOADS, ACTION_CANCEL_KEEP_DOWNLOADED -> {
                DownloadSessionController.cancelKeepDownloaded(this, downloadManager)
            }
            ACTION_PAUSE_DOWNLOADS -> {
                DownloadSessionController.pauseDownloads(this, downloadManager)
            }
            ACTION_RESUME_DOWNLOADS -> {
                DownloadSessionController.resumeDownloads(this, downloadManager)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun getDownloadManager() = downloadUtil.downloadManager

    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int
    ): Notification {
        val activeDownload = downloads.firstOrNull { it.state == Download.STATE_DOWNLOADING }
            ?: downloads.firstOrNull { it.state == Download.STATE_QUEUED || it.state == Download.STATE_RESTARTING }
            ?: downloads.firstOrNull()

        val activeSongTitle = activeDownload?.let {
            Util.fromUtf8Bytes(it.request.data).ifBlank { "Song" }
        } ?: "Song"

        val activePercent = activeDownload?.percentDownloaded
            ?.takeIf { it >= 0f && !it.isNaN() }
            ?.toInt()
            ?.coerceIn(0, 100)
            ?: 0

        val isIndeterminate = activeDownload == null || activeDownload.percentDownloaded < 0f || activeDownload.percentDownloaded.isNaN()

        val isPlaylistMode = DownloadSessionController.isPlaylistDownloadActive(downloads)
        val title: String
        val contentText: String
        val subText: String?
        val progressPercent: Int
        val progressIndeterminate: Boolean

        if (isPlaylistMode) {
            val playlistName = DownloadSessionController.activePlaylistName.orEmpty().ifBlank { "Playlist" }
            val completed = DownloadSessionController.getPlaylistCompletedCount(downloadManager)
            val total = DownloadSessionController.activePlaylistTotalCount.coerceAtLeast(completed + downloads.size)
            val overallPercent = if (total > 0) {
                (((completed * 100f) + activePercent) / total).toInt().coerceIn(0, 100)
            } else {
                activePercent
            }
            title = "Downloading $playlistName"
            contentText = "$completed/$total songs downloaded • $activeSongTitle ($activePercent%)"
            subText = "$overallPercent%"
            progressPercent = overallPercent
            progressIndeterminate = false
        } else if (downloads.size <= 1) {
            title = "Downloading $activeSongTitle"
            contentText = if (isIndeterminate) "Starting..." else "$activePercent%"
            subText = null
            progressPercent = activePercent
            progressIndeterminate = isIndeterminate
        } else {
            val queuedCount = (downloads.size - 1).coerceAtLeast(1)
            title = "Downloading $activeSongTitle"
            contentText = "${if (isIndeterminate) "0%" else "$activePercent%"} • $queuedCount song download queued"
            subText = "$queuedCount queued"
            progressPercent = activePercent
            progressIndeterminate = isIndeterminate
        }

        val pausePendingIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ExoDownloadService::class.java).setAction(ACTION_PAUSE_DOWNLOADS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endPendingIntent = PendingIntent.getActivity(
            this,
            102,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SHOW_CANCEL_DOWNLOAD_DIALOG, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            103,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.download)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setProgress(100, progressPercent, progressIndeterminate)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openAppPendingIntent)
            .addAction(R.drawable.pause, "Pause", pausePendingIntent)
            .addAction(R.drawable.close, "End", endPendingIntent)

        if (subText != null) {
            builder.setSubText(subText)
        }

        return builder.build()
    }

    /**
     * This helper will outlive the lifespan of a single instance of [ExoDownloadService]
     */
    class TerminalStateNotificationHelper(
        private val context: Context,
        private val notificationHelper: DownloadNotificationHelper,
        private var nextNotificationId: Int,
    ) : DownloadManager.Listener {
        override fun onDownloadChanged(
            downloadManager: DownloadManager,
            download: Download,
            finalException: Exception?,
        ) {
            if (download.state == Download.STATE_FAILED) {
                val notification = notificationHelper.buildDownloadFailedNotification(
                    context,
                    R.drawable.error,
                    null,
                    Util.fromUtf8Bytes(download.request.data)
                )
                NotificationUtil.setNotification(context, nextNotificationId++, notification)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "download"
        const val NOTIFICATION_ID = 1
        const val JOB_ID = 1
        const val REMOVE_ALL_PENDING_DOWNLOADS = "REMOVE_ALL_PENDING_DOWNLOADS"
        const val ACTION_PAUSE_DOWNLOADS = "com.fluxmusic.app.action.PAUSE_DOWNLOADS"
        const val ACTION_RESUME_DOWNLOADS = "com.fluxmusic.app.action.RESUME_DOWNLOADS"
        const val ACTION_CANCEL_KEEP_DOWNLOADED = "com.fluxmusic.app.action.CANCEL_KEEP_DOWNLOADED"
    }
}
