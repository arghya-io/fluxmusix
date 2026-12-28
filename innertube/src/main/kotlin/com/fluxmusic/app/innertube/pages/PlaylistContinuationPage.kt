/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.innertube.pages

import com.fluxmusic.app.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
