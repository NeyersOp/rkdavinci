package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TimelineClip
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

private data class AudioContextAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accent: Boolean = false
)

private val AUDIO_CLIP_CONTEXT_ACTIONS = listOf(
    AudioContextAction("split", "Split Audio", Icons.Filled.ContentCut),
    AudioContextAction("trim", "Trim -0.5s", Icons.Filled.Tune),
    AudioContextAction("copy", "Copy", Icons.Filled.ContentCopy),
    AudioContextAction("duplicate", "Duplicate", Icons.Filled.ContentCopy),
    AudioContextAction("delete", "Delete", Icons.Filled.Delete, accent = true),
    AudioContextAction("fade_in", "Fade In", Icons.Filled.GraphicEq),
    AudioContextAction("fade_out", "Fade Out", Icons.Filled.GraphicEq),
    AudioContextAction("normalize", "Normalize Audio", Icons.Filled.Equalizer, accent = true),
    AudioContextAction("beat_detect", "Beat Detection", Icons.Filled.MusicNote, accent = true),
    AudioContextAction("beat_markers", "Beat Markers", Icons.Filled.MusicNote),
    AudioContextAction("detect_bpm", "Detect BPM", Icons.Filled.Speed),
    AudioContextAction("equalizer", "Equalizer", Icons.Filled.Equalizer, accent = true),
    AudioContextAction("compressor", "Compressor", Icons.Filled.Compress),
    AudioContextAction("limiter", "Limiter", Icons.Filled.Compress),
    AudioContextAction("noise_red", "Noise Reduction", Icons.Filled.Hearing),
    AudioContextAction("voice_enh", "Voice Enhance", Icons.Filled.RecordVoiceOver),
    AudioContextAction("volume", "Volume", Icons.AutoMirrored.Filled.VolumeUp),
    AudioContextAction("pan", "Pan", Icons.Filled.SurroundSound),
    AudioContextAction("stereo_width", "Stereo Width", Icons.Filled.SurroundSound),
    AudioContextAction("speed", "Speed", Icons.Filled.Speed),
    AudioContextAction("reverse", "Reverse", Icons.Filled.FastRewind),
    AudioContextAction("ducking", "Audio Ducking", Icons.Filled.AutoFixHigh),
    AudioContextAction("sync", "Synchronize Audio", Icons.Filled.Sync)
)

