package com.music.bitchord.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun <T> spotifyMatch(
    preferAddon: Boolean,
    addon: suspend () -> T?,
    youtube: suspend () -> T?,
    timeoutMs: Long = 5000L,
): T? {
    suspend fun attempt(search: suspend () -> T?): T? = try {
        withTimeoutOrNull(timeoutMs) { search() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    return if (preferAddon) attempt(addon) ?: attempt(youtube)
           else attempt(youtube) ?: attempt(addon)
}
