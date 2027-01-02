package com.music.bitchord.ui.screens

import android.app.*
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.MediaMetadata
import com.music.bitchord.R
import android.content.*
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class SoloPlaybackService : Service() {
    private val lifetime = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val channel = "solo_playback"
    private val notificationId = 170126
    private val manager by lazy { getSystemService(NotificationManager::class.java)!! }
    private val media by lazy { MediaSession(this, "Aurasona Soloist") }
    private fun publish() {
        val song = SpotifyDeck.current.value
        val clock = SpotifyDeck.clock.value
        val playing = SpotifyDeck.playing.value
        val busy = SpotifyDeck.buffering.value || SpotifyDeck.loading.value.isNotBlank()
        val state = when {
            busy -> PlaybackState.STATE_BUFFERING
            playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        media.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, song?.title ?: "Aurasona")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song?.artist.orEmpty())
            .putString(MediaMetadata.METADATA_KEY_ART_URI, song?.thumbnailUrl.orEmpty())
            .putLong(MediaMetadata.METADATA_KEY_DURATION, clock.duration).build())
        media.setPlaybackState(PlaybackState.Builder().setActions(
            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP)
            .setState(state, clock.position, if(playing && !busy) 1f else 0f, clock.updated).build())
        media.isActive = song != null || busy
    }
    private fun notification(): Notification {
        val current=SpotifyDeck.current.value
        val ko=resources.configuration.locales[0].language=="ko"
        val title=current?.title ?: "Aurasona · Soloist"
        val artist=current?.artist.orEmpty().ifBlank { "Spotify" }
        val launch=packageManager.getLaunchIntentForPackage(packageName)
        fun action(name:String)=PendingIntent.getService(this,notificationId,
            Intent(this,SoloPlaybackService::class.java).setAction(name),PendingIntent.FLAG_IMMUTABLE)
        val playing=SpotifyDeck.playing.value
        val stop=PendingIntent.getService(this,notificationId,Intent(this,SoloPlaybackService::class.java).setAction("end"),PendingIntent.FLAG_IMMUTABLE)
        val b=Notification.Builder(this,channel).setSmallIcon(R.drawable.ic_notification_logo)
            .setStyle(Notification.MediaStyle().setMediaSession(media.sessionToken).setShowActionsInCompactView(0,1,2))
            .setContentTitle(title).setContentText(artist).setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false)
            .addAction(android.R.drawable.ic_media_previous,if(ko)"이전 곡" else "Previous",action("previousTrack"))
            .addAction(if(playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if(playing) getString(R.string.pause) else getString(R.string.play),action("togglePlay"))
            .addAction(android.R.drawable.ic_media_next,if(ko)"다음 곡" else "Next",action("nextTrack"))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,if(ko) "Soloist 종료" else "Stop Soloist",stop)
        if(launch!=null) {
            val open=PendingIntent.getActivity(this,notificationId,launch,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            media.setSessionActivity(open)
            b.setContentIntent(open)
        }
        return b.build()
    }
    override fun onCreate() {
        super.onCreate()
        try {
        media.setCallback(object: MediaSession.Callback() {
            override fun onPlay() { if (!SpotifyDeck.playing.value) SpotifyDeck.command("togglePlay") }
            override fun onPause() { SpotifyDeck.command("pause") }
            override fun onStop() { SpotifyDeck.close(); stopSelf() }
            override fun onSkipToNext() { SpotifyDeck.command("nextTrack") }
            override fun onSkipToPrevious() { SpotifyDeck.command("previousTrack") }
            override fun onSeekTo(pos: Long) { SpotifyDeck.seek(pos) }
        })
        manager.createNotificationChannel(NotificationChannel(channel,"Aurasona · Soloist",NotificationManager.IMPORTANCE_LOW))
        if(Build.VERSION.SDK_INT>=29) startForeground(notificationId,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(notificationId,notification())
        } catch(e:RuntimeException) {
            android.util.Log.w("AuraSolo","service: "+e.javaClass.simpleName)
            SpotifyDeck.failure("Soloist 백그라운드 실행을 시작할 수 없어요. 앱을 열고 재시도하세요.")
            stopSelf()
            return
        }
        lifetime.launch {
            merge(SpotifyDeck.clock, SpotifyDeck.current, SpotifyDeck.buffering, SpotifyDeck.playing,
                SpotifyDeck.loading).conflate().collect { publish() }
        }
        lifetime.launch {
            combine(SpotifyDeck.playing,SpotifyDeck.loading,SpotifyDeck.buffering,SpotifyDeck.current) { playing,loading,buffering,track ->
                Triple(playing,loading.isNotBlank() || buffering,track?.videoId)
            }.distinctUntilChanged().collectLatest { state ->
                runCatching { manager.notify(notificationId,notification()) }
                if(state.first) {
                    while(kotlinx.coroutines.currentCoroutineContext().isActive) {
                        delay(60000L)
                        if(SpotifyDeck.playing.value) ConnectAuth.checkSession()
                    }
                }
                if(!state.first) {
                    delay(if(state.second) 150000L else 90000L)
                    if(!SpotifyDeck.playing.value) stopSelf()
                }
            }
        }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        when(val action=intent?.action) {
            "end" -> { SpotifyDeck.close(); stopSelf() }
            "togglePlay","nextTrack","previousTrack" -> SpotifyDeck.command(action)
        }
        return START_NOT_STICKY
    }
    override fun onTaskRemoved(rootIntent: Intent?) {
        if(com.music.bitchord.data.settings.AppSettings.stopOnTaskRemoved.value) {
            SpotifyDeck.close()
            stopSelf()
        }
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onDestroy(){ lifetime.cancel(); media.release(); super.onDestroy() }
    companion object {
        fun request(ctx:Context) {
            try { ctx.startForegroundService(Intent(ctx,SoloPlaybackService::class.java)) }
            catch(e:RuntimeException) { android.util.Log.w("AuraSolo","foreground start: "+e.javaClass.simpleName) }
        }
        fun finish(ctx:Context){ ctx.stopService(Intent(ctx,SoloPlaybackService::class.java)) }
    }
}
