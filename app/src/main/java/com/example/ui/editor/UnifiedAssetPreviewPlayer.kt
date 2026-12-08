package com.example.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.media.BundledSampleScene
import com.example.media.ColorAndScopeEngine
import com.example.media.EffectDefinition
import com.example.media.EffectRenderKernel
import com.example.media.EffectsRegistry
import com.example.media.EvaluatedFusionResult
import com.example.media.EvaluatedTransitionFrame
import com.example.media.PreviewCacheManager
import com.example.media.StudioTemplateDefinition
import com.example.media.TransitionDefinition
import com.example.media.TransitionsRegistry
import com.example.model.AppliedEffectInstance
import com.example.model.ColorGradeState
import com.example.model.TransitionDirection
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

sealed interface AssetPreviewTarget {
    data class Effect(
        val definition: EffectDefinition,
        val intensity: Float = definition.defaultIntensity,
        val param1: Float = 0.5f,
        val param2: Float = 0.5f,
        val param3: Float = 0.5f
    ) : AssetPreviewTarget

    data class Transition(
        val definition: TransitionDefinition,
        val durationMs: Long = definition.defaultDurationMs,
        val direction: TransitionDirection = definition.defaultDirection,
        val intensity: Float = 1f
    ) : AssetPreviewTarget

    data class Template(
        val definition: StudioTemplateDefinition
    ) : AssetPreviewTarget
}

/**
 * Downsampled cached sample thumbnail used in Effects, Transitions, and Templates cards.
 * Uses PreviewCacheManager's bounded LRU cache and avoids decoding full-size bitmaps in scrolling lists.
 */
@Composable
fun AssetSampleThumbnail(
    sampleSceneKey: String,
    accentArgb: Long,
    effectDefinition: EffectDefinition? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scene = remember(sampleSceneKey) { BundledSampleScene.fromKey(sampleSceneKey) }
    var bitmap by remember(scene) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(scene) {
        bitmap = PreviewCacheManager.loadSampleBitmap(context, scene, maxWidthPx = 220)
    }

    val colorFilter = remember(effectDefinition) {
        effectDefinition?.let { def ->
            val inst = AppliedEffectInstance(
                effectId = def.id,
                name = def.name,
                category = def.category.name,
                intensity = def.defaultIntensity
            )
            val matrix = ColorAndScopeEngine.buildAndroidColorMatrix(
                grade = ColorGradeState(),
                activeEffects = listOf(inst)
            )
            ColorFilter.colorMatrix(ColorMatrix(matrix.array))
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(accentArgb).copy(alpha = 0.35f), RkBackground)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(accentArgb).copy(alpha = 0.55f), RkPanelElevated)
                        )
                    )
            )
        }
    }
}

/**
 * Unified, reusable RK DaVinci Asset Preview Player for Effects, Transitions, and Templates.
 * - Real bundled cinema footage (with scene switcher)
 * - Tap to play/pause, seamless looping, real-time evaluation
 * - Interactive Before/After split-screen divider for Effects
 * - Two-clip Clip A -> Clip B live playback for Transitions
 * - Multi-slot animated timeline sequence for Templates
 * - Full-screen modal support (portrait & landscape)
 */
