package com.example.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.EditorSettings
import com.example.data.preferences.GuestSessionPolicy
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.OnlineStatusBadge
import com.example.ui.components.RKeidtAdaptiveShell
import com.example.ui.components.RKeidtDestination
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkError
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkWarning
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.EditorViewModel

@Composable
fun AiStudioScreen(
    viewModel: EditorViewModel,
    settings: EditorSettings = EditorSettings(),
    isGuestSession: Boolean = false,
    isLinkingAccount: Boolean = false,
    onLinkGoogleAccount: () -> Unit = {},
    onNavigateBack: () -> Unit,
    onOpenActiveProjectInEditor: (String) -> Unit,
    onNavigateDestination: (RKeidtDestination) -> Unit = {}
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val aiTaskState by viewModel.aiTaskState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val guestRemainingQuota = GuestSessionPolicy.remainingDailyQuota(
        currentCount = settings.guestAiDailyCount,
        savedDay = settings.guestAiQuotaDay
    )

    var captionPrompt by remember { mutableStateOf("Energetic cinematic edit showcase with bold modern pacing") }
    var targetLanguage by remember { mutableStateOf("Spanish") }
    var imagePrompt by remember { mutableStateOf("Futuristic cyberpunk neon red studio backdrop, cinematic lighting, 8k") }
    var scriptPrompt by remember { mutableStateOf("A 3-scene creator intro highlighting pro mobile color grading and motion VFX") }
    var ttsText by remember { mutableStateOf("Welcome to RKeidt. Let's craft a cinematic cut in seconds.") }
    var objectToRemove by remember { mutableStateOf("distracting background lamp") }
    var reframeAspect by remember { mutableStateOf("9:16") }

    val isRunning = aiTaskState is AiTaskState.Running

    Scaffold(
        containerColor = RkBackground,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        RKeidtAdaptiveShell(
            currentDestination = RKeidtDestination.AI_STUDIO,
            onSelectDestination = onNavigateDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { contentModifier ->
            Column(modifier = contentModifier) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RkPanel.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("ai_studio_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = RkTextPrimary
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = RkNeonRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "AI Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RkTextPrimary
                            )
                        }
                        Text(
                            text = "Active Project: ${project.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RkTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OnlineStatusBadge(
                        isOnline = isOnline,
                        isSignedIn = !isGuestSession,
                        onClick = { if (isGuestSession) onLinkGoogleAccount() }
                    )
                    OutlinedButton(
                        onClick = { onOpenActiveProjectInEditor(project.id) },
                        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("ai_studio_open_editor_button")
                    ) {
                        Text("Timeline", color = RkSoftRed, fontSize = 12.sp)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isOnline) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RkPanel,
                            border = BorderStroke(1.dp, RkWarning.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_offline_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Filled.CloudOff, contentDescription = null, tint = RkWarning, modifier = Modifier.size(20.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Offline Mode Active", style = MaterialTheme.typography.titleSmall, color = RkWarning)
                                    Text(
                                        "Cloud Gemini tools (Auto Captions, Image Generation, Script to Video, Subtitle Translation, Object Removal, Auto Reframe) require an internet connection.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                    Text(
                                        "Available Offline: On-device Scene Cuts, Beat Sync PCM, Voice EQ, Denoise DSP, and Text-to-Speech WAV.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RkSuccess
                                    )
                                }
                            }
                        }
                    }
                }

                // Guest Cloud AI Quota & Abuse-Protection Notice
                if (isGuestSession && isOnline) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RkPanel,
                            border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_guest_quota_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Guest AI Quota: $guestRemainingQuota / ${GuestSessionPolicy.GUEST_DAILY_CLOUD_AI_LIMIT} Cloud runs left today",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RkTextPrimary
                                    )
                                    Text(
                                        text = "Cloud Gemini tools are App Check protected with daily guest quotas. On-device Scene Cuts, Beat Sync, Voice EQ, Denoise & TTS WAV are unlimited.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                }
                                OutlinedButton(
                                    onClick = onLinkGoogleAccount,
                                    enabled = !isLinkingAccount,
                                    border = BorderStroke(1.dp, RkNeonRed),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("ai_guest_link_google_button")
                                ) {
                                    Text(
                                        text = if (isLinkingAccount) "..." else "Sign In",
                                        color = RkSoftRed,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Live AI Execution Banner
                if (aiTaskState !is AiTaskState.Idle) {
                    item {
                        AiStatusBanner(
                            state = aiTaskState,
                            isGuestSession = isGuestSession,
                            onLinkGoogleAccount = onLinkGoogleAccount,
                            onDismiss = { viewModel.resetAiTaskState() },
                            onOpenTimeline = { onOpenActiveProjectInEditor(project.id) }
                        )
                    }
                }

                // 1. AI Auto Captions
                item {
                    AiToolCard(
                        icon = Icons.Filled.ClosedCaption,
                        title = "AI Auto Captions",
                        subtitle = "Generate timecoded subtitles directly onto your Text track."
                    ) {
                        OutlinedTextField(
                            value = captionPrompt,
                            onValueChange = { captionPrompt = it },
                            label = { Text("Video context or voiceover transcript") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.runAiAutoCaptions(captionPrompt) },
                            enabled = !isRunning,
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_auto_captions_run")
                        ) {
                            Text("Generate Captions")
                        }
                    }
                }

                // 2. AI Image Generation (Nano Banana 2.1)
                item {
                    AiToolCard(
                        icon = Icons.Filled.Image,
                        title = "AI Image Generation",
                        subtitle = "Create custom B-roll, backdrops, or title cards and insert onto V1."
                    ) {
                        OutlinedTextField(
                            value = imagePrompt,
                            onValueChange = { imagePrompt = it },
                            label = { Text("Describe the image to generate") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.runAiImageGeneration(imagePrompt) },
                            enabled = !isRunning && imagePrompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_image_gen_run")
                        ) {
                            Text("Generate & Add to Timeline")
                        }
                    }
                }

                // 3. AI Script to Video
                item {
                    AiToolCard(
                        icon = Icons.Filled.MovieCreation,
                        title = "AI Script to Video",
                        subtitle = "Turn a prompt into multi-scene rendered MP4 clips with animated subtitles."
                    ) {
                        OutlinedTextField(
                            value = scriptPrompt,
                            onValueChange = { scriptPrompt = it },
                            label = { Text("Video idea or script") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.runAiScriptToVideo(scriptPrompt) },
                            enabled = !isRunning && scriptPrompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_script_to_video_run")
                        ) {
                            Text("Build Storyboard Video")
                        }
                    }
                }

                // 4. AI Subtitle Translation
                item {
                    AiToolCard(
                        icon = Icons.Filled.Translate,
                        title = "AI Subtitle Translation",
                        subtitle = "Translate all existing captions on your Text track into another language."
                    ) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("Spanish", "Hindi", "French", "Japanese", "German", "Arabic")) { lang ->
                                FilterChip(
                                    selected = targetLanguage == lang,
                                    onClick = { targetLanguage = lang },
                                    label = { Text(lang) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.runAiSubtitleTranslation(targetLanguage) },
                            enabled = !isRunning,
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_translate_subtitles_run")
                        ) {
                            Text("Translate Captions to $targetLanguage")
                        }
                    }
                }

                // 5. AI Text to Speech
                item {
                    AiToolCard(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "AI Text to Speech",
                        subtitle = "Synthesize narration into a real WAV audio clip on your Audio track."
                    ) {
                        OutlinedTextField(
                            value = ttsText,
                            onValueChange = { ttsText = it },
                            label = { Text("Narration script") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.runAiTextToSpeech(ttsText) },
                            enabled = !isRunning && ttsText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_tts_run")
                        ) {
                            Text("Synthesize Voiceover WAV")
                        }
                    }
                }

                // 6. AI Background & Object Removal
                item {
                    AiToolCard(
                        icon = Icons.Filled.LayersClear,
                        title = "AI Background & Object Removal",
                        subtitle = "Isolate subjects for Chroma Key or cleanly erase unwanted objects."
                    ) {
                        OutlinedTextField(
                            value = objectToRemove,
                            onValueChange = { objectToRemove = it },
                            label = { Text("Object to remove (for Object Removal)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.runAiBackgroundOrObjectEdit(true, "") },
                                enabled = !isRunning,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_bg_remove_run")
                            ) {
                                Text("Remove BG", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAiBackgroundOrObjectEdit(false, objectToRemove) },
                                enabled = !isRunning && objectToRemove.isNotBlank(),
                                border = BorderStroke(1.dp, RkNeonRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_obj_remove_run")
                            ) {
                                Text("Erase Object", color = RkTextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // 7. AI Auto Reframe
                item {
                    AiToolCard(
                        icon = Icons.Filled.AspectRatio,
                        title = "AI Auto Reframe",
                        subtitle = "Analyze subject framing and adapt crop/zoom for Reels, Shorts, or Widescreen."
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("9:16", "16:9", "1:1", "4:5").forEach { ratio ->
                                FilterChip(
                                    selected = reframeAspect == ratio,
                                    onClick = { reframeAspect = ratio },
                                    label = { Text(ratio) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.runAiAutoReframe(reframeAspect) },
                            enabled = !isRunning,
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_reframe_run")
                        ) {
                            Text("Auto Reframe to $reframeAspect")
                        }
                    }
                }

                // 8. Smart Edit & Audio Analysis Tools (Scene Detection, Beat Sync, Smart Cut, Audio DSP)
                item {
                    AiToolCard(
                        icon = Icons.Filled.ContentCut,
                        title = "Smart Timeline & Audio Analysis",
                        subtitle = "Run on-device DSP & AI analysis for cuts, beats, and broadcast clarity."
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.runAiSceneDetection() },
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_scene_detect_run")
                            ) {
                                Icon(Icons.Filled.Theaters, null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scene Cuts", color = RkTextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAiBeatSync() },
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_beat_sync_run")
                            ) {
                                Icon(Icons.Filled.GraphicEq, null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Beat Sync", color = RkTextPrimary, fontSize = 12.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.runAiSmartCut() },
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_smart_cut_run")
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Smart Cut", color = RkTextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAiAudioDsp(true) },
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_voice_enhance_run")
                            ) {
                                Text("Voice EQ", color = RkTextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAiAudioDsp(false) },
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_noise_remove_run")
                            ) {
                                Text("Denoise", color = RkTextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun AiStatusBanner(
    state: AiTaskState,
    isGuestSession: Boolean = false,
    onLinkGoogleAccount: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenTimeline: () -> Unit
) {
    val borderColor = when (state) {
        is AiTaskState.Running -> RkNeonRed
        is AiTaskState.Success -> RkSuccess
        is AiTaskState.Error -> RkError
        is AiTaskState.Unavailable -> RkWarning
        AiTaskState.Idle -> RkBorder
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                is AiTaskState.Running -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = RkNeonRed, modifier = Modifier.size(18.dp))
                        Text(state.toolName, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    }
                    Text(state.detail, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    LinearProgressIndicator(
                        color = RkPrimaryRed,
                        trackColor = RkDeepRedGlow,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is AiTaskState.Success -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, null, tint = RkSuccess, modifier = Modifier.size(18.dp))
                            Text(state.toolName, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                        }
                        TextButton(onClick = onDismiss) { Text("Dismiss", color = RkTextSecondary) }
                    }
                    Text(state.message, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    state.previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "AI generated preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Button(
                        onClick = onOpenTimeline,
                        colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Inspect Result in Editor")
                    }
                }

                is AiTaskState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.ErrorOutline, null, tint = RkError, modifier = Modifier.size(18.dp))
                            Text(state.toolName, style = MaterialTheme.typography.titleSmall, color = RkSoftRed)
                        }
                        TextButton(onClick = onDismiss) { Text("Dismiss", color = RkTextSecondary) }
                    }
                    Text(state.message, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                }

                is AiTaskState.Unavailable -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Info, null, tint = RkWarning, modifier = Modifier.size(18.dp))
                            Text(state.toolName, style = MaterialTheme.typography.titleSmall, color = RkWarning)
                        }
                        TextButton(onClick = onDismiss) { Text("Close", color = RkTextSecondary) }
                    }
                    Text(state.reason, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    if (isGuestSession) {
                        Button(
                            onClick = onLinkGoogleAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_unavailable_link_google_button")
                        ) {
                            Text("Sign in with Google")
                        }
                    }
                }

                AiTaskState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun AiToolCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    NeonGlassPanel(glowActive = false, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(RkDeepRedGlow.copy(alpha = 0.8f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                }
            }
            content()
        }
    }
}
