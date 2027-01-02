/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.offline.Download
import com.fluxmusic.app.constants.AutoPlaylistSongSortDescendingKey
import com.fluxmusic.app.constants.AutoPlaylistSongSortType
import com.fluxmusic.app.constants.AutoPlaylistSongSortTypeKey
import com.fluxmusic.app.constants.HideExplicitKey
import com.fluxmusic.app.constants.HideVideoKey
import com.fluxmusic.app.constants.SongSortType
import com.fluxmusic.app.db.MusicDatabase
import com.fluxmusic.app.db.entities.Playlist
import kotlinx.coroutines.flow.combine
import com.fluxmusic.app.innertube.YouTube
import kotlinx.coroutines.flow.first
import com.fluxmusic.app.extensions.filterExplicit
import com.fluxmusic.app.extensions.reversed
import com.fluxmusic.app.extensions.toEnum
import com.fluxmusic.app.playback.DownloadUtil
import com.fluxmusic.app.utils.SyncUtils
import com.fluxmusic.app.utils.dataStore
import com.fluxmusic.app.utils.get
import com.fluxmusic.app.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AutoPlaylistViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    database: MusicDatabase,
    downloadUtil: DownloadUtil,
    savedStateHandle: SavedStateHandle,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    val playlist = savedStateHandle.get<String>("playlist")!!

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    init {
        if (playlist == "downloaded") {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val completedIds = downloadUtil.downloads.value
                        .filterValues { it.state == Download.STATE_COMPLETED }
                        .keys
                    if (completedIds.isNotEmpty()) {
                        val brokenSongs = database.allSongs().first()
                            .filter { it.id in completedIds && (it.song.title == "Unknown" || it.song.title.isBlank() || it.song.duration == 0) }
                        brokenSongs.chunked(20).forEach { chunk ->
                            val fetched = YouTube.queue(chunk.map { it.id }).getOrNull().orEmpty()
                            val byId = fetched.associateBy { it.id }
                            database.query {
                                chunk.forEach { broken ->
                                    val info = byId[broken.id] ?: return@forEach
                                    upsert(
                                        broken.song.copy(
                                            title = info.title.takeIf { it.isNotBlank() } ?: broken.song.title,
                                            duration = info.duration?.takeIf { it > 0 } ?: broken.song.duration,
                                            thumbnailUrl = broken.song.thumbnailUrl ?: info.thumbnail,
                                        )
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    reportException(e)
                }
            }
        }
    }

    private fun AutoPlaylistSongSortType.toSongSortType(): SongSortType =
        when (this) {
            AutoPlaylistSongSortType.CREATE_DATE -> SongSortType.CREATE_DATE
            AutoPlaylistSongSortType.NAME -> SongSortType.NAME
            AutoPlaylistSongSortType.ARTIST -> SongSortType.ARTIST
            AutoPlaylistSongSortType.PLAY_TIME -> SongSortType.PLAY_TIME
        }

    val downloadedPlaylists =
        if (playlist == "downloaded") {
            combine(
                database.allPlaylistsWithSongCount(),
                downloadUtil.downloads
            ) { playlists, downloads ->
                playlists.filter { pl ->
                    if (pl.songCount <= 0) return@filter false
                    val plSongs = database.playlistSongs(pl.id).first()
                    plSongs.isNotEmpty() && plSongs.all { ps ->
                        downloads[ps.song.id]?.state == Download.STATE_COMPLETED
                    }
                }
            }
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
        } else {
            MutableStateFlow<List<Playlist>>(emptyList())
        }

    val downloadedFullPlaylistSongIds =
        if (playlist == "downloaded") {
            downloadedPlaylists
                .map { playlists ->
                    val ids = mutableSetOf<String>()
                    playlists.forEach { pl ->
                        database.playlistSongs(pl.id).first().forEach { ps ->
                            ids.add(ps.song.id)
                        }
                    }
                    ids.toSet()
                }
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, emptySet())
        } else {
            MutableStateFlow<Set<String>>(emptySet())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val likedSongs =
        context.dataStore.data
            .map {
                Triple(
                    it[AutoPlaylistSongSortTypeKey].toEnum(AutoPlaylistSongSortType.CREATE_DATE) to (it[AutoPlaylistSongSortDescendingKey]
                        ?: true),
                    it[HideExplicitKey] ?: false,
                    it[HideVideoKey] ?: false,
                )
            }
            .distinctUntilChanged()
            .flatMapLatest { (sortDesc, hideExplicit, hideVideo) ->
                val (sortType, descending) = sortDesc
                val songSortType = sortType.toSongSortType()
                when (playlist) {
                    "liked" -> database.likedSongs(songSortType, descending, hideVideo).map { it.filterExplicit(hideExplicit) }
                    "downloaded" -> downloadUtil.downloads.flatMapLatest { downloads ->
                        database.allSongs()
                            .flowOn(Dispatchers.IO)
                            .map { songs ->
                                songs.filter {
                                    downloads[it.id]?.state == Download.STATE_COMPLETED
                                }
                            }
                            .map { songs ->
                                when (songSortType) {
                                    SongSortType.CREATE_DATE -> songs.sortedBy {
                                        downloads[it.id]?.updateTimeMs ?: 0L
                                    }

                                    SongSortType.NAME -> songs.sortedBy { it.song.title }
                                    SongSortType.ARTIST -> songs.sortedBy { song ->
                                        song.artists.joinToString(separator = "") { artist -> artist.name }
                                    }

                                    SongSortType.PLAY_TIME -> songs.sortedBy { it.song.totalPlayTime }
                                }.reversed(descending).filterExplicit(hideExplicit)
                            }
                    }

                    else -> MutableStateFlow(emptyList())
                }
            }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun refresh() {
        if (_isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            try {
                when (playlist) {
                    "liked" -> syncUtils.syncLikedSongs()
                    else -> Unit
                }
            } catch (e: Exception) {
                reportException(e)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun syncLikedSongs() {
        refresh()
    }
}
