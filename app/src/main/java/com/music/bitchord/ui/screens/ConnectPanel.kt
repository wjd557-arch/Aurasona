package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.spotify.*
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.dlna.DlnaOutput
import kotlinx.coroutines.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal fun connectQueue(ids: List<String>, index: Int): List<String> {
    val valid = Regex("[a-zA-Z0-9]{22}")
    if (index !in ids.indices || !valid.matches(ids[index])) return emptyList()
    return ids.asSequence().drop(index).filter(valid::matches).take(50)
        .map { "spotify:track:$it" }.toList()
}

private data class Receiver(val id: String, val name: String)
internal class ConnectError(val detail: String) : Exception(detail)
@Volatile private var waitUntil = 0L
internal fun retrySeconds(value: String?) = value?.toLongOrNull()?.coerceIn(1L, 86400L) ?: 30L
private class AccessRejected:Exception()
internal suspend fun spotifyRequest(action: String, method: String = "GET", body: String? = null): String {
    val first=ConnectAuth.fresh()
    return try { requestWithToken(action,method,body,first) }
    catch(_:AccessRejected) {
        ConnectAuth.rejected(first)
        try { requestWithToken(action,method,body,ConnectAuth.fresh()) }
        catch(_:AccessRejected) { throw ConnectError(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_95)) }
    }
}
private suspend fun requestWithToken(action:String,method:String,body:String?,bearer:String):String {
    val wait = waitUntil - android.os.SystemClock.elapsedRealtime()
    if (wait > 0) throw ConnectError("Spotify 요청 제한 · ${(wait+999)/1000}초 후 다시 시도하세요.")
    return withContext(Dispatchers.IO) {
        val http = URL("https://api.spotify.com/v1/$action").openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 8000
            http.readTimeout = 12000
            http.requestMethod = method
            http.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                http.doOutput = true
                http.setRequestProperty("Content-Type", "application/json")
                http.outputStream.use { it.write(body.toByteArray()) }
            }
            when (val code = http.responseCode) {
                204 -> ""
                in 200..299 -> http.inputStream.bufferedReader().use { it.readText() }
                401 -> throw AccessRejected()
                403 -> throw ConnectError(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_96))
                404 -> throw ConnectError(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_97))
                429 -> {
                    val seconds = retrySeconds(http.getHeaderField("Retry-After"))
                    waitUntil = android.os.SystemClock.elapsedRealtime() + seconds * 1000
                    throw ConnectError("Spotify 요청 제한 · ${seconds}초 후 다시 시도하세요.")
                }
                else -> throw ConnectError("Spotify 응답 오류 ($code)")
            }
        } finally { http.disconnect() }
    }
}

internal fun spotifyMixRank(name: String, owner: String?): Int {
    val label = name.lowercase().trim()
    val personalized = listOf("daily mix", "데일리 믹스", "discover weekly", "새 위클리 추천곡",
        "릴리즈 레이더", "release radar", "daylist", "데이리스트", "on repeat", "repeat rewind",
        "반복 재생", "나의 최애곡", "your top songs").any { label.startsWith(it) }
    val official = owner.equals("Spotify", true)
    return when {
        official && personalized -> 0
        official && ("mix" in label || "믹스" in label) -> 1
        personalized || "믹스" in label || Regex("\\bmix(es)?\\b").containsMatchIn(label) -> 2
        else -> 3
    }
}


internal fun auraWords(raw:String):String =
    java.text.Normalizer.normalize(raw.lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFKD)
        .replace(Regex("""\p{M}+"""),"").replace(Regex("""[^\p{L}\p{N}]+""")," ").trim()

