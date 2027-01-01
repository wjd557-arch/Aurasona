package com.music.bitchord.ui.screens

import android.app.*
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
    private fun notification(): Notification {
        val current=SpotifyDeck.current.value
        val ko=resources.configuration.locales[0].language=="ko"
        val title=current?.title ?: "Aurasona · Soloist"
        val artist=current?.artist.orEmpty().ifBlank { "Spotify" }
        val launch=packageManager.getLaunchIntentForPackage(packageName)
        val stop=PendingIntent.getService(this,notificationId,Intent(this,SoloPlaybackService::class.java).setAction("end"),PendingIntent.FLAG_IMMUTABLE)
        val b=Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title).setContentText(artist).setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false)
            .addAction(android.R.drawable.ic_media_pause,if(ko) "Soloist 종료" else "Stop Soloist",stop)
        if(launch!=null) b.setContentIntent(PendingIntent.getActivity(this,notificationId,launch,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return b.build()
    }
    override fun onCreate() {
        super.onCreate()
        try {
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
        if(intent?.action=="end"){ SpotifyDeck.close(); stopSelf() }
        return START_NOT_STICKY
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onDestroy(){ lifetime.cancel(); super.onDestroy() }
    companion object {
        fun request(ctx:Context) {
            try { ctx.startForegroundService(Intent(ctx,SoloPlaybackService::class.java)) }
            catch(e:RuntimeException) { android.util.Log.w("AuraSolo","foreground start: "+e.javaClass.simpleName) }
        }
        fun finish(ctx:Context){ ctx.stopService(Intent(ctx,SoloPlaybackService::class.java)) }
    }
}
