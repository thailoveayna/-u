package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.model.AppLanguage
import com.example.model.ListeningHistoryEntry
import com.example.model.MoodCategory
import com.example.model.Track
import java.util.Calendar

enum class DaylistTimeSlot(
    val startHour: Int,
    val nextUpdateHour: Int,
    val primaryMood: MoodCategory,
    val gradientStart: Color,
    val gradientMid: Color,
    val gradientEnd: Color
) {
    DAWN(
        startHour = 4,
        nextUpdateHour = 8,
        primaryMood = MoodCategory.CHILL,
        gradientStart = Color(0xFF1F3B5C),
        gradientMid = Color(0xFF475C7A),
        gradientEnd = Color(0xFFD88C6A)
    ),
    MORNING(
        startHour = 8,
        nextUpdateHour = 12,
        primaryMood = MoodCategory.ENERGIZE,
        gradientStart = Color(0xFF0E4D45),
        gradientMid = Color(0xFF1E7E68),
        gradientEnd = Color(0xFFE8C88A)
    ),
    AFTERNOON(
        startHour = 12,
        nextUpdateHour = 17,
        primaryMood = MoodCategory.FOCUS,
        gradientStart = Color(0xFF12375A),
        gradientMid = Color(0xFF1B6488),
        gradientEnd = Color(0xFF45E6FF)
    ),
    SUNSET(
        startHour = 17,
        nextUpdateHour = 20,
        primaryMood = MoodCategory.INDIE,
        gradientStart = Color(0xFF3E1C47),
        gradientMid = Color(0xFF8C3659),
        gradientEnd = Color(0xFFFF8C6B)
    ),
    EVENING(
        startHour = 20,
        nextUpdateHour = 23,
        primaryMood = MoodCategory.CHILL,
        gradientStart = Color(0xFF12233E),
        gradientMid = Color(0xFF1D4F68),
        gradientEnd = Color(0xFF1ED760)
    ),
    LATE_NIGHT(
        startHour = 23,
        nextUpdateHour = 4,
        primaryMood = MoodCategory.LATE_NIGHT,
        gradientStart = Color(0xFF0A1026),
        gradientMid = Color(0xFF1C2754),
        gradientEnd = Color(0xFF6B4FE0)
    );

    companion object {
        fun forHour(hour24: Int): DaylistTimeSlot {
            val h = ((hour24 % 24) + 24) % 24
            return when (h) {
                in 4..7 -> DAWN
                in 8..11 -> MORNING
                in 12..16 -> AFTERNOON
                in 17..19 -> SUNSET
                in 20..22 -> EVENING
                else -> LATE_NIGHT
            }
        }
    }
}

data class DaylistUiState(
    val slot: DaylistTimeSlot = DaylistTimeSlot.forHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),
    val title: String = "",
    val subtitle: String = "",
    val nextUpdateLabel: String = "",
    val moodDescriptors: List<String> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val isSavedToLibrary: Boolean = false,
    val generatedKey: String = ""
)

/**
 * Curates Spotify-style hyper-personalized Daylists that shift automatically across 6 daily
 * time windows, blending the current weekday, time of day, listener history, and active region.
 */
object DaylistCurator {

    fun currentTimeSlot(calendar: Calendar = Calendar.getInstance()): DaylistTimeSlot =
        DaylistTimeSlot.forHour(calendar.get(Calendar.HOUR_OF_DAY))

    fun nextUpdateHourLabel(slot: DaylistTimeSlot): String =
        String.format("%02d:00", slot.nextUpdateHour)

