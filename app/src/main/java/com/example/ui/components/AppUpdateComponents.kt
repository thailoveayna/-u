package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.AppUpdateInfo
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.viewmodel.AppUpdateStatus
import com.example.viewmodel.AppUpdateUiState

@Composable
fun AppUpdateModal(
    currentVersionName: String,
    updateInfo: AppUpdateInfo,
    accentColor: Color,
    onDownloadNow: () -> Unit,
    onViewOnGithub: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit
) {
    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Header with glowing update icon & version comparison badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.35f),
                                            AuraCyan.copy(alpha = 0.28f)
                                        )
                                    )
                                )
                                .border(1.dp, AuraCyan.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = stringResource(R.string.update_available_title),
                                tint = AuraCyan,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.update_available_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "v$currentVersionName  →  ${updateInfo.versionLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Release Title + APK metadata pills
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (updateInfo.releaseTitle.isNotBlank() &&
                            !updateInfo.releaseTitle.equals(updateInfo.tagName, ignoreCase = true)
                        ) {
                            Text(
                                text = updateInfo.releaseTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!updateInfo.apkAssetName.isNullOrBlank()) {
                                val apkSummary = buildString {
                                    append(updateInfo.apkAssetName)
                                    if (updateInfo.formattedApkSize.isNotBlank()) {
                                        append(" • ")
                                        append(updateInfo.formattedApkSize)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(accentColor.copy(alpha = 0.22f))
                                        .border(0.75.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = apkSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (updateInfo.publishedAtLabel.isNotBlank()) {
                                Text(
                                    text = updateInfo.publishedAtLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Scrollable Release Notes Box
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.update_whats_new),
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = GlassFillDark,
                            borderColor = GlassBorderSubtle,
                            contentPadding = PaddingValues(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp, max = 180.dp)
                        ) {
                            Text(
                                text = updateInfo.changelog,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            )
                        }
                    }

            // Primary Download & Update CTA
            Button(
                onClick = {
                    onDownloadNow()
                    animatedDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("update_download_now_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.update_now_action),
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Secondary Action: View Release on GitHub
            OutlinedButton(
                onClick = {
                    onViewOnGithub()
                    animatedDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("update_open_github_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = InkPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.view_release_github),
                    color = InkPrimary
                )
            }

            // Dismiss / Skip Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        onSkipVersion()
                        animatedDismiss()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("update_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.update_skip_version),
                        color = InkMuted
                    )
                }
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("update_later_button")
                ) {
                    Text(
                        text = stringResource(R.string.update_later_action),
                        color = AuraCyan
                    )
                }
            }
        }
    }
}

@Composable
fun AppUpdatesSettingsSection(
    updateState: AppUpdateUiState,
    repoInput: String,
    onRepoInputChange: (String) -> Unit,
    accentColor: Color,
    onToggleAutoCheck: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onOpenUpdateModal: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.app_updates_section),
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary
        )
        Text(
            text = "v${updateState.currentVersionName}",
            style = MaterialTheme.typography.labelSmall,
            color = AuraCyan
        )
    }

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        containerColor = GlassFillLight,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Highlight banner when a newer GitHub Release is available
            val available = updateState.status as? AppUpdateStatus.Available
            if (available != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.24f))
                        .border(0.75.dp, AuraCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable { onOpenUpdateModal() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_open_update_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New build ready: ${available.info.versionLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Tap to view release notes & download APK",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                }
            }

            // Auto-check toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = AuraCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.auto_check_updates_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.auto_check_updates_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
                Switch(
                    checked = updateState.autoCheckEnabled,
                    onCheckedChange = onToggleAutoCheck,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentColor
                    ),
                    modifier = Modifier.testTag("auto_check_updates_switch")
                )
            }

            HorizontalDivider(color = GlassBorderSubtle)

            // GitHub repo field
            OutlinedTextField(
                value = repoInput,
                onValueChange = { if (it.length <= 160) onRepoInputChange(it) },
                label = { Text(stringResource(R.string.github_repo_label)) },
                placeholder = { Text(stringResource(R.string.github_repo_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("github_repo_input")
            )

            // Status indicator + Check Now button
            val isChecking = updateState.status is AppUpdateStatus.Checking
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (val st = updateState.status) {
                    is AppUpdateStatus.Checking -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AuraCyan
                        )
                        Text(
                            text = stringResource(R.string.checking_updates),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    is AppUpdateStatus.UpToDate -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.update_up_to_date),
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    is AppUpdateStatus.Error -> {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF8A80),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFF8A80),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AppUpdateStatus.NotConfigured -> {
                        Text(
                            text = "Enter owner/repo to enable GitHub Releases updates",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    is AppUpdateStatus.Available -> {
                        Text(
                            text = "Latest: ${st.info.versionLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AppUpdateStatus.Idle -> {
                        Text(
                            text = "Source: GitHub Releases",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onCheckNow,
                enabled = !isChecking,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("check_updates_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AuraCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.checking_updates), color = InkPrimary)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.check_updates_now), color = InkPrimary)
                }
            }
        }
    }
}
