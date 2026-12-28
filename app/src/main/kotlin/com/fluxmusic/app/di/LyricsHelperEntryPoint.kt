/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.di

import com.fluxmusic.app.lyrics.LyricsHelper
import com.fluxmusic.app.lyrics.LyricsPreloadManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LyricsHelperEntryPoint {
    fun lyricsHelper(): LyricsHelper
    fun lyricsPreloadManager(): LyricsPreloadManager
}