package com.google.android.apps.markers.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.apps.markers.ToolMode
import kotlin.math.roundToInt

@Composable
fun StudioHudOverlay(
    state: StudioUiState,
    isWideLayout: Boolean,
    viewModel: MarkersStudioViewModel,
    onPickPhoto: () -> Unit,
    onExportPng: () -> Unit
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showQuickSliders by remember { mutableStateOf(false) }

    val toolbarIconColors = IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Zen mode floating restore pill
        AnimatedVisibility(
            visible = !state.hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .clickable { viewModel.toggleHud() }
                    .testTag("show_hud_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Visibility,
                        contentDescription = "Show studio tools",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Tools",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Eyedropper live loupe pill
        if (state.eyedropperPreviewColor != null) {
            val picked = state.eyedropperPreviewColor
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(picked))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Text(
                        String.format("#%06X", 0xFFFFFF and picked),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Top Floating Studio Bar
        AnimatedVisibility(
            visible = state.hudVisible,
            enter = slideInVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.toggleHud() },
                        colors = toolbarIconColors,
                        modifier = Modifier.testTag("hide_hud_button")
                    ) {
                        Icon(
                            Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide toolbars (Zen mode)"
                        )
                    }

                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = state.canUndo,
                        colors = toolbarIconColors,
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(Icons.Rounded.Undo, contentDescription = "Undo")
                    }

                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = state.canRedo,
                        colors = toolbarIconColors,
                        modifier = Modifier.testTag("redo_button")
                    ) {
                        Icon(Icons.Rounded.Redo, contentDescription = "Redo")
                    }

                    // Zoom Reset Pill
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { viewModel.resetZoom() }
                            .testTag("reset_zoom_pill")
                    ) {
                        Text(
                            "${(state.zoomScale * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.openSheet(StudioSheet.LAYERS) },
                        colors = toolbarIconColors,
                        modifier = Modifier.testTag("layers_button")
                    ) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(state.layers.size.toString())
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = "Layers",
                                tint = if (state.activeSheet == StudioSheet.LAYERS)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.openSheet(StudioSheet.CANVAS_GUIDES) },
                        colors = toolbarIconColors,
                        modifier = Modifier.testTag("guides_button")
                    ) {
                        Icon(
                            Icons.Rounded.GridOn,
                            contentDescription = "Guides and symmetry",
                            tint = if (state.activeSheet == StudioSheet.CANVAS_GUIDES
                                || state.guideMode.id != 0
                                || state.symmetryMode.id != 0
                            ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            colors = toolbarIconColors,
                            modifier = Modifier.testTag("more_menu_button")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More studio actions")
                        }

                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save to Gallery") },
                                leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.saveToGallery()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share PNG") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.shareDrawing()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export PNG As...") },
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onExportPng()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import Photo to Layer") },
                                leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onPickPhoto()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("New Canvas") },
                                leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.openSheet(StudioSheet.NEW_CANVAS)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Studio Settings") },
                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.openSheet(StudioSheet.SETTINGS)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("About Markers") },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.openSheet(StudioSheet.ABOUT)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Primary Tool Dock: Side Rail on wide screens, Bottom Floating Dock on phones
        AnimatedVisibility(
            visible = state.hudVisible,
            enter = if (isWideLayout) slideInHorizontally { -it } + fadeIn() else slideInVertically { it } + fadeIn(),
            exit = if (isWideLayout) slideOutHorizontally { -it } + fadeOut() else slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(if (isWideLayout) Alignment.CenterStart else Alignment.BottomCenter)
        ) {
            if (isWideLayout) {
                WideStudioRail(
                    state = state,
                    viewModel = viewModel,
                    showQuickSliders = showQuickSliders,
                    onToggleSliders = { showQuickSliders = !showQuickSliders }
                )
            } else {
                CompactBottomDock(
                    state = state,
                    viewModel = viewModel,
                    showQuickSliders = showQuickSliders,
                    onToggleSliders = { showQuickSliders = !showQuickSliders }
                )
            }
        }

        // Active Floating Studio Popover Sheet
        val sheetModifier = Modifier
            .align(if (isWideLayout) Alignment.TopEnd else Alignment.Center)
            .padding(top = if (isWideLayout) 64.dp else 56.dp, bottom = if (isWideLayout) 16.dp else 84.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth(if (isWideLayout) 0.45f else 0.96f)

        when (state.activeSheet) {
            StudioSheet.COLOR_PICKER -> ColorStudioSheet(
                state = state,
                onSelectColor = viewModel::selectColor,
                onSaveCustomSwatch = viewModel::addCustomSwatch,
                onRemoveCustomSwatch = viewModel::removeCustomSwatch,
                onPickFromCanvas = { viewModel.setToolMode(ToolMode.EYEDROPPER) },
                onClose = viewModel::closeSheet,
                modifier = sheetModifier
            )

            StudioSheet.BRUSH_STUDIO -> BrushAndPressureSheet(
                state = state,
                onSelectBrush = viewModel::selectBrush,
                onWidthsChange = viewModel::setBrushWidths,
                onOpacityChange = viewModel::setBrushOpacity,
                onPressureExponentChange = viewModel::setPressureExponent,
                onSmoothingChange = viewModel::setSmoothingLevel,
                onRecalibratePressure = viewModel::recalibratePressure,
                onClose = viewModel::closeSheet,
                modifier = sheetModifier
            )

            StudioSheet.LAYERS -> LayersSheet(
                state = state,
                onAddLayer = viewModel::addLayer,
                onDuplicateActive = viewModel::duplicateActiveLayer,
                onSelectLayer = viewModel::selectLayer,
                onToggleVisible = viewModel::setLayerVisible,
                onToggleLocked = viewModel::setLayerLocked,
                onOpacityChange = viewModel::setLayerOpacity,
                onBlendModeChange = viewModel::setLayerBlendMode,
                onMoveLayer = viewModel::moveLayer,
                onMergeDown = viewModel::mergeLayerDown,
                onDeleteLayer = viewModel::deleteLayer,
                onClearLayer = viewModel::clearActiveLayer,
                onRenameLayer = viewModel::renameLayer,
                onPaperStyleChange = viewModel::setPaperStyle,
                onClose = viewModel::closeSheet,
                modifier = sheetModifier
            )

            StudioSheet.CANVAS_GUIDES -> CanvasGuidesSheet(
                state = state,
                onGuideChange = viewModel::setGuideMode,
                onSymmetryChange = viewModel::setSymmetryMode,
                onPaperChange = viewModel::setPaperStyle,
                onClose = viewModel::closeSheet,
                modifier = sheetModifier
            )

            StudioSheet.SETTINGS -> StudioSettingsSheet(
                state = state,
                onStylusOnlyChange = viewModel::setStylusOnlyMode,
                onTwoFingerGesturesChange = viewModel::setTwoFingerGestures,
                onThemeModeChange = viewModel::setThemeMode,
                onShowPressureHudChange = viewModel::setShowPressureHud,
                onRecalibratePressure = viewModel::recalibratePressure,
                onClose = viewModel::closeSheet,
                modifier = sheetModifier
            )

            StudioSheet.NEW_CANVAS -> NewCanvasDialog(
                currentPaper = state.paperStyle,
                onCreate = viewModel::createNewCanvas,
                onDismiss = viewModel::closeSheet
            )

            StudioSheet.ABOUT -> AboutStudioDialog(
                onDismiss = viewModel::closeSheet
            )

            null -> {}
        }
    }
}

