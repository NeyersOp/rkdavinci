package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.RKeidtApp
import com.example.data.firebase.CloudProjectDoc
import com.example.data.firebase.CloudProjectsRepository
import com.example.data.firebase.UserProfileDoc
import com.example.data.local.ProjectRepository
import com.example.data.local.ProjectSummary
import com.example.data.network.NetworkMonitor
import com.example.data.network.QueuedOnlineAction
import com.example.data.preferences.GuestSessionPolicy
import com.example.data.preferences.SettingsRepository
import com.example.media.EffectsRegistry
import com.example.media.MediaImportEngine
import com.example.media.StudioTemplateDefinition
import com.example.media.TemplatesRegistry
import com.example.media.TransitionsRegistry
import com.example.startup.StartupPerformanceMonitor
import com.example.model.AppliedEffectInstance
import com.example.model.AspectRatioOption
import com.example.model.ColorGradeState
import com.example.model.ProjectData
import com.example.model.TextAnimationPreset
import com.example.model.TextStyleData
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.ui.components.LoadingPreviewKind
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "HomeViewModel"

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class CinematicLoadingTask(
    val active: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val progress: Float? = null,
    val previewKind: LoadingPreviewKind = LoadingPreviewKind.EFFECT_COMPARE,
    val cancellable: Boolean = true
)

data class VideoTemplateItem(
    val id: String,
    val title: String,
    val category: String,
    val durationSec: Int,
    val aspectRatio: AspectRatioOption,
    val colorStart: Int,
    val colorEnd: Int,
    val accent: Int,
    val titleOverlay: String,
    val colorPreset: String
)

data class StockMediaItem(
    val id: String,
    val title: String,
    val category: String,
    val durationSec: Int,
    val colorStart: Int,
    val colorEnd: Int,
    val accent: Int
)

