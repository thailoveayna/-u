package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppTextScale
import com.example.model.AudioQuality
import com.example.model.BlocklistState
import com.example.model.LyricsPreferences
import com.example.model.LyricsProvider
import com.example.model.NetworkQualityPrefs
import com.example.model.SecureDnsPreset
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraEmerald
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

/**
 * Modular Obsidian Aurora Pro Studio v2.9 Hub covering:
 * Tab 0 — Lyrics, Your Way (provider order & toggles, Prefer Word-by-Word, YT Transcripts, Auto-Captions, Romanization)
 * Tab 1 — Network, Secure DNS (DoH) & Granular Media Quality (Wi-Fi / Mobile / Download, Small Artwork, Downloaded-Only, Auto-DL Playlists)
 * Tab 2 — Display & Filters (App-Wide Text Size, Skip Disliked, Blocked Songs & Blocked Artists manager)
 */
@Composable
fun V29SettingsHubModal(
    lyricsPrefs: LyricsPreferences,
    networkPrefs: NetworkQualityPrefs,
    textScale: AppTextScale,
    blocklist: BlocklistState,
    accentColor: Color,
    onToggleLyricsProvider: (LyricsProvider, Boolean) -> Unit,
    onMoveLyricsProvider: (LyricsProvider, Int) -> Unit,
    onTogglePreferWordByWord: (Boolean) -> Unit,
    onTogglePreferYoutubeTranscripts: (Boolean) -> Unit,
    onToggleAllowAutoCaptions: (Boolean) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onSelectDnsPreset: (SecureDnsPreset) -> Unit,
    onSaveCustomDnsUrl: (String) -> Unit,
    onSelectWifiQuality: (AudioQuality) -> Unit,
    onSelectMobileQuality: (AudioQuality) -> Unit,
    onSelectDownloadQuality: (AudioQuality) -> Unit,
    onToggleSmallArtworkMobile: (Boolean) -> Unit,
    onToggleDownloadedOnly: (Boolean) -> Unit,
    onToggleAutoDownloadPlaylists: (Boolean) -> Unit,
    onSelectTextScale: (AppTextScale) -> Unit,
    onToggleSkipDisliked: (Boolean) -> Unit,
    onUnblockTrack: (String) -> Unit,
    onUnblockArtist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var customDnsDraft by remember(networkPrefs.customDnsUrl) { mutableStateOf(networkPrefs.customDnsUrl) }

    AuraSpringDialog(
        onDismiss = onDismiss,
        accentColor = accentColor
    ) { animatedDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("v29_settings_hub_modal"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(accentColor.copy(alpha = 0.42f), AuraCyan.copy(alpha = 0.30f))
                            )
                        )
                        .border(1.dp, AuraCyan.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.v29_hub_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.v29_hub_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraCyan
                    )
                }
            }

            // 3-Tab Pill Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    Triple(0, Icons.Default.Lyrics, stringResource(R.string.v29_tab_lyrics)),
                    Triple(1, Icons.Default.Dns, stringResource(R.string.v29_tab_network)),
                    Triple(2, Icons.Default.Block, stringResource(R.string.v29_tab_filters))
                )
                tabs.forEach { (idx, icon, label) ->
                    val selected = activeTab == idx
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.30f) else GlassFillLight)
                            .border(
                                1.dp,
                                if (selected) AuraCyan.copy(alpha = 0.72f) else GlassBorderSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .tactilePressScale { activeTab = idx }
                            .padding(horizontal = 6.dp)
                            .testTag("v29_hub_tab_$idx"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) AuraCyan else InkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color.White else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (activeTab) {
                // TAB 0: LYRICS, YOUR WAY
                0 -> {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillDark,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.v29_lyrics_priority_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            lyricsPrefs.sources.forEachIndexed { index, option ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(GlassFillLight)
                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                        .testTag("lyrics_source_row_${option.provider.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${option.provider.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (option.enabled) InkPrimary else InkMuted,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { onMoveLyricsProvider(option.provider, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.testTag("lyrics_source_up_${option.provider.name.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move Up",
                                            tint = if (index > 0) InkSecondary else InkMuted.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveLyricsProvider(option.provider, 1) },
                                        enabled = index < lyricsPrefs.sources.lastIndex,
                                        modifier = Modifier.testTag("lyrics_source_down_${option.provider.name.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move Down",
                                            tint = if (index < lyricsPrefs.sources.lastIndex) InkSecondary else InkMuted.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Switch(
                                        checked = option.enabled,
                                        onCheckedChange = { onToggleLyricsProvider(option.provider, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = accentColor
                                        ),
                                        modifier = Modifier.testTag("lyrics_source_toggle_${option.provider.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HubToggleRow(
                                title = stringResource(R.string.v29_prefer_word_by_word),
                                subtitle = stringResource(R.string.v29_prefer_word_by_word_desc),
                                checked = lyricsPrefs.preferWordByWord,
                                accentColor = AuraCyan,
                                onCheckedChange = onTogglePreferWordByWord,
                                testTag = "v29_toggle_word_by_word"
                            )
                            HubToggleRow(
                                title = stringResource(R.string.v29_prefer_yt_transcripts),
                                subtitle = stringResource(R.string.v29_prefer_yt_transcripts_desc),
                                checked = lyricsPrefs.preferYoutubeTranscripts,
                                accentColor = accentColor,
                                onCheckedChange = onTogglePreferYoutubeTranscripts,
                                testTag = "v29_toggle_yt_transcripts"
                            )
                            HubToggleRow(
                                title = stringResource(R.string.v29_allow_auto_captions),
                                subtitle = stringResource(R.string.v29_allow_auto_captions_desc),
                                checked = lyricsPrefs.allowAutoCaptions,
                                accentColor = accentColor,
                                onCheckedChange = onToggleAllowAutoCaptions,
                                testTag = "v29_toggle_auto_captions"
                            )
                            HubToggleRow(
                                title = stringResource(R.string.v29_romanization_toggle),
                                subtitle = stringResource(R.string.v29_romanization_toggle_desc),
                                checked = lyricsPrefs.showRomanization,
                                accentColor = AuraEmerald,
                                onCheckedChange = onToggleRomanization,
                                testTag = "v29_toggle_romanization"
                            )
                        }
                    }
                }

                // TAB 1: SECURE DNS, QUALITY & DOWNLOADS
                1 -> {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillDark,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.v29_secure_dns_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            SecureDnsPreset.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { preset ->
                                        val selected = networkPrefs.secureDnsPreset == preset
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) accentColor.copy(alpha = 0.30f) else GlassFillLight)
                                                .border(
                                                    1.dp,
                                                    if (selected) AuraCyan.copy(alpha = 0.72f) else GlassBorderSubtle,
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .tactilePressScale { onSelectDnsPreset(preset) }
                                                .padding(horizontal = 8.dp)
                                                .testTag("v29_dns_${preset.name.lowercase()}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = preset.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) Color.White else InkSecondary,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (networkPrefs.secureDnsPreset == SecureDnsPreset.CUSTOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customDnsDraft,
                                        onValueChange = { customDnsDraft = it },
                                        placeholder = {
                                            Text(
                                                text = "https://dns.example/dns-query",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = InkMuted
                                            )
                                        },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = InkPrimary,
                                            unfocusedTextColor = InkPrimary,
                                            focusedBorderColor = AuraCyan,
                                            unfocusedBorderColor = GlassBorderSubtle
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("v29_custom_dns_input")
                                    )
                                    TextButton(
                                        onClick = { onSaveCustomDnsUrl(customDnsDraft.trim()) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("v29_custom_dns_save")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.save_action),
                                            color = AuraCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Granular Wi-Fi / Mobile / Download Quality
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.v29_granular_quality_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            QualityRowSelector(
                                label = stringResource(R.string.v29_wifi_quality),
                                selected = networkPrefs.wifiQuality,
                                accentColor = accentColor,
                                onSelect = onSelectWifiQuality,
                                tagPrefix = "v29_wifi_q"
                            )
                            QualityRowSelector(
                                label = stringResource(R.string.v29_mobile_quality),
                                selected = networkPrefs.mobileQuality,
                                accentColor = accentColor,
                                onSelect = onSelectMobileQuality,
                                tagPrefix = "v29_mobile_q"
                            )
                            QualityRowSelector(
                                label = stringResource(R.string.v29_download_quality),
                                selected = networkPrefs.downloadQuality,
                                accentColor = AuraEmerald,
                                onSelect = onSelectDownloadQuality,
                                tagPrefix = "v29_dl_q"
                            )
                            HubToggleRow(
                                title = stringResource(R.string.v29_small_artwork_mobile),
                                subtitle = stringResource(R.string.v29_small_artwork_mobile_desc),
                                checked = networkPrefs.smallArtworkOnMobileData,
                                accentColor = AuraCyan,
                                onCheckedChange = onToggleSmallArtworkMobile,
                                testTag = "v29_toggle_small_art"
                            )
                        }
                    }

                    // Offline & Download Automation
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillDark,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DownloadForOffline,
                                    contentDescription = null,
                                    tint = AuraEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.v29_downloads_section_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuraEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HubToggleRow(
                                title = stringResource(R.string.v29_downloaded_only_mode),
                                subtitle = stringResource(R.string.v29_downloaded_only_mode_desc),
                                checked = networkPrefs.downloadedOnlyMode,
                                accentColor = AuraEmerald,
                                onCheckedChange = onToggleDownloadedOnly,
                                testTag = "v29_toggle_downloaded_only"
                            )
                            HubToggleRow(
                                title = stringResource(R.string.v29_auto_download_playlists),
                                subtitle = stringResource(R.string.v29_auto_download_playlists_desc),
                                checked = networkPrefs.autoDownloadPlaylistTracks,
                                accentColor = accentColor,
                                onCheckedChange = onToggleAutoDownloadPlaylists,
                                testTag = "v29_toggle_auto_dl_playlists"
                            )
                        }
                    }
                }

                // TAB 2: TEXT SIZE & BLOCKLIST / DISLIKED FILTERING
                else -> {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FormatSize,
                                    contentDescription = null,
                                    tint = AuraCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.v29_text_size_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuraCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppTextScale.entries.forEach { scale ->
                                    val selected = textScale == scale
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) accentColor.copy(alpha = 0.32f) else GlassFillDark)
                                            .border(
                                                1.dp,
                                                if (selected) AuraCyan.copy(alpha = 0.72f) else GlassBorderSubtle,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .tactilePressScale { onSelectTextScale(scale) }
                                            .testTag("v29_text_scale_${scale.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = scale.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) Color.White else InkSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillDark,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HubToggleRow(
                                title = stringResource(R.string.v29_skip_disliked_songs),
                                subtitle = stringResource(R.string.v29_skip_disliked_songs_desc),
                                checked = blocklist.skipDislikedSongs,
                                accentColor = accentColor,
                                onCheckedChange = onToggleSkipDisliked,
                                testTag = "v29_toggle_skip_disliked"
                            )

                            Text(
                                text = "${stringResource(R.string.v29_blocked_artists)} (${blocklist.blockedArtists.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            if (blocklist.blockedArtists.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.v29_blocklist_empty),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            } else {
                                blocklist.blockedArtists.forEach { artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(GlassFillLight)
                                            .padding(start = 10.dp, end = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        IconButton(
                                            onClick = { onUnblockArtist(artist) },
                                            modifier = Modifier.testTag("v29_unblock_artist_${artist.hashCode()}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.v29_unblock_action),
                                                tint = InkSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "${stringResource(R.string.v29_blocked_tracks)} (${blocklist.blockedTrackIds.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            if (blocklist.blockedTrackIds.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.v29_blocklist_empty),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            } else {
                                blocklist.blockedTrackIds.forEach { id ->
                                    val label = blocklist.blockedTrackLabels[id] ?: id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(GlassFillLight)
                                            .padding(start = 10.dp, end = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        IconButton(
                                            onClick = { onUnblockTrack(id) },
                                            modifier = Modifier.testTag("v29_unblock_track_$id")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.v29_unblock_action),
                                                tint = InkSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("v29_settings_hub_done")
                ) {
                    Text(
                        text = stringResource(R.string.close_action),
                        color = AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HubToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = InkPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun QualityRowSelector(
    label: String,
    selected: AudioQuality,
    accentColor: Color,
    onSelect: (AudioQuality) -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
            fontWeight = FontWeight.Medium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AudioQuality.entries.forEach { q ->
                val isSelected = selected == q
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) accentColor.copy(alpha = 0.30f) else GlassFillDark)
                        .border(
                            1.dp,
                            if (isSelected) AuraCyan.copy(alpha = 0.72f) else GlassBorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .tactilePressScale { onSelect(q) }
                        .testTag("${tagPrefix}_${q.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = q.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Color.White else InkSecondary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
