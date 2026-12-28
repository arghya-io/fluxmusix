/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.kugou.models

import kotlinx.serialization.Serializable

@Serializable
data class DownloadLyricsResponse(
    val content: String,
)
