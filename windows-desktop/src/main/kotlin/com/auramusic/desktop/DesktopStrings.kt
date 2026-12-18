package com.auramusic.desktop

enum class DesktopLanguage(
    val code: String,
    val flag: String,
    val nativeName: String,
    val subtitle: String
) {
    VIETNAMESE("vi", "🇻🇳", "Tiếng Việt", "Vietnamese"),
    ENGLISH("en", "🇺🇸", "English", "English"),
    CHINESE("zh", "🇨🇳", "中文 (简体)", "Simplified Chinese"),
    JAPANESE("ja", "🇯🇵", "日本語", "Japanese");

    companion object {
        fun fromCode(code: String?): DesktopLanguage {
            val normalized = code?.trim()?.lowercase() ?: return VIETNAMESE
            return entries.firstOrNull { it.code == normalized } ?: VIETNAMESE
        }
    }
}

enum class DesktopMood(val querySeed: String) {
    ALL("top hits"),
    CHILL("lofi chill acoustic"),
    FOCUS("focus study instrumental"),
    WORKOUT("workout gym upbeat"),
    LATE_NIGHT("late night ballad"),
    ENERGIZE("dance pop energy"),
    INDIE("indie acoustic vibes");

    fun label(lang: DesktopLanguage): String = when (lang) {
        DesktopLanguage.VIETNAMESE -> when (this) {
            ALL -> "Tất cả"
            CHILL -> "Thư giãn"
            FOCUS -> "Tập trung"
            WORKOUT -> "Tập luyện"
            LATE_NIGHT -> "Đêm muộn"
            ENERGIZE -> "Năng lượng"
            INDIE -> "Indie"
        }
        DesktopLanguage.ENGLISH -> when (this) {
            ALL -> "All"
            CHILL -> "Chill"
            FOCUS -> "Focus"
            WORKOUT -> "Workout"
            LATE_NIGHT -> "Late Night"
            ENERGIZE -> "Energize"
            INDIE -> "Indie"
        }
        DesktopLanguage.CHINESE -> when (this) {
            ALL -> "全部"
            CHILL -> "放松"
            FOCUS -> "专注"
            WORKOUT -> "运动"
            LATE_NIGHT -> "深夜"
            ENERGIZE -> "活力"
            INDIE -> "独立音乐"
        }
        DesktopLanguage.JAPANESE -> when (this) {
            ALL -> "すべて"
            CHILL -> "チル"
            FOCUS -> "集中"
            WORKOUT -> "ワークアウト"
            LATE_NIGHT -> "深夜"
            ENERGIZE -> "エナジー"
            INDIE -> "インディーズ"
        }
    }
}

enum class DesktopRegion(val code: String, val flag: String, val displayName: String, val trendingQuery: String) {
    VN("VN", "🇻🇳", "Việt Nam", "V-Pop Top Hits Vietnam"),
    US("US", "🇺🇸", "United States", "Billboard Hot 100 Top Hits"),
    JP("JP", "🇯🇵", "日本 (Japan)", "J-Pop Top Hits Japan"),
    CN("CN", "🇨🇳", "中国 (China)", "C-Pop Mandopop Top Hits"),
    KR("KR", "🇰🇷", "대한민국 (Korea)", "K-Pop Top Hits Korea"),
    GLOBAL("GLOBAL", "🌍", "Global", "Global Top 50 Music");

    companion object {
        fun fromCode(code: String?): DesktopRegion =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: VN
    }
}

data class UiStrings(
    val navHome: String,
    val navSearch: String,
    val navLibrary: String,
    val navSettings: String,
    val quickPicks: String,
    val trendingNow: String,
    val refresh: String,
    val searchPlaceholder: String,
    val searchButton: String,
    val importLocalAudio: String,
    val likedSongs: String,
    val recentlyPlayed: String,
    val emptyLibrary: String,
    val lyricsTitle: String,
    val lyricsLoading: String,
    val lyricsEmpty: String,
    val nothingPlaying: String,
    val languageTitle: String,
    val languageSubtitle: String,
    val languageOnboardingTitle: String,
    val languageOnboardingSubtitle: String,
    val languageContinue: String,
    val regionTitle: String,
    val backupTitle: String,
    val backupSubtitle: String,
    val exportBackup: String,
    val importBackup: String,
    val backupExportedMsg: String,
    val backupImportedMsg: String,
    val localBadge: String,
    val onlineBadge: String
)

