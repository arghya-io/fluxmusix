package com.fluxmusic.app.utils

import androidx.datastore.preferences.core.stringSetPreferencesKey

val SkippedUpdateVersionsKey = stringSetPreferencesKey("skippedUpdateVersions")

fun parseVersion(version: String): List<Int> =
    version.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        .split('.').map { it.toIntOrNull() ?: 0 }

fun compareVersions(a: String, b: String): Int {
    val x = parseVersion(a)
    val y = parseVersion(b)
    for (i in 0 until maxOf(x.size, y.size)) {
        val result = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
        if (result != 0) return result
    }
    return 0
}
