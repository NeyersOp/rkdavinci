package com.example.media

import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import java.util.UUID
import kotlin.math.abs

enum class VisualLayerRole {
    BASE_VIDEO,
    SECONDARY_VIDEO,
    IMAGE_OVERLAY,
    TEXT_SUBTITLE,
    ADJUSTMENT_LAYER
}

data class ResolvedVisualLayer(
    val clip: TimelineClip,
    val track: TimelineTrack,
    val zOrder: Int,
    val role: VisualLayerRole
)

data class ExportAudioItemPlan(
    val clip: TimelineClip,
    val track: TimelineTrack,
    val leadingGapMs: Long
)

data class ExportAudioTrackPlan(
    val track: TimelineTrack,
    val items: List<ExportAudioItemPlan>
)

data class MultitrackExportPlan(
    val baseVideoClips: List<TimelineClip>,
    val overlayClips: List<ResolvedVisualLayer>,
    val textAndSubtitleClips: List<ResolvedVisualLayer>,
    val adjustmentClips: List<TimelineClip>,
    val audioTracks: List<ExportAudioTrackPlan>
)

/**
 * Pure-JVM testable multitrack timeline engine handling track lifecycle, vertical/horizontal
 * clip movement, cross-track snapping, magnetic timeline, grouping, and deterministic
 * Z-order visual & audio compositing for both Preview and Export.
 */
object MultitrackTimelineEngine {

    const val MIN_TRACK_HEIGHT_DP = 38f
    const val MAX_TRACK_HEIGHT_DP = 120f
    const val DEFAULT_TRACK_HEIGHT_DP = 52f

    fun isVisualTrack(type: String): Boolean =
        type == TrackType.VIDEO.name ||
            type == TrackType.IMAGE.name ||
            type == TrackType.OVERLAY.name

    fun isTextOrSubtitleTrack(type: String): Boolean =
        type == TrackType.TEXT.name || type == TrackType.SUBTITLE.name

    fun isAudioTrack(type: String): Boolean = type == TrackType.AUDIO.name

    fun isAdjustmentTrack(type: String): Boolean = type == TrackType.EFFECT.name

    /**
     * Checks whether a clip can be moved onto a given target track type.
     */
    fun canTrackAcceptClip(targetTrackType: String, clip: TimelineClip): Boolean {
        val src = clip.trackType
        return when {
            isAudioTrack(targetTrackType) -> isAudioTrack(src)
            isTextOrSubtitleTrack(targetTrackType) -> isTextOrSubtitleTrack(src)
            isAdjustmentTrack(targetTrackType) -> isAdjustmentTrack(src)
            isVisualTrack(targetTrackType) -> isVisualTrack(src)
            else -> targetTrackType == src
        }
    }

    /**
     * Adds a new track with clean naming and preserves proper visual stacking order:
     * upper visual tracks (Video/Overlay/Image/Text/Subtitle) insert above existing tracks of the same tier
     * so newly added V2/Overlay/Text tracks naturally composite above lower tracks, while Audio tracks append at the bottom.
     */
    fun addTrack(project: ProjectData, type: TrackType, customName: String? = null): Pair<ProjectData, TimelineTrack> {
        val ordered = project.tracks.sortedBy { it.orderIndex }.toMutableList()
        val count = ordered.count { it.type == type.name } + 1
        val prefix = when (type) {
            TrackType.VIDEO -> "V"
            TrackType.AUDIO -> "A"
            TrackType.IMAGE -> "IMG"
            TrackType.TEXT -> "T"
            TrackType.SUBTITLE -> "SUB"
            TrackType.OVERLAY -> "O"
            TrackType.EFFECT -> "ADJ"
        }
        val defaultName = when (type) {
            TrackType.EFFECT -> "$prefix$count Adjustment"
            else -> "$prefix$count ${type.label}"
        }
        val newTrack = TimelineTrack(
            id = "track_${type.name.lowercase()}_${UUID.randomUUID().toString().take(8)}",
            name = customName?.trim()?.take(28)?.ifBlank { defaultName } ?: defaultName,
            type = type.name,
            heightDp = if (type == TrackType.AUDIO) 58f else DEFAULT_TRACK_HEIGHT_DP
        )

        val insertIdx = when (type) {
            TrackType.AUDIO -> ordered.size
            TrackType.EFFECT -> {
                val firstAudio = ordered.indexOfFirst { isAudioTrack(it.type) }
                if (firstAudio >= 0) firstAudio else ordered.size
            }
            TrackType.SUBTITLE, TrackType.TEXT -> 0
            TrackType.OVERLAY, TrackType.IMAGE -> {
                val firstVideo = ordered.indexOfFirst { it.type == TrackType.VIDEO.name }
                if (firstVideo >= 0) firstVideo else 0
            }
            TrackType.VIDEO -> {
                val firstVideo = ordered.indexOfFirst { it.type == TrackType.VIDEO.name }
                if (firstVideo >= 0) firstVideo else 0
            }
        }
        ordered.add(insertIdx.coerceIn(0, ordered.size), newTrack)
        val reindexed = ordered.mapIndexed { idx, t -> t.copy(orderIndex = idx) }
        val finalTrack = reindexed.first { it.id == newTrack.id }
        return project.copy(tracks = reindexed) to finalTrack
    }

