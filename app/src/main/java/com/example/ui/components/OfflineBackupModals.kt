package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BackupImportMode
import com.example.data.ParsedLibraryBackup
import com.example.model.formatFileSize
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val OfflineEmerald = Color(0xFF10B981)

/**
 * Settings card showing offline track storage size & count, with a 2-step confirmed Clear action.
 */
@Composable
fun OfflineStorageSettingsSection(
    offlineTrackCount: Int,
    offlineStorageBytes: Long,
    accentColor: Color,
    onClearAllDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClear by remember(offlineTrackCount) { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.offline_storage_section),
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary
        )
        GlassSurface(
            shape = RoundedCornerShape(16.dp),
            containerColor = GlassFillLight,
            borderColor = if (offlineTrackCount > 0) OfflineEmerald.copy(alpha = 0.42f) else GlassBorderSubtle,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = if (offlineTrackCount > 0) OfflineEmerald else InkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                R.string.offline_storage_summary,
                                offlineTrackCount,
                                formatFileSize(offlineStorageBytes)
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "App-scoped offline audio, cover art & LRCLIB lyrics cache",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                }

                if (offlineTrackCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (confirmClear) {
                            OutlinedButton(
                                onClick = { confirmClear = false },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Cancel", color = InkSecondary)
                            }
                            Button(
                                onClick = {
                                    confirmClear = false
                                    onClearAllDownloads()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AuraRose),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("confirm_clear_offline_downloads_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.offline_storage_clear_confirm))
                            }
                        } else {
                            OutlinedButton(
                                onClick = { confirmClear = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_offline_downloads_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = AuraRose,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.offline_storage_clear),
                                    color = AuraRose
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Settings card for Local Device Mode JSON Library Backup (Export / Import via Android SAF).
 */
@Composable
fun LocalLibraryBackupSettingsSection(
    accentColor: Color,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.backup_section_title),
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary
        )
        GlassSurface(
            shape = RoundedCornerShape(16.dp),
            containerColor = GlassFillLight,
            borderColor = AuraCyan.copy(alpha = 0.36f),
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.backup_section_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Button(
                    onClick = onExportJson,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_library_json_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.backup_export_json),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onImportJson,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("import_library_json_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FileOpen,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.backup_import_json),
                        color = AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Confirmation modal shown after validating an imported JSON backup file so the user can choose
 * whether to Merge with or Replace existing local songs, playlists, history, and preferences.
 */
@Composable
fun BackupImportConfirmModal(
    backup: ParsedLibraryBackup,
    accentColor: Color,
    onConfirmMode: (BackupImportMode) -> Unit,
    onDismiss: () -> Unit
) {
    val formattedDate = remember(backup.exportedAtMs) {
        if (backup.exportedAtMs > 0L) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(backup.exportedAtMs))
        } else {
            "AuraMusic JSON v${backup.schemaVersion}"
        }
    }

    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = null,
                    tint = AuraCyan,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.backup_import_modal_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
            }

            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                containerColor = GlassFillDark,
                borderColor = GlassBorderSubtle,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BackupSummaryLine("Liked Songs", "${backup.likedSongs.size}")
                    BackupSummaryLine("Playlists", "${backup.playlists.size}")
                    BackupSummaryLine("Listening History", "${backup.listeningHistory.size}")
                    HorizontalDivider(color = GlassBorderSubtle, modifier = Modifier.padding(vertical = 2.dp))
                    BackupSummaryLine(
                        "Region",
                        backup.preferences.regionCode.ifBlank { "Keep current" }
                    )
                    BackupSummaryLine("Audio Quality", backup.preferences.preferredQuality.label)
                    BackupSummaryLine(
                        "Sync Crossfade",
                        if (backup.preferences.fadeTransitionEnabled) {
                            "On (${backup.preferences.fadeDurationMs / 1000.0}s)"
                        } else {
                            "Off"
                        }
                    )
                }
            }

            Text(
                text = "Choose how to restore this backup onto your device:",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )

            Button(
                onClick = {
                    animatedDismiss()
                    onConfirmMode(BackupImportMode.MERGE)
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("backup_import_merge_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.backup_import_merge),
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = {
                    animatedDismiss()
                    onConfirmMode(BackupImportMode.REPLACE)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("backup_import_replace_button")
            ) {
                Text(
                    text = stringResource(R.string.backup_import_replace),
                    color = AuraRose,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = InkMuted)
                }
            }
        }
    }
}

@Composable
private fun BackupSummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = InkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = InkPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
