package com.example

import com.example.data.local.ProjectJsonRecovery
import com.example.data.local.ProjectLoadOutcome
import com.example.media.ExportQueueEstimator
import com.example.media.MediaImportValidator
import com.example.model.ExportQueueJob
import com.example.model.ExportQueueStatus
import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class Phase0AuditAndHardeningTest {

    @Test
    fun sanitizePathSegment_blocksPathTraversalAndSpecialChars() {
        assertEquals("default", MediaImportValidator.sanitizePathSegment("../.."))
        assertEquals("etc_passwd", MediaImportValidator.sanitizePathSegment("../../../etc/passwd"))
        assertEquals("proj_123-abc", MediaImportValidator.sanitizePathSegment("proj_123-abc"))
        assertEquals("fallback_id", MediaImportValidator.sanitizePathSegment("   ///...   ", "fallback_id"))
        assertTrue(MediaImportValidator.sanitizePathSegment("a".repeat(200)).length <= 64)
    }

    @Test
    fun resolveConfinedDir_neverEscapesRootDirectory() {
        val tempRoot = Files.createTempDirectory("rk_davinci_phase0_test").toFile()
        try {
            val resolved = MediaImportValidator.resolveConfinedDir(tempRoot, "../../outside/secret")
            val canonicalRoot = tempRoot.canonicalFile.path
            val canonicalResolved = resolved.canonicalFile.path
            assertTrue(
                "Resolved path must stay inside root directory",
                canonicalResolved.startsWith(canonicalRoot + File.separator)
            )
            assertFalse(canonicalResolved.contains(".."))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun mimeValidation_allowsExpectedMediaAndRejectsExecutablesOrScripts() {
        assertTrue(MediaImportValidator.isAllowedVisualMime("video/mp4"))
        assertTrue(MediaImportValidator.isAllowedVisualMime("video/quicktime"))
        assertTrue(MediaImportValidator.isAllowedVisualMime("image/png"))
        assertTrue(MediaImportValidator.isAllowedVisualMime("image/jpeg"))
        assertFalse(MediaImportValidator.isAllowedVisualMime("application/vnd.android.package-archive"))
        assertFalse(MediaImportValidator.isAllowedVisualMime("text/html"))

        assertTrue(MediaImportValidator.isAllowedAudioMime("audio/mpeg"))
        assertTrue(MediaImportValidator.isAllowedAudioMime("audio/wav"))
        assertTrue(MediaImportValidator.isAllowedAudioMime("application/ogg"))
        assertFalse(MediaImportValidator.isAllowedAudioMime("application/x-sh"))
        assertFalse(MediaImportValidator.isAllowedAudioMime("video/mp4"))
    }

    @Test
    fun copyWithLimit_copiesWithinCapAndRejectsOversizedStreams() {
        val payload = ByteArray(1024) { (it % 127).toByte() }
        val out = ByteArrayOutputStream()
        val copied = MediaImportValidator.copyWithLimit(
            ByteArrayInputStream(payload),
            out,
            maxBytes = 2048L
        )
        assertEquals(1024L, copied)
        assertEquals(1024, out.size())

        try {
            MediaImportValidator.copyWithLimit(
                ByteArrayInputStream(payload),
                ByteArrayOutputStream(),
                maxBytes = 512L
            )
            fail("Expected IllegalArgumentException when stream exceeds maxBytes")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("exceeds maximum allowed size"))
        }
    }

    @Test
    fun projectJsonRecovery_preservesExistingProjectsAndRecoversFromTruncatedSnapshot() {
        val clip = TimelineClip(
            trackId = "v1",
            trackType = TrackType.VIDEO.name,
            title = "Master Scene",
            mediaPath = "/local/clip.mp4",
            startMs = 0L,
            durationMs = 4500L,
            sourceDurationMs = 4500L
        )
        val original = ProjectData(
            id = "proj_phase0_checkpoint",
            name = "RK DaVinci Checkpoint",
            clips = listOf(clip)
        )
        val json = ProjectJsonRecovery.serialize(original)
        val restored = ProjectJsonRecovery.deserialize(json)
        assertNotNull(restored)
        assertEquals("proj_phase0_checkpoint", restored!!.id)
        assertEquals("RK DaVinci Checkpoint", restored.name)
        assertEquals(1, restored.clips.size)
        assertEquals("Master Scene", restored.clips.first().title)

        // When auto-recovery snapshot is truncated, cleanly fall back to primary JSON
        val fallbackOutcome = ProjectJsonRecovery.recoverProject(
            projectId = original.id,
            projectName = original.name,
            primaryJson = json,
            recoveryJson = "{truncated-snapshot"
        )
        assertTrue(fallbackOutcome is ProjectLoadOutcome.Loaded)
        val loaded = fallbackOutcome as ProjectLoadOutcome.Loaded
        assertTrue(loaded.recoveredFromFallback)
        assertEquals("proj_phase0_checkpoint", loaded.project.id)

        // When both payloads are unreadable, preserve metadata as Corrupted without wiping data
        val corruptedOutcome = ProjectJsonRecovery.recoverProject(
            projectId = "proj_corrupt_1",
            projectName = "Recovered Draft",
            primaryJson = "{bad-primary",
            recoveryJson = "{bad-recovery"
        )
        assertTrue(corruptedOutcome is ProjectLoadOutcome.Corrupted)
        val corrupted = corruptedOutcome as ProjectLoadOutcome.Corrupted
        assertEquals("proj_corrupt_1", corrupted.projectId)
        assertEquals("Recovered Draft", corrupted.projectName)
    }

    @Test
    fun exportQueueEstimator_resetsFailedJobCleanlyOnRetry() {
        val failed = ExportQueueJob(
            id = "job_1",
            projectName = "Demo",
            status = ExportQueueStatus.FAILED.name,
            progress = 0.42f,
            errorMessage = "Transient codec busy"
        )
        val retried = ExportQueueEstimator.markJobRetry(failed)
        assertEquals(ExportQueueStatus.QUEUED.name, retried.status)
        assertEquals(0f, retried.progress, 0.0001f)
        assertEquals("", retried.errorMessage)
        assertEquals("2m 5s left", ExportQueueEstimator.formatEta(125L))
    }
}
