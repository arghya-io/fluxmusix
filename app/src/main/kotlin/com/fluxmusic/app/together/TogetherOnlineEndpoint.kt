/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.together

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

object TogetherOnlineEndpoint {
    // Online sessions are off until the FluxMusix backend exists. When it does, set the URL here
    // and return it from baseUrlOrNull(). Callers already treat null as "not configured".
    // private const val HTTP_URL = "https://<your-backend>"

    @Suppress("UNUSED_PARAMETER")
    fun baseUrlOrNull(
        dataStore: DataStore<Preferences>,
    ): String? = null

    @Suppress("UNUSED_PARAMETER")
    fun onlineWebSocketUrlOrNull(
        rawWsUrl: String,
        baseUrl: String,
    ): String? {
        val trimmed = rawWsUrl.trim()
        return trimmed.takeIf { it.startsWith("ws://") || it.startsWith("wss://") }
    }
}
