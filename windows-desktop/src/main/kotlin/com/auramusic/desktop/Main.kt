package com.auramusic.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DarkColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.Surface as SkiaSurface
import java.io.File
import java.util.Collections
import java.util.LinkedHashMap
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val BgDeep = Color(0xFF070B12)
private val BgPanel = Color(0xFF0E1523)
private val GlassFill = Color(0x1CFFFFFF)
private val GlassBorder = Color(0x38FFFFFF)
private val AuraCyan = Color(0xFF66E0F7)
private val AuraBlue = Color(0xFF8CD3F2)
private val TextPrimary = Color(0xFFF6FAFF)
private val TextSecondary = Color(0xFFA9B7CE)

private enum class DesktopTab { HOME, SEARCH, LIBRARY, SETTINGS }

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "AuraMusic for Windows",
        state = rememberWindowState(size = DpSize(1240.dp, 800.dp))
    ) {
        MaterialTheme(
            colorScheme = DarkColorScheme(
                primary = AuraCyan,
                secondary = AuraBlue,
                background = BgDeep,
                surface = BgPanel,
                onPrimary = Color(0xFF04141F),
                onBackground = TextPrimary,
                onSurface = TextPrimary
            )
        ) {
            AuraMusicDesktopApp()
        }
    }
}

