package com.example.ui.components

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class SplashPhase {
    BRAND_REVEAL,
    LOADING_PREVIEW,
    READY_TO_ENTER
}

/**
 * Pure-JVM testable controller governing RK DaVinci startup splash timing.
 * Never uses an unnecessary fixed long delay, fake loading percentage, or infinite wait:
 * - Transitions as soon as minimal Phase A initialization completes (after the brief 450ms reveal).
 * - If local initialization takes longer than 950ms, shows the live loading preview.
 * - Enforces a strict [MAX_SPLASH_WATCHDOG_MS] hard ceiling so an optional or stalled task
 *   can NEVER trap the user on the splash screen.
 */
object SplashLaunchController {
    const val MIN_BRAND_REVEAL_MS = 450L
    const val SLOW_INIT_PREVIEW_THRESHOLD_MS = 950L
    const val MAX_SPLASH_WATCHDOG_MS = 2_200L

    fun evaluatePhase(
        isAppInitialized: Boolean,
        elapsedMs: Long
    ): SplashPhase {
        if (elapsedMs >= MAX_SPLASH_WATCHDOG_MS) {
            return SplashPhase.READY_TO_ENTER
        }
        if (isAppInitialized && elapsedMs >= MIN_BRAND_REVEAL_MS) {
            return SplashPhase.READY_TO_ENTER
        }
        if (!isAppInitialized && elapsedMs >= SLOW_INIT_PREVIEW_THRESHOLD_MS) {
            return SplashPhase.LOADING_PREVIEW
        }
        return SplashPhase.BRAND_REVEAL
    }
}

enum class LoadingPreviewKind(val label: String) {
    EFFECT_COMPARE("Before / After Color & FX"),
    TRANSITION_DEMO("Live Clip Transition"),
    TEMPLATE_REEL("Multi-Track Template Preview"),
    FOOTAGE_PLAYBACK("Studio Footage Pipeline")
}

/**
 * Animated cinematic splash screen for RK DaVinci — Made by RKB.
 * Supports portrait & landscape layouts, optional silent-by-default sound,
 * and automatic live preview fallback if initialization takes longer than usual.
 */
