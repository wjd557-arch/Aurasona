package com.music.bitchord.ui.screens

import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.model.*
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.sources.TrackMatcher
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import org.jetbrains.compose.resources.painterResource
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.SpotifyLibrary
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import com.music.bitchord.data.settings.AppSettings
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import org.json.*
import java.net.URLEncoder


@Composable
private fun AuraMiniature10(apple: Boolean) {
    val white = Color.White
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(.633f).clip(RoundedCornerShape(12.dp))
        .clearAndSetSemantics { }) {
        val u = maxWidth / 300f
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xff507b92), Color(0xffacd3db),
                Color(0xffffc99c), Color(0xffaa6863), Color(0xff192c42)), endY=h*.79f))
            val sun = Offset(w*.66f,h*(if(apple) .215f else .28f))
            drawCircle(Brush.radialGradient(listOf(Color(0xffffedcc), Color.Transparent),sun,w*.38f),w*.38f,sun)
            drawCircle(Color(0xfffff4d8),w*.085f,sun)
            repeat(4) { layer ->
                val ridge = androidx.compose.ui.graphics.Path()
                ridge.moveTo(0f,h)
                for(i in 0..100) {
                    val x = i/100f
                    val y = (if(apple) .29f else .36f) + layer*.068f +
                        .055f*kotlin.math.sin(x*6f+layer*2f) + .018f*kotlin.math.cos(x*17f+layer) +
                        .004f*kotlin.math.sin(x*82f)
                    ridge.lineTo(w*x,h*y)
                }
                ridge.lineTo(w,h)
                ridge.close()
                drawPath(ridge,listOf(Color(0xffbc8380),Color(0xff815770),Color(0xff443d59),Color(0xff172839))[layer])
            }
            drawRect(if(apple) Brush.verticalGradient(0f to Color.Transparent,.31f to Color.Transparent,
                .48f to Color(0xff715b62),.72f to Color(0xff363744),1f to Color(0xff587783))
                else Brush.verticalGradient(0f to Color.Black.copy(alpha=.26f),.25f to Color.Transparent,
                    .6f to Color.Black.copy(alpha=.56f),1f to Color(0xff080c12)))
            fun bar(x:Float,y:Float,end:Float,a:Float,thick:Float) {
                drawLine(white.copy(alpha=a),Offset(w*x/300,h*y/474),Offset(w*end/300,h*y/474),
                    w*thick/300,androidx.compose.ui.graphics.StrokeCap.Round)
            }
            if(apple) bar(141f,15f,159f,.95f,3f)
            bar(16f,321f,284f,.32f,if(apple) 4f else 3f)
            bar(16f,321f,127f,.98f,if(apple) 4f else 3f)
            val volume = if(apple) 403f else 437f
            bar(33f,volume,267f,.35f,3f)
            bar(33f,volume,84f,.98f,3f)
        }
        @Composable fun mark(icon:androidx.compose.ui.graphics.vector.ImageVector,x:Int,y:Int,d:Int) {
            Icon(icon,null,Modifier.offset(u*(x-d/2f),u*(y-d/2f)).size(u*d),tint=white)
        }
        @Composable fun line(s:String,x:Int,y:Int,d:Int,bold:Boolean=false,opacity:Float=1f) {
            val font=with(androidx.compose.ui.platform.LocalDensity.current){ (u*d).toSp() }
            Text(s,Modifier.offset(u*x,u*y),color=white.copy(alpha=opacity),maxLines=1,
                style=androidx.compose.ui.text.TextStyle(fontSize=font,lineHeight=font*1.2f,
                    fontWeight=if(bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal))
        }
        line(if(apple) "Aurasona" else com.music.bitchord.auraText12(com.music.bitchord.R.string.now_playing),if(apple) 100 else 116,23,10)
        val titleY=if(apple) 237 else 256
        line("Afterglow",15,titleY,17,true)
        line("Aurasona",15,titleY+21,13,opacity=.8f)
        line("▶  YouTube  ›",15,titleY+39,10)
        line("1:21",15,326,10)
        line("−2:00",257,326,10)
        mark(Icons.Rounded.FastRewind,if(apple) 58 else 73,364,30)
        mark(if(apple) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,150,364,34)
        mark(Icons.Rounded.FastForward,if(apple) 242 else 227,364,30)
        val vol=if(apple) 403 else 437
        mark(Icons.Rounded.VolumeDown,17,vol,14)
        mark(Icons.Rounded.VolumeUp,283,vol,14)
        if(apple) {
            mark(Icons.Rounded.StarBorder,248,257,17)
            mark(Icons.Rounded.MoreHoriz,276,257,17)
            line("Let the evening linger   ›",15,298,12,true,.75f)
            mark(Icons.Rounded.ChatBubbleOutline,65,430,16)
            mark(Icons.Rounded.Cast,150,430,17)
            mark(Icons.Rounded.QueueMusic,235,430,18)
            line("Sonos  ›",120,450,10)
        } else {
            mark(Icons.Rounded.KeyboardArrowDown,23,29,17)
            mark(Icons.Rounded.MoreHoriz,277,29,17)
            mark(Icons.Rounded.AddCircleOutline,275,265,17)
            mark(Icons.Rounded.Shuffle,24,364,16)
            mark(Icons.Rounded.Repeat,276,364,16)
            mark(Icons.Rounded.Tune,23,406,16)
            mark(Icons.Rounded.Devices,52,406,17)
            mark(Icons.Rounded.Share,248,406,16)
            mark(Icons.Rounded.QueueMusic,277,406,17)
        }
    }
}

