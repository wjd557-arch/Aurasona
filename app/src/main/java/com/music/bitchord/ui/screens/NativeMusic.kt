package com.music.bitchord.ui.screens

import android.content.Context
import com.music.bitchord.playback.dlna.DlnaOutput
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

// Decode Soloist's PCM pipe into the Android audio output.
internal class AuraAudio {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var closed = false
    @Volatile var wroteAt = 0L
    @Volatile var inputAt = 0L
    private var previousUnderruns=0
    private var lastReport=0L
    private var lastRebuild=-10000L
    private var cushionMs=240
    @Synchronized fun start() { if(!closed && !DlnaOutput.state.value.active) track?.play() }
    @Synchronized fun hold() { if(!closed) track?.pause() }
    @Synchronized fun stop() { if(!closed) track?.let { it.pause(); it.flush() } }
    @Synchronized fun feed(data: ByteBuffer, size: Int, rate: Int, channels: Int, floats: Boolean) {
        if (closed || DlnaOutput.state.value.active) return
        require(rate in 8000..384000 && channels in 1..2 && size in 0..data.capacity())
        inputAt=android.os.SystemClock.elapsedRealtime()
        val encoding = if (floats) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
        val mask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        fun output():AudioTrack = track?.takeIf { it.sampleRate == rate && it.channelCount == channels && it.audioFormat == encoding }
            ?: run {
                track?.release()
                track=null
                val min = AudioTrack.getMinBufferSize(rate,mask,encoding)
                check(min > 0)
                previousUnderruns=0
                val frameBytes=channels*(if(floats) 4 else 2)
                val frames=rate*cushionMs/1000
                AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(encoding).setChannelMask(mask).build())
                    .setBufferSizeInBytes(maxOf(min*3,rate/2*frameBytes)).build().also { it.setBufferSizeInFrames(maxOf(min*3/frameBytes,frames)); track = it }
            }
        var sink=output()
        data.position(0)
        data.limit(size)
        while (!closed && !DlnaOutput.state.value.active && data.hasRemaining()) {
            val result=try {
                if(sink.playState!=AudioTrack.PLAYSTATE_PLAYING) sink.play()
                sink.write(data,data.remaining(),AudioTrack.WRITE_BLOCKING)
            } catch(_:IllegalStateException){AudioTrack.ERROR_INVALID_OPERATION}
            val now=android.os.SystemClock.elapsedRealtime()
            if(closed || DlnaOutput.state.value.active) break
            if(result<=0){
                if(now-lastRebuild<3000L) break
                lastRebuild=now
                android.util.Log.w("AuraSolo","audio output write=$result")
                if(result!=AudioTrack.ERROR_DEAD_OBJECT && result!=AudioTrack.ERROR_INVALID_OPERATION) break
                runCatching {sink.release()}
                track=null
                sink=output()
                continue
            }
            wroteAt=now
            if(now-lastReport>=3000L){
                lastReport=now
                val count=runCatching {sink.underrunCount}.getOrDefault(previousUnderruns)
                val misses=count-previousUnderruns
                previousUnderruns=count
                if(misses>0){
                    if(misses>=2 && cushionMs<480){
                        cushionMs+=80
                        runCatching {sink.setBufferSizeInFrames(maxOf(sink.bufferSizeInFrames,rate*cushionMs/1000))}
                    }
                    android.util.Log.i("AuraSolo","audio underruns=$misses bufferMs=$cushionMs")
                }
            }
        }
    }
    fun release() {
        closed = true
        runCatching { track?.pause() }
        synchronized(this) { track?.release(); track = null }
    }
    fun pump(input: DataInputStream) {
        var rate = 44100
        var channels = 2
        var floats = false
        val header = ByteArray(12)
        var payload = ByteArray(8192)
        while (!closed) {
            input.readFully(header)
            check(String(header,0,4,Charsets.US_ASCII) == "SQPC")
            val length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(8)
            require(length in 0..1048576)
            if (length > payload.size) payload = ByteArray(length)
            input.readFully(payload,0,length)
            val data = ByteBuffer.wrap(payload,0,length).order(ByteOrder.LITTLE_ENDIAN)
            when (header[4].toInt().toChar()) {
                'H' -> { rate = data.int; channels = data.int; floats = length >= 12 && data.int == 2 }
                'A' -> feed(data,length,rate,channels,floats)
                'R' -> start()
                'P' -> hold()
                'F' -> stop()
            }
        }
    }
}

