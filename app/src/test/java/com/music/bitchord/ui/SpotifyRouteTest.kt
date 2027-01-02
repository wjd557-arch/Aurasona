package com.music.bitchord.ui

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import com.music.bitchord.playback.officialStationTrack176

class SpotifyRouteTest {
    @Test fun switchingMixRejectsThePreviousTrackEvenIfAudioIsStillArriving() {
        val mixes=(0 until 6).map { n -> List(50) { i -> "spotify:track:mix${n}track$i" } }
        mixes.forEachIndexed { i,uris ->
            val current="aurasp:mix${i}track2"
            val previous="aurasp:mix${(i+5)%6}track2"
            assertTrue(com.music.bitchord.ui.screens.matchesMixTrack(uris,current))
            assertFalse(com.music.bitchord.ui.screens.matchesMixTrack(uris,previous))
            assertFalse(com.music.bitchord.ui.screens.matchesMixTrack(uris,null))
        }
    }
    @Test fun mixSnapshotUsesTheNewListAndCurrentPosition() {
        fun track(id:String)=com.music.bitchord.data.model.Song("aurasp:$id",id,"Artist",null)
        val fresh=listOf(track("a"),track("b"),track("c"))
        val (rows,position)=com.music.bitchord.ui.screens.queueSnapshot23(fresh[1],fresh,0,listOf(track("old")))
        assertEquals(1,position)
        assertEquals(fresh,rows)
    }

