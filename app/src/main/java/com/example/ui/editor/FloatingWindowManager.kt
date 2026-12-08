package com.example.ui.editor

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * All 16 independently floatable, movable, and 8-direction resizable RKeidt editor panels,
 * including the dedicated floating Deliver / Export window.
 */
enum class FloatingPanelType(
    val title: String,
    val defaultWidthDp: Float,
    val defaultHeightDp: Float,
    val minWidthDp: Float = 185f,
    val minHeightDp: Float = 135f
) {
    EXPORT_DELIVER("Deliver & Export", 315f, 360f, 240f, 220f),
    VIDEO_PREVIEW("Video Preview", 280f, 210f, 190f, 145f),
    TIMELINE("Timeline", 320f, 210f, 220f, 150f),
    MEDIA_BROWSER("Media Browser", 260f, 240f, 195f, 145f),
    INSPECTOR("Inspector", 270f, 260f, 200f, 155f),
    COLOR_WHEELS("Color Wheels", 290f, 270f, 210f, 170f),
    CURVES("Color Curves", 285f, 260f, 210f, 170f),
    HDR_CONTROLS("HDR Controls", 290f, 265f, 210f, 165f),
    COLOR_NODES("Color Nodes", 300f, 250f, 215f, 165f),
    EFFECTS_LIBRARY("Effects Library", 270f, 260f, 200f, 155f),
    AUDIO_MIXER("Audio Mixer", 270f, 250f, 200f, 155f),
    FUSION_NODES("Fusion Editor", 300f, 245f, 215f, 165f),
    COLOR_SCOPES("Color Scopes", 260f, 210f, 185f, 140f),
    TRANSITIONS_LIBRARY("Transitions", 270f, 250f, 200f, 155f),
    KEYFRAME_EDITOR("Keyframes", 275f, 240f, 200f, 155f),
    AI_ASSISTANT("AI Assistant", 270f, 240f, 195f, 155f)
}

enum class ToolbarPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top"),
    LEFT("Left"),
    RIGHT("Right")
}

enum class SidePanelSide(val label: String) {
    LEFT("Left"),
    RIGHT("Right")
}

enum class NavBarPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top")
}

/**
 * CapCut + DaVinci Resolve-inspired workspace layout presets.
 */
enum class WorkspaceLayoutPreset(val label: String, val description: String) {
    COMPACT_MOBILE("Compact Mobile", "Large preview, compact toolbar, collapsible timeline & minimal side panels"),
    STANDARD_MOBILE("Standard Mobile", "Balanced preview, bottom nav, timeline below preview & collapsible side panel"),
    PRO_LANDSCAPE("Professional Landscape", "Large preview, left media browser, right inspector & bottom multitrack timeline"),
    COLOR_GRADING("Color Grading", "Large viewer with Color Wheels, Scopes & Curves focus"),
    FUSION_VFX("Fusion Layout", "Expanded node graph & VFX inspector workspace"),
    CUSTOM("Custom Workspace", "User-customized panels, toolbar/nav placement & floating windows")
}

@JsonClass(generateAdapter = true)
data class SavedWorkspaceLayout(
    val presetName: String = WorkspaceLayoutPreset.STANDARD_MOBILE.name,
    val customName: String = "My Custom Studio",
    val uiScale: Float = 1.0f,
    val uiDensity: String = "Standard",
    val previewWeight: Float = 0.42f,
    val timelineHeightFactor: Float = 0.46f,
    val leftPanelWeight: Float = 0.28f,
    val inspectorWeight: Float = 0.28f,
    val sidebarWidthDp: Int = 66,
    val toolbarPosition: String = ToolbarPosition.BOTTOM.name,
    val sidePanelSide: String = SidePanelSide.LEFT.name,
    val navBarPosition: String = NavBarPosition.BOTTOM.name,
    val showSidebar: Boolean = true,
    val showInspector: Boolean = true,
    val showMediaBrowser: Boolean = true,
    val showTimeline: Boolean = true,
    val showToolbar: Boolean = true,
    val floatingWindowsJson: String = ""
)

object WorkspaceLayoutPresetEngine {
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val layoutAdapter = moshi.adapter(SavedWorkspaceLayout::class.java)