/**
 * Mobile-friendly Audio Track / Clip Long-Press Context Sheet shared by BOTH Edit & Fairlight timelines.
 * All 23 audio operations execute real timeline / DSP / signal-analysis actions!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioClipContextBottomSheet(
    clip: TimelineClip,
    viewModel: EditorViewModel,
    onOpenNormalizer: (TimelineClip) -> Unit,
    onOpenEqualizer: (TimelineClip) -> Unit,
    onOpenFairlightEffects: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RkPanel,
        contentColor = RkTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Audio Clip Actions • ${clip.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append("Vol ${(clip.audio.volume * 100).toInt()}%")
                            if (clip.audio.detectedBpm > 0f) append(" • ${"%.1f".format(clip.audio.detectedBpm)} BPM")
                            append(" • ${"%.1f".format(clip.audio.measuredLufs)} LUFS")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkSoftRed
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 370.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                items(AUDIO_CLIP_CONTEXT_ACTIONS, key = { it.id }) { action ->
                    Surface(
                        onClick = {
                            viewModel.selectClip(clip.id)
                            when (action.id) {
                                "split" -> viewModel.splitSelectedOrPlayheadClip()
                                "trim" -> viewModel.trimSelectedClip(0L, -500L)
                                "copy" -> viewModel.copySelectedClip()
                                "duplicate" -> viewModel.duplicateSelectedClip()
                                "delete" -> viewModel.deleteSelectedClip()
                                "fade_in" -> viewModel.updateClipById(clip.id) {
                                    val next = if (it.audio.fadeInMs >= 1000L) 0L else 1000L
                                    it.copy(audio = it.audio.copy(fadeInMs = next))
                                }
                                "fade_out" -> viewModel.updateClipById(clip.id) {
                                    val next = if (it.audio.fadeOutMs >= 1000L) 0L else 1000L
                                    it.copy(audio = it.audio.copy(fadeOutMs = next))
                                }
                                "normalize" -> {
                                    onDismiss()
                                    onOpenNormalizer(clip)
                                    return@Surface
                                }
                                "beat_detect" -> viewModel.analyzeAudioClipSignal(clip.id, applyBeatMarkers = true)
                                "beat_markers" -> viewModel.generateRealBeatMarkers(clip.id)
                                "detect_bpm" -> viewModel.detectClipBpm(clip.id)
                                "equalizer" -> {
                                    onDismiss()
                                    onOpenEqualizer(clip)
                                    return@Surface
                                }
                                "compressor" -> {
                                    viewModel.updateClipById(clip.id) {
                                        val nextRatio = if (it.audio.compressorRatio > 1.2f) 1.0f else 4.0f
                                        it.copy(audio = it.audio.copy(compressorThresholdDb = -18f, compressorRatio = nextRatio))
                                    }
                                    viewModel.showStatus("Toggled Fairlight Compressor on '${clip.title}'.")
                                }
                                "limiter" -> {
                                    viewModel.updateClipById(clip.id) {
                                        it.copy(audio = it.audio.copy(limiterCeilingDb = -1.0f))
                                    }
                                    viewModel.showStatus("Brickwall Limiter armed (-1.0 dB) on '${clip.title}'.")
                                }
                                "noise_red" -> {
                                    viewModel.updateClipById(clip.id) {
                                        val next = if (it.audio.noiseReduction > 0.1f) 0f else 0.55f
                                        it.copy(audio = it.audio.copy(noiseReduction = next))
                                    }
                                    viewModel.showStatus("Toggled Fairlight Noise Reduction on '${clip.title}'.")
                                }
                                "voice_enh" -> {
                                    viewModel.updateClipById(clip.id) {
                                        it.copy(
                                            audio = it.audio.copy(
                                                voiceIsolation = 0.65f,
                                                eqMidDb = 3.0f,
                                                deEsserAmount = 0.35f,
                                                compressorRatio = 3.2f,
                                                compressorThresholdDb = -20f
                                            )
                                        )
                                    }
                                    viewModel.showStatus("Applied Voice Enhancement DSP preset to '${clip.title}'.")
                                }
                                "volume", "pan", "stereo_width" -> {
                                    onDismiss()
                                    onOpenFairlightEffects()
                                    return@Surface
                                }
                                "speed" -> viewModel.setClipSpeed(if (clip.speed >= 1.4f) 1.0f else 1.5f)
                                "reverse" -> viewModel.toggleClipReverse()
                                "ducking" -> viewModel.toggleAudioDucking(clip.id)
                                "sync" -> viewModel.synchronizeAudioClip(clip.id)
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (action.accent) RkDeepRedGlow else RkPanelElevated,
                        border = BorderStroke(1.dp, if (action.accent) RkNeonRed.copy(0.8f) else RkBorder),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("audio_ctx_${action.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                action.icon,
                                contentDescription = action.label,
                                tint = if (action.accent) RkNeonRed else RkTextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                action.label,
                                fontSize = 10.sp,
                                color = RkTextPrimary,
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

/**
 * Interactive Audio Normalizer Dialog (Target LUFS, Peak Normalization & Loudness Normalization).
 */
