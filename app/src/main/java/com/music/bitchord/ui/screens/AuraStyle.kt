package com.music.bitchord.ui.screens

import androidx.compose.foundation.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.music.bitchord.ui.player.auraGlow10
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import com.music.bitchord.ui.components.menuAnchor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged as slideSize17672
import androidx.compose.ui.layout.onGloballyPositioned as track17673
import androidx.compose.ui.geometry.isSpecified as valid17673
import androidx.compose.ui.layout.LayoutCoordinates as Coordinates17673
import androidx.compose.ui.geometry.Rect as Rect17673
import com.music.bitchord.ui.player.PlayerDock as Dock17673
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.ui.components.LocalLiquidGlassEnabled
import coil3.compose.AsyncImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun auraAccent(url: String?): Color {
    val palette = com.music.bitchord.ui.theme.rememberArtworkPalette(imageUrl = url)
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = if (url.isNullOrBlank() || (palette.background == MaterialTheme.colorScheme.background &&
        palette.accent == MaterialTheme.colorScheme.primary)) Color(0xFF18A78C) else palette.accent
    return if (kotlin.math.abs(accent.luminance() - MaterialTheme.colorScheme.surface.luminance()) < .25f)
        androidx.compose.ui.graphics.lerp(accent, ink, .43f) else accent
}

// The palette cross-fades as the cover changes and observes Reduce Animation.
@Composable
internal fun albumWash(url: String?): Brush {
    val palette = com.music.bitchord.ui.theme.rememberArtworkPalette(imageUrl = url)
    val base = MaterialTheme.colorScheme.surfaceContainer
    if (url.isNullOrBlank()) return Brush.linearGradient(listOf(
        androidx.compose.ui.graphics.lerp(base, Color(0xFF18A78C), .14f), base))
    return Brush.linearGradient(listOf(
        androidx.compose.ui.graphics.lerp(base, palette.wash, .60f).copy(alpha = 1f),
        androidx.compose.ui.graphics.lerp(base, palette.background, .36f).copy(alpha = 1f),
        androidx.compose.ui.graphics.lerp(base, palette.accent, .11f).copy(alpha = 1f)
    ))
}

internal val classicPlayer by lazy { kotlinx.coroutines.flow.MutableStateFlow(AppSettings.spotifyChoice("classicPlayer")) }

@Composable
internal fun AuraStyle(glass: Boolean, supported: Boolean, canvasLogin: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        AuraPlayerPicker()
        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_1),color=palette.onSurface,style=MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf(true,false).forEach { liquid ->
                val selected = liquid == (glass && supported)
                val shape = RoundedCornerShape(20.dp)
                Surface(modifier=Modifier.weight(1f).clickable(enabled=!liquid || supported) {
                    AppSettings.setGlassPerformance(false)
                    if (liquid) AppSettings.setReduceDynamicBlur(false)
                    AppSettings.setLiquidGlass(liquid)
                },shape=shape,border=BorderStroke(if (selected) 2.dp else 1.dp,
                    if (selected) palette.primary else palette.outlineVariant)) {
                    Column {
                        Box(Modifier.fillMaxWidth().height(84.dp).background(Brush.linearGradient(listOf(
                            Color(0xff103265), Color(0xff42bec2), Color(0xffd7c7f3)))),
                            contentAlignment=Alignment.Center) {
                            Row(Modifier.padding(10.dp).fillMaxWidth().background(
                                if (liquid) Color.White.copy(alpha=.34f) else palette.surface, RoundedCornerShape(40.dp))
                                .border(1.dp,Color.White.copy(alpha=.55f),RoundedCornerShape(40.dp)).padding(7.dp),
                                horizontalArrangement=Arrangement.SpaceAround,verticalAlignment=Alignment.CenterVertically) {
                                repeat(4) { i ->
                                    Box(Modifier.size(if(i==0) 19.dp else 9.dp).background(
                                        if(i==0) palette.primary else if(liquid) Color.White else palette.onSurfaceVariant,
                                        RoundedCornerShape(50)))
                                }
                            }
                        }
                        Text((if (liquid) "Liquid Glass" else "Solid") + if (selected) "  ✓" else "",
                            Modifier.padding(12.dp),style=MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (!supported) Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_32))
    }
}

