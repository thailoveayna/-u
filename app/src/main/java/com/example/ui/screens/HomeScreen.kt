package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MusicRegion
import com.example.data.SeasonalEventInfo
import com.example.model.DownloadStatus
import com.example.model.ListeningHistoryEntry
import com.example.model.LocalAppLanguage
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.formatDuration
import com.example.model.isKaraokeBeat
import com.example.model.localizedLabel
import com.example.ui.components.GlassShimmerRow
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassTrackRow
import com.example.ui.components.KaraokeBeatBadge
import com.example.ui.components.KtvNeonMagenta
import com.example.ui.components.KtvStageCyan
import com.example.ui.components.SeasonalHotTrendSection
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.appleSlidePopIn
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.viewmodel.HomeFeedState

/**
 * Compact right-aligned Floating Liquid Glass Action Pill (EQ | + Local Audio | Settings)
 * floating above the Home backdrop while the slim Region & Mood filter strip sits cleanly
 * directly above Quick Picks.
 */
@Composable
fun FloatingHomeTopBar(
    isEqualizerEnabled: Boolean,
    ktvQueueCount: Int = 0,
    onOpenStage: () -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.55f to Color.Black.copy(alpha = 0.14f),
                        1.0f to Color.Transparent
                    )
                )
            }
            .testTag("home_top_header_scrim")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 6.dp, bottom = 12.dp, start = 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left AuraKaraoke Brand + Live KTV Room Queue Counter Pill
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .liquidBackdropGlass(
                        shape = pillShape,
                        cornerRadius = 24.dp,
                        blurRadius = 4.5.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 30.dp,
                        surfaceTint = Color(0x280A0D15),
                        fallbackColor = Color(0xDF12141E),
                        borderHighlightAlpha = 0.56f,
                        accentBorderTint = if (ktvQueueCount > 0) KtvStageCyan else KtvNeonMagenta,
                        overscanMargin = 18.dp
                    )
                    .clip(pillShape)
                    .tactilePressScale(pressedScale = 0.95f, enableHaptic = true, onClick = onOpenStage)
                    .padding(horizontal = 12.dp)
                    .testTag("home_karaoke_brand_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(KtvStageCyan, KtvNeonMagenta))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                if (ktvQueueCount > 0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KtvStageCyan.copy(alpha = 0.22f))
                            .border(0.75.dp, KtvStageCyan.copy(alpha = 0.60f), RoundedCornerShape(50))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = null,
                            tint = KtvStageCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "$ktvQueueCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = KtvStageCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Right Action Liquid Glass Pill (EQ | + Local Audio | Settings Gear)
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .liquidBackdropGlass(
                        shape = pillShape,
                        cornerRadius = 24.dp,
                        blurRadius = 4.5.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 30.dp,
                        surfaceTint = Color(0x280A0D15),
                        fallbackColor = Color(0xDF12141E),
                        borderHighlightAlpha = 0.56f,
                        overscanMargin = 18.dp
                    )
                    .clip(pillShape)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenEqualizer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_equalizer_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = stringResource(R.string.equalizer_title),
                            tint = if (isEqualizerEnabled) AuraCyan else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        if (isEqualizerEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AuraCyan)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onImportLocalAudio,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_local_audio_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.import_local_audio),
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.server_settings),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Sleek, flat Region & Mood filter strip positioned directly above Quick Picks.
 * Visual pill height is 30.dp inside a 48.dp accessible interactive touch zone.
 */
