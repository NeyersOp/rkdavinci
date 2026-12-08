package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.ProjectData
import com.example.startup.NetworkResiliencePolicy
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val planTier: String = "FREE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudProjectDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val localProjectId: String = "",
    val name: String = "",
    val resolution: String = "1080P",
    val aspectRatio: String = "9:16",
    val frameRate: Long = 30L,
    val durationMs: Long = 0L,
    val trackCount: Long = 0L,
    val clipCount: Long = 0L,
    val colorPreset: String = "Neutral",
    val clipTitles: List<String> = emptyList(),
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudProjectsRepository(
    private val dbProvider: () -> FirebaseFirestore?,
    private val authProvider: () -> FirebaseAuth? = { runCatching { Firebase.auth }.getOrNull() }
) {
    constructor(context: Context) : this(
        dbProvider = {
            runCatching {
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            }.getOrNull()
        }
    )

    constructor(db: FirebaseFirestore, auth: FirebaseAuth = Firebase.auth) : this(
        dbProvider = { db },
        authProvider = { auth }
    )

    private val dbOrNull: FirebaseFirestore?
        get() = dbProvider()

    private val authOrNull: FirebaseAuth?
        get() = authProvider()

    private fun requireDb(): FirebaseFirestore =
        dbOrNull ?: throw IllegalStateException("Cloud database is currently unavailable. Local editing remains active.")

    private fun requireUserId(): String {
        val uid = authOrNull?.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfileDoc?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val db = requireDb()
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && authOrNull?.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        var path = "users/unknown"
        return NetworkResiliencePolicy.executeWithTimeoutAndRetry<Unit>(
            operationName = "firestore_ensure_profile",
            timeoutMs = NetworkResiliencePolicy.FIRESTORE_OP_TIMEOUT_MS,
            maxRetries = 1
        ) {
            val db = requireDb()
            val user = authOrNull?.currentUser ?: error("User not signed in")
            val uid = user.uid
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "RK DaVinci Editor").take(80)
            val safeEmail = user.email?.take(160)
            val safePhoto = user.photoUrl?.toString()?.take(500)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "planTier" to "FREE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updateMap = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            }
            Unit
        }.onFailure { err ->
            if (err is Exception && err !is CancellationException) {
                handleFirestoreError(err, OperationType.WRITE, path)
            }
        }
    }

    suspend fun updatePlanTier(tier: String): Result<Unit> {
        var path = "users/unknown"
        return NetworkResiliencePolicy.executeWithTimeoutAndRetry<Unit>(
            operationName = "firestore_update_tier",
            timeoutMs = NetworkResiliencePolicy.FIRESTORE_OP_TIMEOUT_MS,
            maxRetries = 1
        ) {
            val db = requireDb()
            val uid = requireUserId()
            val safeTier = if (tier == "PRO") "PRO" else "FREE"
            path = "users/$uid"
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "planTier" to safeTier,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Unit
        }.onFailure { err ->
            if (err is Exception && err !is CancellationException) {
                handleFirestoreError(err, OperationType.UPDATE, path)
            }
        }
    }

    fun observeCloudProjects(userId: String): Flow<List<CloudProjectDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val db = requireDb()
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudProjectDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && authOrNull?.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncProjectToCloud(project: ProjectData, notes: String? = null): Result<Unit> {
        var docPath = "users/unknown/projects/${project.id}"
        return NetworkResiliencePolicy.executeWithTimeoutAndRetry<Unit>(
            operationName = "firestore_sync_project",
            timeoutMs = NetworkResiliencePolicy.FIRESTORE_OP_TIMEOUT_MS,
            maxRetries = 1
        ) {
            val db = requireDb()
            val uid = requireUserId()
            val safeId = project.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "proj_default" }
            val docRef = db.collection("users").document(uid).collection("projects").document(safeId)
            docPath = docRef.path
            val allowedRes = setOf("480P", "720P", "1080P", "1440P", "4K")
            val allowedAspect = setOf("16:9", "9:16", "1:1", "4:5", "21:9")
            val cleanRes = if (project.resolution in allowedRes) project.resolution else "1080P"
            val cleanAspect = if (project.aspectRatio in allowedAspect) project.aspectRatio else "9:16"
            val cleanName = project.name.trim().ifBlank { "Untitled Project" }.take(120)
            val cleanPreset = project.colorGrade.presetName.trim().ifBlank { "Neutral" }.take(80)
            val cleanClipTitles = project.clips.take(50).map { it.title.take(60) }
            val cleanNotes = notes?.trim()?.take(500)?.ifBlank { null }

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "localProjectId" to safeId,
                    "name" to cleanName,
                    "resolution" to cleanRes,
                    "aspectRatio" to cleanAspect,
                    "frameRate" to project.frameRate.coerceIn(1, 120),
                    "durationMs" to project.totalDurationMs.coerceIn(0L, 86_400_000L),
                    "trackCount" to project.tracks.size.coerceIn(0, 64),
                    "clipCount" to project.clips.size.coerceIn(0, 500),
                    "colorPreset" to cleanPreset,
                    "clipTitles" to cleanClipTitles,
                    "notes" to cleanNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "name" to cleanName,
                    "resolution" to cleanRes,
                    "aspectRatio" to cleanAspect,
                    "frameRate" to project.frameRate.coerceIn(1, 120),
                    "durationMs" to project.totalDurationMs.coerceIn(0L, 86_400_000L),
                    "trackCount" to project.tracks.size.coerceIn(0, 64),
                    "clipCount" to project.clips.size.coerceIn(0, 500),
                    "colorPreset" to cleanPreset,
                    "clipTitles" to cleanClipTitles,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Unit
        }.onFailure { err ->
            if (err is Exception && err !is CancellationException) {
                handleFirestoreError(err, OperationType.WRITE, docPath)
            }
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId"
        return NetworkResiliencePolicy.executeWithTimeoutAndRetry<Unit>(
            operationName = "firestore_delete_project",
            timeoutMs = NetworkResiliencePolicy.FIRESTORE_OP_TIMEOUT_MS,
            maxRetries = 1
        ) {
            val db = requireDb()
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "projectId cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Unit
        }.onFailure { err ->
            if (err is Exception && err !is CancellationException) {
                handleFirestoreError(err, OperationType.DELETE, docPath)
            }
        }
    }
}
