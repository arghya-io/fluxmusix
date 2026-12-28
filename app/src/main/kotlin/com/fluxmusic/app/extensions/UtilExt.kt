/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.extensions

fun <T> tryOrNull(block: () -> T): T? =
    try {
        block()
    } catch (e: Exception) {
        null
    }
