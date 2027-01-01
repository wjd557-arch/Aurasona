package com.music.bitchord.data.canvas

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Finds the looping video that belongs behind a track's or a release's cover
 * art — Spotify's Canvas, Apple's motion artwork.
 *
 * The provider selected by the listener is queried by itself. Substituting a
 * different provider when it has no motion artwork would make the artwork
 * choice follow playback source rather than the user's persistent setting.
 *
 * Every one of them is a public endpoint belonging to someone else, reached
 * without an account, and all of them will confidently answer a search with
 * the wrong record. So the shape of this is: ask, then re-check the answer
 * against what was asked for ([CanvasArtwork.matches]), and treat any failure
 * — network, parse, mismatch — as simply no canvas. The still art is always
 * underneath, so nothing here can break the player or the album page.
 *
 * Successful results are cached longer than short-lived misses. A temporary
 * miss expires quickly, so provider failures and newly available artwork can
 * be retried without re-querying on every brief player reopen.
 */
object CanvasRepository {

    private const val TAG = "CanvasRepository"
    private const val CACHE_SIZE = 64
    private const val POSITIVE_CACHE_MS = 6L * 60 * 60 * 1000
    private const val NEGATIVE_CACHE_MS = 5L * 60 * 1000

    private class Entry(val artwork: CanvasArtwork?, val storedAt: Long, val withAlbum: Boolean)

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }
    private val identityAliases = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 128
    }

    // Skipping through a queue fires a lookup per track. Serialising them
    // keeps repeated requests off the wire, and means
    // a track that was already resolved by the time its turn comes up is
    // answered from the cache instead of fetched again.
    private val lock = Mutex()

    /**
     * The canvas for [song], or null when there isn't one. Never throws.
     *
     * A local file with no catalogue identity (no [Song.videoId]) is answered
     * as a miss without a request — there is nothing to search on.  Downloaded
     * tracks carry a videoId and full metadata, so they get the same canvas
     * lookup as streaming ones; network guards live in the caller
     * ([NowPlayingScreen], which checks [AppSettings.canvasOverCellular]).
     */
    suspend fun canvasFor(song: Song): CanvasArtwork? {
        // Only skip when there is no catalogue identity to search on.
        if (song.videoId.isBlank() && (song.localUri != null || song.localPath != null)) return null

        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) return null

        // Keyed on the recording, not its platform-specific id. The album is deliberately not part of
        // this: it arrives after the player opens, and keying on it made the
        // late arrival look like a different question and run the whole chain
        // a second time. A miss without an album remains provisional.
        val album = song.albumName
        val spotifyFirst = AppSettings.prioritizeSpotifyCanvas.value
        val spotifyDisabled = AppSettings.disableSpotifyCanvas.value
        val key = cacheKey("song|${identityFor(song)}", spotifyFirst, spotifyDisabled)

        return resolve(key, album != null) {
            if (spotifyFirst) {
                if (AppSettings.disableSpotifyCanvas.value) null
                else SpotifyCanvas.forTrackId(spotifyTrackId(song),title,artist,album)
                    ?: firstHit({ SpotifyCanvas.search(title, artist, album) }) {
                        it.matches(title, artist, album)
                    }
            } else {
                firstHit({ AppleMusicCanvas.search(title, artist, album) }) {
                    it.matches(title, artist, album)
                }
            }
        }
    }

    /** A provider-independent recording identity used across source switches. */
    fun identityFor(song: Song): String {
        val metadata=metadataIdentity(song)
        synchronized(identityAliases) {
            identityAliases[metadata]?.let { return it }
        }
        return spotifyTrackId(song).takeIf { it.isNotBlank() }?.let { "spotify:$it" } ?: metadata
    }

    /** Joins the pre-match cache identity to the verified cross-catalogue identity. */
    fun linkIdentity(first: Song, second: Song) {
        val spotifyId=spotifyTrackId(first).ifBlank { spotifyTrackId(second) }
        if(spotifyId.isBlank()) return
        val canonical="spotify:$spotifyId"
        val oldIdentities=listOf(metadataIdentity(first),metadataIdentity(second)).distinct()
        synchronized(identityAliases) { oldIdentities.forEach { identityAliases[it]=canonical } }
        synchronized(cache) {
            for(old in oldIdentities) {
                val prefix="song|$old|"
                cache.toList().filter { it.first.startsWith(prefix) }.forEach { (key,value) ->
                    val replacement="song|$canonical|"+key.removePrefix(prefix)
                    if(!cache.containsKey(replacement)) cache[replacement]=value
                }
            }
        }
    }

    private fun metadataIdentity(song:Song):String {
        val title=song.title.normalizeForMatch()
        val artist=song.artist.normalizeForMatch()
        val album=song.albumName.orEmpty().normalizeForMatch()
        val duration=com.music.bitchord.data.sources.TrackMatcher.secondsOf(song.durationText)
        return "recording:$artist|$title|$album|${duration ?: 0}"
    }

    private fun spotifyTrackId(song:Song):String {
        val direct=song.videoId.removePrefix("aurasp:")
        return direct.takeIf { it.matches(Regex("[A-Za-z0-9]{22}")) }
            ?: AppSettings.mappedTrack(song.videoId).orEmpty()
    }

    /**
     * The animated covers the lyrics share can offer for [song], by source.
     *
     * Starts from the clip the player is already showing ([cached]) — that is
     * the one the listener has seen, and it was found with the album in hand,
     * which is what lets Apple's search land. Searching again here without it
     * was turning the player's own clip down. Whatever source the player's
     * clip didn't come from is then looked up on its own, Apple and Spotify
     * each, rather than first-hit-wins. A clip from Tidal or the community
     * index comes back under [CanvasSource.OTHER]. Each search is held to
     * [CanvasArtwork.matches].
     */
    suspend fun shareClipsFor(song: Song): Map<CanvasSource, CanvasArtwork> = coroutineScope {
        val playing = cached(song)
        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) {
            return@coroutineScope playing?.let { mapOf(it.source to it) }.orEmpty()
        }
        val album = song.albumName ?: playing?.album
        fun CanvasArtwork?.ok() = this?.takeIf { it.matches(title, artist, album) }
        val apple = async(Dispatchers.IO) {
            if (playing?.source == CanvasSource.APPLE) playing
            else runCatching { AppleMusicCanvas.search(title, artist, album) }.getOrNull().ok()
        }
        val spotify = async(Dispatchers.IO) {
            when {
                AppSettings.disableSpotifyCanvas.value -> null
                playing?.source == CanvasSource.SPOTIFY -> playing
                else -> runCatching { SpotifyCanvas.search(title, artist, album) }.getOrNull().ok()
            }
        }
        buildMap {
            if (playing?.source == CanvasSource.OTHER) put(CanvasSource.OTHER, playing)
            apple.await()?.let { put(CanvasSource.APPLE, it) }
            spotify.await()?.let { put(CanvasSource.SPOTIFY, it) }
        }
    }

    /**
     * A canvas already worked out for [song], without going near the network.
     *
     * Lets a caller paint what it knows before it starts waiting on anything —
     * reopening the player on a track resolved a minute ago should not go
     * through the settling delay again to arrive back at the same clip.
     */
    fun cached(song: Song): CanvasArtwork? {
        val key = cacheKey(
            base = "song|${identityFor(song)}",
            spotifyFirst = AppSettings.prioritizeSpotifyCanvas.value,
            spotifyDisabled = AppSettings.disableSpotifyCanvas.value,
        )
        return synchronized(cache) {
            cache[key]?.takeIf { it.isFresh() }?.artwork
        }
            ?.takeUnless { AppSettings.disableSpotifyCanvas.value && it.source == CanvasSource.SPOTIFY }
    }

    /**
     * The canvas for a release, for the album page's header artwork.
     *
     * A separate lookup rather than the first track's: the services hang
     * motion artwork off the album, so asking for it directly is both fewer
     * requests and a better match than picking a song and hoping it sits on
     * the right edition.
     */
    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.cleaned()
        val credit = artist.cleaned()
        if (name.isBlank() || credit.isBlank()) return null

        val spotifyFirst = AppSettings.prioritizeSpotifyCanvas.value
        val spotifyDisabled = AppSettings.disableSpotifyCanvas.value
        return resolve(cacheKey("album|$name|$credit", spotifyFirst, spotifyDisabled), withAlbum = true) {
            if (spotifyFirst) {
                if (AppSettings.disableSpotifyCanvas.value) null
                else firstHit({ SpotifyCanvas.searchAlbum(name, credit) }) { it.matches(name, credit, name) }
            } else {
                firstHit({ AppleMusicCanvas.searchAlbum(name, credit) }) { it.matches(name, credit, name) }
            }
        }
    }

    /** Provider selection and availability are part of the cached question. */
    private fun cacheKey(base: String, spotifyFirst: Boolean, spotifyDisabled: Boolean): String =
        "$base|spotifyFirst=$spotifyFirst|spotifyDisabled=$spotifyDisabled|session=${AppSettings.spotifySpdcToken.value.isNotBlank()}"

    private suspend fun resolve(
        key: String,
        withAlbum: Boolean,
        lookUp: suspend () -> CanvasArtwork?,
    ): CanvasArtwork? = lock.withLock {
        synchronized(cache) {
            cache[key]?.let { entry ->
                if (entry.isFresh() && (entry.artwork != null || entry.withAlbum || !withAlbum) &&
                    !(AppSettings.disableSpotifyCanvas.value && entry.artwork?.source == CanvasSource.SPOTIFY)
                ) return@withLock entry.artwork
                cache.remove(key)
            }
        }
        val found = withContext(Dispatchers.IO) { lookUp() }
        if (AppSettings.disableSpotifyCanvas.value && found?.source == CanvasSource.SPOTIFY) return@withLock null
        synchronized(cache) { cache[key] = Entry(found, System.currentTimeMillis(), withAlbum) }
        found
    }

    private fun Entry.isFresh(): Boolean {
        val ttl = if (artwork == null) NEGATIVE_CACHE_MS else POSITIVE_CACHE_MS
        return System.currentTimeMillis() - storedAt < ttl
    }

    /**
     * The first source that answers with something that survives [accept].
     *
     * Sources are passed unevaluated so each is only reached — and only paid
     * for — if the ones before it came up empty. One that throws is treated as
     * one that found nothing: none of these hosts are ours, and a missing
     * canvas is not worth surfacing as an error.
     */
    private suspend fun firstHit(
        vararg sources: suspend () -> CanvasArtwork?,
        accept: (CanvasArtwork) -> Boolean,
    ): CanvasArtwork? {
        for (source in sources) {
            val found = try {
                source()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "source failed: ${e.javaClass.simpleName}")
                null
            }
                ?: continue
            if (!accept(found)) {
                Log.d(TAG, "rejected '${found.title}' by '${found.artist}'")
                continue
            }
            return found
        }
        return null
    }

    /**
     * YouTube Music titles carry packaging the catalogue services never see —
     * "| Official Video", bracketed tags, "(Lyrical)". Searching with it finds
     * nothing and matching against it rejects everything, so it comes off
     * before either. Same treatment as the lyrics lookup gives it.
     */
    private fun String.cleaned(): String = replace(NOISE, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private val NOISE = Regex(
        """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
            """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
}
