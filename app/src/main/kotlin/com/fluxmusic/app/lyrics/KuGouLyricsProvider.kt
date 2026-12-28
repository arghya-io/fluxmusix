/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.lyrics

import android.content.Context
import com.fluxmusic.app.kugou.KuGou
import com.fluxmusic.app.constants.EnableKugouKey
import com.fluxmusic.app.utils.dataStore
import com.fluxmusic.app.utils.get

object KuGouLyricsProvider : LyricsProvider {
    override val name = "Kugou"
    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableKugouKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = KuGou.getLyrics(title, artist, duration)

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
        callback: (String) -> Unit,
    ) {
        KuGou.getAllPossibleLyricsOptions(title, artist, duration, callback)
    }
}