@Composable
private fun AuraMusicDesktopApp() {
    val scope = rememberCoroutineScope()
    val services = remember { DesktopServices() }
    var persisted by remember { mutableStateOf(services.loadPersistedState()) }
    val strings = DesktopStrings.of(persisted.language)

    var activeTab by remember { mutableStateOf(DesktopTab.HOME) }
    var selectedMood by remember { mutableStateOf(DesktopMood.ALL) }
    var showRegionMenu by remember { mutableStateOf(false) }
    var showLyricsPane by remember { mutableStateOf(true) }

    var quickPicks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var trendingTracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var isLoadingHome by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var queue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(-1) }
    val currentTrack = queue.getOrNull(currentIndex)

    var lyrics by remember { mutableStateOf<List<DesktopLyricLine>>(emptyList()) }
    var isLoadingLyrics by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val likedIds = remember(persisted.likedTracks) { persisted.likedTracks.map { it.id }.toSet() }
    val imageCache = remember {
        Collections.synchronizedMap(
            object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
                    return size > 180
                }
            }
        )
    }

    var homeJob by remember { mutableStateOf<Job?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var lyricsJob by remember { mutableStateOf<Job?>(null) }
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    var persistJob by remember { mutableStateOf<Job?>(null) }

    lateinit var playAtIndex: (Int) -> Unit
    val audioEngine = remember {
        DesktopAudioEngine(
            scope = scope,
            onTrackEnded = {
                if (currentIndex + 1 < queue.size) {
                    playAtIndex(currentIndex + 1)
                }
            }
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            homeJob?.cancel()
            searchJob?.cancel()
            playJob?.cancel()
            lyricsJob?.cancel()
            prefetchJob?.cancel()
            persistJob?.cancel()
            audioEngine.release()
        }
    }

    fun persist(next: DesktopPersistedState) {
        persisted = next
        persistJob?.cancel()
        persistJob = scope.launch(Dispatchers.IO) {
            delay(250L)
            services.savePersistedState(next)
        }
    }

    fun loadHomeFeed(region: DesktopRegion = persisted.region, mood: DesktopMood = selectedMood) {
        homeJob?.cancel()
        homeJob = scope.launch {
            isLoadingHome = true
            val quickQuery = if (mood == DesktopMood.ALL) region.trendingQuery else "${region.displayName} ${mood.querySeed}"
            val quickDeferred = async(Dispatchers.IO) { services.searchTracks(quickQuery, limit = 10) }
            val trendingDeferred = async(Dispatchers.IO) { services.searchTracks("${region.trendingQuery} 2026", limit = 12) }
            val fetchedQuick = quickDeferred.await()
            val fetchedTrending = trendingDeferred.await()
            quickPicks = fetchedQuick
            trendingTracks = fetchedTrending.ifEmpty { fetchedQuick }
            isLoadingHome = false
        }
    }

    playAtIndex = { idx ->
        val track = queue.getOrNull(idx)
        if (track != null) {
            playJob?.cancel()
            lyricsJob?.cancel()
            prefetchJob?.cancel()
            currentIndex = idx
            val updatedRecent = (listOf(track) + persisted.recentTracks.filterNot { it.id == track.id }).take(40)
            persist(persisted.copy(recentTracks = updatedRecent))
            playJob = scope.launch {
                val streamUrl = withContext(Dispatchers.IO) { services.resolveAudioStreamUrl(track) }
                if (currentIndex != idx) return@launch
                if (streamUrl != null) {
                    audioEngine.playMedia(streamUrl, track.durationMs)
                } else {
                    statusBanner = "Could not resolve audio stream for ${track.title}"
                }
            }
            lyricsJob = scope.launch {
                isLoadingLyrics = true
                val fetchedLyrics = withContext(Dispatchers.IO) { services.fetchSyncedLyrics(track) }
                if (currentIndex != idx) return@launch
                lyrics = fetchedLyrics
                isLoadingLyrics = false
            }
            val nextTrack = queue.getOrNull(idx + 1)
            if (nextTrack != null && !nextTrack.isLocal) {
                prefetchJob = scope.launch(Dispatchers.IO) {
                    delay(1_500L)
                    if (currentIndex == idx) {
                        services.resolveAudioStreamUrl(nextTrack)
                    }
                }
            }
        }
    }

    fun playTrack(track: DesktopTrack, sourceList: List<DesktopTrack>) {
        val nextQueue = if (sourceList.any { it.id == track.id }) sourceList else listOf(track) + sourceList
        queue = nextQueue
        val idx = nextQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playAtIndex(idx)
    }

    fun toggleLike(track: DesktopTrack) {
        val exists = persisted.likedTracks.any { it.id == track.id }
        val nextLiked = if (exists) {
            persisted.likedTracks.filterNot { it.id == track.id }
        } else {
            listOf(track) + persisted.likedTracks
        }
        persist(persisted.copy(likedTracks = nextLiked))
    }

    fun importLocalAudioFiles() {
        val chooser = JFileChooser().apply {
            isMultiSelectionEnabled = true
            fileFilter = FileNameExtensionFilter("Audio Files (*.mp3, *.m4a, *.wav)", "mp3", "m4a", "wav")
        }
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            val files = chooser.selectedFiles.ifEmpty { arrayOfNotNull(chooser.selectedFile) }
            val imported = files.map { file ->
                DesktopTrack(
                    id = "local_${file.absolutePath.hashCode()}",
                    title = file.nameWithoutExtension,
                    artist = strings.localBadge,
                    streamUrl = file.toURI().toString(),
                    isLocal = true
                )
            }
            if (imported.isNotEmpty()) {
                val merged = (imported + persisted.localTracks).distinctBy { it.id }
                persist(persisted.copy(localTracks = merged))
                playTrack(imported.first(), merged)
            }
        }
    }

    LaunchedEffect(persisted.region, selectedMood) {
        loadHomeFeed(persisted.region, selectedMood)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF13243B), BgDeep),
                    radius = 1200f
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Main workspace row: Left Navigation Rail + Center Content + Optional Live Lyrics Pane
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Left Liquid Glass Sidebar
                DesktopSidebar(
                    activeTab = activeTab,
                    strings = strings,
                    onSelectTab = { activeTab = it },
                    onImportLocal = ::importLocalAudioFiles
                )

                // Center Content Pane
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    statusBanner?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AuraCyan.copy(alpha = 0.16f))
                                .border(1.dp, AuraCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(msg, color = TextPrimary, fontSize = 13.sp)
                            Text(
                                text = "✕",
                                color = AuraCyan,
                                modifier = Modifier.clickable { statusBanner = null }.padding(4.dp)
                            )
                        }
                    }

                    when (activeTab) {
                        DesktopTab.HOME -> HomeDesktopPane(
                            strings = strings,
                            language = persisted.language,
                            region = persisted.region,
                            selectedMood = selectedMood,
                            showRegionMenu = showRegionMenu,
                            onToggleRegionMenu = { showRegionMenu = !showRegionMenu },
                            onSelectRegion = {
                                showRegionMenu = false
                                persist(persisted.copy(region = it))
                            },
                            onSelectMood = { selectedMood = it },
                            onRefresh = { loadHomeFeed() },
                            quickPicks = quickPicks,
                            trendingTracks = trendingTracks,
                            isLoading = isLoadingHome,
                            currentTrackId = currentTrack?.id,
                            likedIds = likedIds,
                            services = services,
                            imageCache = imageCache,
                            onPlayTrack = ::playTrack,
                            onToggleLike = ::toggleLike
                        )

                        DesktopTab.SEARCH -> SearchDesktopPane(
                            strings = strings,
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSearch = {
                                if (searchQuery.isNotBlank()) {
                                    searchJob?.cancel()
                                    searchJob = scope.launch {
                                        isSearching = true
                                        val results = withContext(Dispatchers.IO) {
                                            services.searchTracks(searchQuery, limit = 25)
                                        }
                                        searchResults = results
                                        isSearching = false
                                    }
                                }
                            },
                            isSearching = isSearching,
                            results = searchResults,
                            currentTrackId = currentTrack?.id,
                            likedIds = likedIds,
                            services = services,
                            imageCache = imageCache,
                            onPlayTrack = ::playTrack,
                            onToggleLike = ::toggleLike
                        )

                        DesktopTab.LIBRARY -> LibraryDesktopPane(
                            strings = strings,
                            likedTracks = persisted.likedTracks,
                            recentTracks = persisted.recentTracks,
                            localTracks = persisted.localTracks,
                            currentTrackId = currentTrack?.id,
                            likedIds = likedIds,
                            services = services,
                            imageCache = imageCache,
                            onPlayTrack = ::playTrack,
                            onToggleLike = ::toggleLike,
                            onImportLocal = ::importLocalAudioFiles
                        )

                        DesktopTab.SETTINGS -> SettingsDesktopPane(
                            strings = strings,
                            activeLanguage = persisted.language,
                            activeRegion = persisted.region,
                            onSelectLanguage = { lang ->
                                persist(persisted.copy(language = lang, hasSelectedLanguage = true))
                            },
                            onSelectRegion = { reg ->
                                persist(persisted.copy(region = reg))
                            },
                            onExportBackup = {
                                val chooser = JFileChooser().apply {
                                    selectedFile = File("auramusic_backup.json")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    val targetFile = chooser.selectedFile
                                    val snapshot = persisted
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                services.exportAndroidCompatibleBackup(targetFile, snapshot)
                                            }
                                            statusBanner = strings.backupExportedMsg
                                        } catch (e: Exception) {
                                            statusBanner = "Backup export failed: ${e.message ?: "unknown error"}"
                                        }
                                    }
                                }
                            },
                            onImportBackup = {
                                val chooser = JFileChooser().apply {
                                    fileFilter = FileNameExtensionFilter("AuraMusic JSON Backup (*.json)", "json")
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    val sourceFile = chooser.selectedFile
                                    val currentSnapshot = persisted
                                    scope.launch {
                                        try {
                                            val updated = withContext(Dispatchers.IO) {
                                                services.importAndroidCompatibleBackup(sourceFile, currentSnapshot)
                                            }
                                            persist(updated)
                                            statusBanner = strings.backupImportedMsg
                                        } catch (e: Exception) {
                                            statusBanner = "Backup import failed: ${e.message ?: "unknown error"}"
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                // Right Word-by-Word Glowing Lyrics Pane
                AnimatedVisibility(visible = showLyricsPane) {
                    LiveLyricsDesktopPane(
                        strings = strings,
                        track = currentTrack,
                        lyrics = lyrics,
                        isLoading = isLoadingLyrics,
                        playbackFlow = audioEngine.state,
                        onSeek = { audioEngine.seekTo(it) }
                    )
                }
            }

            // Surface playback errors without recomposing the entire root window on every tick
            DesktopPlaybackErrorBanner(playbackFlow = audioEngine.state)

            var playbackRate by remember { mutableStateOf(1.0f) }

            // Bottom Liquid Glass Media Player Bar
            BottomPlayerBar(
                strings = strings,
                track = currentTrack,
                playbackFlow = audioEngine.state,
                playbackRate = playbackRate,
                isLiked = currentTrack != null && currentTrack.id in likedIds,
                showLyricsPane = showLyricsPane,
                services = services,
                imageCache = imageCache,
                onTogglePlayPause = { audioEngine.togglePlayPause() },
                onPrev = { if (currentIndex > 0) playAtIndex(currentIndex - 1) },
                onNext = { if (currentIndex + 1 < queue.size) playAtIndex(currentIndex + 1) },
                onSeek = { audioEngine.seekTo(it) },
                onVolumeChange = { audioEngine.setVolume(it) },
                onCycleSpeed = {
                    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
                    val next = speeds[(speeds.indexOfFirst { it == playbackRate }.takeIf { it >= 0 } ?: 1).let { (it + 1) % speeds.size }]
                    playbackRate = next
                    audioEngine.setPlaybackRate(next)
                },
                onToggleLike = { currentTrack?.let(::toggleLike) },
                onToggleLyrics = { showLyricsPane = !showLyricsPane }
            )
        }

        // First-Launch 4-Language Selection Modal
        if (!persisted.hasSelectedLanguage) {
            FirstLaunchDesktopLanguageModal(
                selected = persisted.language,
                strings = strings,
                onSelectPreview = { lang -> persisted = persisted.copy(language = lang) },
                onConfirm = { persist(persisted.copy(hasSelectedLanguage = true)) }
            )
        }
    }
}

