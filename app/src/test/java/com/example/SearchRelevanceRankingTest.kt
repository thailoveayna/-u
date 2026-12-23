package com.example

import com.example.data.RegionCatalog
import com.example.data.YouTubeMusicService
import com.example.model.Track
import com.example.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRelevanceRankingTest {

    private val vnRegion = RegionCatalog.presets.first { it.code == "VN" }
    private val service = YouTubeMusicService()

    private fun track(
        id: String,
        title: String,
        artist: String,
        source: TrackSource = TrackSource.PIPED,
        official: Boolean = false
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        thumbnailUrl = "",
        durationSec = 210,
        sourceType = source,
        isOfficialChannel = official
    )

    @Test
    fun vietnameseAccentlessQueryRanksExactOriginalSongFirstOverRemixes() {
        val yt = listOf(
            track("remix1", "Lạc Trôi (Vinahouse Remix 2026)", "DJ Nonstop", official = false),
            track("reaction1", "Reaction Lạc Trôi Sơn Tùng M-TP", "Reviewer VN", official = false),
            track("exact1", "Lạc Trôi (Official Music Video)", "Sơn Tùng M-TP", official = true),
            track("other1", "Nơi Này Có Anh", "Sơn Tùng M-TP", official = true)
        )
        val sc = listOf(
            track("sc_unrelated", "Lạc Trôi Sped Up TikTok", "Bootleg", source = TrackSource.SOUNDCLOUD)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = yt,
            secondaryTracks = sc,
            query = "lac troi",
            region = vnRegion
        )

        assertEquals("exact1", ranked.first().id)
        assertTrue(ranked.indexOfFirst { it.id == "exact1" } < ranked.indexOfFirst { it.id == "remix1" })
        assertTrue(ranked.indexOfFirst { it.id == "exact1" } < ranked.indexOfFirst { it.id == "reaction1" })
    }

    @Test
    fun englishSongSearchInVietnamRegionIsNotHijackedByUnrelatedVietnameseTracks() {
        val yt = listOf(
            track("bl_official", "Blinding Lights", "The Weeknd", official = true),
            track("vn_cover", "Blinding Lights (Nhạc Việt Remix Cover)", "VPop Remix", official = false),
            track("vn_random", "Ánh Đèn Đêm Việt Nam (Ballad)", "Ca Sĩ Việt", official = false)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = yt,
            secondaryTracks = emptyList(),
            query = "blinding lights",
            region = vnRegion
        )

        assertEquals("bl_official", ranked.first().id)
        assertEquals("vn_random", ranked.last().id)
    }

    @Test
    fun reorderedArtistAndSongQueryAndTypoStillRankClosestMatchFirst() {
        val yt = listOf(
            track("other", "Chúng Ta Không Thuộc Về Nhau", "Sơn Tùng M-TP", official = true),
            track("target", "Chúng Ta Của Hiện Tại", "Sơn Tùng M-TP", official = true),
            track("den", "Đưa Nhau Đi Trốn", "Đen Vâu", official = true)
        )

        val reordered = service.rankSearchTracks(
            primaryTracks = yt,
            secondaryTracks = emptyList(),
            query = "son tung chung ta cua hien tai",
            region = vnRegion
        )
        assertEquals("target", reordered.first().id)

        val dMapped = service.rankSearchTracks(
            primaryTracks = yt,
            secondaryTracks = emptyList(),
            query = "den vau dua nhau di tron",
            region = vnRegion
        )
        assertEquals("den", dMapped.first().id)

        val typo = service.rankSearchTracks(
            primaryTracks = listOf(
                track("other_w", "Save Your Tears", "The Weeknd", official = true),
                track("bl_w", "Blinding Lights", "The Weeknd", official = true)
            ),
            secondaryTracks = emptyList(),
            query = "bliding lights",
            region = vnRegion
        )
        assertEquals("bl_w", typo.first().id)
    }

    @Test
    fun explicitRemixQueryRanksRemixFirstAndIrrelevantSoundCloudDoesNotJumpAhead() {
        val yt = listOf(
            track("orig", "Lạc Trôi", "Sơn Tùng M-TP", official = true),
            track("remix", "Lạc Trôi (Remix)", "Masew", official = true),
            track("orig2", "Lạc Trôi (Live)", "Sơn Tùng M-TP", official = false)
        )
        val sc = listOf(
            track("sc_junk", "Random EDM Mixtape 2026", "DJ XYZ", source = TrackSource.SOUNDCLOUD)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = yt,
            secondaryTracks = sc,
            query = "lac troi remix",
            region = vnRegion
        )

        assertEquals("remix", ranked.first().id)
        assertEquals("sc_junk", ranked.last().id)
    }

    @Test
    fun suggestionRankingAndAccentInsensitiveHighlightPreserveQueryCloseness() {
        val suggestions = listOf(
            "hello adele",
            "hello world",
            "hello vietnam nhạc việt"
        )
        val ranked = service.rankSearchSuggestions(suggestions, "hello", vnRegion)
        assertEquals("hello adele", ranked.first())

        val range = YouTubeMusicService.findAccentInsensitiveRange("Lạc Trôi Sơn Tùng M-TP", "lac troi")
        assertNotNull(range)
        assertEquals("Lạc Trôi", "Lạc Trôi Sơn Tùng M-TP".substring(range!!.first, range.last + 1))
    }
}
