package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal object Recommendations176 {
    private val valid=Regex("[A-Za-z0-9]{22}")
    suspend fun playlist(id:String):List<Song> = safe {
        if(!valid.matches(id))return@safe emptyList()
        val rows=mutableListOf<Song>()
        var offset=0
        while(offset<10000) {
            val payload=buildJsonObject {
                put("operationName","fetchPlaylistContents")
                putJsonObject("variables"){
                    put("uri","spotify:playlist:"+id);put("offset",offset);put("limit",50)
                    put("includeEpisodeContentRatingsV2",true)
                }
                putJsonObject("extensions"){putJsonObject("persistedQuery"){put("version",1);put("sha256Hash","8964e8eafb21aa992a7d951d256d83285c04be2105d209262901de70cb97584a")}}
            }
            val req=Request.Builder().url("https://api-partner.spotify.com/pathfinder/v2/query")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            val raw=PersonalFeed.read(req) ?: return@safe emptyList()
            val content=Json.parseToJsonElement(raw).node("data").node("playlistV2").node("content")
            val items=content.array("items")
            for(item in items){
                val t=item.node("itemV2").node("data") ?: item.node("item").node("data")
                val track=t.str("uri").removePrefix("spotify:track:")
                if(!valid.matches(track)||t.str("name").isBlank())continue
                val album=t.node("albumOfTrack")
                val sec=(t.node("duration").str("totalMilliseconds").toIntOrNull() ?: 0)/1000
                rows+=Song(DIRECT+track,t.str("name"),t.node("artists").array("items").joinToString(", "){it.node("profile").str("name")},
                    album.node("coverArt").array("sources").firstOrNull().str("url"),albumName=album.str("name"),
                    durationText=if(sec>0)"%d:%02d".format(java.util.Locale.ROOT,sec/60,sec%60) else null,
                    playbackSourceId="spotify:playlist:"+id)
            }
            offset+=items.size
            if(items.isEmpty() || offset >= (content.str("totalCount").toIntOrNull() ?: offset))break
        }
        rows
    }
    private suspend fun safe(block:suspend ()->List<Song>):List<Song> = try {
        withContext(Dispatchers.IO){withTimeoutOrNull(18000L){block()}}.orEmpty()
    } catch(e:CancellationException){throw e} catch(_:Exception){emptyList()}
    private suspend fun ids(uri:String):List<String>{
        val req=Request.Builder().url("https://spclient.wg.spotify.com/context-resolve/v1/"+uri).build()
        val data=Json.parseToJsonElement(PersonalFeed.read(req) ?: return emptyList())
        return data.array("pages").flatMap{it.array("tracks")}.map{it.str("uri")}
            .filter{it.startsWith("spotify:track:")}.map{it.substringAfterLast(':')}.filter{valid.matches(it)}.distinct()
    }
    private suspend fun hydrate(ids:List<String>):List<Song>{
        if(ids.isEmpty())return emptyList()
        val rows=JSONObject(spotifyRequest("tracks?ids="+ids.take(50).joinToString(","))).getJSONArray("tracks")
        return (0 until rows.length()).mapNotNull {rows.optJSONObject(it)?.let {t->spotifySong(t)}}
    }
    suspend fun enhance(id:String,original:List<Song>)=safe {
        if(!valid.matches(id))return@safe emptyList()
        val uri="spotify:playlist:"+id
        val exclude=original.map{it.videoId.removePrefix(DIRECT)}.toSet()+ids(uri)
        hydrate(ids(uri+"?spotify-apply-lenses=enhance").filterNot{it in exclude}.take(original.size/3))
    }
    suspend fun radio(seed:Song)=safe {
        val id=DirectCatalog.match(seed)?.videoId?.removePrefix(DIRECT) ?: return@safe emptyList()
        if(!valid.matches(id))return@safe emptyList()
        hydrate(ids("spotify:station:track:"+id).filterNot{it==id})
    }
}
internal class Queue176<T>(items:List<T>,current:Int=0){
    data class Entry<T>(val id:Long,val value:T,val queued:Boolean)
    private var serial=0L
    private val order=items.map{Entry(++serial,it,false)}.toMutableList()
    val currentId=order.getOrNull(current)?.id
    fun entries()=order.toList()
    fun move(id:Long,to:Int) {
        val i=order.indexOfFirst{it.id==id}
        if(i>=0 && to in order.indices)order.add(to,order.removeAt(i))
    }
    fun remove(id:Long){if(id!=currentId)order.removeAll{it.id==id}}
    fun reserve(track:T){
        var i=order.indexOfFirst{it.id==currentId}+1
        while(order.getOrNull(i)?.queued==true)i++
        order.add(i,Entry(++serial,track,true))
    }
    fun enhance(suggestions:List<T>,shuffle:Boolean=true):List<T>{
        val start=order.indexOfFirst{it.id==currentId}
        if(start<0)return emptyList()
        val slots=(start+1 until order.size).filterNot{order[it].queued}
        if(shuffle)slots.map{order[it]}.shuffled().forEachIndexed{i,e->order[slots[i]]=e}
        val extra=suggestions.iterator()
        var count=1
        var i=start+1
        while(i<order.size && extra.hasNext()){
            if(!order[i++].queued && ++count%3==0){
                while(order.getOrNull(i)?.queued==true)i++
                order.add(i++,Entry(++serial,extra.next(),false))
            }
        }
        return order.map{it.value}
    }
}

internal object Matches176 {
    private class Db(ctx:android.content.Context):android.database.sqlite.SQLiteOpenHelper(ctx,"matches176.db",null,1){
        override fun onCreate(db:android.database.sqlite.SQLiteDatabase){
            db.execSQL("CREATE TABLE matches(k TEXT PRIMARY KEY,v TEXT NOT NULL,t INTEGER NOT NULL)")
        }
        override fun onUpgrade(db:android.database.sqlite.SQLiteDatabase,old:Int,new:Int){}
    }
    @Volatile private var db:Db?=null
    @Synchronized fun init(ctx:android.content.Context){if(db==null)db=Db(ctx)}
    suspend fun get(k:String):String?=withContext(Dispatchers.IO){
        try{db?.readableDatabase?.rawQuery("SELECT v FROM matches WHERE k=? AND t>?",arrayOf(k,(System.currentTimeMillis()-604800000L).toString()))?.use{if(it.moveToFirst())it.getString(0) else null}}
        catch(_:android.database.SQLException){null}
    }
    suspend fun put(k:String,v:String)=withContext(Dispatchers.IO){
        try{
            val d=db?.writableDatabase ?: return@withContext
            d.execSQL("INSERT OR REPLACE INTO matches VALUES(?,?,?)",arrayOf<Any>(k,v,System.currentTimeMillis()))
            d.execSQL("DELETE FROM matches WHERE k IN (SELECT k FROM matches ORDER BY t DESC LIMIT -1 OFFSET 2048)")
        }catch(_:android.database.SQLException){}
    }
}
