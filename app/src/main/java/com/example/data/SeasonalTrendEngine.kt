package com.example.data

import com.example.model.MoodCategory
import com.example.model.Track
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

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
        val isVietnamOrSea = region.code in setOf("VN", "TH", "ID", "SG", "MY", "GLOBAL")

        val xmasEvent = buildChristmasEvent(year, month, day, isVietnamOrSea)
        val tetEvent = buildLunarNewYearEvent(year, month, day)
        val topStreamEvent = buildTopStreamsEvent(region)

        return when {
            // November 15 – December 28: Christmas Countdown + Early Tết Prep + Top Streams
            (month == 11 && day >= 15) || (month == 12 && day <= 28) -> {
                listOf(xmasEvent, tetEvent, topStreamEvent)
            }
            // Dec 29 – Feb 20: Lunar New Year peak + Top Streams + Valentine/Winter
            month == 12 || month == 1 || (month == 2 && day <= 20) -> {
                listOf(tetEvent, topStreamEvent, buildValentineEvent())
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
                "Nhạc Giáng Sinh Việt",
                "Last Christmas",
                "Nhạc Tết 2027",
                "Sơn Tùng M-TP",
                "HIEUTHUHAI",
                "V-Pop chill",
                "Ballad Việt buồn"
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

        val localPool = if (isVn) {
            listOf(
                DiscoveryBucket("V-Pop Hot", "nhạc trẻ V-Pop thịnh hành mới nhất official audio"),
                DiscoveryBucket("V-Pop Viral", "top nhạc Việt thịnh hành 2026 official MV"),
                DiscoveryBucket("V-Pop Hit", "nhạc Việt nghe nhiều nhất tuần này official audio")
            )
        } else if (isGlobal) {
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

        val indieBalladPool = if (isVn) {
            listOf(
                DiscoveryBucket("Indie Việt", "indie Việt Nam Vũ Ngọt Cá Hồi Hoang Wren Evans"),
                DiscoveryBucket("Ballad", "nhạc ballad Việt buồn nhẹ nhàng acoustic official audio"),
                DiscoveryBucket("R&B Việt", "R&B Việt Nam tlinh Grey D Hoàng Dũng official audio")
            )
        } else {
            listOf(
                DiscoveryBucket("Indie", "indie alternative dreamy pop hits official audio"),
                DiscoveryBucket("Acoustic", "acoustic indie folk chill hits official audio"),
                DiscoveryBucket("R&B Soul", "modern R&B soul velvet vocals official audio")
            )
        }

        val internationalPool = listOf(
            DiscoveryBucket("US-UK Hit", "US UK pop hits Weeknd Taylor Swift Bruno Mars official audio"),
            DiscoveryBucket("K-Pop", "K-Pop top chart hits NewJeans Aespa Jungkook official audio"),
            DiscoveryBucket("J-Pop / City", "J-Pop anime YOASOBI Fujii Kaze city pop official audio"),
            DiscoveryBucket("US-UK Viral", "top pop synth hits Billie Eilish Dua Lipa Sabrina Carpenter")
        )

        val urbanChillPool = if (isVn) {
            listOf(
                DiscoveryBucket("Rap Việt", "rap Việt chill Đen Vâu HIEUTHUHAI Low G MCK"),
                DiscoveryBucket("Lo-Fi Chill", "nhạc lofi chill Việt Nam đêm khuya remix"),
                DiscoveryBucket("EDM / Remix", "EDM future bass dance pop hits official audio")
            )
        } else {
            listOf(
                DiscoveryBucket("Hip-Hop", "hip hop melodic rap trending hits official audio"),
                DiscoveryBucket("Electronic", "electronic synthwave house dance hits official audio"),
                DiscoveryBucket("Lo-Fi", "lofi chillhop study beats ambient music")
            )
        }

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

    /**
     * Strict round-robin diversity ranker:
     * - Interleaves tracks across distinct genre buckets so every viewport has multi-genre variety.
     * - Caps tracks per normalized artist ([maxPerArtist]) and forbids back-to-back same artist.
     * - Deduplicates near-identical song titles (e.g., Official MV vs Lyrics vs Remix).
     */
    fun mixDiverseTracks(
        buckets: List<Pair<String, List<Track>>>,
        maxPerArtist: Int = 1,
        maxTotal: Int = 28
    ): List<Track> {
        if (buckets.isEmpty()) return emptyList()
        val queues = buckets.map { (label, tracks) ->
            label to ArrayDeque(tracks)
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
     * Ranks Hot Trend tracks by real parsed stream count while preserving artist variety and
     * dropping duplicate uploads of the same hit song.
     */
    fun rankHotTrendTracks(
        rawTracks: List<Track>,
        eventBadge: String,
        maxTotal: Int = 18
    ): List<Track> {
        val deduped = ArrayList<Track>()
        val seenIds = HashSet<String>()
        val seenTitleKeys = HashSet<String>()
        val artistCounts = HashMap<String, Int>()

        // Preserve strong stream leaders while keeping original relevance order for ties
        val scored = rawTracks.mapIndexed { index, track ->
            val streamScore = when {
                track.streamCount >= 500_000_000L -> 120.0
                track.streamCount >= 100_000_000L -> 100.0
                track.streamCount >= 20_000_000L -> 84.0
                track.streamCount >= 5_000_000L -> 68.0
                track.streamCount >= 1_000_000L -> 52.0
                track.streamCount >= 100_000L -> 35.0
                else -> 18.0
            }
            val positionBonus = (30 - index.coerceAtMost(30)) * 1.15
            Pair(track, streamScore + positionBonus)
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

    private fun buildChristmasEvent(
        year: Int,
        month: Int,
        day: Int,
        isVietnamOrSea: Boolean
    ): SeasonalEventInfo {
        val daysToXmas = daysUntil(month, day, targetMonth = 12, targetDay = 25, year = year)
        val badge = when {
            daysToXmas == 0 -> "🎄 Hôm nay là Giáng Sinh!"
            daysToXmas in 1..45 -> "🎄 Còn $daysToXmas ngày đến Giáng Sinh"
            else -> "🎄 Tuyển tập Giáng Sinh Hot"
        }
        val queries = if (isVietnamOrSea) {
            listOf(
                "Christmas songs top hits All I Want For Christmas Last Christmas",
                "nhạc Giáng Sinh Noel hay nhất Việt Nam acoustic remix"
            )
        } else {
            listOf(
                "Christmas top streaming hits 2026 official audio",
                "winter holiday cozy pop hits Michael Buble Ariana Grande"
            )
        }
        return SeasonalEventInfo(
            type = SeasonalEventType.CHRISTMAS,
            tabLabel = "🎄 Giáng Sinh",
            headline = "Hot Trend Mùa Giáng Sinh",
            subtitle = "Những bản hit Noel đang bùng nổ lượt stream toàn cầu & Việt Nam",
            countdownBadge = badge,
            ytQueries = queries,
            scQuery = "christmas holiday lofi pop remix"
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
        val labelRegion = if (region.code == "GLOBAL") "Toàn Cầu" else region.name
        return SeasonalEventInfo(
            type = SeasonalEventType.TOP_STREAMS,
            tabLabel = "🔥 Top Stream",
            headline = "BXH Lượt Nghe $labelRegion",
            subtitle = "Các ca khúc dẫn đầu lượng phát trực tuyến tuần này",
            countdownBadge = "🔥 Cập nhật theo lượt stream",
            ytQueries = listOf(
                region.ytTrendingQuery,
                "most streamed songs 2026 global top hits official audio"
            ),
            scQuery = region.scTrendingQuery
        )
    }

    private fun buildValentineEvent(): SeasonalEventInfo = SeasonalEventInfo(
        type = SeasonalEventType.VALENTINE,
        tabLabel = "💖 Tình Yêu",
        headline = "Hot Trend Mùa Yêu",
        subtitle = "Những bản tình ca ngọt ngào đạt triệu lượt phát",
        countdownBadge = "💖 Playlist Tình Ca Đang Hot",
        ytQueries = listOf(
            "nhạc tình yêu ngọt ngào V-Pop ballad hits official audio",
            "romantic pop love songs top streams official audio"
        ),
        scQuery = "romantic love songs chill acoustic"
    )

    private fun buildSummerEvent(region: MusicRegion): SeasonalEventInfo = SeasonalEventInfo(
        type = SeasonalEventType.SUMMER_FEST,
        tabLabel = "☀️ Mùa Hè",
        headline = "Sôi Động Mùa Hè",
        subtitle = "Nhạc đi biển, EDM & Pop bùng nổ lượt nghe",
        countdownBadge = "☀️ Summer Stream Wave",
        ytQueries = listOf(
            "summer hits dance pop 2026 ${region.moodRegionTag} official audio",
            "nhạc mùa hè sôi động du lịch chill"
        ),
        scQuery = "summer tropical house pop remix"
    )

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

    private fun normalizeTitleKey(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .replace(Regex("\\b(official|music|video|audio|mv|lyric|lyrics|hd|4k|remix|live|cover|ver|version|prod)\\b"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]"), "")
            .trim()
            .take(28)
    }
}
