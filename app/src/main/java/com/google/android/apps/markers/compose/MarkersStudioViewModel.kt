package com.google.android.apps.markers.compose

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.apps.markers.BrushType
import com.google.android.apps.markers.CanvasAspectPreset
import com.google.android.apps.markers.CanvasGuide
import com.google.android.apps.markers.DrawingStorageManager
import com.google.android.apps.markers.LayerBlendMode
import com.google.android.apps.markers.LayerUiState
import com.google.android.apps.markers.PaperStyle
import com.google.android.apps.markers.Slate
import com.google.android.apps.markers.StudioPreferences
import com.google.android.apps.markers.StudioThemeMode
import com.google.android.apps.markers.SymmetryMode
import com.google.android.apps.markers.ToolMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioSheet {
    COLOR_PICKER,
    BRUSH_STUDIO,
    LAYERS,
    CANVAS_GUIDES,
    NEW_CANVAS,
    SETTINGS,
    ABOUT
}

data class PressureTelemetry(
    val rawPressure: Float = 0f,
    val adjustedPressure: Float = 0f,
    val toolType: Int = 0
)

data class StudioUiState(
    val brushType: BrushType = BrushType.WHITEBOARD,
    val toolMode: ToolMode = ToolMode.BRUSH,
    val minWidth: Float = 2f,
    val maxWidth: Float = 24f,
    val brushOpacity: Float = 1.0f,
    val pressureExponent: Float = 2.0f,
    val smoothingLevel: Float = 0.5f,
    val activeColor: Int = Color.BLACK,
    val eyedropperPreviewColor: Int? = null,
    val recentColors: List<Int> = StudioPreferences.defaultRecentColors(),
    val customSwatches: List<Int> = emptyList(),
    val layers: List<LayerUiState> = emptyList(),
    val activeLayerIndex: Int = 0,
    val maxLayers: Int = 8,
    val paperStyle: PaperStyle = PaperStyle.WHITE,
    val guideMode: CanvasGuide = CanvasGuide.NONE,
    val symmetryMode: SymmetryMode = SymmetryMode.NONE,
    val zoomScale: Float = 1f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hudVisible: Boolean = true,
    val activeSheet: StudioSheet? = null,
    val stylusOnlyMode: Boolean = false,
    val twoFingerGestures: Boolean = true,
    val themeMode: StudioThemeMode = StudioThemeMode.SYSTEM,
    val fillTolerance: Float = 0.22f,
    val fillFeather: Float = 0.75f,
    val showPressureHud: Boolean = false,
    val pressureTelemetry: PressureTelemetry = PressureTelemetry()
)

sealed class StudioEvent {
    data class ToastMessage(val text: String) : StudioEvent()
    data class LaunchShare(val intent: android.content.Intent) : StudioEvent()
}

class MarkersStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private var slateRef: Slate? = null
    private var wipLoaded = false
    private var returnToolAfterEyedropper: ToolMode = ToolMode.BRUSH

    private fun loadInitialState(): StudioUiState {
        val prefs = DrawingStorageManager.loadPreferences(appContext)
        return StudioUiState(
            brushType = prefs.brushType,
            minWidth = prefs.minWidth,
            maxWidth = prefs.maxWidth,
            brushOpacity = prefs.brushOpacity,
            pressureExponent = prefs.pressureExponent,
            smoothingLevel = prefs.smoothingLevel,
            activeColor = prefs.activeColor,
            recentColors = prefs.recentColors,
            customSwatches = prefs.customSwatches,
            stylusOnlyMode = prefs.stylusOnlyMode,
            twoFingerGestures = prefs.twoFingerGestures,
            themeMode = prefs.themeMode,
            fillTolerance = prefs.fillTolerance,
            fillFeather = prefs.fillFeather
        )
    }

    private fun persistPrefs() {
        val s = _uiState.value
        DrawingStorageManager.savePreferences(
            appContext,
            StudioPreferences(
                recentColors = s.recentColors,
                customSwatches = s.customSwatches,
                activeColor = s.activeColor,
                brushType = s.brushType,
                minWidth = s.minWidth,
                maxWidth = s.maxWidth,
                brushOpacity = s.brushOpacity,
                pressureExponent = s.pressureExponent,
                smoothingLevel = s.smoothingLevel,
                stylusOnlyMode = s.stylusOnlyMode,
                twoFingerGestures = s.twoFingerGestures,
                themeMode = s.themeMode,
                fillTolerance = s.fillTolerance,
                fillFeather = s.fillFeather
            )
        )
    }

    fun attachSlate(slate: Slate) {
        if (slateRef === slate) return
        slateRef = slate
        applyStateToSlate(slate)
        slate.setSlateListener(object : Slate.SlateListener {
            override fun onStateChanged() {
                syncFromSlate(slate)
            }

            override fun onColorSampled(color: Int, finished: Boolean) {
                if (finished) {
                    _uiState.update { it.copy(eyedropperPreviewColor = null) }
                    val resumeTool = if (returnToolAfterEyedropper == ToolMode.FILL) ToolMode.FILL else ToolMode.BRUSH
                    selectColor(color)
                    setToolMode(resumeTool)
                } else {
                    _uiState.update { it.copy(eyedropperPreviewColor = color) }
                }
            }

            override fun onZoomChanged(zoomScale: Float) {
                _uiState.update { it.copy(zoomScale = zoomScale) }
            }

            override fun onPressureTelemetry(rawPressure: Float, adjustedPressure: Float, toolType: Int) {
                _uiState.update {
                    it.copy(pressureTelemetry = PressureTelemetry(rawPressure, adjustedPressure, toolType))
                }
            }

            override fun onUserMessage(message: String) {
                _events.tryEmit(StudioEvent.ToastMessage(message))
            }
        })

        if (!wipLoaded) {
            wipLoaded = true
            viewModelScope.launch {
                val loaded = DrawingStorageManager.loadWipProject(appContext)
                if (loaded != null) {
                    slate.restoreWipProject(
                        loaded.width,
                        loaded.height,
                        loaded.paperStyle,
                        loaded.guide,
                        loaded.activeLayerIndex,
                        loaded.layers
                    )
                }
            }
        }
    }

    private fun applyStateToSlate(slate: Slate) {
        val s = _uiState.value
        slate.setPenType(s.brushType.id)
        slate.setPenSize(s.minWidth, s.maxWidth)
        slate.setPenOpacity(s.brushOpacity)
        slate.setFillTolerance(s.fillTolerance)
        slate.setFillFeather(s.fillFeather)
        slate.setPressureExponent(s.pressureExponent)
        slate.setSmoothingLevel(s.smoothingLevel)
        slate.setPenColor(s.activeColor)
        slate.setToolMode(s.toolMode.id)
        slate.setStylusOnlyMode(s.stylusOnlyMode)
        slate.setTwoFingerGesturesEnabled(s.twoFingerGestures)
        slate.setSymmetryMode(s.symmetryMode.id)
        slate.setGuideMode(s.guideMode.id)
    }

    private fun syncFromSlate(slate: Slate) {
        _uiState.update {
            it.copy(
                layers = slate.layerUiStates,
                activeLayerIndex = slate.activeLayerIndex,
                maxLayers = slate.maxLayers,
                paperStyle = slate.paperStyle,
                zoomScale = slate.zoomScale,
                canUndo = slate.canUndo(),
                canRedo = slate.canRedo()
            )
        }
    }

    fun saveWipState() {
        val slate = slateRef ?: return
        val snapshot = slate.exportWipSnapshot() ?: return
        viewModelScope.launch {
            DrawingStorageManager.saveWipProject(appContext, snapshot)
        }
    }

    fun selectBrush(brush: BrushType) {
        _uiState.update {
            it.copy(
                brushType = brush,
                minWidth = brush.defaultMinWidth,
                maxWidth = brush.defaultMaxWidth,
                brushOpacity = brush.defaultOpacity,
                toolMode = ToolMode.BRUSH
            )
        }
        slateRef?.let {
            it.setPenType(brush.id)
            it.setPenSize(brush.defaultMinWidth, brush.defaultMaxWidth)
            it.setPenOpacity(brush.defaultOpacity)
            it.setToolMode(ToolMode.BRUSH.id)
        }
        persistPrefs()
    }

    fun setBrushWidths(minW: Float, maxW: Float) {
        val clampedMin = minW.coerceIn(0.5f, 48f)
        val clampedMax = maxW.coerceIn(clampedMin, 80f)
        _uiState.update { it.copy(minWidth = clampedMin, maxWidth = clampedMax) }
        slateRef?.setPenSize(clampedMin, clampedMax)
        persistPrefs()
    }

    fun setBrushOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1.0f)
        _uiState.update { it.copy(brushOpacity = clamped) }
        slateRef?.setPenOpacity(clamped)
        persistPrefs()
    }

    fun setPressureExponent(exponent: Float) {
        val clamped = exponent.coerceIn(0.5f, 3.0f)
        _uiState.update { it.copy(pressureExponent = clamped) }
        slateRef?.setPressureExponent(clamped)
        persistPrefs()
    }

    fun setSmoothingLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _uiState.update { it.copy(smoothingLevel = clamped) }
        slateRef?.setSmoothingLevel(clamped)
        persistPrefs()
    }

    fun recalibratePressure() {
        slateRef?.recalibrateFingerPressure()
    }

    fun setFillTolerance(tolerance: Float) {
        val clamped = tolerance.coerceIn(0.05f, 0.85f)
        _uiState.update { it.copy(fillTolerance = clamped) }
        slateRef?.setFillTolerance(clamped)
        persistPrefs()
    }

    fun setFillFeather(feather: Float) {
        val clamped = feather.coerceIn(0.0f, 1.0f)
        _uiState.update { it.copy(fillFeather = clamped) }
        slateRef?.setFillFeather(clamped)
        persistPrefs()
    }

    fun setToolMode(mode: ToolMode) {
        if (mode == ToolMode.EYEDROPPER && _uiState.value.toolMode != ToolMode.EYEDROPPER) {
            returnToolAfterEyedropper = _uiState.value.toolMode
        }
        _uiState.update { it.copy(toolMode = mode) }
        slateRef?.setToolMode(mode.id)
    }

    fun selectColor(color: Int) {
        _uiState.update { state ->
            val updatedRecent = (listOf(color) + state.recentColors.filter { it != color }).take(10)
            val nextTool = if (state.toolMode == ToolMode.ERASER || state.toolMode == ToolMode.EYEDROPPER || state.toolMode == ToolMode.PAN_ZOOM) {
                ToolMode.BRUSH
            } else {
                state.toolMode
            }
            state.copy(
                activeColor = color,
                recentColors = updatedRecent,
                toolMode = nextTool
            )
        }
        slateRef?.let {
            it.setPenColor(color)
            if (_uiState.value.toolMode == ToolMode.BRUSH) {
                it.setToolMode(ToolMode.BRUSH.id)
            }
        }
        persistPrefs()
    }

    fun addCustomSwatch(color: Int) {
        _uiState.update { state ->
            if (color in state.customSwatches) return@update state
            state.copy(customSwatches = (listOf(color) + state.customSwatches).take(24))
        }
        persistPrefs()
    }

    fun removeCustomSwatch(color: Int) {
        _uiState.update { state ->
            state.copy(customSwatches = state.customSwatches.filter { it != color })
        }
        persistPrefs()
    }

    fun undo() {
        slateRef?.undo()
    }

    fun redo() {
        slateRef?.redo()
    }

    fun resetZoom() {
        slateRef?.fitToViewport()
    }

    fun toggleHud() {
        _uiState.update { it.copy(hudVisible = !it.hudVisible, activeSheet = null) }
    }

    fun openSheet(sheet: StudioSheet?) {
        _uiState.update {
            val next = if (it.activeSheet == sheet) null else sheet
            it.copy(activeSheet = next)
        }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = null) }
    }

    // Layer actions
    fun addLayer() {
        slateRef?.addLayer(null, null)
    }

    fun duplicateActiveLayer() {
        slateRef?.duplicateActiveLayer()
    }

    fun deleteLayer(index: Int) {
        slateRef?.deleteLayer(index)
    }

    fun mergeLayerDown(index: Int) {
        slateRef?.mergeLayerDown(index)
    }

    fun moveLayer(from: Int, to: Int) {
        slateRef?.moveLayer(from, to)
    }

    fun selectLayer(index: Int) {
        slateRef?.selectLayer(index)
    }

    fun setLayerVisible(index: Int, visible: Boolean) {
        slateRef?.setLayerVisible(index, visible)
    }

    fun setLayerLocked(index: Int, locked: Boolean) {
        slateRef?.setLayerLocked(index, locked)
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        slateRef?.setLayerOpacity(index, opacity)
    }

    fun setLayerBlendMode(index: Int, blendMode: LayerBlendMode) {
        slateRef?.setLayerBlendMode(index, blendMode)
    }

    fun renameLayer(index: Int, name: String) {
        slateRef?.renameLayer(index, name)
    }

    fun clearActiveLayer() {
        slateRef?.clear()
    }

    fun setPaperStyle(style: PaperStyle) {
        _uiState.update { it.copy(paperStyle = style) }
        slateRef?.setPaperStyle(style)
    }

    fun setGuideMode(guide: CanvasGuide) {
        _uiState.update { it.copy(guideMode = guide) }
        slateRef?.setGuideMode(guide.id)
    }

    fun setSymmetryMode(symmetry: SymmetryMode) {
        _uiState.update { it.copy(symmetryMode = symmetry) }
        slateRef?.setSymmetryMode(symmetry.id)
    }

    fun createNewCanvas(preset: CanvasAspectPreset, paperStyle: PaperStyle) {
        val slate = slateRef ?: return
        val vw = slate.width.takeIf { it > 0 } ?: 1080
        val vh = slate.height.takeIf { it > 0 } ?: 1920
        val maxDim = maxOf(vw, vh).coerceIn(1080, 2200)
        val (w, h) = when (preset) {
            CanvasAspectPreset.SCREEN -> vw to vh
            CanvasAspectPreset.SQUARE -> {
                val side = minOf(maxDim, 1800)
                side to side
            }
            CanvasAspectPreset.FOUR_THREE -> {
                val base = minOf(maxDim, 1800)
                base to (base * 3 / 4)
            }
            CanvasAspectPreset.SIXTEEN_NINE -> {
                val base = minOf(maxDim, 1920)
                base to (base * 9 / 16)
            }
        }
        slate.createNewCanvas(w, h, paperStyle)
        _uiState.update { it.copy(paperStyle = paperStyle, activeSheet = null) }
    }

    // Settings
    fun setStylusOnlyMode(enabled: Boolean) {
        _uiState.update { it.copy(stylusOnlyMode = enabled) }
        slateRef?.setStylusOnlyMode(enabled)
        persistPrefs()
    }

    fun setTwoFingerGestures(enabled: Boolean) {
        _uiState.update { it.copy(twoFingerGestures = enabled) }
        slateRef?.setTwoFingerGesturesEnabled(enabled)
        persistPrefs()
    }

    fun setThemeMode(mode: StudioThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        persistPrefs()
    }

    fun setShowPressureHud(show: Boolean) {
        _uiState.update { it.copy(showPressureHud = show) }
        slateRef?.setDebugFlags(if (show) Slate.FLAG_DEBUG_PRESSURE else 0)
    }

    // Export / Share / Import
    fun saveToGallery() {
        val slate = slateRef ?: return
        val withBg = _uiState.value.paperStyle != PaperStyle.TRANSPARENT
        val bmp = slate.copyBitmap(withBg) ?: return
        viewModelScope.launch {
            val res = DrawingStorageManager.saveToGallery(appContext, bmp)
            res.onSuccess { msg ->
                _events.emit(StudioEvent.ToastMessage(msg))
            }.onFailure { err ->
                _events.emit(StudioEvent.ToastMessage("Save failed: ${err.localizedMessage}"))
            }
        }
    }

    fun exportToUri(uri: Uri) {
        val slate = slateRef ?: return
        val withBg = _uiState.value.paperStyle != PaperStyle.TRANSPARENT
        val bmp = slate.copyBitmap(withBg) ?: return
        viewModelScope.launch {
            val res = DrawingStorageManager.exportToUri(appContext, bmp, uri)
            res.onSuccess {
                _events.emit(StudioEvent.ToastMessage("Exported PNG successfully"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ToastMessage("Export failed: ${err.localizedMessage}"))
            }
        }
    }

    fun shareDrawing() {
        val slate = slateRef ?: return
        val withBg = _uiState.value.paperStyle != PaperStyle.TRANSPARENT
        val bmp = slate.copyBitmap(withBg) ?: return
        viewModelScope.launch {
            val intent = DrawingStorageManager.createShareIntent(appContext, bmp)
            if (intent != null) {
                _events.emit(StudioEvent.LaunchShare(intent))
            } else {
                _events.emit(StudioEvent.ToastMessage("Could not prepare share image"))
            }
        }
    }

    fun importImageFromUri(uri: Uri, asNewLayer: Boolean = true) {
        val slate = slateRef ?: return
        val maxDim = maxOf(slate.canvasWidth, slate.canvasHeight, 1600)
        viewModelScope.launch {
            val bmp: Bitmap? = DrawingStorageManager.decodeImageUriSafely(appContext, uri, maxDim)
            if (bmp != null) {
                slate.paintBitmap(bmp, asNewLayer)
                bmp.recycle()
                _events.emit(StudioEvent.ToastMessage("Image imported to layer"))
            } else {
                _events.emit(StudioEvent.ToastMessage("Could not decode selected image"))
            }
        }
    }
}
