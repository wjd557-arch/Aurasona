package com.music.bitchord

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.*
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.screens.AuraEntry
import com.music.bitchord.ui.screens.spotifyHits1769
import kotlinx.coroutines.*
import java.text.Normalizer

internal fun order1769(saved:List<SearchSectionKind>):List<SearchSectionKind> {
    val standard=listOf(SearchSectionKind.ARTISTS, SearchSectionKind.ALBUMS,
        SearchSectionKind.SONGS,SearchSectionKind.PLAYLISTS,SearchSectionKind.MORE)
    return if(saved==SearchSectionKind.entries || saved.isEmpty()) standard else saved.distinct()
}

private fun key1769(s:String) = Normalizer.normalize(s.trim(),Normalizer.Form.NFKC)
    .lowercase(java.util.Locale.ROOT).replace(Regex("""\s+""")," ")

private fun seconds1769(song:Song):Int? {
    val parts=song.durationText?.split(':') ?: return null
    if(parts.size !in 2..3) return null
    var n=0
    for(part in parts) n=n*60+(part.toIntOrNull() ?: return null)
    return n.takeIf { it>0 }
}

private fun same1769(a:Song,b:Song):Boolean {
    if(a.isVideo || b.isVideo || a.artist.isBlank() || a.title.isBlank()) return false
    if(key1769(a.title)!=key1769(b.title) || key1769(a.artist)!=key1769(b.artist)) return false
    if(!a.albumName.isNullOrBlank() && !b.albumName.isNullOrBlank() &&
        key1769(a.albumName.orEmpty())!=key1769(b.albumName.orEmpty())) return false
    val x=seconds1769(a) ?: return false
    val y=seconds1769(b) ?: return false
    return kotlin.math.abs(x-y)<=2
}

private fun merged1769(base:List<SearchResult>, hits:List<AuraEntry>, filter:SearchFilter):List<SearchResult> {
    val seen=hashSetOf<String>()
    val songs=mutableListOf<Song>()
    val local=base.filter { row ->
        when(row) {
            is SearchResult.Browse -> seen.add("b:"+row.item.type+":"+row.item.browseId)
            else -> {
                val song=if(row is SearchResult.Track) row.song else (row as SearchResult.TopTrack).song
                songs.add(song)
                seen.add("s:"+song.videoId)
            }
        }
    }
    val remote:List<SearchResult> = hits.mapNotNull { hit ->
        if(hit.title.isBlank()) return@mapNotNull null
        val song=hit.song
        if(song!=null) {
            if(filter!=SearchFilter.ALL && filter!=SearchFilter.SONGS) return@mapNotNull null
            if(songs.any { same1769(it,song) }) return@mapNotNull null
            return@mapNotNull SearchResult.Track(song)
        }
        val type=when(hit.kind) {
            "album" -> BrowseType.ALBUM
            "artist" -> BrowseType.ARTIST
            "playlist" -> BrowseType.PLAYLIST
            else -> return@mapNotNull null
        }
        if(filter!=SearchFilter.ALL && filter.name!=type.name+"S") return@mapNotNull null
        SearchResult.Browse(BrowseItem("spotify:"+hit.kind+":"+hit.id,hit.title,
            listOf(hit.artist,"Spotify").filter {it.isNotBlank()}.joinToString(" · "),hit.art,type))
    }
    fun group(r:SearchResult)=when(r){
        is SearchResult.Browse -> r.item.type.name
        is SearchResult.TopTrack -> "TOP"
        is SearchResult.Track -> if(r.song.isVideo) "VIDEO" else "SONG"
    }
    val left=local.groupBy(::group)
    val right=remote.groupBy(::group)
    if (right.isEmpty()) return local
    return buildList<SearchResult> {
        for(kind in left.keys+right.keys) {
            val x=left[kind].orEmpty()
            val y=right[kind].orEmpty()
            for(i in 0 until maxOf(x.size,y.size)) {
                x.getOrNull(i)?.let { add(it) }
                y.getOrNull(i)?.let { add(it) }
            }
        }
    }
}

@Composable
internal fun unified1769(vm:MainViewModel, base:UiState<List<SearchResult>>?, query:String,
    filter:SearchFilter, enabled:Boolean, account:Any?, token:Any?):UiState<List<SearchResult>>? {
    if(!enabled || query.isBlank() || filter !in listOf(SearchFilter.ALL,SearchFilter.SONGS,
        SearchFilter.ARTISTS,SearchFilter.ALBUMS,SearchFilter.PLAYLISTS)) return base
    val request by vm.submitted1769.collectAsStateWithLifecycle()
    if(request.first!=query.trim()) return base
    return key(account,token,request) {
        var hits by remember { mutableStateOf<List<AuraEntry>?>(null) }
        LaunchedEffect(Unit) {
            val term=request.first
            val list=try {
                withTimeoutOrNull(8500L) { withContext(Dispatchers.IO) { spotifyHits1769(term) } }.orEmpty()
            } catch(e:CancellationException) { throw e } catch(_:Exception) { emptyList<AuraEntry>() }
            ensureActive()
            hits=list
        }
        remember(base,hits,filter) {
            val rows=merged1769((base as? UiState.Success)?.data.orEmpty(),hits.orEmpty(),filter)
            when {
                rows.isNotEmpty() -> UiState.Success(rows)
                hits==null -> UiState.Loading
                else -> base
            }
        }
    }
}
