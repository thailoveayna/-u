package com.example.data

import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.TrackSource
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

enum class SeasonalEventType {
    CHRISTMAS,
    LUNAR_NEW_YEAR,
    TOP_STREAMS,
    VALENTINE,
    SUMMER_FEST
}

data class SeasonalEventInfo(
    val type: SeasonalEventType,
    val tabLabel: String,
    val headline: String,
    val subtitle: String,
    val countdownBadge: String,
    val ytQueries: List<String>,
    val scQuery: String
)

data class DiscoveryBucket(
    val vibeLabel: String,
    val ytQuery: String
)

data class SeasonalSpotlightHit(
    val title: String,
    val artist: String,
    val eventType: SeasonalEventType,
    val aliases: List<String> = emptyList(),
    val priorityWeight: Double = 1.0
) {
    val displaySuggestion: String
        get() = if (artist.isNotBlank()) "$title - $artist" else title
}

/**
 * Calendar-aware seasonal Hot Trend engine + Multi-Genre Diversity Mixer.
 *
 * Automatically inspects the device date to highlight active holiday waves (Christmas countdown,
 * upcoming Tết / Lunar New Year, Top Weekly Streams, Valentine, Summer) and diversifies Home
 * recommendations across multiple genres, cultures, and artists with strict artist de-duplication.
 */
object SeasonalTrendEngine {

    fun activeSeasonalEvents(
        region: MusicRegion,
        now: Calendar = Calendar.getInstance()
    ): List<SeasonalEventInfo> {
        val year = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1 // 1..12
        val day = now.get(Calendar.DAY_OF_MONTH)
        val isVietnam = region.code == "VN"
        val isVietnamOrSea = region.code in setOf("VN", "TH", "ID", "SG", "MY", "GLOBAL")

        val xmasEvent = buildChristmasEvent(year, month, day, isVietnam, isVietnamOrSea)
        val tetEvent = buildLunarNewYearEvent(year, month, day)
        val topStreamEvent = buildTopStreamsEvent(region)

        return when {
            // November 15 – December 28: Christmas Countdown + Early Tết Prep + Top Streams
            (month == 11 && day >= 15) || (month == 12 && day <= 28) -> {
                listOf(xmasEvent, tetEvent, topStreamEvent)
            }
            // Dec 29 – Feb 20: Lunar New Year peak + Top Streams + Valentine/Winter
            month == 12 || month == 1 || (month == 2 && day <= 20) -> {
                listOf(tetEvent, topStreamEvent, buildValentineEvent(region))
            }
            // May – August: Summer Hits + Top Streams + Viral
            month in 5..8 -> {
                listOf(topStreamEvent, buildSummerEvent(region), xmasEvent)
            }
            else -> {
                listOf(topStreamEvent, xmasEvent, tetEvent)
            }
        }
    }

    fun seasonalSearchQuickTerms(
        region: MusicRegion = RegionCatalog.GLOBAL,
        now: Calendar = Calendar.getInstance()
    ): List<String> {
        val month = now.get(Calendar.MONTH) + 1
        val isVn = region.code == "VN"
        return when {
            isVn && (month == 12 || month == 11) -> listOf(
                "All I Want for Christmas Is You",
                "Last Christmas",
                "Nhạc Giáng Sinh Việt",
                "Sơn Tùng M-TP",
                "HIEUTHUHAI",
                "SOOBIN",
                "Nhạc Tết 2027"
            )
            isVn && (month == 1 || month == 2) -> listOf(
                "Nhạc Tết sôi động",
                "Tết Đong Đầy",
                "Đi Về Nhà",
                "V-Pop Top Hits",
                "Wren Evans",
                "Lo-fi Việt chill"
            )
            isVn -> listOf(
                "Top Trending Việt Nam",
                "V-Pop mới nhất",
                "Indie Việt chill",
                "Rap Việt hot",
                "Ballad Việt",
                "Remix Việt Nam"
            )
            region.code == "KR" -> listOf(
                "K-Pop Top Hits",
                "Christmas K-Pop",
                "NewJeans",
                "Aespa",
                "K-R&B chill",
                "Seoul night drive"
            )
            region.code == "JP" -> listOf(
                "J-Pop Top Charts",
                "YOASOBI",
                "Fujii Kaze",
                "City Pop Japan",
                "Winter J-Pop",
                "Anime OST"
            )
            month == 12 || month == 11 -> listOf(
                "Christmas Hits",
                "All I Want For Christmas",
                "Last Christmas",
                "Top Global Streams",
                "Lo-fi winter chill",
                "K-Pop viral"
            )
            else -> listOf(
                "Top Trending ${region.name}",
                "Global Top 50",
                "Indie Acoustic",
                "US-UK Top Hits",
                "Lo-fi chill",
                "Night drive"
            )
        }
    }