    @Test fun loginNavigation1763(){
        fun allowed(host:String,main:Boolean,path:String)=com.music.bitchord.ui.screens.allowed1763("https",host,main,path)
        assertTrue(allowed("accounts.spotify.com",true,"/login"))
        assertTrue(allowed("www.recaptcha.net",true,"/recaptcha/api2/anchor"))
        assertTrue(allowed("www.gstatic.com",false,"/recaptcha/releases/example.js"))
        assertFalse(allowed("www.google.com",true,"/url"))
        assertFalse(allowed("www.google.com.example.org",true,"/recaptcha/api2/anchor"))
        assertFalse(com.music.bitchord.ui.screens.allowed1763("intent","spotify.com",true,"/"))
        assertEquals("TypeError",com.music.bitchord.ui.screens.jsKind1763("TypeError: private value"))
        assertEquals("JS error",com.music.bitchord.ui.screens.jsKind1763("private value"))
    }
    @Test fun loginHost1761(){
        assertTrue(com.music.bitchord.ui.screens.webHost176("https","accounts.spotify.com"))
        assertTrue(com.music.bitchord.ui.screens.webHost176("https","open.spotify.com"))
        assertFalse(com.music.bitchord.ui.screens.webHost176("https","spotify.com.example.org"))
        assertFalse(com.music.bitchord.ui.screens.webHost176("https","notspotify.com"))
        assertFalse(com.music.bitchord.ui.screens.webHost176("http","open.spotify.com"))
    }
    @Test fun reservations176(){
        val q=com.music.bitchord.ui.screens.Queue176(listOf("a","b","a","d","e","f"))
        val duplicate=q.entries()[2].id
        q.reserve("x");q.reserve("y")
        q.move(duplicate,3)
        assertEquals(listOf("a","x","y","a","b","r","d","e","f","s"),q.enhance(listOf("r","s"),false))
        q.remove(duplicate)
        assertEquals(q.currentId,q.entries().first().id)
        assertEquals(1,q.entries().count{it.value=="a"})
    }
    @Test fun baselineAndInterleave176(){
        val section="""{"data":{"__typename":"HomeFeedBaselineSectionData","title":{"transformedLabel":"Mix"}},"sectionItems":{"items":[{"uri":"spotify:playlist:0123456789012345678901","content":{"data":{"name":"Daily Mix"}}}]}}"""
        val one=kotlinx.serialization.json.Json.parseToJsonElement(section)
        val rows=com.music.bitchord.ui.screens.feedRows176(listOf(one,one))
        assertEquals(1,rows.single().items.size)
        val a=rows.single()
        assertEquals(listOf("A","Mix","B"),com.music.bitchord.ui.screens.interleave176(listOf(a.copy(title="A"),a.copy(title="B")),rows).map {it.title})
    }
    @Test fun gateway176(){
        val api=com.music.bitchord.ui.screens.PersonalFeed
        assertTrue(api.payload().contains(api.HOME))
        assertTrue(api.sections("not json").isEmpty())
        assertTrue(api.sections("""{"errors":[{"message":"PersistedQueryNotFound"}]}""").isEmpty())
        assertEquals(1,api.sections("""{"data":{"home":{"sectionContainer":{"sections":{"items":[{}]}}}}}""").size)
    }
    @Test fun strictMix176() {
        val track=com.music.bitchord.data.model.Song("aurasp:0123456789012345678901","Home","Band",null)
        assertTrue(track.officialStationTrack176())
        assertFalse(track.copy(title="Home (Live)").officialStationTrack176())
        assertFalse(track.copy(title="Home - 리믹스").officialStationTrack176())
        assertFalse(track.copy(isVideo=true).officialStationTrack176())
        assertFalse(track.copy(videoId="aurasp:bad").officialStationTrack176())
        val yt=track.copy(videoId="ABCDEFGHIJK")
        assertFalse(yt.officialStationTrack176())
        assertTrue(yt.copy(isArtTrack=true).officialStationTrack176())
        val result=com.music.bitchord.playback.filterStationSongs(emptyList(),listOf(track,yt),
            com.music.bitchord.data.settings.RecommendationFilter.STRICT)
        assertEquals(listOf(track.videoId),result.map {it.videoId})
    }
    @Test fun recoveryBoundaries1751(){
        assertFalse(com.music.bitchord.ui.screens.recovery1751(900L,4,true))
        assertTrue(com.music.bitchord.ui.screens.recovery1751(1300L,3,true))
        assertFalse(com.music.bitchord.ui.screens.recovery1751(1300L,3,false))
        assertTrue(com.music.bitchord.ui.screens.recovery1751(5000L,0,false))
        assertFalse(com.music.bitchord.ui.screens.safeSeek1751(0L,0L,true,true))
        assertFalse(com.music.bitchord.ui.screens.safeSeek1751(98000L,100000L,true,true))
        assertFalse(com.music.bitchord.ui.screens.safeSeek1751(30000L,100000L,true,false))
        assertFalse(com.music.bitchord.ui.screens.safeSeek1751(30000L,100000L,false,true))
        assertTrue(com.music.bitchord.ui.screens.safeSeek1751(30000L,100000L,true,true))
    }
    @Test fun duplicateAndRemovedRows175() {
        val ids=listOf("a","b","a")
        assertEquals(2,com.music.bitchord.ui.screens.locate175(ids,2,"a")!!)
        assertEquals(1,com.music.bitchord.ui.screens.locate175(ids,0,"b")!!)
        assertNull(com.music.bitchord.ui.screens.locate175(ids,1,"c"))
    }
    @Test fun recordingVariants175() {
        assertEquals(setOf("live"),com.music.bitchord.ui.screens.auraVersion("곡 (라이브)"))
        assertEquals(setOf("remix"),com.music.bitchord.ui.screens.auraVersion("곡 - 리믹스"))
        assertTrue(com.music.bitchord.ui.screens.auraVersion("Olive").isEmpty())
    }
    @Test fun idleReceiverCannotReplaceLocalPlaybackWithAnOldPausedTrack() {
        assertFalse(com.music.bitchord.ui.screens.acceptSoloEvent174(false,false,"paused",true,true))
        assertFalse(com.music.bitchord.ui.screens.acceptSoloEvent174(false,false,"playing",true,false))
        assertTrue(com.music.bitchord.ui.screens.acceptSoloEvent174(false,false,"playing",true,true))
        assertTrue(com.music.bitchord.ui.screens.acceptSoloEvent174(false,true,"buffering",true,true))
        assertTrue(com.music.bitchord.ui.screens.acceptSoloEvent174(true,false,"paused",true,true))
    }
    @Test fun refreshRetriesAreBoundedAndNeverReplayAnInvalidGrant() {
        for(code in listOf(400,401,403,429)) assertNull(com.music.bitchord.ui.screens.refreshDelay174(code,0))
        for(code in listOf(0,408,502,503)) {
            assertEquals(800L,com.music.bitchord.ui.screens.refreshDelay174(code,0)!!)
            assertEquals(2400L,com.music.bitchord.ui.screens.refreshDelay174(code,1)!!)
            assertNull(com.music.bitchord.ui.screens.refreshDelay174(code,2))
        }
    }
    @Test fun staleGrantCannotReplaceALaterLogin() {
        assertTrue(com.music.bitchord.ui.screens.grantCurrent174(2L,2L,"x","x"))
        assertFalse(com.music.bitchord.ui.screens.grantCurrent174(3L,2L,"x","x"))
        assertFalse(com.music.bitchord.ui.screens.grantCurrent174(2L,2L,"y","x"))
        assertFalse(com.music.bitchord.ui.screens.grantCurrent174(2L,2L,"",""))
    }
    @Test fun categoryIsNotAnArtist() {
        assertEquals("",com.music.bitchord.ui.screens.auraByline("노래"))
        assertEquals("LISA",com.music.bitchord.ui.screens.auraByline("Song • LISA - Topic • 3:08"))
    }
    @Test fun indexedTransportKeepsDuplicatesAndBoundaries() {
        val ids=listOf("a","b","a","c")
        fun at(i:Int,id:String)=com.music.bitchord.ui.screens.soloPosition(ids,i,id)
        fun step(i:Int,d:Int,loop:Boolean=false)=com.music.bitchord.ui.screens.soloStep(i,ids.size,d,loop)
        assertEquals(2,at(1,"a"))
        assertEquals(2,at(2,"a"))
        assertEquals(1,step(2,-1))
        assertEquals(3,step(2,1))
        assertNull(step(0,-1))
        assertNull(step(3,1))
        assertEquals(0,step(3,1,true))
        assertEquals(3,step(0,-1,true))
        assertEquals(-1,at(1,"missing"))
    }
    @Test fun recordingIdentity() {
        assertEquals("Song",com.music.bitchord.ui.screens.auraSearchTitle("Band - Song (Official Audio)","Band"))
        assertEquals("beyonce",com.music.bitchord.ui.screens.auraWords("Beyoncé"))
        assertNotEquals(com.music.bitchord.ui.screens.auraVersion("Song (Live)"),com.music.bitchord.ui.screens.auraVersion("Song"))
        assertEquals("Song",com.music.bitchord.ui.screens.auraSearchTitle("Song feat. Artist","Band"))
    }
    @Test fun retryOnlySilentActiveSelection() {
        fun allow(active:Boolean=true,unchanged:Boolean=true,target:String?="A",actual:String?="A",playing:Boolean=true,received:Boolean=false) =
            com.music.bitchord.ui.screens.canRetrySoloAudio(active,unchanged,target,actual,playing,received)
        assertTrue(allow())
        assertFalse(allow(unchanged=false))
        assertFalse(allow(playing=false))
        assertFalse(allow(active=false))
        assertFalse(allow(received=true))
        assertFalse(allow(actual="B"))
        assertFalse(allow(target=null,actual=null))
    }
    @Test fun soloQueuePrefersNewEventsEvenWhenEmpty() {
        fun read(map:Map<String,List<String>>) = com.music.bitchord.ui.screens.soloQueueArray { map[it] }
        assertEquals(listOf("B"),read(mapOf("upcoming" to listOf("B"))))
        assertEquals(listOf("C"),read(mapOf("next" to listOf("C"))))
        assertEquals(emptyList<String>(),read(mapOf("upcoming" to emptyList(),"next" to listOf("stale"))))
        assertNull(read(emptyMap()))
    }
    @Test fun queueStartsAtSelectionAndPreservesRepeats() {
        val a="a".repeat(22)
        val b="b".repeat(22)
        assertEquals(listOf("spotify:track:$b","spotify:track:$a","spotify:track:$a"),
            com.music.bitchord.ui.screens.connectQueue(listOf(a,b,a,a),1))
        assertTrue(com.music.bitchord.ui.screens.connectQueue(listOf(a),1).isEmpty())
    }
    @Test fun removeVideoTagsButPreserveVersions() {
        assertEquals("think i do", com.music.bitchord.ui.screens.cleanAuraTitle("think i do (feat. Noelle Yoon)"))
        assertEquals("Song (Live)",com.music.bitchord.ui.screens.cleanAuraTitle("Song (Live) [Official Audio]"))
    }
    @Test fun privateBackupRoundTrip() {
        val vault = com.music.bitchord.data.stats.AuraVault
        val original = "https://example.invalid/test/애드온".toByteArray()
        val bytes = vault.seal(original,"테스트 Password 13")
        assertEquals(true,vault.open(bytes,"테스트 Password 13").contentEquals(original))
        assertEquals(true,runCatching { vault.open(bytes,"wrong password") }.isFailure)
    }
    @Test fun soloistServiceAnnouncement() {
        fun extract(line: String) = com.music.bitchord.ui.screens.soloService(line)
        val log = "ZeroConf service on port 34025 path /zc"
        val expected = 34025 to "/zc"
        assertEquals(expected, extract(log))
        assertEquals(expected, extract(log + "\u001b[0m"))
        assertEquals(expected, extract(log + "\\x1B[0m"))
        assertEquals(expected, extract("\u001b[32m" + log + "\u001b[0m more"))
        assertEquals(51287 to "/zc", extract("ZeroConf service on port 51287 path /zc"))
        assertEquals(true, extract(log + "\u0001") == null)
        assertEquals(true, extract("ZeroConf service on port 65536 path /zc") == null)
    }
    @Test fun waitForRequestedAudio() {
        fun ready(target: String?, current: String?, playing: Boolean, write: Long) =
            com.music.bitchord.ui.screens.soloReady(target, current, playing, write, 100L)
        assertEquals(false, ready("next","previous",true,110L))
        assertEquals(false, ready("next","next",true,99L))
        assertEquals(false, ready("next","next",false,110L))
        assertEquals(false, ready(null,null,true,110L))
        assertEquals(true, ready(null,"mix",true,110L))
        assertEquals(true, ready("next","next",true,110L))
    }
    @Test fun savedMixOrder() {
        fun rank(title: String, owner: String? = "Spotify") =
            com.music.bitchord.ui.screens.spotifyMixRank(title, owner)
        assertEquals(0, rank("데일리 믹스 4"))
        assertEquals(0, rank("Discover Weekly"))
        assertEquals(1, rank("Jazz Mix"))
        assertEquals(2, rank("Drive Mix", null))
        assertEquals(3, rank("Remixed", "DJ"))
    }

