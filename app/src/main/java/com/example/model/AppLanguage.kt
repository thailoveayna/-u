package com.example.model

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val flag: String,
    val nativeName: String,
    val secondaryLabel: String,
    val locale: Locale
) {
    VIETNAMESE(
        code = "vi",
        flag = "🇻🇳",
        nativeName = "Tiếng Việt",
        secondaryLabel = "Vietnamese",
        locale = Locale("vi", "VN")
    ),
    ENGLISH(
        code = "en",
        flag = "🇺🇸",
        nativeName = "English",
        secondaryLabel = "English",
        locale = Locale.US
    ),
    CHINESE(
        code = "zh",
        flag = "🇨🇳",
        nativeName = "中文 (简体)",
        secondaryLabel = "Chinese",
        locale = Locale.SIMPLIFIED_CHINESE
    ),
    JAPANESE(
        code = "ja",
        flag = "🇯🇵",
        nativeName = "日本語",
        secondaryLabel = "Japanese",
        locale = Locale.JAPANESE
    );

    companion object {
        fun fromCode(raw: String?): AppLanguage {
            val normalized = raw?.trim()?.lowercase()?.take(2).orEmpty()
            return entries.firstOrNull { it.code == normalized } ?: defaultFromSystem()
        }

        fun defaultFromSystem(): AppLanguage {
            val sysLang = Locale.getDefault().language.lowercase()
            return when (sysLang) {
                "vi" -> VIETNAMESE
                "zh" -> CHINESE
                "ja" -> JAPANESE
                else -> ENGLISH
            }
        }
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

fun MoodCategory.localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.VIETNAMESE -> when (this) {
        MoodCategory.ALL -> "Tất cả"
        MoodCategory.CHILL -> "Thư giãn"
        MoodCategory.FOCUS -> "Tập trung"
        MoodCategory.WORKOUT -> "Tập luyện"
        MoodCategory.LATE_NIGHT -> "Đêm muộn"
        MoodCategory.ENERGIZE -> "Năng lượng"
        MoodCategory.INDIE -> "Indie"
    }
    AppLanguage.ENGLISH -> label
    AppLanguage.CHINESE -> when (this) {
        MoodCategory.ALL -> "全部"
        MoodCategory.CHILL -> "放松"
        MoodCategory.FOCUS -> "专注"
        MoodCategory.WORKOUT -> "运动"
        MoodCategory.LATE_NIGHT -> "深夜"
        MoodCategory.ENERGIZE -> "活力"
        MoodCategory.INDIE -> "独立"
    }
    AppLanguage.JAPANESE -> when (this) {
        MoodCategory.ALL -> "すべて"
        MoodCategory.CHILL -> "チル"
        MoodCategory.FOCUS -> "集中"
        MoodCategory.WORKOUT -> "ワークアウト"
        MoodCategory.LATE_NIGHT -> "深夜"
        MoodCategory.ENERGIZE -> "エナジー"
        MoodCategory.INDIE -> "インディー"
    }
}