    fun slotKey(
        slot: DaylistTimeSlot,
        regionCode: String,
        language: AppLanguage,
        calendar: Calendar = Calendar.getInstance()
    ): String {
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR)
        return "${dayOfYear}_${slot.name}_${regionCode}_${language.code}"
    }

    fun timeOfDayPromptLabel(slot: DaylistTimeSlot): String = when (slot) {
        DaylistTimeSlot.DAWN -> "early morning dawn"
        DaylistTimeSlot.MORNING -> "fresh morning"
        DaylistTimeSlot.AFTERNOON -> "afternoon focus"
        DaylistTimeSlot.SUNSET -> "golden hour sunset"
        DaylistTimeSlot.EVENING -> "relaxed evening"
        DaylistTimeSlot.LATE_NIGHT -> "late night chill"
    }

    fun buildMetadata(
        slot: DaylistTimeSlot,
        language: AppLanguage,
        region: MusicRegion,
        history: List<ListeningHistoryEntry>,
        calendar: Calendar = Calendar.getInstance()
    ): Triple<String, String, List<String>> {
        val weekdayIdx = calendar.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat
        val topArtist = history.maxByOrNull { it.playCount }?.track?.artist?.takeIf { it.isNotBlank() }

        val weekday = localizedWeekday(weekdayIdx, language)
        val (slotPhrase, descriptors) = localizedSlotStyle(slot, language, region.code == "VN")

        val title = when (language) {
            AppLanguage.VIETNAMESE -> "$slotPhrase $weekday"
            AppLanguage.ENGLISH -> "$slotPhrase $weekday"
            AppLanguage.CHINESE -> "$weekday$slotPhrase"
            AppLanguage.JAPANESE -> "${weekday}の$slotPhrase"
        }

        val subtitle = when (language) {
            AppLanguage.VIETNAMESE -> if (topArtist != null) {
                "Pha trộn ${descriptors.joinToString(" • ")} cùng gu $topArtist"
            } else {
                "Giai điệu ${descriptors.joinToString(" • ")} tự đổi theo khung giờ"
            }
            AppLanguage.ENGLISH -> if (topArtist != null) {
                "${descriptors.joinToString(" • ")} inspired by $topArtist"
            } else {
                "Your ${descriptors.joinToString(" • ")} mix that evolves all day"
            }
            AppLanguage.CHINESE -> if (topArtist != null) {
                "融合 ${descriptors.joinToString(" • ")} 与 $topArtist 风格"
            } else {
                "随时间段自动焕新的 ${descriptors.joinToString(" • ")} 专属歌单"
            }
            AppLanguage.JAPANESE -> if (topArtist != null) {
                "$topArtist テイストの ${descriptors.joinToString(" • ")} ミックス"
            } else {
                "時間帯に合わせて進化する ${descriptors.joinToString(" • ")} プレイリスト"
            }
        }

        return Triple(title, subtitle, descriptors)
    }

    fun buildSearchQuery(
        slot: DaylistTimeSlot,
        region: MusicRegion,
        history: List<ListeningHistoryEntry>
    ): String {
        val topArtist = history.firstOrNull()?.track?.artist?.takeIf {
            it.isNotBlank() && !it.equals("AuraMusic Studio", ignoreCase = true)
        }
        val isVn = region.code == "VN"
        val moodTerm = when (slot) {
            DaylistTimeSlot.DAWN -> if (isVn) "nhạc nhẹ buổi sáng acoustic chill việt" else "morning acoustic chill soft indie"
            DaylistTimeSlot.MORNING -> if (isVn) "vpop năng lượng buổi sáng vui tươi" else "upbeat morning feel good pop hits"
            DaylistTimeSlot.AFTERNOON -> if (isVn) "nhạc làm việc tập trung lofi indie việt" else "afternoon focus lofi indie electronic"
            DaylistTimeSlot.SUNSET -> if (isVn) "ballad hoàng hôn chill vpop lãng mạn" else "golden hour sunset rnb indie pop"
            DaylistTimeSlot.EVENING -> if (isVn) "nhạc tối thư giãn vpop rnb chill" else "evening unwind mellow pop rnb"
            DaylistTimeSlot.LATE_NIGHT -> if (isVn) "nhạc đêm khuya lofi chill buồn nhẹ việt" else "late night drive synthwave chill lofi"
        }
        return if (topArtist != null && slot in setOf(DaylistTimeSlot.SUNSET, DaylistTimeSlot.EVENING, DaylistTimeSlot.MORNING)) {
            "$topArtist $moodTerm"
        } else {
            moodTerm
        }
    }

    fun buildCuratedTrackPool(
        slot: DaylistTimeSlot,
        remoteMatches: List<Track>,
        history: List<ListeningHistoryEntry>,
        likedSongs: List<Track>,
        homePool: List<Track>,
        blockedFilter: (Track) -> Boolean
    ): List<Track> {
        val result = LinkedHashMap<String, Track>()
        fun addIfAllowed(track: Track) {
            if (result.size >= 14) return
            if (track.id.isBlank() || blockedFilter(track)) return
            result.putIfAbsent(track.id, track)
        }

        // 1. Fresh remote matches tailored to this exact time slot
        remoteMatches.take(8).forEach(::addIfAllowed)
        // 2. Familiar comfort tracks from liked songs & history matching the mood
        likedSongs.filter { it.moodTag == slot.primaryMood }.take(3).forEach(::addIfAllowed)
        history.map { it.track }.take(3).forEach(::addIfAllowed)
        // 3. Regional home catalog fallback so Daylist is always rich & instant
        homePool.filter { it.moodTag == slot.primaryMood }.take(4).forEach(::addIfAllowed)
        homePool.take(6).forEach(::addIfAllowed)

        return result.values.toList()
    }

    private fun localizedWeekday(dayOfWeek: Int, language: AppLanguage): String = when (language) {
        AppLanguage.VIETNAMESE -> when (dayOfWeek) {
            Calendar.SUNDAY -> "Chủ Nhật"
            Calendar.MONDAY -> "Thứ Hai"
            Calendar.TUESDAY -> "Thứ Ba"
            Calendar.WEDNESDAY -> "Thứ Tư"
            Calendar.THURSDAY -> "Thứ Năm"
            Calendar.FRIDAY -> "Thứ Sáu"
            else -> "Thứ Bảy"
        }
        AppLanguage.ENGLISH -> when (dayOfWeek) {
            Calendar.SUNDAY -> "Sunday"
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            else -> "Saturday"
        }
        AppLanguage.CHINESE -> when (dayOfWeek) {
            Calendar.SUNDAY -> "周日"
            Calendar.MONDAY -> "周一"
            Calendar.TUESDAY -> "周二"
            Calendar.WEDNESDAY -> "周三"
            Calendar.THURSDAY -> "周四"
            Calendar.FRIDAY -> "周五"
            else -> "周六"
        }
        AppLanguage.JAPANESE -> when (dayOfWeek) {
            Calendar.SUNDAY -> "日曜日"
            Calendar.MONDAY -> "月曜日"
            Calendar.TUESDAY -> "火曜日"
            Calendar.WEDNESDAY -> "水曜日"
            Calendar.THURSDAY -> "木曜日"
            Calendar.FRIDAY -> "金曜日"
            else -> "土曜日"
        }
    }

    private fun localizedSlotStyle(
        slot: DaylistTimeSlot,
        language: AppLanguage,
        isVietnam: Boolean
    ): Pair<String, List<String>> = when (language) {
        AppLanguage.VIETNAMESE -> when (slot) {
            DaylistTimeSlot.DAWN -> "Bình Minh Êm Dịu" to listOf("Acoustic", "Sáng sớm", if (isVietnam) "V-Indie" else "Soft Pop")
            DaylistTimeSlot.MORNING -> "Năng Lượng Sáng" to listOf(if (isVietnam) "V-Pop Tươi" else "Feel-Good Pop", "Coffee Vibe", "Tích cực")
            DaylistTimeSlot.AFTERNOON -> "Tập Trung Chiều" to listOf("Lo-Fi", "Indie Chill", "Deep Focus")
            DaylistTimeSlot.SUNSET -> "Hoàng Hôn Lãng Mạn" to listOf("Ballad", "Golden Hour", "R&B Mượt")
            DaylistTimeSlot.EVENING -> "Tối Thư Giãn" to listOf("Chill Pop", "Soulful", if (isVietnam) "V-Pop Đêm" else "Mellow")
            DaylistTimeSlot.LATE_NIGHT -> "Đêm Khuya Sâu Lắng" to listOf("Midnight Lo-Fi", "Night Drive", "Dreamy")
        }
        AppLanguage.ENGLISH -> when (slot) {
            DaylistTimeSlot.DAWN -> "Soft Dawn" to listOf("Acoustic", "Warm Coffee", "Easy Indie")
            DaylistTimeSlot.MORNING -> "Sunlit Morning" to listOf("Upbeat Pop", "Feel-Good", "Fresh Energy")
            DaylistTimeSlot.AFTERNOON -> "Afternoon Flow" to listOf("Lo-Fi Beats", "Focus", "Alt Indie")
            DaylistTimeSlot.SUNSET -> "Golden Hour" to listOf("Dreamy R&B", "Sunset Pop", "Warm Vocals")
            DaylistTimeSlot.EVENING -> "Evening Unwind" to listOf("Mellow Groove", "Chill Pop", "Velvet")
            DaylistTimeSlot.LATE_NIGHT -> "Late Night Drive" to listOf("Midnight Lo-Fi", "After Hours", "Synth Chill")
        }
        AppLanguage.CHINESE -> when (slot) {
            DaylistTimeSlot.DAWN -> "清晨微光" to listOf("原声吉他", "轻柔民谣", "早安治愈")
            DaylistTimeSlot.MORNING -> "元气早间" to listOf("活力流行", "咖啡时光", "轻快节奏")
            DaylistTimeSlot.AFTERNOON -> "午后专注" to listOf("Lo-Fi", "独立轻音", "沉浸工作")
            DaylistTimeSlot.SUNSET -> "日落浪漫" to listOf("黄金时刻", "抒情 R&B", "氛围流行")
            DaylistTimeSlot.EVENING -> "夜晚放松" to listOf("微醺律动", "温柔人声", "Chill")
            DaylistTimeSlot.LATE_NIGHT -> "深夜漫游" to listOf("午夜 Lo-Fi", "夜车电音", "静谧治愈")
        }
        AppLanguage.JAPANESE -> when (slot) {
            DaylistTimeSlot.DAWN -> "夜明けアコースティック" to listOf("アコースティック", "早朝チル", "穏やか")
            DaylistTimeSlot.MORNING -> "モーニングエナジー" to listOf("爽やかポップ", "モーニングコーヒー", "軽快")
            DaylistTimeSlot.AFTERNOON -> "アフタヌーン集中" to listOf("Lo-Fi", "インディー", "ディープフォーカス")
            DaylistTimeSlot.SUNSET -> "サンセット・メロウ" to listOf("ゴールデンアワー", "R&B", "エモーショナル")
            DaylistTimeSlot.EVENING -> "イブニング・チル" to listOf("リラックス", "メロウポップ", "ナイトグルーヴ")
            DaylistTimeSlot.LATE_NIGHT -> "ミッドナイトドライブ" to listOf("深夜Lo-Fi", "ドリーミー", "アフターアワーズ")
        }
    }
}
