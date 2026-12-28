/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.innertube.models

data class AccountInfo(
    val name: String,
    val email: String?,
    val channelHandle: String?,
    val thumbnailUrl: String?,
)