internal object NativeMusic {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate +
        CoroutineExceptionHandler { _,error ->
            if(error is Error) throw error
            android.util.Log.w("AuraSolo","receiver: "+error.javaClass.simpleName)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                SpotifyDeck.failure("Soloist 연결 처리 실패 · "+error.javaClass.simpleName)
            }
        })
    private val lock = Mutex()
    @Volatile private var instance: Process? = null
    @Volatile private var sink: AuraAudio? = null
    private var monitor: Job? = null
    
    private var focus: android.media.AudioFocusRequest? = null
    private fun focusOn(ctx: Context) {
        val manager = ctx.getSystemService(android.media.AudioManager::class.java) ?: return
        val request = focus ?: android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                if(change<0) {
                    transportRevision++
                    if(fields.playing.value || fields.buffering.value) command("pause")
                }
            }.build().also { focus = it }
        if (manager.requestAudioFocus(request) != android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            throw ConnectError("다른 앱에서 오디오를 사용 중이에요.")
    }
    fun forget(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch {
            lock.withLock {
                withContext(Dispatchers.IO) {
                    File(SoloistRuntime.home(app),"data").deleteRecursively()
                    File(SoloistRuntime.home(app),"cache").deleteRecursively()
                }
            }
        }
    }
    @Volatile private var device: String? = null
    private var session = 0L
    private var transportRevision=0L
    private var registrationRetry:Job?=null
    private var networkJob:Job?=null
    private var listener:android.net.ConnectivityManager.NetworkCallback?=null
    private var radioJob:Job?=null
    private fun continueAtEnd(app:Context) {
        val rows=fields.plan.value
        val seed=fields.current.value ?: return
        val clock=fields.clock.value
        val revision=transportRevision
        val elapsed=android.os.SystemClock.elapsedRealtime()-clock.updated
        if(clock.duration<=0L || clock.position+elapsed < clock.duration-1800L ||
            rows.lastOrNull()?.videoId!=seed.videoId || fields.cursor.value!=rows.lastIndex) return
        fun eligible()=wasActive && authenticated && revision==transportRevision &&
            fields.current.value?.videoId==seed.videoId && fields.plan.value===rows &&
            fields.loading.value.isBlank() && !fields.playing.value && !DlnaOutput.state.value.active &&
            repeatMode.value=="off" && !shuffle.value && com.music.bitchord.data.settings.AppSettings.autoplay.value
        radioJob?.cancel()
        radioJob=scope.launch {
            delay(1200)
            if(!eligible()) return@launch
            val seen=rows.mapTo(mutableSetOf()) { it.videoId }
            val more=Recommendations176.radio(seed).filter { seen.add(it.videoId) }.take(20)
            if(eligible() && more.isNotEmpty()) fields.start(app,more,0) {}
        }
    }
    private var wasActive=false
    private var stalled176=false
    private var verify176:Job?=null
    private fun detached176(reason:String) {
        wasActive=false
        clearQueue21()
        linkState.value=reason
        fields.playing.value=false
        fields.buffering.value=false
    }
    private fun republish176(app:Context,manual:Boolean=false){
        if(DlnaOutput.state.value.active || instance?.isAlive!=true || advertisedPort==null) return
        if(!manual && android.os.SystemClock.elapsedRealtime()-lastAdvertised<15000L) return
        registered=false
        advertise(app)
    }
    fun checkOutput176(){
        val app=context ?: return
        val proc=instance ?: return
        if(!proc.isAlive || DlnaOutput.state.value.active || verify176?.isActive==true) return
        val revision=transportRevision
        val start=android.os.SystemClock.elapsedRealtime()
        probe()
        verify176=scope.launch {
            val result=try { withTimeoutOrNull(5000L){JSONObject(spotifyRequest("me/player/devices")).getJSONArray("devices")} }
                catch(e:CancellationException){throw e} catch(_:Exception){null}
            if(instance!==proc || !proc.isAlive || DlnaOutput.state.value.active || revision!=transportRevision ||
                fields.loading.value.isNotBlank() || (sink?.wroteAt ?: 0L)>start) return@launch
            if(result==null){
                if(stalled176) republish176(app)
                return@launch
            }
            val ours=(0 until result.length()).mapNotNull {result.optJSONObject(it)}.firstOrNull {
                it.optString("name")==name(app) && !it.optBoolean("is_restricted")
            }
            if(ours==null || !ours.optBoolean("is_active")){
                if(fields.playing.value && start-(sink?.wroteAt ?: 0L)<3000L) return@launch
                detached176(if(ours==null) "기기 목록에서 찾을 수 없음" else "Spotify 기기 선택 대기")
                if(ours==null) republish176(app)
            } else if(!stalled176 && authenticated){
                wasActive=true
                linkState.value="기기 활성화됨"
            }
        }
    }
    private var stalledSince1751=0L
    private var window1751=0L
    private var bursts1751=0
    private var paused1751=false
    private var lastPosition1751=0L
    private var statusAt1751=0L
    private suspend fun supervise1751(proc:Process,audio:AuraAudio) {
        var song:String?=null
        var rev=-1L
        var since=0L
        var tried=0L
        var warned=false
        var probeAt=0L
        var healthy=0L
        while(instance===proc && proc.isAlive && sink===audio){
            delay(750)
            if(instance!==proc || sink!==audio || !proc.isAlive) return
            val now=android.os.SystemClock.elapsedRealtime()
            val id=fields.current.value?.videoId
            if(authenticated && !DlnaOutput.state.value.active && id!=null && fields.playing.value &&
                audio.wroteAt>0L && now-audio.wroteAt<1000L){
                stalled176=false
                wasActive=true
                linkState.value="오디오 수신 확인"
            }
            val ready=id!=null && authenticated && wasActive && !paused1751 && !DlnaOutput.state.value.active &&
                fields.loading.value.isEmpty() && (fields.playing.value || fields.buffering.value)
            if(!ready || song!=id || rev!=transportRevision){
                song=id;rev=transportRevision;since=now;tried=0L;warned=false;probeAt=0L;healthy=0L
                bursts1751=0;window1751=now;stalledSince1751=0L
                continue
            }
            val age=now-maxOf(since,audio.wroteAt)
            if(age<1200L && fields.playing.value && bursts1751<3){
                if(healthy==0L) healthy=now
                if(now-healthy>20000L){tried=0L;warned=false}
                probeAt=0L
                continue
            }
            healthy=0L
            if(window1751+12000L<now){window1751=now;bursts1751=0}
            if(bursts1751>=3 && probeAt==0L && tried==0L){
                probeAt=now
                android.util.Log.i("AuraSolo","repeated buffering")
                send("get_state")
                continue
            }
            val stuck=if(fields.buffering.value && stalledSince1751>0L) maxOf(age,now-maxOf(since,stalledSince1751)) else age
            if(!recovery1751(stuck,bursts1751,fields.buffering.value) && !(bursts1751>=3 && fields.buffering.value)) continue
            if(tried!=0L){
                if(!warned && now-tried>12000L && age>10000L){
                    fields.playing.value=false
                    warned=true
                    stalled176=true
                    detached176("출력 중단 · 기기 연결 확인 필요")
                    fields.failure("Soloist 출력이 멈췄어요. Spotify 기기 목록에서 Aurasona를 다시 선택해 주세요.")
                    context?.let { republish176(it) }
                    checkOutput176()
                }
                continue
            }
            if(probeAt==0L){
                probeAt=now
                android.util.Log.w("AuraSolo","stall inputAge="+(now-audio.inputAt)+" writeAge="+age+" buffering="+bursts1751)
                send("get_state")
                continue
            }
            if(now-probeAt<1500L) continue
            val clock=fields.clock.value
            if(safeSeek1751(clock.position,clock.duration,wasActive && statusAt1751>=probeAt,
                    lastPosition1751>=probeAt && clock.updated>=probeAt && rev==transportRevision && song==id)){
                tried=now
                android.util.Log.i("AuraSolo","retry current position")
                send("seek","position_ms",clock.position)
                send("get_state")
            } else if(now-probeAt>5500L){
                tried=now
                send("get_state")
            }
        }
    }
    private var lastAdvertised=0L
    private var wifi174:android.net.Network?=null
    private var lastAuthReply=0L
    private var wakeCheck:Job?=null
    private var lastWake=0L
    fun returned1751() {
        wakeCheck?.cancel()
        lastWake=-2000L
        onResume174()
    }
    fun onResume174() {
        if(DlnaOutput.state.value.active) return
        val app=context ?: return
        val proc=instance ?: return
        if(!proc.isAlive || wakeCheck?.isActive==true) return
        val now=android.os.SystemClock.elapsedRealtime()
        if(now-lastWake<1500L) return
        lastWake=now
        wakeCheck=scope.launch {
            probe()
            for(wait in listOf(800L,1700L,3200L,4800L)){
                delay(wait)
                if(instance!==proc || !proc.isAlive || DlnaOutput.state.value.active || authenticated) return@launch
                if(socket!=null) probe()
                if(wait==3200L && !registered && advertisedPort!=null && !loggedIn) reannounce(app)
            }
        }
    }
    private fun procActive174()=context!=null && instance?.isAlive==true
    private fun watchNetwork(app:Context) {
        if(listener!=null) return
        val manager=app.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val callback=object:android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network:android.net.Network) {
                val self=this
                scope.launch {
                    if(listener!==self) return@launch
                    networkJob?.cancel()
                    networkJob=scope.launch net@{
                        val proc=instance ?: return@net
                        val epoch=session
                        for(wait in listOf(550L,1600L,3500L,6500L)) {
                            delay(wait)
                            if(listener!==self || instance!==proc || !proc.isAlive || session!=epoch) return@net
                            val caps=runCatching { manager.getNetworkCapabilities(network) }.getOrNull()
                            if(caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)
                                ConnectAuth.checkSession()
                            if(caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true) {
                                if(wifi174!=null && wifi174!=network && advertisedPort!=null) {
                                    registered=false
                                    advertise(app)
                                }
                                wifi174=network
                            }
                            val previous=lastAuthReply
                            probe()
                            delay(650)
                            if(instance!==proc || session!=epoch || listener!==self) return@net
                            if(authenticated && lastAuthReply>previous) return@net
                            if(!DlnaOutput.state.value.active && !authenticated && caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true &&
                                android.os.SystemClock.elapsedRealtime()-lastAdvertised>9000L) reannounce(app)
                        }
                    }
                }
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback); listener=callback }
    }
    private fun unwatch(app:Context) {
        networkJob?.cancel()
        listener?.let { cb -> runCatching { app.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        listener=null
        wifi174=null
    }
    fun probe() {
        if(DlnaOutput.state.value.active || instance?.isAlive!=true) return
        socket?.send(JSONObject().put("type","command").put("command","get_auth_state").toString())
        if(authenticated) { send("get_state"); refreshQueue() }
    }
    private fun reannounce(app:Context) {
        if(authenticated || instance?.isAlive!=true || advertisedPort==null) return
        registered=false
        setupState.value="기기 다시 등록 중"
        advertise(app)
    }
    fun recover(ctx:Context,restart:Boolean) {
        val app=ctx.applicationContext
        scope.launch {
            try {
                if(restart) fields.close()
                if(!restart && instance?.isAlive==true && advertisedPort!=null) {
                    probe()
                    republish176(app,true)
                } else prepareSolo(app,manual=true)
            } catch(e:CancellationException){throw e}
              catch(e:Exception){ setupState.value=(e as? ConnectError)?.detail ?: "Soloist 연결 확인 실패 · "+e.javaClass.simpleName }
        }
    }
    private var context: Context? = null
    private val fields = SpotifyDeck
    private fun id(ctx: Context): String {
        val prefs = ctx.getSharedPreferences("aura.native", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().replace("-","").also {
            prefs.edit().putString("id",it).apply()
        }
    }
    fun name(ctx: Context) = "Aurasona " + id(ctx).take(6)
    private val localClient by lazy {
        okhttp3.OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
            .followRedirects(false).pingInterval(20, java.util.concurrent.TimeUnit.SECONDS).build()
    }
    @Volatile private var socket: okhttp3.WebSocket? = null
    @Volatile private var authenticated = false
    val linkState = MutableStateFlow("대기 중")
    private var socketJob: Job? = null
    private var artworkJob: Job? = null
    val shuffle = MutableStateFlow(false)
    val repeatMode = MutableStateFlow("off")
    val quality = MutableStateFlow("")
    val nextTracks = MutableStateFlow<List<Song>>(emptyList())
    val pastTracks = MutableStateFlow<List<Song>>(emptyList())
    private val artworkCache=linkedMapOf<String,Song>()
    suspend fun queueArt(song:Song):Song {
        if(!song.videoId.startsWith(DIRECT) || (!song.thumbnailUrl.isNullOrBlank() &&
            song.artist.isNotBlank() && song.title!="Spotify")) return song
        val id=song.videoId.removePrefix(DIRECT)
        if(!id.matches(Regex("[a-zA-Z0-9]{22}"))) return song
        artworkCache[id]?.let { return it }
        return try {
            val resolved=track(JSONObject(spotifyRequest("tracks/"+id)))
            if(artworkCache.size>=120) artworkCache.remove(artworkCache.keys.first())
            artworkCache[id]=resolved
            resolved
        } catch(e:CancellationException) { throw e } catch(_:Exception) { song }
    }
    val previousTitles = MutableStateFlow<List<String>>(emptyList())
    private var setupSync23:Job?=null
    private var queueOwner23:String?=null
    private var webQueue23:String?=null
    private var webUntil23=0L
    fun cancelSetup23() {
        setupSync23?.cancel()
        setupSync23=null
    }
    fun finishSetup23() {
        cancelSetup23()
        val app=context ?: return
        val proc=instance ?: return
        if(DlnaOutput.state.value.active || fields.loading.value.isNotEmpty()) return
        val revision=transportRevision
        val original=fields.current.value?.videoId
        fun valid()=instance===proc && proc.isAlive && revision==transportRevision &&
            !DlnaOutput.state.value.active && ConnectAuth.signed.value &&
            fields.loading.value.isEmpty() && (original==null || fields.current.value?.videoId==original)
        setupSync23=scope.launch {
            if(!valid()) return@launch
            probe()
            for(wait in listOf(250L,750L,1500L)) {
                delay(wait)
                if(!valid()) return@launch
                if(authenticated && wasActive && fields.current.value!=null) break
                probe()
            }
            if(!valid() || !authenticated || !wasActive) return@launch
            val ws=socket ?: return@launch
            if(fields.current.value==null) {
                try {
                    val data=JSONObject(spotifyRequest("me/player"))
                    ensureActive()
                    val output=data.optJSONObject("device") ?: return@launch
                    val item=data.optJSONObject("item") ?: return@launch
                    val ours=device?.takeIf { it.isNotBlank() }
                    if(!valid() || socket!==ws || !authenticated || !wasActive ||
                        !output.optBoolean("is_active") || output.optString("name")!=name(app) ||
                        (ours!=null && output.optString("id")!=ours) || item.optString("type")!="track" ||
                        !item.optString("id").matches(Regex("[a-zA-Z0-9]{22}"))) return@launch
                    if(fields.current.value==null) {
                        fields.observeTrack(track(item))
                        fields.clock.value=SpotifyDeck.Clock(data.optLong("progress_ms").coerceAtLeast(0L),
                            item.optLong("duration_ms").coerceAtLeast(0L))
                        fields.playing.value=data.optBoolean("is_playing")
                    }
                } catch(e:CancellationException){throw e}
                  catch(_:Exception){ /* Playback may still arrive via Soloist. */ }
            }
            if(valid() && socket===ws && authenticated && wasActive && fields.current.value!=null) {
                if(nextTracks.value.isEmpty()) syncQueue21() else refreshQueue()
            }
        }
    }

    private var lastQueueRead21=-15000L
    private var queueRetry21:Job?=null
    private fun clearQueue21() {
        queueRetry21?.cancel()
        queueOwner23=null
        webQueue23=null
        webUntil23=0L
        pastTracks.value=emptyList()
        nextTracks.value=emptyList()
        previousTitles.value=emptyList()
        upcoming.value=emptyList()
    }
    fun refreshQueue() {
        if(authenticated && !DlnaOutput.state.value.active) send("get_queue","limit",50)
    }
    private fun syncQueue21() {
        queueRetry21?.cancel()
        val ws=socket ?: return
        refreshQueue()
        queueRetry21=scope.launch {
            for(wait in listOf(800L,2200L)) {
                delay(wait)
                if(socket!==ws || !authenticated || DlnaOutput.state.value.active || nextTracks.value.isNotEmpty()) return@launch
                refreshQueue()
            }
            delay(600)
            val currentId=fields.current.value?.videoId ?: return@launch
            val operation23=transportRevision
            if(nextTracks.value.isNotEmpty() || !fields.playing.value || !wasActive ||
                !ConnectAuth.signed.value || fields.loading.value.isNotBlank() ||
                (fields.plan.value.size>1 && !shuffle.value)) return@launch
            val now=android.os.SystemClock.elapsedRealtime()
            if(now-lastQueueRead21<15000L) return@launch
            lastQueueRead21=now
            try {
                val response=JSONObject(spotifyRequest("me/player/queue"))
                ensureActive()
                if(ws!==socket || !authenticated || !wasActive || DlnaOutput.state.value.active ||
                    operation23!=transportRevision || fields.loading.value.isNotEmpty() ||
                    fields.current.value?.videoId!=currentId || nextTracks.value.isNotEmpty() ||
                    DIRECT+response.optJSONObject("currently_playing")?.optString("id")!=currentId) return@launch
                val items=response.optJSONArray("queue") ?: return@launch
                val tracks=(0 until items.length()).mapNotNull { i ->
                    val row=items.optJSONObject(i) ?: return@mapNotNull null
                    if(row.optString("type")!="track" || row.isNull("id")) return@mapNotNull null
                    runCatching { track(row) }.getOrNull()
                }
                if(tracks.isNotEmpty()) {
                    webQueue23=currentId
                    webUntil23=android.os.SystemClock.elapsedRealtime()+8000L
                    queueOwner23=currentId
                }
                nextTracks.value=tracks
                upcoming.value=tracks.map { it.title }
            } catch(e:CancellationException){ throw e } catch(_:Exception){ /* Keep native playback. */ }
        }
    }
    val upcoming = MutableStateFlow<List<String>>(emptyList())
    private fun disconnect() {
        cancelSetup23()
        verify176?.cancel()
        stalled176=false
        registrationRetry?.cancel()
        wakeCheck?.cancel()
        networkJob?.cancel()
        lastAuthReply=0L
        wasActive=false
        registered=false
        advertisedPort=null
        advertisedPath=null
        linkState.value = "연결 해제"
        socketJob?.cancel()
        artworkJob?.cancel()
        authenticated = false
        socket?.cancel()
        socket = null
        quality.value = ""
        clearQueue21()
    }
    private fun send(op: String, field: String? = null, value: Any? = null): Boolean {
        if (!authenticated) return false
        val msg = JSONObject().put("type","command").put("command",op)
        if (field != null) msg.put(field,value)
        return socket?.send(msg.toString()) == true
    }
    private fun observe(proc: Process, dir: File, app: Context) {
        socketJob = scope.launch {
            while (isActive && instance === proc && proc.isAlive) {
                val port = withContext(Dispatchers.IO) {
                    runCatching { File(dir,"data/ws.port").readText().trim().toInt() }.getOrNull()
                }
                if (port == null || port !in 1..65535) { delay(200); continue }
                val done = CompletableDeferred<Unit>()
                val listener = object : okhttp3.WebSocketListener() {
                    override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                        if (instance === proc) {
                            linkState.value = "로그인 확인 중"
                            webSocket.send(JSONObject().put("type","command").put("command","get_auth_state").toString())
                        }
                    }
                    override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                        val data = runCatching { JSONObject(text) }.getOrNull() ?: return
                        scope.launch {
                            if (instance === proc && socket === webSocket && proc.isAlive) {
                                try { handleEvent(data, app) }
                                catch(e:CancellationException){throw e}
                                catch(e:Exception){android.util.Log.w("AuraSolo","event: "+e.javaClass.simpleName)}
                            }
                        }
                    }
                    override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) { done.complete(Unit) }
                    override fun onClosing(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                        webSocket.close(1000,null)
                        done.complete(Unit)
                    }
                }
                val ws = localClient.newWebSocket(okhttp3.Request.Builder().url("ws://127.0.0.1:$port").build(),listener)
                socket = ws
                val handshake21=scope.launch {
                    for(wait in listOf(800L,1800L,3500L)) {
                        delay(wait)
                        if(socket!==ws || instance!==proc || authenticated || done.isCompleted) break
                        probe()
                    }
                }
                try { done.await() } finally {
                    handshake21.cancel()
                    if (socket === ws) { socket = null; authenticated = false; linkState.value = "다시 연결 중" }
                    ws.cancel()
                }
                delay(650)
            }
        }
    }
    private fun handleEvent(data: JSONObject, app: Context) {
        val type = data.optString("type")
        when (type) {
            "auth_state" -> {
                if(!data.has("logged_in") || data.isNull("logged_in")) return
                lastAuthReply=android.os.SystemClock.elapsedRealtime()
                val firstLogin21=!authenticated
                authenticated = data.optBoolean("logged_in")
                if(!authenticated || firstLogin21) clearQueue21()
                loggedIn = authenticated
                if(!authenticated) detached176("Spotify 기기 선택 대기")
                else if(!wasActive && !stalled176) linkState.value="로그인 확인됨 · 기기 선택 대기"
                if (authenticated) {
                    if(fields.status.value.contains("수신 시간 초과")) fields.status.value=""
                    setupState.value = "Soloist 로그인 완료 · ${name(app)}"
                    send("get_state")
                    if(firstLogin21) syncQueue21() else refreshQueue()
                } else {
                    fields.playing.value = false
                    fields.buffering.value = false
                    device = null
                    setupState.value = "로그인 대기 · Spotify 기기 목록에서 ${name(app)} 선택"
                }
            }
            "error" -> {
                if (authenticated) fields.failure("Soloist가 명령을 거절했어요. 연결 상태를 확인하세요.")
            }
            "device_changed" -> if (data.has("is_active") && !data.optBoolean("is_active")) {
                detached176("Spotify 기기 선택 대기")
                transportRevision++
                fields.playing.value = false
                fields.buffering.value = false
            }
            "queue_changed", "get_queue" -> {
                if(fields.loading.value.isNotBlank() || !authenticated || DlnaOutput.state.value.active || (data.has("is_active") && !data.optBoolean("is_active"))) return
                fun songs(array:JSONArray):List<Song> {
                    val plan=fields.plan.value.associateBy { it.videoId }
                    return (0 until array.length()).mapNotNull { index ->
                        val row=array.optJSONObject(index) ?: return@mapNotNull null
                        val item=row.optJSONObject("item") ?: row
                        val id=item.optString("uri").substringAfterLast(':')
                        if(!id.matches(Regex("[a-zA-Z0-9]{22}"))) return@mapNotNull null
                        val key=DIRECT+id
                        val d=item.optJSONObject("decorations")
                        val title=d?.optJSONObject("identity")?.optString("name").orEmpty().ifBlank {item.optString("name")}
                        val cover=d?.optJSONObject("visual_identity")?.optJSONArray("cover")?.optJSONObject(0)?.optString("url")?.takeIf { it.startsWith("https://") }
                        val artist=d?.optJSONArray("creators")?.optJSONObject(0)?.optJSONObject("entity")?.optJSONObject("decorations")?.optJSONObject("identity")?.optString("name").orEmpty()
                        plan[key] ?: artworkCache[id] ?: Song(key,title.ifBlank { "Spotify" },artist,cover)
                    }
                }
                data.optJSONArray("previous")?.let {
                    pastTracks.value=songs(it).take(25).reversed()
                    previousTitles.value=pastTracks.value.map { track -> track.title }
                }
                (soloQueueArray { key -> data.optJSONArray(key) } ?: data.optJSONArray("queue"))?.let {
                    val received=songs(it)
                    val owner=fields.current.value?.videoId
                    if(received.isEmpty() && owner!=null && webQueue23==owner &&
                        android.os.SystemClock.elapsedRealtime()<webUntil23) return@let
                    webQueue23=null
                    queueOwner23=owner
                    nextTracks.value=received
                    upcoming.value=nextTracks.value.map { track -> track.title }
                }
            }
            "playback_state", "state", "get_state", "track_changed", "playback_changed", "position_sync", "options_changed" -> {
                if (!authenticated) return
                data.optJSONObject("options")?.let {
                    shuffle.value = it.optBoolean("shuffle")
                    repeatMode.value = it.optString("repeat","off")
                }
                if(DlnaOutput.state.value.active) {
                    if(data.optBoolean("is_active") && data.optString("status")=="playing") standby174(true)
                    return
                }
                if(data.has("is_active") && !data.optBoolean("is_active")){
                    detached176("Spotify 기기 선택 대기")
                    return
                }
                if(data.optBoolean("is_active") && !stalled176){
                    wasActive=true
                    linkState.value="기기 활성화됨"
                }
                if(!acceptSoloEvent174(fields.current.value!=null,fields.loading.value.isNotBlank(),data.optString("status"),data.has("is_active"),data.optBoolean("is_active"))) return

                val item = data.optJSONObject("item")
                val id = item?.optString("uri")?.substringAfterLast(':')
                if (item != null && id != null && id.matches(Regex("[a-zA-Z0-9]{22}")) && fields.current.value?.videoId != DIRECT + id) {
                    val meta23=item.optJSONObject("decorations")
                    val title=meta23?.optJSONObject("identity")?.optString("name").orEmpty().ifBlank { item.optString("name") }
                    val artist=meta23?.optJSONArray("creators")?.optJSONObject(0)?.optJSONObject("entity")
                        ?.optJSONObject("decorations")?.optJSONObject("identity")?.optString("name").orEmpty()
                        .ifBlank { item.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty() }
                    val incoming=nextTracks.value.firstOrNull { it.videoId==DIRECT+id }
                    if(queueOwner23!=null && queueOwner23!=DIRECT+id) {
                        val tail=nextTracks.value
                        val advanced=tail.indexOfFirst { it.videoId==DIRECT+id }
                        nextTracks.value=if(advanced>=0) tail.drop(advanced+1) else emptyList()
                        upcoming.value=nextTracks.value.map { it.title }
                    }
                    queueOwner23=DIRECT+id
                    quality.value = ""
                    fields.observeTrack(Song(DIRECT+id,title.ifBlank { incoming?.title ?: "Spotify" },
                        artist.ifBlank { incoming?.artist.orEmpty() },incoming?.thumbnailUrl))
                    if(nextTracks.value.isEmpty()) syncQueue21()
                    fields.clock.value = SpotifyDeck.Clock()
                    artworkJob?.cancel()
                    artworkJob = scope.launch {
                        try {
                            val json = JSONObject(spotifyRequest("tracks/$id"))
                            if (fields.current.value?.videoId == DIRECT+id) {
                                fields.current.value = track(json)
                                fields.clock.value = fields.clock.value.copy(duration=json.optLong("duration_ms").takeIf { it>0L } ?: fields.clock.value.duration.coerceAtLeast(0L))
                            }
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Audio is independent of artwork. */ }
                    }
                }
                data.optJSONObject("audio_quality")?.let {
                    quality.value = when (it.optString("tier")) {
                        "lossless" -> "Lossless" + (it.optInt("source_bit_depth").takeIf { bits -> bits > 0 }?.let { bits -> " · $bits bit" } ?: "")
                        "very_high" -> "매우 높음"
                        "high" -> "높음"
                        "normal" -> "일반"
                        "low" -> "낮음"
                        else -> ""
                    }
                }
                if (data.has("status")) {
                    val paused1751Before=paused1751
                    val playback = data.optString("status")
                    if(playback=="paused" && fields.playing.value) transportRevision++
                    val tick=android.os.SystemClock.elapsedRealtime()
                    if(playback=="buffering" && !fields.buffering.value){
                        stalledSince1751=tick
                        bursts1751++
                    }
                    if(playback=="playing" && !fields.playing.value) paused1751=false
                    if(playback=="paused" || playback=="stopped") paused1751=true
                    if(data.optBoolean("is_active") && (playback=="playing" || playback=="buffering")) statusAt1751=tick
                    fields.buffering.value = playback == "buffering"
                    val startingNow=playback=="playing" && !fields.playing.value
                    val finished=playback=="stopped" && fields.playing.value && !paused1751Before
                    fields.playing.value = playback == "playing"
                    if(finished) continueAtEnd(app)
                    if(startingNow) {
                        SoloPlaybackService.request(app)
                        if(nextTracks.value.isEmpty()) syncQueue21()
                    }
                }
                val duration = item?.optJSONObject("decorations")?.optJSONObject("playback")?.optLong("duration_ms") ?: 0L
                data.optJSONObject("position")?.let {
                    if(it.optLong("position_ms",-1L)>=0L && id!=null && fields.current.value?.videoId==DIRECT+id)
                        lastPosition1751=android.os.SystemClock.elapsedRealtime()
                    fields.clock.value = SpotifyDeck.Clock(it.optLong("position_ms").coerceAtLeast(0L), duration.takeIf { ms -> ms > 0 } ?: fields.clock.value.duration.coerceAtLeast(0L))
                }
            }
        }
    }
    private var lastPause174=-10000L
    fun standby174(ownsPlayback:Boolean) {
        cancelSetup23()
        clearQueue21()
        wakeCheck?.cancel()
        transportRevision++
        monitor?.cancel()
        artworkJob?.cancel()
        val now=android.os.SystemClock.elapsedRealtime()
        if((ownsPlayback || wasActive) && now-lastPause174>1200L) {
            lastPause174=now
            if(authenticated) send("pause") else if(device!=null) command("pause")
        }
        wasActive=false
        linkState.value="DLNA 출력 중"
        val app=context ?: return
        focus?.let { request ->
            runCatching { app.getSystemService(android.media.AudioManager::class.java)?.abandonAudioFocusRequest(request) }
        }
        focus=null
        val old=sink
        if(old!=null) scope.launch(Dispatchers.IO) { if(DlnaOutput.state.value.active && old===sink) runCatching {old.stop()} }
    }
    fun close() {
        disconnect()
        session++
        monitor?.cancel()
        device = null
        
        val ctx = context ?: return
        unwatch(ctx)
        focus?.let { ctx.getSystemService(android.media.AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        focus = null
        context = null
        scope.launch {
            lock.withLock {
                withContext(Dispatchers.IO + NonCancellable) {
                    runCatching { ZeroConf.withdraw(ctx) }
                    val old = instance
                    instance = null
                    loggedIn = false
                    setupState.value = ""
                    runCatching { old?.destroyForcibly()?.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) }
                    sink?.release()
                    sink = null
                }
            }
        }
    }
    private fun track(t: JSONObject): Song {
        val artists = t.optJSONArray("artists") ?: JSONArray()
        val album = t.optJSONObject("album")
        return Song(DIRECT + t.getString("id"),t.getString("name"),
            (0 until artists.length()).joinToString(", ") { artists.getJSONObject(it).optString("name") },
            album?.optJSONArray("images")?.optJSONObject(0)?.optString("url"),albumName = album?.optString("name"))
    }
    val setupState = MutableStateFlow("")
    @Volatile private var loggedIn = false
    @Volatile private var advertisedPort:Int?=null
    @Volatile private var advertisedPath:String?=null
    @Volatile private var registered=false
    @Volatile private var expired=false
    @Synchronized private fun advertise(app:Context) {
        val port=advertisedPort ?: return
        val path=advertisedPath ?: return
        val proc=instance ?: return
        if(registered || !proc.isAlive) return
        registered=true
        lastAdvertised=android.os.SystemClock.elapsedRealtime()
        ZeroConf.announce(app,port,path) { message ->
            if(proc===instance && proc.isAlive) {
                if(message.contains("실패") || message.contains("없어요")) registered=false
                if(!loggedIn) setupState.value=message
            }
        }
    }
    suspend fun prepareSolo(ctx: Context, manual: Boolean = false) {
        val app = ctx.applicationContext
        context = app
        fields.watchOutput174()
        lock.withLock {
            if (instance?.isAlive == true) {
                if (authenticated) return
                if (manual && (socket!=null || advertisedPort!=null)) {
                    socket?.send(JSONObject().put("type","command").put("command","get_auth_state").toString())
                    if(!loggedIn) advertise(app)
                    return
                }
                if (!manual) {
                    socket?.send(JSONObject().put("type","command").put("command","get_auth_state").toString())
                    repeat(10) { if(authenticated) return; delay(200) }
                    if(authenticated || socket!=null || advertisedPort!=null || socketJob?.isActive==true) {
                        if(!authenticated && !registered && advertisedPort!=null) advertise(app)
                        return
                    }
                }
                disconnect()
                val old = instance
                instance = null
                ZeroConf.withdraw(app)
                withContext(Dispatchers.IO + NonCancellable) {
                    runCatching { old?.destroyForcibly()?.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) }
                    sink?.release()
                    sink = null
                }
            }
            loggedIn = false
            advertisedPort=null
            advertisedPath=null
            registered=false
            setupState.value = "Soloist 설치 확인 중"
            device = null
            if (!SoloistRuntime.isSupported(app)) throw ConnectError("Soloist는 ARM64 기기가 필요해요.")
            val key = AppSettings.soloistKey()
            if (key.isBlank()) throw ConnectError("Spotify 연동에서 Soloist 키를 먼저 등록하세요.")
            withContext(Dispatchers.IO) {
                SoloistDownload.fetch(app, force = expired)
                expired=false
                if (!SoloistRuntime.binary(app).isFile) throw ConnectError("Soloist 다운로드 실패")
                setupState.value = "다운로드 확인됨 · 실행 환경 준비 중"
                val dir = SoloistRuntime.install(app)
                SoloistRuntime.writeResolver(app,dir)
                val requested = app.getSharedPreferences("auraPlayback",Context.MODE_PRIVATE).getInt("tier",5)
                SoloistRuntime.writeQuality(dir,requested.coerceIn(2,5))
                val pipe = File(app.cacheDir,"aurasona-pcm")
                pipe.delete()
                android.system.Os.mkfifo(pipe.path,384)
                val builder = ProcessBuilder(SoloistRuntime.command(app,dir) + listOf("-n", name(app),
                    "-D",File(dir,"data").path,"-C",File(dir,"cache").path,"-z","128","-i","100","-w","127.0.0.1:0","-v","-k",key))
                    .directory(dir).redirectErrorStream(true)
                SoloistRuntime.environment(app,dir,builder.environment())
                builder.environment()["SQUARE_PCM_FIFO"] = pipe.path
                setupState.value = "Soloist 실행 중"
                File(dir,"data/ws.port").delete()
                val proc = builder.start()
                instance = proc
                scope.launch {
                    if(instance!==proc) return@launch
                    watchNetwork(app)
                    registrationRetry?.cancel()
                    registrationRetry=scope.launch {
                        for(wait in listOf(10000L,25000L,60000L,120000L)){
                            delay(wait)
                            if(instance!==proc || !proc.isAlive) break
                            if(!DlnaOutput.state.value.active && !authenticated && !loggedIn) { probe(); delay(800); if(!DlnaOutput.state.value.active && !authenticated && instance===proc && !registered) reannounce(app) }
                        }
                    }
                }
                observe(proc,dir,app)
                setupState.value = "실행 요청 완료 · 기기 등록 대기 중"
                scope.launch {
                    delay(12000)
                    if (proc === instance && proc.isAlive && !loggedIn &&
                        setupState.value == "실행 요청 완료 · 기기 등록 대기 중") {
                        setupState.value = "Soloist 실행 중 · 기기 등록 신호가 없어요. 다운로드 및 실행을 다시 눌러 주세요."
                    }
                }
                val audio = AuraAudio()
                sink = audio
                scope.launch { supervise1751(proc,audio) }
                scope.launch(Dispatchers.IO) {
                    try { DataInputStream(BufferedInputStream(FileInputStream(pipe))).use(audio::pump) }
                    catch (_: Exception) { if (proc.isAlive) proc.destroy() }
                    finally { audio.release() }
                }
                scope.launch(Dispatchers.IO) {
                    try {
                    // Parse the unformatted service announcement below.
                    val devicePattern = Regex("device_id=([0-9a-f-]{8,})")
                    proc.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            if (proc !== instance) return@forEach
                            devicePattern.find(line)?.let { device = it.groupValues[1] }
                            if (line.contains("logged in as ")) {
                                loggedIn = true
                                setupState.value = "Soloist 계정 연결 완료 · ${name(app)}"
                            }
                            soloService(line)?.let { (port, path) ->
                            if(proc===instance && proc.isAlive) {
                                if(advertisedPort!=port || advertisedPath!=path) registered=false
                                advertisedPort=port
                                advertisedPath=path
                                advertise(app)
                            }
                        } }
                    }
                    } catch (_: java.io.IOException) {
                        // Closing the process can close stdout while readLine is suspended.
                    }
                    val exit = proc.waitFor()
                    withContext(Dispatchers.Main.immediate) {
                    if (instance === proc) {
                        authenticated=false
                        wasActive=false
                        scope.launch {
                            if(instance===proc && !proc.isAlive) {
                                unwatch(app)
                                SoloPlaybackService.finish(app)
                            }
                        }
                        fields.playing.value = false
                        loggedIn = false
                        device = null
                        runCatching { ZeroConf.withdraw(app) }
                        expired=exit==10
                        registered=false
                        linkState.value = "실행 종료 ($exit)"
                        fields.buffering.value = false
                        setupState.value = if (exit == 10) "Soloist 만료 · 연결 확인을 다시 눌러 주세요." else "Soloist 실행 종료 ($exit)"
                    }
                    }
                }
            }
        }
    }
    private suspend fun soloDevice(app: Context): String? {
        prepareSolo(app)
        repeat(150) { attempt ->
            if (attempt == 20 && socket != null && !authenticated) fields.stage = "Spotify 기기 연결 대기 · " + name(app)
            if (instance?.isAlive != true) throw ConnectError(setupState.value)
            if(attempt==55 && !authenticated && !registered && advertisedPort!=null) advertise(app)
            if (authenticated) return null
            if (attempt == 8 || attempt == 25 || attempt == 55 || attempt == 100) {
                socket?.send(JSONObject().put("type","command").put("command","get_auth_state").toString())
            }
            delay(100)
        }
        if (!loggedIn && socket != null) throw ConnectError("Spotify 앱에서 ${name(app)}을 선택해 주세요.")
        if (authenticated) return null
        fields.stage = "Spotify Connect 기기 조회"
        val devices = JSONObject(spotifyRequest("me/player/devices")).getJSONArray("devices")
        val found = (0 until devices.length()).map { devices.getJSONObject(it) }.firstOrNull {
            it.optString("name") == name(app) && !it.isNull("id") && !it.optBoolean("is_restricted")
        } ?: throw ConnectError("Spotify 앱의 기기 목록에서 ${name(app)}에 먼저 연결하세요.")
        return found.getString("id").also { device = it; loggedIn = true; setupState.value = "Spotify 기기 연결 확인 · ${name(app)}" }
    }
    suspend fun start(ctx: Context, list: List<String>, playlist: String?,album:String?=null,albumOffset:Int=0,jumpInPlaylist:Boolean=false):Boolean {
        context = ctx
        val generation = session
        paused1751=false
        cancelSetup23()
        val operation=++transportRevision

        
        fields.stage = "오디오 출력 권한"
        monitor?.cancel()
        fields.stage = "Soloist 기기 연결"
        val id = soloDevice(ctx)
        // Login alone does not mean the local Connect receiver owns playback.
        if(id == null && !wasActive) {
            val ws=socket
            try {
                withTimeoutOrNull(4500L) {
                    val devices=JSONObject(spotifyRequest("me/player/devices")).getJSONArray("devices")
                    val ours=(0 until devices.length()).mapNotNull { devices.optJSONObject(it) }
                        .singleOrNull { it.optString("name")==name(ctx) && !it.optBoolean("is_restricted") &&
                            !it.isNull("id") && it.optString("id").isNotBlank() }
                    ensureActive()
                    if(ours!=null && !ours.optBoolean("is_active") && ws===socket && authenticated &&
                        operation==transportRevision && !DlnaOutput.state.value.active) {
                        val body=JSONObject().put("device_ids",JSONArray().put(ours.getString("id"))).put("play",false)
                        spotifyRequest("me/player","PUT",body.toString())
                        send("get_state")
                        repeat(10) { if(wasActive) return@withTimeoutOrNull; delay(100) }
                    }
                }
            } catch(e: CancellationException) { throw e }
              catch(_: Exception) { /* Local URI playback can still activate the receiver. */ }
        }
        currentCoroutineContext().ensureActive()
        if(DlnaOutput.state.value.active) throw ConnectError("DLNA 출력 중에는 기본 소스로 재생해요.")
        fields.stage = "Soloist 재생 요청"
        focusOn(ctx)
        val started = android.os.SystemClock.elapsedRealtime()
        val expectedId = if (jumpInPlaylist) DIRECT+list[albumOffset].substringAfterLast(':')
            else if (playlist == null) DIRECT + list.first().substringAfterLast(':') else null
        clearQueue21()
        if(jumpInPlaylist && playlist!=null) {
            val devices=JSONObject(spotifyRequest("me/player/devices")).getJSONArray("devices")
            val target=(0 until devices.length()).mapNotNull { devices.optJSONObject(it) }
                .singleOrNull { it.optString("name")==name(ctx) && it.optBoolean("is_active") &&
                    !it.optBoolean("is_restricted") && !it.isNull("id") }
                ?: throw ConnectError("Aurasona 기기 연결을 확인하세요.")
            currentCoroutineContext().ensureActive()
            if(DlnaOutput.state.value.active || generation!=session) throw ConnectError("출력 기기가 변경됐어요.")
            val body=JSONObject().put("context_uri","spotify:playlist:$playlist")
                .put("offset",JSONObject().put("uri",list[albumOffset]))
            spotifyRequest("me/player/play?device_id="+Uri.encode(target.getString("id")),"PUT",body.toString())
        } else if (id == null) {
            if (playlist==null && (album!=null || list.size>1) && shuffle.value) send("set_shuffle","enabled",false)
            val uri = album?.takeIf {albumOffset==0}?.let { "spotify:album:$it" } ?: playlist?.let { "spotify:playlist:$it" } ?: list.first()
            if (!send("play","uri",uri)) throw ConnectError("Soloist 연결이 끊어졌어요.")
        } else {
            val body = if (album != null) JSONObject().put("context_uri","spotify:album:$album").put("offset",JSONObject().put("position",albumOffset))
                else if (playlist != null) JSONObject().put("context_uri","spotify:playlist:$playlist")
                else JSONObject().put("uris", JSONArray(list.take(50)))
            spotifyRequest("me/player/play?device_id=" + Uri.encode(id),"PUT",body.toString())
            monitor = scope.launch {
                delay(900)
                while (isActive && session == generation) {
                    try {
                        val result = spotifyRequest("me/player")
                        if (result.isNotEmpty()) {
                            val data = JSONObject(result)
                            if (data.optJSONObject("device")?.optString("id") != id) {
                                fields.playing.value = false
                                device = null
                                break
                            }
                            data.optJSONObject("item")?.let {
                                fields.observeTrack(track(it))
                                fields.playing.value = data.optBoolean("is_playing")
                                fields.clock.value = SpotifyDeck.Clock(data.optLong("progress_ms").coerceAtLeast(0L),it.optLong("duration_ms").coerceAtLeast(0L))
                            }
                        }
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { fields.failure((e as? ConnectError)?.detail ?: "Soloist 상태 확인 실패"); break }
                    delay(if (fields.playing.value) 6000 else 15000)
                }
            }
        }
        fields.stage = "오디오 버퍼링"
        var retried=false
        var refreshed=false
        val received = withTimeoutOrNull(34000L) {
            while (true) {
                ensureActive()
                if (generation != session || instance?.isAlive != true) throw ConnectError("Soloist 실행이 종료됐어요.")
                val actual = fields.current.value?.videoId
                val elapsed=android.os.SystemClock.elapsedRealtime()-started
                if(!refreshed && elapsed>6500L){refreshed=true;probe()}
                if(!retried && elapsed>=13000L && canRetrySoloAudio(
                        authenticated && wasActive, operation==transportRevision,
                        expectedId,actual,fields.playing.value,(sink?.wroteAt ?: 0L)>started)) {
                    retried=true
                    fields.stage="오디오 수신 재확인"
                    send("play")
                    send("get_state")
                }
                val inContext = playlist==null || matchesMixTrack(list, actual)
                if (inContext && soloReady(expectedId, actual, fields.playing.value, sink?.wroteAt ?: 0L, started)) break
                delay(100)
            }
            true
        }
        if (received != true) {
            monitor?.cancel()
            if(!DlnaOutput.state.value.active && generation==session && operation==transportRevision && (sink?.wroteAt ?: 0L)<=started){
                stalled176=true
                detached176("오디오 수신 시간 초과")
                republish176(ctx.applicationContext)
            }
            throw ConnectError(if ((sink?.wroteAt ?: 0L) <= started) "오디오 수신 시간 초과 · Spotify 앱에서 " + name(ctx) + " 연결을 확인하세요."
                else "재생 곡 상태 확인 시간 초과 · Spotify 연결을 확인하세요.")
        }
        if(playlist!=null) clearQueue21()
        stalled176=false
        wasActive=true
        linkState.value = "오디오 수신 확인"
        if (id == null) {
            if(nextTracks.value.isEmpty()) syncQueue21()
            if (playlist == null && (album==null || albumOffset>0) && list.size > 1) {
                monitor = scope.launch {
                    delay(500)
                    for (next in list.drop(1)) {
                        if (session != generation) break
                        if (!send("add_to_queue","uri",next)) {
                            val sent = withTimeoutOrNull(5000L) {
                                while (session == generation && !send("add_to_queue","uri",next)) delay(300)
                                session == generation
                            }
                            if (sent != true) {
                                if (session == generation) fields.failure("다음 곡 예약 실패 · 연결 상태를 확인하세요.")
                                break
                            }
                        }
                        delay(120)
                    }
                    if (session == generation) refreshQueue()
                }
            }
        }
        return id!=null && album==null && playlist==null
    }
    suspend fun append(uri: String) {
        if (send("add_to_queue","uri",uri)) return
        spotifyRequest("me/player/queue?uri="+Uri.encode(uri)+"&device_id="+Uri.encode(device ?: throw ConnectError("다음 곡을 예약할 기기가 없어요.")),"POST")
    }
    fun completeSwitch22(trackId:String,position:Long,resume:Boolean) {
        if(fields.current.value?.videoId!=trackId || DlnaOutput.state.value.active) return
        val length=fields.clock.value.duration
        val seek=position>0L && (length<=0L || position<length)
        if(seek) command("seek",position)
        if(!resume) command("pause")
        else if(seek && authenticated && wasActive && !paused1751) send("play")
    }

    fun command(action: String, position: Long = 0) {
        if(action !in listOf("repeat","shuffle")) transportRevision++
        val paused = !fields.playing.value
        if(stalled176 && paused && action=="togglePlay" && !DlnaOutput.state.value.active){
            context?.let { republish176(it) }
            checkOutput176()
        }
        if(action=="pause" || action=="togglePlay" && !paused) paused1751=true
        if(action=="togglePlay" && paused) paused1751=false
        scope.launch {
            try {
                if (paused && action == "togglePlay") context?.let { SoloPlaybackService.request(it); focusOn(it) }
                if (authenticated) {
                    when (action) {
                        "togglePlay" -> send(if (paused) "play" else "pause")
                        "previousTrack" -> send("skip_prev")
                        "nextTrack" -> send("skip_next")
                        "seek" -> send("seek","position_ms",position)
                        "shuffle" -> send("set_shuffle","enabled",!shuffle.value)
                        "repeat" -> {
                            val mode = repeatMode.value
                            send("set_repeat_track","enabled",false)
                            send("set_repeat_context","enabled",mode == "off")
                            if (mode == "context") send("set_repeat_track","enabled",true)
                        }
                        else -> send("pause")
                    }
                    return@launch
                }
                if (action == "shuffle" || action == "repeat") throw ConnectError("Soloist 로컬 연결이 필요해요.")
                val id = device ?: throw ConnectError("Soloist에 다시 연결하세요.")
                val path = when (action) {
                    "togglePlay" -> if (paused) "play" else "pause"
                    "previousTrack" -> "previous"
                    "nextTrack" -> "next"
                    "seek" -> "seek"
                    else -> "pause"
                }
                spotifyRequest("me/player/$path?device_id="+Uri.encode(id)+
                    (if (path == "seek") "&position_ms=$position" else ""),
                    if (path in listOf("next","previous")) "POST" else "PUT")
                if (path == "play" || path == "pause") fields.playing.value = path == "play"
                if (path == "seek") fields.clock.value = SpotifyDeck.Clock(position, fields.clock.value.duration)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { fields.failure((e as? ConnectError)?.detail ?: "재생 제어 실패") }
        }
    }
}

internal fun recovery1751(stalled:Long,bursts:Int,buffering:Boolean):Boolean =
    stalled>=5000L || (buffering && bursts>=3 && stalled>=1200L)
internal fun safeSeek1751(pos:Long,duration:Long,active:Boolean,same:Boolean):Boolean =
    active && same && pos>=0L && duration>0L && duration-pos>3500L

internal fun acceptSoloEvent174(hasTrack:Boolean,starting:Boolean,status:String,hasActivity:Boolean,active:Boolean):Boolean =
    hasTrack || starting || (status=="playing" && (!hasActivity || active))

internal fun matchesMixTrack(uris:List<String>, actual:String?):Boolean =
    uris.isEmpty() || uris.any { DIRECT+it.substringAfterLast(':')==actual }

internal fun soloReady(target: String?, actual: String?, playing: Boolean, lastWrite: Long, requested: Long): Boolean =
    !actual.isNullOrBlank() && (target == null || target == actual) && playing && lastWrite > requested

private val soloStyle = Regex("""(?:\x1B|\\x1[Bb])\[[0-9;:]*m""")
private val soloAnnouncement = Regex("""ZeroConf service on port ([0-9]+) path (\S+)""")
private val soloPath = Regex("""/[A-Za-z0-9._~/-]*""")
internal fun soloService(raw: String): Pair<Int,String>? {
    val msg = soloStyle.replace(raw, "")
    val match = soloAnnouncement.find(msg) ?: return null
    val port = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val path = match.groupValues[2]
    if (!soloPath.matches(path) || path.startsWith("//")) return null
    return port to path
}

internal fun <T> soloQueueArray(read:(String)->T?):T? = read("upcoming") ?: read("next")

internal fun canRetrySoloAudio(active:Boolean,unchanged:Boolean,target:String?,actual:String?,playing:Boolean,received:Boolean):Boolean =
    active && unchanged && target!=null && target==actual && playing && !received