    @Test fun rateLimitsUseServerDelay() {
        assertEquals(75L, com.music.bitchord.ui.screens.retrySeconds("75"))
        assertEquals(30L, com.music.bitchord.ui.screens.retrySeconds(null))
        assertEquals(1L, com.music.bitchord.ui.screens.retrySeconds("0"))
    }
    @Test fun orderAndRecovery() = runBlocking {
        val calls = mutableListOf<String>()
        val a = suspend { calls.add("addon"); "a" }
        val y = suspend { calls.add("youtube"); "y" }
        assertEquals("a", spotifyMatch(true, a, y))
        assertEquals(listOf("addon"), calls)
        assertEquals("y", spotifyMatch(false, a, y))
        assertEquals(listOf("addon", "youtube"), calls)
        assertEquals("y", spotifyMatch(true, { error("offline") }, y))
        assertEquals("a", spotifyMatch(false, a, { null }))
        assertEquals("y", spotifyMatch(true, { delay(1000); "slow" }, y, 50))
        assertNull(spotifyMatch<String>(true, { null }, { null }))
    }
    @Test fun cancellationStopsFallback() = runBlocking {
        try {
            spotifyMatch<String>(true, { throw CancellationException() }, { "y" })
            fail("cancelled request was swallowed")
        } catch (_: CancellationException) { Unit }
    }

    @Test fun aliasesAndDottedTitles() {
        val matcher = com.music.bitchord.data.sources.TrackMatcher
        val target = com.music.bitchord.data.sources.TrackMatcher.Target("2.0", "BTS", 170, "ARIRANG")
        assertTrue(matcher.queries(target).contains("2.0 방탄소년단"))
        assertTrue(matcher.sharesArtist("방탄소년단", "BTS"))
        assertFalse(matcher.sharesArtist("BTS", "BLACKPINK"))
    }
    @Test fun playlistSelection() {
        val id = "a".repeat(22)
        val ids = listOf("bad", id) + List(70) { "b".repeat(22) }
        assertTrue(com.music.bitchord.ui.screens.connectQueue(ids, 0).isEmpty())
        val queue = com.music.bitchord.ui.screens.connectQueue(ids, 1)
        assertEquals("spotify:track:$id", queue.first())
        assertEquals(50, queue.size)
    }
    @Test fun relayRecoversOnce() = runBlocking {
        var attempts = 0
        val result = com.music.bitchord.playback.dlna.resolveWithRetry {
            if (++attempts == 1) throw java.io.IOException()
            "ready"
        }
        assertEquals("ready", result)
        assertEquals(2, attempts)
    }
}