@Composable
fun RkDaVinciSplashScreen(
    isAppInitialized: Boolean,
    appSoundsEnabled: Boolean,
    statusLabel: String = "Initializing studio engine...",
    onFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.74f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleLetterSpacing = remember { Animatable(6f) }
    val taglineAlpha = remember { Animatable(0f) }
    val sweepProgress = remember { Animatable(-0.4f) }

    var elapsedMs by remember { mutableLongStateOf(0L) }
    var phase by remember { mutableStateOf(SplashPhase.BRAND_REVEAL) }
    var exitDispatched by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "rk_splash_ambient")
    val ambientPulse by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ambient_pulse"
    )
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "particle_phase"
    )

    // Always read live parameter values inside the single launch coroutine to prevent stale-closure deadlocks!
    val latestInitialized by rememberUpdatedState(isAppInitialized)
    val latestOnFinished by rememberUpdatedState(onFinished)

    // Sequence: Logo reveal -> Neon sweep -> "RK DaVinci" -> "Made by RKB" (crisp ~450ms total)
    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
        }
        delay(90)
        launch {
            sweepProgress.animateTo(1.45f, tween(380, easing = FastOutSlowInEasing))
        }
        delay(70)
        launch {
            titleAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
        launch {
            titleLetterSpacing.animateTo(-0.4f, tween(260, easing = FastOutSlowInEasing))
        }
        delay(100)
        taglineAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
    }

    // Tasteful soft studio tone ONLY if user explicitly enabled app sounds (default silent)
    LaunchedEffect(appSoundsEnabled) {
        if (appSoundsEnabled) {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 26)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                delay(140)
                toneGen.release()
            }
        }
    }

    // Track real monotonic elapsed time against LIVE initialization readiness + watchdog ceiling
    LaunchedEffect(Unit) {
        val startNs = System.nanoTime()
        while (!exitDispatched) {
            val currentElapsed = (System.nanoTime() - startNs) / 1_000_000L
            elapsedMs = currentElapsed
            val nextPhase = SplashLaunchController.evaluatePhase(latestInitialized, currentElapsed)
            phase = nextPhase
            if (nextPhase == SplashPhase.READY_TO_ENTER) {
                exitDispatched = true
                latestOnFinished()
                break
            }
            delay(32L)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RkBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("rk_davinci_splash_screen")
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

        // Cinematic obsidian glow + light sweep + drifting embers canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * (if (isLandscape) 0.5f else 0.44f)
            val glowRadius = size.minDimension * 0.68f * ambientPulse

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        RkNeonRed.copy(alpha = 0.24f * ambientPulse),
                        RkDeepRedGlow.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = glowRadius.coerceAtLeast(1f)
                ),
                radius = glowRadius.coerceAtLeast(1f),
                center = Offset(cx, cy)
            )

            // Diagonal neon-red light sweep beam
            val sx = size.width * sweepProgress.value
            if (sweepProgress.value in -0.35f..1.35f) {
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, RkNeonRed.copy(alpha = 0.35f), Color.Transparent),
                        start = Offset(sx - 90f, 0f),
                        end = Offset(sx + 90f, size.height)
                    ),
                    start = Offset(sx - 60f, 0f),
                    end = Offset(sx + 120f, size.height),
                    strokeWidth = 72f
                )
            }

            // Subtle floating cinematic dust/ember particles
            for (i in 0 until 18) {
                val seed = i * 1.37f
                val px = ((sin(seed * 2.3f + particlePhase * 2f * PI.toFloat()) * 0.42f + 0.5f) * size.width)
                val py = ((1f - ((particlePhase + i * 0.073f) % 1f)) * size.height)
                val alpha = (0.14f + 0.24f * (0.5f + 0.5f * cos(seed + particlePhase * 6.28f))).coerceIn(0.08f, 0.42f)
                val radius = (1.5f + (i % 3) * 1.1f)
                drawCircle(
                    color = if (i % 3 == 0) RkNeonRed.copy(alpha = alpha) else RkSoftRed.copy(alpha = alpha * 0.7f),
                    radius = radius,
                    center = Offset(px, py)
                )
            }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SplashBrandBlock(
                    logoScale = logoScale.value,
                    logoAlpha = logoAlpha.value,
                    titleAlpha = titleAlpha.value,
                    titleLetterSpacing = titleLetterSpacing.value,
                    taglineAlpha = taglineAlpha.value,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                AnimatedVisibility(
                    visible = phase == SplashPhase.LOADING_PREVIEW,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiveLoadingPreviewViewport(
                            kind = LoadingPreviewKind.EFFECT_COMPARE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 360.dp)
                                .aspectRatio(16f / 9f)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = RkTextSecondary
                        )
                        LinearProgressIndicator(
                            color = RkNeonRed,
                            trackColor = RkPanel,
                            modifier = Modifier
                                .width(220.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                SplashBrandBlock(
                    logoScale = logoScale.value,
                    logoAlpha = logoAlpha.value,
                    titleAlpha = titleAlpha.value,
                    titleLetterSpacing = titleLetterSpacing.value,
                    taglineAlpha = taglineAlpha.value,
                    compact = false
                )

                AnimatedVisibility(
                    visible = phase == SplashPhase.LOADING_PREVIEW,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(200))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(top = 28.dp)
                            .widthIn(max = 340.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiveLoadingPreviewViewport(
                            kind = LoadingPreviewKind.EFFECT_COMPARE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = RkTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        LinearProgressIndicator(
                            color = RkNeonRed,
                            trackColor = RkPanel,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashBrandBlock(
    logoScale: Float,
    logoAlpha: Float,
    titleAlpha: Float,
    titleLetterSpacing: Float,
    taglineAlpha: Float,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .scale(logoScale)
                .alpha(logoAlpha),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 86.dp else 108.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(RkDeepRedGlow.copy(alpha = 0.72f), RkPanel.copy(alpha = 0.85f))
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(RkNeonRed, RkSoftRed.copy(alpha = 0.4f), RkPrimaryRed)),
                        shape = RoundedCornerShape(26.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                RKeidtLogoMark(size = if (compact) 58.dp else 72.dp)
            }
        }

        Spacer(Modifier.height(if (compact) 14.dp else 22.dp))

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = RkNeonRed, fontWeight = FontWeight.ExtraBold)) {
                    append("RK")
                }
                withStyle(SpanStyle(color = RkTextPrimary, fontWeight = FontWeight.Bold)) {
                    append(" DaVinci")
                }
            },
            fontFamily = SpaceGroteskFontFamily,
            fontSize = if (compact) 30.sp else 36.sp,
            letterSpacing = titleLetterSpacing.sp,
            modifier = Modifier
                .alpha(titleAlpha)
                .testTag("splash_brand_title")
        )

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.alpha(taglineAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(1.dp)
                    .background(RkNeonRed.copy(alpha = 0.7f))
            )
            Text(
                text = "Made by RKB",
                style = MaterialTheme.typography.labelLarge,
                color = RkSoftRed,
                letterSpacing = 1.8.sp,
                modifier = Modifier.testTag("splash_brand_tagline")
            )
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(1.dp)
                    .background(RkNeonRed.copy(alpha = 0.7f))
            )
        }
    }
}

/**
 * Reusable Cinematic Loading Overlay with genuine looping sample footage previews,
 * real progress reporting (never fake percentages), and cancellation support.
 */