    fun presetConfig(preset: WorkspaceLayoutPreset): SavedWorkspaceLayout = when (preset) {
        WorkspaceLayoutPreset.COMPACT_MOBILE -> SavedWorkspaceLayout(
            presetName = preset.name,
            customName = "Compact Mobile",
            uiScale = 0.85f,
            uiDensity = "Compact",
            previewWeight = 0.50f,
            timelineHeightFactor = 0.40f,
            leftPanelWeight = 0.22f,
            inspectorWeight = 0.22f,
            sidebarWidthDp = 54,
            toolbarPosition = ToolbarPosition.BOTTOM.name,
            sidePanelSide = SidePanelSide.LEFT.name,
            navBarPosition = NavBarPosition.BOTTOM.name,
            showSidebar = false,
            showInspector = false,
            showMediaBrowser = false,
            showTimeline = true,
            showToolbar = true
        )
        WorkspaceLayoutPreset.STANDARD_MOBILE -> SavedWorkspaceLayout(
            presetName = preset.name,
            customName = "Standard Mobile",
            uiScale = 1.0f,
            uiDensity = "Standard",
            previewWeight = 0.42f,
            timelineHeightFactor = 0.46f,
            leftPanelWeight = 0.28f,
            inspectorWeight = 0.28f,
            sidebarWidthDp = 66,
            toolbarPosition = ToolbarPosition.BOTTOM.name,
            sidePanelSide = SidePanelSide.LEFT.name,
            navBarPosition = NavBarPosition.BOTTOM.name,
            showSidebar = true,
            showInspector = true,
            showMediaBrowser = true,
            showTimeline = true,
            showToolbar = true
        )
        WorkspaceLayoutPreset.PRO_LANDSCAPE -> SavedWorkspaceLayout(
            presetName = preset.name,
            customName = "Professional Landscape",
            uiScale = 0.95f,
            uiDensity = "Compact",
            previewWeight = 0.48f,
            timelineHeightFactor = 0.44f,
            leftPanelWeight = 0.25f,
            inspectorWeight = 0.26f,
            sidebarWidthDp = 60,
            toolbarPosition = ToolbarPosition.BOTTOM.name,
            sidePanelSide = SidePanelSide.LEFT.name,
            navBarPosition = NavBarPosition.TOP.name,
            showSidebar = true,
            showInspector = true,
            showMediaBrowser = true,
            showTimeline = true,
            showToolbar = true
        )
        WorkspaceLayoutPreset.COLOR_GRADING -> SavedWorkspaceLayout(
            presetName = preset.name,
            customName = "Color Grading",
            uiScale = 0.95f,
            uiDensity = "Standard",
            previewWeight = 0.46f,
            timelineHeightFactor = 0.36f,
            leftPanelWeight = 0.24f,
            inspectorWeight = 0.34f,
            sidebarWidthDp = 58,
            toolbarPosition = ToolbarPosition.BOTTOM.name,
            sidePanelSide = SidePanelSide.LEFT.name,
            navBarPosition = NavBarPosition.BOTTOM.name,
            showSidebar = true,
            showInspector = true,
            showMediaBrowser = false,
            showTimeline = true,
            showToolbar = true
        )
        WorkspaceLayoutPreset.FUSION_VFX -> SavedWorkspaceLayout(
            presetName = preset.name,
            customName = "Fusion Layout",
            uiScale = 0.95f,
            uiDensity = "Compact",
            previewWeight = 0.36f,
            timelineHeightFactor = 0.40f,
            leftPanelWeight = 0.24f,
            inspectorWeight = 0.32f,
            sidebarWidthDp = 58,
            toolbarPosition = ToolbarPosition.BOTTOM.name,
            sidePanelSide = SidePanelSide.LEFT.name,
            navBarPosition = NavBarPosition.BOTTOM.name,
            showSidebar = true,
            showInspector = true,
            showMediaBrowser = true,
            showTimeline = true,
            showToolbar = true
        )
        WorkspaceLayoutPreset.CUSTOM -> SavedWorkspaceLayout(
            presetName = preset.name
        )
    }

    fun serializeLayout(layout: SavedWorkspaceLayout): String =
        runCatching { layoutAdapter.toJson(layout) }.getOrDefault("")

    fun deserializeLayout(json: String): SavedWorkspaceLayout? {
        if (json.isBlank()) return null
        return runCatching { layoutAdapter.fromJson(json) }.getOrNull()
    }
}

