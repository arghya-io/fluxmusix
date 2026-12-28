package com.nikhil.yt.models

import com.nikhil.yt.innertube.models.YTItem
import com.nikhil.yt.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<YTItem>,
)
