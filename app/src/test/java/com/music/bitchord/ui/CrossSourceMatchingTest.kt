package com.music.bitchord.ui

import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.screens.DIRECT
import com.music.bitchord.ui.screens.chooseRecordingMatch
import com.music.bitchord.ui.screens.differenceHash
import com.music.bitchord.ui.screens.needsArtworkEvidence
import com.music.bitchord.ui.screens.perceptualArtworkHashesMatch
import com.music.bitchord.ui.screens.rankRecording
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossSourceMatchingTest {
    @Test fun multilingualCreditsAndShortTitles() {
        for((title,artist,credit) in listOf(Triple("Blue","강다니엘","KANGDANIEL"),
            Triple("GO","블랙핑크","BLACKPINK"),Triple("Go","ADELA","ADÉLA"),
            Triple("Like That","Kid Capri","Kid Capri, JAŸ-Z"))) {
            val yt=song("yt",title,artist,"3:18",null)
            val sp=song("sp",title,credit,"3:17",null)
            assertTrue(rankRecording(yt,sp,artist,title)>=65)
            assertTrue(rankRecording(yt,sp.copy(title=title+" (Instrumental)"),artist,title)<0)
        }
    }

    private fun song(
        id: String,
        title: String,
        artist: String = "OSUN",
        duration: String? = "2:03",
        album: String? = "EMPTY LIGHTER",
        art: String? = "https://images.example/cover",
    ) = Song(id, title, artist, art, durationText = duration, albumName = album)

    @Test
    fun sameEnglishTitleMatchesInEitherDirection() {
        val youtube=song("youtube12345", "Let it Happen", "Louis Cole", "6:43", "Quality Over Opinion")
        val spotify=song("${DIRECT}0123456789012345678901", "Let It Happen", "Louis Cole", "6:43", "Quality Over Opinion")
        assertTrue(rankRecording(youtube, spotify, "Louis Cole", "Let it Happen") >= 65)
        assertTrue(rankRecording(spotify, youtube, "Louis Cole", "Let It Happen") >= 65)
    }

    @Test
    fun translatedTitleUsesAlbumArtworkArtistAndRuntime() {
        val youtube=song("youtube12345", "텅 빈 라이터", duration = "2:03",
            album = "비정규직들", art = "https://yt-cdn.example/yt-image-1")
        val spotify=song("${DIRECT}0123456789012345678901", "EMPTY LIGHTER", duration = "2:02",
            album = "Irregular Workers", art = "https://i.scdn.example/spotify-image-2")
        assertTrue(rankRecording(youtube, spotify, "OSUN", "텅 빈 라이터", artworkSimilar = true) >= 65)
        assertTrue(rankRecording(spotify, youtube, "OSUN", "EMPTY LIGHTER", artworkSimilar = true) >= 65)
    }

    @Test
    fun translatedTitleMatchesWithMissingAlbumAndIsrcOnOneSide() {
        val youtube=song("youtube12345", "텅 빈 라이터", duration = "2:03",
            album = null, art = "https://music.youtube.example/art/abc")
        val spotify=song("${DIRECT}0123456789012345678901", "EMPTY LIGHTER", duration = "2:02",
            album = "Irregular Workers", art = "https://image-cdn.spotify.example/xyz")
            .copy(isrc="KRA382400012")
        assertTrue(rankRecording(youtube, spotify, "OSUN", "텅 빈 라이터") < 0)
        assertTrue(rankRecording(youtube, spotify, "OSUN", "텅 빈 라이터", artworkSimilar = true) >= 65)
    }

    @Test
    fun differentTitleCannotMatchOnArtistAndRuntimeAlone() {
        val target=song("youtube12345", "텅 빈 라이터", album = "Korean Single")
        val candidate=song("${DIRECT}0123456789012345678901", "EMPTY LIGHTER", album = "English Single",
            art = "https://images.example/cover")
        assertTrue(rankRecording(target, candidate, "OSUN", "텅 빈 라이터") < 0)
        assertTrue(needsArtworkEvidence(target, candidate, "OSUN", "텅 빈 라이터"))
    }

    @Test
    fun liveRecordingDoesNotMatchStudioRecording() {
        val target=song("youtube12345", "Let it Happen")
        val live=song("${DIRECT}0123456789012345678901", "Let it Happen (Live)")
        assertTrue(rankRecording(target, live, "OSUN", "Let it Happen") < 0)
    }

    @Test
    fun alternateRecordingVersionsNeverMatchTheStudioCut() {
        val target=song("youtube12345", "Let it Happen")
        listOf("Live", "Remix", "Cover", "Instrumental", "Karaoke", "Acoustic",
            "Sped Up", "Slowed", "Orchestral Version").forEach { version ->
            val alternate=song("${DIRECT}0123456789012345678901", "Let it Happen ($version)")
            assertTrue("$version must not match", rankRecording(target, alternate, "OSUN", "Let it Happen") < 0)
        }
    }

    @Test
    fun artworkTitleComparisonPreservesNonLatinScripts() {
        val korean=CanvasArtwork("https://video.example/clip", title="텅 빈 라이터", artist="OSUN")
        assertTrue(korean.matches("텅 빈 라이터", "OSUN", null))
        assertFalse(korean.matches("EMPTY LIGHTER", "OSUN", null))
    }

    @Test
    fun linkedRecordingIdentitySurvivesTranslatedMetadataAndDifferentPlatformIds() {
        val korean=song("youtube12345", "텅 빈 라이터")
        val english=song("${DIRECT}0123456789012345678901", "EMPTY LIGHTER")
        CanvasRepository.linkIdentity(english,korean)
        assertTrue(CanvasRepository.identityFor(korean)==CanvasRepository.identityFor(english))
    }

    @Test
    fun closeScoresAreAmbiguousAndNeverAutomaticallySelected() {
        val first=song("${DIRECT}0123456789012345678901", "EMPTY LIGHTER")
        val second=song("${DIRECT}1123456789012345678901", "EMPTY LIGHTER")
        assertTrue(chooseRecordingMatch(listOf(first to 82, second to 80)) == null)
        assertTrue(chooseRecordingMatch(listOf(first to 83, second to 79)) == first)
    }

    @Test
    fun imageDifferenceHashToleratesSmallRenderingChangesNotOppositeArtwork() {
        fun gradient(reverse:Boolean)=IntArray(9*8) { index ->
            val x=index%9
            val y=index/9
            val value=(if ((x % 2 == 0) xor reverse) 80 else 20)+x+y
            (value shl 16) or (value shl 8) or value
        }
        val original=differenceHash(gradient(false),9,8)!!
        val slightlyChanged=gradient(false).also { it[4*9+4]=0xff000000.toInt() }
        val changed=differenceHash(slightlyChanged,9,8)!!
        val different=differenceHash(gradient(true),9,8)!!
        assertTrue(perceptualArtworkHashesMatch(original,changed))
        assertFalse(perceptualArtworkHashesMatch(original,different))
    }
}
