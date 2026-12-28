/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.fluxmusic.app.BuildConfig
import com.fluxmusic.app.constants.EnableUpdateNotificationKey
import com.fluxmusic.app.constants.UpdateChannel
import com.fluxmusic.app.constants.UpdateChannelKey

class UpdateCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val dataStore = applicationContext.dataStore

            val isEnabled = dataStore.data.map { it[EnableUpdateNotificationKey] ?: false }.first()
            if (!isEnabled) return Result.success()

            val updateChannel = dataStore.data.map {
                it[UpdateChannelKey]?.let { value ->
                    try { UpdateChannel.valueOf(value) } catch (e: Exception) { UpdateChannel.STABLE }
                } ?: UpdateChannel.STABLE
            }.first()

            if (updateChannel == UpdateChannel.NIGHTLY) return Result.success()

            Updater.getLatestVersionName().onSuccess { latestVersion ->
                val skipped = applicationContext.dataStore.data.first()[com.fluxmusic.app.utils.SkippedUpdateVersionsKey].orEmpty()
                if (com.fluxmusic.app.utils.compareVersions(latestVersion, BuildConfig.VERSION_NAME) > 0 && latestVersion !in skipped) {
                    UpdateNotificationManager.notifyIfNewVersion(applicationContext, latestVersion)
                }
            }

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