@Composable
internal fun OriginalPlayer(openActions:()->Unit, actionLayer:@Composable ()->Unit, playerSurface:Modifier, jump:(Int,List<Song>?)->Unit, history:List<Song>, together:()->Unit, waitLabel: String, mixes: List<String>, playMix: (Int) -> Unit, song: Song, playing: Boolean, duration: Long, position: com.music.bitchord.playback.PlaybackPosition,
                            liked: Boolean, onLike: () -> Unit, localShuffle: Boolean, localRepeat: Int, queue: List<Song>, localSnapshot175: List<Song>, localIndex175:Int,
                            lyrics: List<com.music.bitchord.data.lyrics.LyricLine>?,
                            pickLyrics: @Composable (() -> Unit) -> Unit, queueMixButton: @Composable (Modifier) -> Unit,
                            toggleAuto: () -> Unit, command: (String) -> Unit, seek: (Long) -> Unit, dismiss: () -> Unit, dock17673: Dock17673?) {
    val direct = song.videoId.startsWith(DIRECT)
    val movie176=com.music.bitchord.ui.player.auraVideoEnabled176(song)
    var full176 by remember(song.videoId,movie176) { mutableStateOf(false) }
    val fullArt176 by AppSettings.fullBleedArtwork.collectAsState()
    val immersive=fullArt176 && !movie176
    val canvasSession by AppSettings.spotifySpdcToken.collectAsState()
    val motion17723 by AppSettings.animatedCanvas.collectAsState()
    val clip = key(canvasSession.isNotBlank()) {
        if(!motion17723 || movie176 || song.artist.isBlank()) null else com.music.bitchord.ui.player.rememberCanvasArtwork(song)
    }
    val live by com.music.bitchord.data.NerdStats.current.collectAsState()
    val handler = LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = if (immersive) darkColorScheme() else MaterialTheme.colorScheme
    val info by SpotifyDeck.status.collectAsState()
    val wash = albumWash(song.thumbnailUrl)
    val seekTint = com.music.bitchord.ui.theme.rememberArtworkPalette(song.thumbnailUrl, dark=true).accent
    val scroll = key(song.videoId) { rememberScrollState() }
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 240.dp.toPx() }
    val mini by remember(scroll,threshold) { derivedStateOf { scroll.value > threshold } }
    val accent = Color(0xff86f3cf)
    val remoteShuffle by NativeMusic.shuffle.collectAsState()
    val remoteRepeat by NativeMusic.repeatMode.collectAsState()
    val quality by NativeMusic.quality.collectAsState()
    
    val shuffled = if (direct) remoteShuffle else localShuffle
    val repeating = if (direct) remoteRepeat != "off" else localRepeat != 0
    val planned by SpotifyDeck.plan.collectAsState()
    val remotePast by NativeMusic.pastTracks.collectAsState()
    val remoteNext by NativeMusic.nextTracks.collectAsState()
    val showHistory by AppSettings.showQueueHistory.collectAsState()
    val hideHandle by AppSettings.hidePlayerHandle.collectAsState()
    val hideInfo by AppSettings.hideSongStatus.collectAsState()
    val hideBars by AppSettings.hideStatusBarInPlayer.collectAsState()
    val hideVolume by AppSettings.hideVolumeBar.collectAsState()
    // This standalone card is independent of the inline lyric preview.
    val stats by AppSettings.showNerdStats.collectAsState()
    
    var qualityMenu by remember { mutableStateOf(false) }
    var providers by remember(song.videoId) { mutableStateOf(false) }
    val sourceButton: @Composable () -> Unit = {
        TextButton(onClick={ providers=true },modifier=Modifier.background(colors.onSurface.copy(alpha=.09f),RoundedCornerShape(24.dp))) {
            Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.lyrics_sources),color=colors.onSurface)
        }
    }
    var showQueue by remember { mutableStateOf(false) }
    var expanded by remember(song.videoId) { mutableStateOf(false) }
    val glass = LocalLiquidGlassEnabled.current
    val card = if (!glass) colors.surface else if (immersive) Color.White.copy(alpha=.09f) else colors.surface.copy(alpha=.62f)
    val shape = RoundedCornerShape(24.dp)
    val panel = Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(if(glass) Color.White.copy(alpha=.19f) else card, card, card))).border(1.dp, Color.White.copy(alpha=.22f),shape).padding(20.dp)
    val slide17672 = rememberSlide17672(scroll, dismiss)
    androidx.compose.ui.window.Dialog(onDismissRequest = {if(expanded) expanded=false else if(full176) full176=false else slide17672.close()},
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,decorFitsSystemWindows=false)) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        com.music.bitchord.Awake13(com.music.bitchord.ui.rememberIsForeground())
        DisposableEffect(dialogView,hideBars) {
            val win=(dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            win?.setWindowAnimations(0)
            win?.setDimAmount(0f)
            win?.statusBarColor=android.graphics.Color.TRANSPARENT
            val bars=win?.let { androidx.core.view.WindowCompat.getInsetsController(it,dialogView) }
            if(hideBars) bars?.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            onDispose { if(hideBars) bars?.show(androidx.core.view.WindowInsetsCompat.Type.statusBars()) }
        }
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            val frame = remember(song.videoId, immersive, movie176) { CoverFrame17673() }
            Box(Modifier.fillMaxSize().track17673 { frame.root = it }) {
            Box(Modifier.fillMaxSize()
                .slideSize17672 { slide17672.heightPx = it.height.coerceAtLeast(1).toFloat() }
                .graphicsLayer {
                    val t = slide17672.offsetFraction
                    alpha = (1f - t * 1.55f).coerceIn(0f,1f)
                }
                .then(playerSurface).background(wash), contentAlignment = Alignment.Center) {
                if (immersive) {
                    Box(Modifier.fillMaxSize().source17674(slide17672, dock17673)) {
                    AsyncImage(model = song.thumbnailUrl, contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (clip != null) key(clip) {
                            com.music.bitchord.ui.player.CanvasArtworkPlayer(canvas = clip, isPlaying = playing && !expanded && !showQueue,
                                modifier = Modifier.fillMaxSize(), nowPlaying = true)
                        }
                    }
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                        listOf(Color(0x66000000),Color(0x11000000),Color(0xAA000000),Color(0xEE000000)))))
                }
                com.music.bitchord.ui.player.AuraOutputs(playing) { openOutput, openPipeline ->
                Column(Modifier.widthIn(max = if (immersive) 1200.dp else 500.dp).fillMaxWidth().statusBarsPadding().navigationBarsPadding().nestedScroll(slide17672).verticalScroll(scroll)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        if(!hideHandle) IconButton(slide17672::close) { Icon(Icons.Rounded.KeyboardArrowDown, com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_33)) } else Spacer(Modifier.width(48.dp))
                        Column(Modifier.weight(1f), horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.now_playing), style=MaterialTheme.typography.labelSmall)
                            if(!hideInfo) Text(song.playbackSource?.takeIf { it.isNotBlank() } ?: song.albumName ?: if (direct) "Spotify" else "Aurasona", style=MaterialTheme.typography.titleMedium, maxLines=1)
                        }
                        Box {
                            IconButton(openActions, Modifier.menuAnchor()) { Icon(Icons.Rounded.MoreHoriz,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_19),tint=colors.onSurface) }
                            if(qualityMenu && direct) {
                                val options=remember(context){context.getSharedPreferences("auraPlayback",android.content.Context.MODE_PRIVATE)}
                                var tier by remember { mutableStateOf(options.getInt("tier",5)) }
                                AlertDialog(onDismissRequest={qualityMenu=false},title={Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_36))},
                                    text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_37)+quality.ifBlank{com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_38)})
                                        listOf(5 to com.music.bitchord.auraText12(com.music.bitchord.R.string.lossless),4 to com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_20),3 to com.music.bitchord.auraText12(com.music.bitchord.R.string.high),2 to com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_39)).forEach { (id,name) ->
                                            Row(Modifier.fillMaxWidth().clickable{tier=id},verticalAlignment=Alignment.CenterVertically) {
                                                RadioButton(selected=tier==id,onClick={tier=id})
                                                Text(name)
                                            }
                                        }
                                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_40),style=MaterialTheme.typography.bodySmall)
                                    }},
                                    confirmButton={TextButton({options.edit().putInt("tier",tier).apply();qualityMenu=false}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.save))}},
                                    dismissButton={TextButton({qualityMenu=false}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.cancel))}})
                            }
                            if(qualityMenu && !direct) AlertDialog(onDismissRequest={qualityMenu=false},title={Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_41))},
                                text={ Column {
                                    val wifi by AppSettings.audioQualityWifi.collectAsState()
                                    val cell by AppSettings.audioQualityCellular.collectAsState()
                                    for (w in listOf(true,false)) {
                                        Text(if(w) "Wi-Fi" else com.music.bitchord.auraText12(com.music.bitchord.R.string.mobile_data))
                                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                                            com.music.bitchord.data.settings.AudioQuality.entries.forEach { q ->
                                                FilterChip(selected=q==(if(w) wifi else cell), onClick={
                                                    if(w) AppSettings.setAudioQualityWifi(q) else AppSettings.setAudioQualityCellular(q)
                                                },label={Text(when (q) {
                                                    com.music.bitchord.data.settings.AudioQuality.LOW -> com.music.bitchord.auraText12(com.music.bitchord.R.string.low)
                                                    com.music.bitchord.data.settings.AudioQuality.MEDIUM -> com.music.bitchord.auraText12(com.music.bitchord.R.string.medium)
                                                    com.music.bitchord.data.settings.AudioQuality.HIGH -> com.music.bitchord.auraText12(com.music.bitchord.R.string.high)
                                                    com.music.bitchord.data.settings.AudioQuality.LOSSLESS -> com.music.bitchord.auraText12(com.music.bitchord.R.string.lossless)
                                                })})
                                            }
                                        }
                                    }
                                }},confirmButton={TextButton({qualityMenu=false}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.done))}})
                        }
                    }
                    if(movie176) {
                        val ratio176=com.music.bitchord.ui.player.auraAspect176()
                        val frame176=Modifier.fillMaxWidth().aspectRatio(ratio176).track17673 { frame.hero = it }.clip(RoundedCornerShape(16.dp))
                        if(full176) Spacer(frame176)
                        else com.music.bitchord.ui.player.AuraMovie176(song,false,{full176=true},frame176)
                    } else if (immersive) {
                        Spacer(Modifier.height((androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .39f).dp))
                    } else Box(Modifier.fillMaxWidth().aspectRatio(1f).track17673 { frame.hero = it }.source17674(slide17672, dock17673).clip(RoundedCornerShape(18.dp))) {
                        AsyncImage(model = song.thumbnailUrl, contentDescription = song.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (clip != null) key(clip) {
                            com.music.bitchord.ui.player.CanvasArtworkPlayer(canvas = clip, isPlaying = playing && !expanded && !showQueue,
                                modifier = Modifier.fillMaxSize(), nowPlaying = true)
                        }
                        }
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(song.title, modifier=Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (direct) SpotifyHeart(song) else IconButton(onLike) {
                            Icon(if (liked) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline, com.music.bitchord.auraText12(com.music.bitchord.R.string.like), tint=if (liked) accent else colors.onSurface)
                        }
                        }
                        Text(song.artist, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                        com.music.bitchord.ui.player.AuraSourceLine(song,colors.onSurface)
                    }
                    Column(Modifier.fillMaxWidth().background(
                        Color.Black.copy(alpha=if (immersive) 0f else .62f), RoundedCornerShape(24.dp)
                    ).padding(horizontal=4.dp, vertical=6.dp)) {
                        key(song.videoId) {
                            var drag by remember { mutableStateOf<Float?>(null) }
                            com.music.bitchord.ui.player.PlayerScrubber(
                                shown = { drag ?: (position.positionMs.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f,1f) },
                                durationMs = duration, loading = waitLabel.isNotBlank(), mixing = false, transitionWindow = null,
                                onScrub = { drag = it }, onScrubFinished = {
                                    drag?.let { if (duration > 0) seek((it * duration).toLong()) }
                                    drag = null
                                }, progressAccent = seekTint, auraGlow=true, auraPlaying=playing, auraHeld=drag!=null, centerLabel = {
                                    val badge = Modifier.align(Alignment.Center).clickable { qualityMenu=true }.padding(horizontal=6.dp)
                                    com.music.bitchord.ui.player.PlaybackQualityLabel(song, waitLabel.isNotBlank(), badge)
                                })
                        }
                        CompositionLocalProvider(LocalContentColor provides Color.White) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                IconButton({ command("shuffle") }, Modifier.size(40.dp)) {
                                    Icon(Icons.Rounded.Shuffle, com.music.bitchord.auraText12(com.music.bitchord.R.string.shuffle), modifier=Modifier.size(24.dp).auraGlow10(shuffled), tint=Color.White)
                                }
                                Box(Modifier.weight(1f)) {
                                    com.music.bitchord.ui.player.TransportRow(playing, false, true, true,
                                        { command("previousTrack") }, { command("togglePlay") }, { command("nextTrack") }, compact=true)
                                }
                                IconButton({ command("repeat") }, Modifier.size(40.dp)) {
                                    Icon(if (if (direct) remoteRepeat == "track" else localRepeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_6), modifier=Modifier.size(24.dp).auraGlow10(repeating), tint=Color.White)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    
                    IconButton({ openOutput() }) { Icon(Icons.Rounded.Devices, com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_4), tint=com.music.bitchord.ui.player.auraCastInk10(LocalContentColor.current)) }
                    Spacer(Modifier.weight(1f))
                    IconButton({
                        val url = when {
                            direct -> "https://open.spotify.com/track/" + song.videoId.removePrefix(DIRECT)
                            song.videoId.matches(Regex("[a-zA-Z0-9_-]{11}")) -> "https://music.youtube.com/watch?v=" + song.videoId
                            else -> ""
                        }
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, "${song.title} — ${song.artist} $url")
                        }
                        context.startActivity(android.content.Intent.createChooser(send,null))
                    }) { Icon(Icons.Rounded.Share, com.music.bitchord.auraText12(com.music.bitchord.R.string.share)) }
                    IconButton({ showQueue = true }) { Icon(Icons.Rounded.QueueMusic, com.music.bitchord.auraText12(com.music.bitchord.R.string.queue)) }
                    }
                    if(!hideVolume) Box(Modifier.fillMaxWidth().padding(bottom=12.dp)) { com.music.bitchord.ui.player.AuraVolume() }
                    if(!direct) com.music.bitchord.ui.player.AuraTrackDetails(song,position,seek)
                    if (showQueue) {
                        LaunchedEffect(direct,song.videoId){ if(direct) NativeMusic.refreshQueue() }
                        val colors=darkColorScheme(primary=accent)
                        val cursor by SpotifyDeck.cursor.collectAsState()
                        val at=soloPosition(planned.map { it.videoId },cursor,song.videoId)
                        val future=if(!direct) queue else if(at>=0) planned.drop(at+1) else emptyList()
                        val before=if(!direct) history else if(at>0) planned.take(at).takeLast(25) else emptyList()
                        val list=if(!direct || (at>=0 && !remoteShuffle && planned.size>1)) future else remoteNext.ifEmpty { future }
                        val ko175=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="ko"
                        val titles=list.map { it.title }
                        val past=if(direct && (remoteShuffle || at<0)) remotePast else before
                        androidx.compose.ui.window.Dialog(onDismissRequest={showQueue=false},
                            properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
                            Box(Modifier.fillMaxSize().clickable {showQueue=false},contentAlignment=Alignment.BottomCenter) {
                                val rim=RoundedCornerShape(34.dp)
                                Box(Modifier.padding(horizontal=10.dp).navigationBarsPadding().padding(bottom=8.dp)
                                    .widthIn(max=600.dp).fillMaxWidth().fillMaxHeight(.82f).clip(rim)
                                    .background(Color(0xff171925)).clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){}) {
                                    AsyncImage(song.thumbnailUrl,null,Modifier.matchParentSize().graphicsLayer {scaleX=1.25f;scaleY=1.25f}.blur(52.dp),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
                                    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99292b38),Color(0xc212141d),Color(0xe010121b))))
                                        .background(Brush.linearGradient(listOf(Color(0x23ffffff),Color.Transparent,seekTint.copy(alpha=.14f))))
                                        .border(1.dp,Brush.linearGradient(listOf(Color(0x88ffffff),Color(0x12ffffff),Color(0x42ffffff))),rim)
                                        .padding(horizontal=16.dp,vertical=12.dp)) {
                                    Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp,4.dp).background(colors.onSurface.copy(alpha=.32f),RoundedCornerShape(2.dp)))
                                    Row(verticalAlignment=Alignment.CenterVertically){
                                        Column(Modifier.weight(1f)) {
                                            Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.queue),style=MaterialTheme.typography.titleLarge,color=colors.onSurface,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                                            if(direct && at>=0 && !remoteShuffle) Text("Spotify  ·  "+(at+1)+" / "+planned.size,color=colors.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton({showQueue=false}){Icon(Icons.Rounded.Close,com.music.bitchord.auraText12(com.music.bitchord.R.string.close),tint=colors.onSurface)}
                                    }
                                    val auto by AppSettings.autoplay.collectAsState()
                                    val queueState=androidx.compose.foundation.lazy.rememberLazyListState()
                                    val offset=if(showHistory && past.isNotEmpty()) past.size+1 else 0
                                    LaunchedEffect(song.videoId,offset) { queueState.scrollToItem(offset) }
                                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().weight(1f),state=queueState,
                                        contentPadding=PaddingValues(top=6.dp,bottom=20.dp),
                                        verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        if(showHistory && past.isNotEmpty()) {
                                            item {Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.history),color=colors.onSurface.copy(alpha=.7f))}
                                            items(past.size){i->
                                                val entry=past[i]
                                                val art by produceState(entry,entry.videoId,entry.thumbnailUrl){if(direct) value=NativeMusic.queueArt(entry)}
                                                Row(Modifier.fillMaxWidth().clickable {
                                                    if(direct && !remoteShuffle && at>=0) jump(at-past.size+i,planned)
                                                    else if(direct) jump(i,past+song+list) else jump(localIndex175-past.size+i,localSnapshot175)
                                                    showQueue=false
                                                }.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                                    AsyncImage(art.thumbnailUrl,null,Modifier.size(42.dp).clip(RoundedCornerShape(9.dp)))
                                                    Text(art.title,Modifier.padding(start=12.dp),color=colors.onSurface.copy(alpha=.68f),maxLines=1)
                                                }
                                            }
                                        }
                                        item {Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.now_playing),Modifier.padding(vertical=10.dp),color=colors.primary)}
                                        items(titles.size+1){ i->
                                            val entry=if(i==0) song else list[i-1]
                                            val track by produceState(entry,entry.videoId,entry.thumbnailUrl) { if(direct) value=NativeMusic.queueArt(entry) }
                                            val name=track.title
                                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                                .background(if(i==0) accent.copy(alpha=.16f) else Color.Transparent)
                                                .clickable(enabled=i>0) {
                                                    if(direct && !remoteShuffle && at>=0 && future.isNotEmpty()) jump(at+i,planned)
                                                    else if(direct) jump(past.size+i,past+song+list)
                                                    else jump(localIndex175+i,localSnapshot175)
                                                    showQueue=false
                                                }.padding(9.dp),verticalAlignment=Alignment.CenterVertically){
                                                Box(Modifier.size(if(i==0) 58.dp else 46.dp).clip(RoundedCornerShape(12.dp)).background(colors.onSurface.copy(alpha=.09f)),contentAlignment=Alignment.Center) {
                                                    if(track.thumbnailUrl!=null) AsyncImage(track.thumbnailUrl,null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
                                                    else Text("♪",color=colors.onSurface)
                                                }
                                                Column(Modifier.weight(1f).padding(start=12.dp)){
                                                    Text(name,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,color=if(i==0) Color(0xff35ce89) else colors.onSurface,style=MaterialTheme.typography.titleMedium,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
                                                    Text(track.artist,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,color=colors.onSurface.copy(alpha=.72f))
                                                }
                                                if(i==0) {
                                                    IconButton({command("togglePlay")}) {
                                                        Icon(if(playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if(playing)"Pause" else "Play",tint=colors.onSurface)
                                                    }
                                                } else {
                                                    Text(i.toString().padStart(2,'0'),Modifier.padding(horizontal=8.dp),style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
                                                }
                                            }
                                            if(i==0) Text(if(titles.isEmpty()) (if(ko175)"다음 곡 없음" else "End of queue") else (if(ko175)"다음 재생 · " else "Up next · ")+titles.size,Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.labelLarge,color=colors.onSurfaceVariant)
                                        }
                                    }
                                    Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha=.09f),RoundedCornerShape(24.dp)).border(1.dp,Color.White.copy(alpha=.18f),RoundedCornerShape(24.dp)).padding(9.dp)) {
                                        com.music.bitchord.ui.player.QueuePlaybackControls(
                                            shuffled, if(!direct) localRepeat else when(remoteRepeat) { "track"->1; "context"->2; else->0 },
                                            auto,{command("shuffle")},{command("repeat")},toggleAuto,queueMixButton)
                                        Text(if(ko175) "자동재생  "+(if(auto)"켜짐" else "꺼짐") else "Autoplay  "+(if(auto)"On" else "Off"),
                                            Modifier.align(Alignment.CenterHorizontally),style=MaterialTheme.typography.labelMedium,color=if(auto) accent else Color.White)
                                    }
                                }
                            }
                        }
                    }
                    }
                    Column(panel, verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                            Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_5), Modifier.weight(1f), style=MaterialTheme.typography.titleLarge)
                            sourceButton()
                            IconButton({ expanded = !expanded }) { Icon(if (expanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_42)) }
                        }
                        Box(Modifier.fillMaxWidth().height(300.dp)) {
                            if(!expanded) com.music.bitchord.ui.player.AuraLyrics(song.videoId,lyrics,position,playing,seek)
                        }
                    }
                    Column(panel, verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_7), style=MaterialTheme.typography.titleLarge)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(song.thumbnailUrl,null,Modifier.size(60.dp).clip(RoundedCornerShape(9.dp)))
                            Text(song.albumName?.takeIf { it.isNotBlank() } ?: song.title,Modifier.padding(start=12.dp),style=MaterialTheme.typography.titleMedium)
                        }
                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.artist), style=MaterialTheme.typography.labelLarge)
                        Text(song.artists.joinToString(", ") { it.name }.ifBlank { song.artist })
                    }
                    if (direct && info.isNotEmpty() && !info.startsWith("Spotify ·")) Text(info)
                    Spacer(Modifier.height(36.dp))
                    if(stats) Column(panel.clickable { openPipeline() }, verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text((com.music.bitchord.auraText12(com.music.bitchord.R.string.audio_pipeline) + "  ›"), style=MaterialTheme.typography.titleLarge)
                        Text(if (direct) "Soloist · " + quality.ifBlank { com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_21) } else live?.takeIf { it.mediaId == song.videoId }?.sourceName ?: com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_44))
                    }
                    if (mixes.isNotEmpty()) Column(panel, verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_8),style=MaterialTheme.typography.titleLarge)
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            mixes.forEachIndexed { idx, title ->
                                Text(title, Modifier.clip(shape).background(colors.onSurface.copy(alpha=.10f)).clickable { playMix(idx) }.padding(16.dp))
                            }
                        }
                    }
                }
                }
                if (mini) Row(Modifier.align(Alignment.TopCenter).widthIn(max=500.dp).fillMaxWidth().padding(12.dp)
                    .clip(shape).background(if (immersive) Color.Black.copy(alpha=.65f) else colors.surface)
                    .border(1.dp,Color.White.copy(alpha=.2f),shape)
                    .clickable { scope.launch { scroll.animateScrollTo(0) } }.padding(12.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    AsyncImage(song.thumbnailUrl,null,Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                        Text(song.title, maxLines=1,style=MaterialTheme.typography.titleMedium)
                        Text(song.artist, maxLines=1,style=MaterialTheme.typography.bodySmall)
                    }
                    IconButton({ command("togglePlay") }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_45)) }
                    IconButton({ command("nextTrack") }) { Icon(Icons.Rounded.SkipNext,com.music.bitchord.auraText12(com.music.bitchord.R.string.widget_next)) }
                }
                if(full176) Box(Modifier.fillMaxSize().background(Color.Black).clickable { full176=false }) {
                    com.music.bitchord.ui.player.AuraMovie176(song,true,{full176=false},
                        Modifier.fillMaxSize().systemBarsPadding())
                }
            }
            if (dock17673 != null && !full176) {
                CoverFlight17673(song, dock17673, slide17672, frame, immersive && !movie176)
            }
            }
            actionLayer()
            if(providers && !expanded) pickLyrics { providers=false }
            if(expanded) LyricsWindow17723(song,lyrics,position,playing,seek,command,colors,sourceButton,{
                if(providers) pickLyrics { providers=false }
            }) { expanded=false }
        }
    }
}

