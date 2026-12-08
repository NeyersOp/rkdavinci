package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AudioSettingsData
import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.ui.components.AudioWaveformCanvas
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

/**
 * Full Audio Mixer & DSP Workspace panel.
 * Supports Volume, Gain (dB), 3-Band EQ, Compressor, Limiter, Noise Reduction,
 * Fade In/Out, Audio Ducking, Stereo Pan, Audio Sync Offset, Track Mixer, and live Waveform.
 */
@Composable
fun AudioMixerPanel(
    project: ProjectData,
    selectedClip: TimelineClip?,
    viewModel: EditorViewModel,
    onImportAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val audioClip = selectedClip ?: project.clips.firstOrNull {
        it.trackType == TrackType.AUDIO.name || it.trackType == TrackType.VIDEO.name
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                Text("Audio Mixer & DSP", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (audioClip != null) {
                    IconButton(
                        onClick = {
                            viewModel.updateClipById(audioClip.id) {
                                it.copy(audio = AudioSettingsData(waveformPeaks = it.audio.waveformPeaks, beatMarkersMs = it.audio.beatMarkersMs))
                            }
                            viewModel.showStatus("Reset audio DSP on '${audioClip.title}'.")
                        },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("audio_mixer_reset")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset Audio DSP", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
                Button(
                    onClick = onImportAudio,
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("audio_mixer_import"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.MusicNote, null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import", fontSize = 10.sp)
                }
            }
        }

        // Track Channel Strips
        Text("Track Channels", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
        project.tracks.filter { it.type == TrackType.VIDEO.name || it.type == TrackType.AUDIO.name }.forEach { track ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RkPanelElevated,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${track.name} (${track.type})",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.toggleTrackMuted(track.id) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (track.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute track",
                            tint = if (track.muted) RkNeonRed else RkTextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (audioClip == null) {
            Text(
                "Select a video or audio clip to adjust Volume, Gain, EQ, Compressor, Limiter, Stereo Pan, and Sync.",
                style = MaterialTheme.typography.bodySmall,
                color = RkTextSecondary
            )
            return
        }

        val a = audioClip.audio
        HorizontalDivider(color = RkBorder)

        // Live Waveform Monitor
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RkBackground,
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            AudioWaveformCanvas(
                peaks = a.waveformPeaks.ifEmpty { List(32) { 0.18f + (it % 6) * 0.13f } },
                beatMarkersFraction = a.beatMarkersMs.map { it.toFloat() / audioClip.durationMs.coerceAtLeast(1L) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        Text("Clip: ${audioClip.title}", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary, fontWeight = FontWeight.SemiBold)

        // Gain Staging
        RkLabeledSlider("Volume", a.volume, 0f..1.5f, "${(a.volume * 100).toInt()}%") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(volume = v)) }
        }
        RkLabeledSlider("Gain", a.gainDb, -18f..18f, "${"%+.1f".format(a.gainDb)} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(gainDb = v)) }
        }
        RkLabeledSlider("Stereo Pan", a.stereoPan, -1f..1f, when {
            a.stereoPan < -0.05f -> "L ${(a.stereoPan * -100).toInt()}"
            a.stereoPan > 0.05f -> "R ${(a.stereoPan * 100).toInt()}"
            else -> "Center"
        }) { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(stereoPan = v)) }
        }

        // 3-Band Equalizer
        Text("3-Band Equalizer", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
        RkLabeledSlider("Low (Bass)", a.eqBassDb, -12f..12f, "${"%+.1f".format(a.eqBassDb)} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(eqBassDb = v)) }
        }
        RkLabeledSlider("Mid (Voice)", a.eqMidDb, -12f..12f, "${"%+.1f".format(a.eqMidDb)} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(eqMidDb = v)) }
        }
        RkLabeledSlider("High (Air)", a.eqTrebleDb, -12f..12f, "${"%+.1f".format(a.eqTrebleDb)} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(eqTrebleDb = v)) }
        }

        // Dynamics: Compressor, Limiter, Noise Reduction
        Text("Dynamics & Cleanup", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
        RkLabeledSlider("Compressor Threshold", a.compressorThresholdDb, -40f..0f, "${a.compressorThresholdDb.toInt()} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(compressorThresholdDb = v)) }
        }
        RkLabeledSlider("Compressor Ratio", a.compressorRatio, 1f..10f, "${"%.1f".format(a.compressorRatio)}:1") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(compressorRatio = v)) }
        }
        RkLabeledSlider("Limiter Ceiling", a.limiterCeilingDb, -6f..0f, "${"%.1f".format(a.limiterCeilingDb)} dB") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(limiterCeilingDb = v)) }
        }
        RkLabeledSlider("Noise Reduction", a.noiseReduction, 0f..1f, "${(a.noiseReduction * 100).toInt()}%") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(noiseReduction = v)) }
        }

        // Fades, Sync & Ducking
        Text("Fades & Synchronization", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
        RkLabeledSlider("Fade In", a.fadeInMs.toFloat(), 0f..3000f, "${a.fadeInMs}ms") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(fadeInMs = v.toLong())) }
        }
        RkLabeledSlider("Fade Out", a.fadeOutMs.toFloat(), 0f..3000f, "${a.fadeOutMs}ms") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(fadeOutMs = v.toLong())) }
        }
        RkLabeledSlider("A/V Sync Offset", a.audioSyncOffsetMs.toFloat(), -500f..500f, "${a.audioSyncOffsetMs}ms") { v ->
            viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(audioSyncOffsetMs = v.toLong())) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto Audio Ducking", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                Text("Lower background music under voice tracks", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
            }
            Switch(
                checked = a.duckingEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateClipById(audioClip.id) { it.copy(audio = it.audio.copy(duckingEnabled = enabled)) }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed),
                modifier = Modifier.testTag("audio_ducking_switch")
            )
        }
    }
}
