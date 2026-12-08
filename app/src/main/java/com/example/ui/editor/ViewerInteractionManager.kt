package com.example.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.model.ColorNodeType
import com.example.model.FusionNodeType
import com.example.model.QualifierSelectionMode
import com.example.model.ViewerToolMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

/**
 * Centralized Viewer Interaction Manager coordinating:
 * - All 10 ViewerToolModes (SELECT, TRANSFORM, CROP, QUALIFIER, MAGIC_MASK, DELTA_KEYER,
 *   POWER_WINDOW, TRACKER, BRUSH_MASK, OBJECT_SELECTION)
 * - Automatic Node-to-Viewer synchronization (Color Nodes & Fusion Nodes)
 * - Brush state (foreground/background, radius), Crop aspect ratio lock, Viewer options
 * - Draggable Floating Viewer Toolbar state (position, visibility, compact mode)
 * - Exact resolution-aware screen <-> normalized video UV coordinate transforms
 */
data class ViewerInteractionState(
    val activeMode: ViewerToolMode = ViewerToolMode.SELECT,
    val brushIsForeground: Boolean = true,
    val brushRadiusNorm: Float = 0.045f,
    val qualifierMode: QualifierSelectionMode = QualifierSelectionMode.REPLACE,
    val cropAspectLock: String = "Free", // Free, 16:9, 9:16, 1:1, 4:5
    val showOverlays: Boolean = true,
    val showGridGuides: Boolean = false,
    val showSafeMargins: Boolean = false,
    val showToolbar: Boolean = true,
    val compactToolbar: Boolean = false,
    val toolbarOffsetX: Float = 0f,
    val toolbarOffsetY: Float = 0f,
    val activeNodeSource: String = "", // "COLOR:<id>" or "FUSION:<id>" or "CLIP:<id>"
    val activeNodeLabel: String = "",
    val cursorUv: Pair<Float, Float>? = null,
    val lastSampledRgb: Triple<Float, Float, Float>? = null
)

class ViewerInteractionManager {
    private val _state = MutableStateFlow(ViewerInteractionState())
    val state: StateFlow<ViewerInteractionState> = _state.asStateFlow()

    fun setMode(mode: ViewerToolMode, sourceTag: String = "", label: String = "") {
        _state.update {
            it.copy(
                activeMode = mode,
                activeNodeSource = sourceTag.ifBlank { it.activeNodeSource },
                activeNodeLabel = label.ifBlank { mode.label }
            )
        }
    }

    fun syncForColorNode(nodeId: String, nodeLabel: String, nodeType: ColorNodeType) {
        val mapped = resolveModeForColorNode(nodeType)
        _state.update {
            it.copy(
                activeMode = mapped,
                activeNodeSource = "COLOR:$nodeId",
                activeNodeLabel = "$nodeLabel (${nodeType.shortTag})"
            )
        }
    }

    fun syncForFusionNode(nodeId: String, nodeLabel: String, nodeType: FusionNodeType) {
        val mapped = resolveModeForFusionNode(nodeType)
        _state.update {
            it.copy(
                activeMode = mapped,
                activeNodeSource = "FUSION:$nodeId",
                activeNodeLabel = "$nodeLabel (${nodeType.label})"
            )
        }
    }

    fun setBrushForeground(isForeground: Boolean) {
        _state.update { it.copy(brushIsForeground = isForeground) }
    }

    fun setBrushRadius(radiusNorm: Float) {
        _state.update { it.copy(brushRadiusNorm = radiusNorm.coerceIn(0.015f, 0.16f)) }
    }

    fun setQualifierMode(mode: QualifierSelectionMode) {
        _state.update { it.copy(qualifierMode = mode) }
    }

    fun setCropAspectLock(aspect: String) {
        _state.update { it.copy(cropAspectLock = aspect) }
    }

    fun toggleOverlays() {
        _state.update { it.copy(showOverlays = !it.showOverlays) }
    }

    fun toggleGridGuides() {
        _state.update { it.copy(showGridGuides = !it.showGridGuides) }
    }

    fun toggleSafeMargins() {
        _state.update { it.copy(showSafeMargins = !it.showSafeMargins) }
    }

    fun toggleToolbarVisibility() {
        _state.update { it.copy(showToolbar = !it.showToolbar) }
    }

    fun toggleCompactToolbar() {
        _state.update { it.copy(compactToolbar = !it.compactToolbar) }
    }

    fun dragToolbar(dxPx: Float, dyPx: Float) {
        _state.update {
            it.copy(
                toolbarOffsetX = (it.toolbarOffsetX + dxPx).coerceIn(-160f, 360f),
                toolbarOffsetY = (it.toolbarOffsetY + dyPx).coerceIn(-260f, 120f)
            )
        }
    }

    fun resetToolbarPosition() {
        _state.update { it.copy(toolbarOffsetX = 0f, toolbarOffsetY = 0f) }
    }

    fun updateCursor(u: Float?, v: Float?) {
        _state.update {
            it.copy(cursorUv = if (u != null && v != null) u.coerceIn(0f, 1f) to v.coerceIn(0f, 1f) else null)
        }
    }

