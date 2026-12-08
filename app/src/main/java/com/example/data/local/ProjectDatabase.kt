package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.ProjectData
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Lightweight SQLite metadata projection used on the Home screen so listing
 * a large project library NEVER deserializes full timeline JSON or decodes media at startup.
 */
data class ProjectSummary(
    val id: String,
    val name: String,
    val resolution: String,
    val aspectRatio: String,
    val frameRate: Int,
    val durationMs: Long,
    val thumbnailPath: String,
    val lastEditedAt: Long
)

sealed interface ProjectLoadOutcome {
    data class Loaded(
        val project: ProjectData,
        val recoveredFromFallback: Boolean = false
    ) : ProjectLoadOutcome

    data class Corrupted(
        val projectId: String,
        val projectName: String,
        val reason: String
    ) : ProjectLoadOutcome

    data class NotFound(val projectId: String) : ProjectLoadOutcome
}

/**
 * Pure-JVM testable JSON recovery helper for local project restoration.
 * Tries recovery snapshot first, then safely falls back to the last clean saved project JSON
 * without discarding or corrupting stored project data.
 */
object ProjectJsonRecovery {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(ProjectData::class.java)

    fun serialize(project: ProjectData): String = adapter.toJson(project)

    fun deserialize(json: String): ProjectData? =
        runCatching { adapter.fromJson(json) }.getOrNull()

    fun recoverProject(
        projectId: String,
        projectName: String,
        primaryJson: String,
        recoveryJson: String
    ): ProjectLoadOutcome {
        if (recoveryJson.isNotBlank()) {
            val fromRecovery = deserialize(recoveryJson)
            if (fromRecovery != null) {
                return ProjectLoadOutcome.Loaded(fromRecovery, recoveredFromFallback = false)
            }
            // Recovery snapshot was truncated (e.g., interrupted save) — fall back safely to primary JSON
            if (primaryJson.isNotBlank()) {
                val fromPrimary = deserialize(primaryJson)
                if (fromPrimary != null) {
                    return ProjectLoadOutcome.Loaded(fromPrimary, recoveredFromFallback = true)
                }
            }
            return ProjectLoadOutcome.Corrupted(
                projectId = projectId,
                projectName = projectName,
                reason = "Both auto-recovery snapshot and primary project data could not be parsed."
            )
        }

        if (primaryJson.isNotBlank()) {
            val fromPrimary = deserialize(primaryJson)
            if (fromPrimary != null) {
                return ProjectLoadOutcome.Loaded(fromPrimary, recoveredFromFallback = false)
            }
        }
        return ProjectLoadOutcome.Corrupted(
            projectId = projectId,
            projectName = projectName,
            reason = "Project JSON is unreadable. Raw project record has been preserved for recovery."
        )
    }
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val resolution: String,
    val aspectRatio: String,
    val frameRate: Int,
    val durationMs: Long,
    val thumbnailPath: String,
    val lastEditedAt: Long,
    val projectJson: String,
    val recoveryJson: String = ""
)

@Dao
interface ProjectDao {
    @Query("SELECT id, name, resolution, aspectRatio, frameRate, durationMs, thumbnailPath, lastEditedAt FROM projects ORDER BY lastEditedAt DESC")
    fun observeProjectSummaries(): Flow<List<ProjectSummary>>

    @Query("SELECT * FROM projects ORDER BY lastEditedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE projects SET name = :newName, projectJson = :updatedJson, lastEditedAt = :timestamp WHERE id = :id")
    suspend fun rename(id: String, newName: String, updatedJson: String, timestamp: Long)

    @Query("UPDATE projects SET recoveryJson = :recoveryJson, lastEditedAt = :timestamp WHERE id = :id")
    suspend fun saveRecovery(id: String, recoveryJson: String, timestamp: Long)
}

