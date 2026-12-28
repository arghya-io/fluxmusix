/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.models

import com.fluxmusic.app.innertube.models.YTItem

data class ItemsPage(
    val items: List<YTItem>,
    val continuation: String?,
)