@Composable
internal fun AuraPlayerPicker(){
    val p=MaterialTheme.colorScheme
    val classic by classicPlayer.collectAsState()
    val canvas by AppSettings.effectivePrioritizeSpotifyCanvas.collectAsState()
    val motion by AppSettings.animatedCanvas.collectAsState()
    val autoHide by AppSettings.spotifyCanvasAutoHide.collectAsState()
    val session by AppSettings.spotifySpdcToken.collectAsState()
    // Miniatures use the same illustration for a direct comparison.
    Text(androidx.compose.ui.res.stringResource(com.music.bitchord.R.string.aura19_ui_0),style=MaterialTheme.typography.titleLarge)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        listOf(true,false).forEach { apple ->
            val selected=classic==apple
            val shape=RoundedCornerShape(18.dp)
            Column(Modifier.weight(1f).clip(shape).background(p.onSurface.copy(alpha=.05f))
                .border(if(selected) 2.dp else 1.dp,if(selected)p.primary else p.onSurface.copy(alpha=.15f),shape)
                .clickable{AppSettings.spotifyChoice("classicPlayer",apple);classicPlayer.value=apple}.padding(8.dp)){
                AuraMiniature10(apple)
                Text((if(selected)"✓ " else "")+(if(apple)"Apple Music" else "Spotify"),Modifier.padding(6.dp),style=MaterialTheme.typography.labelLarge)
            }
        }
    }
    Text(androidx.compose.ui.res.stringResource(com.music.bitchord.R.string.aura19_ui_12),style=MaterialTheme.typography.titleMedium)
    listOf(true,false).forEach { sp ->
        val picked=motion && canvas==sp
        Surface(onClick={AppSettings.setDisableSpotifyCanvas(false);AppSettings.setPrioritizeSpotifyCanvas(sp);AppSettings.setAnimatedCanvas(true)},
            shape=RoundedCornerShape(18.dp),
            border=BorderStroke(if(picked) 2.dp else 1.dp,p.onSurface.copy(alpha=if(picked) .65f else .25f)),
            color=if(picked)p.primaryContainer else p.onSurface.copy(alpha=.13f),
            contentColor=if(picked)p.onPrimaryContainer else p.onSurface){
            Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){
                Text(if(sp)"Spotify Canvas" else "Apple Music · Immersive Artwork",Modifier.weight(1f))
                if(picked) Icon(Icons.Rounded.CheckCircle,com.music.bitchord.auraText12(com.music.bitchord.R.string.selected),tint=p.onPrimaryContainer)
                else RadioButton(selected=false,onClick=null)
            }
        }
    }
    if(!motion || (canvas && session.isBlank())) Text(
        androidx.compose.ui.res.stringResource(if(!motion) com.music.bitchord.R.string.aura19_motion else com.music.bitchord.R.string.aura19_web),
        style=MaterialTheme.typography.bodySmall)
    if(motion && canvas) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(androidx.compose.ui.res.stringResource(com.music.bitchord.R.string.aura19_ui_18),Modifier.weight(1f))
        Switch(autoHide, AppSettings::setSpotifyCanvasAutoHide)
    }
}

@Composable
internal fun AuraPriorityPicker(current:Boolean,ko:Boolean,close:()->Unit){
    val p=MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest=close){
        Surface(shape=RoundedCornerShape(28.dp),color=p.surface.copy(alpha=.96f),contentColor=p.onSurface,
            border=BorderStroke(1.dp,p.onSurface.copy(alpha=.16f))){
            Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(p.primary.copy(alpha=.12f),p.surface.copy(alpha=.1f)))).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_2),style=MaterialTheme.typography.titleLarge)
                listOf(true,false).forEach { sp ->
                    val selected=sp==current
                    val tint=if(sp) androidx.compose.ui.graphics.Color(0xff25bf72) else androidx.compose.ui.graphics.Color(0xffff5252)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if(selected)tint.copy(alpha=.15f) else p.onSurface.copy(alpha=.06f))
                        .clickable{if(!selected) DirectCatalog.prefer(sp);close()}.padding(14.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        if(sp) Icon(painterResource(Res.drawable.spotify_logo),null,Modifier.size(26.dp),tint=tint)
                        else Icon(Icons.Rounded.PlayArrow,null,Modifier.size(26.dp).background(tint,RoundedCornerShape(50)),tint=androidx.compose.ui.graphics.Color.White)
                        Column(Modifier.weight(1f)){
                            Text(if(sp)"Spotify · Soloist" else com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_3),style=MaterialTheme.typography.titleMedium)
                            Text(if(sp) (if(ko)"Spotify 원곡을 먼저 찾아요." else "Try Spotify first.") else (if(ko)"애드온과 YouTube Music을 먼저 사용해요." else "Try add-ons and YouTube Music first."),style=MaterialTheme.typography.bodySmall)
                        }
                        if(selected) Icon(Icons.Rounded.CheckCircle,com.music.bitchord.auraText12(com.music.bitchord.R.string.selected),tint=p.primary)
                    }
                }
                OutlinedButton(close,Modifier.fillMaxWidth()){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.close))}
            }
        }
    }
}

internal val albumOrders=linkedMapOf<List<String>,String>()
internal val exploreArt = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
internal data class AuraEntry(val kind:String,val id:String,val title:String,val artist:String,val art:String?,val song:Song?=null)
private fun JSONObject.picture():String? = optJSONArray("images")?.optJSONObject(0)?.optString("url")
internal fun spotifySong(row:JSONObject, parent:JSONObject?=null):Song? {
    val id=row.optString("id")
    if(!id.matches(Regex("[a-zA-Z0-9]{22}")) || !row.optBoolean("is_playable",true)) return null
    val album=row.optJSONObject("album") ?: parent
    val artists=row.optJSONArray("artists") ?: JSONArray()
    val sec=row.optInt("duration_ms")/1000
    val externalIds=row.optJSONObject("external_ids")
    return Song(DIRECT+id,row.optString("name"),(0 until artists.length()).joinToString(", "){artists.optJSONObject(it)?.optString("name").orEmpty()},
        album?.picture(),durationText=if(sec>0) "%d:%02d".format(java.util.Locale.ROOT,sec/60,sec%60) else null,
        albumName=album?.optString("name"),trackNumber=row.optInt("track_number").takeIf { it>0 },
        isrc=externalIds?.optString("isrc")?.takeIf { it.isNotBlank() },
        releaseDate=album?.optString("release_date")?.takeIf { it.isNotBlank() })
}
private fun Song.item()=AuraEntry("track",videoId,title,artist,thumbnailUrl,this)
private fun entries(items:JSONArray?,kind:String,album:JSONObject?=null):List<AuraEntry> {
    if(items==null) return emptyList()
    return (0 until items.length()).mapNotNull { idx ->
        val raw=items.optJSONObject(idx) ?: return@mapNotNull null
        val row=raw.optJSONObject("track") ?: raw.optJSONObject("item") ?: raw
        if(kind=="track") return@mapNotNull spotifySong(row,album)?.item()
        val id=row.optString("id")
        if(!id.matches(Regex("[a-zA-Z0-9]{22}"))) return@mapNotNull null
        AuraEntry(kind,id,row.optString("name"),row.optJSONArray("artists")?.optJSONObject(0)?.optString("name") ?: row.optJSONObject("owner")?.optString("display_name").orEmpty(),row.picture())
    }
}
internal suspend fun spotifyHits1769(term:String):List<AuraEntry> =
    catalog("search",term,null).distinctBy { it.kind to it.id }