    fun recordSampledRgb(r: Float, g: Float, b: Float) {
        _state.update { it.copy(lastSampledRgb = Triple(r, g, b)) }
    }

    companion object {
        fun resolveModeForColorNode(type: ColorNodeType): ViewerToolMode = when (type) {
            ColorNodeType.QUALIFIER -> ViewerToolMode.QUALIFIER
            ColorNodeType.MAGIC_MASK -> ViewerToolMode.MAGIC_MASK
            ColorNodeType.DELTA_KEYER -> ViewerToolMode.DELTA_KEYER
            ColorNodeType.CIRCLE_MASK,
            ColorNodeType.RECTANGLE_MASK,
            ColorNodeType.POLYGON_MASK,
            ColorNodeType.GRADIENT_MASK -> ViewerToolMode.POWER_WINDOW
            ColorNodeType.TRANSFORM -> ViewerToolMode.TRANSFORM
            ColorNodeType.TRACKER -> ViewerToolMode.TRACKER
            else -> ViewerToolMode.SELECT
        }

        fun resolveModeForFusionNode(type: FusionNodeType): ViewerToolMode = when (type) {
            FusionNodeType.DELTA_KEYER,
            FusionNodeType.CHROMA_KEY,
            FusionNodeType.LUMA_KEY -> ViewerToolMode.DELTA_KEYER
            FusionNodeType.MAGIC_MASK -> ViewerToolMode.MAGIC_MASK
            FusionNodeType.PAINT_MASK -> ViewerToolMode.BRUSH_MASK
            FusionNodeType.MASK,
            FusionNodeType.RECTANGLE_MASK,
            FusionNodeType.ELLIPSE_MASK,
            FusionNodeType.POLYGON_MASK,
            FusionNodeType.BEZIER_MASK -> ViewerToolMode.POWER_WINDOW
            FusionNodeType.TRANSFORM,
            FusionNodeType.TEXT_TRANSFORM,
            FusionNodeType.RESIZE -> ViewerToolMode.TRANSFORM
            FusionNodeType.TRACKER -> ViewerToolMode.TRACKER
            else -> ViewerToolMode.SELECT
        }

        /**
         * Converts a screen-space pointer Offset inside the preview container into normalized
         * video UV coordinates [0..1, 0..1], accounting for preview zoom and pan.
         */
        fun screenToVideoUv(
            screenPos: Offset,
            containerSize: Size,
            previewZoom: Float = 1f,
            previewPan: Offset = Offset.Zero
        ): Pair<Float, Float> {
            val w = containerSize.width.coerceAtLeast(1f)
            val h = containerSize.height.coerceAtLeast(1f)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val z = previewZoom.coerceAtLeast(0.25f)
            val unpannedX = (screenPos.x - cx - previewPan.x) / z + cx
            val unpannedY = (screenPos.y - cy - previewPan.y) / z + cy
            return Pair(
                (unpannedX / w).coerceIn(0f, 1f),
                (unpannedY / h).coerceIn(0f, 1f)
            )
        }

        /**
         * Inverse of [screenToVideoUv]: converts normalized video UV [0..1] back to screen px.
         */
        fun videoUvToScreen(
            u: Float,
            v: Float,
            containerSize: Size,
            previewZoom: Float = 1f,
            previewPan: Offset = Offset.Zero
        ): Offset {
            val w = containerSize.width.coerceAtLeast(1f)
            val h = containerSize.height.coerceAtLeast(1f)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val z = previewZoom.coerceAtLeast(0.25f)
            val x = (u * w - cx) * z + cx + previewPan.x
            val y = (v * h - cy) * z + cy + previewPan.y
            return Offset(x, y)
        }

        /**
         * Enforces optional crop aspect ratio lock when dragging crop edges.
         */
        fun enforceCropBounds(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            aspectLock: String
        ): FloatArray {
            val minSpan = 0.12f
            var l = left.coerceIn(0f, 1f - minSpan)
            var t = top.coerceIn(0f, 1f - minSpan)
            var r = right.coerceIn(l + minSpan, 1f)
            var b = bottom.coerceIn(t + minSpan, 1f)
            val targetRatio = when (aspectLock) {
                "16:9" -> 16f / 9f
                "9:16" -> 9f / 16f
                "1:1" -> 1f
                "4:5" -> 4f / 5f
                else -> null
            }
            if (targetRatio != null) {
                val w = (r - l).coerceAtLeast(minSpan)
                val h = (b - t).coerceAtLeast(minSpan)
                val currentRatio = w / h
                if (abs(currentRatio - targetRatio) > 0.01f) {
                    val cx = (l + r) * 0.5f
                    val cy = (t + b) * 0.5f
                    val newH = (w / targetRatio).coerceIn(minSpan, 1f)
                    val newW = (newH * targetRatio).coerceIn(minSpan, 1f)
                    l = (cx - newW * 0.5f).coerceIn(0f, 1f - newW)
                    r = (l + newW).coerceIn(minSpan, 1f)
                    t = (cy - newH * 0.5f).coerceIn(0f, 1f - newH)
                    b = (t + newH).coerceIn(minSpan, 1f)
                }
            }
            return floatArrayOf(l, t, r, b)
        }
    }
}