internal fun auraSearchTitle(raw: String, artist: String): String {
    val cleanArtist = artist.replace(Regex("""\s*\([^)]*\)"""), "").trim()
    val title = cleanAuraTitle(raw)
        .replace(Regex("""(?i)\s+(?:ft|feat|featuring)\.?\s+.*$"""), "")
        .replace(Regex("""(?i)\s*[\[(](?:official\s+)?(?:music video|audio|video|mv|lyric video|lyrics|가사|뮤직비디오)(?:\s+(?:hd|4k))?[\])]"""), "")
        .trim()
    return if (title.contains(" - ") && auraWords(title.substringBefore(" - ")) == auraWords(cleanArtist)) {
        title.substringAfter(" - ").trim()
    } else title
}
internal fun auraVersion(raw:String):Set<String> {
    val value=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFKC).lowercase(java.util.Locale.ROOT)
    val synonyms=mapOf("라이브" to "live","실황" to "live","커버" to "cover","리믹스" to "remix",
        "어쿠스틱" to "acoustic","반주" to "instrumental","inst" to "instrumental","가라오케" to "karaoke",
        "remixed" to "remix","sped-up" to "sped up","radio edit" to "radio edit")
    return Regex("""(?<![\p{L}\p{N}])(live|acoustic|remix|remixed|cover|karaoke|instrumental|inst|sped[ -]up|slowed|demo|radio edit|unplugged|nightcore|orchestral(?: version)?|라이브|실황|커버|리믹스|어쿠스틱|반주|가라오케)(?![\p{L}\p{N}])""")
        .findAll(value).map { synonyms[it.value] ?: it.value }.toSet()
}
internal fun artistAlias(name:String):String = when(name.trim()) {
    "강다니엘" -> "KANGDANIEL"
    "블랙핑크" -> "BLACKPINK"
    else -> name
}
internal fun rankRecording(
    song:Song,
    hit:Song,
    artist:String,
    title:String,
    artworkSimilar:Boolean = false,
):Int {
    val other=auraSearchTitle(hit.title,hit.artist)
    if(auraVersion(song.title)!=auraVersion(hit.title)) return -1
    fun key(v:String)=auraWords(v).replace(" ","")
    val exact = key(title) == key(other)
    val titleParts = title.split(Regex("""\s*[,/|]\s*""")).map(::key).filter { it.length >= 2 }
    val otherParts = other.split(Regex("""\s*[,/|]\s*""")).map(::key).filter { it.length >= 2 }
    val partMatch = !exact && (key(other) in titleParts || key(title) in otherParts)
    if(key(title).isBlank()) return -1
    val x=TrackMatcher.targetOf(song).durationSec?.toLong()
    val y=TrackMatcher.targetOf(hit).durationSec?.toLong()
    val delta=if(x!=null && y!=null && x>0 && y>0) kotlin.math.abs(x-y) else null
    val album=!song.albumName.isNullOrBlank() && key(song.albumName.orEmpty())==key(hit.albumName.orEmpty())
    if(song.isrc!=null && hit.isrc!=null) {
        if(!song.isrc.equals(hit.isrc,ignoreCase=true)) return -1
        return if(auraVersion(song.title)==auraVersion(hit.title)) 120 else -1
    }
    if(artist.isBlank()) return if(exact && album && delta!=null && delta<=2 && key(title)!=key(song.albumName.orEmpty())) 58 else -1
    val primary=key(artistAlias(artist))==key(artistAlias(hit.artist.substringBefore(",")))
    if(!primary && !TrackMatcher.sharesArtist(artist,hit.artist)) return -1
    if(delta!=null && delta>12) return -1
    // 기존: if(!exact && (delta==null || delta>2 || (!album && !artworkSimilar))) return -1
    if (!exact && !partMatch && ((delta != null && delta > 2) || (!album && !artworkSimilar))) return -1
    if (partMatch && delta != null && delta > 4) return -1

// 기존: return (if(exact) 50 else 36)+...
    return (when {
        exact -> 50
        partMatch -> 45
        else -> 36
    }) + (if (primary) 20 else 10) + (if (album) 20 else 0) +
            (if (artworkSimilar) 15 else 0) + (if (delta == null) 0 else 13 - delta.toInt()) +
            (if (song.trackNumber != null && song.trackNumber == hit.trackNumber) 3 else 0) +
            (if (song.releaseDate != null && song.releaseDate == hit.releaseDate) 3 else 0)
}

internal fun chooseRecordingMatch(candidates:List<Pair<Song,Int>>):Song? {
    val ranked=candidates.sortedByDescending { it.second }
    return ranked.firstOrNull()?.takeIf { best ->
        best.second>=65 && (ranked.getOrNull(1)?.second?.let { best.second-it>3 } ?: true)
    }?.first
}

internal fun needsArtworkEvidence(song:Song,hit:Song,artist:String,title:String):Boolean {
    if(rankRecording(song,hit,artist,title)>=0) return false
    if(auraVersion(song.title)!=auraVersion(hit.title)) return false
    if(song.isrc!=null && hit.isrc!=null && !song.isrc.equals(hit.isrc,ignoreCase=true)) return false
    fun key(value:String)=auraWords(value).replace(" ","")
    if(key(title)==key(auraSearchTitle(hit.title,hit.artist)) || key(title).isBlank()) return false
    if(artist.isBlank() || (!key(artist).equals(key(hit.artist.substringBefore(","))) &&
            !TrackMatcher.sharesArtist(artist,hit.artist))) return false
    val wanted = TrackMatcher.targetOf(song).durationSec
    val actual = TrackMatcher.targetOf(hit).durationSec
    if (wanted != null && actual != null && kotlin.math.abs(wanted - actual) > 2) return false
    return !song.thumbnailUrl.isNullOrBlank() && !hit.thumbnailUrl.isNullOrBlank()
}