    /**
     * Generates 4 distinct genre/culture discovery buckets so Home recommendations never cluster
     * around a single artist or narrow sub-genre. Increments [seed] on Refresh for fresh rotations.
     * When region is VN, all 4 discovery buckets focus deeply on Vietnamese music genres & artists.
     */
    fun diverseHomeBuckets(
        mood: MoodCategory,
        region: MusicRegion,
        seed: Int
    ): List<DiscoveryBucket> {
        val s = abs(seed)
        if (mood != MoodCategory.ALL) {
            return diverseMoodBuckets(mood, region, s)
        }

        val isVn = region.code == "VN"
        val isGlobal = region.code == "GLOBAL"

        if (isVn) {
            val vpopHotPool = listOf(
                DiscoveryBucket("V-Pop Hot", "nhạc trẻ V-Pop Việt Nam thịnh hành mới nhất official audio"),
                DiscoveryBucket("Top Việt Nam", "top nhạc Việt nghe nhiều nhất Sơn Tùng HIEUTHUHAI SOOBIN official MV"),
                DiscoveryBucket("V-Pop Viral", "V-Pop hot TikTok Dương Domic Quang Hùng MasterD Tăng Duy Tân official audio")
            )
            val vnBalladIndiePool = listOf(
                DiscoveryBucket("Ballad Việt", "nhạc ballad Việt Nam hay nhất Vũ Hoàng Dũng Hà Anh Tuấn official audio"),
                DiscoveryBucket("Indie Việt", "indie Việt Nam chill Ngọt Chillies Wren Evans buitruonglinh official audio"),
                DiscoveryBucket("Acoustic Việt", "nhạc acoustic Việt nhẹ nhàng Phan Mạnh Quỳnh Grey D Mỹ Tâm official audio")
            )
            val vnRapRnbPool = listOf(
                DiscoveryBucket("Rap Việt", "rap Việt chill Đen Vâu HIEUTHUHAI Low G MCK Obito official audio"),
                DiscoveryBucket("R&B Việt", "R&B Việt Nam tlinh RHYDER Binz JustaTee Phương Mỹ Chi official audio"),
                DiscoveryBucket("Underground VN", "nhạc trẻ Việt Nam mới ra mắt Wxrdie B Ray Karik AMEE official MV")
            )
            val vnChillRemixPool = listOf(
                DiscoveryBucket("Lo-Fi Việt", "nhạc lofi Việt Nam chill đêm khuya buồn nhẹ nhàng"),
                DiscoveryBucket("Remix Việt", "nhạc trẻ Việt Nam remix hot TikTok vinahouse mới nhất"),
                DiscoveryBucket("Hit Việt 2026", "nhạc Việt hay nhất 2026 Hòa Minzy Đức Phúc Erik Quân AP official audio")
            )
            return listOf(
                vpopHotPool[s % vpopHotPool.size],
                vnBalladIndiePool[(s + 1) % vnBalladIndiePool.size],
                vnRapRnbPool[(s + 2) % vnRapRnbPool.size],
                vnChillRemixPool[(s + 3) % vnChillRemixPool.size]
            )
        }

        val localPool = if (isGlobal) {
            listOf(
                DiscoveryBucket("Global Hit", "global top 50 music hits official audio"),
                DiscoveryBucket("Billboard", "billboard hot 100 pop hits official audio"),
                DiscoveryBucket("Viral 50", "viral hits pop music 2026 official audio")
            )
        } else {
            listOf(
                DiscoveryBucket("${region.code} Top", region.ytTrendingQuery),
                DiscoveryBucket("${region.code} Hit", "${region.name} popular songs chart official audio")
            )
        }

        val indieBalladPool = listOf(
            DiscoveryBucket("Indie", "indie alternative dreamy pop hits official audio"),
            DiscoveryBucket("Acoustic", "acoustic indie folk chill hits official audio"),
            DiscoveryBucket("R&B Soul", "modern R&B soul velvet vocals official audio")
        )

        val internationalPool = listOf(
            DiscoveryBucket("US-UK Hit", "US UK pop hits Weeknd Taylor Swift Bruno Mars official audio"),
            DiscoveryBucket("K-Pop", "K-Pop top chart hits NewJeans Aespa Jungkook official audio"),
            DiscoveryBucket("J-Pop / City", "J-Pop anime YOASOBI Fujii Kaze city pop official audio"),
            DiscoveryBucket("US-UK Viral", "top pop synth hits Billie Eilish Dua Lipa Sabrina Carpenter")
        )

        val urbanChillPool = listOf(
            DiscoveryBucket("Hip-Hop", "hip hop melodic rap trending hits official audio"),
            DiscoveryBucket("Electronic", "electronic synthwave house dance hits official audio"),
            DiscoveryBucket("Lo-Fi", "lofi chillhop study beats ambient music")
        )

        return listOf(
            localPool[s % localPool.size],
            indieBalladPool[(s + 1) % indieBalladPool.size],
            internationalPool[(s + 2) % internationalPool.size],
            urbanChillPool[(s + 3) % urbanChillPool.size]
        )
    }