@Composable
internal fun PlayWait(label: String) {
    if (label.isBlank()) return
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(220); visible = true }
    if (!visible) return
    androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter,
        properties = androidx.compose.ui.window.PopupProperties(focusable=false, dismissOnBackPress=false, dismissOnClickOutside=false)) {
        Row(Modifier.statusBarsPadding().padding(top=12.dp).widthIn(max=330.dp)
            .clip(RoundedCornerShape(28.dp)).background(Color(0xEA192224))
            .border(1.dp,Color.White.copy(alpha=.20f),RoundedCornerShape(28.dp))
            .padding(horizontal=18.dp,vertical=11.dp),
            verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(17.dp), color=Color(0xff86f3cf), strokeWidth=2.dp)
            Text(label,style=MaterialTheme.typography.labelLarge,color=Color.White,maxLines=2)
        }
    }
}


// Keep the dialog mounted until the slide finishes. Read motion only in the layer.
@Composable
private fun rememberSlide17672(
    scroll: androidx.compose.foundation.ScrollState,
    dismiss: () -> Unit
): PlayerSlide17672 {
    val reduced by AppSettings.reduceAnimation.collectAsState()
    val latestDismiss by rememberUpdatedState(dismiss)
    val currentScroll by rememberUpdatedState(scroll)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val slide = remember {
        PlayerSlide17672(scope, reduced, { currentScroll.value == 0 }, { latestDismiss() })
    }
    SideEffect {
        slide.density = density
        slide.reduced = reduced
    }
    LaunchedEffect(slide) { slide.open() }
    return slide
}

