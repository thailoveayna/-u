package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicRegion
import com.example.data.SeasonalTrendEngine
import com.example.model.DownloadStatus
import com.example.model.KaraokeSearchSource
import com.example.model.SearchFilterTab
import com.example.model.SearchHistoryEntry
import com.example.model.Track
import com.example.ui.components.GlassShimmerRow
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassTrackRow
import com.example.ui.components.KtvNeonMagenta
import com.example.ui.components.KtvPriorityAmber
import com.example.ui.components.KtvStageCyan
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.viewmodel.SearchUiState

private val SEARCH_FILTER_OPTIONS = listOf(
    SearchFilterTab.ALL to R.string.search_filter_all,
    SearchFilterTab.TRACKS to R.string.search_filter_tracks,
    SearchFilterTab.ARTISTS to R.string.search_filter_artists,
    SearchFilterTab.SOUNDCLOUD to R.string.search_filter_soundcloud,
    SearchFilterTab.REMIX_LIVE to R.string.search_filter_remix_live,
    SearchFilterTab.LONG_MIX to R.string.search_filter_long_mix
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    searchState: SearchUiState,
    activeRegion: MusicRegion,
    history: List<SearchHistoryEntry>,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    downloadStates: Map<String, DownloadStatus>,
    accentColor: Color,
    bottomContentPadding: Dp,
    onQueryChange: (String) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onOpenRegionPicker: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPrioritizeKtvSong: (Track) -> Unit = {},
    isKaraokeMode: Boolean = false,
    onSelectKaraokeSearchSource: (KaraokeSearchSource) -> Unit = {},
    onSelectSearchFilter: (SearchFilterTab) -> Unit = {},
    onToggleBeatPriority: () -> Unit = {},
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val seasonalSuggestions = remember(activeRegion) {
        SeasonalTrendEngine.seasonalSearchQuickTerms(activeRegion)
    }
    val historyTermsSet = remember(history) { history.map { it.query.lowercase() }.toSet() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nav_search),
                style = MaterialTheme.typography.headlineMedium,
                color = InkPrimary
            )
            GlassSurface(
                shape = RoundedCornerShape(50),
                containerColor = AuraCyan.copy(alpha = 0.14f),
                borderColor = AuraCyan.copy(alpha = 0.44f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .tactilePressScale(pressedScale = 0.94f, enableHaptic = true) {
                        keyboardController?.hide()
                        onOpenRegionPicker()
                    }
                    .testTag("search_region_priority_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = stringResource(R.string.search_region_priority_cd),
                        tint = AuraCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${activeRegion.flag} ${stringResource(R.string.search_region_priority_badge, activeRegion.name)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Frosted Glass Live Predictive Search Bar
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(22.dp),
            containerColor = GlassFillLight,
            borderColor = GlassBorderBright,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search icon",
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchState.query.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (isKaraokeMode) R.string.karaoke_search_placeholder
                                else R.string.search_placeholder
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = InkMuted
                        )
                    }
                    BasicTextField(
                        value = searchState.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = InkPrimary),
                        cursorBrush = SolidColor(accentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                onSubmitSearch(null)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input")
                    )
                }
                if (searchState.isPredicting && searchState.query.isNotBlank() && !searchState.hasSearched) {
                    CircularProgressIndicator(
                        color = AuraCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                }
                if (searchState.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = InkSecondary
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            onSubmitSearch(null)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("submit_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Run search",
                            tint = InkSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // In Karaoke Mode: 3-Source Switcher ("Khớp lời" Studio+VocalCut vs "Karaoke YT" Video Karaoke vs "Video YouTube" mọi video trên YT)
        val isYouTubeVideoSearchActive = isKaraokeMode && (
            searchState.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_KARAOKE ||
                searchState.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_VIDEO
            )
        if (isKaraokeMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isStudioSync = searchState.karaokeSearchSource == KaraokeSearchSource.STUDIO_SYNC
                val isYtKaraoke = searchState.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_KARAOKE
                val isYtVideo = searchState.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_VIDEO

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isStudioSync) KtvStageCyan.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.07f)
                        )
                        .border(
                            width = 0.9.dp,
                            color = if (isStudioSync) KtvStageCyan.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        )
                        .tactilePressScale(
                            pressedScale = 0.95f,
                            enableHaptic = true,
                            onClick = { onSelectKaraokeSearchSource(KaraokeSearchSource.STUDIO_SYNC) }
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("search_source_studio_sync"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (isStudioSync) KtvStageCyan else InkSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.karaoke_source_studio_sync),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isStudioSync) Color.White else InkSecondary,
                        fontWeight = if (isStudioSync) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isYtKaraoke) KtvNeonMagenta.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.07f)
                        )
                        .border(
                            width = 0.9.dp,
                            color = if (isYtKaraoke) KtvNeonMagenta.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        )
                        .tactilePressScale(
                            pressedScale = 0.95f,
                            enableHaptic = true,
                            onClick = { onSelectKaraokeSearchSource(KaraokeSearchSource.YOUTUBE_KARAOKE) }
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("search_source_youtube_karaoke"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.OndemandVideo,
                        contentDescription = null,
                        tint = if (isYtKaraoke) KtvNeonMagenta else InkSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.karaoke_source_youtube_beat),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isYtKaraoke) Color.White else InkSecondary,
                        fontWeight = if (isYtKaraoke) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isYtVideo) KtvPriorityAmber.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.07f)
                        )
                        .border(
                            width = 0.9.dp,
                            color = if (isYtVideo) KtvPriorityAmber.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        )
                        .tactilePressScale(
                            pressedScale = 0.95f,
                            enableHaptic = true,
                            onClick = { onSelectKaraokeSearchSource(KaraokeSearchSource.YOUTUBE_VIDEO) }
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("search_source_youtube_video"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SmartDisplay,
                        contentDescription = null,
                        tint = if (isYtVideo) KtvPriorityAmber else InkSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.karaoke_source_youtube_video),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isYtVideo) Color.White else InkSecondary,
                        fontWeight = if (isYtVideo) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        } else {
            // SoundCloud-style horizontal search filter bar: All / Tracks / Artists / SoundCloud / Remix-Live / Mixset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .testTag("search_filter_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SEARCH_FILTER_OPTIONS.forEach { (tab, labelRes) ->
                    val selected = searchState.searchFilter == tab
                    val activeTint = if (tab == SearchFilterTab.SOUNDCLOUD) Color(0xFFFF5500) else accentColor
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) activeTint.copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.07f)
                            )
                            .border(
                                width = 0.9.dp,
                                color = if (selected) activeTint.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50)
                            )
                            .tactilePressScale(
                                pressedScale = 0.95f,
                                enableHaptic = true,
                                onClick = { onSelectSearchFilter(tab) }
                            )
                            .padding(horizontal = 13.dp)
                            .testTag("search_filter_${tab.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        val uniqueInstantTracks = remember(searchState.instantTracks) {
            searchState.instantTracks.distinctBy { it.id }
        }
        val uniqueSearchResults = remember(searchState.results) {
            searchState.results.distinctBy { it.id }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!searchState.hasSearched && searchState.query.isBlank()) {
                // Idle State: Recent Searches & Seasonal Quick Terms
                item(key = "recent_searches_header", contentType = "section_header") {
                    Text(
                        text = stringResource(R.string.recent_searches),
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary
                    )
                }
                if (history.isEmpty()) {
                    item(key = "empty_history_card", contentType = "empty_state") {
                        GlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = InkMuted,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Gõ tên bài hát, ca sĩ hoặc thể loại để nhận tiên đoán tức thì và phát nhạc ngay.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary
                                )
                            }
                        }
                    }
                } else {
                    item(key = "history_chips", contentType = "history_chips") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            history.forEach { entry ->
                                GlassSurface(
                                    shape = RoundedCornerShape(50),
                                    containerColor = GlassFillLight,
                                    borderColor = GlassBorderSubtle,
                                    contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable {
                                            keyboardController?.hide()
                                            onSubmitSearch(entry.query)
                                        }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            tint = InkMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = entry.query,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkPrimary
                                        )
                                        IconButton(
                                            onClick = { onDeleteHistory(entry.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Delete search ${entry.query}",
                                                tint = InkMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Seasonal & Trending Quick Suggestions (adapted to active region)
                item(key = "seasonal_quick_terms", contentType = "seasonal_chips") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (activeRegion.code == "GLOBAL") {
                            stringResource(R.string.search_seasonal_suggestions)
                        } else {
                            "${stringResource(R.string.search_seasonal_suggestions)} • ${activeRegion.flag} ${activeRegion.name}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = InkSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        seasonalSuggestions.forEach { term ->
                            GlassSurface(
                                shape = RoundedCornerShape(50),
                                containerColor = accentColor.copy(alpha = 0.16f),
                                borderColor = accentColor.copy(alpha = 0.40f),
                                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .tactilePressScale(pressedScale = 0.94f, enableHaptic = true) {
                                        keyboardController?.hide()
                                        onSubmitSearch(term)
                                    }
                            ) {
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkPrimary
                                )
                            }
                        }
                    }
                }
            } else if (!searchState.hasSearched && searchState.query.isNotBlank()) {
                // Live Predictive Typing Mode: Keyword Autocomplete + Instant Quick-Play Songs
                val typed = searchState.query.trim()

                if (searchState.suggestions.isNotEmpty()) {
                    item(key = "predictions_header", contentType = "section_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.search_predictions_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = AuraCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${activeRegion.flag} ${stringResource(R.string.search_region_priority_badge, activeRegion.name)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                    item(key = "predictions_card", contentType = "predictions_card") {
                        GlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = GlassFillLight,
                            borderColor = GlassBorderSubtle,
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_predictions_card")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                searchState.suggestions.forEachIndexed { idx, suggestion ->
                                    val isFromHistory = suggestion.lowercase() in historyTermsSet
                                    PredictiveSuggestionRow(
                                        suggestion = suggestion,
                                        query = typed,
                                        isFromHistory = isFromHistory,
                                        highlightColor = AuraCyan,
                                        onSelectSearch = {
                                            keyboardController?.hide()
                                            onSubmitSearch(suggestion)
                                        },
                                        onFillQuery = { onApplySuggestion(suggestion) }
                                    )
                                    if (idx < searchState.suggestions.lastIndex) {
                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick full-search button for the exact typed string
                item(key = "see_all_typed_query", contentType = "see_all_cta") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(0.75.dp, accentColor.copy(alpha = 0.36f), RoundedCornerShape(14.dp))
                            .clickable {
                                keyboardController?.hide()
                                onSubmitSearch(typed)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("search_see_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.search_see_all_results, typed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Instant Live Track Previews (tap any song to play immediately while typing!)
                if (uniqueInstantTracks.isNotEmpty()) {
                    item(key = "instant_tracks_header", contentType = "section_header") {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.search_instant_tracks_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    itemsIndexed(
                        items = uniqueInstantTracks,
                        key = { _, it -> "instant_${it.id}" },
                        contentType = { _, _ -> "track_row" }
                    ) { _, track ->
                        GlassTrackRow(
                            track = track,
                            isPlayingNow = track.id == currentTrackId,
                            isLiked = track.id in likedTrackIds,
                            accentColor = accentColor,
                            isKaraokeMode = isKaraokeMode,
                            showYouTubeVideoBadge = isYouTubeVideoSearchActive,
                            onClick = {
                                keyboardController?.hide()
                                onPlayTrack(track, uniqueInstantTracks)
                            },
                            onLikeClick = { onToggleLike(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            downloadStatus = downloadStates[track.id] ?: DownloadStatus.Idle,
                            onDownloadClick = { onDownloadTrack(track) },
                            onRemoveDownloadClick = { onRemoveOfflineTrack(track) }
                        )
                    }
                } else if (searchState.isPredicting && typed.length >= 2) {
                    items(
                        count = 3,
                        key = { "predict_shimmer_$it" },
                        contentType = { "shimmer_row" }
                    ) {
                        GlassShimmerRow()
                    }
                }
            } else if (searchState.isSearching) {
                items(
                    count = 5,
                    key = { "search_shimmer_$it" },
                    contentType = { "shimmer_row" }
                ) {
                    GlassShimmerRow()
                }
            } else if (uniqueSearchResults.isEmpty()) {
                item(key = "search_empty_results", contentType = "empty_state") {
                    GlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Không tìm thấy bài hát phù hợp cho \"${searchState.query}\". Thử từ khóa khác nhé.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uniqueSearchResults,
                    key = { _, it -> "search_${it.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { _, track ->
                    GlassTrackRow(
                        track = track,
                        isPlayingNow = track.id == currentTrackId,
                        isLiked = track.id in likedTrackIds,
                        accentColor = accentColor,
                        isKaraokeMode = isKaraokeMode,
                        showYouTubeVideoBadge = isYouTubeVideoSearchActive,
                        onClick = { onPlayTrack(track, uniqueSearchResults) },
                        onLikeClick = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        downloadStatus = downloadStates[track.id] ?: DownloadStatus.Idle,
                        onDownloadClick = { onDownloadTrack(track) },
                        onRemoveDownloadClick = { onRemoveOfflineTrack(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PredictiveSuggestionRow(
    suggestion: String,
    query: String,
    isFromHistory: Boolean,
    highlightColor: Color,
    onSelectSearch: () -> Unit,
    onFillQuery: () -> Unit
) {
    val annotated = remember(suggestion, query, highlightColor) {
        val range = com.example.data.YouTubeMusicService.findAccentInsensitiveRange(suggestion, query)
        buildAnnotatedString {
            if (range != null && range.first >= 0 && range.last < suggestion.length) {
                val start = range.first
                val endExclusive = (range.last + 1).coerceAtMost(suggestion.length)
                append(suggestion.substring(0, start))
                withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                    append(suggestion.substring(start, endExclusive))
                }
                append(suggestion.substring(endExclusive))
            } else {
                append(suggestion)
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onSelectSearch)
            .padding(start = 14.dp, end = 4.dp)
            .testTag("search_prediction_row_${suggestion.hashCode()}")
    ) {
        Icon(
            imageVector = if (isFromHistory) Icons.Default.History else Icons.Default.Search,
            contentDescription = null,
            tint = if (isFromHistory) InkMuted else highlightColor.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onFillQuery,
            modifier = Modifier
                .size(48.dp)
                .testTag("fill_prediction_${suggestion.hashCode()}")
        ) {
            Icon(
                imageVector = Icons.Default.NorthWest,
                contentDescription = stringResource(R.string.search_fill_prediction_cd),
                tint = InkMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
