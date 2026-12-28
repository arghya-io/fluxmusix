/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.innertube.pages

import com.fluxmusic.app.innertube.models.Album
import com.fluxmusic.app.innertube.models.AlbumItem
import com.fluxmusic.app.innertube.models.Artist
import com.fluxmusic.app.innertube.models.ArtistItem
import com.fluxmusic.app.innertube.models.MusicResponsiveListItemRenderer
import com.fluxmusic.app.innertube.models.MusicTwoRowItemRenderer
import com.fluxmusic.app.innertube.models.PlaylistItem
import com.fluxmusic.app.innertube.models.SongItem
import com.fluxmusic.app.innertube.models.YTItem
import com.fluxmusic.app.innertube.models.oddElements
import com.fluxmusic.app.innertube.utils.parseTime

data class LibraryAlbumsPage(
    val albums: List<AlbumItem>,
    val continuation: String?,
) {
    companion object {
        fun fromMusicTwoRowItemRenderer(renderer: MusicTwoRowItemRenderer): AlbumItem? {
            val browseId = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null
            val playlistId = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                ?.musicPlayButtonRenderer?.playNavigationEndpoint
                ?.watchPlaylistEndpoint?.playlistId
                ?: renderer.menu?.menuRenderer?.items?.firstOrNull()
                    ?.menuNavigationItemRenderer?.navigationEndpoint
                    ?.watchPlaylistEndpoint?.playlistId
                ?: browseId.removePrefix("MPREb_").let { "OLAK5uy_$it" }

            return AlbumItem(
                browseId = browseId,
                playlistId = playlistId,
                title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                artists = null,
                year = renderer.subtitle?.runs?.lastOrNull()?.text?.toIntOrNull(),
                thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                explicit = renderer.subtitleBadges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null
            )
        }
    }
}