private class PlayerSlide17672(
    private val scope: kotlinx.coroutines.CoroutineScope,
    var reduced: Boolean,
    private val atTop: () -> Boolean,
    private val finish: () -> Unit
) : NestedScrollConnection {
    var heightPx = 1f
    var density = 1f
    var offsetFraction by mutableStateOf(if (reduced) 0f else 1f)
        private set
    private var animation: kotlinx.coroutines.Job? = null
    private var closing = false
    private var dragging = false
    private var distance = 0f

    fun open() {
        if (!closing && !dragging) settle(0f, 390)
    }

    fun close() {
        if (closing) return
        closing = true
        settle(1f, 360)
    }

    private fun settle(target: Float, duration: Int) {
        animation?.cancel()
        val start = offsetFraction
        if (reduced || start == target) {
            offsetFraction = target
            if (closing) finish()
            return
        }
        animation = scope.launch {
            androidx.compose.animation.core.animate(
                initialValue = start, targetValue = target,
                animationSpec = androidx.compose.animation.core.tween<Float>(
                    durationMillis = (duration * kotlin.math.abs(target - start)).toInt().coerceAtLeast(150),
                    easing = if (target == 0f)
                        androidx.compose.animation.core.CubicBezierEasing(.2f, .8f, .2f, 1f)
                    else androidx.compose.animation.core.FastOutSlowInEasing
                )
            ) { value, _ -> offsetFraction = value }
            if (target == 1f) finish()
        }
    }

    private fun move(delta: Float): Offset {
        if (!dragging) {
            animation?.cancel()
            distance = offsetFraction * heightPx
            dragging = true
        }
        val prior = distance
        distance = (prior + delta).coerceIn(0f, heightPx)
        if (!reduced) offsetFraction = distance / heightPx
        if (distance == 0f) dragging = false
        return Offset(0f, distance - prior)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!closing && dragging && source == NestedScrollSource.UserInput && available.y < 0f)
            return move(available.y)
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!closing && source == NestedScrollSource.UserInput && available.y > 0f && atTop())
            return move(available.y)
        return Offset.Zero
    }

    override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
        if (closing || !dragging) return androidx.compose.ui.unit.Velocity.Zero
        dragging = false
        val speed = available.y / density
        val far = distance >= minOf(76f * density, heightPx * .25f)
        if (speed > 950f || (far && speed > -650f)) close() else settle(0f, 240)
        return androidx.compose.ui.unit.Velocity(0f, available.y)
    }
}


