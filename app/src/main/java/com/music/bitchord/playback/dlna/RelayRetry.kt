package com.music.bitchord.playback.dlna

import kotlinx.coroutines.*

internal suspend fun <T> resolveWithRetry(block: suspend () -> T?): T? {
    repeat(2) { attempt ->
        currentCoroutineContext().ensureActive()
        try {
            block()?.let { return it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.io.IOException) {
            if (attempt == 1) throw e
        }
        if (attempt == 0) delay(450)
    }
    return null
}
