/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import com.fluxmusic.app.MainActivity
import com.fluxmusic.app.R
import com.fluxmusic.app.utils.NetworkConnectivityObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

object DownloadSessionController {
    const val PAUSED_NOTIFICATION_ID = 1002
    const val RESUME_PROMPT_NOTIFICATION_ID = 1003
    const val RESUME_CHANNEL_ID = "download_resume_prompt"

    @Volatile
    var activePlaylistName: String? = null
        private set

    @Volatile
    var activePlaylistTotalCount: Int = 0
        private set

    private val activePlaylistSongIds: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())

    private val sessionDownloadedIds: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())

    private val _isPaused = MutableStateFlow(false)
    val isPaused = _isPaused.asStateFlow()

    private val _showCancelDownloadDialog = MutableStateFlow(false)
    val showCancelDownloadDialog = _showCancelDownloadDialog.asStateFlow()

    private val _showResumeDownloadDialog = MutableStateFlow(false)
    val showResumeDownloadDialog = _showResumeDownloadDialog.asStateFlow()

    fun registerPlaylistDownload(playlistName: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        activePlaylistName = playlistName
        activePlaylistSongIds.clear()
        activePlaylistSongIds.addAll(songIds)
        activePlaylistTotalCount = songIds.size
        _isPaused.value = false
    }

    fun isPlaylistDownloadActive(downloads: List<Download>): Boolean {
        val name = activePlaylistName ?: return false
        if (name.isBlank() || activePlaylistSongIds.isEmpty()) return false
        return downloads.any { it.request.id in activePlaylistSongIds }
    }

    fun getPlaylistCompletedCount(downloadManager: DownloadManager): Int {
        val ids = synchronized(activePlaylistSongIds) { activePlaylistSongIds.toSet() }
        if (ids.isEmpty()) return 0
        var completed = 0
        runCatching {
            val cursor = downloadManager.downloadIndex.getDownloads()
            cursor.use {
                while (it.moveToNext()) {
                    val d = it.download
                    if (d.request.id in ids && d.state == Download.STATE_COMPLETED) {
                        completed++
                    }
                }
            }
        }
        return completed.coerceAtMost(activePlaylistTotalCount.coerceAtLeast(ids.size))
    }

    fun onDownloadChanged(
        context: Context,
        downloadManager: DownloadManager,
        download: Download,
    ) {
        if (download.state == Download.STATE_COMPLETED) {
            sessionDownloadedIds.add(download.request.id)
        }

        val hasRemaining = hasUnfinishedDownloads(downloadManager)
        if (!hasRemaining && !_isPaused.value) {
            clearSessionMetadata()
            dismissPausedNotifications(context)
        }
    }

    fun hasUnfinishedDownloads(downloadManager: DownloadManager): Boolean {
        return downloadManager.currentDownloads.any {
            it.state == Download.STATE_QUEUED ||
                it.state == Download.STATE_DOWNLOADING ||
                it.state == Download.STATE_RESTARTING ||
                it.state == Download.STATE_STOPPED
        }
    }

    fun requestCancelDialog() {
        _showCancelDownloadDialog.value = true
    }

    fun dismissCancelDialog() {
        _showCancelDownloadDialog.value = false
    }

    fun requestResumeDialog() {
        _showResumeDownloadDialog.value = true
    }

    fun dismissResumeDialog() {
        _showResumeDownloadDialog.value = false
    }

    fun pauseDownloads(context: Context, downloadManager: DownloadManager) {
        _isPaused.value = true
        _showCancelDownloadDialog.value = false
        downloadManager.pauseDownloads()
        postStickyPausedNotification(context, downloadManager)
    }

    fun resumeDownloads(context: Context, downloadManager: DownloadManager) {
        _isPaused.value = false
        _showResumeDownloadDialog.value = false
        dismissPausedNotifications(context)
        downloadManager.resumeDownloads()
    }

    fun cancelKeepDownloaded(context: Context, downloadManager: DownloadManager) {
        _isPaused.value = false
        _showCancelDownloadDialog.value = false
        _showResumeDownloadDialog.value = false
        val unfinishedIds = downloadManager.currentDownloads
            .filter { it.state != Download.STATE_COMPLETED }
            .map { it.request.id }
        unfinishedIds.forEach { id ->
            downloadManager.removeDownload(id)
        }
        downloadManager.resumeDownloads()
        clearSessionMetadata()
        dismissPausedNotifications(context)
    }

    fun cancelDeleteDownloaded(context: Context, downloadManager: DownloadManager) {
        _isPaused.value = false
        _showCancelDownloadDialog.value = false
        _showResumeDownloadDialog.value = false
        val idsToRemove = mutableSetOf<String>()
        downloadManager.currentDownloads.forEach { idsToRemove.add(it.request.id) }
        synchronized(sessionDownloadedIds) { idsToRemove.addAll(sessionDownloadedIds) }
        synchronized(activePlaylistSongIds) { idsToRemove.addAll(activePlaylistSongIds) }
        idsToRemove.forEach { id ->
            downloadManager.removeDownload(id)
        }
        downloadManager.resumeDownloads()
        clearSessionMetadata()
        dismissPausedNotifications(context)
    }

    fun onNetworkReconnected(context: Context, downloadManager: DownloadManager) {
        if (NetworkConnectivityObserver.isOfflineMode) return
        if (!_isPaused.value) return
        if (!hasUnfinishedDownloads(downloadManager)) {
            _isPaused.value = false
            dismissPausedNotifications(context)
            return
        }
        _showResumeDownloadDialog.value = true
        postResumePromptNotification(context)
    }

    private fun clearSessionMetadata() {
        activePlaylistName = null
        activePlaylistTotalCount = 0
        activePlaylistSongIds.clear()
        sessionDownloadedIds.clear()
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(ExoDownloadService.CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        ExoDownloadService.CHANNEL_ID,
                        "Downloads",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            if (nm.getNotificationChannel(RESUME_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        RESUME_CHANNEL_ID,
                        "Download Resume Prompts",
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
        }
    }

    private fun postStickyPausedNotification(context: Context, downloadManager: DownloadManager) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val remainingCount = downloadManager.currentDownloads.count { it.state != Download.STATE_COMPLETED }
        val title = activePlaylistName?.let { "Paused: $it" } ?: "Downloads paused"
        val subtitle = if (activePlaylistName != null && activePlaylistTotalCount > 0) {
            val done = getPlaylistCompletedCount(downloadManager)
            "$done/$activePlaylistTotalCount songs downloaded • Tap to resume"
        } else {
            "$remainingCount remaining • Tap to resume"
        }

        val openResumeIntent = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SHOW_RESUME_DOWNLOAD_DIALOG, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resumeAction = PendingIntent.getService(
            context,
            202,
            Intent(context, ExoDownloadService::class.java).setAction(ExoDownloadService.ACTION_RESUME_DOWNLOADS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endAction = PendingIntent.getActivity(
            context,
            203,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SHOW_CANCEL_DOWNLOAD_DIALOG, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ExoDownloadService.CHANNEL_ID)
            .setSmallIcon(R.drawable.download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(openResumeIntent)
            .addAction(R.drawable.play, "Resume", resumeAction)
            .addAction(R.drawable.close, "End", endAction)
            .build()

        nm.notify(PAUSED_NOTIFICATION_ID, notification)
    }

    private fun postResumePromptNotification(context: Context) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openResumeIntent = PendingIntent.getActivity(
            context,
            301,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SHOW_RESUME_DOWNLOAD_DIALOG, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val yesAction = PendingIntent.getService(
            context,
            302,
            Intent(context, ExoDownloadService::class.java).setAction(ExoDownloadService.ACTION_RESUME_DOWNLOADS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelKeepAction = PendingIntent.getService(
            context,
            303,
            Intent(context, ExoDownloadService::class.java).setAction(ExoDownloadService.ACTION_CANCEL_KEEP_DOWNLOADED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, RESUME_CHANNEL_ID)
            .setSmallIcon(R.drawable.download)
            .setContentTitle("Resume Download?")
            .setContentText("Internet is back. Resume your paused downloads?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openResumeIntent)
            .addAction(R.drawable.play, "Yes", yesAction)
            .addAction(R.drawable.close, "Cancel & Keep", cancelKeepAction)
            .build()

        nm.notify(RESUME_PROMPT_NOTIFICATION_ID, notification)
    }

    fun dismissPausedNotifications(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(PAUSED_NOTIFICATION_ID)
        nm.cancel(RESUME_PROMPT_NOTIFICATION_ID)
    }
}