private fun Modifier.source17674(slide: PlayerSlide17672, dock: Dock17673?): Modifier =
    graphicsLayer {
        alpha = if (dock?.spotifyCover17673 == true)
            (1f - slide.offsetFraction / .10f).coerceIn(0f, 1f) else 1f
    }

private class CoverFrame17673 {
    var root: Coordinates17673? = null
    var hero: Coordinates17673? = null
}

@Composable
private fun CoverFlight17673(
    song: Song, dock: Dock17673, slide: PlayerSlide17672, frame: CoverFrame17673, full: Boolean
) {
    val url = song.thumbnailUrl
    if (url.isNullOrBlank()) return
    var loaded by remember(url) { mutableStateOf(false) }
    val moving by remember(slide) { derivedStateOf {
        slide.offsetFraction > 0f && slide.offsetFraction < 1f
    } }
    DisposableEffect(dock, moving, loaded) {
        if (moving && loaded && dock.coverBounds17673()?.let { it.width > 0f && it.height > 0f } == true) dock.spotifyCover17673 = true
        onDispose { dock.spotifyCover17673 = false }
    }
    // One fixed square image. The visible crop and its center follow the two windows.
    androidx.compose.ui.layout.Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            AsyncImage(model = url, contentDescription = null, onSuccess = { loaded = true },
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.graphicsLayer {
                    alpha = 0f
                    val t = slide.offsetFraction
                    if (t <= 0f || t >= 1f || !loaded || size.width <= 0f) return@graphicsLayer
                    val root = frame.root?.takeIf { it.isAttached } ?: return@graphicsLayer
                    val origin = root.localToScreen(Offset.Zero)
                    if (!origin.valid17673) return@graphicsLayer
                    val mini = dock.coverBounds17673() ?: return@graphicsLayer
                    if (!(mini.width > 0f && mini.height > 0f && mini.left.isFinite() &&
                        mini.top.isFinite() && mini.right.isFinite() && mini.bottom.isFinite())) return@graphicsLayer
                    val screen = Rect17673(0f,0f,root.size.width.toFloat(),root.size.height.toFloat())
                    val hero = frame.hero?.takeIf { it.isAttached }
                    val large = if (full || hero == null) screen else {
                        val at = hero.localToScreen(Offset.Zero)
                        if (!at.valid17673) return@graphicsLayer
                        val p = at - origin
                        if (p.y + hero.size.height <= 0f) screen else
                            Rect17673(p.x,p.y,p.x+hero.size.width,p.y+hero.size.height)
                    }
                    val r = androidx.compose.ui.geometry.lerp(large, mini.translate(-origin), t)
                    val factor = maxOf(r.width, r.height) / size.width
                    if (!factor.isFinite() || factor <= 0f) return@graphicsLayer
                    scaleX = factor
                    scaleY = factor
                    translationX = r.center.x - size.width / 2f
                    translationY = r.center.y - size.height / 2f
                    val radius = (if (full) 0f else 18.dp.toPx()) * (1f-t) + dock.coverRadius17673().toPx()*t
                    shape = Crop17674(r.width/factor, r.height/factor, radius/factor)
                    clip = true
                    alpha = (t / .10f).coerceIn(0f, 1f)
                })
        }
    ) { children, limits ->
        val side = maxOf(limits.maxWidth, limits.maxHeight)
        val image = children.single().measure(androidx.compose.ui.unit.Constraints.fixed(side, side))
        layout(limits.maxWidth, limits.maxHeight) { image.place(0,0) }
    }
}