internal suspend fun homeMixTracks21(id:String):List<Song> =
    catalog("playlist", "", AuraEntry("playlist",id,"","",null))
        .mapNotNull { it.song }.filter { it.videoId.startsWith(DIRECT) }

internal suspend fun firstPlayable21(rows:List<Song>, resolve:suspend (Song)->Song?):Pair<Int,Song>? {
    for ((index,row) in rows.withIndex()) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val found = try { resolve(row) }
            catch (e:kotlinx.coroutines.CancellationException) { throw e }
            catch (_:Exception) { null }
        if (found!=null) return index to found
    }
    return null
}

private suspend fun catalog(page:String,query:String,parent:AuraEntry?):List<AuraEntry> {
    if(parent?.kind=="playlist" && parent.id!=SpotifyLibrary.LIKED_ID){
        val web=Recommendations176.playlist(parent.id)
        if(web.isNotEmpty())return web.map{it.item()}
    }
    if(parent!=null) return when(parent.kind) {
        "artist" -> entries(JSONObject(spotifyRequest("artists/"+parent.id+"/albums?limit=20")).optJSONArray("items"),"album").distinctBy { it.id }
        "album" -> {
            val record=JSONObject(spotifyRequest("albums/"+parent.id))
            val tracks=record.getJSONObject("tracks")
            val rows=entries(tracks.optJSONArray("items"),"track",record).toMutableList()
            var offset=tracks.getJSONArray("items").length()
            while(offset in 1 until tracks.optInt("total")) {
                val more=JSONObject(spotifyRequest("albums/"+parent.id+"/tracks?limit=50&offset="+offset)).getJSONArray("items")
                if(more.length()==0) break
                rows.addAll(entries(more,"track",record))
                offset+=more.length()
            }
            val order=rows.mapNotNull { it.song?.videoId }
            if(order.isNotEmpty() && order.size==tracks.optInt("total")) {
                if(albumOrders.size>=30) albumOrders.remove(albumOrders.keys.first())
                albumOrders[order]=parent.id
            }
            rows
        }
        else -> DirectCatalog.tracks(parent.id).let { tracks ->
            if(parent.id==SpotifyLibrary.LIKED_ID) tracks.distinctBy { it.id } else tracks
        }.map { t ->
            Song(DIRECT+t.id,t.title,t.artist,t.imageUrl,albumName=t.album,durationText=t.durationMs.takeIf{it>0}?.let { "%d:%02d".format(java.util.Locale.ROOT,it/60000,it/1000%60) }).item()
        }
    }
    if(page=="search"){
        if(query.isBlank()) return emptyList()
        delay(220)
        val q=URLEncoder.encode(query.trim(),"UTF-8")
        val response=JSONObject(spotifyRequest("search?q="+q+"&type=artist,album,track,playlist&limit=10"))
        return listOf("artist","album","track","playlist").flatMap { type ->
            entries(response.optJSONObject(type+"s")?.optJSONArray("items"),type).distinctBy { it.id }
        }
    }
    if(page=="library") return collections17701()
    val picks=mutableListOf<AuraEntry>()
    try { picks+=entries(JSONObject(spotifyRequest("me/top/tracks?limit=20")).optJSONArray("items"),"track") }
    catch(e:CancellationException){throw e} catch(_:ConnectError){}
    if(picks.isEmpty()) picks+=entries(JSONObject(spotifyRequest("me/tracks?limit=20")).optJSONArray("items"),"track")
    val lists=try { DirectCatalog.playlists().filter { it.id!=SpotifyLibrary.LIKED_ID }.sortedBy { spotifyMixRank(it.name,it.owner) } }
        catch(e:CancellationException){throw e} catch(e:Exception){if(picks.isEmpty()) throw e else emptyList()}
    if(page=="home") exploreArt.value=(picks.mapNotNull{it.art}+lists.mapNotNull{it.imageUrl}).distinct()
    return lists.take(8).map { AuraEntry("playlist",it.id,it.name,it.owner.orEmpty(),it.imageUrl) }+picks
}

