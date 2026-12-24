package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.model.AmbientPalette
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.FestiveSnowflakeClusterCanvas
import com.example.ui.components.GlassSurface
import com.example.ui.components.HandDrawnChristmasTreeCanvas
import com.example.ui.components.HandDrawnSnowflakeEmblem
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraChampagneDeep
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraGlacier
import com.example.ui.theme.AuraPineDeep
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase

@Composable
fun AuthScreen(
    hostContext: android.content.Context = LocalContext.current,
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val credentialManager = remember(hostContext) { CredentialManager.create(hostContext) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = hostContext,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlowBackground(
            palette = AmbientPalette(
                primary = AuraChampagneDeep,
                secondary = AuraPineDeep,
                tertiary = AuraCoral
            ),
            intensity = 1.1f
        )

        // Full-bleed Crystalline Snowflakes decorating the Auth Selection Stage
        FestiveSnowflakeClusterCanvas(
            modifier = Modifier.fillMaxSize(),
            animate = true,
            intensity = 0.85f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("auth_selection_card"),
                shape = RoundedCornerShape(32.dp),
                containerColor = GlassFillDark,
                borderColor = GlassBorderBright,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Winter Edition Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AuraChampagne.copy(alpha = 0.16f))
                            .border(0.85.dp, AuraChampagne.copy(alpha = 0.52f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        HandDrawnSnowflakeEmblem(
                            size = 14.dp,
                            tint = AuraChampagne,
                            animate = true
                        )
                        Text(
                            text = stringResource(R.string.auth_winter_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraChampagne,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Festive Centerpiece: Hand-Drawn Christmas Tree + Aura Emblem + Rotating Snowflake
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HandDrawnChristmasTreeCanvas(
                            modifier = Modifier
                                .size(width = 74.dp, height = 96.dp)
                                .testTag("auth_christmas_tree_canvas"),
                            animate = true,
                            showAuraHalo = true
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(86.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .border(1.5.dp, AuraChampagne.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_aura_launcher_art_1797306503917),
                                contentDescription = "AuraMusic emblem",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            AuraGlacier.copy(alpha = 0.24f),
                                            Color.Transparent
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            HandDrawnSnowflakeEmblem(
                                size = 48.dp,
                                tint = AuraGlacier,
                                animate = true,
                                modifier = Modifier.testTag("auth_snowflake_canvas")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displaySmall,
                        color = InkPrimary
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AuthFeaturePill(
                            icon = Icons.Default.Headphones,
                            iconTint = AuraChampagne,
                            text = stringResource(R.string.auth_feature_streaming)
                        )
                        AuthFeaturePill(
                            icon = Icons.Default.Mic,
                            iconTint = AuraCoral,
                            text = stringResource(R.string.auth_feature_karaoke)
                        )
                        AuthFeaturePill(
                            icon = Icons.Default.CloudSync,
                            iconTint = AuraGlacier,
                            text = stringResource(R.string.auth_feature_cloud)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Primary Google Sign-In CTA
                    Button(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = hostContext,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AuraChampagne,
                            contentColor = ObsidianBase,
                            disabledContainerColor = AuraChampagne.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = ObsidianBase,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.signing_in),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.sign_in_with_google),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Secondary Guest Mode CTA (Zero Firestore reads/writes when chosen)
                    Button(
                        onClick = onContinueAsGuest,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GlassFillLight,
                            contentColor = InkPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .border(1.dp, GlassBorderBright, RoundedCornerShape(18.dp))
                            .testTag("continue_as_guest_button")
                    ) {
                        Text(
                            text = stringResource(R.string.continue_as_guest),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.guest_mode_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AuraCoral.copy(alpha = 0.14f))
                                .border(0.9.dp, AuraCoral.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthFeaturePill(
    icon: ImageVector,
    iconTint: Color,
    text: String
) {
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        containerColor = GlassFillLight,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = InkPrimary
            )
        }
    }
}