object DesktopStrings {
    fun of(lang: DesktopLanguage): UiStrings = when (lang) {
        DesktopLanguage.VIETNAMESE -> UiStrings(
            navHome = "Trang chủ",
            navSearch = "Tìm kiếm",
            navLibrary = "Thư viện",
            navSettings = "Cài đặt",
            quickPicks = "Chọn nhanh",
            trendingNow = "Thịnh hành",
            refresh = "Làm mới",
            searchPlaceholder = "Tìm bài hát, nghệ sĩ, album...",
            searchButton = "Tìm",
            importLocalAudio = "Nhập nhạc từ máy tính",
            likedSongs = "Bài hát yêu thích",
            recentlyPlayed = "Nghe gần đây",
            emptyLibrary = "Chưa có bài hát nào. Hãy tìm kiếm hoặc nhập nhạc từ máy tính.",
            lyricsTitle = "Lời bài hát trực tiếp",
            lyricsLoading = "Đang tải lời bài hát đồng bộ...",
            lyricsEmpty = "Chọn một bài hát để xem lời sáng dần theo giọng hát.",
            nothingPlaying = "Chọn bài hát để bắt đầu phát",
            languageTitle = "Ngôn ngữ hiển thị",
            languageSubtitle = "Đổi ngôn ngữ tức thì cho toàn bộ ứng dụng Windows.",
            languageOnboardingTitle = "Chọn ngôn ngữ của bạn",
            languageOnboardingSubtitle = "Bạn có thể đổi lại bất cứ lúc nào trong phần Cài đặt.",
            languageContinue = "Tiếp tục",
            regionTitle = "Khu vực âm nhạc",
            backupTitle = "Sao lưu & Khôi phục (Tương thích Android)",
            backupSubtitle = "Xuất hoặc nhập file JSON để đồng bộ thư viện giữa AuraMusic Android và Windows.",
            exportBackup = "Xuất file sao lưu",
            importBackup = "Nhập file sao lưu",
            backupExportedMsg = "Đã xuất sao lưu thành công!",
            backupImportedMsg = "Đã nhập thư viện thành công!",
            localBadge = "Máy tính",
            onlineBadge = "Trực tuyến"
        )
        DesktopLanguage.ENGLISH -> UiStrings(
            navHome = "Home",
            navSearch = "Search",
            navLibrary = "Library",
            navSettings = "Settings",
            quickPicks = "Quick Picks",
            trendingNow = "Trending Now",
            refresh = "Refresh",
            searchPlaceholder = "Search songs, artists, albums...",
            searchButton = "Search",
            importLocalAudio = "Import Local Audio",
            likedSongs = "Liked Songs",
            recentlyPlayed = "Recently Played",
            emptyLibrary = "No tracks yet. Search online or import local audio files.",
            lyricsTitle = "Live Synced Lyrics",
            lyricsLoading = "Loading synchronized lyrics...",
            lyricsEmpty = "Play a song to watch words glow along with the vocals.",
            nothingPlaying = "Pick a song to start listening",
            languageTitle = "App Language",
            languageSubtitle = "Switch the interface language instantly across AuraMusic.",
            languageOnboardingTitle = "Choose Your Language",
            languageOnboardingSubtitle = "You can change this anytime in Settings.",
            languageContinue = "Continue",
            regionTitle = "Music Region",
            backupTitle = "Backup & Restore (Android Compatible)",
            backupSubtitle = "Export or import JSON backups to sync your library between Android and Windows.",
            exportBackup = "Export Backup",
            importBackup = "Import Backup",
            backupExportedMsg = "Backup exported successfully!",
            backupImportedMsg = "Library imported successfully!",
            localBadge = "Local",
            onlineBadge = "Online"
        )
        DesktopLanguage.CHINESE -> UiStrings(
            navHome = "首页",
            navSearch = "搜索",
            navLibrary = "音乐库",
            navSettings = "设置",
            quickPicks = "快速精选",
            trendingNow = "当下热门",
            refresh = "刷新",
            searchPlaceholder = "搜索歌曲、歌手或专辑...",
            searchButton = "搜索",
            importLocalAudio = "导入本地音频",
            likedSongs = "我喜欢的歌曲",
            recentlyPlayed = "最近播放",
            emptyLibrary = "暂无歌曲，请搜索或导入本地音频文件。",
            lyricsTitle = "实时逐字歌词",
            lyricsLoading = "正在加载同步歌词...",
            lyricsEmpty = "播放歌曲即可体验逐字渐亮歌词。",
            nothingPlaying = "选择一首歌曲开始播放",
            languageTitle = "显示语言",
            languageSubtitle = "立即切换整个应用界面的语言。",
            languageOnboardingTitle = "选择您的语言",
            languageOnboardingSubtitle = "您可以随时在设置中更改语言。",
            languageContinue = "继续",
            regionTitle = "音乐地区",
            backupTitle = "备份与恢复（兼容 Android）",
            backupSubtitle = "导出或导入 JSON 备份，在 Android 与 Windows 间同步曲库。",
            exportBackup = "导出备份",
            importBackup = "导入备份",
            backupExportedMsg = "备份导出成功！",
            backupImportedMsg = "曲库导入成功！",
            localBadge = "本地",
            onlineBadge = "在线"
        )
        DesktopLanguage.JAPANESE -> UiStrings(
            navHome = "ホーム",
            navSearch = "検索",
            navLibrary = "ライブラリ",
            navSettings = "設定",
            quickPicks = "クイックピック",
            trendingNow = "トレンド",
            refresh = "更新",
            searchPlaceholder = "曲名・アーティスト・アルバムを検索...",
            searchButton = "検索",
            importLocalAudio = "ローカル音声を追加",
            likedSongs = "お気に入りの曲",
            recentlyPlayed = "最近再生した曲",
            emptyLibrary = "曲がまだありません。検索またはローカル音声を追加してください。",
            lyricsTitle = "ライブ同期歌詞",
            lyricsLoading = "同期歌詞を読み込み中...",
            lyricsEmpty = "曲を再生するとボーカルに合わせて歌詞が光ります。",
            nothingPlaying = "曲を選んで再生を開始",
            languageTitle = "表示言語",
            languageSubtitle = "アプリ全体の表示言語を即座に切り替えます。",
            languageOnboardingTitle = "言語を選択してください",
            languageOnboardingSubtitle = "設定画面からいつでも変更できます。",
            languageContinue = "続ける",
            regionTitle = "音楽の地域",
            backupTitle = "バックアップと復元（Android互換）",
            backupSubtitle = "JSONバックアップを使ってAndroidとWindows間でライブラリを移行できます。",
            exportBackup = "バックアップ出力",
            importBackup = "バックアップ読込",
            backupExportedMsg = "バックアップを書き出しました！",
            backupImportedMsg = "ライブラリを読み込みました！",
            localBadge = "ローカル",
            onlineBadge = "オンライン"
        )
    }
}