@Composable
internal fun SpotifyPages(page:String,query:String,padding:PaddingValues,play:(List<Song>,Int)->Unit,settings:()->Unit,device:()->Unit,root176:AuraEntry?=null,close176:()->Unit={}) {
    val stack=remember(page,query,root176){mutableStateListOf<AuraEntry>().apply{root176?.let {add(it)}}}
    val parent=stack.lastOrNull()
    BackHandler(parent!=null) { if(root176!=null && stack.size<=1) close176() else if(stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    var retry by remember { mutableIntStateOf(0) }
    var rows by remember(page,query,parent) {mutableStateOf<List<AuraEntry>>(emptyList())}
    var loading by remember(page,query,parent){mutableStateOf(true)}
    var error by remember(page,query,parent){mutableStateOf("")}
    LaunchedEffect(page,query,parent,retry){
        if(page=="home") return@LaunchedEffect
        loading=true;error=""
        try { val result=catalog(page,query,parent); ensureActive(); rows=result }
        catch(e:CancellationException){ throw e }
        catch(e:Exception){ error=(e as? ConnectError)?.detail ?: com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_77) }
        finally {if(isActive) loading=false}
    }
    val tracks=remember(rows){rows.mapNotNull { it.song }}
    var enhance176 by remember(parent){mutableStateOf(false)}
    LaunchedEffect(enhance176,parent,tracks){
        if(enhance176 && parent!=null && tracks.isNotEmpty()){
            try {
                val add=Recommendations176.enhance(parent.id,tracks)
                ensureActive()
                play(if(add.isEmpty()) tracks else Queue176(tracks.shuffled()).enhance(add,false),0)
            } finally {enhance176=false}
        }
    }
    if(page=="home"){
        LazyColumn(Modifier.fillMaxSize(),contentPadding=padding){
            item { Text("Aurasona",Modifier.padding(18.dp),color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.headlineLarge) }
            item { CombinedRail(page,query,play=play,settings=settings) }
        }
        return
    }
    key(page,parent,query) {
        LazyColumn(Modifier.fillMaxSize(),contentPadding=padding) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(parent!=null) TextButton({if(root176!=null && stack.size<=1) close176() else if(stack.isNotEmpty()) stack.removeAt(stack.lastIndex)}) {Text(("‹ " + com.music.bitchord.auraText12(com.music.bitchord.R.string.back)))}
                    Text(parent?.title ?: when(page){"home"->com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_78);"library"->com.music.bitchord.auraText12(com.music.bitchord.R.string.library);else->com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_79)},Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.titleLarge,maxLines=2)
                    if(page=="library" && parent==null) TextButton(device){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_29))}
                    TextButton(settings){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.accounts))}
                }
                if(parent?.kind=="playlist" && tracks.size>=3)
                    TextButton({enhance176=true},enabled=!enhance176){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_31))}
                if(loading || enhance176) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if(error.isNotEmpty() || rows.isEmpty()) Column(Modifier.padding(20.dp)){
                    Text(error.ifBlank { if(page=="search" && query.isBlank()) com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_80) else com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_81) })
                    if(error.isNotEmpty()) TextButton({retry++}){Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.retry))}
                }
            }
            itemsIndexed(rows){i,row->
                if(i==0 || rows[i-1].kind!=row.kind) Text(when(row.kind){"artist"->com.music.bitchord.auraText12(com.music.bitchord.R.string.artist);"album"->com.music.bitchord.auraText12(com.music.bitchord.R.string.album);"playlist"->com.music.bitchord.auraText12(com.music.bitchord.R.string.playlist);else->com.music.bitchord.auraText12(com.music.bitchord.R.string.songs)},Modifier.padding(start=18.dp,top=16.dp,bottom=6.dp),style=MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().clickable {
                    if(row.song!=null) play(tracks,rows.take(i).count { it.song!=null }) else stack.add(row)
                }.padding(horizontal=18.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                    AsyncImage(row.art,null,Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),contentScale=ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(start=14.dp)) {
                        Text(row.title,color=MaterialTheme.colorScheme.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                        if(row.artist.isNotBlank()) Text(row.artist,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpotifyHeart(song:Song) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val scope=rememberCoroutineScope()
    val id=song.videoId.removePrefix(DIRECT)
    val uri=android.net.Uri.encode("spotify:track:"+id)
    var saved by remember(id){mutableStateOf<Boolean?>(null)}
    var busy by remember(id){mutableStateOf(false)}
    LaunchedEffect(id) {
        try { saved=JSONArray(spotifyRequest("me/library/contains?uris="+uri)).getBoolean(0) }
        catch(e:CancellationException){throw e} catch(_:Exception){}
    }
    IconButton(enabled=!busy,onClick={
        busy=true
        scope.launch {
            try {
                val previous=saved ?: JSONArray(spotifyRequest("me/library/contains?uris="+uri)).getBoolean(0)
                spotifyRequest("me/library?uris="+uri,if(previous) "DELETE" else "PUT")
                saved=!previous
            } catch(e:CancellationException){throw e} catch(e:Exception){
                android.widget.Toast.makeText(context,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_82),1).show()
            } finally {busy=false}
        }
    }) { Icon(if(saved==true) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_83)) }
}

internal fun cleanAuraTitle(title:String) =
    title.replace(Regex("""(?i)[(\[]\s*(?:(?:official\s+)?(?:music\s+video|audio|video|mv|lyrics?|visualizer)|(?:feat\.?|ft\.?)\s+[^)\]]+)\s*[)\]]""")," ")
        .replace(Regex("""\s+""")," ").trim().ifBlank { title }

@Composable
internal fun CombinedRail(page:String, query:String, localPicks:List<Song> = emptyList(), play:(List<Song>,Int)->Unit, settings:()->Unit) {
    val stack=remember(page,query){mutableStateListOf<AuraEntry>()}
    val parent=stack.lastOrNull()
    var attempt by remember { mutableIntStateOf(0) }
    var rows by remember(page,query,parent) { mutableStateOf<List<AuraEntry>>(emptyList()) }
    var pending by remember(page,query,parent) { mutableStateOf(true) }
    var message by remember(page,query,parent) { mutableStateOf("") }
    LaunchedEffect(page,query,parent,attempt) {
        pending=true;message=""
        try {
            val result=catalog(page,query,parent)
            ensureActive()
            rows=result
        } catch(e:CancellationException){throw e}
        catch(e:Exception){message=(e as? ConnectError)?.detail ?: com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_84)}
        finally {if(isActive) pending=false}
    }
    val tracks=remember(rows){ rows.mapNotNull { it.song } }
    BackHandler(parent!=null){ if(stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
            if(parent!=null) TextButton({if(stack.isNotEmpty()) stack.removeAt(stack.lastIndex)}) {Text(("‹ " + com.music.bitchord.auraText12(com.music.bitchord.R.string.back)))}
            Text(if(parent==null) when(page){"home"->com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_85); "library"->com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_86);else->com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_30)} else parent.title,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(page!="home") TextButton(settings){ Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.accounts)) }
        }
        when {
            pending -> LinearProgressIndicator(Modifier.fillMaxWidth())
            message.isNotEmpty() -> TextButton({attempt++}) { Text(message+(" · " + com.music.bitchord.auraText12(com.music.bitchord.R.string.retry))) }
            rows.isEmpty() -> Text(com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_87),Modifier.padding(horizontal=16.dp))
            else -> key(query,parent) {
                val local = if(page=="home" && parent==null) localPicks.map { it.item() } else emptyList()
                val merged = if(local.isEmpty()) rows else {
                    val songs=rows.filter { it.song!=null }
                    val mixed=(0 until maxOf(local.size,songs.size)).flatMap { idx -> listOfNotNull(songs.getOrNull(idx),local.getOrNull(idx)) }
                    rows.filter { it.song==null } + mixed.distinctBy { it.title.trim().lowercase() to it.artist.trim().lowercase() }
                }
                merged.groupBy { it.kind }.forEach { (kind, group) ->
                if(parent==null && page=="home") Text(if(kind=="playlist") com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_88) else com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_89),Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.titleMedium)
                LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(group){i,row->
                        Column(Modifier.width(130.dp).clickable {
                            if(row.song==null) stack.add(row)
                            else play(group.mapNotNull{it.song},i)
                        }){
                            Box(Modifier.size(130.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                AsyncImage(row.art,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                                if(row.kind=="playlist") Icon(painterResource(Res.drawable.spotify_logo),"Spotify",
                                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(21.dp)
                                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha=.60f),androidx.compose.foundation.shape.CircleShape).padding(2.dp),
                                    tint=androidx.compose.ui.graphics.Color.White)
                            }
                            Text(row.title,Modifier.padding(top=7.dp),color=MaterialTheme.colorScheme.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                            val category=when(row.kind){"artist"->com.music.bitchord.auraText12(com.music.bitchord.R.string.artist);"album"->com.music.bitchord.auraText12(com.music.bitchord.R.string.album);"playlist"->com.music.bitchord.auraText12(com.music.bitchord.R.string.playlist);else->com.music.bitchord.auraText12(com.music.bitchord.R.string.songs)}
                            Text(category+if(row.artist.isBlank()) "" else " · "+row.artist,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

internal fun auraByline(raw:String):String {
    val tags=setOf("노래","곡","음악","뮤직비디오","동영상","song","songs","track","music","video","music video","楽曲","曲","歌曲","canción","chanson")
    return raw.split(Regex("""[•‧|·]""")).map { it.trim().replace(Regex("""(?i)\s*-\s*topic$"""),"").trim() }
        .firstOrNull { it.isNotBlank() && it.lowercase() !in tags && !it.matches(Regex("""(?:\d+:){1,2}\d{2}""")) }.orEmpty()
}

internal object AuraCatalog {
    private val recordings175=LinkedHashMap<String,Song>()
    fun known175(id:String)=synchronized(recordings175){recordings175[id]}
    private fun keep175(song:Song)=synchronized(recordings175) {
        recordings175[song.videoId]=song
        if(recordings175.size>512) recordings175.remove(recordings175.keys.first())
    }
    suspend fun repair(s:Song):Song {
        if(s.videoId.startsWith(DIRECT)) {
            val latest=SpotifyDeck.current.value?.takeIf { it.videoId==s.videoId } ?: s
            return if(latest.artist.isBlank() || latest.title=="Spotify")
                NativeMusic.queueArt(latest) else latest
        }
        val credit=auraByline(s.artist)
        if(credit.isNotBlank()) return if(credit==s.artist) s else s.copy(artist=credit)
        val info=if(s.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) withTimeoutOrNull(3500L) {
            YtMusicRepository.trackLinks(s.videoId).getOrNull()
        } else null
        val who=auraByline(info?.artist.orEmpty()).ifBlank {
            (info?.artists.orEmpty()+s.artists).map { auraByline(it.name) }.filter { it.isNotBlank() }.distinct().joinToString(", ")
        }
        val creditFromTitle=if(who.isBlank() && s.title.contains(" - ")) auraByline(s.title.substringBefore(" - ")).takeIf {it.length in 2..70} else null
        return s.copy(artist=creditFromTitle ?: who,albumName=s.albumName ?: info?.albumName,
            thumbnailUrl=s.thumbnailUrl ?: info?.thumbnailUrl,durationText=s.durationText ?: info?.durationText)
    }
    private suspend fun <T> read(block:suspend ()->List<T>):List<T> = try {
        withTimeoutOrNull(8500L) { block() }.orEmpty()
    } catch(e:CancellationException){throw e} catch(_:Exception){emptyList()}
    suspend fun search(term:String):List<Song> = read {
        val q=URLEncoder.encode(term,"UTF-8")
        val r=JSONObject(spotifyRequest("search?q=$q&type=track&limit=10"))
        entries(r.optJSONObject("tracks")?.optJSONArray("items"),"track").mapNotNull {it.song}
    }
    private suspend fun playlist(term:String):List<Song> = read {
        val q=URLEncoder.encode(term,"UTF-8")
        val r=JSONObject(spotifyRequest("search?q=$q&type=playlist&limit=5"))
        val hits=entries(r.optJSONObject("playlists")?.optJSONArray("items"),"playlist")
        var songs=emptyList<Song>()
        for(hit in hits.take(2)) {
            songs=read { catalog("playlist","",hit).mapNotNull { it.song }.take(40) }
            if(songs.isNotEmpty()) break
        }
        songs
    }
    suspend fun mood(term:String):List<Song> {
        if(!ConnectAuth.signed.value) return emptyList()
        val rows=kotlinx.coroutines.withTimeoutOrNull(5000L){playlist(term+" mix")}.orEmpty()
        return rows.ifEmpty { search(term) }
    }
    suspend fun youtube(term:String):List<Song> = read {
        val result = YtMusicRepository.searchPage(
            term.trim(),
            SearchFilter.SONGS,
            anonymous = false
        )

        result.onFailure {
            android.util.Log.w(
                "AuraMatch",
                "YouTube search failed: ${it.javaClass.simpleName}"
            )
        }

        val tracks = result.getOrNull()?.rows.orEmpty()
            .mapNotNull { row ->
                when (row) {
                    is SearchResult.Track -> row.song
                    is SearchResult.TopTrack -> row.song
                    else -> null
                }
            }
            .filterNot { it.isVideo }
            .distinctBy { it.videoId }

        android.util.Log.i(
            "AuraMatch",
            "Signed search: $term / ${tracks.size} tracks"
        )

        tracks
    }

    suspend fun matchYoutube(input: Song): Song? = coroutineScope {
        val spKey = "sp:" + input.videoId.removePrefix(DIRECT)
        AppSettings.mappedTrack(spKey)?.let { id ->
            val mapped = known175(id) ?: input.copy(videoId = id)
            com.music.bitchord.data.canvas.CanvasRepository.linkIdentity(input, mapped)
            return@coroutineScope mapped
        }

        val target = TrackMatcher.targetOf(input)
        val artist = TrackMatcher.primaryArtist(input.artist)
        val title = auraSearchTitle(input.title, artist)

        // 1. Fast Path: ISRC + 기본 제목/아티스트 병렬 검색
        val fastQueries = listOfNotNull(
            input.isrc?.takeIf { it.isNotBlank() },
            "$title $artist".trim().takeIf { it.isNotBlank() }
        ).distinct()

        val candidates = linkedMapOf<String, Song>()
        fastQueries.map { q -> async { youtube(q) } }
            .awaitAll()
            .flatten()
            .forEach { candidates.putIfAbsent(it.videoId, it) }

        // Fast Path에서 85점 이상 확정 시 즉시 종료
        val hasStrongHit = candidates.values.any { rankRecording(input, it, artist, title) >= 85 }

        // 2. Fallback Path: 다국어/불일치 대비 (아티스트+앨범, 아티스트 단독 보장)
        if (!hasStrongHit) {
            val fallbackQueries = (
                    listOf(
                        listOf(artist, input.albumName).filter { !it.isNullOrBlank() }.joinToString(" "),
                        artist,
                        title
                    ) + TrackMatcher.queries(target)
                    ).filter { it.isNotBlank() }
                .distinctBy { auraWords(it) }
                .filterNot { it in fastQueries }
                .take(4)

            fallbackQueries.map { q -> async { youtube(q) } }
                .awaitAll()
                .flatten()
                .forEach { candidates.putIfAbsent(it.videoId, it) }
        }

        val ranked = candidates.values.mapNotNull { hit ->
            val direct = rankRecording(input, hit, artist, title)
            if (direct >= 0) hit to direct else null
        }.toMutableList()

        // 3. 제목 불일치 후보: 4개 초과 시 포기하지 않고 상위 4개만 병렬로 앨범아트 검증
        val translated = candidates.values
            .filter { needsArtworkEvidence(input, it, artist, title) }
            .take(4)

        val artMatches = translated.map { hit ->
            async {
                if (artworkVisuallySimilar(input.thumbnailUrl, hit.thumbnailUrl)) {
                    val score = rankRecording(input, hit, artist, title, artworkSimilar = true)
                    if (score >= 0) hit to score else null
                } else null
            }
        }.awaitAll().filterNotNull()

        ranked += artMatches

        val match = chooseRecordingMatch(ranked) ?: return@coroutineScope null
        // 양방향 영구 캐시 저장
        AppSettings.mappedTrack(spKey, match.videoId)
        AppSettings.mappedTrack("yt:" + match.videoId, input.videoId)
        com.music.bitchord.data.canvas.CanvasRepository.linkIdentity(input, match)
        match
    }

    private fun rows(label:String,songs:List<Song>)=HomeShelf(label,songs.distinctBy {it.videoId}.map {
        keep175(it)
        ShelfItem(it.title,it.artist,it.thumbnailUrl,it.videoId,null,it.isVideo)
    },"Spotify",layout=ShelfLayout.LIST)
    suspend fun explore(item:MoodGenre):List<HomeShelf> {
        val query=when(item.browseId.removePrefix("discover/")){
            "KR"->"Top 50 South Korea"
            "ZZ"->"Top 50 Global"
            "US"->"Top 50 USA"
            "JP"->"Top 50 Japan"
            "new"->"New Music Friday"
            "weekly"->"Discover Weekly"
            "daily"->"Daily Mix"
            "trends"->"Viral 50 Global"
            else->item.title
        }
        val tracks=kotlinx.coroutines.withTimeoutOrNull(5500L){playlist(query)}.orEmpty()
        if(tracks.isNotEmpty()) return listOf(rows(item.title,tracks))
        val related=search(query)
        return if(related.isEmpty()) emptyList() else listOf(rows(if(java.util.Locale.getDefault().language=="ko") "관련 검색 · "+query else "Related · "+query,related))
    }
    suspend fun home(only:Boolean,emit:(List<HomeShelf>,List<HomeShelf>)->Unit) {
        val ko=java.util.Locale.getDefault().language=="ko"
        val shelves=mutableListOf<HomeShelf>()
        val genres=mutableListOf<HomeShelf>()
        fun publish() {
            exploreArt.value=(shelves+genres).flatMap { it.items }.mapNotNull { it.thumbnailUrl }.distinct()
            emit(shelves.toList(),genres.toList())
        }
        suspend fun fetch(path:String)=read {
            entries(JSONObject(spotifyRequest(path)).optJSONArray("items"),"track").mapNotNull {it.song}
        }
        val top=fetch("me/top/tracks?time_range=short_term&limit=20").ifEmpty {
            fetch("me/top/tracks?limit=20")
        }
        if(top.isNotEmpty()) {
            shelves+=rows(if(only) (if(ko)"스피드 다이얼" else "Speed dial") else (com.music.bitchord.auraText12(com.music.bitchord.R.string.aur12_89)),top)
            publish()
        }
        val recent=fetch("me/player/recently-played?limit=20")
        if(recent.isNotEmpty()) { shelves+=rows(YtMusicRepository.RECENT_TITLE,recent);publish() }
        val mixes=read { DirectCatalog.mixes() }.filter { spotifyMixRank(it.name,it.owner)<=1 }
        if(mixes.isNotEmpty()) {
            shelves+=HomeShelf(if(ko)"나를 위한 믹스" else "Made for you",mixes.take(10).map {
                ShelfItem(it.name,it.owner.orEmpty(),it.imageUrl,null,SPOTIFY_PAGE_PREFIX+it.id)
            },"Spotify")
            publish()
        }
        if(only) {
            val seen=(top+recent).map {it.videoId}.toSet()
            val classics=fetch("me/top/tracks?time_range=long_term&limit=30").filterNot {it.videoId in seen}
            if(classics.isNotEmpty()){shelves+=rows(if(ko)"다시 듣는 음악" else "Rediscover",classics);publish()}
        }
        if(!only && shelves.isNotEmpty()) return
        val artist=(top+recent).firstOrNull()?.artist?.substringBefore(",")
        if(!artist.isNullOrBlank()) {
            val more=search("artist:\"$artist\"").filter { song->top.none { it.videoId==song.videoId } }
            if(more.isNotEmpty()){shelves+=rows(artist,more);publish()}
        }
        val fresh=search("tag:new").ifEmpty {search("year:"+java.util.Calendar.getInstance().get(java.util.Calendar.YEAR))}
        if(fresh.isNotEmpty()){shelves+=rows(if(ko)"최신 발매곡" else "New releases",fresh);publish()}
        if(only && !ConnectAuth.signed.value) for(tag in listOf("pop","jazz","rock","k-pop","hip-hop","electronic","classical")) {
            delay(350)
            val list=search("genre:\"$tag\"")
            if(list.isNotEmpty()){genres+=rows(tag.replaceFirstChar { it.uppercase() },list);publish()}
        }
    }
}


@Composable
internal fun SourceDialog173(trackId:String,now:String,close:()->Unit,choose:(String)->Unit) {
    val colors=MaterialTheme.colorScheme
    val sources=SourceRegistry.activeForPlayback().distinctBy{it.configId}
    val signed by ConnectAuth.signed.collectAsState()
    val output174 by com.music.bitchord.playback.dlna.DlnaOutput.state.collectAsState()
    val choices=buildList<Pair<String,String>> {
        if(signed && !output174.active && !com.music.bitchord.playback.cast.CastController.state.value.casting) add("sp:solo" to "Spotify · Soloist")
        for(src in sources) add(src.configId to if(src.kind==SourceKind.YOUTUBE) "YouTube Music"
            else SourceRegistry.config(src.configId)?.displayName ?: src.configId)
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val displayNow = now.trim().takeUnless { it.isBlank() || it == "♫" }
    val currentKey = choices.firstOrNull { (id, label) ->
        when {
            id == "sp:solo" -> now.startsWith("Spotify · Soloist", true)
            sources.any { it.configId == id && it.kind == SourceKind.YOUTUBE } -> now.startsWith("YouTube", true)
            else -> label.equals(displayNow, true) || id.equals(displayNow, true)
        }
    }?.first
    val ordered = choices.sortedBy { if (it.first == currentKey) 0 else 1 }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = close,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape13 = RoundedCornerShape(30.dp)
        Surface(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp)
                .widthIn(max = 422.dp).fillMaxWidth().heightIn(max = 540.dp),
            shape = shape13,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.onSurface.copy(alpha = .12f)),
            shadowElevation = 12.dp
        ) {
            Column(Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(colors.primary.copy(alpha = .105f), colors.surface, colors.surface)
            )).verticalScroll(rememberScrollState()).padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(ctx.getString(com.music.bitchord.R.string.aura13_source),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text(ctx.getString(com.music.bitchord.R.string.aura13_track),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    IconButton(onClick = close) {
                        Icon(Icons.Rounded.Close, ctx.getString(com.music.bitchord.R.string.close),
                            Modifier.size(32.dp).background(colors.onSurface.copy(alpha = .07f),
                                androidx.compose.foundation.shape.CircleShape).padding(7.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (currentKey == null && displayNow != null) {
                    Text(ctx.getString(com.music.bitchord.R.string.aura13_current) + "  ·  " + displayNow,
                        Modifier.padding(start = 4.dp, bottom = 10.dp), color = colors.primary,
                        style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val ytKey=if(trackId.startsWith(DIRECT)) AppSettings.manualSpotify("sp:"+trackId.removePrefix(DIRECT)) else trackId
                if(ytKey!=null && AppSettings.manualSpotify(ytKey)!=null) {
                    TextButton(onClick={AppSettings.linkSpotify(ytKey,null);close()}) {
                        Text(if(ctx.resources.configuration.locales[0].language=="ko") "이 곡의 직접 연결 해제" else "Unlink this recording")
                    }
                }
                ordered.forEach { (key, label) ->
                    val active = key == currentKey
                    val spotify = key == "sp:solo"
                    val yt = sources.any { it.configId == key && it.kind == SourceKind.YOUTUBE }
                    val tone = when {
                        spotify -> androidx.compose.ui.graphics.Color(0xFF1ED760)
                        yt -> androidx.compose.ui.graphics.Color(0xFFFF414D)
                        else -> colors.primary
                    }
                    val capsule = RoundedCornerShape(20.dp)
                    val wash = if (active) tone.copy(alpha = .135f) else colors.onSurface.copy(alpha = .045f)
                    val outline = if (active) tone.copy(alpha = .55f) else colors.onSurface.copy(alpha = .07f)
                    val action = if (active) Modifier else Modifier.clickable(
                        role = androidx.compose.ui.semantics.Role.Button, onClick = { choose(key) })
                    Row(Modifier.fillMaxWidth().clip(capsule).background(wash)
                        .border(1.dp, outline, capsule).then(action)
                        .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(38.dp).background(
                            if (spotify) androidx.compose.ui.graphics.Color(0xff101612)
                            else if (yt) androidx.compose.ui.graphics.Color(0xffcf1830)
                            else colors.primary.copy(alpha = .13f), androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (spotify) Icon(painterResource(Res.drawable.spotify_logo), null,
                                Modifier.size(24.dp), tint = tone)
                            else Icon(if (yt) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote,
                                null, Modifier.size(22.dp),
                                tint = if (yt) androidx.compose.ui.graphics.Color.White else tone)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label, color = colors.onSurface, style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (active) Text(ctx.getString(com.music.bitchord.R.string.aura13_current),
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                        Icon(if (active) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,
                            null, Modifier.size(21.dp), tint = if (active) colors.onSurface else colors.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (ordered.isEmpty()) Text(ctx.getString(com.music.bitchord.R.string.aura13_empty),
                    Modifier.padding(8.dp), color = colors.onSurfaceVariant)
                if (signed && output174.active) Text(ctx.getString(com.music.bitchord.R.string.aura13_dlna),
                    Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}


// Each endpoint can fail independently. Never modify the source libraries.
private suspend fun collections17701(): List<AuraEntry> = supervisorScope {
    suspend fun safe(load:suspend ()->List<AuraEntry>):List<AuraEntry> = try {
        load()
    } catch(e:CancellationException) { throw e } catch(_:Exception) { emptyList() }
    val lists=async(Dispatchers.IO) { safe {
        DirectCatalog.playlists().map { AuraEntry("playlist",it.id,it.name,it.owner.orEmpty(),it.imageUrl) }
    } }
    val others=listOf("album","artist").map { kind -> async(Dispatchers.IO) {
        withTimeoutOrNull(12000L) {
        val out=mutableListOf<AuraEntry>()
        var cursor=""
        var offset=0
        while(offset<10000) {
            val endpoint=if(kind=="album") "me/albums?limit=50&offset="+offset
                else "me/following?type=artist&limit=50"+if(cursor.isEmpty()) "" else "&after="+cursor
            val page=try {
                val data=JSONObject(spotifyRequest(endpoint))
                if(kind=="artist") data.getJSONObject("artists") else data
            } catch(e:CancellationException){throw e} catch(_:Exception){break}
            val items=page.optJSONArray("items") ?: break
            if(items.length()==0) break
            if(kind=="album") {
                val albums=JSONArray()
                for(i in 0 until items.length()) items.optJSONObject(i)?.optJSONObject("album")?.let {albums.put(it)}
                out.addAll(entries(albums,kind))
            } else out.addAll(entries(items,kind))
            offset+=items.length()
            if(page.isNull("next")) break
            if(kind=="artist"){
                val next=page.optJSONObject("cursors")?.optString("after").orEmpty()
                if(next==cursor || !next.matches(Regex("[a-zA-Z0-9]{22}"))) break
                cursor=next
            }
        }
        out
        }.orEmpty()
    } }
    val result=(lists.await()+others.flatMap { it.await() }).distinctBy { it.kind to it.id }
    if(result.isEmpty()) throw IllegalStateException("Spotify library unavailable")
    result
}

@Composable
internal fun library17701(
    base:com.music.bitchord.data.model.UiState<com.music.bitchord.data.model.LibraryPage>,
    enabled:Boolean, account:Any?, token:Any?, refreshing:Boolean
):com.music.bitchord.data.model.UiState<com.music.bitchord.data.model.LibraryPage> {
    if(!enabled) return base
    return key(account,token) {
        var extra by remember { mutableStateOf<List<AuraEntry>>(emptyList()) }
        LaunchedEffect(refreshing) {
            if(!refreshing) try {
                val rows=collections17701()
                ensureActive()
                extra=rows
            } catch(e:CancellationException){throw e} catch(_:Exception){ /* retain last successful page */ }
        }
        remember(base,extra) {
            val page=(base as? com.music.bitchord.data.model.UiState.Success)?.data
            if(page==null && extra.isEmpty()) base else {
                val source=page ?: com.music.bitchord.data.model.LibraryPage(emptyList(),emptyList(),emptyList())
                val shelves=source.shelves.toMutableList()
                val playlists=com.music.bitchord.data.YtMusicRepository.PLAYLISTS_SHELF
                for((kind,entries) in extra.groupBy {it.kind}) {
                    val title=when(kind){"playlist"->playlists;"album"->"앨범";else->"아티스트"}
                    val at=shelves.indexOfFirst { shelf ->
                        val name=shelf.title.trim().lowercase()
                        when(kind) {
                            "playlist" -> shelf.title==playlists
                            "album" -> name in listOf("앨범","저장한 앨범","albums","saved albums")
                            else -> name in listOf("아티스트","구독한 아티스트","artists","subscriptions")
                        }
                    }
                    val old=shelves.getOrNull(at) ?: com.music.bitchord.data.model.HomeShelf(title,emptyList())
                    val added=entries.map { row ->
                        com.music.bitchord.data.model.ShelfItem(row.title,
                            listOf("Spotify",row.artist).filter {it.isNotBlank()}.distinct().joinToString(" · "),
                            row.art,null,"spotify:"+kind+":"+row.id)
                    }
                    val seen=hashSetOf<String>()
                    val merged=buildList<com.music.bitchord.data.model.ShelfItem> {
                        for(i in 0 until maxOf(old.items.size,added.size)) {
                            for(item in listOfNotNull(old.items.getOrNull(i),added.getOrNull(i))) {
                                val id=item.browseId ?: item.videoId
                                if(id.isNullOrBlank() || seen.add(id)) add(item)
                            }
                        }
                    }
                    val updated=old.copy(items=merged)
                    if(at<0) shelves.add(updated) else shelves[at]=updated
                }
                com.music.bitchord.data.model.UiState.Success(source.copy(shelves=shelves,
                    likedSongs=source.likedSongs.distinctBy { it.videoId },
                    librarySongs=source.librarySongs.distinctBy { it.videoId }))
            }
        }
    }
}

@Composable
internal fun ManualTrackSheet(song:Song, spotify:Boolean, close:()->Unit, pick:(Song)->Unit) {
    val service=if(spotify) "Spotify" else "YouTube"
    val ko=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="ko"
    var query by remember { mutableStateOf(song.title+" "+song.artist.substringBefore(",")) }
    var request by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf(emptyList<Song>()) }
    LaunchedEffect(request) {
        if(request==0) return@LaunchedEffect
        busy=true
        val term=query.trim()
        matches=if(spotify) AuraCatalog.search(term) else AuraCatalog.youtube(term)
        busy=false
    }
    androidx.compose.ui.window.Dialog(onDismissRequest=close) {
        val shape=RoundedCornerShape(30.dp)
        Column(Modifier.fillMaxWidth().imePadding().heightIn(max=550.dp).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xf0464755),Color(0xf51c1e28),Color(0xef293038))))
            .border(1.dp,Color.White.copy(alpha=.26f),shape).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(if(ko)"자동으로 같은 곡을 찾지 못했어요" else "No automatic match",color=Color.White,style=MaterialTheme.typography.titleMedium)
            Text(song.title+" · "+song.artist,color=Color.LightGray,maxLines=2)
            if(request>0) {
                OutlinedTextField(query,{query=it},singleLine=true,modifier=Modifier.fillMaxWidth(),
                    shape=RoundedCornerShape(18.dp),colors=OutlinedTextFieldDefaults.colors(
                        focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Color.White,unfocusedBorderColor=Color.Gray))
            }
            Button(onClick={request++},enabled=!busy && query.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
                Text(if(ko)"${service}에서 직접 찾기" else "Find on $service")
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(request>0) {
                Text(if(matches.isEmpty()) (if(ko)"검색 결과가 없어요. 검색어를 바꿔 보세요." else "No results. Try another search.")
                    else if(ko)"곡을 선택하면 두 소스가 연결돼요." else "Select a recording to remember this link.",color=Color.LightGray,style=MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f,fill=false)) {
                    items(matches.size) { i ->
                        val hit=matches[i]
                        Row(Modifier.fillMaxWidth().clickable {pick(hit)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(hit.thumbnailUrl,null,Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(horizontal=9.dp)) {
                                Text(hit.title,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(listOfNotNull(hit.artist,hit.albumName).joinToString(" · "),color=Color.LightGray,style=MaterialTheme.typography.bodySmall,maxLines=2)
                            }
                            Text(hit.durationText.orEmpty(),color=Color.LightGray)
                        }
                    }
                }
            }
            TextButton(onClick=close,modifier=Modifier.align(Alignment.End)){ Text(if(ko)"닫기" else "Close",color=Color.White) }
        }
    }
}
