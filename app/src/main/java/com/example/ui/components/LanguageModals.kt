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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

/**
 * First-launch frosted Liquid Glass Language Picker shown once on initial install.
 * Tapping any of the 4 languages previews the locale live across the modal & shell;
 * tapping Continue persists the choice and proceeds cleanly.
 */
@Composable
fun FirstLaunchLanguageModal(
    selectedLanguage: AppLanguage,
    accentColor: Color,
    onPreviewLanguage: (AppLanguage) -> Unit,
    onConfirmLanguage: (AppLanguage) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    AuraSpringDialog(
        onDismiss = { onConfirmLanguage(selectedLanguage) },
        accentColor = accentColor
    ) { animatedDismiss ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                AuraCyan.copy(alpha = 0.28f),
                                accentColor.copy(alpha = 0.34f)
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Language,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = stringResource(R.string.language_onboarding_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = InkPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.language_onboarding_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
                textAlign = TextAlign.Center
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AppLanguage.entries.forEach { language ->
                    val isSelected = language == selectedLanguage
                    val tileShape = RoundedCornerShape(16.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(tileShape)
                            .background(
                                if (isSelected) {
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            AuraCyan.copy(alpha = 0.24f),
                                            accentColor.copy(alpha = 0.20f)
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.07f),
                                            Color.White.copy(alpha = 0.04f)
                                        )
                                    )
                                }
                            )
                            .border(
                                width = if (isSelected) 1.25.dp else 0.75.dp,
                                color = if (isSelected) AuraCyan.copy(alpha = 0.85f) else GlassBorderSubtle,
                                shape = tileShape
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPreviewLanguage(language)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("onboarding_lang_${language.code}")
                    ) {
                        Text(
                            text = language.flag,
                            fontSize = 22.sp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.nativeName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = language.secondaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                maxLines = 1
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = AuraCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onConfirmLanguage(selectedLanguage)
                    animatedDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF8CD3F2),
                    contentColor = Color(0xFF06131C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("language_onboarding_continue_button")
            ) {
                Text(
                    text = stringResource(R.string.language_onboarding_continue),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Compact 2x2 instant-switch Language Selector inside Settings.
 */
@Composable
fun LanguageSettingsSection(
    activeLanguage: AppLanguage,
    accentColor: Color,
    onSelectLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rows = AppLanguage.entries.chunked(2)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.language_section_title),
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary
        )
        GlassSurface(
            shape = RoundedCornerShape(16.dp),
            containerColor = GlassFillLight,
            borderColor = accentColor.copy(alpha = 0.32f),
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeLanguage.flag} ${activeLanguage.nativeName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(R.string.language_section_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                }

                rows.forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        pair.forEach { lang ->
                            val selected = lang == activeLanguage
                            val chipShape = RoundedCornerShape(12.dp)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(chipShape)
                                    .background(
                                        if (selected) Color(0xFF8CD3F2)
                                        else Color.White.copy(alpha = 0.07f)
                                    )
                                    .border(
                                        width = if (selected) 1.dp else 0.75.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.65f) else GlassBorderSubtle,
                                        shape = chipShape
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectLanguage(lang)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("settings_lang_${lang.code}")
                            ) {
                                Text(text = lang.flag, fontSize = 15.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color(0xFF06131C) else Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
