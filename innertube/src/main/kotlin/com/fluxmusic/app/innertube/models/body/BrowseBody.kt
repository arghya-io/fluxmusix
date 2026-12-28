/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.innertube.models.body

import com.fluxmusic.app.innertube.models.Context
import com.fluxmusic.app.innertube.models.Continuation
import kotlinx.serialization.Serializable

@Serializable
data class BrowseBody(
    val context: Context,
    val browseId: String?,
    val params: String?,
    val continuation: String?
)