@Composable
private fun CompactBottomDock(
    state: StudioUiState,
    viewModel: MarkersStudioViewModel,
    showQuickSliders: Boolean,
    onToggleSliders: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = showQuickSliders) {
            QuickBrushSlidersCard(
                state = state,
                onMaxWidthChange = { newMax ->
                    val clampedMin = minOf(state.minWidth, newMax)
                    viewModel.setBrushWidths(clampedMin, newMax)
                },
                onOpacityChange = viewModel::setBrushOpacity,
                onFillToleranceChange = viewModel::setFillTolerance,
                onFillFeatherChange = viewModel::setFillFeather,
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()
            )
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ActiveColorSwatchButton(
                        color = state.activeColor,
                        isPickerOpen = state.activeSheet == StudioSheet.COLOR_PICKER,
                        onClick = { viewModel.openSheet(StudioSheet.COLOR_PICKER) }
                    )

                    val brushSelected = state.toolMode == ToolMode.BRUSH
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (brushSelected)
                            MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (brushSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (!brushSelected) {
                                    viewModel.setToolMode(ToolMode.BRUSH)
                                } else {
                                    viewModel.openSheet(StudioSheet.BRUSH_STUDIO)
                                }
                            }
                            .testTag("brush_studio_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                brushIcon(state.brushType),
                                contentDescription = state.brushType.displayName,
                                modifier = Modifier.size(18.dp),
                                tint = if (brushSelected)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${state.brushType.displayName} ${state.maxWidth.toInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (brushSelected)
                                    MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    ToolIconButton(
                        icon = Icons.Rounded.FormatColorFill,
                        contentDescription = "Fill",
                        selected = state.toolMode == ToolMode.FILL,
                        onClick = {
                            if (state.toolMode != ToolMode.FILL) {
                                viewModel.setToolMode(ToolMode.FILL)
                            } else {
                                onToggleSliders()
                            }
                        },
                        testTag = "fill_tool_button"
                    )

                    ToolIconButton(
                        icon = Icons.Rounded.CleaningServices,
                        contentDescription = "Eraser",
                        selected = state.toolMode == ToolMode.ERASER,
                        onClick = { viewModel.setToolMode(ToolMode.ERASER) },
                        testTag = "eraser_tool_button"
                    )

                    ToolIconButton(
                        icon = Icons.Rounded.Colorize,
                        contentDescription = "Eyedropper",
                        selected = state.toolMode == ToolMode.EYEDROPPER,
                        onClick = { viewModel.setToolMode(ToolMode.EYEDROPPER) },
                        testTag = "eyedropper_tool_button"
                    )

                    ToolIconButton(
                        icon = Icons.Rounded.PanTool,
                        contentDescription = "Pan and zoom",
                        selected = state.toolMode == ToolMode.PAN_ZOOM,
                        onClick = { viewModel.setToolMode(ToolMode.PAN_ZOOM) },
                        testTag = "pan_zoom_tool_button"
                    )

                    ToolIconButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Quick size and opacity",
                        selected = showQuickSliders,
                        onClick = onToggleSliders,
                        testTag = "quick_sliders_toggle"
                    )
                }

                // Quick recent color dots strip
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.recentColors.take(8).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .border(
                                    width = if (color == state.activeColor) 2.5.dp else 1.dp,
                                    color = if (color == state.activeColor)
                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { viewModel.selectColor(color) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WideStudioRail(
    state: StudioUiState,
    viewModel: MarkersStudioViewModel,
    showQuickSliders: Boolean,
    onToggleSliders: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ActiveColorSwatchButton(
                    color = state.activeColor,
                    isPickerOpen = state.activeSheet == StudioSheet.COLOR_PICKER,
                    onClick = { viewModel.openSheet(StudioSheet.COLOR_PICKER) }
                )

                ToolIconButton(
                    icon = brushIcon(state.brushType),
                    contentDescription = "Brush Studio",
                    selected = state.toolMode == ToolMode.BRUSH,
                    onClick = {
                        if (state.toolMode != ToolMode.BRUSH) {
                            viewModel.setToolMode(ToolMode.BRUSH)
                        } else {
                            viewModel.openSheet(StudioSheet.BRUSH_STUDIO)
                        }
                    },
                    testTag = "brush_studio_pill"
                )

                ToolIconButton(
                    icon = Icons.Rounded.FormatColorFill,
                    contentDescription = "Fill",
                    selected = state.toolMode == ToolMode.FILL,
                    onClick = {
                        if (state.toolMode != ToolMode.FILL) {
                            viewModel.setToolMode(ToolMode.FILL)
                        } else {
                            onToggleSliders()
                        }
                    },
                    testTag = "fill_tool_button"
                )

                ToolIconButton(
                    icon = Icons.Rounded.CleaningServices,
                    contentDescription = "Eraser",
                    selected = state.toolMode == ToolMode.ERASER,
                    onClick = { viewModel.setToolMode(ToolMode.ERASER) },
                    testTag = "eraser_tool_button"
                )

                ToolIconButton(
                    icon = Icons.Rounded.Colorize,
                    contentDescription = "Eyedropper",
                    selected = state.toolMode == ToolMode.EYEDROPPER,
                    onClick = { viewModel.setToolMode(ToolMode.EYEDROPPER) },
                    testTag = "eyedropper_tool_button"
                )

                ToolIconButton(
                    icon = Icons.Rounded.PanTool,
                    contentDescription = "Pan and zoom",
                    selected = state.toolMode == ToolMode.PAN_ZOOM,
                    onClick = { viewModel.setToolMode(ToolMode.PAN_ZOOM) },
                    testTag = "pan_zoom_tool_button"
                )

                ToolIconButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Quick size and opacity",
                    selected = showQuickSliders,
                    onClick = onToggleSliders,
                    testTag = "quick_sliders_toggle"
                )

                HorizontalDivider(
                    modifier = Modifier.width(32.dp),
                    color = MaterialTheme.colorScheme.outline
                )

                state.recentColors.take(5).forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(color))
                            .border(
                                width = if (color == state.activeColor) 2.5.dp else 1.dp,
                                color = if (color == state.activeColor)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { viewModel.selectColor(color) }
                    )
                }
            }
        }

        AnimatedVisibility(visible = showQuickSliders) {
            QuickBrushSlidersCard(
                state = state,
                onMaxWidthChange = { newMax ->
                    val clampedMin = minOf(state.minWidth, newMax)
                    viewModel.setBrushWidths(clampedMin, newMax)
                },
                onOpacityChange = viewModel::setBrushOpacity,
                onFillToleranceChange = viewModel::setFillTolerance,
                onFillFeatherChange = viewModel::setFillFeather,
                modifier = Modifier.width(240.dp)
            )
        }
    }
}

