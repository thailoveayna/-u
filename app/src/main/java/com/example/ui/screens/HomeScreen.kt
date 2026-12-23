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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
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
import com.example.data.DaylistUiState
import com.example.data.MusicRegion
import com.example.data.SeasonalEventInfo
import com.example.model.AppExperienceMode
import com.example.model.CuratedSoundCloudPlaylist
import com.example.model.DownloadStatus
import com.example.model.AnalyticsSnapshot
import com.example.model.ListeningHistoryEntry
import com.example.model.LocalAppLanguage
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.formatDuration
import com.example.model.isKaraokeBeat
import com.example.model.localizedLabel
import com.example.ui.components.AppleListenNowMixesSection
import com.example.ui.components.AuraAccountInfo
import com.example.ui.components.AuraAiDjHomeCard
import com.example.ui.components.DaylistHomeHeroCard
import com.example.ui.components.buildApplePersonalMixes
import com.example.ui.components.FestiveSnowflakeClusterCanvas
import com.example.ui.components.GlassShimmerRow
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassTrackRow
import com.example.ui.components.HandDrawnChristmasTreeCanvas
import com.example.ui.components.HandDrawnSnowflakeEmblem
import com.example.ui.components.KaraokeBeatBadge
import com.example.ui.components.PopularSoundCloudPlaylistsSection
import com.example.ui.components.SeasonalHotTrendSection
import com.example.ui.components.TopLeftModeSwitcherPill
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.appleSlidePopIn
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraChampagneDeep
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraGlacier
import com.example.ui.theme.AuraPineDeep
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianSurface
import com.example.viewmodel.AiDjUiState
import com.example.viewmodel.HomeFeedState

/**
 * Floating Obsidian Aurora Top Action Bar:
 * - Left: Music <-> AuraKaraoke Dual-Mode Switcher Pill
 * - Right: Gilded Velvet Glass Pill (EQ | + Local Audio | Settings)
 */