private fun arrayOfNotNull(file: File?): Array<File> = if (file != null) arrayOf(file) else emptyArray()

@Composable
private fun DesktopSidebar(
    activeTab: DesktopTab,
    strings: UiStrings,
    onSelectTab: (DesktopTab) -> Unit,
    onImportLocal: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(228.dp)
            .fillMaxHeight()
            .background(Color(0xFF0A101C))
            .border(1.dp, Color.White.copy(alpha = 0.08f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AuraCyan, Color(0xFF4F7CFF)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF05131E), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("AuraMusic", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Windows Edition", color = AuraCyan, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(6.dp))

        SidebarItem(Icons.Default.Home, strings.navHome, activeTab == DesktopTab.HOME) { onSelectTab(DesktopTab.HOME) }
        SidebarItem(Icons.Default.Search, strings.navSearch, activeTab == DesktopTab.SEARCH) { onSelectTab(DesktopTab.SEARCH) }
        SidebarItem(Icons.Default.LibraryMusic, strings.navLibrary, activeTab == DesktopTab.LIBRARY) { onSelectTab(DesktopTab.LIBRARY) }
        SidebarItem(Icons.Default.Settings, strings.navSettings, activeTab == DesktopTab.SETTINGS) { onSelectTab(DesktopTab.SETTINGS) }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(GlassFill)
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .clickable(onClick = onImportLocal)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.AudioFile, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
            Text(strings.importLocalAudio, color = TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SidebarItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) AuraCyan.copy(alpha = 0.20f) else Color.Transparent, tween(180))
    val borderColor = if (selected) AuraCyan.copy(alpha = 0.50f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) AuraCyan else TextSecondary, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun HomeDesktopPane(
    strings: UiStrings,
    language: DesktopLanguage,
    region: DesktopRegion,
    selectedMood: DesktopMood,
    showRegionMenu: Boolean,
    onToggleRegionMenu: () -> Unit,
    onSelectRegion: (DesktopRegion) -> Unit,
    onSelectMood: (DesktopMood) -> Unit,
    onRefresh: () -> Unit,
    quickPicks: List<DesktopTrack>,
    trendingTracks: List<DesktopTrack>,
    isLoading: Boolean,
    currentTrackId: String?,
    likedIds: Set<String>,
    services: DesktopServices,
    imageCache: MutableMap<String, ImageBitmap>,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Slim flat filter bar placed right above Quick Picks (matching Android layout)
        item(key = "slim_filter_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, AuraCyan.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable(onClick = onToggleRegionMenu)
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(13.dp))
                        Text("${region.flag} ${region.code}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    DesktopMood.entries.forEach { mood ->
                        val isSelected = mood == selectedMood
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) AuraBlue else Color.White.copy(alpha = 0.07f))
                                .border(1.dp, if (isSelected) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                                .clickable { onSelectMood(mood) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mood.label(language),
                                color = if (isSelected) Color(0xFF05131E) else TextPrimary.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                if (showRegionMenu) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgPanel)
                            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DesktopRegion.entries.forEach { item ->
                            val active = item == region
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) AuraCyan.copy(alpha = 0.24f) else Color.Transparent)
                                    .clickable { onSelectRegion(item) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("${item.flag} ${item.displayName}", color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.quickPicks, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh, tint = TextSecondary)
                    }
                }
            }
        }

        if (isLoading && quickPicks.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AuraCyan)
                }
            }
        } else {
            val paired = quickPicks.chunked(2)
            items(paired) { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { track ->
                        TrackDesktopCard(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isLiked = track.id in likedIds,
                            services = services,
                            imageCache = imageCache,
                            onClick = { onPlayTrack(track, quickPicks) },
                            onToggleLike = { onToggleLike(track) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        item {
            Text(strings.trendingNow, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        items(trendingTracks, key = { "trend_${it.id}" }) { track ->
            TrackDesktopCard(
                track = track,
                isActive = track.id == currentTrackId,
                isLiked = track.id in likedIds,
                services = services,
                imageCache = imageCache,
                onClick = { onPlayTrack(track, trendingTracks) },
                onToggleLike = { onToggleLike(track) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SearchDesktopPane(
    strings: UiStrings,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    isSearching: Boolean,
    results: List<DesktopTrack>,
    currentTrackId: String?,
    likedIds: Set<String>,
    services: DesktopServices,
    imageCache: MutableMap<String, ImageBitmap>,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(strings.searchPlaceholder, color = TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AuraCyan,
                    unfocusedBorderColor = GlassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onSearch,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF04141F))
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.searchButton, fontWeight = FontWeight.Bold)
            }
        }

        if (isSearching) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AuraCyan)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { "sr_${it.id}" }) { track ->
                    TrackDesktopCard(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isLiked = track.id in likedIds,
                        services = services,
                        imageCache = imageCache,
                        onClick = { onPlayTrack(track, results) },
                        onToggleLike = { onToggleLike(track) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryDesktopPane(
    strings: UiStrings,
    likedTracks: List<DesktopTrack>,
    recentTracks: List<DesktopTrack>,
    localTracks: List<DesktopTrack>,
    currentTrackId: String?,
    likedIds: Set<String>,
    services: DesktopServices,
    imageCache: MutableMap<String, ImageBitmap>,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleLike: (DesktopTrack) -> Unit,
    onImportLocal: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.navLibrary, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = onImportLocal,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF04141F))
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.importLocalAudio, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (likedTracks.isEmpty() && recentTracks.isEmpty() && localTracks.isEmpty()) {
            item {
                Text(strings.emptyLibrary, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
            }
        }

        if (likedTracks.isNotEmpty()) {
            item { Text(strings.likedSongs, color = AuraCyan, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            items(likedTracks, key = { "liked_${it.id}" }) { track ->
                TrackDesktopCard(track, track.id == currentTrackId, true, services, imageCache, { onPlayTrack(track, likedTracks) }, { onToggleLike(track) }, Modifier.fillMaxWidth())
            }
        }

        if (localTracks.isNotEmpty()) {
            item { Text(strings.localBadge, color = AuraCyan, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            items(localTracks, key = { "local_${it.id}" }) { track ->
                TrackDesktopCard(track, track.id == currentTrackId, track.id in likedIds, services, imageCache, { onPlayTrack(track, localTracks) }, { onToggleLike(track) }, Modifier.fillMaxWidth())
            }
        }

        if (recentTracks.isNotEmpty()) {
            item { Text(strings.recentlyPlayed, color = AuraCyan, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            items(recentTracks.take(15), key = { "rec_${it.id}" }) { track ->
                TrackDesktopCard(track, track.id == currentTrackId, track.id in likedIds, services, imageCache, { onPlayTrack(track, recentTracks) }, { onToggleLike(track) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SettingsDesktopPane(
    strings: UiStrings,
    activeLanguage: DesktopLanguage,
    activeRegion: DesktopRegion,
    onSelectLanguage: (DesktopLanguage) -> Unit,
    onSelectRegion: (DesktopRegion) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text(strings.navSettings, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        // Instant 4-Language Switcher Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassFill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = AuraCyan)
                    Text(strings.languageTitle, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text(strings.languageSubtitle, color = TextSecondary, fontSize = 13.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DesktopLanguage.entries.forEach { lang ->
                        val selected = lang == activeLanguage
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) AuraCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                                .border(1.dp, if (selected) AuraCyan else Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                .clickable { onSelectLanguage(lang) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(lang.flag, fontSize = 18.sp)
                            Text(lang.nativeName, color = TextPrimary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Region Selector Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassFill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(strings.regionTitle, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DesktopRegion.entries.forEach { reg ->
                        val selected = reg == activeRegion
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) AuraCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                                .border(1.dp, if (selected) AuraCyan else Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                .clickable { onSelectRegion(reg) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text("${reg.flag} ${reg.displayName}", color = TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Android-Compatible JSON Backup & Restore Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassFill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(strings.backupTitle, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(strings.backupSubtitle, color = TextSecondary, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onExportBackup,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF04141F))
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportBackup, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onImportBackup,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = TextPrimary)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importBackup, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPlaybackErrorBanner(
    playbackFlow: StateFlow<DesktopPlaybackState>
) {
    val playback by playbackFlow.collectAsState()
    playback.errorMessage?.let { errMsg ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xD945121C))
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Text(
                text = errMsg,
                color = Color(0xFFFFB4C0),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveLyricsDesktopPane(
    strings: UiStrings,
    track: DesktopTrack?,
    lyrics: List<DesktopLyricLine>,
    isLoading: Boolean,
    playbackFlow: StateFlow<DesktopPlaybackState>,
    onSeek: (Long) -> Unit
) {
    val playback by playbackFlow.collectAsState()
    val positionMs = playback.positionMs
    val listState = rememberLazyListState()
    val activeIdx = remember(lyrics, positionMs) {
        lyrics.indexOfLast { positionMs >= it.timeMs }.coerceAtLeast(0)
    }

    LaunchedEffect(activeIdx) {
        if (lyrics.isNotEmpty() && activeIdx in lyrics.indices) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .width(340.dp)
            .fillMaxHeight()
            .background(Color(0xFF090F1A))
            .border(1.dp, Color.White.copy(alpha = 0.08f))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Lyrics, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(20.dp))
            Text(strings.lyricsTitle, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        if (track == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.lyricsEmpty, color = TextSecondary, fontSize = 14.sp)
            }
        } else if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = AuraCyan, modifier = Modifier.size(26.dp))
                    Text(strings.lyricsLoading, color = TextSecondary, fontSize = 13.sp)
                }
            }
        } else if (lyrics.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.lyricsEmpty, color = TextSecondary, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(lyrics.indices.toList()) { idx ->
                    val line = lyrics[idx]
                    val isActive = idx == activeIdx
                    val annotated = buildAnnotatedString {
                        if (isActive && line.words.isNotEmpty()) {
                            line.words.forEach { w ->
                                val progress = ((positionMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                                val wordColor = when {
                                    progress >= 0.65f -> Color.White
                                    progress > 0f -> AuraCyan
                                    else -> Color.White.copy(alpha = 0.40f)
                                }
                                withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.Bold)) {
                                    append(w.text)
                                    if (w.trailingSpace) append(" ")
                                }
                            }
                        } else {
                            val dimColor = if (idx < activeIdx) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.34f)
                            withStyle(SpanStyle(color = dimColor, fontWeight = FontWeight.Medium)) {
                                append(line.text)
                            }
                        }
                    }
                    Text(
                        text = annotated,
                        fontSize = if (isActive) 19.sp else 15.sp,
                        lineHeight = if (isActive) 26.sp else 21.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSeek(line.timeMs) }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerBar(
    strings: UiStrings,
    track: DesktopTrack?,
    playbackFlow: StateFlow<DesktopPlaybackState>,
    playbackRate: Float,
    isLiked: Boolean,
    showLyricsPane: Boolean,
    services: DesktopServices,
    imageCache: MutableMap<String, ImageBitmap>,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleLyrics: () -> Unit
) {
    val playback by playbackFlow.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(90.dp)
            .background(Color(0xE60B1220))
            .border(1.dp, Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Track Info
        Row(
            modifier = Modifier.width(270.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RemoteThumbnail(track?.thumbnailUrl.orEmpty(), services, imageCache, Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: strings.nothingPlaying,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track?.artist ?: "AuraMusic",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (track != null) {
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isLiked) Color(0xFFFF5C8A) else TextSecondary
                    )
                }
            }
        }

        // Center Transport & Seekbar
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconButton(onClick = onPrev) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, tint = TextPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AuraCyan)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (playback.isBuffering) {
                        CircularProgressIndicator(color = Color(0xFF04141F), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF04141F)
                        )
                    }
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = TextPrimary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(formatMs(playback.positionMs), color = TextSecondary, fontSize = 11.sp)
                val duration = playback.durationMs.coerceAtLeast(1L)
                Slider(
                    value = (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { fraction -> onSeek((fraction * duration).toLong()) },
                    colors = SliderDefaults.colors(thumbColor = AuraCyan, activeTrackColor = AuraCyan, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.weight(1f).height(24.dp)
                )
                Text(formatMs(playback.durationMs), color = TextSecondary, fontSize = 11.sp)
            }
        }

        // Right Speed, Volume & Lyrics Toggle
        Row(
            modifier = Modifier.width(260.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (playbackRate != 1.0f) AuraCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (playbackRate != 1.0f) AuraCyan.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(50)
                    )
                    .clickable(onClick = onCycleSpeed)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (playbackRate == 1.0f) "1x" else "${playbackRate}x",
                    color = if (playbackRate != 1.0f) AuraCyan else TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = onToggleLyrics) {
                Icon(Icons.Default.Lyrics, contentDescription = null, tint = if (showLyricsPane) AuraCyan else TextSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            Slider(
                value = playback.volume,
                onValueChange = onVolumeChange,
                colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = AuraBlue, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TrackDesktopCard(
    track: DesktopTrack,
    isActive: Boolean,
    isLiked: Boolean,
    services: DesktopServices,
    imageCache: MutableMap<String, ImageBitmap>,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) AuraCyan.copy(alpha = 0.16f) else GlassFill)
            .border(1.dp, if (isActive) AuraCyan.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RemoteThumbnail(track.thumbnailUrl, services, imageCache, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isActive) AuraCyan else TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onToggleLike) {
            Icon(
                imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = null,
                tint = if (isLiked) Color(0xFFFF5C8A) else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun decodeDownsampledImageBitmap(bytes: ByteArray, maxDim: Int = 256): ImageBitmap {
    val src = SkiaImage.makeFromEncoded(bytes)
    if (src.width <= maxDim && src.height <= maxDim) {
        return src.toComposeImageBitmap()
    }
    val scale = minOf(maxDim.toFloat() / src.width.toFloat(), maxDim.toFloat() / src.height.toFloat())
    val targetW = (src.width * scale).toInt().coerceAtLeast(1)
    val targetH = (src.height * scale).toInt().coerceAtLeast(1)
    val surface = SkiaSurface.makeRasterN32Premul(targetW, targetH)
    return try {
        surface.canvas.drawImageRect(
            src,
            SkiaRect.makeWH(src.width.toFloat(), src.height.toFloat()),
            SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat())
        )
        surface.makeImageSnapshot().toComposeImageBitmap()
    } finally {
        surface.close()
        src.close()
    }
}

@Composable
private fun RemoteThumbnail(
    url: String,
    services: DesktopServices,
    cache: MutableMap<String, ImageBitmap>,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(url) { mutableStateOf(cache[url]) }

    LaunchedEffect(url) {
        if (bitmap == null && url.startsWith("http")) {
            val decoded = withContext(Dispatchers.IO) {
                val bytes = services.fetchImageBytes(url) ?: return@withContext null
                try {
                    decodeDownsampledImageBitmap(bytes, maxDim = 256)
                } catch (_: Exception) {
                    null
                }
            }
            if (decoded != null) {
                cache[url] = decoded
                bitmap = decoded
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Brush.linearGradient(listOf(Color(0xFF1A2D46), Color(0xFF0E1828)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = AuraCyan.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun FirstLaunchDesktopLanguageModal(
    selected: DesktopLanguage,
    strings: UiStrings,
    onSelectPreview: (DesktopLanguage) -> Unit,
    onConfirm: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xFF101929),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .width(460.dp)
                .border(1.dp, GlassBorder, RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AuraCyan.copy(alpha = 0.18f))
                        .border(1.dp, AuraCyan.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(28.dp))
                }
                Text(strings.languageOnboardingTitle, color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(strings.languageOnboardingSubtitle, color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))

                DesktopLanguage.entries.forEach { lang ->
                    val isSelected = lang == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) AuraCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (isSelected) AuraCyan else Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .clickable { onSelectPreview(lang) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(lang.flag, fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lang.nativeName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(lang.subtitle, color = TextSecondary, fontSize = 12.sp)
                        }
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = AuraCyan)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF04141F)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(strings.languageContinue, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}
