package com.music.bitchord.ui.screens

import android.content.Context
import android.widget.Toast
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.dlna.DlnaOutput
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect

internal const val DIRECT = "aurasp:"

internal fun locate175(ids:List<String>,expected:Int,id:String):Int? {
    if(ids.getOrNull(expected)==id) return expected
    return ids.indices.filter {ids[it]==id}.minByOrNull { kotlin.math.abs(it-expected) }
}
internal fun soloPosition(ids:List<String>, cursor:Int, playing:String?):Int {
    if(playing==null) return -1
    if(cursor in ids.indices && ids[cursor]==playing) return cursor
    val forward=(cursor+1).coerceAtLeast(0)
    if(forward in ids.indices && ids[forward]==playing) return forward
    return ids.indices.filter { ids[it]==playing }.minByOrNull { kotlin.math.abs(it-cursor) } ?: -1
}

internal fun soloStep(cursor:Int,size:Int,direction:Int,repeatAll:Boolean):Int? {
    if(cursor !in 0 until size) return null
    val next=cursor+direction
    if(next in 0 until size) return next
    return if(repeatAll) (if(direction>0) 0 else size-1) else null
}

// A Connect transfer belongs to Spotify. Its display snapshot must never be
// appended to the real queue merely because the app became visible.
internal fun queueSnapshot23(now:Song?, planned:List<Song>, cursor:Int, upcoming:List<Song>):Pair<List<Song>,Int> {
    if(now==null) return emptyList<Song>() to -1
    val at=soloPosition(planned.map { it.videoId },cursor,now.videoId)
    if(at>=0 && (planned.size>1 || upcoming.isEmpty())) return planned to at
    return (listOf(now)+upcoming) to 0
}

internal object SpotifyDeck {
    private fun entries176(rows:List<Song>):List<Song> {
        val seen=mutableSetOf<Any>()
        return rows.map { s ->
            val id=s.queueEntryId
            if(id!=null && id.toString().isNotEmpty() && seen.add(id)) s
            else with(com.music.bitchord.playback.QueueCoordinator) {
                s.asQueueEntry(com.music.bitchord.data.model.QueueTier.USER_QUEUE)
            }
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    data class Clock(val position: Long = 0, val duration: Long = 0,
                     val updated: Long = android.os.SystemClock.elapsedRealtime())
    val clock = MutableStateFlow(Clock())
    fun seek(position: Long) {
        val ms = position.coerceIn(0L, clock.value.duration.coerceAtLeast(0L))
        NativeMusic.command("seek",ms)
    }
    private var activePlaylist:String?=null
    val plan = MutableStateFlow<List<Song>>(emptyList())
    val cursor=MutableStateFlow(-1)
    val current = MutableStateFlow<Song?>(null)
    fun observeTrack(song:Song) {
        val old = cursor.value
        val rows = plan.value
        if (loading.value.isBlank() && rows.size > 1 && old == rows.lastIndex &&
            current.value?.videoId == rows[old].videoId && song.videoId != rows[old].videoId &&
            !NativeMusic.shuffle.value && NativeMusic.repeatMode.value == "off" &&
            !com.music.bitchord.data.settings.AppSettings.autoplay.value &&
            rows.none { it.videoId == song.videoId }) {
            NativeMusic.command("pause")
        }
        if(loading.value.isBlank() && current.value?.videoId!=song.videoId) {
            cursor.value=soloPosition(plan.value.map { it.videoId },cursor.value,song.videoId)
        }
        current.value=song
    }
    val playing = MutableStateFlow(false)
    val loading = MutableStateFlow("")
    val buffering = MutableStateFlow(false)
    @Volatile var stage = ""
        set(value) {
            field = value
            if (loading.value.isNotBlank()) loading.value = value
        }
    val status = MutableStateFlow("")
    private var context: Context? = null
    private var watchingOutput:Job?=null
    fun watchOutput174() {
        if(watchingOutput?.isActive==true) return
        watchingOutput=scope.launch {
            var wasDlna=false
            DlnaOutput.state.map { it.active }.distinctUntilChanged().collect { casting ->
                if(casting) parkForDlna174()
                else if(wasDlna) NativeMusic.returned1751()
                wasDlna=casting
            }
        }
    }
    private fun parkForDlna174() {
        val ownsPlayback=current.value!=null || playing.value || loading.value.isNotEmpty() || buffering.value
        cancelPending()
        NativeMusic.standby174(ownsPlayback)
        current.value=null
        clock.value=Clock()
        activePlaylist=null
        plan.value=emptyList()
        cursor.value=-1
        playing.value=false
        status.value=""
    }
    fun leavePlayback() {
        if(DlnaOutput.state.value.active) { parkForDlna174(); return }
        if(current.value!=null || playing.value || loading.value.isNotEmpty() || buffering.value) close()
        else cancelPending()
    }
    fun close() {
        context?.let { SoloPlaybackService.finish(it) }
        loading.value = ""
        buffering.value = false
        job?.cancel()
        NativeMusic.close()
        clock.value = Clock()
        activePlaylist=null
        plan.value = emptyList()
        cursor.value=-1
        current.value = null
        playing.value = false
        status.value = ""
    }
    fun command(name: String) {
        NativeMusic.command(name)
    }
    internal fun failure(message: String) {
        loading.value = ""
        buffering.value = false
        status.value = message
        context?.let { Toast.makeText(it, message, Toast.LENGTH_LONG).show() }
    }
    fun cancelPending() { NativeMusic.cancelSetup23(); job?.cancel(); loading.value = ""; buffering.value = false }

    // A cold receiver can start a context without ever publishing its queue.
    fun startHomeMix21(ctx:Context,id:String,pauseLocal:()->Unit) {
        val previous=job
        previous?.cancel()
        job=scope.launch(start=CoroutineStart.LAZY) {
            previous?.join()
            ensureActive()
            loading.value=com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_100)
            try {
                val rows=try { withTimeoutOrNull(5000L) { homeMixTracks21(id) }.orEmpty() }
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){emptyList()}
                ensureActive()
                if(DlnaOutput.state.value.active || !ConnectAuth.signed.value || !DirectCatalog.enabled.value) return@launch
                job=null
                // Keep the Spotify context. Enqueuing each track manually leaves priority
                // items ahead of the next playlist even after a context switch.
                start(ctx,rows,0,playlist=id,pauseLocal=pauseLocal)
            } finally {
                if(job===currentCoroutineContext()[Job]) loading.value=""
            }
        }
        job?.start()
    }