    /**
     * Deletes a track and all clips belonging to it, preventing removal of the very last track.
     */
    fun deleteTrack(project: ProjectData, trackId: String): ProjectData {
        if (project.tracks.size <= 1) return project
        val remainingTracks = project.tracks
            .filterNot { it.id == trackId }
            .sortedBy { it.orderIndex }
            .mapIndexed { idx, t -> t.copy(orderIndex = idx) }
        val remainingClips = project.clips.filterNot { it.trackId == trackId }
        return project.copy(tracks = remainingTracks, clips = remainingClips)
    }

    /**
     * Duplicates a track and clones all clips on that track with fresh unique IDs.
     */
    fun duplicateTrack(project: ProjectData, trackId: String): Pair<ProjectData, TimelineTrack?> {
        val ordered = project.tracks.sortedBy { it.orderIndex }.toMutableList()
        val idx = ordered.indexOfFirst { it.id == trackId }
        if (idx < 0) return project to null
        val source = ordered[idx]
        val clonedTrack = source.copy(
            id = "track_${source.type.lowercase()}_${UUID.randomUUID().toString().take(8)}",
            name = "${source.name.take(22)} Copy"
        )
        ordered.add(idx, clonedTrack)
        val reindexed = ordered.mapIndexed { i, t -> t.copy(orderIndex = i) }
        val clonedClips = project.clips
            .filter { it.trackId == trackId }
            .map { c ->
                c.copy(
                    id = UUID.randomUUID().toString(),
                    trackId = clonedTrack.id,
                    groupId = null
                )
            }
        val finalTrack = reindexed.first { it.id == clonedTrack.id }
        return project.copy(tracks = reindexed, clips = project.clips + clonedClips) to finalTrack
    }

    fun renameTrack(project: ProjectData, trackId: String, newName: String): ProjectData {
        val clean = newName.trim().take(28)
        if (clean.isBlank()) return project
        return project.copy(
            tracks = project.tracks.map { if (it.id == trackId) it.copy(name = clean) else it }
        )
    }

    fun reorderTrackToIndex(project: ProjectData, trackId: String, targetIndex: Int): ProjectData {
        val ordered = project.tracks.sortedBy { it.orderIndex }.toMutableList()
        val currentIdx = ordered.indexOfFirst { it.id == trackId }
        if (currentIdx < 0) return project
        val clamped = targetIndex.coerceIn(0, ordered.lastIndex)
        if (currentIdx == clamped) return project
        val item = ordered.removeAt(currentIdx)
        ordered.add(clamped, item)
        return project.copy(tracks = ordered.mapIndexed { i, t -> t.copy(orderIndex = i) })
    }

    fun setTrackHeight(project: ProjectData, trackId: String, heightDp: Float): ProjectData {
        val clamped = heightDp.coerceIn(MIN_TRACK_HEIGHT_DP, MAX_TRACK_HEIGHT_DP)
        return project.copy(
            tracks = project.tracks.map { if (it.id == trackId) it.copy(heightDp = clamped) else it }
        )
    }

    fun adjustAllTrackHeights(project: ProjectData, deltaDp: Float): ProjectData {
        return project.copy(
            tracks = project.tracks.map {
                it.copy(heightDp = (it.heightDp + deltaDp).coerceIn(MIN_TRACK_HEIGHT_DP, MAX_TRACK_HEIGHT_DP))
            }
        )
    }