@Composable
fun UnifiedAssetPreviewPlayer(
    target: AssetPreviewTarget,
    modifier: Modifier = Modifier,
    allowFullScreen: Boolean = true,
    initialScene: BundledSampleScene? = null,
    onRequestFullScreen: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val defaultScene = remember(target, initialScene) {
        initialScene ?: when (target) {
            is AssetPreviewTarget.Effect -> BundledSampleScene.fromKey(target.definition.sampleSceneKey)
            is AssetPreviewTarget.Transition -> BundledSampleScene.CINEMA_STREET
            is AssetPreviewTarget.Template -> BundledSampleScene.fromKey(target.definition.sampleSceneKey)
        }
    }
    var activeScene by remember(target) { mutableStateOf(defaultScene) }
    var isPlaying by remember { mutableStateOf(true) }
    var compareBeforeAfter by remember(target) { mutableStateOf(target is AssetPreviewTarget.Effect) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var progress by remember(target) { mutableFloatStateOf(0f) }

    var primaryBitmap by remember(activeScene) { mutableStateOf<Bitmap?>(null) }
    var secondaryBitmap by remember(activeScene) { mutableStateOf<Bitmap?>(null) }
    var thirdBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingBitmaps by remember(activeScene) { mutableStateOf(true) }
    var loadFailed by remember(activeScene) { mutableStateOf(false) }

    val secondaryScene = remember(activeScene) {
        when (activeScene) {
            BundledSampleScene.CINEMA_STREET -> BundledSampleScene.SUNSET_COAST
            BundledSampleScene.PORTRAIT_STUDIO -> BundledSampleScene.CINEMA_STREET
            BundledSampleScene.SUNSET_COAST -> BundledSampleScene.PORTRAIT_STUDIO
        }
    }

    LaunchedEffect(activeScene) {
        isLoadingBitmaps = true
        loadFailed = false
        val p = PreviewCacheManager.loadSampleBitmap(context, activeScene, maxWidthPx = 640)
        val s = PreviewCacheManager.loadSampleBitmap(context, secondaryScene, maxWidthPx = 640)
        val t = PreviewCacheManager.loadSampleBitmap(context, BundledSampleScene.PORTRAIT_STUDIO, maxWidthPx = 640)
        primaryBitmap = p
        secondaryBitmap = s
        thirdBitmap = t
        loadFailed = (p == null)
        isLoadingBitmaps = false
    }

    // Loop clock (~30fps smooth lightweight preview loop)
    val loopDurationMs = remember(target) {
        when (target) {
            is AssetPreviewTarget.Effect -> 3200L
            is AssetPreviewTarget.Transition -> (target.durationMs + 1300L).coerceIn(1400L, 4000L)
            is AssetPreviewTarget.Template -> (target.definition.durationSec * 1000L).coerceIn(3000L, 10000L)
        }
    }

    LaunchedEffect(isPlaying, loopDurationMs) {
        if (!isPlaying) return@LaunchedEffect
        val stepMs = 33L
        while (isPlaying) {
            delay(stepMs)
            progress = (progress + stepMs.toFloat() / loopDurationMs.toFloat()) % 1f
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isPlaying = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(RkBackground)
                .clickable { isPlaying = !isPlaying }
                .testTag("unified_asset_preview_viewport")
        ) {
            when {
                isLoadingBitmaps -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(color = RkNeonRed, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                            Text("Loading cinema preview...", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                        }
                    }
                }

                loadFailed || primaryBitmap == null -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Preview footage unavailable. You can still apply this asset directly to your timeline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    val bmpA = primaryBitmap!!
                    val bmpB = secondaryBitmap ?: bmpA
                    val bmpC = thirdBitmap ?: bmpA

                    when (target) {
                        is AssetPreviewTarget.Effect -> {
                            EffectPreviewCanvas(
                                bitmap = bmpA,
                                target = target,
                                timeProgress = progress,
                                compareSplit = compareBeforeAfter,
                                splitFraction = splitFraction,
                                onSplitDrag = { splitFraction = it }
                            )
                        }

                        is AssetPreviewTarget.Transition -> {
                            TransitionPreviewCanvas(
                                clipABitmap = bmpA,
                                clipBBitmap = bmpB,
                                target = target,
                                loopProgress = progress
                            )
                        }

                        is AssetPreviewTarget.Template -> {
                            TemplatePreviewCanvas(
                                bitmaps = listOf(bmpA, bmpB, bmpC),
                                target = target,
                                loopProgress = progress
                            )
                        }
                    }
                }
            }

            // Top-left status badge
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RkBackground.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                val badge = when (target) {
                    is AssetPreviewTarget.Effect -> if (compareBeforeAfter) "BEFORE / AFTER" else "EFFECT LIVE"
                    is AssetPreviewTarget.Transition -> "CLIP A → CLIP B"
                    is AssetPreviewTarget.Template -> "${target.definition.mediaSlots.size} SLOTS • ${target.definition.aspectRatio.label}"
                }
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = RkTextPrimary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            // Top-right action buttons (Before/After toggle & Fullscreen)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (target is AssetPreviewTarget.Effect) {
                    Surface(
                        onClick = { compareBeforeAfter = !compareBeforeAfter },
                        shape = CircleShape,
                        color = if (compareBeforeAfter) RkPrimaryRed else RkBackground.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, if (compareBeforeAfter) RkNeonRed else RkBorder),
                        modifier = Modifier.size(30.dp).testTag("preview_before_after_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Compare,
                                contentDescription = "Toggle Before and After",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (allowFullScreen && onRequestFullScreen != null) {
                    Surface(
                        onClick = onRequestFullScreen,
                        shape = CircleShape,
                        color = RkBackground.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier.size(30.dp).testTag("preview_fullscreen_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Fullscreen,
                                contentDescription = "Full-Screen Preview",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Center paused badge
            if (!isPlaying) {
                Surface(
                    shape = CircleShape,
                    color = RkBackground.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, RkNeonRed),
                    modifier = Modifier.align(Alignment.Center).size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Resume Preview",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Bottom progress strip
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = RkNeonRed,
                trackColor = RkBackground.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        // Compact playback & footage switcher controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier.size(32.dp).testTag("preview_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = RkNeonRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { progress = 0f; isPlaying = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay,
                        contentDescription = "Replay",
                        tint = RkTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BundledSampleScene.entries.forEach { scene ->
                    val selected = activeScene == scene
                    Surface(
                        onClick = { activeScene = scene },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) RkDeepRedGlow else RkPanelElevated,
                        border = BorderStroke(1.dp, if (selected) RkNeonRed else RkBorder)
                    ) {
                        Text(
                            text = scene.label.substringBefore(' '),
                            fontSize = 10.sp,
                            color = if (selected) RkTextPrimary else RkTextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectPreviewCanvas(
    bitmap: Bitmap,
    target: AssetPreviewTarget.Effect,
    timeProgress: Float,
    compareSplit: Boolean,
    splitFraction: Float,
    onSplitDrag: (Float) -> Unit
) {
    val instance = remember(target) {
        AppliedEffectInstance(
            effectId = target.definition.id,
            name = target.definition.name,
            category = target.definition.category.name,
            intensity = target.intensity,
            param1 = target.param1,
            param2 = target.param2,
            param3 = target.param3
        )
    }
    val colorFilter = remember(instance) {
        val m = ColorAndScopeEngine.buildAndroidColorMatrix(
            grade = ColorGradeState(),
            activeEffects = listOf(instance)
        )
        ColorFilter.colorMatrix(ColorMatrix(m.array))
    }

    val blurDp = remember(target.definition.kernel, target.intensity) {
        when (target.definition.kernel) {
            EffectRenderKernel.GAUSSIAN_BLUR,
            EffectRenderKernel.LENS_BLUR,
            EffectRenderKernel.MOTION_BLUR,
            EffectRenderKernel.RADIAL_BLUR,
            EffectRenderKernel.DIRECTIONAL_BLUR,
            EffectRenderKernel.ZOOM_BLUR,
            EffectRenderKernel.CINEMATIC_BLUR -> (target.intensity * 8f).dp
            EffectRenderKernel.BEAUTY_SMOOTH -> (target.intensity * 2.5f).dp
            else -> 0.dp
        }
    }

    val (shakeX, shakeY, shakeRot) = remember(target.definition.kernel, target.intensity, timeProgress) {
        val t = timeProgress * 6.283f
        val k = target.intensity
        when (target.definition.kernel) {
            EffectRenderKernel.CAMERA_SHAKE -> Triple(sin(t * 5f) * 9f * k, cos(t * 4f) * 6f * k, sin(t * 3f) * 1.8f * k)
            EffectRenderKernel.HANDHELD_SHAKE -> Triple(sin(t * 1.5f) * 4f * k, cos(t * 1.2f) * 3f * k, sin(t) * 0.7f * k)
            EffectRenderKernel.IMPACT_SHAKE -> Triple(sin(t * 9f) * 14f * k, cos(t * 8f) * 10f * k, sin(t * 7f) * 3f * k)
            else -> Triple(0f, 0f, 0f)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(
                if (compareSplit) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val next = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                            onSplitDrag(next)
                        }
                    }
                } else Modifier
            )
    ) {
        val fullWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }

        // AFTER (Processed full frame)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = shakeX
                    translationY = shakeY
                    rotationZ = shakeRot
                    val zoomPad = if (shakeX != 0f || shakeY != 0f) 1.07f else 1f
                    scaleX = zoomPad
                    scaleY = zoomPad
                }
        ) {
            Image(
                bitmap = imgBmp,
                contentDescription = target.definition.name,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier)
            )
            StackedEffectsVisualOverlay(
                effects = listOf(instance),
                fusion = EvaluatedFusionResult(),
                transitionEval = EvaluatedTransitionFrame(),
                effectiveGrade = ColorGradeState()
            )
        }

        // BEFORE (Original left side clipped when Before/After split is active)
        if (compareSplit) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(splitFraction)
                    .clipToBounds()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height) {
                        drawImage(
                            image = imgBmp,
                            dstSize = androidx.compose.ui.unit.IntSize(fullWidthPx.toInt(), size.height.toInt())
                        )
                    }
                }
            }

            // Draggable split divider line
            Canvas(modifier = Modifier.fillMaxSize()) {
                val x = size.width * splitFraction
                drawLine(
                    color = RkNeonRed,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 3f
                )
                drawCircle(
                    color = RkPrimaryRed,
                    radius = 12f,
                    center = Offset(x, size.height / 2f)
                )
                drawCircle(
                    color = Color.White,
                    radius = 5f,
                    center = Offset(x, size.height / 2f)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = RkBackground.copy(alpha = 0.72f)) {
                    Text("BEFORE", fontSize = 9.sp, color = RkTextSecondary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Surface(shape = RoundedCornerShape(6.dp), color = RkDeepRedGlow.copy(alpha = 0.85f)) {
                    Text("AFTER", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun TransitionPreviewCanvas(
    clipABitmap: Bitmap,
    clipBBitmap: Bitmap,
    target: AssetPreviewTarget.Transition,
    loopProgress: Float
) {
    // Timeline of loop: 0.0..0.28 Clip A steady -> 0.28..0.72 active transition -> 0.72..1.0 Clip B steady
    val transP = when {
        loopProgress < 0.28f -> 0f
        loopProgress > 0.72f -> 1f
        else -> (loopProgress - 0.28f) / 0.44f
    }

    val eval = remember(target, transP) {
        TransitionsRegistry.evaluateFrame(
            definition = target.definition,
            progress = transP,
            direction = target.direction,
            intensity = target.intensity
        )
    }

    val bmpA = remember(clipABitmap) { clipABitmap.asImageBitmap() }
    val bmpB = remember(clipBBitmap) { clipBBitmap.asImageBitmap() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Outgoing Clip A underneath
        Image(
            bitmap = bmpA,
            contentDescription = "Clip A",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Incoming Clip B driven by real EvaluatedTransitionFrame
        if (transP > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = eval.scaleX
                        scaleY = eval.scaleY
                        translationX = eval.translateXFrac * widthPx + eval.glitchShiftPx
                        translationY = eval.translateYFrac * heightPx
                        rotationZ = eval.rotationDeg
                        rotationY = eval.rotationYDeg
                        alpha = eval.alpha.coerceIn(0f, 1f)
                        cameraDistance = 12f * density
                    }
                    .then(if (eval.blurDp > 0.5f) Modifier.blur(eval.blurDp.coerceAtMost(14f).dp) else Modifier)
            ) {
                val clipWidthFrac = eval.wipeRevealFraction.coerceIn(0.01f, 1f)
                val radialFrac = eval.radialRevealFraction.coerceIn(0.01f, 1f)
                if (clipWidthFrac < 0.99f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(clipWidthFrac)
                            .clipToBounds()
                    ) {
                        Image(
                            bitmap = bmpB,
                            contentDescription = "Clip B",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (radialFrac < 0.99f) {
                    Image(
                        bitmap = bmpB,
                        contentDescription = "Clip B",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = radialFrac
                                scaleY = radialFrac
                            }
                            .clip(CircleShape)
                    )
                } else {
                    Image(
                        bitmap = bmpB,
                        contentDescription = "Clip B",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (eval.flashWhiteAlpha > 0.02f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = eval.flashWhiteAlpha)))
        }
        if (eval.dipBlackAlpha > 0.02f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = eval.dipBlackAlpha)))
        }
        if (eval.warmLeakAlpha > 0.02f) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF6D00).copy(alpha = eval.warmLeakAlpha * 0.8f),
                            Color(0xFFFF102A).copy(alpha = eval.warmLeakAlpha * 0.5f),
                            Color.Transparent
                        )
                    )
                )
            )
        }

        // Clip phase label
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = RkBackground.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
        ) {
            val label = when {
                transP <= 0.01f -> "CLIP A"
                transP >= 0.99f -> "CLIP B"
                else -> "${target.definition.name.uppercase()} ${(transP * 100).toInt()}%"
            }
            Text(
                text = label,
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkSoftRed,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun TemplatePreviewCanvas(
    bitmaps: List<Bitmap>,
    target: AssetPreviewTarget.Template,
    loopProgress: Float
) {
    val tpl = target.definition
    val slotCount = tpl.mediaSlots.size.coerceAtLeast(1)
    val scaled = loopProgress * slotCount
    val slotIndex = scaled.toInt().coerceIn(0, slotCount - 1)
    val slotLocalP = scaled - slotIndex
    val activeSlot = tpl.mediaSlots[slotIndex]
    val prevBmp = bitmaps[(slotIndex - 1 + bitmaps.size) % bitmaps.size]
    val curBmp = bitmaps[slotIndex % bitmaps.size]

    val transP = if (slotIndex == 0 && slotLocalP < 0.25f) {
        (slotLocalP / 0.25f).coerceIn(0f, 1f)
    } else if (slotLocalP < 0.30f) {
        (slotLocalP / 0.30f).coerceIn(0f, 1f)
    } else 1f

    val eval = remember(tpl.transitionId, transP) {
        TransitionsRegistry.evaluateFrame(
            definition = TransitionsRegistry.findById(tpl.transitionId),
            progress = transP,
            direction = TransitionDirection.LEFT,
            intensity = 1f
        )
    }

    val appliedEffects = remember(tpl.effectIds) {
        tpl.effectIds.mapNotNull { id ->
            EffectsRegistry.findById(id)?.let { def ->
                AppliedEffectInstance(
                    effectId = def.id,
                    name = def.name,
                    category = def.category.name,
                    intensity = def.defaultIntensity
                )
            }
        }
    }
    val colorFilter = remember(appliedEffects) {
        val m = ColorAndScopeEngine.buildAndroidColorMatrix(
            grade = ColorGradeState(contrast = 1.08f, saturation = 1.12f),
            activeEffects = appliedEffects
        )
        ColorFilter.colorMatrix(ColorMatrix(m.array))
    }

    val totalMs = (tpl.durationSec * 1000L).coerceAtLeast(3000L)
    val currentMs = (loopProgress * totalMs).toLong()
    val visibleText = tpl.textOverlays.firstOrNull { currentMs in it.startMs..(it.startMs + it.durationMs) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Image(
            bitmap = prevBmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize()
        )
        Image(
            bitmap = curBmp.asImageBitmap(),
            contentDescription = activeSlot.label,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = eval.scaleX * (1f + slotLocalP * 0.04f)
                    scaleY = eval.scaleY * (1f + slotLocalP * 0.04f)
                    translationX = eval.translateXFrac * widthPx
                    translationY = eval.translateYFrac * heightPx
                    rotationZ = eval.rotationDeg
                    alpha = eval.alpha.coerceIn(0f, 1f)
                }
        )
        StackedEffectsVisualOverlay(
            effects = appliedEffects,
            fusion = EvaluatedFusionResult(),
            transitionEval = eval,
            effectiveGrade = ColorGradeState(contrast = 1.08f, saturation = 1.12f)
        )

        if (visibleText != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.52f),
                    border = BorderStroke(1.dp, Color(tpl.accentArgb).copy(alpha = 0.65f))
                ) {
                    Text(
                        text = visibleText.defaultText,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        letterSpacing = 1.2.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Active slot indicator
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = RkBackground.copy(alpha = 0.74f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "SLOT ${slotIndex + 1}/$slotCount • ${activeSlot.label}",
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextPrimary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Full-Screen Preview Modal supporting both portrait & landscape viewing for any Effect,
 * Transition, or Template.
 */
@Composable
fun FullScreenAssetPreviewDialog(
    target: AssetPreviewTarget,
    title: String,
    subtitle: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RkBackground,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("fullscreen_asset_preview_dialog")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                val isLandscape = maxWidth > maxHeight
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1.45f)) {
                            UnifiedAssetPreviewPlayer(
                                target = target,
                                allowFullScreen = false
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RkTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close Full-Screen Preview", tint = RkTextSecondary)
                                }
                            }
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                onClick = {
                                    onPrimaryAction()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = RkPrimaryRed,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    primaryActionLabel,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                            if (secondaryActionLabel != null && onSecondaryAction != null) {
                                Surface(
                                    onClick = {
                                        onSecondaryAction()
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = RkPanel,
                                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        secondaryActionLabel,
                                        color = RkTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 11.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RkTextPrimary
                                )
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Close Full-Screen Preview", tint = RkTextSecondary)
                            }
                        }

                        UnifiedAssetPreviewPlayer(
                            target = target,
                            allowFullScreen = false
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = {
                                    onPrimaryAction()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = RkPrimaryRed,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    primaryActionLabel,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 13.dp)
                                )
                            }
                            if (secondaryActionLabel != null && onSecondaryAction != null) {
                                Surface(
                                    onClick = {
                                        onSecondaryAction()
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = RkPanel,
                                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        secondaryActionLabel,
                                        color = RkTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