    fun start(ctx: Context, songs: List<Song>, index: Int, playlist: String? = null,
              first: Song? = null, pauseLocal: () -> Unit) {
        if(index !in songs.indices && playlist==null) return
        val contextId=activePlaylist
        if(playlist==null && contextId!=null && songs===plan.value && !NativeMusic.shuffle.value) {
            startPlan20(ctx,songs,index,contextId,first,pauseLocal)
            return
        }
        if (playlist != null || songs.size < 2 || albumOrders.containsKey(songs.map { it.videoId })) {
            startPlan20(ctx,songs,index,playlist,first,pauseLocal)
            return
        }
        val clean = ArrayList<Song>(songs.size)
        var selected = index
        for ((i, candidate) in songs.withIndex()) {
            val prior = clean.lastOrNull()
            if (prior != null && sameRecording20(prior,candidate)) {
                if (i == index) clean[clean.lastIndex] = candidate
            } else clean.add(candidate)
            if (i == index) selected = clean.lastIndex
        }
        startPlan20(ctx,clean,selected,playlist,first,pauseLocal)
    }

    private fun sameRecording20(a: Song,b: Song): Boolean {
        if (a.queueEntryId != null && b.queueEntryId != null && a.queueEntryId != b.queueEntryId) return false
        if (a.videoId.isNotBlank() && a.videoId == b.videoId) return true
        return !a.isrc.isNullOrBlank() && a.isrc.equals(b.isrc,ignoreCase=true)
    }