    /**
     * Snaps a candidate clip start or end timestamp against playhead, markers,
     * and clip boundaries across ALL tracks.
     */
    fun snapClipPosition(
        candidateStartMs: Long,
        clipDurationMs: Long,
        movingClipIds: Set<String>,
        project: ProjectData,
        playheadMs: Long,
        zoom: Float
    ): Long {
        if (!project.snapEnabled) return candidateStartMs.coerceAtLeast(0L)
        val threshold = (120f / zoom.coerceAtLeast(0.15f)).toLong().coerceIn(35L, 220L)
        val candidateEnd = candidateStartMs + clipDurationMs

        var bestStart = candidateStartMs.coerceAtLeast(0L)
        var bestDist = threshold + 1L

        fun checkTarget(targetMs: Long) {
            val dStart = abs(candidateStartMs - targetMs)
            if (dStart < bestDist) {
                bestDist = dStart
                bestStart = targetMs.coerceAtLeast(0L)
            }
            val dEnd = abs(candidateEnd - targetMs)
            if (dEnd < bestDist && targetMs >= clipDurationMs) {
                bestDist = dEnd
                bestStart = (targetMs - clipDurationMs).coerceAtLeast(0L)
            }
        }

        checkTarget(0L)
        checkTarget(playheadMs)
        project.markers.forEach { checkTarget(it.timeMs) }
        project.clips.forEach { other ->
            if (other.id !in movingClipIds) {
                checkTarget(other.startMs)
                checkTarget(other.endMs)
            }
        }
        return bestStart
    }

    /**
     * Moves a clip horizontally and/or vertically onto another compatible unlocked track,
     * moving grouped companions together and optionally applying magnetic timeline packing.
     */
    fun moveClip(
        project: ProjectData,
        clipId: String,
        desiredStartMs: Long,
        targetTrackId: String? = null,
        playheadMs: Long = 0L,
        zoom: Float = 1f,
        applySnap: Boolean = true,
        applyMagnetic: Boolean = false
    ): ProjectData {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val sourceTrack = project.tracks.firstOrNull { it.id == clip.trackId }
        if (sourceTrack?.locked == true) return project

        val resolvedTargetTrack = if (targetTrackId != null && targetTrackId != clip.trackId) {
            val candidate = project.tracks.firstOrNull { it.id == targetTrackId }
            if (candidate != null && !candidate.locked && canTrackAcceptClip(candidate.type, clip)) {
                candidate
            } else sourceTrack
        } else sourceTrack

        val finalTrackId = resolvedTargetTrack?.id ?: clip.trackId
        val finalTrackType = resolvedTargetTrack?.type ?: clip.trackType

        val groupedIds = if (!clip.groupId.isNullOrBlank()) {
            project.clips.filter { it.groupId == clip.groupId }.map { it.id }.toSet()
        } else {
            setOf(clip.id)
        }

        val snappedStart = if (applySnap) {
            snapClipPosition(
                candidateStartMs = desiredStartMs.coerceAtLeast(0L),
                clipDurationMs = clip.durationMs,
                movingClipIds = groupedIds,
                project = project,
                playheadMs = playheadMs,
                zoom = zoom
            )
        } else {
            desiredStartMs.coerceAtLeast(0L)
        }

        val deltaMs = snappedStart - clip.startMs

        var updatedClips = project.clips.map { c ->
            when {
                c.id == clip.id -> c.copy(
                    trackId = finalTrackId,
                    trackType = finalTrackType,
                    startMs = snappedStart
                )
                c.id in groupedIds -> c.copy(
                    startMs = (c.startMs + deltaMs).coerceAtLeast(0L)
                )
                else -> c
            }
        }

        if (applyMagnetic && project.magneticTimeline && finalTrackType == TrackType.VIDEO.name) {
            updatedClips = applyMagneticPackForTrack(updatedClips, finalTrackId)
        }

        return project.copy(clips = updatedClips)
    }

    /**
     * Resolves overlaps and closes gaps sequentially on a magnetic main video track.
     */
    fun applyMagneticPackForTrack(clips: List<TimelineClip>, trackId: String): List<TimelineClip> {
        val trackClips = clips.filter { it.trackId == trackId }.sortedBy { it.startMs }
        if (trackClips.size <= 1) return clips
        val repositioned = mutableMapOf<String, Long>()
        var cursor = trackClips.first().startMs.coerceAtLeast(0L)
        trackClips.forEach { c ->
            repositioned[c.id] = cursor
            cursor += c.durationMs
        }
        return clips.map { c ->
            repositioned[c.id]?.let { newStart -> c.copy(startMs = newStart) } ?: c
        }
    }

    fun ungroupClip(project: ProjectData, clipId: String): ProjectData {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val gid = clip.groupId
        return project.copy(
            clips = project.clips.map { c ->
                if (c.id == clipId || (!gid.isNullOrBlank() && c.groupId == gid)) {
                    c.copy(groupId = null)
                } else c
            }
        )
    }