    private fun diverseMoodBuckets(
        mood: MoodCategory,
        region: MusicRegion,
        seed: Int
    ): List<DiscoveryBucket> {
        if (region.code == "VN") {
            val vnPool: List<DiscoveryBucket> = when (mood) {
                MoodCategory.CHILL -> listOf(
                    DiscoveryBucket("Acoustic Việt", "nhạc acoustic Việt Nam chill nhẹ nhàng Vũ Hoàng Dũng official audio"),
                    DiscoveryBucket("Lo-Fi Việt", "nhạc lofi Việt Nam chill thư giãn buổi tối"),
                    DiscoveryBucket("R&B Việt", "R&B Việt Nam chill Grey D tlinh Wren Evans official audio"),
                    DiscoveryBucket("Ballad Nhẹ", "nhạc ballad Việt Nam êm dịu Hà Anh Tuấn Mỹ Tâm official audio")
                )
                MoodCategory.FOCUS -> listOf(
                    DiscoveryBucket("Piano Việt", "nhạc không lời piano Việt Nam thư giãn học bài tập trung"),
                    DiscoveryBucket("Lo-Fi Học Bài", "nhạc lofi chill Việt Nam không lời tập trung làm việc"),
                    DiscoveryBucket("Guitar Việt", "nhạc guitar acoustic Việt Nam không lời nhẹ nhàng"),
                    DiscoveryBucket("Chill Nhẹ", "nhạc indie Việt Nam nhẹ nhàng tập trung Vũ Ngọt")
                )
                MoodCategory.WORKOUT -> listOf(
                    DiscoveryBucket("Remix Việt", "nhạc Việt remix sôi động tập gym vinahouse bass mạnh"),
                    DiscoveryBucket("Rap Việt Sung", "rap Việt năng lượng HIEUTHUHAI Binz Karik Low G official audio"),
                    DiscoveryBucket("V-Pop Quẩy", "nhạc trẻ V-Pop sôi động dance remix Tăng Duy Tân SOOBIN"),
                    DiscoveryBucket("EDM Việt", "nhạc EDM Việt Nam remix Masew Touliver bùng nổ")
                )
                MoodCategory.LATE_NIGHT -> listOf(
                    DiscoveryBucket("Ballad Đêm", "nhạc ballad Việt Nam đêm khuya tâm trạng buồn official audio"),
                    DiscoveryBucket("Lo-Fi Đêm", "nhạc lofi Việt Nam đêm khuya mưa buồn chill"),
                    DiscoveryBucket("Indie Đêm", "nhạc indie Việt đêm khuya Vũ buitruonglinh Chillies"),
                    DiscoveryBucket("R&B Khuya", "R&B Việt Nam đêm khuya chill nhẹ tlinh Obito MCK")
                )
                MoodCategory.ENERGIZE -> listOf(
                    DiscoveryBucket("V-Pop Sôi Động", "nhạc trẻ V-Pop sôi động yêu đời mới nhất official MV"),
                    DiscoveryBucket("Hit Quẩy VN", "nhạc Việt vui tươi năng lượng Anh Trai Say Hi SOOBIN HIEUTHUHAI"),
                    DiscoveryBucket("Remix TikTok", "nhạc trẻ Việt Nam remix hot TikTok vui nhộn"),
                    DiscoveryBucket("Pop Dance VN", "V-Pop dance pop Hoàng Thùy Linh MIN AMEE Bích Phương")
                )
                MoodCategory.INDIE -> listOf(
                    DiscoveryBucket("Indie Việt", "nhạc indie Việt Nam hay nhất Vũ Ngọt Cá Hồi Hoang"),
                    DiscoveryBucket("Indie Chill", "indie acoustic Việt Nam chill Đà Lạt Chillies Trang"),
                    DiscoveryBucket("Underground VN", "indie R&B Việt Nam Wren Evans Marzuz Thắng Obito"),
                    DiscoveryBucket("Nhạc Mộc VN", "nhạc mộc acoustic Việt Nam buitruonglinh Hoàng Dũng Phan Mạnh Quỳnh")
                )
                MoodCategory.ALL -> emptyList()
            }
            if (vnPool.isEmpty()) return emptyList()
            val shift = seed % vnPool.size
            return List(vnPool.size) { idx -> vnPool[(idx + shift) % vnPool.size] }
        }

        val tag = region.moodRegionTag.trim()
        val suffix = if (tag.isNotEmpty()) " $tag" else ""
        val pool: List<DiscoveryBucket> = when (mood) {
            MoodCategory.CHILL -> listOf(
                DiscoveryBucket("Chill Acoustic", "chill acoustic songs$suffix official audio"),
                DiscoveryBucket("Lo-Fi Beats", "lofi chill beats aesthetic night music"),
                DiscoveryBucket("R&B Mellow", "mellow R&B slow jam chill official audio"),
                DiscoveryBucket("Dream Pop", "dreamy indie chill sunset music")
            )
            MoodCategory.FOCUS -> listOf(
                DiscoveryBucket("Deep Focus", "deep focus ambient electronic instrumental"),
                DiscoveryBucket("Piano Study", "cinematic soft piano study concentration"),
                DiscoveryBucket("Synth Focus", "minimal synthwave coding focus beats"),
                DiscoveryBucket("Jazz Lo-Fi", "smooth jazz lofi cafe study instrumental")
            )
            MoodCategory.WORKOUT -> listOf(
                DiscoveryBucket("Gym Bass", "high energy EDM bass workout music"),
                DiscoveryBucket("Rap Hype", "hype hip hop rap workout$suffix"),
                DiscoveryBucket("Phonk / Trap", "phonk trap gym motivation beats"),
                DiscoveryBucket("Dance Pop", "upbeat electro pop cardio hits")
            )
            MoodCategory.LATE_NIGHT -> listOf(
                DiscoveryBucket("Midnight R&B", "late night R&B slow vibes$suffix"),
                DiscoveryBucket("Synthwave", "night drive retrowave synthwave neon"),
                DiscoveryBucket("Ballad Đêm", "nhạc đêm khuya ballad nhẹ nhàng$suffix"),
                DiscoveryBucket("Ambient", "midnight dreamy lo-fi rain chill")
            )
            MoodCategory.ENERGIZE -> listOf(
                DiscoveryBucket("Dance Pop", "feel good upbeat pop hits$suffix"),
                DiscoveryBucket("K-Pop Energy", "energetic K-Pop dance hits official audio"),
                DiscoveryBucket("House Groove", "funky nu disco house dance groove"),
                DiscoveryBucket("Indie Pop", "sunny indie pop upbeat rhythm")
            )
            MoodCategory.INDIE -> listOf(
                DiscoveryBucket("Indie Việt", "indie acoustic Việt Nam chill hay nhất"),
                DiscoveryBucket("Alt Indie", "alternative indie rock bedroom pop hits"),
                DiscoveryBucket("Dream Indie", "dream pop shoegaze indie aesthetic"),
                DiscoveryBucket("Indie Folk", "warm indie folk guitar vocals")
            )
            MoodCategory.ALL -> emptyList()
        }
        if (pool.isEmpty()) return emptyList()
        val shift = seed % pool.size
        return List(pool.size) { idx -> pool[(idx + shift) % pool.size] }
    }

    private const val PRIMARY_MIN_TRENDING_VIEWS = 50_000L
    private const val FALLBACK_MIN_TRENDING_VIEWS = 10_000L

