package com.google.android.apps.markers.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.apps.markers.LayerBlendMode
import com.google.android.apps.markers.PaperStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayersSheet(
    state: StudioUiState,
    onAddLayer: () -> Unit,
    onDuplicateActive: () -> Unit,
    onSelectLayer: (Int) -> Unit,
    onToggleVisible: (Int, Boolean) -> Unit,
    onToggleLocked: (Int, Boolean) -> Unit,
    onOpacityChange: (Int, Float) -> Unit,
    onBlendModeChange: (Int, LayerBlendMode) -> Unit,
    onMoveLayer: (Int, Int) -> Unit,
    onMergeDown: (Int) -> Unit,
    onDeleteLayer: (Int) -> Unit,
    onClearLayer: () -> Unit,
    onRenameLayer: (Int, String) -> Unit,
    onPaperStyleChange: (PaperStyle) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var renameIndex by remember { mutableStateOf<Int?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Layers (${state.layers.size}/${state.maxLayers})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap a layer to draw on it",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onAddLayer,
                        enabled = state.layers.size < state.maxLayers,
                        modifier = Modifier.testTag("add_layer_button")
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add layer",
                            tint = if (state.layers.size < state.maxLayers)
                                MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_layers_sheet")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close layers",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Layer Stack (top-most layer displayed at top)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (displayIdx in state.layers.indices.reversed()) {
                    val layer = state.layers[displayIdx]
                    val isSelected = displayIdx == state.activeLayerIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLayer(displayIdx) }
                            .testTag("layer_item_$displayIdx")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val thumbBg = if (state.paperStyle == PaperStyle.TRANSPARENT) {
                                Color(0xFFE2E8F0)
                            } else {
                                Color(state.paperStyle.argb)
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(thumbBg)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            ) {
                                val thumb = layer.thumbnail
                                if (thumb != null && !thumb.isRecycled) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = "${layer.name} preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    layer.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    "${layer.blendMode.label} • ${(layer.opacity * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    renameIndex = displayIdx
                                    renameDraft = layer.name
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Rename layer",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onToggleLocked(displayIdx, !layer.locked) }
                            ) {
                                Icon(
                                    if (layer.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = if (layer.locked) "Unlock layer" else "Lock layer",
                                    tint = if (layer.locked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onToggleVisible(displayIdx, !layer.visible) }
                            ) {
                                Icon(
                                    if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = if (layer.visible) "Hide layer" else "Show layer",
                                    tint = if (layer.visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Active Layer Inspector
            val activeLayer = state.layers.getOrNull(state.activeLayerIndex)
            if (activeLayer != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Layer Opacity", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "${(activeLayer.opacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = activeLayer.opacity,
                        onValueChange = { onOpacityChange(state.activeLayerIndex, it) },
                        valueRange = 0f..1f
                    )

                    Text("Blend Mode", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LayerBlendMode.entries.forEach { mode ->
                            FilterChip(
                                selected = activeLayer.blendMode == mode,
                                onClick = { onBlendModeChange(state.activeLayerIndex, mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onMoveLayer(state.activeLayerIndex, state.activeLayerIndex + 1) },
                            enabled = state.activeLayerIndex < state.layers.size - 1
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = { onMoveLayer(state.activeLayerIndex, state.activeLayerIndex - 1) },
                            enabled = state.activeLayerIndex > 0
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = onDuplicateActive,
                            enabled = state.layers.size < state.maxLayers
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = { onMergeDown(state.activeLayerIndex) },
                            enabled = state.activeLayerIndex > 0
                        ) {
                            Icon(Icons.Rounded.MergeType, contentDescription = "Merge down", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Merge")
                        }
                        OutlinedButton(onClick = onClearLayer) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear layer", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                        OutlinedButton(
                            onClick = { onDeleteLayer(state.activeLayerIndex) },
                            enabled = state.layers.size > 1
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete layer", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Paper / Background selector
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Canvas Paper", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaperStyle.entries.forEach { paper ->
                        val selected = paper == state.paperStyle
                        FilterChip(
                            selected = selected,
                            onClick = { onPaperStyleChange(paper) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (paper == PaperStyle.TRANSPARENT) Color.LightGray
                                            else Color(paper.argb)
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                                )
                            },
                            label = { Text(paper.label) }
                        )
                    }
                }
            }
        }
    }

    if (renameIndex != null) {
        val idx = renameIndex!!
        AlertDialog(
            onDismissRequest = { renameIndex = null },
            title = { Text("Rename Layer") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Layer Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameLayer(idx, renameDraft)
                    renameIndex = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameIndex = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