    /**
     * Computes deterministic compositing priority for any visual track.
     * Higher returned value = composites ON TOP of lower values.
     *
     * Rules:
     * - Within visual tracks, visually higher tracks in the timeline (smaller `orderIndex`)
     *   composite ABOVE lower tracks (larger `orderIndex`).
     * - Backward compatibility safeguard: in legacy default projects where `track_v1` has
     *   `orderIndex = 0` while `TEXT`/`SUBTITLE`/`OVERLAY`/`IMAGE` sit below it, base `track_v1`
     *   still stays underneath text/overlay layers unless the user adds another VIDEO track above it.
     */
    fun computeVisualZOrder(track: TimelineTrack, allTracks: List<TimelineTrack>): Int {
        val maxIdx = (allTracks.maxOfOrNull { it.orderIndex } ?: 0).coerceAtLeast(1)
        val invertedOrder = (maxIdx - track.orderIndex) * 10
        val tierOffset = when (track.type) {
            TrackType.SUBTITLE.name -> 4000
            TrackType.TEXT.name -> 3000
            TrackType.OVERLAY.name, TrackType.IMAGE.name -> 2000
            TrackType.EFFECT.name -> 1500
            TrackType.VIDEO.name -> 1000
            else -> 0
        }
        return tierOffset + invertedOrder
    }

    /**
     * Resolves all visible visual layers active at [timeMs], sorted strictly bottom-to-top
     * so callers can render index 0 as base and paint higher indices on top.
     */
    fun resolveVisualLayersAt(project: ProjectData, timeMs: Long): List<ResolvedVisualLayer> {
        val visibleTracks = project.tracks.filter { it.visible && !isAudioTrack(it.type) }
        val trackMap = visibleTracks.associateBy { it.id }

        val activeVisuals = project.clips
            .filter { clip ->
                clip.trackId in trackMap && timeMs in clip.startMs..clip.endMs
            }
            .mapNotNull { clip ->
                val track = trackMap[clip.trackId] ?: return@mapNotNull null
                val z = computeVisualZOrder(track, project.tracks)
                val role = when (track.type) {
                    TrackType.TEXT.name, TrackType.SUBTITLE.name -> VisualLayerRole.TEXT_SUBTITLE
                    TrackType.OVERLAY.name, TrackType.IMAGE.name -> VisualLayerRole.IMAGE_OVERLAY
                    TrackType.EFFECT.name -> VisualLayerRole.ADJUSTMENT_LAYER
                    else -> VisualLayerRole.SECONDARY_VIDEO
                }
                ResolvedVisualLayer(clip = clip, track = track, zOrder = z, role = role)
            }
            .sortedWith(compareBy<ResolvedVisualLayer> { it.zOrder }.thenBy { it.clip.startMs })

        // Mark lowest-Z non-adjustment visual clip (preferring VIDEO) as BASE_VIDEO
        val baseIdx = activeVisuals.indexOfFirst { it.role == VisualLayerRole.SECONDARY_VIDEO }
            .takeIf { it >= 0 }
            ?: activeVisuals.indexOfFirst { it.role == VisualLayerRole.IMAGE_OVERLAY }

        return activeVisuals.mapIndexed { idx, layer ->
            if (idx == baseIdx) layer.copy(role = VisualLayerRole.BASE_VIDEO) else layer
        }
    }

    /**
     * Resolves all audible audio clips at [timeMs], honoring track Mute, Solo, and Master Mute.
     */
    fun resolveAudibleAudioClipsAt(project: ProjectData, timeMs: Long): List<Pair<TimelineClip, TimelineTrack>> {
        if (project.masterAudioBus.masterMuted) return emptyList()
        val audioTracks = project.tracks.filter { isAudioTrack(it.type) }
        val anySolo = audioTracks.any { it.solo }
        val audibleTracks = audioTracks.filter { t ->
            !t.muted && (!anySolo || t.solo)
        }.associateBy { it.id }

        return project.clips
            .filter { it.trackId in audibleTracks && timeMs in it.startMs..it.endMs }
            .sortedBy { audibleTracks[it.trackId]?.orderIndex ?: 0 }
            .mapNotNull { clip -> audibleTracks[clip.trackId]?.let { clip to it } }
    }