@JsonClass(generateAdapter = true)
data class FloatingWindowState(
    val panelTypeName: String,
    val isOpen: Boolean = false,
    val isMinimized: Boolean = false,
    val isMaximized: Boolean = false,
    val xDp: Float = 16f,
    val yDp: Float = 16f,
    val widthDp: Float = 260f,
    val heightDp: Float = 220f,
    val prevXDp: Float = 16f,
    val prevYDp: Float = 16f,
    val prevWidthDp: Float = 260f,
    val prevHeightDp: Float = 220f,
    val zIndex: Int = 1,
    val hasCustomGeometry: Boolean = false
) {
    val panelType: FloatingPanelType
        get() = runCatching { FloatingPanelType.valueOf(panelTypeName) }
            .getOrDefault(FloatingPanelType.VIDEO_PREVIEW)
}

/**
 * Stateful manager for RKeidt's CapCut/DaVinci-style Free Resizable Floating Panel system.
 * Supports free drag, snap-to-edge, 4-edge + 4-corner resizing, minimize, maximize, restore,
 * dock back, multi-window z-ordering (bring to front / send backward), tiling, and JSON persistence.
 */
class FloatingWindowManager(
    private val snapThresholdDp: Float = 14f,
    private val minimizedHeightDp: Float = 40f
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, FloatingWindowState::class.java)
    private val listAdapter = moshi.adapter<List<FloatingWindowState>>(listType)

    private var nextZ = 10

    private val _windows = MutableStateFlow<Map<FloatingPanelType, FloatingWindowState>>(
        FloatingPanelType.entries.associateWith { type ->
            FloatingWindowState(
                panelTypeName = type.name,
                widthDp = type.defaultWidthDp,
                heightDp = type.defaultHeightDp,
                prevWidthDp = type.defaultWidthDp,
                prevHeightDp = type.defaultHeightDp
            )
        }
    )
    val windows: StateFlow<Map<FloatingPanelType, FloatingWindowState>> = _windows.asStateFlow()

    fun isOpen(type: FloatingPanelType): Boolean = _windows.value[type]?.isOpen == true

    fun openWindowsSorted(): List<FloatingWindowState> =
        _windows.value.values.filter { it.isOpen }.sortedBy { it.zIndex }

    fun openWindow(type: FloatingPanelType, containerWidthDp: Float, containerHeightDp: Float) {
        val currentMap = _windows.value.toMutableMap()
        val existing = currentMap[type] ?: FloatingWindowState(panelTypeName = type.name)
        val openCount = currentMap.values.count { it.isOpen && it.panelType != type }

        val targetW = (if (existing.hasCustomGeometry) existing.widthDp else type.defaultWidthDp)
            .coerceIn(type.minWidthDp.coerceAtMost(containerWidthDp - 8f), (containerWidthDp - 12f).coerceAtLeast(140f))
        val targetH = (if (existing.hasCustomGeometry) existing.heightDp else type.defaultHeightDp)
            .coerceIn(type.minHeightDp.coerceAtMost(containerHeightDp - 8f), (containerHeightDp - 12f).coerceAtLeast(120f))

        val rawX = if (existing.hasCustomGeometry) existing.xDp else 12f + (openCount % 4) * 24f
        val rawY = if (existing.hasCustomGeometry) existing.yDp else 12f + (openCount % 4) * 24f

        val clampedX = rawX.coerceIn(4f, (containerWidthDp - targetW - 4f).coerceAtLeast(4f))
        val clampedY = rawY.coerceIn(4f, (containerHeightDp - targetH - 4f).coerceAtLeast(4f))

        currentMap[type] = existing.copy(
            isOpen = true,
            isMinimized = false,
            isMaximized = false,
            xDp = clampedX,
            yDp = clampedY,
            widthDp = targetW,
            heightDp = targetH,
            prevXDp = clampedX,
            prevYDp = clampedY,
            prevWidthDp = targetW,
            prevHeightDp = targetH,
            zIndex = ++nextZ,
            hasCustomGeometry = true
        )
        _windows.value = currentMap
    }

    fun toggleWindow(type: FloatingPanelType, containerWidthDp: Float, containerHeightDp: Float) {
        if (isOpen(type)) dockWindow(type) else openWindow(type, containerWidthDp, containerHeightDp)
    }

    fun dockWindow(type: FloatingPanelType) {
        val currentMap = _windows.value.toMutableMap()
        val existing = currentMap[type] ?: return
        currentMap[type] = existing.copy(isOpen = false, isMaximized = false, isMinimized = false)
        _windows.value = currentMap
    }

    fun closeWindow(type: FloatingPanelType) = dockWindow(type)

    fun dockAll() {
        _windows.value = _windows.value.mapValues { (_, st) ->
            st.copy(isOpen = false, isMaximized = false, isMinimized = false)
        }
    }

    fun bringToFront(type: FloatingPanelType) {
        val currentMap = _windows.value.toMutableMap()
        val existing = currentMap[type] ?: return
        currentMap[type] = existing.copy(zIndex = ++nextZ)
        _windows.value = currentMap
    }

    fun sendBackward(type: FloatingPanelType) {
        val currentMap = _windows.value.toMutableMap()
        val existing = currentMap[type] ?: return
        val minZ = currentMap.values.filter { it.isOpen }.minOfOrNull { it.zIndex } ?: 1
        currentMap[type] = existing.copy(zIndex = (minZ - 1).coerceAtLeast(0))
        _windows.value = currentMap
    }

    fun moveWindow(
        type: FloatingPanelType,
        dxDp: Float,
        dyDp: Float,
        containerWidthDp: Float,
        containerHeightDp: Float
    ) {
        val currentMap = _windows.value.toMutableMap()
        val st = currentMap[type] ?: return
        if (st.isMaximized) return

        val effectiveH = if (st.isMinimized) minimizedHeightDp else st.heightDp
        val maxX = (containerWidthDp - st.widthDp - 4f).coerceAtLeast(4f)
        val maxY = (containerHeightDp - effectiveH - 4f).coerceAtLeast(4f)

        var nx = (st.xDp + dxDp).coerceIn(4f, maxX)
        var ny = (st.yDp + dyDp).coerceIn(4f, maxY)

        // Snap to screen edges when within threshold
        if (abs(nx - 4f) <= snapThresholdDp) nx = 4f
        if (abs(nx - maxX) <= snapThresholdDp) nx = maxX
        if (abs(ny - 4f) <= snapThresholdDp) ny = 4f
        if (abs(ny - maxY) <= snapThresholdDp) ny = maxY

        currentMap[type] = st.copy(
            xDp = nx,
            yDp = ny,
            prevXDp = nx,
            prevYDp = ny,
            hasCustomGeometry = true
        )
        _windows.value = currentMap
    }

    /**
     * Resizes right/bottom edges by (dWidthDp, dHeightDp).
     */
    fun resizeWindow(
        type: FloatingPanelType,
        dWidthDp: Float,
        dHeightDp: Float,
        containerWidthDp: Float,
        containerHeightDp: Float
    ) {
        resizeWindowEdges(
            type = type,
            dLeftDp = 0f,
            dTopDp = 0f,
            dRightDp = dWidthDp,
            dBottomDp = dHeightDp,
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp
        )
    }

    /**
     * Full 8-direction resize supporting Left, Right, Top, Bottom edges and all 4 corners.
     * Positive dLeftDp moves the left edge right (shrinking width); negative expands leftward.
     * Positive dTopDp moves the top edge down (shrinking height); negative expands upward.
     */
    fun resizeWindowEdges(
        type: FloatingPanelType,
        dLeftDp: Float,
        dTopDp: Float,
        dRightDp: Float,
        dBottomDp: Float,
        containerWidthDp: Float,
        containerHeightDp: Float
    ) {
        val currentMap = _windows.value.toMutableMap()
        val st = currentMap[type] ?: return
        if (st.isMaximized || st.isMinimized) return

        val minW = type.minWidthDp.coerceAtMost((containerWidthDp - 8f).coerceAtLeast(120f))
        val minH = type.minHeightDp.coerceAtMost((containerHeightDp - 8f).coerceAtLeast(100f))

        val rightEdge = st.xDp + st.widthDp
        val bottomEdge = st.yDp + st.heightDp

        var newLeft = st.xDp
        var newRight = rightEdge
        var newTop = st.yDp
        var newBottom = bottomEdge

        if (dLeftDp != 0f) {
            newLeft = (st.xDp + dLeftDp).coerceIn(4f, (rightEdge - minW).coerceAtLeast(4f))
        }
        if (dRightDp != 0f) {
            newRight = (rightEdge + dRightDp).coerceIn(newLeft + minW, (containerWidthDp - 4f).coerceAtLeast(newLeft + minW))
        }
        if (dTopDp != 0f) {
            newTop = (st.yDp + dTopDp).coerceIn(4f, (bottomEdge - minH).coerceAtLeast(4f))
        }
        if (dBottomDp != 0f) {
            newBottom = (bottomEdge + dBottomDp).coerceIn(newTop + minH, (containerHeightDp - 4f).coerceAtLeast(newTop + minH))
        }

        val nw = (newRight - newLeft).coerceAtLeast(minW)
        val nh = (newBottom - newTop).coerceAtLeast(minH)

        currentMap[type] = st.copy(
            xDp = newLeft,
            yDp = newTop,
            widthDp = nw,
            heightDp = nh,
            prevXDp = newLeft,
            prevYDp = newTop,
            prevWidthDp = nw,
            prevHeightDp = nh,
            hasCustomGeometry = true
        )
        _windows.value = currentMap
    }

    fun toggleMinimize(type: FloatingPanelType) {
        val currentMap = _windows.value.toMutableMap()
        val st = currentMap[type] ?: return
        currentMap[type] = st.copy(
            isMinimized = !st.isMinimized,
            isMaximized = false,
            zIndex = ++nextZ
        )
        _windows.value = currentMap
    }

    fun toggleMaximize(type: FloatingPanelType, containerWidthDp: Float, containerHeightDp: Float) {
        val currentMap = _windows.value.toMutableMap()
        val st = currentMap[type] ?: return
        if (st.isMaximized) {
            val rw = st.prevWidthDp.coerceIn(type.minWidthDp.coerceAtMost(containerWidthDp - 12f), (containerWidthDp - 12f).coerceAtLeast(140f))
            val rh = st.prevHeightDp.coerceIn(type.minHeightDp.coerceAtMost(containerHeightDp - 12f), (containerHeightDp - 12f).coerceAtLeast(120f))
            val rx = st.prevXDp.coerceIn(4f, (containerWidthDp - rw - 4f).coerceAtLeast(4f))
            val ry = st.prevYDp.coerceIn(4f, (containerHeightDp - rh - 4f).coerceAtLeast(4f))
            currentMap[type] = st.copy(
                isMaximized = false,
                isMinimized = false,
                xDp = rx,
                yDp = ry,
                widthDp = rw,
                heightDp = rh,
                zIndex = ++nextZ
            )
        } else {
            currentMap[type] = st.copy(
                isMaximized = true,
                isMinimized = false,
                prevXDp = st.xDp,
                prevYDp = st.yDp,
                prevWidthDp = st.widthDp,
                prevHeightDp = st.heightDp,
                xDp = 4f,
                yDp = 4f,
                widthDp = (containerWidthDp - 8f).coerceAtLeast(140f),
                heightDp = (containerHeightDp - 8f).coerceAtLeast(120f),
                zIndex = ++nextZ
            )
        }
        _windows.value = currentMap
    }

    fun tileOpenWindows(containerWidthDp: Float, containerHeightDp: Float) {
        val openList = openWindowsSorted()
        if (openList.isEmpty()) return
        val cols = ceil(sqrt(openList.size.toDouble())).toInt().coerceAtLeast(1)
        val rows = ceil(openList.size.toDouble() / cols).toInt().coerceAtLeast(1)
        val cellW = ((containerWidthDp - 16f) / cols).coerceAtLeast(150f)
        val cellH = ((containerHeightDp - 16f) / rows).coerceAtLeast(125f)

        val currentMap = _windows.value.toMutableMap()
        openList.forEachIndexed { idx, st ->
            val col = idx % cols
            val row = idx / cols
            val x = 6f + col * cellW
            val y = 6f + row * cellH
            val w = (cellW - 6f).coerceAtLeast(st.panelType.minWidthDp.coerceAtMost(containerWidthDp - 12f))
            val h = (cellH - 6f).coerceAtLeast(st.panelType.minHeightDp.coerceAtMost(containerHeightDp - 12f))
            currentMap[st.panelType] = st.copy(
                isMinimized = false,
                isMaximized = false,
                xDp = x,
                yDp = y,
                widthDp = w,
                heightDp = h,
                prevXDp = x,
                prevYDp = y,
                prevWidthDp = w,
                prevHeightDp = h,
                hasCustomGeometry = true
            )
        }
        _windows.value = currentMap
    }

    fun toJson(): String = runCatching {
        listAdapter.toJson(_windows.value.values.toList())
    }.getOrDefault("")

    fun restoreFromJson(json: String) {
        if (json.isBlank()) return
        val restored = runCatching { listAdapter.fromJson(json) }.getOrNull() ?: return
        val map = _windows.value.toMutableMap()
        restored.forEach { st ->
            val type = runCatching { FloatingPanelType.valueOf(st.panelTypeName) }.getOrNull() ?: return@forEach
            map[type] = st
            if (st.zIndex >= nextZ) nextZ = st.zIndex + 1
        }
        _windows.value = map
    }
}
