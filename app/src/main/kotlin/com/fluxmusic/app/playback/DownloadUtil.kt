/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.playback

import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import javax.inject.Inject
import javax.inject.Singleton
import androidx.media3.common.C
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.fluxmusic.app.innertube.YouTube
import com.fluxmusic.app.constants.AudioQuality
import com.fluxmusic.app.constants.AudioQualityKey
import com.fluxmusic.app.constants.PlayerStreamClient
import com.fluxmusic.app.constants.PlayerStreamClientKey
import com.fluxmusic.app.db.MusicDatabase
import com.fluxmusic.app.db.entities.FormatEntity
import com.fluxmusic.app.db.entities.SongEntity
import com.fluxmusic.app.di.DownloadCache
import com.fluxmusic.app.di.PlayerCache
import com.fluxmusic.app.utils.NetworkConnectivityObserver
import com.fluxmusic.app.utils.YTPlayerUtils
import com.fluxmusic.app.utils.StreamClientUtils
import com.fluxmusic.app.utils.enumPreference
import com.fluxmusic.app.constants.NetworkMeteredKey
import com.fluxmusic.app.utils.dataStore
import com.fluxmusic.app.utils.get
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: Cache,
    @PlayerCache val playerCache: Cache,
) {
    private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
    private val audioQuality by enumPreference(context, AudioQualityKey, AudioQuality.AUTO)
    private val preferredStreamClient by enumPreference(context, PlayerStreamClientKey, PlayerStreamClient.ANDROID_VR)
    private val songUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private val metadataScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Parallelism, Chunk Prefetch & Staggered URL Resolution Fields
    private val downloadExecutor = Executors.newFixedThreadPool(DEFAULT_MAX_PARALLEL_DOWNLOADS)
    private val chunkExecutor = Executors.newFixedThreadPool(12)
    private val resolveSemaphore = Semaphore(2)
    private val lastResolveAtMs = AtomicLong(0L)
    private val failedRetryCounts = ConcurrentHashMap<String, Int>()
    private val retryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var currentMaxParallelDownloads = DEFAULT_MAX_PARALLEL_DOWNLOADS
    @Volatile private var cooldownUntilMs = 0L
    private val consecutiveThrottleSignals = AtomicInteger(0)

    private val avoidStreamCodecs: Set<String> by lazy {
        if (deviceSupportsMimeType("audio/opus")) emptySet() else setOf("opus")
    }

    private val mediaOkHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        OkHttpClient
            .Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .proxy(YouTube.streamProxy)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                if (NetworkConnectivityObserver.isOfflineMode) {
                    throw IOException("Offline mode is enabled")
                }
                val request = chain.request()
                val host = request.url.host
                val isYouTubeMediaHost =
                    host.endsWith("googlevideo.com") ||
                            host.endsWith("googleusercontent.com") ||
                            host.endsWith("youtube.com") ||
                            host.endsWith("youtube-nocookie.com") ||
                            host.endsWith("ytimg.com")

                if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)

                // Dynamically match User-Agent & Origin/Referer to the stream URL's `?c=` client parameter
                val clientParam = request.url.queryParameter("c")?.trim().orEmpty()
                val userAgent = StreamClientUtils.resolveUserAgent(clientParam)
                val originReferer = StreamClientUtils.resolveOriginReferer(clientParam)

                val builder = request.newBuilder().header("User-Agent", userAgent)
                originReferer.origin?.let { builder.header("Origin", it) }
                originReferer.referer?.let { builder.header("Referer", it) }

                chain.proceed(builder.build())
            }.build()
    }

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            CacheDataSource
                .Factory()
                .setCache(downloadCache)
                .setUpstreamDataSourceFactory(
                    CacheDataSource
                        .Factory()
                        .setCache(playerCache)
                        .setUpstreamDataSourceFactory(
                            ChunkedRangeDataSource.Factory(mediaOkHttpClient, chunkExecutor),
                        )
                        .setCacheWriteDataSinkFactory(null)
                        .setFlags(FLAG_IGNORE_CACHE_ON_ERROR),
                )
                .setFlags(FLAG_IGNORE_CACHE_ON_ERROR),
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")

            if (dataSpec.length >= 0 && downloadCache.isCached(mediaId, dataSpec.position, dataSpec.length)) {
                return@Factory dataSpec
            }

            val cachedUrl = songUrlCache[mediaId]
            if (cachedUrl != null && cachedUrl.second > System.currentTimeMillis()) {
                return@Factory dataSpec.withUri(cachedUrl.first.toUri())
            }

            val playbackData = runBlocking(Dispatchers.IO) {
                resolveSemaphore.acquire()
                try {
                    val now = System.currentTimeMillis()
                    val cooldownWait = cooldownUntilMs - now
                    val staggerWait = (lastResolveAtMs.get() + RESOLVE_STAGGER_MS) - now
                    val waitMs = maxOf(cooldownWait, staggerWait)
                    if (waitMs > 0L) delay(waitMs)
                    lastResolveAtMs.set(System.currentTimeMillis())

                    val networkMeteredPref = context.dataStore.get(NetworkMeteredKey, true)
                    YTPlayerUtils.playerResponseForPlayback(
                        mediaId,
                        audioQuality = audioQuality,
                        preferredStreamClient = preferredStreamClient,
                        connectivityManager = connectivityManager,
                        networkMetered = networkMeteredPref,
                        avoidCodecs = avoidStreamCodecs,
                    )
                } finally {
                    resolveSemaphore.release()
                }
            }.getOrThrow()

            val format = playbackData.format
            val vd = playbackData.videoDetails
            val resolvedTitle = vd?.title?.takeIf { it.isNotBlank() }
            val resolvedDuration = vd?.lengthSeconds?.toIntOrNull()?.takeIf { it > 0 }
            val resolvedThumb = vd?.thumbnail?.thumbnails?.lastOrNull()?.url

            // Persist format and song metadata without blocking on extra YouTube.queue network calls
            database.query {
                upsert(
                    FormatEntity(
                        id = mediaId,
                        itag = format.itag,
                        mimeType = format.mimeType.split(";")[0],
                        codecs = format.mimeType.split("codecs=").getOrNull(1)?.removeSurrounding("\"") ?: "",
                        bitrate = format.bitrate,
                        sampleRate = format.audioSampleRate,
                        contentLength = format.contentLength ?: C.LENGTH_UNSET.toLong(),
                        loudnessDb = playbackData.audioConfig?.loudnessDb,
                        perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ),
                )

                val now = LocalDateTime.now()
                val existing = getSongByIdBlocking(mediaId)?.song

                val updatedSong = if (existing != null) {
                    val needsMeta = existing.title == "Unknown" || existing.title.isBlank() || existing.duration == 0
                    existing.copy(
                        title = if (needsMeta && resolvedTitle != null) resolvedTitle else existing.title,
                        duration = if (needsMeta && resolvedDuration != null) resolvedDuration else existing.duration,
                        thumbnailUrl = existing.thumbnailUrl ?: resolvedThumb,
                        dateDownload = existing.dateDownload ?: now,
                    )
                } else {
                    SongEntity(
                        id = mediaId,
                        title = resolvedTitle ?: "Unknown",
                        duration = resolvedDuration ?: 0,
                        thumbnailUrl = resolvedThumb,
                        dateDownload = now,
                    )
                }

                upsert(updatedSong)
            }

            // Enrich missing metadata asynchronously so it never delays download start
            if (resolvedTitle == null || resolvedDuration == null) {
                metadataScope.launch {
                    val fallbackSong = runCatching {
                        YouTube.queue(listOf(mediaId)).getOrNull()?.firstOrNull()
                    }.getOrNull() ?: return@launch

                    database.query {
                        val existing = getSongByIdBlocking(mediaId)?.song ?: return@query
                        val needsMeta = existing.title == "Unknown" || existing.title.isBlank() || existing.duration == 0
                        if (needsMeta) {
                            upsert(
                                existing.copy(
                                    title = fallbackSong.title.takeIf { it.isNotBlank() } ?: existing.title,
                                    duration = fallbackSong.duration?.takeIf { it > 0 } ?: existing.duration,
                                    thumbnailUrl = existing.thumbnailUrl ?: fallbackSong.thumbnail,
                                )
                            )
                        }
                    }
                }
            }

            // Use clean stream URL without forcing single-shot `&range=0-totalLength` (avoids CDN throttling)
            val streamUrl = playbackData.streamUrl
            val ttlMs = (playbackData.streamExpiresInSeconds.coerceAtLeast(300) * 1000L).coerceAtMost(60 * 60 * 1000L)
            songUrlCache[mediaId] = streamUrl to (System.currentTimeMillis() + ttlMs)
            dataSpec.withUri(streamUrl.toUri())
        }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            downloadExecutor
        ).apply {
            maxParallelDownloads = currentMaxParallelDownloads
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        if (download.state == Download.STATE_FAILED) {
                            registerThrottleSignal(finalException)
                            val songId = download.request.id
                            songUrlCache.remove(songId)
                            val attempts = failedRetryCounts.merge(songId, 1) { old, inc -> old + inc } ?: 1
                            if (attempts <= MAX_AUTO_RETRIES && !NetworkConnectivityObserver.isOfflineMode && !DownloadSessionController.isPaused.value) {
                                val retryRequest = download.request
                                retryScope.launch {
                                    delay(1_500L * attempts)
                                    if (failedRetryCounts.containsKey(songId) && !NetworkConnectivityObserver.isOfflineMode && !DownloadSessionController.isPaused.value) {
                                        withContext(Dispatchers.Main) {
                                            downloadManager.addDownload(retryRequest)
                                        }
                                    }
                                }
                            }
                        } else if (download.state == Download.STATE_COMPLETED) {
                            failedRetryCounts.remove(download.request.id)
                            clearThrottleSignal()
                        } else if (download.state == Download.STATE_REMOVING) {
                            failedRetryCounts.remove(download.request.id)
                        }

                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }
                        DownloadSessionController.onDownloadChanged(context, downloadManager, download)
                    }
                }
            )
        }

    init {
        CoroutineScope(Dispatchers.IO).launch {
            val result = mutableMapOf<String, Download>()
            val cursor = downloadManager.downloadIndex.getDownloads()
            while (cursor.moveToNext()) {
                result[cursor.download.request.id] = cursor.download
            }
            downloads.value = result
        }

        runCatching {
            val netRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(
                netRequest,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        DownloadSessionController.onNetworkReconnected(context, downloadManager)
                    }
                }
            )
        }
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    private fun deviceSupportsMimeType(mimeType: String): Boolean {
        return runCatching {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            codecList.codecInfos.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }

    private fun registerThrottleSignal(exception: Throwable?) {
        val nextStrikeCount =
            if (exception == null || isProbablyThrottleSignal(exception)) {
                consecutiveThrottleSignals.incrementAndGet()
            } else {
                consecutiveThrottleSignals.updateAndGet { strikes -> maxOf(1, strikes) }
            }

        val reducedParallelDownloads =
            when {
                nextStrikeCount >= 5 -> MIN_PARALLEL_DOWNLOADS
                nextStrikeCount >= 3 -> DEFAULT_MAX_PARALLEL_DOWNLOADS - 2
                else -> currentMaxParallelDownloads
            }.coerceIn(MIN_PARALLEL_DOWNLOADS, DEFAULT_MAX_PARALLEL_DOWNLOADS)

        val cooldownMs =
            when {
                nextStrikeCount >= 5 -> LONG_COOLDOWN_MS
                nextStrikeCount >= 3 -> SHORT_COOLDOWN_MS
                else -> 0L
            }

        if (reducedParallelDownloads != currentMaxParallelDownloads) {
            currentMaxParallelDownloads = reducedParallelDownloads
            downloadManager.maxParallelDownloads = reducedParallelDownloads
        }

        if (cooldownMs > 0) {
            cooldownUntilMs = maxOf(cooldownUntilMs, System.currentTimeMillis() + cooldownMs)
        }
    }

    private fun clearThrottleSignal() {
        val remainingStrikes = consecutiveThrottleSignals.updateAndGet { strikes ->
            if (strikes > 0) strikes - 1 else 0
        }

        if (remainingStrikes == 0 && currentMaxParallelDownloads != DEFAULT_MAX_PARALLEL_DOWNLOADS) {
            currentMaxParallelDownloads = DEFAULT_MAX_PARALLEL_DOWNLOADS
            downloadManager.maxParallelDownloads = DEFAULT_MAX_PARALLEL_DOWNLOADS
        }
    }

    private fun isProbablyThrottleSignal(exception: Throwable): Boolean {
        val message = buildString {
            append(exception.message.orEmpty())
            exception.cause?.message?.let {
                if (isNotBlank()) append(' ')
                append(it)
            }
        }.lowercase()

        return listOf(
            "429", "403", "quota", "rate", "too many",
            "temporarily unavailable", "timed out", "timeout",
            "unavailable", "reset by peer"
        ).any(message::contains)
    }

    companion object {
        private const val DEFAULT_MAX_PARALLEL_DOWNLOADS = 4
        private const val MIN_PARALLEL_DOWNLOADS = 2
        private const val SHORT_COOLDOWN_MS = 1_000L
        private const val LONG_COOLDOWN_MS = 3_000L
        private const val RESOLVE_STAGGER_MS = 200L
        private const val MAX_AUTO_RETRIES = 2
    }
}