private data class Crop17674(val w: Float, val h: Float, val radius: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val x = (size.width-w)/2f
        val y = (size.height-h)/2f
        val corner = androidx.compose.ui.geometry.CornerRadius(radius.coerceIn(0f,minOf(w,h)/2f))
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(Rect17673(x,y,x+w,y+h),corner))
    }
}

@Composable
private fun LyricsWindow17723(
    song:Song, lines:List<com.music.bitchord.data.lyrics.LyricLine>?,
    position:com.music.bitchord.playback.PlaybackPosition, playing:Boolean,
    seek:(Long)->Unit, command:(String)->Unit, colors:ColorScheme, sourceButton:@Composable ()->Unit, picker:@Composable ()->Unit, close:()->Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest=close,
        properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            Column(Modifier.fillMaxSize().background(colors.surface).systemBarsPadding()
                .padding(horizontal=18.dp,vertical=8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick=close) { Icon(Icons.Rounded.FullscreenExit,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_43)) }
                    Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                        Text(song.title,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style=MaterialTheme.typography.titleMedium)
                        Text(song.artist,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            color=colors.onSurface.copy(alpha=.72f),style=MaterialTheme.typography.bodyMedium)
                    }
                    sourceButton()
                    IconButton(onClick={command("togglePlay")}) {
                        Icon(if(playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if(playing)com.music.bitchord.auraText12(com.music.bitchord.R.string.pause) else com.music.bitchord.auraText12(com.music.bitchord.R.string.play))
                    }
                }
                picker()
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    com.music.bitchord.ui.player.AuraLyrics(song.videoId,lines,position,playing,seek,focus17723=true)
                }
            }
        }
    }
}
