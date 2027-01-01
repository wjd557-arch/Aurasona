package com.music.bitchord.data.stats

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.*
import com.music.bitchord.data.proxy.SourceProxy
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SearchHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The whole of what this app knows about you, as one JSON file you own.
 *
 * Two errands, and they are the same errand: moving to a new phone, and being
 * able to see what is being kept. Everything Replay counts lives only on this
 * device, which is the point of it — and the flip side of that is that a factory
 * reset takes it with no way back, so there has to be a way out.
 *
 * ## What is in it
 *
 * Every preference except credentials (see [AppSettings.exportPrefs]), and every
 * month of listening. Not the audio cache, the downloads or the artwork: those
 * are megabytes that re-fetch themselves, and a backup that is mostly cache is
 * one nobody keeps.
 *
 * ## Typed values rather than a JSON object
 *
 * Preferences come off Android as `Map<String, Any?>` and go back the same way,
 * where the *type* decides which `put` is called. Written as plain JSON, `0.5`
 * comes back a Double and lands in a Float preference as a class-cast crash the
 * first time it is read — weeks later, in a settings screen, with nothing
 * pointing at the import. So each value carries its type and is parsed back into
 * exactly the type it left as, and anything unrecognised is skipped rather than
 * guessed at.
 */
object Backup {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /** The same rules without the indentation, for copies no one reads by eye. */
    private val compactJson = Json(json) { prettyPrint = false }