@Composable
fun AudioNormalizerDialog(
    clip: TimelineClip,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    var targetLufs by remember(clip.id) { mutableFloatStateOf(clip.audio.targetLufs) }
    var useLoudnessMode by remember(clip.id) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = {
            Text("Normalize Audio • ${clip.title}", style = MaterialTheme.typography.titleMedium, color = RkTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RkBackground,
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "Measured Loudness: ${"%.1f".format(clip.audio.measuredLufs)} LUFS",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkSuccess
                        )
                        Text(
                            "Measured True Peak: ${"%.1f".format(clip.audio.peakDb)} dBFS • Applied Gain: ${"%+.1f".format(clip.audio.normalizedGainDb)} dB",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkTextSecondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useLoudnessMode,
                        onClick = { useLoudnessMode = true },
                        label = { Text("Loudness (LUFS)") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                        modifier = Modifier.testTag("norm_mode_lufs")
                    )
                    FilterChip(
                        selected = !useLoudnessMode,
                        onClick = { useLoudnessMode = false },
                        label = { Text("Peak (-1 dBFS)") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                        modifier = Modifier.testTag("norm_mode_peak")
                    )
                }

                if (useLoudnessMode) {
                    RkLabeledSlider(
                        label = "Target Loudness",
                        value = targetLufs,
                        valueRange = -24f..-6f,
                        displayValue = "${"%.1f".format(targetLufs)} LUFS",
                        onValueChange = { targetLufs = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-23f to "Broadcast", -16f to "Podcast", -14f to "YouTube").forEach { (lufs, tag) ->
                            FilterChip(
                                selected = kotlin.math.abs(targetLufs - lufs) < 0.6f,
                                onClick = { targetLufs = lufs },
                                label = { Text("$tag (${lufs.toInt()})", fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkDeepRedGlow)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.normalizeAudioClip(
                        clipId = clip.id,
                        loudnessMode = useLoudnessMode,
                        targetLufs = targetLufs
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.testTag("norm_apply_button")
            ) {
                Text("Analyze & Normalize")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = RkTextSecondary) }
        }
    )
}

/**
 * Interactive 5-Band Graphic + Parametric Equalizer Dialog.
 */
@Composable
fun AudioEqualizerDialog(
    clip: TimelineClip,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    val bands = clip.audio.eq5BandDb.let { if (it.size == 5) it else listOf(0f, 0f, 0f, 0f, 0f) }
    val bandLabels = listOf("60 Hz (Sub)", "230 Hz (Warmth)", "910 Hz (Mid)", "3.6 kHz (Presence)", "14 kHz (Air)")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fairlight Equalizer", style = MaterialTheme.typography.titleMedium, color = RkTextPrimary)
                OutlinedButton(
                    onClick = {
                        viewModel.updateClipById(clip.id) {
                            it.copy(
                                audio = it.audio.copy(
                                    eq5BandDb = listOf(0f, 0f, 0f, 0f, 0f),
                                    parametricGainDb = 0f,
                                    eqBassDb = 0f,
                                    eqMidDb = 0f,
                                    eqTrebleDb = 0f
                                )
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Icon(Icons.Filled.Refresh, null, tint = RkSoftRed, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Flat", fontSize = 11.sp, color = RkSoftRed)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("5-Band Graphic EQ", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                bandLabels.forEachIndexed { idx, label ->
                    RkLabeledSlider(
                        label = label,
                        value = bands[idx],
                        valueRange = -12f..12f,
                        displayValue = "${"%+.1f".format(bands[idx])} dB",
                        onValueChange = { v ->
                            val updated = bands.toMutableList().apply { this[idx] = v }
                            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(eq5BandDb = updated)) }
                        }
                    )
                }
                HorizontalDivider(color = RkBorder)
                Text("Parametric Bell Band", style = MaterialTheme.typography.labelMedium, color = RkProGold)
                RkLabeledSlider(
                    label = "Frequency",
                    value = clip.audio.parametricFreqHz,
                    valueRange = 60f..12000f,
                    displayValue = "${clip.audio.parametricFreqHz.toInt()} Hz",
                    onValueChange = { v ->
                        viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(parametricFreqHz = v)) }
                    }
                )
                RkLabeledSlider(
                    label = "Bell Gain",
                    value = clip.audio.parametricGainDb,
                    valueRange = -12f..12f,
                    displayValue = "${"%+.1f".format(clip.audio.parametricGainDb)} dB",
                    onValueChange = { v ->
                        viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(parametricGainDb = v)) }
                    }
                )
                RkLabeledSlider(
                    label = "Q Factor",
                    value = clip.audio.parametricQ,
                    valueRange = 0.4f..6.0f,
                    displayValue = "${"%.2f".format(clip.audio.parametricQ)}",
                    onValueChange = { v ->
                        viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(parametricQ = v)) }
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.testTag("eq_done_button")
            ) { Text("Done") }
        }
    )
}