    private fun startPlan20(ctx: Context, songs: List<Song>, index: Int, playlist: String?,
                            first: Song?, pauseLocal: () -> Unit) {
        context = ctx.applicationContext
        if (DlnaOutput.state.value.active) {
            failure(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_98))
            return
        }
        val lookup = first != null && songs.drop(index).any { !it.videoId.startsWith(DIRECT) }
        val queue = if(playlist!=null) songs.map { "spotify:track:"+it.videoId.removePrefix(DIRECT) } else if (lookup) listOf("spotify:track:" + requireNotNull(first).videoId.removePrefix(DIRECT))
            else songs.drop(index).chunked(50).flatMap { part ->
                connectQueue(part.map { if(it.videoId.startsWith(DIRECT)) it.videoId.removePrefix(DIRECT) else "" },0)
            }
        if (playlist == null && queue.isEmpty()) { failure(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_99)); return }
        val previous=job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            ensureActive()
            if(DlnaOutput.state.value.active) { parkForDlna174(); return@launch }
            try {
                loading.value = com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_100)
                SoloPlaybackService.request(ctx.applicationContext)
                stage = com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_100)
                status.value = com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_101)
                
                var webList=false
                val started = withTimeoutOrNull(90000L) {
                    val album=if(!lookup && playlist==null) albumOrders[songs.map { it.videoId }] else null
                    webList=NativeMusic.start(ctx.applicationContext, queue, playlist,album,index,playlist!=null && songs===plan.value)
                    true
                }
                if (started != true) throw ConnectError(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_102))
                ensureActive()
                loading.value = ""
                buffering.value = false
                val actualIndex = if(playlist==null) index else
                    soloPosition(songs.map { it.videoId },index,current.value?.videoId)
                activePlaylist=playlist
                cursor.value=actualIndex
                plan.value = if (actualIndex >= 0) entries176(songs.mapIndexed { n,s ->
                    if(n==index && first!=null) first.copy(queueEntryId=s.queueEntryId) else s
                }) else emptyList()
                NativeMusic.refreshQueue()
                stage = com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_103)
                pauseLocal()
                status.value = "Spotify · " + (songs.getOrNull(index)?.title ?: "Mix")
                stage = com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_104)
                if(webList) for(uri in queue.drop(50)) {
                    ensureActive()
                    NativeMusic.append(uri)
                    delay(200)
                }
                if (lookup) {
                    val pending=mutableListOf(requireNotNull(first))
                    var lastSource20=songs[index]
                    val skipped=mutableSetOf<Int>()
                    for ((offset,next) in songs.drop(index+1).withIndex()) {
                        if(pending.size>=3) {
                            val active=current.first { now -> pending.drop(1).any { it.videoId==now?.videoId } }
                            val advanced=pending.indexOfFirst { it.videoId==active?.videoId }
                            repeat(advanced.coerceAtLeast(1)){ pending.removeAt(0) }
                        }
                        val found=try { DirectCatalog.match(next) } catch(e:CancellationException){ throw e }
                            catch(e:Exception){ if(e is ConnectError && e.detail.contains("요청 제한")) throw e else null }
                        val pos=index+offset+1-skipped.size
                        val previousEntry20=lastSource20.queueEntryId
                        val separate20=previousEntry20!=null && next.queueEntryId!=null && previousEntry20!=next.queueEntryId
                        if(found==null || (!separate20 && found.videoId==pending.last().videoId)) {
                            skipped.add(offset)
                            plan.value=plan.value.filterIndexed { i,_-> i!=pos }
                            continue
                        }
                        ensureActive()
                        NativeMusic.append("spotify:track:"+found.videoId.removePrefix(DIRECT))
                        lastSource20=next
                        pending.add(found)
                        plan.value=plan.value.mapIndexed { i,s -> if(i==pos) found.copy(queueEntryId=s.queueEntryId) else s }
                        NativeMusic.refreshQueue()
                    }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (e is ConnectError && e.detail.startsWith("Spotify 요청 제한")) { failure(e.detail); return@launch }
                // Never show raw native exceptions, which can contain request data.
                val kind = when {
                    e is java.net.SocketTimeoutException -> com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_105)
                    e is java.net.UnknownHostException -> com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_106)
                    e is org.json.JSONException -> com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_107)
                    else -> e.javaClass.simpleName
                }
                val detail = (e as? ConnectError)?.detail ?: kind
                failure("$stage 실패 · $detail")
            } catch (_: LinkageError) { failure(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_108)) }
        }
    }
}
