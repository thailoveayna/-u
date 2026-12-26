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

    @Test
    fun christmasSeasonTypingAllRanksAllIWantForChristmasIsYouFirst() {
        val christmasDate = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 24, 12, 0, 0)
        }
        val tracks = listOf(
            track("all_of_me", "All of Me", "John Legend", official = true).copy(streamCount = 2_000_000_000L),
            track("all_too_well", "All Too Well", "Taylor Swift", official = true).copy(streamCount = 400_000_000L),
            track("xmas_hit", "All I Want for Christmas Is You", "Mariah Carey", official = true).copy(streamCount = 1_800_000_000L)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = tracks,
            secondaryTracks = emptyList(),
            query = "all",
            region = vnRegion,
            now = christmasDate
        )
        assertEquals("xmas_hit", ranked.first().id)

        val rankedSuggestions = service.rankSearchSuggestions(
            suggestions = listOf("all of me", "all too well", "all the stars"),
            query = "all",
            region = vnRegion,
            now = christmasDate
        )
        assertTrue(
            "Expected Christmas spotlight suggestion at #1, got: ${rankedSuggestions.firstOrNull()}",
            rankedSuggestions.first().contains("All I Want for Christmas Is You", ignoreCase = true)
        )
    }

    @Test
    fun popularityStreamCountRanksMostPlayedHitAboveObscureSamePrefixMatch() {
        val neutralDate = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 10, 12, 0, 0)
        }
        val tracks = listOf(
            track("obscure", "Hello Everyone Song", "Indie Random", official = false).copy(streamCount = 1_200L),
            track("mega_hit", "Hello", "Adele", official = true).copy(streamCount = 3_100_000_000L)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = tracks,
            secondaryTracks = emptyList(),
            query = "hello",
            region = vnRegion,
            now = neutralDate
        )
        assertEquals("mega_hit", ranked.first().id)
    }

    @Test
    fun tetSeasonPrioritizesTetHitsForShortQuery() {
        val tetDate = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 25, 12, 0, 0)
        }
        val tracks = listOf(
            track("generic", "Tết Này Con Không Về", "Someone", official = false).copy(streamCount = 100_000L),
            track("tet_hit", "Tết Đong Đầy", "KHOA", official = true).copy(streamCount = 250_000_000L)
        )

        val ranked = service.rankSearchTracks(
            primaryTracks = tracks,
            secondaryTracks = emptyList(),
            query = "tet",
            region = vnRegion,
            now = tetDate
        )
        assertEquals("tet_hit", ranked.first().id)
    }

    @Test
    fun soundCloudStyleSearchFiltersWorkAccurately() {
        val mixed = listOf(
            track("studio", "Nơi Này Có Anh", "Sơn Tùng M-TP", official = true).copy(durationSec = 260),
            track("artist_hit", "Chạy Ngay Đi", "Sơn Tùng M-TP", official = true).copy(durationSec = 250),
            track("sc_remix", "Nơi Này Có Anh (Vinahouse Remix)", "DJ Bi", source = TrackSource.SOUNDCLOUD).copy(durationSec = 240),
            track("long_set", "Nonstop V-Pop Mixset 2026 (1 Hour)", "DJ Nonstop", official = false).copy(durationSec = 3600),
            track("reaction", "Reaction Sơn Tùng M-TP", "Reviewer", official = false).copy(durationSec = 420)
        )

        val tracksOnly = service.applySearchFilter(mixed, "son tung", com.example.model.SearchFilterTab.TRACKS)
        assertTrue(tracksOnly.none { it.id == "long_set" })
        assertTrue(tracksOnly.none { it.id == "reaction" })

        val artistOnly = service.applySearchFilter(mixed, "son tung m tp", com.example.model.SearchFilterTab.ARTISTS)
        assertEquals("Sơn Tùng M-TP", artistOnly.first().artist)

        val scOnly = service.applySearchFilter(mixed, "noi nay co anh", com.example.model.SearchFilterTab.SOUNDCLOUD)
        assertEquals(listOf("sc_remix"), scOnly.map { it.id })

        val remixFirst = service.applySearchFilter(mixed, "noi nay co anh", com.example.model.SearchFilterTab.REMIX_LIVE)
        assertEquals("sc_remix", remixFirst.first().id)

        val longMixOnly = service.applySearchFilter(mixed, "vpop", com.example.model.SearchFilterTab.LONG_MIX)
        assertEquals("long_set", longMixOnly.first().id)
    }
}