@Composable
private fun CompactQuickPicksFilterBar(
    selectedMood: MoodCategory,
    activeRegion: MusicRegion,
    onSelectMood: (MoodCategory) -> Unit,
    onOpenRegionPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLanguage = LocalAppLanguage.current
    val pillShape = RoundedCornerShape(50)

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_picks_compact_filter_bar"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "region_compact_pill") {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(30.dp)
                    .clip(pillShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.85.dp, AuraCyan.copy(alpha = 0.48f), pillShape)
                    .tactilePressScale(
                        pressedScale = 0.93f,
                        enableHaptic = true,
                        onClick = onOpenRegionPicker
                    )
                    .padding(horizontal = 10.dp)
                    .testTag("home_region_chip"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = stringResource(R.string.region_section_title),
                        tint = AuraCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "${activeRegion.flag} ${activeRegion.code}",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        items(MoodCategory.entries, key = { it.name }) { mood ->
            val selected = selectedMood == mood
            val textColor by animateColorAsState(
                targetValue = if (selected) Color(0xFF06131C) else Color.White.copy(alpha = 0.88f),
                animationSpec = tween(180),
                label = "compact_mood_text"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(30.dp)
                    .clip(pillShape)
                    .background(
                        if (selected) Color(0xFF8CD3F2)
                        else Color.White.copy(alpha = 0.07f)
                    )
                    .border(
                        width = if (selected) 0.9.dp else 0.75.dp,
                        color = if (selected) Color.White.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.16f),
                        shape = pillShape
                    )
                    .tactilePressScale(
                        pressedScale = 0.93f,
                        enableHaptic = true,
                        onClick = { onSelectMood(mood) }
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("mood_chip_${mood.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mood.localizedLabel(activeLanguage),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = textColor,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun HomeScreen(
    homeState: HomeFeedState,
    activeRegion: MusicRegion,
    listeningHistory: List<ListeningHistoryEntry>,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    downloadStates: Map<String, DownloadStatus>,
    isChristmasDecorEnabled: Boolean,
    accentColor: Color,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onSelectMood: (MoodCategory) -> Unit,
    onOpenRegionPicker: () -> Unit,
    onRefresh: () -> Unit,
    onClearListeningHistory: () -> Unit,
    onSelectSeasonalEvent: (SeasonalEventInfo) -> Unit,
    onToggleChristmasDecor: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPrioritizeKtvSong: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Seasonal Hot Trend (Christmas Countdown, Upcoming Tết, Top Streams)
        if (homeState.seasonalEvents.isNotEmpty()) {
            item(key = "seasonal_hot_trend_section") {
                SeasonalHotTrendSection(
                    events = homeState.seasonalEvents,
                    selectedEvent = homeState.selectedSeasonalEvent,
                    tracks = homeState.hotTrendTracks,
                    isLoading = homeState.isLoadingHotTrend,
                    isChristmasDecorEnabled = isChristmasDecorEnabled,
                    currentTrackId = currentTrackId,
                    accentColor = accentColor,
                    onSelectEvent = onSelectSeasonalEvent,
                    onToggleChristmasDecor = onToggleChristmasDecor,
                    onPlayTrack = onPlayTrack
                )
            }
        }

        // Quick Picks 2-Column Crisp Dark Grid with compact slim Region & Mood filter bar right above it
        item(key = "quick_picks_section") {
            val quickPickQueue = (homeState.quickPicks + homeState.trendingTracks).distinctBy { it.id }
            Column {
                CompactQuickPicksFilterBar(
                    selectedMood = homeState.selectedMood,
                    activeRegion = activeRegion,
                    onSelectMood = onSelectMood,
                    onOpenRegionPicker = onOpenRegionPicker
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.quick_picks),
                                style = MaterialTheme.typography.headlineSmall,
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        if (homeState.isQuickPicksPersonalized) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.testTag("quick_picks_personalized_subtitle")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AuraCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.quick_picks_from_history),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuraCyan.copy(alpha = 0.92f),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh recommendations",
                            tint = InkSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (homeState.isLoading && homeState.quickPicks.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassShimmerRow()
                        GlassShimmerRow()
                    }
                } else {
                    val rows = homeState.quickPicks.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEachIndexed { colIdx, track ->
                                    QuickPickDarkTile(
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        accentColor = accentColor,
                                        onClick = { onPlayTrack(track, quickPickQueue) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .appleSlidePopIn(
                                                index = rowIdx * 2 + colIdx,
                                                key = "qp_${homeState.selectedMood.name}_${track.id}"
                                            )
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        // Recently Played / Listening History Horizontal Rail
        if (listeningHistory.isNotEmpty()) {
            item(key = "listening_history_section") {
                val historyTracks = listeningHistory.map { it.track }
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.listening_history_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearListeningHistory,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("clear_listening_history_button")
                        ) {
                            Text(
                                text = stringResource(R.string.listening_history_clear),
                                style = MaterialTheme.typography.labelLarge,
                                color = InkSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("listening_history_row")
                    ) {
                        itemsIndexed(
                            items = listeningHistory.take(15),
                            key = { _, entry -> "hist_${entry.track.id}" }
                        ) { idx, entry ->
                            ListeningHistoryCard(
                                entry = entry,
                                isActive = entry.track.id == currentTrackId,
                                accentColor = accentColor,
                                onClick = { onPlayTrack(entry.track, historyTracks) },
                                modifier = Modifier
                                    .animateItem()
                                    .appleSlidePopIn(
                                        index = idx,
                                        key = "hist_card_${entry.track.id}"
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Featured Horizontal SimpMusic-style Crisp Album Cards
        item {
            Column {
                Text(
                    text = if (activeRegion.code == "GLOBAL") {
                        stringResource(R.string.trending_now)
                    } else {
                        "Trending in ${activeRegion.name} ${activeRegion.flag}"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(homeState.trendingTracks.take(8), key = { _, it -> "card_${it.id}" }) { idx, track ->
                        TrendingEditorialCard(
                            track = track,
                            isActive = track.id == currentTrackId,
                            accentColor = accentColor,
                            onClick = { onPlayTrack(track, homeState.trendingTracks) },
                            modifier = Modifier
                                .animateItem()
                                .appleSlidePopIn(
                                    index = idx,
                                    key = "trend_${homeState.selectedMood.name}_${track.id}"
                                )
                        )
                    }
                }
            }
        }

        // Diverse Multi-Genre Feed Track List
        item(key = "diverse_mix_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (homeState.selectedMood == MoodCategory.ALL) {
                        stringResource(R.string.diverse_mix_title)
                    } else {
                        "${homeState.selectedMood.label} Mix"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("refresh_diverse_mix_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.diverse_mix_refresh_cd),
                        tint = AuraCyan
                    )
                }
            }
        }

        if (homeState.isLoading) {
            items(4) {
                GlassShimmerRow(modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else {
            itemsIndexed(homeState.trendingTracks, key = { _, it -> "row_${it.id}" }) { idx, track ->
                GlassTrackRow(
                    track = track,
                    isPlayingNow = track.id == currentTrackId,
                    isLiked = track.id in likedTrackIds,
                    accentColor = accentColor,
                    onClick = { onPlayTrack(track, homeState.trendingTracks) },
                    onLikeClick = { onToggleLike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    downloadStatus = downloadStates[track.id] ?: DownloadStatus.Idle,
                    onDownloadClick = { onDownloadTrack(track) },
                    onRemoveDownloadClick = { onRemoveOfflineTrack(track) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .appleSlidePopIn(
                            index = idx,
                            key = "feed_${homeState.selectedMood.name}_${track.id}"
                        )
                )
            }
        }
    }
}

@Composable
private fun QuickPickDarkTile(
    track: Track,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHistoryTag = track.vibeBadge == "Nghe gần đây" || track.vibeBadge == "Hợp gu nghe"
    val badgeTint = if (track.vibeBadge == "Nghe gần đây") Color(0xFFFFD166) else AuraCyan

    GlassSurface(
        modifier = modifier
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("quick_pick_${track.id}"),
        shape = RoundedCornerShape(16.dp),
        containerColor = if (isActive) accentColor.copy(alpha = 0.24f) else GlassFillLight,
        borderColor = if (isActive) accentColor.copy(alpha = 0.68f) else GlassBorderSubtle,
        contentPadding = PaddingValues(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            TrackArtwork(track = track, size = 48.dp, cornerRadius = 10.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isHistoryTag) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(badgeTint)
                        )
                        Text(
                            text = track.vibeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeTint,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        TrackSourceBadge(sourceType = track.sourceType, compact = true)
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningHistoryCard(
    entry: ListeningHistoryEntry,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = entry.track
    Column(
        modifier = modifier
            .width(132.dp)
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("history_card_${track.id}")
    ) {
        Box {
            TrackArtwork(track = track, size = 132.dp, cornerRadius = 14.dp)
            if (entry.playCount > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC0A0F1D))
                        .border(0.75.dp, AuraCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.listening_history_plays, entry.playCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraCyan,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accentColor else Color(0xCC0D1017))
                    .border(
                        1.dp,
                        if (isActive) GlassBorderBright else Color.White.copy(alpha = 0.28f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isActive) AuraCyan else Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = track.artist,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrendingEditorialCard(
    track: Track,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(160.dp)
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
    ) {
        Box {
            TrackArtwork(track = track, size = 160.dp, cornerRadius = 16.dp)
            KaraokeBeatBadge(
                isBeat = track.isKaraokeBeat,
                compact = true,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accentColor else Color(0xCC0D1017))
                    .border(1.dp, if (isActive) GlassBorderBright else Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(9.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isActive) AuraCyan else Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (track.durationSec > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatDuration(track.durationSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }
        }
    }
}
