/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.innertube.models.response

import com.fluxmusic.app.innertube.models.Continuation
import com.fluxmusic.app.innertube.models.MusicResponsiveListItemRenderer
import com.fluxmusic.app.innertube.models.Tabs
import kotlinx.serialization.Serializable

@Serializable
data class SearchResponse(
    val contents: Contents?,
    val continuationContents: ContinuationContents?,
) {
    @Serializable
    data class Contents(
        val tabbedSearchResultsRenderer: Tabs?,
    )

    @Serializable
    data class ContinuationContents(
        val musicShelfContinuation: MusicShelfContinuation,
    ) {
        @Serializable
        data class MusicShelfContinuation(
            val contents: List<Content>,
            val continuations: List<Continuation>?,
        ) {
            @Serializable
            data class Content(
                val musicResponsiveListItemRenderer: MusicResponsiveListItemRenderer,
            )
        }
    }
}