internal object DirectCatalog {
    val enabled = kotlinx.coroutines.flow.MutableStateFlow(AppSettings.spotifyChoice("preferred"))
    val fallback = kotlinx.coroutines.flow.MutableStateFlow(AppSettings.spotifyChoice("fallback"))
    fun prefer(value: Boolean) {
        if (enabled.value == value) return
        AppSettings.spotifyChoice("preferred", value)
        enabled.value = value
        if (!value) SpotifyDeck.close()
    }
    suspend fun match(input: Song): Song? = coroutineScope {
        val song = AuraCatalog.repair(input)
        if (song.videoId.startsWith(DIRECT)) return@coroutineScope song
        AppSettings.mappedTrack(song.videoId)?.let {
            AppSettings.mappedTrack("sp:$it", song.videoId)
            val linked = song.copy(videoId = DIRECT + it)
            com.music.bitchord.data.canvas.CanvasRepository.linkIdentity(song, linked)
            return@coroutineScope linked
        }

        val artist = song.artist
            .removeSuffix(" - Topic")
            .substringBefore(",")
            .substringBefore(" & ")
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .trim()
        val title = auraSearchTitle(song.title, artist)
        val normalizedArtist=java.text.Normalizer.normalize(auraWords(artistAlias(artist)),java.text.Normalizer.Form.NFC)
        val simpleTitle=title.replace(Regex("""(?i)\s*[(](feat|ft|featuring)\.?\s+[^)]*[)]"""),"").trim()
        if (title.isBlank() || (artist.isBlank() && song.albumName.isNullOrBlank())) return@coroutineScope null

        suspend fun searchSpotify(term: String): List<Song> = try {
            val query = URLEncoder.encode(term, "UTF-8")
            val items = JSONObject(spotifyRequest("search?q=$query&type=track&limit=10"))
                .getJSONObject("tracks").getJSONArray("items")
            (0 until items.length()).mapNotNull { i ->
                items.optJSONObject(i)?.let { spotifySong(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ConnectError) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val candidates = linkedMapOf<String, Song>()

        // 1. Fast Path: ISRC(있는 경우) + 기본 제목/아티스트 병렬 검색
        val fastQueries = listOfNotNull(
            song.isrc?.takeIf { it.isNotBlank() }?.let { "isrc:$it" },
            "$title $artist".trim().takeIf { it.isNotBlank() }
        ).distinct()

        fastQueries.map { term -> async { searchSpotify(term) } }
            .awaitAll()
            .flatten()
            .forEach { candidates.putIfAbsent(it.videoId, it) }

        val hasStrongHit = candidates.values.any { rankRecording(song, it, artist, title) >= 85 }

        // 2. Fallback Path: 다국어/불일치 대비 (아티스트+앨범, 아티스트 단독 보장) 병렬 검색
        if (!hasStrongHit) {
            val fallbackQueries = (
                    listOf(
                        "$normalizedArtist $simpleTitle",
                        "track:$simpleTitle artist:$normalizedArtist",
                        listOf(artist, song.albumName).filter { !it.isNullOrBlank() }.joinToString(" "),
                        artist,
                        title
                    ) + TrackMatcher.queries(TrackMatcher.targetOf(song))
                    ).filter { it.isNotBlank() }
                .distinct()
                .filterNot { it in fastQueries }
                .take(4)

            fallbackQueries.map { term -> async { searchSpotify(term) } }
                .awaitAll()
                .flatten()
                .forEach { candidates.putIfAbsent(it.videoId, it) }
        }

        val ranked = candidates.values.mapNotNull { hit ->
            val direct = rankRecording(song, hit, artist, title)
            if (direct >= 0) hit to direct else null
        }.toMutableList()

        // 3. 제목 불일치 후보 상위 4개 병렬 앨범아트 검증
        val translated = candidates.values
            .filter { needsArtworkEvidence(song, it, artist, title) }
            .take(4)

        val artMatches = translated.map { hit ->
            async {
                if (artworkVisuallySimilar(song.thumbnailUrl, hit.thumbnailUrl)) {
                    val score = rankRecording(song, hit, artist, title, artworkSimilar = true)
                    if (score >= 0) hit to score else null
                } else null
            }
        }.awaitAll().filterNotNull()

        ranked += artMatches
        android.util.Log.i(
            "AuraMatch",
            "SP_MATCH in='${song.title}' artist='$artist' clean='$title' dur=${song.durationText} " +
                    "cands=${candidates.size} ranked=${ranked.map { "${it.first.title}(${it.first.durationText})=${it.second}" }} " +
                    "top5=${candidates.values.take(5).map { "${it.title}/${it.artist}(${it.durationText})" }}"
        )

        val best = chooseRecordingMatch(ranked.groupBy { it.first.isrc?.takeIf(String::isNotBlank) ?: it.first.videoId }.values.map { group -> group.maxBy { it.second } }) ?: return@coroutineScope null
        val spId = best.videoId.removePrefix(DIRECT)
        AppSettings.mappedTrack(song.videoId, spId)
        AppSettings.mappedTrack("sp:$spId", song.videoId)
        com.music.bitchord.data.canvas.CanvasRepository.linkIdentity(song, best)
        best
    }
    suspend fun mixes(): List<SpotifyPlaylist> {
        val all = mutableListOf<SpotifyPlaylist>()
        if (ConnectAuth.signed.value) {
            try { all.addAll(playlists()) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        if (!ConnectAuth.signed.value && AppSettings.spotifySpdcToken.value.isNotBlank()) {
            try { all.addAll(SpotifyLibrary.playlists()) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        return all.distinctBy { it.id }.filter { spotifyMixRank(it.name, it.owner) < 3 }
            .sortedBy { spotifyMixRank(it.name, it.owner) }
    }
    private suspend fun pages(path: String, consume: (JSONObject) -> Unit) {
        var offset = 0
        do {
            val page = JSONObject(spotifyRequest("$path?limit=50&offset=$offset"))
            val items = page.getJSONArray("items")
            if (items.length() == 0) break
            for (n in 0 until items.length()) items.optJSONObject(n)?.let(consume)
            offset += items.length()
            if (page.isNull("next")) break
        } while (offset < 10000)
    }
    private fun JSONObject.image() = optJSONArray("images")?.optJSONObject(0)?.optString("url")
    suspend fun playlists(): List<SpotifyPlaylist> {
        val out = mutableListOf(SpotifyPlaylist(SpotifyLibrary.LIKED_ID, "좋아요 표시한 곡", "Spotify", null))
        pages("me/playlists") { row ->
            if (!row.isNull("id")) out += SpotifyPlaylist(row.getString("id"),row.optString("name"),
                row.optJSONObject("owner")?.optString("display_name"),row.image())
        }
        return out.distinctBy { it.id }
    }
    suspend fun tracks(id: String): List<SpotifyTrack> {
        val out = mutableListOf<SpotifyTrack>()
        val path = if (id == SpotifyLibrary.LIKED_ID) "me/tracks" else "playlists/${android.net.Uri.encode(id)}/items"
        pages(path) { row ->
            val track = row.optJSONObject("track") ?: row.optJSONObject("item") ?: return@pages
            if (track.optString("type","track") != "track" || track.isNull("id")) return@pages
            val album = track.optJSONObject("album")
            val artists = track.optJSONArray("artists") ?: JSONArray()
            out += SpotifyTrack(track.getString("id"),track.optString("name"),
                (0 until artists.length()).joinToString(", ") { artists.getJSONObject(it).optString("name") },
                album?.optString("name"),track.optInt("duration_ms"),album?.image())
        }
        return out
    }
}

@Composable
internal fun SpotifyGuide(localTrack: com.music.bitchord.data.model.Song?, localPlaying: Boolean, onReady:(()->Unit)?=null, onStep176:suspend ()->Unit = {}) {
    val busy by ConnectAuth.busy.collectAsState()
    val live by com.music.bitchord.data.NerdStats.current.collectAsState()
    val streaming by SpotifyDeck.playing.collectAsState()
    val track by SpotifyDeck.current.collectAsState()
    val dlna by DlnaOutput.state.collectAsState()
    val provider = localTrack?.let { song ->
        live?.takeIf { it.mediaId == song.videoId }?.sourceName
            ?: com.music.bitchord.data.NerdStats.sourceFor(song.videoId)
    }?.takeIf { it.isNotBlank() }
    val playingNow = when {
        streaming && track != null -> "재생 중 · Spotify 원곡  /  " + track?.title.orEmpty()
        localPlaying && localTrack != null -> "재생 중 · " + (provider ?: "소스 확인 중") +
            (if (dlna.active) " → DLNA" else "") + "  /  " + localTrack.title
        else -> "현재 재생 중인 곡 없음"
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val signed by ConnectAuth.signed.collectAsState()
    val direct by DirectCatalog.enabled.collectAsState()
    val loginNotice by ConnectAuth.notice.collectAsState()
    val issue by ConnectAuth.accountIssue.collectAsState()
    val message=if(busy) loginNotice else issue.ifBlank {loginNotice}
    val info by SpotifyDeck.status.collectAsState()
    var edit by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf(com.music.bitchord.data.settings.AppSettings.directClient()) }
    var copied by remember { mutableStateOf(false) }
    val accent = androidx.compose.ui.graphics.Color(0xff76f3b0)
    val ink = androidx.compose.ui.graphics.Color(0xffeffcf5)
    val green = androidx.compose.ui.graphics.Color(0xff0b332a)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    Surface(Modifier.padding(horizontal=16.dp, vertical=8.dp).fillMaxWidth(), color=green, contentColor=ink, shape=shape) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val korean=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="ko"
            fun guide(ko:String,en:String)=if(korean) ko else en
            var page by androidx.compose.runtime.saveable.rememberSaveable(signed){ mutableStateOf(if(!signed && id.isNotBlank()) 2 else 0) }
            var enteringKey by androidx.compose.runtime.saveable.rememberSaveable(signed,direct){ mutableStateOf(false) }
            var inputKey by androidx.compose.runtime.saveable.rememberSaveable(enteringKey){mutableStateOf(false)}
            val linkStatus by NativeMusic.linkState.collectAsState()
            val linked=!dlna.active && (linkStatus=="기기 활성화됨" || linkStatus=="오디오 수신 확인")
            LaunchedEffect(signed,direct,dlna.active) {
                if(signed && direct && !dlna.active && AppSettings.soloistKey().isNotBlank()) NativeMusic.checkOutput176()
            }
            val configured = signed && AppSettings.soloistKey().isNotBlank()
            val session176 by AppSettings.spotifySpdcToken.collectAsState()
            var personalStep by androidx.compose.runtime.saveable.rememberSaveable(signed){mutableStateOf(signed && session176.isBlank() && !configured)}
            val personalPage=signed && !edit && personalStep
            val progressPage=when {
                !signed || edit -> page+1
                personalPage -> 4
                enteringKey && direct -> 6
                !configured || !direct -> 5
                linked -> 8
                else -> 7
            }
            LaunchedEffect(progressPage,inputKey) { onStep176() }
            Text("SPOTIFY   ·   $progressPage / 8", color=accent, style=MaterialTheme.typography.labelMedium)
            if(progressPage<8) LinearProgressIndicator(progress={progressPage/8f},modifier=Modifier.fillMaxWidth(),color=accent,trackColor=ink.copy(alpha=.15f))
            Text(when {
                personalPage -> guide("개인화 홈 로그인","Personalized home")
                signed && issue.isNotBlank() -> guide("Spotify 계정 확인 필요","Check Spotify account")
                signed && progressPage==6 -> if(inputKey) guide("Soloist API 키 입력","Enter Soloist API key") else guide("Soloist API 키 준비","Get a Soloist API key")
                signed && progressPage==7 -> guide("Spotify에서 기기 선택","Select a device in Spotify")
                signed && progressPage==8 -> com.music.bitchord.auraText12(com.music.bitchord.R.string.connected)
                signed -> guide("Spotify 로그인 정보 저장됨","Spotify login saved")
                busy -> guide("Spotify 연결 중","Connecting to Spotify")
                else -> guide("Spotify 원곡 재생 · 미연결","Connect Spotify")
            }, style=MaterialTheme.typography.headlineSmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color=accent)
            val grantError=message.contains("인증 갱신 실패") || message.contains("인증 만료") || message.contains("Client ID")
            if(issue.isNotBlank() && !grantError && signed && !busy) {
                TextButton({ConnectAuth.checkSession(true)}) {Text(guide("계정 연결 다시 확인","Retry account connection"),color=ink)}
            }
            if (!personalPage && message.isNotBlank() && (progressPage<=5 || grantError || issue.isNotBlank())) Text(if(!korean && issue.isNotBlank() && !grantError && !busy) "Spotify account check failed. Retry when online." else if(!korean && grantError) "Spotify sign-in needs attention. Sign in again to search for tracks." else message, color=accent)
            if(grantError && !busy && !edit) TextButton({page=2;edit=true}) {
                Text(guide("Spotify 다시 로그인","Sign in again"),color=ink)
            }
            if(progressPage==8 && (streaming || localPlaying)) Text(if(!korean && !streaming && !localPlaying) "Nothing playing" else playingNow,style=MaterialTheme.typography.bodyMedium)
            val setup = rememberCoroutineScope()
            var more by androidx.compose.runtime.saveable.rememberSaveable(signed) { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(linkStatus) {
                if(linked && !enteringKey) more=false
            }

            if(personalPage){
                Text(guide("웹 로그인 한 번으로 맞춤 추천과 Spotify Canvas에 사용할 계정을 연결해요.","Connect once for recommendations and Spotify Canvas."),color=ink)
                FeedCheck176(korean)
                if(session176.isBlank()) TextButton({personalStep=false},Modifier.fillMaxWidth()){ Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_14),color=ink) }
                else Button({personalStep=false},Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)){ Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.onboarding_next)) }
                OutlinedButton({edit=true;page=2},Modifier.fillMaxWidth()){Text(guide("이전 · 계정 설정","Back to account"),color=ink)}
            }else{
            if(dlna.active && configured) Text(guide("DLNA 출력 중 · 기본 소스로 재생해요. 휴대폰 출력으로 돌아오면 Soloist를 사용할 수 있어요.","DLNA uses external audio. Return to phone output to use Soloist."),color=ink)
            val setupNote by NativeMusic.setupState.collectAsState()
            var askRestart by remember {mutableStateOf(false)}
            if (!configured && !signed && linked) Text(guide("Soloist 기기 연결됨 · Spotify 계정 로그인 필요","Soloist ready · Sign in to Spotify"),color=ink)
            if (configured && !enteringKey && !edit) {
                Text(if(!korean) (if(!direct) "External playback" else if(linked) "✓ Soloist ready" else "Select your Soloist device") else if (!direct) "기본 소스 사용" else if(linked) "✓ Soloist 기기 연결됨" else "Soloist · $linkStatus",color=accent)
            }
            if(!more && configured && direct && !linked && !edit && !dlna.active && !enteringKey){
                Text(if(korean) "Spotify에서 곡을 재생한 뒤 기기 연결에서 "+NativeMusic.name(ctx)+"을 선택하세요." else "Play a song in Spotify, then choose "+NativeMusic.name(ctx)+" in Connect.",color=ink)
                Text(guide("처음에는 Wi-Fi에 연결하세요. 기기를 한 번 선택하면 연결 중으로 깜빡여도 Aurasona로 돌아와 재생을 눌러 보세요.","Use Wi-Fi for setup. Select Aurasona once, then return here and press Play even if Spotify still says Connecting."),color=ink)
                if(!more && setupNote.isNotEmpty() && !setupNote.contains("로그인 완료") && !setupNote.contains("계정 연결 완료")) Text(setupNote,color=accent)
                    Button({runCatching { ctx.packageManager.getLaunchIntentForPackage("com.spotify.music")?.let { ctx.startActivity(it) } ?: ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("spotify:"))) }.onFailure{android.widget.Toast.makeText(ctx,"Spotify 앱을 열어 주세요.",android.widget.Toast.LENGTH_SHORT).show()}},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)){ Text(if(korean) "Spotify 열기" else "Open Spotify") }
            }
            if(signed && !edit && !enteringKey && onReady!=null && (!direct || linked) && !more){
                Button({onReady.invoke()},Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)){
                    Text(guide("재생 화면 선택","Choose player"))
                }
            }
            if(configured && !edit && !enteringKey) OutlinedButton({more=!more},Modifier.fillMaxWidth()){
                Text(if(more) guide("관리 닫기","Close settings") else guide("연결 관리 및 문제 해결","Manage connection and troubleshoot"),color=ink)
            }
            if(configured && direct && !enteringKey && more && !edit) {
                Text(guide("목록에 Aurasona가 없으면 기기를 다시 등록하세요. 연결이 멈췄다면 Soloist를 재시작하세요.","Register again if missing. Restart Soloist if the connection is stuck."))
                OutlinedButton({NativeMusic.recover(ctx,false)},Modifier.fillMaxWidth()){Text(guide("Spotify에 기기 다시 등록","Register device again"),color=ink)}
                OutlinedButton({askRestart=true},Modifier.fillMaxWidth()){Text(guide("Soloist 재시작","Restart Soloist"),color=ink)}
            }
            if(askRestart) androidx.compose.material3.AlertDialog(onDismissRequest={askRestart=false},
                title={Text(if(korean) "Soloist 재시작" else "Restart Soloist")},
                text={Text(if(korean) "현재 재생이 중단돼요. 저장한 로그인 정보와 API 키는 유지돼요." else "Playback will stop. Your login and API key will be kept.")},
                confirmButton={TextButton({askRestart=false;NativeMusic.recover(ctx,true)}){Text(if(korean) "재시작" else "Restart")}},
                dismissButton={TextButton({askRestart=false}){Text(if(korean) com.music.bitchord.auraText12(com.music.bitchord.R.string.cancel) else "Cancel")}})
            if (signed && !edit && (!configured || more || enteringKey)) {
                if(!enteringKey){
                Text(guide("기본 재생 방식","Playback priority"))
                listOf(true to guide("Spotify 원곡 · Soloist","Spotify first · Soloist"), false to guide("기본 소스 · 애드온 / YouTube Music","External sources · YouTube Music first")).forEach { (value, title) ->
                    OutlinedButton({DirectCatalog.prefer(value)},Modifier.fillMaxWidth(),
                        border=androidx.compose.foundation.BorderStroke(1.dp,if(direct==value) accent else ink.copy(alpha=.4f))){
                        Text((if(direct==value) "✓  " else "")+title,color=if(direct==value) accent else ink)
                    }
                }
                if (direct) {
                    val checks = rememberCoroutineScope()
                    var checking by remember { mutableStateOf(false) }
                    var result by remember { mutableStateOf("") }
                    OutlinedButton(modifier=Modifier.fillMaxWidth(),enabled = !checking, onClick = {
                        checking = true
                        result = "계정 응답 확인 중…"
                        checks.launch {
                            var step = "계정 조회"
                            try {
                                val profile = JSONObject(spotifyRequest("me"))
                                val plan = when (profile.optString("product")) {
                                    "premium" -> "Premium"
                                    "free" -> "Free"
                                    else -> "요금제 미확인"
                                }
                                result = "계정 조회 성공 · $plan"
                                step = "Soloist 기기 조회"
                                val devices = JSONObject(spotifyRequest("me/player/devices")).getJSONArray("devices")
                                val match = (0 until devices.length()).mapNotNull { devices.optJSONObject(it) }
                                    .firstOrNull { it.optString("name") == NativeMusic.name(ctx) }
                                result += when {
                                    match == null -> "\nSpotify 기기 목록에 ${NativeMusic.name(ctx)} 없음"
                                    match.optBoolean("is_restricted") -> "\n기기 발견 · 제어 제한됨"
                                    match.isNull("id") -> "\n기기 발견 · ID 미확인"
                                    else -> "\nSoloist 기기 조회 성공"
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                val detail = (e as? ConnectError)?.detail ?: e.javaClass.simpleName
                                result = (if (step == "계정 조회") "" else "$result\n") + "$step 실패 · $detail"
                            } finally { checking = false }
                        }
                    }) { Text(if (checking) "확인 중…" else guide("Spotify 연결 확인","Check Spotify"), color=accent) }
                    if (result.isNotBlank()) Text(result, color=ink)
                    Button({ enteringKey=true },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)){
                        Text(guide("다음 · Soloist 설정","Next · Set up Soloist")+"  →")
                    }
                }
                } else if(direct) {
                    val supported = remember { SoloistRuntime.isSupported(ctx) }
                    if (!supported) Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_91))
                    if (supported) {

                        var key by remember { mutableStateOf("") }
                        var busySetup by remember { mutableStateOf(false) }
                        val link = androidx.compose.ui.platform.LocalUriHandler.current
                        if(!inputKey){
                        Text(guide("Spotify 개발자 대시보드에서 Soloist API 키를 발급받으세요. Client ID와 다른 키예요.","Generate a Soloist API key in the developer dashboard. This is separate from your Client ID."))
                        Button({ runCatching { link.openUri("https://developer.spotify.com/dashboard/soloist") }.onFailure { android.widget.Toast.makeText(ctx,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_90),android.widget.Toast.LENGTH_SHORT).show() } },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)) { Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_13)) }
                        OutlinedButton({inputKey=true},Modifier.fillMaxWidth()){Text(guide("키를 준비했어요 · 다음","Key ready · Next"),color=ink)}
                        } else {
                        Text(guide("복사한 Soloist API 키를 붙여넣으세요.","Paste your Soloist API key."))
                        val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                        OutlinedTextField(value=key, onValueChange={ key=it.trim() },singleLine=true,
                            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Done),
                            keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={keyboard?.hide()}),
                            modifier=Modifier.fillMaxWidth(),
                            colors=OutlinedTextFieldDefaults.colors(focusedTextColor=ink,unfocusedTextColor=ink,
                                focusedContainerColor=ink.copy(alpha=.12f),unfocusedContainerColor=ink.copy(alpha=.08f),
                                focusedBorderColor=accent,unfocusedBorderColor=ink.copy(alpha=.65f),cursorColor=accent),
                            visualTransformation=PasswordVisualTransformation(),
                            label={ Text(if(AppSettings.soloistKey().isBlank()) guide("Soloist API 키","Soloist API key") else guide("저장된 키 사용 중","Using saved key"),color=ink) })
                        Button(modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green),enabled=!busySetup && (key.isNotBlank() || AppSettings.soloistKey().isNotBlank()),
                            onClick={
                                keyboard?.hide()
                                busySetup = true
                                more = false
                                if (key.isNotBlank() && key.trim()!=AppSettings.soloistKey()) {
                                    SpotifyDeck.close()
                                    AppSettings.saveSoloistKey(key.trim())
                                    key = ""
                                }
                                setup.launch {
                                    try {
                                        SpotifyDeck.status.value = ""
                                        NativeMusic.prepareSolo(ctx, manual = true)
                                        enteringKey=false
                                    } catch (e: CancellationException) { throw e } catch (e: Exception) { NativeMusic.setupState.value = (e as? ConnectError)?.detail ?: "${NativeMusic.setupState.value} 실패 · ${e.javaClass.simpleName}" } finally { busySetup = false }
                                }
                            }) { Text(if(busySetup) guide("준비 중…","Preparing…") else if(SoloistRuntime.binary(ctx).isFile) guide("Soloist 연결 확인","Check Soloist") else guide("Soloist 다운로드 및 실행","Download and start Soloist")) }
                        val progress by SoloistDownload.progress.collectAsState()
                        val state by NativeMusic.setupState.collectAsState()
                        when (val step = progress) {
                            is SoloistDownload.Progress.Running -> Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_92) + (step.fraction?.let { "${(it * 100).toInt()}%" } ?: "…"))
                            is SoloistDownload.Progress.Failed -> Text("다운로드 실패 · " + (Regex("HTTP [0-9]{3}").find(step.message)?.value ?: "네트워크 또는 파일 확인 필요"))
                            else -> Text(if (SoloistRuntime.binary(ctx).isFile) guide("Soloist 다운로드 완료","Soloist downloaded") else guide("Soloist 미설치","Soloist not installed"))
                        }
                        if (state.isNotBlank()) Text(state, color=accent)
                        val connection by NativeMusic.linkState.collectAsState()
                    Text(("Soloist · " + connection), color=accent)
                    if (info.isNotBlank()) Text(info,style=MaterialTheme.typography.bodySmall)

                        }
                    }
                    OutlinedButton({if(inputKey) inputKey=false else enteringKey=false},Modifier.fillMaxWidth()){
                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.back),color=ink)
                    }
                    if(inputKey){
                    val fallback by DirectCatalog.fallback.collectAsState()
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Text(guide("매칭 실패 시 기본 소스로 재생","Use external sources if no match is found"), Modifier.weight(1f))
                        Switch(fallback, { AppSettings.spotifyChoice("fallback", it); DirectCatalog.fallback.value = it })
                    }
                    }
                }
                if (!enteringKey && info.isNotBlank() && !info.startsWith("Spotify ·")) Text(info, color=accent)
                if(!enteringKey) Text(guide("Spotify 우선 재생 시 YouTube Music 곡도 제목과 아티스트로 찾아요. DLNA는 기본 소스로 재생해요.","Spotify first also matches YouTube Music tracks. DLNA uses external sources."),style=MaterialTheme.typography.bodySmall)
                if(!enteringKey) {
                    HorizontalDivider(color=ink.copy(alpha=.18f))
                    OutlinedButton({personalStep=true},Modifier.fillMaxWidth()){Text(guide("웹 계정 관리 · 홈 및 Canvas","Web account · Home and Canvas"),color=ink)}
                    OutlinedButton({edit=true;page=2},Modifier.fillMaxWidth()){Text(guide("Spotify 계정 인증 변경","Change Spotify sign-in"),color=ink)}
                    var disconnect by remember { mutableStateOf(false) }
                    TextButton({disconnect=true},Modifier.fillMaxWidth()){Text(guide("Spotify 연결 해제","Disconnect Spotify"),color=ink)}
                    if(disconnect) AlertDialog(onDismissRequest={disconnect=false},
                        title={Text(guide("Spotify 연결을 해제할까요?","Disconnect Spotify?"))},
                        text={Text(guide("웹 로그인과 Soloist 키도 삭제돼요.","This also removes the web session and Soloist key."))},
                        confirmButton={TextButton({disconnect=false;edit=false;ConnectAuth.reset();com.music.bitchord.auth.clearSpotifyWebSession();AppSettings.setSpotifySpdcToken("");AppSettings.saveSoloistKey("");NativeMusic.forget(ctx)}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.disconnect))}},
                        dismissButton={TextButton({disconnect=false}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.cancel))}})
                }
            }
            }
            if (!signed || edit) {
                androidx.compose.runtime.key(signed, edit) {
                Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(edit) TextButton({edit=false}) {Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.cancel),color=ink)}
                HorizontalDivider(color=ink.copy(alpha=.18f))
                if(page==0) {
                Text(guide("01   Redirect URI 먼저 복사하기","01   Copy the redirect URI"),color=accent)
                Text(guide("아래 주소를 복사한 뒤 다음 단계에서 사용하세요.","Copy this address for the next step."),style=MaterialTheme.typography.bodySmall)
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text(ConnectAuth.redirect,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                    TextButton({
                        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                            android.content.ClipData.newPlainText("Redirect URI",ConnectAuth.redirect))
                        copied=true
                    }) { Text(if (copied) guide("복사됨","Copied") else guide("복사","Copy"),color=accent) }
                }
                } else if(page==1) {
                Text(guide("02   앱 등록 후 Client ID 챙겨오기","02   Register an app"),color=accent)
                Text(guide("같은 Spotify 계정으로 로그인해 Create app을 선택하세요. 기존 앱이 있다면 Settings를 여세요.","Sign in with the same Spotify account. Choose Create app or open Settings for your existing app."),style=MaterialTheme.typography.bodySmall)
                Text(guide("Redirect URIs에 복사한 주소를 붙여넣고 Add를 누르세요. Web API를 선택하고 Save로 저장하세요.","Paste the redirect URI, select Add, enable Web API and save."),style=MaterialTheme.typography.bodySmall)
                Text(guide("돌아오기 전에 앱 Settings에서 Client ID 32자를 복사하세요. Client Secret은 필요 없어요.","Copy the 32-character Client ID from Settings. You do not need the Client Secret."),color=accent,style=MaterialTheme.typography.bodyMedium)
                Button({ runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://developer.spotify.com/dashboard"))) }.onFailure { android.widget.Toast.makeText(ctx,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_90),android.widget.Toast.LENGTH_SHORT).show() } },
                    modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)) { Text(guide("대시보드 열기  ↗","Open dashboard  ↗")) }
                } else {
                Text(guide("03   Client ID 붙여넣고 로그인","03   Paste the Client ID and sign in"),color=accent)
                Text(guide("동의 후 Aurasona로 돌아오면 연결 결과가 표시돼요.","Approve access and return to Aurasona."),style=MaterialTheme.typography.bodySmall)
                Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                    TextField(id,{ id=it.trim() },label={ Text("Client ID") },singleLine=true,modifier=Modifier.fillMaxWidth())
                }
                Button({ ConnectAuth.begin(ctx,id); edit=false },
                    enabled=!busy && id.matches(Regex("[0-9a-fA-F]{32}")),modifier=Modifier.fillMaxWidth(),
                    colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)) { Text(if (busy) guide("인증 대기 중…","Waiting for approval…") else if (message.isNotBlank()) guide("다시 로그인","Sign in again") else guide("Spotify로 로그인","Sign in with Spotify")) }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    if(page>0) TextButton({page--}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.back),color=ink)} else Spacer(Modifier.width(1.dp))
                    if(page<2) Button({page++},colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=green)){
                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.onboarding_next)+"  →")
                    }
                }
                }
                }
            }
        }
    }
}