    private val NON_MUSIC_SPAM_REGEX = Regex(
        """(#shorts?\b|\bshorts?\b|\bteaser\b|\btrailer\b|\bsnippet\b|\bpreview\b|\btutorial\b|\bhow\s+to\b|\blesson\b|\breaction\b|\breacting\b|\binterview\b|\bpodcast\b|\bunboxing\b|\bbehind\s+the\s+scenes\b|\bmaking\s+of\b|\bvlog\b|\bgameplay\b|\breview\b|\bfull\s+show\b|\b1\s*hour\b|\b2\s*hours?\b|\b10\s*hours?\b|\bloop\s*1h\b|hướng\s*dẫn|phản\s*ứng|phỏng\s*vấn|hậu\s*trường|nhá\s*hàng|livestream|tuyển\s*tập\s*\d+\s*(tiếng|giờ))""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_CHANNEL_HINT_REGEX = Regex(
        """(\bvevo\b|\bofficial\b|\brecords\b|\bentertainment\b|\bmusic\b|-\s*topic$)""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Rejects shorts, teasers, tutorials, podcasts, ultra-short clips (< 60s), and multi-hour mixes (> 15m).
     */
    fun isSpamOrNonMusicTrack(track: Track): Boolean {
        if (track.sourceType == TrackSource.DEMO || track.sourceType == TrackSource.LOCAL) return false
        val title = track.title.trim()
        if (title.length < 2) return true
        if (NON_MUSIC_SPAM_REGEX.containsMatchIn(title)) return true
        if (track.durationSec in 1..59) return true
        if (track.durationSec > 900) return true
        return false
    }

    /**
     * Returns true when a track originates from a verified artist, `- Topic`, VEVO, or official label channel.
     */
    fun isVerifiedMusicAuthority(track: Track): Boolean {
        if (track.isOfficialChannel) return true
        return OFFICIAL_CHANNEL_HINT_REGEX.containsMatchIn(track.artist)
    }

    /**
     * Applies strict client-side quality filtering for Home discovery buckets:
     * - Drops spam/shorts/teasers/non-music uploads
     * - Enforces view-count threshold (>= 50,000 primary; falls back to >= 10,000 if fewer than 10 match)
     * - Never admits tracks with explicitly known low view counts (< 10,000)
     */
    fun filterQualityTracks(
        rawTracks: List<Track>,
        minDesiredCount: Int = 10,
        strictPrimaryViews: Long = PRIMARY_MIN_TRENDING_VIEWS,
        fallbackMinViews: Long = FALLBACK_MIN_TRENDING_VIEWS
    ): List<Track> {
        val nonSpam = rawTracks.filterNot(::isSpamOrNonMusicTrack)
        if (nonSpam.isEmpty()) return emptyList()

        // Tier 1: Strictly >= 50,000 views OR verified YouTube Music official chart/topic track with omitted count (0L)
        val tier1 = nonSpam.filter { track ->
            track.streamCount >= strictPrimaryViews ||
                (track.streamCount == 0L && track.isOfficialChannel && track.sourceType == TrackSource.PIPED)
        }
        if (tier1.size >= minDesiredCount) {
            return tier1
        }

        // Tier 2 (graceful fallback): Widen to >= 10,000 views while STILL blocking < 10,000 view uploads
        val tier2 = nonSpam.filter { track ->
            track.streamCount >= fallbackMinViews ||
                (track.streamCount == 0L && isVerifiedMusicAuthority(track) && track.sourceType == TrackSource.PIPED)
        }
        if (tier2.isNotEmpty()) {
            return tier2
        }

        // Last resort only if API omitted all counts (0L); still block explicitly low counts (1..9999)
        return nonSpam.filter { it.streamCount == 0L || it.streamCount >= fallbackMinViews }
    }

    /**
     * Strict round-robin diversity ranker:
     * - Filters spam/low-view uploads first so Home stays crisp & high quality.
     * - Interleaves tracks across distinct genre buckets so every viewport has multi-genre variety.
     * - Caps tracks per normalized artist ([maxPerArtist]) and forbids back-to-back same artist.
     * - Deduplicates near-identical song titles (e.g., Official MV vs Lyrics vs Remix).
     */
    fun mixDiverseTracks(
        buckets: List<Pair<String, List<Track>>>,
        maxPerArtist: Int = 1,
        maxTotal: Int = 28,
        regionBoost: (Track) -> Double = { 0.0 }
    ): List<Track> {
        if (buckets.isEmpty()) return emptyList()
        val queues = buckets.map { (label, tracks) ->
            val filtered = filterQualityTracks(
                rawTracks = tracks,
                minDesiredCount = 8,
                strictPrimaryViews = PRIMARY_MIN_TRENDING_VIEWS,
                fallbackMinViews = FALLBACK_MIN_TRENDING_VIEWS
            ).sortedByDescending { popularityQualityScore(it, 0) + regionBoost(it) }
            label to ArrayDeque(filtered)
        }
        val result = ArrayList<Track>(maxTotal)
        val seenIds = HashSet<String>()
        val seenTitleKeys = HashSet<String>()
        val artistCounts = HashMap<String, Int>()
        var lastArtistKey = ""

        fun tryOfferPass(artistCap: Int) {
            var progressed = true
            while (progressed && result.size < maxTotal) {
                progressed = false
                for ((vibeLabel, queue) in queues) {
                    if (result.size >= maxTotal) break
                    var picked: Track? = null
                    val skipped = ArrayList<Track>()
                    while (queue.isNotEmpty()) {
                        val candidate = queue.removeFirst()
                        if (candidate.id in seenIds) continue
                        val titleKey = normalizeTitleKey(candidate.title)
                        if (titleKey.length >= 4 && titleKey in seenTitleKeys) continue
                        val artistKey = normalizeArtistKey(candidate.artist)
                        val count = artistCounts[artistKey] ?: 0
                        if (artistKey.isNotEmpty() && (count >= artistCap || artistKey == lastArtistKey)) {
                            skipped.add(candidate)
                            continue
                        }
                        picked = candidate.copy(
                            vibeBadge = candidate.vibeBadge.ifBlank { vibeLabel }
                        )
                        seenIds.add(candidate.id)
                        if (titleKey.length >= 4) seenTitleKeys.add(titleKey)
                        if (artistKey.isNotEmpty()) {
                            artistCounts[artistKey] = count + 1
                            lastArtistKey = artistKey
                        }
                        break
                    }
                    // Put artist-deferred tracks back at tail of bucket for a relaxed second pass if needed
                    for (s in skipped) queue.addLast(s)
                    if (picked != null) {
                        result.add(picked)
                        progressed = true
                    }
                }
            }
        }

        // Pass 1: Strict cap (e.g. 1 song per artist -> ultra-diverse feed!)
        tryOfferPass(artistCap = maxPerArtist)
        // Pass 2: Gently fill up to minimum healthy feed length (allow 2 per artist only if needed)
        if (result.size < 14) {
            tryOfferPass(artistCap = maxPerArtist + 1)
        }
        return result
    }

    /**
     * Strict Hot Trend ranker:
     * 1. Strips non-music/spam/shorts/teaser titles and tracks with low view counts
     *    (>= 50,000 views primary threshold, graceful fallback to >= 10,000 if fewer than 10 qualify).
     * 2. Ranks #1, #2, #3 by real popularity/view count + official channel authority + regional affinity.
     * 3. Deduplicates identical/near-identical titles and caps repeated artists.
     */
    fun rankHotTrendTracks(
        rawTracks: List<Track>,
        eventBadge: String,
        maxTotal: Int = 18,
        regionBoost: (Track) -> Double = { 0.0 }
    ): List<Track> {
        val qualityPool = filterQualityTracks(
            rawTracks = rawTracks,
            minDesiredCount = 10,
            strictPrimaryViews = PRIMARY_MIN_TRENDING_VIEWS,
            fallbackMinViews = FALLBACK_MIN_TRENDING_VIEWS
        )

        val deduped = ArrayList<Track>(maxTotal)
        val seenIds = HashSet<String>()
        val seenTitleKeys = HashSet<String>()
        val artistCounts = HashMap<String, Int>()

        val scored = qualityPool.mapIndexed { index, track ->
            Pair(track, popularityQualityScore(track, index) + regionBoost(track))
        }.sortedByDescending { it.second }

        for ((track, _) in scored) {
            if (deduped.size >= maxTotal) break
            if (!seenIds.add(track.id)) continue
            val titleKey = normalizeTitleKey(track.title)
            if (titleKey.length >= 4 && !seenTitleKeys.add(titleKey)) continue
            val artistKey = normalizeArtistKey(track.artist)
            val count = artistCounts[artistKey] ?: 0
            if (artistKey.isNotEmpty() && count >= 2) continue
            if (artistKey.isNotEmpty()) artistCounts[artistKey] = count + 1
            deduped.add(track.copy(vibeBadge = eventBadge))
        }
        return deduped
    }

    private fun popularityQualityScore(track: Track, originalIndex: Int): Double {
        // Log-scaled popularity so 100M+ hits decisively outrank 50K tracks while keeping smooth tiers
        val streamScore = if (track.streamCount >= FALLBACK_MIN_TRENDING_VIEWS) {
            ln(track.streamCount.toDouble() + 1.0) * 14.0
        } else if (track.isOfficialChannel && track.streamCount == 0L) {
            // Official YouTube Music Chart / Topic entries where API omits raw view count
            185.0
        } else {
            40.0
        }

        val authorityBonus = when {
            track.isOfficialChannel -> 36.0
            OFFICIAL_CHANNEL_HINT_REGEX.containsMatchIn(track.artist) -> 18.0
            else -> 0.0
        }

        val sourceBonus = if (track.sourceType == TrackSource.PIPED) 12.0 else 0.0
        val relevanceBonus = (28 - originalIndex.coerceAtMost(28)) * 1.1
        return streamScore + authorityBonus + sourceBonus + relevanceBonus
    }

    private fun buildChristmasEvent(
        year: Int,
        month: Int,
        day: Int,
        isVietnam: Boolean,
        isVietnamOrSea: Boolean
    ): SeasonalEventInfo {
        val daysToXmas = daysUntil(month, day, targetMonth = 12, targetDay = 25, year = year)
        val badge = when {
            daysToXmas == 0 -> "🎄 Hôm nay là Giáng Sinh!"
            daysToXmas in 1..45 -> "🎄 Còn $daysToXmas ngày đến Giáng Sinh"
            else -> "🎄 Tuyển tập Giáng Sinh Hot"
        }
        val queries = when {
            isVietnam -> listOf(
                "nhạc Giáng Sinh Noel Việt Nam hay nhất V-Pop acoustic official audio",
                "nhạc mùa đông Việt Nam ballad chill Giáng Sinh 2026 official MV"
            )
            isVietnamOrSea -> listOf(
                "Christmas songs top hits All I Want For Christmas Last Christmas",
                "nhạc Giáng Sinh Noel hay nhất Việt Nam acoustic remix"
            )
            else -> listOf(
                "Christmas top streaming hits 2026 official audio",
                "winter holiday cozy pop hits Michael Buble Ariana Grande"
            )
        }
        return SeasonalEventInfo(
            type = SeasonalEventType.CHRISTMAS,
            tabLabel = "🎄 Giáng Sinh",
            headline = "Hot Trend Mùa Giáng Sinh",
            subtitle = if (isVietnam) {
                "Những bản hit Noel & mùa đông Việt Nam đang được nghe nhiều nhất"
            } else {
                "Những bản hit Noel đang bùng nổ lượt stream toàn cầu & Việt Nam"
            },
            countdownBadge = badge,
            ytQueries = queries,
            scQuery = if (isVietnam) "nhac giang sinh noel viet nam lofi chill" else "christmas holiday lofi pop remix"
        )
    }

    private fun buildLunarNewYearEvent(
        year: Int,
        month: Int,
        day: Int
    ): SeasonalEventInfo {
        // Approximate upcoming Lunar New Year date (Feb 6, 2027 / Jan 26, 2028)
        val tetYear = if (month >= 3) year + 1 else year
        val (tetMonth, tetDay) = when (tetYear) {
            2026 -> 2 to 17
            2027 -> 2 to 6
            2028 -> 1 to 26
            else -> 2 to 1
        }
        val daysToTet = daysUntil(month, day, targetMonth = tetMonth, targetDay = tetDay, year = year)
        val badge = when {
            daysToTet in 0..7 -> "🧧 Không khí Tết $tetYear ngập tràn!"
            daysToTet in 8..90 -> "🧧 Còn $daysToTet ngày đến Tết $tetYear"
            else -> "🧧 Nhạc Xuân & Tết Sôi Động"
        }
        return SeasonalEventInfo(
            type = SeasonalEventType.LUNAR_NEW_YEAR,
            tabLabel = "🧧 Sắp Tết",
            headline = "Đón Sóng Nhạc Tết $tetYear",
            subtitle = "Tết Đong Đầy, Đi Về Nhà và loạt hit xuân tăng tốc lượt nghe",
            countdownBadge = badge,
            ytQueries = listOf(
                "nhạc Tết sôi động hay nhất Tết Đong Đầy Đi Về Nhà official MV",
                "nhạc Xuân V-Pop mới nhất đón Tết remix chill"
            ),
            scQuery = "nhac tet vietnam xuan remix"
        )
    }

    private fun buildTopStreamsEvent(region: MusicRegion): SeasonalEventInfo {
        val isVn = region.code == "VN"
        val labelRegion = if (region.code == "GLOBAL") "Toàn Cầu" else region.name
        val queries = if (isVn) {
            listOf(
                "Top 50 Việt Nam nhạc trẻ V-Pop thịnh hành official audio",
                "bảng xếp hạng nhạc Việt nghe nhiều nhất 2026 official MV"
            )
        } else {
            listOf(
                region.ytTrendingQuery,
                "most streamed songs 2026 global top hits official audio"
            )
        }
        return SeasonalEventInfo(
            type = SeasonalEventType.TOP_STREAMS,
            tabLabel = "🔥 Top Stream",
            headline = "BXH Lượt Nghe $labelRegion",
            subtitle = if (isVn) {
                "Các ca khúc V-Pop & nhạc Việt dẫn đầu lượng phát trực tuyến tuần này"
            } else {
                "Các ca khúc dẫn đầu lượng phát trực tuyến tuần này"
            },
            countdownBadge = "🔥 Cập nhật theo lượt stream",
            ytQueries = queries,
            scQuery = region.scTrendingQuery
        )
    }

    private fun buildValentineEvent(region: MusicRegion): SeasonalEventInfo {
        val isVn = region.code == "VN"
        return SeasonalEventInfo(
            type = SeasonalEventType.VALENTINE,
            tabLabel = "💖 Tình Yêu",
            headline = "Hot Trend Mùa Yêu",
            subtitle = "Những bản tình ca ngọt ngào đạt triệu lượt phát",
            countdownBadge = "💖 Playlist Tình Ca Đang Hot",
            ytQueries = if (isVn) {
                listOf(
                    "nhạc tình yêu ngọt ngào V-Pop ballad Việt Nam official audio",
                    "tình ca Việt Nam hay nhất Vũ Hoàng Dũng Grey D Hà Anh Tuấn official MV"
                )
            } else {
                listOf(
                    "nhạc tình yêu ngọt ngào V-Pop ballad hits official audio",
                    "romantic pop love songs top streams official audio"
                )
            },
            scQuery = if (isVn) "nhac tinh yeu viet nam chill lofi" else "romantic love songs chill acoustic"
        )
    }

    private fun buildSummerEvent(region: MusicRegion): SeasonalEventInfo {
        val isVn = region.code == "VN"
        return SeasonalEventInfo(
            type = SeasonalEventType.SUMMER_FEST,
            tabLabel = "☀️ Mùa Hè",
            headline = "Sôi Động Mùa Hè",
            subtitle = "Nhạc đi biển, EDM & Pop bùng nổ lượt nghe",
            countdownBadge = "☀️ Summer Stream Wave",
            ytQueries = if (isVn) {
                listOf(
                    "nhạc mùa hè Việt Nam sôi động đi biển du lịch V-Pop official audio",
                    "nhạc trẻ Việt Nam remix mùa hè chill hay nhất 2026"
                )
            } else {
                listOf(
                    "summer hits dance pop 2026 ${region.moodRegionTag} official audio",
                    "nhạc mùa hè sôi động du lịch chill"
                )
            },
            scQuery = if (isVn) "nhac viet mua he remix chill" else "summer tropical house pop remix"
        )
    }

    private fun daysUntil(
        nowMonth: Int,
        nowDay: Int,
        targetMonth: Int,
        targetDay: Int,
        year: Int
    ): Int {
        val today = Calendar.getInstance().apply {
            set(year, nowMonth - 1, nowDay, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = Calendar.getInstance().apply {
            val targetYear = if (targetMonth < nowMonth || (targetMonth == nowMonth && targetDay < nowDay)) {
                year + 1
            } else {
                year
            }
            set(targetYear, targetMonth - 1, targetDay, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = target.timeInMillis - today.timeInMillis
        return (diffMs / (24L * 60L * 60L * 1000L)).toInt().coerceAtLeast(0)
    }

    private fun normalizeArtistKey(raw: String): String {
        val clean = raw.lowercase(Locale.ROOT)
            .replace(" - topic", "")
            .replace("official", "")
            .replace("vevo", "")
            .split(",", "&", " x ", " ft.", " feat.", "·", "|")
            .firstOrNull()
            .orEmpty()
            .replace(Regex("[^\\p{L}\\p{N}]"), "")
            .trim()
        return clean.take(24)
    }

    private val CHRISTMAS_SPOTLIGHTS = listOf(
        SeasonalSpotlightHit("All I Want for Christmas Is You", "Mariah Carey", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "xmas", "christmas"), 1.5),
        SeasonalSpotlightHit("Last Christmas", "Wham!", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "xmas", "christmas"), 1.35),
        SeasonalSpotlightHit("Santa Tell Me", "Ariana Grande", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "christmas"), 1.25),
        SeasonalSpotlightHit("Jingle Bell Rock", "Bobby Helms", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "christmas"), 1.2),
        SeasonalSpotlightHit("Rockin' Around the Christmas Tree", "Brenda Lee", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "christmas"), 1.15),
        SeasonalSpotlightHit("Mistletoe", "Justin Bieber", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "christmas"), 1.15),
        SeasonalSpotlightHit("Snowman", "Sia", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "winter"), 1.2),
        SeasonalSpotlightHit("Feliz Navidad", "José Feliciano", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "christmas"), 1.15),
        SeasonalSpotlightHit("Underneath the Tree", "Kelly Clarkson", SeasonalEventType.CHRISTMAS, listOf("christmas"), 1.1),
        SeasonalSpotlightHit("It's Beginning to Look a Lot Like Christmas", "Michael Bublé", SeasonalEventType.CHRISTMAS, listOf("christmas"), 1.1),
        SeasonalSpotlightHit("We Wish You a Merry Christmas", "", SeasonalEventType.CHRISTMAS, listOf("giang sinh", "noel", "christmas"), 1.05),
        SeasonalSpotlightHit("Silent Night", "", SeasonalEventType.CHRISTMAS, listOf("dem thanh vo cung", "noel", "giang sinh"), 1.05),
        SeasonalSpotlightHit("Bài Thánh Ca Buồn", "", SeasonalEventType.CHRISTMAS, listOf("noel", "giang sinh"), 1.2),
        SeasonalSpotlightHit("Hai Mùa Noel", "", SeasonalEventType.CHRISTMAS, listOf("noel", "giang sinh"), 1.1)
    )

    private val TET_SPOTLIGHTS = listOf(
        SeasonalSpotlightHit("Tết Đong Đầy", "KHOA", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "xuan", "nhac tet"), 1.45),
        SeasonalSpotlightHit("Đi Về Nhà", "Đen x JustaTee", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "xuan", "nhac tet"), 1.35),
        SeasonalSpotlightHit("Chuyện Cũ Bỏ Qua", "Bích Phương", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "xuan"), 1.25),
        SeasonalSpotlightHit("Ngày Xuân Long Phụng Sum Vầy", "", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "xuan", "nhac xuan"), 1.25),
        SeasonalSpotlightHit("Một Năm Mới Bình An", "Sơn Tùng M-TP", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "xuan"), 1.25),
        SeasonalSpotlightHit("Bao Giờ Lấy Chồng", "Bích Phương", SeasonalEventType.LUNAR_NEW_YEAR, listOf("tet", "nhac tet"), 1.1)
    )

    private val VALENTINE_SPOTLIGHTS = listOf(
        SeasonalSpotlightHit("Lover", "Taylor Swift", SeasonalEventType.VALENTINE, listOf("valentine", "tinh yeu"), 1.25),
        SeasonalSpotlightHit("Perfect", "Ed Sheeran", SeasonalEventType.VALENTINE, listOf("valentine", "love"), 1.25),
        SeasonalSpotlightHit("All of Me", "John Legend", SeasonalEventType.VALENTINE, listOf("valentine", "love"), 1.2),
        SeasonalSpotlightHit("Hơn Cả Yêu", "Đức Phúc", SeasonalEventType.VALENTINE, listOf("valentine", "le tinh nhan"), 1.25)
    )

    private val SUMMER_SPOTLIGHTS = listOf(
        SeasonalSpotlightHit("Cruel Summer", "Taylor Swift", SeasonalEventType.SUMMER_FEST, listOf("summer", "mua he"), 1.25),
        SeasonalSpotlightHit("Espresso", "Sabrina Carpenter", SeasonalEventType.SUMMER_FEST, listOf("summer"), 1.2),
        SeasonalSpotlightHit("Mùa Hè Tuyệt Vời", "Đức Phúc", SeasonalEventType.SUMMER_FEST, listOf("mua he", "summer"), 1.2)
    )

    private val SEASONAL_KEYWORDS = mapOf(
        SeasonalEventType.CHRISTMAS to listOf(
            "christmas", "xmas", "noel", "giang sinh", "santa", "jingle", "mistletoe",
            "snowman", "feliz navidad", "silent night", "thanh ca", "winter wonderland", "holiday"
        ),
        SeasonalEventType.LUNAR_NEW_YEAR to listOf(
            "tet", "xuan", "nam moi", "giao thua", "mung 1", "lunar new year", "chuc tet"
        ),
        SeasonalEventType.VALENTINE to listOf(
            "valentine", "tinh nhan", "my love", "lover", "hon ca yeu"
        ),
        SeasonalEventType.SUMMER_FEST to listOf(
            "summer", "mua he", "bien xanh", "nang he"
        )
    )

    fun activePrimaryEventType(now: Calendar = Calendar.getInstance()): SeasonalEventType {
        val month = now.get(Calendar.MONTH) + 1
        val day = now.get(Calendar.DAY_OF_MONTH)
        return when {
            (month == 11 && day >= 15) || (month == 12 && day <= 28) -> SeasonalEventType.CHRISTMAS
            month == 12 || month == 1 || (month == 2 && day <= 20) -> {
                if (month == 2 && day in 10..16) SeasonalEventType.VALENTINE
                else SeasonalEventType.LUNAR_NEW_YEAR
            }
            month in 5..8 -> SeasonalEventType.SUMMER_FEST
            else -> SeasonalEventType.TOP_STREAMS
        }
    }

    fun activeEventCacheTag(now: Calendar = Calendar.getInstance()): String {
        val event = activePrimaryEventType(now)
        return "${event.name}_${now.get(Calendar.YEAR)}_${now.get(Calendar.MONTH) + 1}"
    }

    private fun activeSpotlights(now: Calendar): List<SeasonalSpotlightHit> {
        val month = now.get(Calendar.MONTH) + 1
        val day = now.get(Calendar.DAY_OF_MONTH)
        return when {
            (month == 11 && day >= 15) || (month == 12 && day <= 28) -> CHRISTMAS_SPOTLIGHTS
            month == 12 || month == 1 || (month == 2 && day <= 20) -> {
                if (month == 2 && day in 10..16) VALENTINE_SPOTLIGHTS + TET_SPOTLIGHTS
                else TET_SPOTLIGHTS + (if (month == 2 && day >= 1) VALENTINE_SPOTLIGHTS else emptyList())
            }
            month in 5..8 -> SUMMER_SPOTLIGHTS
            else -> emptyList()
        }
    }

    /**
     * Returns active seasonal/holiday spotlight songs whose title, artist, or holiday alias
     * closely matches [query] (e.g. typing "all" during Christmas returns "All I Want for Christmas Is You").
     */
    fun matchingSeasonalSpotlights(
        query: String,
        region: MusicRegion = RegionCatalog.GLOBAL,
        now: Calendar = Calendar.getInstance()
    ): List<SeasonalSpotlightHit> {
        val normQuery = YouTubeMusicService.normalizeSearchText(query)
        if (normQuery.length < 2) return emptyList()
        val isVn = region.code == "VN"

        return activeSpotlights(now).mapNotNull { hit ->
            val normTitle = YouTubeMusicService.normalizeSearchText(hit.title)
            val normArtist = YouTubeMusicService.normalizeSearchText(hit.artist)
            val aliasMatched = hit.aliases.any { alias ->
                alias == normQuery || (normQuery.length >= 3 && (alias.startsWith(normQuery) || normQuery.contains(alias)))
            }
            val score = when {
                normTitle == normQuery -> 120.0
                normTitle.startsWith("$normQuery ") -> 98.0
                normTitle.startsWith(normQuery) -> 90.0
                normQuery.length >= 4 && normTitle.contains(normQuery) -> 62.0
                normArtist.isNotEmpty() && normQuery.length >= 3 && normArtist.startsWith(normQuery) -> 56.0
                aliasMatched -> 48.0
                else -> return@mapNotNull null
            } * hit.priorityWeight + (if (isVn && hit.aliases.contains("noel") && hit.artist.isEmpty()) 4.0 else 0.0)
            hit to score
        }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(3)
    }

    /**
     * Computes a seasonal event relevance boost for [track] relative to [query] and the current date.
     * Ensures trending holiday hits (e.g., Mariah Carey's "All I Want for Christmas Is You" when
     * searching "all" in December) outrank generic matches during that event window.
     */
    fun seasonalEventBoostScore(
        track: Track,
        query: String,
        region: MusicRegion = RegionCatalog.GLOBAL,
        now: Calendar = Calendar.getInstance()
    ): Double {
        val primaryEvent = activePrimaryEventType(now)
        if (primaryEvent == SeasonalEventType.TOP_STREAMS) return 0.0

        val normQuery = YouTubeMusicService.normalizeSearchText(query)
        val normTitle = YouTubeMusicService.normalizeSearchText(track.title)
        val normArtist = YouTubeMusicService.normalizeSearchText(track.artist)
        val normText = "$normTitle $normArtist"

        var boost = 0.0
        val spotlights = matchingSeasonalSpotlights(query, region, now)
        for (hit in spotlights) {
            val hitTitle = YouTubeMusicService.normalizeSearchText(hit.title)
            val hitArtist = YouTubeMusicService.normalizeSearchText(hit.artist)
            val titleMatches = normTitle.contains(hitTitle) || hitTitle.contains(normTitle.takeIf { it.length >= 6 } ?: "___")
            val artistMatches = hitArtist.isEmpty() || normArtist.contains(hitArtist) || normTitle.contains(hitArtist)
            if (titleMatches && artistMatches) {
                boost = maxOf(boost, 95.0 * hit.priorityWeight)
            } else if (titleMatches) {
                boost = maxOf(boost, 52.0 * hit.priorityWeight)
            }
        }

        val keywords = SEASONAL_KEYWORDS[primaryEvent].orEmpty()
        if (keywords.any { kw -> normText.contains(kw) }) {
            // Boost tracks tied to the active holiday event, stronger on short/ambiguous prefixes
            val queryAskedHoliday = keywords.any { kw -> normQuery.contains(kw) }
            boost += when {
                queryAskedHoliday -> 26.0
                normQuery.length <= 5 -> 22.0
                else -> 10.0
            }
        }
        return boost
    }

    private fun normalizeTitleKey(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .replace(Regex("\\b(official|music|video|audio|mv|lyric|lyrics|hd|4k|remix|live|cover|ver|version|prod)\\b"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]"), "")
            .trim()
            .take(28)
    }
}
