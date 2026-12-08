package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RKeidtLogoMark
import com.example.ui.components.RKeidtWordmark
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkError
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkWarning

@Composable
fun AuthScreen(
    isOnline: Boolean = true,
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(isOnline) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isOnline) {
        if (!isOnline) {
            isCheckingSession = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            }
        )
    }

    val startGoogleSignIn: () -> Unit = {
        errorMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onAuthCancelled = {
                isLoading = false
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RkBackground)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(RkDeepRedGlow.copy(alpha = 0.65f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.16f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.5f, size.height * 0.16f)
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        val isLandscapeSplit = maxWidth >= 640.dp && maxWidth > maxHeight

        if (isLandscapeSplit) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pane: Brand identity & capabilities
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
                ) {
                    RKeidtLogoMark(size = 66.dp)
                    RKeidtWordmark(logoSize = 22.dp, fontSizeSp = 28f, showAttribution = true)
                    Text(
                        text = "Pro Mobile Video Editing • Fusion Nodes • Color Grading • AI Studio",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RkTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    StudioHighlightsCard()
                }

                // Right Pane: Auth options (Continue with Google + Continue as Guest)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
                ) {
                    AuthActionsPanel(
                        isOnline = isOnline,
                        isLoading = isLoading,
                        isCheckingSession = isCheckingSession,
                        errorMessage = errorMessage,
                        onGoogleClick = startGoogleSignIn,
                        onGuestClick = onContinueAsGuest
                    )
                }
            }
        } else {
            // Portrait / Compact layout — scrollable to support all screen sizes & font scales
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RKeidtLogoMark(size = 76.dp)
                RKeidtWordmark(logoSize = 24.dp, fontSizeSp = 30f, showAttribution = true)

                Text(
                    text = "Pro Mobile Video Editing • Fusion Nodes • Color Grading • AI Studio",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RkTextSecondary,
                    textAlign = TextAlign.Center
                )

                StudioHighlightsCard()

                AuthActionsPanel(
                    isOnline = isOnline,
                    isLoading = isLoading,
                    isCheckingSession = isCheckingSession,
                    errorMessage = errorMessage,
                    onGoogleClick = startGoogleSignIn,
                    onGuestClick = onContinueAsGuest
                )
            }
        }
    }
}

@Composable
private fun StudioHighlightsCard() {
    NeonGlassPanel(glowActive = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FeatureRow(
                Icons.Filled.MovieCreation,
                "Multitrack Edit & Real Media3 Export",
                "4K H.264/H.265 hardware rendering — works 100% locally"
            )
            FeatureRow(
                Icons.Filled.Tune,
                "Fusion Nodes & Color Wheels",
                "Lift/Gamma/Gain, .cube LUTs & live RGB scopes"
            )
            FeatureRow(
                Icons.Filled.AutoAwesome,
                "Gemini AI Studio & On-Device DSP",
                "Auto captions, AI visuals, beat sync & voice EQ"
            )
            FeatureRow(
                Icons.Filled.CloudDone,
                "Optional Google Cloud Backup",
                "Sign in anytime to sync projects across devices"
            )
        }
    }
}

@Composable
private fun AuthActionsPanel(
    isOnline: Boolean,
    isLoading: Boolean,
    isCheckingSession: Boolean,
    errorMessage: String?,
    onGoogleClick: () -> Unit,
    onGuestClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isOnline) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkWarning.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.WifiOff,
                        contentDescription = null,
                        tint = RkWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "No internet connection — tap Continue as Guest to edit and export locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextPrimary
                    )
                }
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkError.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, RkError.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = RkSoftRed,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Primary Option 1: Continue with Google
        Button(
            onClick = onGoogleClick,
            enabled = !isLoading && !isCheckingSession && isOnline,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = RkPrimaryRed,
                contentColor = RkTextPrimary,
                disabledContainerColor = RkPanelElevated,
                disabledContentColor = RkTextSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("google_sign_in_button")
        ) {
            if (isLoading || isCheckingSession) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = RkTextPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (isCheckingSession) "Checking Google Session..." else "Signing in...",
                    style = MaterialTheme.typography.titleSmall
                )
            } else {
                Icon(
                    Icons.Filled.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.auth_continue_google),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = RkBorder)
            Text(
                text = "OR",
                style = MaterialTheme.typography.labelSmall,
                color = RkTextSecondary
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = RkBorder)
        }

        // Prominent Option 2: Continue as Guest (always tappable immediately, even offline)
        OutlinedButton(
            onClick = onGuestClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, RkNeonRed.copy(alpha = 0.85f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = RkPanelElevated.copy(alpha = 0.92f),
                contentColor = RkTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("continue_as_guest_button")
        ) {
            Icon(
                Icons.Filled.PersonOutline,
                contentDescription = stringResource(R.string.cd_guest_icon),
                tint = RkNeonRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.auth_continue_guest),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = RkTextPrimary
            )
        }

        Text(
            text = stringResource(R.string.auth_guest_note),
            style = MaterialTheme.typography.labelMedium,
            color = RkSoftRed,
            textAlign = TextAlign.Center
        )

        // Local-storage clarity notice for Guest projects
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RkPanel.copy(alpha = 0.75f),
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = RkTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.auth_guest_local_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = RkTextSecondary
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(RkDeepRedGlow.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(19.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
        }
    }
}