@Composable
fun FloatingHomeTopBar(
    currentMode: AppExperienceMode,
    isEqualizerEnabled: Boolean,
    ktvQueueCount: Int = 0,
    onSwitchMode: (AppExperienceMode) -> Unit,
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
                        0.0f to ObsidianBase.copy(alpha = 0.62f),
                        0.55f to ObsidianBase.copy(alpha = 0.22f),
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
            TopLeftModeSwitcherPill(
                currentMode = currentMode,
                ktvQueueCount = ktvQueueCount,
                onSwitchMode = onSwitchMode
            )

            Row(
                modifier = Modifier
                    .height(48.dp)
                    .liquidBackdropGlass(
                        shape = pillShape,
                        cornerRadius = 24.dp,
                        blurRadius = 4.5.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 28.dp,
                        surfaceTint = Color(0x32120D1D),
                        fallbackColor = Color(0xE8161124),
                        borderHighlightAlpha = 0.54f,
                        accentBorderTint = AuraChampagne.copy(alpha = 0.52f),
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
                            tint = if (isEqualizerEnabled) AuraChampagne else InkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (isEqualizerEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AuraChampagne)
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
                        tint = InkPrimary,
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
                        tint = InkPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Bespoke Editorial Winter Stage Welcome Hero on Home:
 * - Features our GPU-drawn Canvas Christmas Tree + rotating Crystalline Snowflakes
 * - Personalized greeting for signed-in Google user / Karaoke mode / Guest mode
 * - Play Spotlight CTA + Festive Mode toggle
 */
@Composable
private fun EditorialWinterStageHero(
    account: AuraAccountInfo,
    isKaraokeMode: Boolean,
    isChristmasDecorEnabled: Boolean,
    spotlightTrack: Track?,
    onPlaySpotlight: () -> Unit,
    onToggleChristmasDecor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(28.dp)
    val greetingTitle = when {
        isKaraokeMode -> stringResource(R.string.home_greeting_karaoke)
        account.isSignedIn -> stringResource(R.string.home_greeting_signed_in, account.firstName)
        else -> stringResource(R.string.home_greeting_guest)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A1328),
                        if (isChristmasDecorEnabled) AuraPineDeep.copy(alpha = 0.85f) else Color(0xFF1E1730),
                        Color(0xFF100C18)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        AuraChampagne.copy(alpha = 0.56f),
                        AuraGlacier.copy(alpha = 0.25f),
                        AuraCoral.copy(alpha = 0.30f)
                    )
                ),
                shape = cardShape
            )
            .testTag("home_winter_editorial_hero")
    ) {
        // Crystalline snowflakes softly rotating across the hero stage
        if (isChristmasDecorEnabled) {
            FestiveSnowflakeClusterCanvas(
                modifier = Modifier.matchParentSize(),
                animate = true,
                intensity = 0.72f
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HandDrawnSnowflakeEmblem(
                        size = 16.dp,
                        tint = AuraChampagne,
                        animate = isChristmasDecorEnabled
                    )
                    Text(
                        text = stringResource(R.string.home_editorial_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraChampagne,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = greetingTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (spotlightTrack != null) {
                    Text(
                        text = "${spotlightTrack.title} • ${spotlightTrack.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(AuraChampagne, AuraChampagneDeep)
                                )
                            )
                            .tactilePressScale(pressedScale = 0.95f, enableHaptic = true, onClick = onPlaySpotlight)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("home_play_spotlight_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = ObsidianBase,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_quick_shuffle_play),
                                style = MaterialTheme.typography.labelMedium,
                                color = ObsidianBase,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isChristmasDecorEnabled) AuraGlacier.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.85.dp,
                                color = if (isChristmasDecorEnabled) AuraGlacier.copy(alpha = 0.55f) else GlassBorderSubtle,
                                shape = RoundedCornerShape(50)
                            )
                            .tactilePressScale(pressedScale = 0.94f, enableHaptic = true, onClick = onToggleChristmasDecor)
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                            .testTag("home_hero_festive_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AcUnit,
                                contentDescription = stringResource(R.string.christmas_toggle_cd),
                                tint = if (isChristmasDecorEnabled) AuraGlacier else InkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isChristmasDecorEnabled) R.string.home_festive_on else R.string.home_festive_off
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isChristmasDecorEnabled) AuraGlacier else InkSecondary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Bespoke Hand-Drawn Glowing Christmas Tree on the Home Selection Stage
            if (isChristmasDecorEnabled) {
                HandDrawnChristmasTreeCanvas(
                    modifier = Modifier
                        .size(width = 104.dp, height = 132.dp)
                        .testTag("home_christmas_tree_canvas"),
                    animate = true,
                    showAuraHalo = true
                )
            } else {
                HandDrawnSnowflakeEmblem(
                    size = 64.dp,
                    tint = AuraChampagne.copy(alpha = 0.50f),
                    animate = false,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }
    }
}

/**
 * Editorial Champagne-Gold Region & Mood Filter Strip.
 */
@Composable
private fun EditorialFilterRibbon(
    selectedMood: MoodCategory,
    activeRegion: MusicRegion,
    isKaraokeMode: Boolean,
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "region_compact_pill") {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(pillShape)
                    .background(AuraGlacier.copy(alpha = 0.14f))
                    .border(0.9.dp, AuraGlacier.copy(alpha = 0.50f), pillShape)
                    .tactilePressScale(
                        pressedScale = 0.93f,
                        enableHaptic = true,
                        onClick = onOpenRegionPicker
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("home_region_chip"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = stringResource(R.string.region_section_title),
                        tint = AuraGlacier,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${activeRegion.flag} ${activeRegion.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        items(MoodCategory.entries, key = { it.name }) { mood ->
            val selected = selectedMood == mood
            val textColor by animateColorAsState(
                targetValue = if (selected) ObsidianBase else InkPrimary.copy(alpha = 0.88f),
                animationSpec = tween(180),
                label = "editorial_mood_text"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(pillShape)
                    .background(
                        if (selected) AuraChampagne
                        else GlassFillLight
                    )
                    .border(
                        width = if (selected) 1.dp else 0.75.dp,
                        color = if (selected) Color(0xFFFFF4DA) else GlassBorderSubtle,
                        shape = pillShape
                    )
                    .tactilePressScale(
                        pressedScale = 0.93f,
                        enableHaptic = true,
                        onClick = { onSelectMood(mood) }
                    )
                    .padding(horizontal = 14.dp)
                    .testTag("mood_chip_${mood.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mood.localizedLabel(activeLanguage, isKaraokeMode = isKaraokeMode),
                    style = MaterialTheme.typography.labelMedium,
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
    account: AuraAccountInfo,
    activeRegion: MusicRegion,
    listeningHistory: List<ListeningHistoryEntry>,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    downloadStates: Map<String, DownloadStatus>,
    isChristmasDecorEnabled: Boolean,
    accentColor: Color,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    isKaraokeMode: Boolean = false,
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
    onOpenSoundCloudPlaylist: (CuratedSoundCloudPlaylist) -> Unit = {},
    onQuickPlaySoundCloudPlaylist: (CuratedSoundCloudPlaylist) -> Unit = {},
    aiDjState: AiDjUiState = AiDjUiState(),
    daylistState: DaylistUiState = DaylistUiState(),
    onOpenAiDj: () -> Unit = {},
    onStartOrSwitchAiDj: () -> Unit = {},
    onOpenDaylist: () -> Unit = {},
    onPlayDaylist: () -> Unit = {},
    onSaveDaylist: () -> Unit = {},
    likedSongs: List<Track> = emptyList(),
    analyticsSnapshot: AnalyticsSnapshot = AnalyticsSnapshot(),
    onOpenReplayStats: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val quickPickQueue = (homeState.quickPicks + homeState.trendingTracks).distinctBy { it.id }
    val spotlightTrack = homeState.quickPicks.firstOrNull() ?: homeState.trendingTracks.firstOrNull()
    val personalMixes = androidx.compose.runtime.remember(
        likedSongs,
        listeningHistory,
        homeState.quickPicks,
        homeState.trendingTracks,
        analyticsSnapshot.totalListenedMs
    ) {
        buildApplePersonalMixes(likedSongs, listeningHistory, quickPickQueue, analyticsSnapshot)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Bespoke Editorial Winter Stage Welcome Hero (Hand-Drawn Christmas Tree + Snowflakes)
        item(key = "winter_editorial_hero") {
            EditorialWinterStageHero(
                account = account,
                isKaraokeMode = isKaraokeMode,
                isChristmasDecorEnabled = isChristmasDecorEnabled,
                spotlightTrack = spotlightTrack,
                onPlaySpotlight = {
                    val target = spotlightTrack ?: return@EditorialWinterStageHero
                    onPlayTrack(target, quickPickQueue)
                },
                onToggleChristmasDecor = onToggleChristmasDecor
            )
        }

        // 1b. Spotify-Exclusive Aura AI DJ + Dynamic Daylist Showcase (Music Mode)
        if (!isKaraokeMode) {
            item(key = "spotify_exclusive_ai_dj") {
                AuraAiDjHomeCard(
                    aiDjState = aiDjState,
                    onOpenDj = onOpenAiDj,
                    onStartOrSwitchDj = onStartOrSwitchAiDj
                )
            }
            if (daylistState.title.isNotBlank() || daylistState.tracks.isNotEmpty()) {
                item(key = "spotify_exclusive_daylist") {
                    DaylistHomeHeroCard(
                        daylistState = daylistState,
                        onOpenDetail = onOpenDaylist,
                        onPlayDaylist = onPlayDaylist,
                        onSaveDaylist = onSaveDaylist
                    )
                }
            }
            if (personalMixes.isNotEmpty()) {
                item(key = "apple_listen_now_mixes") {
                    AppleListenNowMixesSection(
                        mixes = personalMixes,
                        onPlayMix = { mix -> mix.tracks.firstOrNull()?.let { onPlayTrack(it, mix.tracks) } },
                        onOpenReplayStats = onOpenReplayStats
                    )
                }
            }
        }

        // 2. Editorial Spotlight Bento (Asymmetrical Hero + Stacked Editorial Rows — Zero SimpMusic 2x3 Grid)
        item(key = "quick_picks_bento_section") {
            Column {
                EditorialFilterRibbon(
                    selectedMood = homeState.selectedMood,
                    activeRegion = activeRegion,
                    isKaraokeMode = isKaraokeMode,
                    onSelectMood = onSelectMood,
                    onOpenRegionPicker = onOpenRegionPicker
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (isKaraokeMode) R.string.karaoke_home_picks_title
                                    else R.string.quick_picks
                                ),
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
                                        tint = AuraChampagne,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.quick_picks_from_history),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AuraChampagne.copy(alpha = 0.92f),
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
                                tint = AuraChampagne
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (homeState.isLoading && homeState.quickPicks.isEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassShimmerRow()
                            GlassShimmerRow()
                        }
                    } else if (homeState.quickPicks.isNotEmpty()) {
                        val leadTrack = homeState.quickPicks.first()
                        val rightStack = homeState.quickPicks.drop(1).take(3)
                        val overflowPicks = homeState.quickPicks.drop(4)

                        // Asymmetrical Editorial Bento: Tall Spotlight Portrait (left) + 3 Stacked Editorial Tracks (right)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            EditorialSpotlightFeatureCard(
                                track = leadTrack,
                                isActive = leadTrack.id == currentTrackId,
                                onClick = { onPlayTrack(leadTrack, quickPickQueue) },
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(224.dp)
                                    .appleSlidePopIn(
                                        index = 0,
                                        key = "bento_lead_${homeState.selectedMood.name}_${leadTrack.id}"
                                    )
                            )

                            if (rightStack.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.weight(1.12f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rightStack.forEachIndexed { idx, track ->
                                        EditorialCompactStackTile(
                                            indexLabel = "0${idx + 2}",
                                            track = track,
                                            isActive = track.id == currentTrackId,
                                            onClick = { onPlayTrack(track, quickPickQueue) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(68.dp)
                                                .appleSlidePopIn(
                                                    index = idx + 1,
                                                    key = "bento_stack_${homeState.selectedMood.name}_${track.id}"
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        // Extra Picks horizontal editorial capsules
                        if (overflowPicks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(overflowPicks, key = { _, t -> "qp_extra_${t.id}" }) { idx, track ->
                                    EditorialCompactStackTile(
                                        indexLabel = "0${idx + 5}",
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        onClick = { onPlayTrack(track, quickPickQueue) },
                                        modifier = Modifier
                                            .width(210.dp)
                                            .height(64.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Seasonal Hot Trend (Christmas Countdown, Upcoming Tết, Top Streams)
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

        // 4. Popular Pre-Made Playlists from SoundCloud (high listener counts, VN-curated)
        if (homeState.isLoadingSoundCloudPlaylists || homeState.soundCloudPlaylists.isNotEmpty()) {
            item(key = "soundcloud_playlists_section") {
                PopularSoundCloudPlaylistsSection(
                    playlists = homeState.soundCloudPlaylists,
                    isLoading = homeState.isLoadingSoundCloudPlaylists,
                    activeRegion = activeRegion,
                    onOpenPlaylist = onOpenSoundCloudPlaylist,
                    onQuickPlayPlaylist = onQuickPlaySoundCloudPlaylist
                )
            }
        }

        // 5. Recently Played / Listening History Horizontal Rail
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
                            tint = AuraChampagne,
                            modifier = Modifier.size(20.dp)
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

        // 6. Signature Vinyl-Sleeve Showcase Carousel
        item(key = "vinyl_trending_showcase") {
            Column {
                Text(
                    text = if (isKaraokeMode) {
                        stringResource(R.string.karaoke_home_trending_title)
                    } else if (activeRegion.code == "GLOBAL") {
                        stringResource(R.string.trending_now)
                    } else if (activeRegion.code == "VN") {
                        "Thịnh hành tại Việt Nam ${activeRegion.flag}"
                    } else {
                        "Trending in ${activeRegion.name} ${activeRegion.flag}"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    itemsIndexed(homeState.trendingTracks.take(8), key = { _, it -> "vinyl_${it.id}" }) { idx, track ->
                        TrendingVinylShowcaseCard(
                            track = track,
                            isActive = track.id == currentTrackId,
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

        // 7. Diverse Multi-Genre Feed Track List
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
                        tint = AuraChampagne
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
                    isKaraokeMode = isKaraokeMode,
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

/**
 * Tall Portrait Spotlight Feature Card (Left anchor of Editorial Bento).
 */
@Composable
private fun EditorialSpotlightFeatureCard(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(ObsidianSurface)
            .border(
                width = if (isActive) 1.4.dp else 0.9.dp,
                color = if (isActive) AuraChampagne else GlassBorderBright,
                shape = shape
            )
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("quick_pick_${track.id}")
    ) {
        TrackArtwork(
            track = track,
            size = 240.dp,
            cornerRadius = 0.dp,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianBase.copy(alpha = 0.25f),
                        0.45f to ObsidianBase.copy(alpha = 0.42f),
                        1.0f to ObsidianBase.copy(alpha = 0.94f)
                    )
                )
        )

        // Top Spotlight Champagne Badge
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(ObsidianBase.copy(alpha = 0.72f))
                .border(0.8.dp, AuraChampagne.copy(alpha = 0.65f), RoundedCornerShape(50))
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(AuraChampagne)
            )
            Text(
                text = stringResource(R.string.home_spotlight_badge),
                style = MaterialTheme.typography.labelSmall,
                color = AuraChampagne,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = InkPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(AuraChampagne),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${track.title}",
                        tint = ObsidianBase,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Numbered Compact Editorial Stack Tile (Right column of Editorial Bento).
 */
@Composable
private fun EditorialCompactStackTile(
    indexLabel: String,
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHistoryTag = track.vibeBadge == "Nghe gần đây" || track.vibeBadge == "Hợp gu nghe"
    val badgeTint = if (track.vibeBadge == "Nghe gần đây") AuraChampagne else AuraGlacier

    GlassSurface(
        modifier = modifier
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("quick_pick_${track.id}"),
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isActive) AuraChampagne.copy(alpha = 0.20f) else GlassFillMedium,
        borderColor = if (isActive) AuraChampagne.copy(alpha = 0.72f) else GlassBorderSubtle,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
        ) {
            TrackArtwork(track = track, size = 48.dp, cornerRadius = 12.dp)
            Spacer(modifier = Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isActive) AuraChampagne else InkPrimary,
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
                                .size(5.dp)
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
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = indexLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) AuraChampagne else InkMuted,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ListeningHistoryCard(
    entry: ListeningHistoryEntry,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = entry.track
    Column(
        modifier = modifier
            .width(134.dp)
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("history_card_${track.id}")
    ) {
        Box {
            TrackArtwork(
                track = track,
                size = 134.dp,
                cornerRadius = 18.dp,
                modifier = Modifier.border(
                    width = if (isActive) 1.3.dp else 0.75.dp,
                    color = if (isActive) AuraChampagne else GlassBorderSubtle,
                    shape = RoundedCornerShape(18.dp)
                )
            )
            if (entry.playCount > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianBase.copy(alpha = 0.80f))
                        .border(0.75.dp, AuraChampagne.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.listening_history_plays, entry.playCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraChampagne,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isActive) AuraChampagne else ObsidianBase.copy(alpha = 0.80f))
                    .border(
                        1.dp,
                        if (isActive) Color.White.copy(alpha = 0.7f) else GlassBorderBright,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = if (isActive) ObsidianBase else InkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isActive) AuraChampagne else InkPrimary,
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

/**
 * Signature Obsidian Aurora Vinyl-Sleeve Trending Card:
 * Displays a dark grooved vinyl disc peeking from behind the right side of the album cover
 * with a glowing Champagne Gold label center — unmistakably AuraMusic.
 */
@Composable
private fun TrendingVinylShowcaseCard(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(172.dp)
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("vinyl_trending_card_${track.id}")
    ) {
        Box(
            modifier = Modifier
                .width(172.dp)
                .height(148.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            // Peeking Vinyl Record Disc on the right edge
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-4).dp)
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF282236),
                                Color(0xFF100D18),
                                Color(0xFF1E1929),
                                Color(0xFF0A0810)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (isActive) AuraChampagne.copy(alpha = 0.72f) else GlassBorderSubtle,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) AuraChampagne else AuraCoral.copy(alpha = 0.75f)
                        )
                        .border(2.dp, ObsidianBase, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ObsidianBase)
                    )
                }
            }

            // Sculpted Album Jacket Sleeve in front
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = if (isActive) 1.3.dp else 0.9.dp,
                        color = if (isActive) AuraChampagne else GlassBorderBright,
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                TrackArtwork(track = track, size = 144.dp, cornerRadius = 18.dp)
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
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isActive) AuraChampagne else ObsidianBase.copy(alpha = 0.80f))
                        .border(1.dp, GlassBorderBright, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${track.title}",
                        tint = if (isActive) ObsidianBase else InkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isActive) AuraChampagne else InkPrimary,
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
