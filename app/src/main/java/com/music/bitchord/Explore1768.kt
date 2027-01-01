package com.music.bitchord

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.ui.screens.DIRECT

private val mixes1768=Regex("""(?i)\b(mix(es)?|radio|discover weekly|release radar|daylist|made for you)\b|믹스|라디오|맞춤 선곡|나를 위한 추천""")
private val charts1768=Regex("""(?i)차트|인기 순위|\b(charts?|top (50|100|200))\b""")
private val trending1768=Regex("""(?i)급상승|바이럴|\b(trending|viral)\b""")
private val releases1768=Regex("""(?i)신곡|최신 발매|새로 나온|최신 음악|new releases?|new music friday""")

@Composable
internal fun rememberExplore1768(
    feed:UiState<List<HomeShelf>>, mixes:List<HomeShelf>, genres:List<HomeShelf>,
    spotify:Boolean, youtube:Boolean, hideMoods:Boolean, hideVideo:Boolean
):List<HomeShelf> = remember(feed,mixes,genres,spotify,youtube,hideMoods,hideVideo) {
    val labels=listOf("나를 위한 믹스","추천 플레이리스트","인기 급상승","음악 차트","새로 나온 음악","장르와 분위기")
    val buckets=labels.map { mutableListOf<ShelfItem>() }
    val seen=hashSetOf<String>()
    fun collect(rows:List<HomeShelf>, extra:Int) {
        for(row in rows) for(card in row.items) {
            if(card.title.isBlank() || (hideVideo && card.isVideo)) continue
            val id=card.browseId.orEmpty()
            val track=card.videoId.orEmpty()
            if(id.isBlank() && track.isBlank()) continue
            val sp=id.startsWith("spotify:") || id.startsWith(SPOTIFY_PAGE_PREFIX) || track.startsWith(DIRECT)
            if(if(sp) !spotify else spotify && !youtube) continue
            val playlist=if(sp) id.startsWith("spotify:playlist:") || id.startsWith(SPOTIFY_PAGE_PREFIX)
                else id.startsWith("VL") || id.startsWith("PL") || id.startsWith("RD")
            if(id.startsWith("spotify:artist:")) continue
            val text=if(playlist) row.title+" "+card.title else row.title
            val index=when {
                trending1768.containsMatchIn(text)->2
                charts1768.containsMatchIn(text)->3
                playlist && (id.startsWith("VLRD") || id.startsWith("RD") || mixes1768.containsMatchIn(text))->0
                releases1768.containsMatchIn(text)->4
                extra==5 && playlist->5
                playlist->1
                else->continue
            }
            if(hideMoods && index in listOf(0,1,5)) continue
            val key=when {
                sp && playlist -> "sp/"+id.removePrefix(SPOTIFY_PAGE_PREFIX).substringAfterLast(':')
                playlist -> "yt/"+id.removePrefix("VL")
                track.isNotBlank() -> "track/"+track
                else -> "browse/"+id
            }
            if(buckets[index].size<16 && seen.add(key)) buckets[index].add(card)
        }
    }
    collect((feed as? UiState.Success)?.data.orEmpty(),-1)
    if(!hideMoods && (youtube || !spotify)) {
        collect(mixes,0)
        collect(genres,5)
    }
    labels.mapIndexedNotNull { i,title -> if(buckets[i].isEmpty()) null else HomeShelf(title,buckets[i].toList()) }
}
