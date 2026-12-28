/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.lyrics

import android.content.Context
import com.fluxmusic.app.lrclib.LrcLib
import com.fluxmusic.app.constants.EnableLrcLibKey
import com.fluxmusic.app.utils.dataStore
import com.fluxmusic.app.utils.get

object LrcLibLyricsProvider : LyricsProvider {
    override val name = "LrcLib"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableLrcLibKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = LrcLib.getLyrics(title, artist, duration)

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
        callback: (String) -> Unit,
    ) {
        LrcLib.getAllLyrics(title, artist, duration, null, callback)
    }
}