@Database(entities = [ProjectEntity::class], version = 1, exportSchema = false)
abstract class RKeidtDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var INSTANCE: RKeidtDatabase? = null

        fun getInstance(context: Context): RKeidtDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RKeidtDatabase::class.java,
                    "rkeidt_projects.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class ProjectRepository(
    private val dao: ProjectDao,
    private val context: Context
) {
    /**
     * Lightweight metadata flow for Home screen — zero timeline JSON deserialization, runs on Dispatchers.IO.
     */
    val projectSummaries: Flow<List<ProjectSummary>> = dao.observeProjectSummaries()
        .flowOn(Dispatchers.IO)

    /**
     * Full project list flow — deserialized strictly off the main thread on Dispatchers.IO.
     */
    val allProjects: Flow<List<ProjectData>> = dao.observeAllProjects()
        .map { list ->
            list.mapNotNull { entity ->
                ProjectJsonRecovery.deserialize(entity.projectJson)
            }
        }
        .catch { emit(emptyList()) }
        .flowOn(Dispatchers.IO)

    suspend fun loadProjectWithRecovery(id: String): ProjectLoadOutcome = withContext(Dispatchers.IO) {
        val entity = runCatching { dao.getById(id) }.getOrElse { err ->
            return@withContext ProjectLoadOutcome.Corrupted(
                projectId = id,
                projectName = "Project",
                reason = "Local database read failed: ${err.message ?: "storage unavailable"}"
            )
        } ?: return@withContext ProjectLoadOutcome.NotFound(id)

        ProjectJsonRecovery.recoverProject(
            projectId = entity.id,
            projectName = entity.name,
            primaryJson = entity.projectJson,
            recoveryJson = entity.recoveryJson
        )
    }

    suspend fun getProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        when (val outcome = loadProjectWithRecovery(id)) {
            is ProjectLoadOutcome.Loaded -> outcome.project
            else -> null
        }
    }

    suspend fun saveProject(project: ProjectData) = withContext(Dispatchers.IO) {
        val stamped = project.copy(lastEditedAt = System.currentTimeMillis())
        val json = ProjectJsonRecovery.serialize(stamped)
        dao.upsert(
            ProjectEntity(
                id = stamped.id,
                name = stamped.name,
                resolution = stamped.resolution,
                aspectRatio = stamped.aspectRatio,
                frameRate = stamped.frameRate,
                durationMs = stamped.totalDurationMs,
                thumbnailPath = stamped.thumbnailPath,
                lastEditedAt = stamped.lastEditedAt,
                projectJson = json,
                recoveryJson = ""
            )
        )
    }

    suspend fun saveRecoverySnapshot(project: ProjectData) = withContext(Dispatchers.IO) {
        val stamped = project.copy(lastEditedAt = System.currentTimeMillis())
        val json = ProjectJsonRecovery.serialize(stamped)
        val existing = dao.getById(stamped.id)
        if (existing == null) {
            saveProject(stamped)
        } else {
            dao.saveRecovery(stamped.id, json, stamped.lastEditedAt)
        }
    }

    suspend fun renameProject(id: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim().ifBlank { "Untitled Project" }.take(120)
        val current = getProject(id) ?: return@withContext
        val updated = current.copy(name = clean, lastEditedAt = System.currentTimeMillis())
        dao.rename(id, clean, ProjectJsonRecovery.serialize(updated), updated.lastEditedAt)
    }

    suspend fun duplicateProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        val source = getProject(id) ?: return@withContext null
        val copy = source.copy(
            id = "proj_" + UUID.randomUUID().toString().replace("-", "").take(12),
            name = "${source.name} (Copy)".take(120),
            lastEditedAt = System.currentTimeMillis()
        )
        saveProject(copy)
        copy
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun exportProjectJson(project: ProjectData): File = withContext(Dispatchers.IO) {
        val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
        val outFile = File(backupDir, "${safeName}_${project.id}.rkeidt.json")
        outFile.writeText(ProjectJsonRecovery.serialize(project))
        outFile
    }

    suspend fun importProjectJson(jsonText: String): ProjectData? = withContext(Dispatchers.IO) {
        val parsed = ProjectJsonRecovery.deserialize(jsonText) ?: return@withContext null
        val restored = parsed.copy(
            id = "proj_" + UUID.randomUUID().toString().replace("-", "").take(12),
            lastEditedAt = System.currentTimeMillis()
        )
        saveProject(restored)
        restored
    }
}
