package com.music.bitchord.ui.screens

import android.graphics.BitmapFactory
import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.LinkedHashMap

private const val MAX_COVER_BYTES = 512 * 1024
private const val COVER_TIMEOUT_MS = 4_000L

private val artworkHashes = object : LinkedHashMap<String, Long>(96, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>) = size > 96
}

internal fun perceptualArtworkHashesMatch(first: Long, second: Long): Boolean {
    val firstDetails = java.lang.Long.bitCount(first)
    val secondDetails = java.lang.Long.bitCount(second)
    return firstDetails in 4..60 && secondDetails in 4..60 &&
            java.lang.Long.bitCount(first xor second) <= 10
}

internal fun differenceHash(pixels: IntArray, width: Int, height: Int): Long? {
    if (width != 9 || height != 8 || pixels.size != width * height) return null
    var hash = 0L
    var bit = 0
    for (y in 0 until height) {
        for (x in 0 until width - 1) {
            val left = pixels[y * width + x]
            val right = pixels[y * width + x + 1]
            val leftLuma = 299 * (left shr 16 and 0xff) +
                587 * (left shr 8 and 0xff) +
                114 * (left and 0xff)
            val rightLuma = 299 * (right shr 16 and 0xff) +
                587 * (right shr 8 and 0xff) +
                114 * (right and 0xff)
            if (leftLuma > rightLuma) hash = hash or (1L shl bit)
            bit++
        }
    }
    return hash
}

/**
 * Downloads at most a small cover sample and compares scale-tolerant image
 * hashes. This is only called for otherwise plausible, translated-title
 * candidates, never for every search result.
 */
internal suspend fun artworkVisuallySimilar(firstUrl: String?, secondUrl: String?): Boolean {
    if (firstUrl.isNullOrBlank() || secondUrl.isNullOrBlank()) {
        android.util.Log.i("AuraMatch", "ART skip blank: u1=$firstUrl u2=$secondUrl")
        return false
    }
    return coroutineScope {
        val first = async(Dispatchers.IO) { artworkHash(firstUrl) }
        val second = async(Dispatchers.IO) { artworkHash(secondUrl) }
        val firstHash = first.await()
        val secondHash = second.await()
        if (firstHash == null || secondHash == null) {
            android.util.Log.i("AuraMatch", "ART hash null: h1=$firstHash h2=$secondHash u1=$firstUrl u2=$secondUrl")
            return@coroutineScope false
        }
        val dist = java.lang.Long.bitCount(firstHash xor secondHash)
        android.util.Log.i("AuraMatch", "ART dist=$dist b1=${java.lang.Long.bitCount(firstHash)} b2=${java.lang.Long.bitCount(secondHash)}")
        perceptualArtworkHashesMatch(firstHash, secondHash)
    }
}

private suspend fun artworkHash(url: String): Long? {
    synchronized(artworkHashes) { artworkHashes[url]?.let { return it } }
    val hash = withContext(Dispatchers.IO) {
        val request = runCatching {
            Request.Builder().url(url).header("Range", "bytes=0-${MAX_COVER_BYTES - 1}").build()
        }.getOrNull() ?: return@withContext null
        val call = Http.transportClient.newCall(request)
        call.timeout().timeout(COVER_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                if (body.contentLength() > MAX_COVER_BYTES) return@withContext null
                var oversized = false
                val bytes = ByteArrayOutputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(8 * 1024)
                        var total = 0
                        while (total <= MAX_COVER_BYTES) {
                            val count = input.read(buffer, 0, minOf(buffer.size, MAX_COVER_BYTES + 1 - total))
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            total += count
                        }
                        oversized = total > MAX_COVER_BYTES
                    }
                    if (oversized) ByteArray(0) else output.toByteArray()
                }
                if (oversized) return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                val options = BitmapFactory.Options().apply {
                    inSampleSize = Integer.highestOneBit(maxOf(bounds.outWidth / 128, bounds.outHeight / 128, 1))
                }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    ?: return@withContext null
                try {
                    val side = minOf(bitmap.width, bitmap.height)
                    val square = if (bitmap.width != bitmap.height) {
                        android.graphics.Bitmap.createBitmap(
                            bitmap,
                            (bitmap.width - side) / 2,
                            (bitmap.height - side) / 2,
                            side,
                            side
                        )
                    } else bitmap
                    try {
                        val side = minOf(bitmap.width, bitmap.height)
                        val square = if (bitmap.width != bitmap.height) {
                            android.graphics.Bitmap.createBitmap(
                                bitmap,
                                (bitmap.width - side) / 2,
                                (bitmap.height - side) / 2,
                                side,
                                side
                            )
                        } else bitmap
                        try {
                            val reduced = android.graphics.Bitmap.createScaledBitmap(square, 9, 8, true)
                            try {
                                val pixels = IntArray(72)
                                reduced.getPixels(pixels, 0, 9, 0, 0, 9, 8)
                                differenceHash(pixels, 9, 8)
                            } finally {
                                if (reduced !== square) reduced.recycle()
                            }
                        } finally {
                            if (square !== bitmap) square.recycle()
                        }
                    } finally {
                        bitmap.recycle()
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            call.cancel()
            throw e
        } catch (_: Exception) {
            null
        } finally {
            call.cancel()
        }
    } ?: return null
    synchronized(artworkHashes) { artworkHashes[url] = hash }
    return hash
}