    /**
     * Builds a deterministic multi-track export plan separating:
     * 1. Base video track clips (lowest visual video track)
     * 2. Upper visual overlay layers (secondary video tracks, images, overlays, stickers) sorted by zOrder
     * 3. Text & Subtitle layers sorted by zOrder
     * 4. Adjustment / Effect layers
     * 5. Independent per-track audible audio sequences with exact leading/inter-clip silence gap durations!
     */
    fun buildExportPlan(project: ProjectData, existingFilePredicate: (String) -> Boolean = { it.isNotBlank() }): MultitrackExportPlan {
        val visibleTracks = project.tracks.filter { it.visible }
        val visibleTrackMap = visibleTracks.associateBy { it.id }

        val videoTracksByZ = visibleTracks
            .filter { it.type == TrackType.VIDEO.name }
            .sortedBy { computeVisualZOrder(it, project.tracks) }

        val primaryVideoTrackId = videoTracksByZ.firstOrNull { vt ->
            project.clips.any { it.trackId == vt.id && existingFilePredicate(it.mediaPath) }
        }?.id ?: videoTracksByZ.firstOrNull()?.id

        val baseVideoClips = if (primaryVideoTrackId != null) {
            project.clips
                .filter { it.trackId == primaryVideoTrackId && existingFilePredicate(it.mediaPath) }
                .sortedBy { it.startMs }
        } else {
            // Fallback to first playable visual clip if no primary VIDEO track has clips
            project.clips
                .filter { it.trackId in visibleTrackMap && isVisualTrack(it.trackType) && existingFilePredicate(it.mediaPath) }
                .sortedBy { it.startMs }
        }
        val baseClipIds = baseVideoClips.map { it.id }.toSet()

        val overlayClips = project.clips
            .filter { clip ->
                clip.id !in baseClipIds &&
                    clip.trackId in visibleTrackMap &&
                    isVisualTrack(visibleTrackMap[clip.trackId]?.type ?: clip.trackType) &&
                    (clip.stickerIcon.isNotBlank() || existingFilePredicate(clip.mediaPath))
            }
            .mapNotNull { clip ->
                val track = visibleTrackMap[clip.trackId] ?: return@mapNotNull null
                val role = if (track.type == TrackType.VIDEO.name) {
                    VisualLayerRole.SECONDARY_VIDEO
                } else {
                    VisualLayerRole.IMAGE_OVERLAY
                }
                ResolvedVisualLayer(
                    clip = clip,
                    track = track,
                    zOrder = computeVisualZOrder(track, project.tracks),
                    role = role
                )
            }
            .sortedWith(compareBy<ResolvedVisualLayer> { it.zOrder }.thenBy { it.clip.startMs })

        val textAndSubtitleClips = project.clips
            .filter { clip ->
                clip.trackId in visibleTrackMap &&
                    isTextOrSubtitleTrack(visibleTrackMap[clip.trackId]?.type ?: clip.trackType) &&
                    clip.textStyle != null
            }
            .mapNotNull { clip ->
                val track = visibleTrackMap[clip.trackId] ?: return@mapNotNull null
                ResolvedVisualLayer(
                    clip = clip,
                    track = track,
                    zOrder = computeVisualZOrder(track, project.tracks),
                    role = VisualLayerRole.TEXT_SUBTITLE
                )
            }
            .sortedWith(compareBy<ResolvedVisualLayer> { it.zOrder }.thenBy { it.clip.startMs })

        val adjustmentClips = project.clips
            .filter { clip ->
                clip.trackId in visibleTrackMap &&
                    isAdjustmentTrack(visibleTrackMap[clip.trackId]?.type ?: clip.trackType)
            }
            .sortedBy { it.startMs }

        // Independent multi-track audio sequences (each track gets its own synchronized timeline cursor!)
        val audioTracksPlans = if (project.masterAudioBus.masterMuted) {
            emptyList()
        } else {
            val allAudioTracks = project.tracks.filter { isAudioTrack(it.type) }.sortedBy { it.orderIndex }
            val anySolo = allAudioTracks.any { it.solo }
            allAudioTracks
                .filter { !it.muted && (!anySolo || it.solo) }
                .mapNotNull { track ->
                    val clipsOnTrack = project.clips
                        .filter { it.trackId == track.id && existingFilePredicate(it.mediaPath) }
                        .sortedBy { it.startMs }
                    if (clipsOnTrack.isEmpty()) return@mapNotNull null

                    var cursorMs = 0L
                    val itemPlans = clipsOnTrack.map { clip ->
                        val effectiveStart = (clip.startMs + clip.audio.audioSyncOffsetMs).coerceAtLeast(cursorMs)
                        val gapMs = (effectiveStart - cursorMs).coerceAtLeast(0L)
                        cursorMs = effectiveStart + clip.durationMs
                        ExportAudioItemPlan(clip = clip, track = track, leadingGapMs = gapMs)
                    }
                    ExportAudioTrackPlan(track = track, items = itemPlans)
                }
        }

        return MultitrackExportPlan(
            baseVideoClips = baseVideoClips,
            overlayClips = overlayClips,
            textAndSubtitleClips = textAndSubtitleClips,
            adjustmentClips = adjustmentClips,
            audioTracks = audioTracksPlans
        )
    }
}
