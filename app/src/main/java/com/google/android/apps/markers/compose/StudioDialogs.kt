package com.google.android.apps.markers.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.apps.markers.CanvasAspectPreset
import com.google.android.apps.markers.CanvasGuide
import com.google.android.apps.markers.PaperStyle
import com.google.android.apps.markers.StudioThemeMode
import com.google.android.apps.markers.SymmetryMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasGuidesSheet(
    state: StudioUiState,
    onGuideChange: (CanvasGuide) -> Unit,
    onSymmetryChange: (SymmetryMode) -> Unit,
    onPaperChange: (PaperStyle) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                Text("Guides & Symmetry", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close guides",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text("Symmetry Drawing", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SymmetryMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.symmetryMode == mode,
                        onClick = { onSymmetryChange(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Text("Canvas Grid Overlay (Non-Exported)", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CanvasGuide.entries.forEach { guide ->
                    FilterChip(
                        selected = state.guideMode == guide,
                        onClick = { onGuideChange(guide) },
                        label = { Text(guide.label) }
                    )
                }
            }

            Text("Paper Surface", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaperStyle.entries.forEach { paper ->
                    FilterChip(
                        selected = state.paperStyle == paper,
                        onClick = { onPaperChange(paper) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewCanvasDialog(
    currentPaper: PaperStyle,
    onCreate: (CanvasAspectPreset, PaperStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPreset by remember { mutableStateOf(CanvasAspectPreset.SCREEN) }
    var selectedPaper by remember { mutableStateOf(currentPaper) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Canvas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Creating a new canvas clears the current layers. Save first if you want to keep your artwork.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Canvas Ratio", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CanvasAspectPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }
                Text("Paper Style", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaperStyle.entries.forEach { paper ->
                        FilterChip(
                            selected = selectedPaper == paper,
                            onClick = { selectedPaper = paper },
                            label = { Text(paper.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(selectedPreset, selectedPaper) },
                modifier = Modifier.testTag("confirm_new_canvas")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsSheet(
    state: StudioUiState,
    onStylusOnlyChange: (Boolean) -> Unit,
    onTwoFingerGesturesChange: (Boolean) -> Unit,
    onThemeModeChange: (StudioThemeMode) -> Unit,
    onShowPressureHudChange: (Boolean) -> Unit,
    onRecalibratePressure: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                Text("Studio Settings", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Interface Theme", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Follow your phone's dark/light mode or lock a studio theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            SettingToggleRow(
                title = "Stylus-Only Draw (Palm Rejection)",
                subtitle = "Ignore finger touches while drawing; use Hand tool to pan & zoom",
                checked = state.stylusOnlyMode,
                onCheckedChange = onStylusOnlyChange
            )

            SettingToggleRow(
                title = "Pressure Calibration Overlay",
                subtitle = "Show live PressureCooker telemetry on canvas",
                checked = state.showPressureHud,
                onCheckedChange = onShowPressureHudChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            OutlinedButton(
                onClick = onRecalibratePressure,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset Finger Pressure Calibration")
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AboutStudioDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Markers Studio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Fast, expressive pressure-sensitive sketching inspired by Dan Sandler's open-source Markers for Android.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Tips:\n• Select Fill to flood areas cleanly along pen strokes; tap Fill again for Tolerance & Feather\n• Select the Hand tool to pan & pinch-to-zoom\n• Paint with up to 10 fingers at once using multitouch\n• Tap the active color dot for HSV, Hex, and saved palettes\n• Use Layers for multi-pass sketches & photo tracing",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