class HomeViewModel(
    private val projectRepository: ProjectRepository,
    private val cloudProjectsRepository: CloudProjectsRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaImportEngine: MediaImportEngine,
    private val networkMonitor: NetworkMonitor,
    private val currentUserId: String
) : ViewModel() {

    private val isOfflineSession: Boolean = GuestSessionPolicy.isGuestUserId(currentUserId)
    val isGuestSession: Boolean = isOfflineSession

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val forceOfflineMode: StateFlow<Boolean> = networkMonitor.forceOfflineMode
    val pendingQueue: StateFlow<List<QueuedOnlineAction>> = networkMonitor.pendingQueue

    private val _databaseError = MutableStateFlow<String?>(null)
    val databaseError: StateFlow<String?> = _databaseError.asStateFlow()

    /**
     * Lightweight SQLite metadata projection for Home screen: zero timeline JSON deserialization
     * and zero video decoding at launch, even with a large project library.
     */
    val projectSummaries: StateFlow<List<ProjectSummary>> = projectRepository.projectSummaries
        .catch { err ->
            Log.w(TAG, "Local project database query failed: ${err::class.java.simpleName}")
            _databaseError.value = "Local project index temporarily unavailable. Tap Retry or create a new project."
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val localProjects: StateFlow<List<ProjectData>> = projectRepository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userProfileState: StateFlow<CloudUiState<UserProfileDoc?>> =
        if (isOfflineSession) {
            flowOf<CloudUiState<UserProfileDoc?>>(CloudUiState.Success(null))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Success(null))
        } else {
            cloudProjectsRepository.observeUserProfile(currentUserId)
                .map<UserProfileDoc?, CloudUiState<UserProfileDoc?>> { CloudUiState.Success(it) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    Log.w(TAG, "Error observing user profile", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load user profile"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    val cloudProjectsState: StateFlow<CloudUiState<List<CloudProjectDoc>>> =
        if (isOfflineSession) {
            flowOf<CloudUiState<List<CloudProjectDoc>>>(
                CloudUiState.Error("Cloud Projects require a Google account to securely sync across devices. Your Guest projects stay saved locally on this device.")
            ).stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                CloudUiState.Error("Cloud Projects require a Google account to sync across devices.")
            )
        } else {
            cloudProjectsRepository.observeCloudProjects(currentUserId)
                .map<List<CloudProjectDoc>, CloudUiState<List<CloudProjectDoc>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    Log.w(TAG, "Error observing cloud projects", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load cloud projects"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _loadingTask = MutableStateFlow(CinematicLoadingTask())
    val loadingTask: StateFlow<CinematicLoadingTask> = _loadingTask.asStateFlow()

    private var activeLoadingJob: Job? = null

    fun cancelActiveLoadingTask() {
        activeLoadingJob?.cancel()
        activeLoadingJob = null
        _isBusy.value = false
        _loadingTask.value = CinematicLoadingTask()
        _statusMessage.value = "Operation cancelled."
    }

    val studioTemplates: List<StudioTemplateDefinition>
        get() = TemplatesRegistry.allTemplates()

    val templates: List<VideoTemplateItem> = listOf(
        VideoTemplateItem(
            id = "tpl_cinema_neon_opener",
            title = "Neon Noir Cinema Opener",
            category = "Cinematic",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            colorStart = 0xFF140308.toInt(),
            colorEnd = 0xFF450618.toInt(),
            accent = 0xFFFF102A.toInt(),
            titleOverlay = "RK DAVINCI",
            colorPreset = "Crimson Noir"
        ),
        VideoTemplateItem(
            id = "tpl_shorts_fast_hook",
            title = "YouTube Shorts Viral Hook",
            category = "Shorts",
            durationSec = 6,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            colorStart = 0xFF1A040C.toInt(),
            colorEnd = 0xFF4F071E.toInt(),
            accent = 0xFFFF102A.toInt(),
            titleOverlay = "WAIT FOR THE RESULT",
            colorPreset = "Vibrant Punch"
        ),
        VideoTemplateItem(
            id = "tpl_reels_aesthetic_cut",
            title = "Aesthetic Crimson Reel",
            category = "Reels",
            durationSec = 8,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            colorStart = 0xFF21120B.toInt(),
            colorEnd = 0xFF522916.toInt(),
            accent = 0xFFF59E0B.toInt(),
            titleOverlay = "GOLDEN HOUR",
            colorPreset = "Warm Film"
        ),
        VideoTemplateItem(
            id = "tpl_promo_luxury_drop",
            title = "Luxury Dark Product Promo",
            category = "Promo",
            durationSec = 8,
            aspectRatio = AspectRatioOption.SQUARE_1_1,
            colorStart = 0xFF0B0B0F.toInt(),
            colorEnd = 0xFF290812.toInt(),
            accent = 0xFFFFC107.toInt(),
            titleOverlay = "LIMITED EDITION",
            colorPreset = "Obsidian Gold"
        )
    )

    val stockClips: List<StockMediaItem> = listOf(
        StockMediaItem("stk_red_pulse", "Crimson Neon Pulse", "Abstract", 4, 0xFF1A0208.toInt(), 0xFF59041B.toInt(), 0xFFFF003C.toInt()),
        StockMediaItem("stk_midnight_blue", "Midnight Studio Haze", "Background", 4, 0xFF070C1F.toInt(), 0xFF1A1038.toInt(), 0xFF6366F1.toInt()),
        StockMediaItem("stk_emerald_cyber", "Emerald Matrix Wave", "Sci-Fi", 4, 0xFF041A15.toInt(), 0xFF0F3D34.toInt(), 0xFF10B981.toInt()),
        StockMediaItem("stk_sunset_film", "Golden Hour Bokeh", "Cinematic", 4, 0xFF2B1106.toInt(), 0xFF571E0B.toInt(), 0xFFF59E0B.toInt())
    )

    init {
        if (!isOfflineSession && networkMonitor.isEffectivelyOnline) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                StartupPerformanceMonitor.loadingManager.executeWithWatchdog(
                    taskId = "home_ensure_profile",
                    label = "Syncing editor profile",
                    timeoutMs = 8_000L,
                    optional = true
                ) {
                    cloudProjectsRepository.ensureUserProfile()
                }
            }
        }
    }

    fun dismissDatabaseError() {
        _databaseError.value = null
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun setStatusMessage(message: String) {
        _statusMessage.value = message
    }

    fun createEmptyProject(name: String = "New Edit", onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val project = ProjectData(
                name = name.trim().ifBlank { "Untitled Project" },
                resolution = settings.defaultResolution,
                frameRate = settings.defaultFrameRate,
                previewQuality = settings.previewQuality
            )
            projectRepository.saveProject(project)
            onCreated(project.id)
        }
    }

    fun createProjectFromMediaUris(uris: List<Uri>, onCreated: (String) -> Unit) {
        activeLoadingJob?.cancel()
        activeLoadingJob = viewModelScope.launch {
            _isBusy.value = true
            _loadingTask.value = CinematicLoadingTask(
                active = true,
                title = "Importing ${uris.size} Media File(s)",
                subtitle = "Analyzing codecs, waveforms, and generating timeline thumbnails...",
                progress = 0f,
                previewKind = LoadingPreviewKind.FOOTAGE_PLAYBACK,
                cancellable = true
            )
            try {
                val settings = settingsRepository.settingsFlow.first()
                val baseProject = ProjectData(
                    name = "Edit ${projectSummaries.value.size + 1}",
                    resolution = settings.defaultResolution,
                    frameRate = settings.defaultFrameRate,
                    previewQuality = settings.previewQuality
                )
                val v1 = baseProject.tracks.first { it.type == TrackType.VIDEO.name }
                val clips = mutableListOf<TimelineClip>()
                var cursorMs = 0L
                val total = uris.size.coerceAtLeast(1)
                uris.forEachIndexed { idx, uri ->
                    _loadingTask.value = _loadingTask.value.copy(
                        subtitle = "Importing clip ${idx + 1} of $total...",
                        progress = idx.toFloat() / total.toFloat()
                    )
                    val clip = mediaImportEngine.importVisualMedia(
                        uri = uri,
                        projectId = baseProject.id,
                        trackId = v1.id,
                        startMs = cursorMs
                    )
                    clips.add(clip)
                    cursorMs += clip.durationMs
                    _loadingTask.value = _loadingTask.value.copy(
                        progress = (idx + 1).toFloat() / total.toFloat()
                    )
                }
                val thumb = clips.firstOrNull()?.thumbnailPaths?.firstOrNull()
                    ?: clips.firstOrNull()?.mediaPath.orEmpty()
                val finalProject = baseProject.copy(
                    clips = clips,
                    thumbnailPath = thumb
                )
                projectRepository.saveProject(finalProject)
                onCreated(finalProject.id)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Import media failed", e)
                _statusMessage.value = e.localizedMessage ?: "Failed to import selected media."
            } finally {
                _isBusy.value = false
                _loadingTask.value = CinematicLoadingTask()
            }
        }
    }

    fun createProjectFromStudioTemplate(
        template: StudioTemplateDefinition,
        onCreated: (String) -> Unit
    ) {
        activeLoadingJob?.cancel()
        activeLoadingJob = viewModelScope.launch {
            _isBusy.value = true
            TemplatesRegistry.recordUsage(template.id)
            val totalSteps = template.mediaSlots.size + 2
            var doneSteps = 0
            _loadingTask.value = CinematicLoadingTask(
                active = true,
                title = "Building '${template.title}'",
                subtitle = "Preparing ${template.mediaSlots.size} replaceable media slots, titles & effects...",
                progress = 0f,
                previewKind = LoadingPreviewKind.TEMPLATE_REEL,
                cancellable = true
            )
            try {
                val settings = settingsRepository.settingsFlow.first()
                val base = ProjectData(
                    name = template.title,
                    resolution = settings.defaultResolution,
                    aspectRatio = template.aspectRatio.label,
                    frameRate = settings.defaultFrameRate,
                    previewQuality = settings.previewQuality,
                    colorGrade = ColorGradeState(
                        presetName = template.colorPreset,
                        contrast = 1.12f,
                        saturation = 1.14f
                    )
                )
                val v1 = base.tracks.first { it.type == TrackType.VIDEO.name }
                val t1 = base.tracks.first { it.type == TrackType.TEXT.name }
                val a1 = base.tracks.first { it.type == TrackType.AUDIO.name }

                val (w, h) = when (template.aspectRatio) {
                    AspectRatioOption.LANDSCAPE_16_9 -> 1280 to 720
                    AspectRatioOption.SQUARE_1_1 -> 720 to 720
                    AspectRatioOption.SOCIAL_4_5 -> 720 to 900
                    else -> 720 to 1280
                }

                val transitionDef = TransitionsRegistry.findById(template.transitionId)
                    ?: TransitionsRegistry.transitions.value.first()
                val appliedEffects = template.effectIds.mapNotNull { eid ->
                    EffectsRegistry.findById(eid)?.let { def ->
                        AppliedEffectInstance(
                            effectId = def.id,
                            name = def.name,
                            category = def.category.name,
                            intensity = def.defaultIntensity
                        )
                    }
                }

                val builtClips = mutableListOf<TimelineClip>()
                var cursorMs = 0L
                template.mediaSlots.forEachIndexed { idx, slot ->
                    _loadingTask.value = _loadingTask.value.copy(
                        subtitle = "Synthesizing slot ${idx + 1}/${template.mediaSlots.size}: ${slot.label}",
                        progress = doneSteps.toFloat() / totalSteps.toFloat()
                    )
                    val mp4 = mediaImportEngine.synthesizeStockClipMp4(
                        projectId = base.id,
                        title = slot.label,
                        colorStart = slot.colorStart,
                        colorEnd = slot.colorEnd,
                        accentColor = slot.accent,
                        durationSec = slot.durationSec,
                        width = w,
                        height = h
                    )
                    val videoClip = mediaImportEngine.buildVideoClipFromFile(
                        file = mp4,
                        title = "${idx + 1}. ${slot.label}",
                        projectId = base.id,
                        trackId = v1.id,
                        startMs = cursorMs
                    ).copy(
                        transitionIn = if (idx == 0) TransitionType.FADE.name else transitionDef.id,
                        transitionId = if (idx == 0) "fade" else transitionDef.id,
                        transitionDurationMs = transitionDef.defaultDurationMs,
                        transitionDirection = transitionDef.defaultDirection.name,
                        effectsStack = appliedEffects
                    )
                    builtClips.add(videoClip)
                    cursorMs += videoClip.durationMs
                    doneSteps++
                    _loadingTask.value = _loadingTask.value.copy(
                        progress = doneSteps.toFloat() / totalSteps.toFloat()
                    )
                }

                // Synthesize matching beat audio track
                _loadingTask.value = _loadingTask.value.copy(
                    subtitle = "Generating synchronized audio bed (${template.audioPreset})...",
                    progress = doneSteps.toFloat() / totalSteps.toFloat()
                )
                val totalSec = (cursorMs / 1000f).coerceAtLeast(3f)
                val sfxFile = mediaImportEngine.synthesizeSfxWav(
                    projectId = base.id,
                    preset = template.audioPreset,
                    durationSec = totalSec
                )
                val audioClip = mediaImportEngine.buildAudioClipFromFile(
                    file = sfxFile,
                    title = template.audioPreset,
                    trackId = a1.id,
                    startMs = 0L
                )
                builtClips.add(audioClip)
                doneSteps++

                // Add editable text overlays
                _loadingTask.value = _loadingTask.value.copy(
                    subtitle = "Placing ${template.textOverlays.size} editable text overlay(s)...",
                    progress = doneSteps.toFloat() / totalSteps.toFloat()
                )
                template.textOverlays.forEach { textSlot ->
                    val clampedStart = textSlot.startMs.coerceIn(0L, (cursorMs - 500L).coerceAtLeast(0L))
                    val clampedDur = textSlot.durationMs.coerceIn(1000L, (cursorMs - clampedStart).coerceAtLeast(1000L))
                    builtClips.add(
                        TimelineClip(
                            trackId = t1.id,
                            trackType = TrackType.TEXT.name,
                            title = textSlot.label,
                            startMs = clampedStart,
                            durationMs = clampedDur,
                            sourceDurationMs = clampedDur,
                            offsetY = (textSlot.positionY - 0.5f) * 0.8f,
                            textStyle = TextStyleData(
                                content = textSlot.defaultText,
                                presetName = textSlot.presetName,
                                fontSizeSp = textSlot.fontSizeSp,
                                animation = textSlot.animation.name
                            )
                        )
                    )
                }

                val firstVideoThumb = builtClips
                    .firstOrNull { it.trackType == TrackType.VIDEO.name }
                    ?.thumbnailPaths?.firstOrNull().orEmpty()
                val ready = base.copy(
                    clips = builtClips,
                    thumbnailPath = firstVideoThumb
                )
                projectRepository.saveProject(ready)
                _loadingTask.value = _loadingTask.value.copy(progress = 1f)
                onCreated(ready.id)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Studio template generation failed", e)
                _statusMessage.value = e.localizedMessage ?: "Failed to initialize template."
            } finally {
                _isBusy.value = false
                _loadingTask.value = CinematicLoadingTask()
            }
        }
    }

    fun createProjectFromTemplate(template: VideoTemplateItem, onCreated: (String) -> Unit) {
        val studioMatch = TemplatesRegistry.byId(template.id)
        if (studioMatch != null) {
            createProjectFromStudioTemplate(studioMatch, onCreated)
            return
        }
        createProjectFromStudioTemplate(
            TemplatesRegistry.allTemplates().first(),
            onCreated
        )
    }

    fun createProjectFromStock(stock: StockMediaItem, onCreated: (String) -> Unit) {
        activeLoadingJob?.cancel()
        activeLoadingJob = viewModelScope.launch {
            _isBusy.value = true
            _loadingTask.value = CinematicLoadingTask(
                active = true,
                title = "Preparing '${stock.title}'",
                subtitle = "Synthesizing high-bitrate stock footage clip...",
                progress = null,
                previewKind = LoadingPreviewKind.FOOTAGE_PLAYBACK,
                cancellable = true
            )
            try {
                val base = ProjectData(name = stock.title)
                val v1 = base.tracks.first { it.type == TrackType.VIDEO.name }
                val mp4 = mediaImportEngine.synthesizeStockClipMp4(
                    projectId = base.id,
                    title = stock.title,
                    colorStart = stock.colorStart,
                    colorEnd = stock.colorEnd,
                    accentColor = stock.accent,
                    durationSec = stock.durationSec
                )
                val videoClip = mediaImportEngine.buildVideoClipFromFile(
                    file = mp4,
                    title = stock.title,
                    projectId = base.id,
                    trackId = v1.id,
                    startMs = 0L
                )
                val ready = base.copy(
                    clips = listOf(videoClip),
                    thumbnailPath = videoClip.thumbnailPaths.firstOrNull().orEmpty()
                )
                projectRepository.saveProject(ready)
                onCreated(ready.id)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Stock clip creation failed", e)
                _statusMessage.value = e.localizedMessage ?: "Failed to create stock project."
            } finally {
                _isBusy.value = false
                _loadingTask.value = CinematicLoadingTask()
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            projectRepository.renameProject(projectId, newName)
            _statusMessage.value = "Project renamed."
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val copy = projectRepository.duplicateProject(projectId)
            _statusMessage.value = if (copy != null) "Duplicated '${copy.name}'." else "Could not duplicate project."
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepository.deleteProject(projectId)
            _statusMessage.value = "Project deleted."
        }
    }

    fun syncProjectToCloud(project: ProjectData) {
        viewModelScope.launch {
            if (isOfflineSession || !networkMonitor.isEffectivelyOnline) {
                networkMonitor.enqueueOfflineAction(
                    QueuedOnlineAction(
                        id = UUID.randomUUID().toString(),
                        type = "CLOUD_BACKUP",
                        label = "Backup '${project.name}'",
                        projectId = project.id
                    )
                )
                _statusMessage.value = if (isOfflineSession) {
                    "Guest Mode: '${project.name}' is saved locally and queued for Cloud Backup once you link a Google account."
                } else {
                    "Offline Mode: '${project.name}' queued for Cloud Backup once online."
                }
                return@launch
            }
            val res = cloudProjectsRepository.syncProjectToCloud(project)
            _statusMessage.value = if (res.isSuccess) {
                "Backed up '${project.name}' to Cloud Projects."
            } else {
                "Cloud backup failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun syncProjectToCloudById(projectId: String, fallbackName: String) {
        viewModelScope.launch {
            val loaded = projectRepository.getProject(projectId)
            if (loaded != null) {
                syncProjectToCloud(loaded)
            } else {
                _statusMessage.value = "Could not load '$fallbackName' for cloud backup."
            }
        }
    }

    /**
     * Non-destructively migrates/backs up all existing local Room projects to Firestore
     * after a Guest user links their Google account (or manually triggers a sync).
     * Never overwrites or deletes any local projects.
     */
    fun migrateLocalProjectsToCloud(onComplete: (syncedCount: Int, totalCount: Int) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            if (isOfflineSession || !networkMonitor.isEffectivelyOnline) {
                onComplete(0, projectSummaries.value.size)
                return@launch
            }
            runCatching { cloudProjectsRepository.ensureUserProfile() }
            val projects = projectRepository.allProjects.first()
            var synced = 0
            for (proj in projects) {
                val res = cloudProjectsRepository.syncProjectToCloud(proj)
                if (res.isSuccess) synced++
            }
            // Clear any queued backup entries that are now backed up
            val queued = networkMonitor.pendingQueue.value
            for (item in queued) {
                if (item.type == "CLOUD_BACKUP") {
                    networkMonitor.removeQueuedAction(item.id)
                }
            }
            onComplete(synced, projects.size)
        }
    }

    fun flushOfflineQueue() {
        viewModelScope.launch {
            if (isOfflineSession || !networkMonitor.isEffectivelyOnline) {
                _statusMessage.value = if (isOfflineSession) {
                    "Sign in with Google in Settings to sync queued Cloud Backups."
                } else {
                    "Connect to internet to sync queued actions."
                }
                return@launch
            }
            val items = networkMonitor.pendingQueue.value
            if (items.isEmpty()) {
                _statusMessage.value = "No queued cloud actions."
                return@launch
            }
            var synced = 0
            for (item in items) {
                if (item.type == "CLOUD_BACKUP") {
                    val proj = projectRepository.getProject(item.projectId)
                    if (proj != null && cloudProjectsRepository.syncProjectToCloud(proj).isSuccess) {
                        networkMonitor.removeQueuedAction(item.id)
                        synced++
                    }
                }
            }
            _statusMessage.value = "Synced $synced queued project(s) to Cloud."
        }
    }

    fun deleteCloudProject(cloudProjectId: String) {
        viewModelScope.launch {
            if (isOfflineSession) {
                _statusMessage.value = "Sign in with Google to manage Cloud Projects."
                return@launch
            }
            val res = cloudProjectsRepository.deleteCloudProject(cloudProjectId)
            _statusMessage.value = if (res.isSuccess) {
                "Removed cloud backup."
            } else {
                "Delete failed: ${res.exceptionOrNull()?.localizedMessage ?: "Error"}"
            }
        }
    }

    fun restoreCloudProjectLocally(doc: CloudProjectDoc, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            val existing = projectRepository.getProject(doc.localProjectId)
            if (existing != null) {
                onOpened(existing.id)
                return@launch
            }
            val restored = ProjectData(
                id = doc.localProjectId.ifBlank { doc.id },
                name = doc.name.ifBlank { "Restored Cloud Edit" },
                resolution = doc.resolution,
                aspectRatio = doc.aspectRatio,
                frameRate = doc.frameRate.toInt().coerceIn(24, 60),
                colorGrade = ColorGradeState(presetName = doc.colorPreset)
            )
            projectRepository.saveProject(restored)
            _statusMessage.value = "Restored '${restored.name}' from Cloud."
            onOpened(restored.id)
        }
    }

    fun toggleProTier(currentlyPro: Boolean) {
        viewModelScope.launch {
            if (isOfflineSession) {
                _statusMessage.value = "Sign in with Google to sync your Pro badge across devices. All local editing tools are already unlocked."
                return@launch
            }
            val next = if (currentlyPro) "FREE" else "PRO"
            val res = cloudProjectsRepository.updatePlanTier(next)
            _statusMessage.value = if (res.isSuccess) {
                if (next == "PRO") "RK DaVinci Pro workspace unlocked." else "Switched to Standard plan."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Plan update failed."
            }
        }
    }

    fun exportProjectBackupFileById(projectId: String) {
        viewModelScope.launch {
            val loaded = projectRepository.getProject(projectId)
            if (loaded == null) {
                _statusMessage.value = "Could not load project for JSON backup."
                return@launch
            }
            exportProjectBackupFile(loaded)
        }
    }

    fun exportProjectBackupFile(project: ProjectData) {
        viewModelScope.launch {
            runCatching { projectRepository.exportProjectJson(project) }
                .onSuccess { file -> _statusMessage.value = "Saved local backup: ${file.name}" }
                .onFailure { _statusMessage.value = "Backup failed: ${it.localizedMessage}" }
        }
    }

    fun importProjectBackupJson(jsonText: String, onImported: (String) -> Unit) {
        viewModelScope.launch {
            val project = projectRepository.importProjectJson(jsonText)
            if (project != null) {
                _statusMessage.value = "Imported project '${project.name}'."
                onImported(project.id)
            } else {
                _statusMessage.value = "Invalid RK DaVinci project JSON file."
            }
        }
    }

    companion object {
        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as RKeidtApp
                val c = app.container
                HomeViewModel(
                    projectRepository = c.projectRepository,
                    cloudProjectsRepository = c.cloudProjectsRepository,
                    settingsRepository = c.settingsRepository,
                    mediaImportEngine = c.mediaImportEngine,
                    networkMonitor = c.networkMonitor,
                    currentUserId = currentUserId
                )
            }
        }
    }
}