@Composable
fun CinematicLoadingOverlay(
    visible: Boolean,
    title: String,
    subtitle: String,
    progress: Float? = null, // Null = genuine indeterminate progress; 0f..1f = real measured progress
    previewKind: LoadingPreviewKind = LoadingPreviewKind.EFFECT_COMPARE,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RkBackground.copy(alpha = 0.90f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp)
                .testTag("cinematic_loading_overlay"),
            contentAlignment = Alignment.Center
        ) {
            NeonGlassPanel(
                glowActive = true,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RKeidtWordmark(logoSize = 22.dp, fontSizeSp = 15f)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RkDeepRedGlow.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = previewKind.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = RkSoftRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Live bundled footage demonstration preview
                    LiveLoadingPreviewViewport(
                        kind = previewKind,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = RkTextPrimary
                            )
                            if (progress != null) {
                                val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = RkNeonRed
                                )
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                    }

                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = RkNeonRed,
                            trackColor = RkBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = RkNeonRed,
                            trackColor = RkBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                    }

                    if (onCancel != null) {
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, RkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RkTextPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("loading_cancel_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Actual live looping preview viewport rendered from bundled real cinema sample footage
 * (Tokyo Neon Street, Studio Portrait, Golden Coastline).
 */
@Composable
fun LiveLoadingPreviewViewport(
    kind: LoadingPreviewKind,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "live_loading_preview")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "preview_loop"
    )

    val cinemaGradeMatrix = remember {
        ColorMatrix(
            floatArrayOf(
                1.18f, 0.04f, -0.05f, 0f, 6f,
                -0.02f, 1.06f, 0.04f, 0f, -2f,
                -0.06f, 0.08f, 1.22f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(RkBackground)
            .border(1.dp, RkNeonRed.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clipToBounds()
    ) {
        when (kind) {
            LoadingPreviewKind.EFFECT_COMPARE -> {
                val split = 0.15f + 0.70f * (0.5f + 0.5f * sin(phase * 2f * PI.toFloat() - PI.toFloat() / 2f))
                // Original footage
                Image(
                    painter = painterResource(id = R.drawable.img_sample_cinema_street),
                    contentDescription = "Original studio footage",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Graded & glowing half clipped cleanly to split line
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(split)
                        .clipToBounds()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_sample_cinema_street),
                        contentDescription = "Graded studio footage",
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.colorMatrix(cinemaGradeMatrix),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Crimson split indicator line
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * split
                    drawLine(RkNeonRed, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PreviewCornerTag("AFTER • CINEMA GRADE")
                    PreviewCornerTag("BEFORE • RAW")
                }
            }

            LoadingPreviewKind.TRANSITION_DEMO -> {
                // Smooth two-clip transition loop (Tokyo Street -> Golden Coast)
                val t = ((phase - 0.35f) / 0.30f).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                val zoomA = 1f + eased * 0.28f
                val zoomB = 1.25f - eased * 0.25f
                Image(
                    painter = painterResource(id = R.drawable.img_sample_cinema_street),
                    contentDescription = "Clip A",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomA
                            scaleY = zoomA
                            alpha = 1f - eased
                        }
                )
                Image(
                    painter = painterResource(id = R.drawable.img_sample_sunset_coast),
                    contentDescription = "Clip B",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomB
                            scaleY = zoomB
                            alpha = eased
                        }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    PreviewCornerTag("SMOOTH ZOOM TRANSITION")
                }
            }

            LoadingPreviewKind.TEMPLATE_REEL -> {
                val sceneIdx = (phase * 3f).toInt().coerceIn(0, 2)
                val res = when (sceneIdx) {
                    0 -> R.drawable.img_sample_cinema_street
                    1 -> R.drawable.img_sample_portrait_studio
                    else -> R.drawable.img_sample_sunset_coast
                }
                val slotLabel = when (sceneIdx) {
                    0 -> "SLOT 1 • INTRO SCENE"
                    1 -> "SLOT 2 • HERO PORTRAIT"
                    else -> "SLOT 3 • FINALE AERIAL"
                }
                val scale = 1.0f + ((phase * 3f) % 1f) * 0.08f
                Image(
                    painter = painterResource(id = res),
                    contentDescription = slotLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, RkBackground.copy(alpha = 0.72f)))
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "RK DAVINCI STUDIO TEMPLATE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = RkTextPrimary,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = slotLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = RkSoftRed
                    )
                }
            }

            LoadingPreviewKind.FOOTAGE_PLAYBACK -> {
                val pan = (phase - 0.5f) * 28f
                Image(
                    painter = painterResource(id = R.drawable.img_sample_portrait_studio),
                    contentDescription = "Studio portrait playback",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            translationX = pan
                        }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    PreviewCornerTag("GPU PIPELINE • LIVE PREVIEW")
                }
            }
        }
    }
}

@Composable
private fun PreviewCornerTag(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = RkBackground.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, RkBorder)
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            color = RkTextPrimary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}