@Composable
private fun ActiveColorSwatchButton(
    color: Int,
    isPickerOpen: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .padding(5.dp)
            .clip(CircleShape)
            .border(
                width = if (isPickerOpen) 2.5.dp else 1.5.dp,
                color = if (isPickerOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                shape = CircleShape
            )
            .padding(3.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick)
            .testTag("active_color_button")
    ) {}
}

@Composable
private fun QuickBrushSlidersCard(
    state: StudioUiState,
    onMaxWidthChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onFillToleranceChange: (Float) -> Unit,
    onFillFeatherChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (state.toolMode == ToolMode.FILL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fill Tolerance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "${(state.fillTolerance * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = state.fillTolerance.coerceIn(0.05f, 0.85f),
                    onValueChange = onFillToleranceChange,
                    valueRange = 0.05f..0.85f
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Edge Feather & AA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "${(state.fillFeather * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = state.fillFeather.coerceIn(0f, 1f),
                    onValueChange = onFillFeatherChange,
                    valueRange = 0f..1f
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "${state.maxWidth.toInt()} px",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = state.maxWidth.coerceIn(2f, 80f),
                    onValueChange = onMaxWidthChange,
                    valueRange = 2f..80f
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Opacity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${(state.brushOpacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = state.brushOpacity.coerceIn(0.05f, 1.0f),
                onValueChange = onOpacityChange,
                valueRange = 0.05f..1.0f
            )
        }
    }
}

@Composable
private fun ToolIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