    /** A suggested filename, dated so successive exports don't collide. */
    fun suggestedName(): String =
        "Aurasona-backup-${DateTimeFormatter.ofPattern("yyyy-MM-dd").format(
            Instant.now().atZone(ZoneId.systemDefault()),
        )}.json"

    /**
     * Writes a backup to [target], a document the user picked.
     *
     * Through the content resolver rather than a [java.io.File] because the
     * destination is wherever they chose — Drive, a USB stick, a folder this app
     * has no path to and no permission for. The picker grants access to that one
     * document and nothing else, which is the correct amount.
     */
    suspend fun exportTo(context: Context, target: Uri, password: String = ""): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target, "wt")
                ?.use { output ->
                    if (password.isEmpty()) writeTo(output, pretty = true)
                    else {
                        val bytes = java.io.ByteArrayOutputStream()
                        val n = writeTo(bytes, pretty = true, withAddresses = true)
                        output.write(AuraVault.seal(bytes.toByteArray(),password))
                        n
                    }
                }
                ?: error("Couldn't open that file for writing")
        }
    }

    /**
     * Writes a backup into [out], returning how many months of listening it
     * held. [out] is left open: the caller owns it.
     *
     * Streamed rather than built as one String and then copied to bytes, which
     * held the whole file in memory twice over — fine at a few hundred KB, an
     * out-of-memory waiting to happen in a background worker once Replay has
     * years in it. [pretty] is for a file someone may open and read; the Drive
     * copy is compressed and never read by a person, so it goes without.
     */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun writeTo(out: OutputStream, pretty: Boolean, withAddresses: Boolean = false): Int = withContext(Dispatchers.IO) {
        val buckets = ListeningStats.exportAll()
        val file = BackupFile(
            versionName = BuildConfig.VERSION_NAME,
            exportedAt = Instant.now().toString(),
            settings = AppSettings.exportPrefs().mapNotNull { (key, value) ->
                PrefValue.of(value)?.let { key to it }
            }.toMap(),
            listening = buckets,
            sources = if (withAddresses) SourceRegistry.configs.value.filter { it.kind.isUserAdded }.map { it.copy(proxy=SourceProxy()) } else null,
            localLists = if (pretty) LocalPlaylistStore.auraExport() else null,
            offlineLists = if (pretty) OfflinePlaylists.auraExport() else null,
            addonOrder = if(pretty) SourceRegistry.configs.value.filter { it.kind.isUserAdded }.map { it.id } else null,
            addonEnabled = if(pretty) SourceRegistry.configs.value.filter { it.kind.isUserAdded }.associate { it.id to it.enabled } else null,
        )
        (if (pretty) json else compactJson).encodeToStream(BackupFile.serializer(), file, out)
        out.flush()
        buckets.size
    }

    /**
     * Reads [source] and replaces this device's settings and listening with it.
     *
     * Validated before anything is written: a file that isn't one of ours, or is
     * from a schema this build can't read, is refused whole. A half-applied
     * import is worse than a refused one — it leaves settings from two devices
     * mixed together with nothing to say which came from where.
     */
    suspend fun importFrom(context: Context, source: Uri, password: String = ""): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(source)
                ?.use { sourceStream ->
                    val buf = sourceStream.buffered()
                    buf.mark(64)
                    val first = buf.read()
                    buf.reset()
                    if(first == 'A'.code) {
                        require(password.isNotEmpty()) { "암호화 백업의 비밀번호를 입력하세요." }
                        val clear = runCatching { AuraVault.open(buf.readBytes(),password) }
                            .getOrElse { error("비밀번호가 맞지 않거나 백업이 손상되었습니다.") }
                        readFrom(clear.inputStream(), allowAddresses = true)
                    } else readFrom(buf)
                }
                ?: error("Couldn't open that file")
        }
    }

    /**
     * Reads a backup from [input] and applies it, under the same all-or-nothing
     * rule as [importFrom]: everything is parsed and checked before anything on
     * this device is touched. [input] is left open: the caller owns it.
     */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun readFrom(input: InputStream, allowAddresses: Boolean = false): Summary = withContext(Dispatchers.IO) {
        val file = runCatching { json.decodeFromStream(BackupFile.serializer(), input) }
            .getOrElse { error("That doesn't look like an Aurasona backup") }
        require(file.app == APP_TAG) { "That backup is from another app" }
        require(file.version <= SCHEMA_VERSION) {
            "That backup was written by a newer version of Aurasona"
        }

        listOfNotNull(file.localLists,file.offlineLists).forEach { raw ->
            val rows = org.json.JSONArray(raw)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                require(row.getString("id").isNotBlank())
                row.getString("title")
                val songs = row.getJSONArray("songs")
                for (j in 0 until songs.length()) songs.getJSONObject(j).getString("title")
            }
        }
        file.sources?.let { list ->
            require(allowAddresses && list.size <= 512 && list.distinctBy { it.id }.size == list.size)
            for (entry in list) {
                require(entry.kind == SourceKind.ADDON || entry.kind == SourceKind.CUSTOM_MODULE)
                val url = java.net.URI(entry.baseUrl)
                require(url.scheme in listOf("http","https") && !url.host.isNullOrEmpty())
                require(SourceRegistry.config(entry.id)?.kind?.isUserAdded != false)
            }
        }
        ListeningStats.importAll(file.listening)
        AppSettings.importPrefs(file.settings.mapValues { it.value.decoded() })
        // Shares AppSettings' preference file, so it has already been
        // overwritten by the line above — it just doesn't know yet.
        SearchHistory.reload()
        file.localLists?.let { LocalPlaylistStore.auraRestore(it) }
        file.offlineLists?.let { OfflinePlaylists.auraRestore(it) }
        withContext(Dispatchers.Main) {
            val ids = mutableMapOf<String,String>()
            file.sources.orEmpty().forEach { saved ->
                val old = SourceRegistry.duplicateOf(saved.baseUrl) ?: SourceRegistry.config(saved.id)
                if (old == null) SourceRegistry.add(saved.copy(proxy=SourceProxy()))
                else {
                    ids[saved.id] = old.id
                    SourceRegistry.update(saved.copy(id=old.id,proxy=old.proxy))
                }
            }
            val installed = SourceRegistry.configs.value.filter { it.kind.isUserAdded }.map { it.id }.toSet()
            file.addonEnabled?.forEach { (id,on) -> if (id in installed) SourceRegistry.setEnabled(id,on) }
            file.addonOrder?.let { SourceRegistry.reorderAddons(it.map { key -> ids[key] ?: key }.distinct().filter { id -> id in installed }) }
            com.music.bitchord.ui.screens.DirectCatalog.enabled.value = AppSettings.spotifyChoice("preferred")
            com.music.bitchord.ui.screens.DirectCatalog.fallback.value = AppSettings.spotifyChoice("fallback")
            com.music.bitchord.ui.screens.classicPlayer.value = AppSettings.spotifyChoice("classicPlayer")
        }
        Summary(
            months = file.listening.size,
            settings = file.settings.size,
            from = file.versionName,
            at = file.exportedAt,
        )
    }

    /** What an import turned out to contain, for the line shown afterwards. */
    data class Summary(
        val months: Int,
        val settings: Int,
        val from: String,
        val at: String,
    )

    private const val APP_TAG = "bitchord"

    /**
     * Bump when the shape below stops being readable by an older build. A file
     * from a *newer* schema is refused rather than partially read; one from an
     * older schema is read as-is, since every field has a default.
     */
    private const val SCHEMA_VERSION = 1

    @Serializable
    data class BackupFile(
        val app: String = APP_TAG,
        val version: Int = SCHEMA_VERSION,
        /** Which build wrote it — for the reader, not for any logic here. */
        val versionName: String = "",
        val exportedAt: String = "",
        val settings: Map<String, PrefValue> = emptyMap(),
        val listening: List<StoredBucket> = emptyList(),
        val sources: List<SourceConfig>? = null,
        val localLists: String? = null,
        val offlineLists: String? = null,
        val addonOrder: List<String>? = null,
        val addonEnabled: Map<String,Boolean>? = null,
    )

    /** One preference, with the type it has to be restored as. */
    @Serializable
    data class PrefValue(
        val type: String,
        val value: String? = null,
        val values: List<String> = emptyList(),
    ) {
        fun decoded(): Any? = when (type) {
            BOOLEAN -> value?.toBooleanStrictOrNull()
            INT -> value?.toIntOrNull()
            LONG -> value?.toLongOrNull()
            FLOAT -> value?.toFloatOrNull()
            STRING -> value
            STRING_SET -> values.toSet()
            else -> null
        }

        companion object {
            /**
             * Numbers go out as strings on purpose. JSON has one number type and
             * every parser picks its own Kotlin type back off it, which is
             * exactly the ambiguity this whole class exists to remove.
             */
            fun of(value: Any?): PrefValue? = when (value) {
                is Boolean -> PrefValue(BOOLEAN, value.toString())
                is Int -> PrefValue(INT, value.toString())
                is Long -> PrefValue(LONG, value.toString())
                is Float -> PrefValue(FLOAT, value.toString())
                is String -> PrefValue(STRING, value)
                is Set<*> -> PrefValue(STRING_SET, values = value.filterIsInstance<String>())
                else -> null
            }

            private const val BOOLEAN = "bool"
            private const val INT = "int"
            private const val LONG = "long"
            private const val FLOAT = "float"
            private const val STRING = "string"
            private const val STRING_SET = "stringSet"
        }
    }
}
