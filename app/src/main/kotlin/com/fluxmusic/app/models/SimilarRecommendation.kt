/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.models

import com.fluxmusic.app.innertube.models.YTItem
import com.fluxmusic.app.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<YTItem>,
)
