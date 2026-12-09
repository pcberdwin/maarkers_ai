package com.google.android.apps.markers.compose

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.apps.markers.SwatchPalettePreset

private val STUDIO_PALETTES = listOf(
    SwatchPalettePreset(
        name = "Classic Markers",
        colors = listOf(
            0xFF000000.toInt(), 0xFF475569.toInt(), 0xFF94A3B8.toInt(), 0xFFFFFFFF.toInt(),
            0xFFEF4444.toInt(), 0xFFF97316.toInt(), 0xFFFACC15.toInt(), 0xFF22C55E.toInt(),
            0xFF14B8A6.toInt(), 0xFF3B82F6.toInt(), 0xFF6366F1.toInt(), 0xFFEC4899.toInt()
        )
    ),
    SwatchPalettePreset(
        name = "Warm Sketch",
        colors = listOf(
            0xFF2B2118.toInt(), 0xFF6F4E37.toInt(), 0xFFA67B5B.toInt(), 0xFFECB176.toInt(),
            0xFFDC2626.toInt(), 0xFFEA580C.toInt(), 0xFFD97706.toInt(), 0xFFF59E0B.toInt(),
            0xFF65A30D.toInt(), 0xFF0D9488.toInt(), 0xFF1D4ED8.toInt(), 0xFF9333EA.toInt()
        )
    ),
    SwatchPalettePreset(
        name = "Pastel Chalk",
        colors = listOf(
            0xFFFCA5A5.toInt(), 0xFFFDBA74.toInt(), 0xFFFDE047.toInt(), 0xFF86EFAC.toInt(),
            0xFF67E8F9.toInt(), 0xFF93C5FD.toInt(), 0xFFC4B5FD.toInt(), 0xFFF9A8D4.toInt(),
            0xFFFECDD3.toInt(), 0xFFDDD6FE.toInt(), 0xFFBAE6FD.toInt(), 0xFFD9F99D.toInt()
        )
    ),
    SwatchPalettePreset(
        name = "Neon Pop",
        colors = listOf(
            0xFFFF0055.toInt(), 0xFFFF5500.toInt(), 0xFFFFDD00.toInt(), 0xFF00FF66.toInt(),
            0xFF00FFFF.toInt(), 0xFF0088FF.toInt(), 0xFF7700FF.toInt(), 0xFFFF00CC.toInt()
        )
    )
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ColorStudioSheet(
    state: StudioUiState,
    onSelectColor: (Int) -> Unit,
    onSaveCustomSwatch: (Int) -> Unit,
    onRemoveCustomSwatch: (Int) -> Unit,
    onPickFromCanvas: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialHsv = remember(state.activeColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(state.activeColor, it) }
    }
    var hue by remember(state.activeColor) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(state.activeColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(state.activeColor) { mutableFloatStateOf(initialHsv[2]) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Wheel/Square, 1 = RGB/Hex, 2 = Palettes

    val previewArgb = remember(hue, sat, value) {
        AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    }
    var hexText by remember(previewArgb) {
        mutableStateOf(String.format("#%06X", 0xFFFFFF and previewArgb))
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(previewArgb))
                            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Column {
                        Text("Color Studio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            hexText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onPickFromCanvas()
                            onClose()
                        },
                        modifier = Modifier.testTag("color_eyedropper_button")
                    ) {
                        Icon(
                            Icons.Rounded.Colorize,
                            contentDescription = "Pick color from canvas",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_color_studio")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close color studio",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Mode chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Spectrum") }
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("RGB / Hex") }
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("Palettes") }
                )
            }

            when (selectedTab) {
                0 -> {
                    // 2D Saturation & Value Picker
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .pointerInput(hue) {
                                detectTapGestures { offset ->
                                    sat = (offset.x / size.width).coerceIn(0f, 1f)
                                    value = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                    onSelectColor(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
                                }
                            }
                            .pointerInput(hue) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                    value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                    onSelectColor(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pureHue = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                            drawRect(
                                brush = Brush.horizontalGradient(listOf(Color.White, pureHue))
                            )
                            drawRect(
                                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                            )
                            val cx = sat * size.width
                            val cy = (1f - value) * size.height
                            drawCircle(
                                color = Color.White,
                                radius = 10.dp.toPx(),
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            drawCircle(
                                color = Color.Black,
                                radius = 11.5.dp.toPx(),
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }

                    // Hue Rainbow Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(15.dp))
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    hue = ((offset.x / size.width) * 360f).coerceIn(0f, 360f)
                                    onSelectColor(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    hue = ((change.position.x / size.width) * 360f).coerceIn(0f, 360f)
                                    onSelectColor(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val hueColors = (0..360 step 30).map {
                                Color(AndroidColor.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f)))
                            }
                            drawRect(brush = Brush.horizontalGradient(hueColors))
                            val hx = (hue / 360f) * size.width
                            drawCircle(
                                color = Color.White,
                                radius = 12.dp.toPx(),
                                center = Offset(hx, size.height * 0.5f),
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                    }
                }

                1 -> {
                    val r = AndroidColor.red(previewArgb)
                    val g = AndroidColor.green(previewArgb)
                    val b = AndroidColor.blue(previewArgb)

                    RgbSliderRow("R", r, Color(0xFFEF4444)) { newR ->
                        val c = AndroidColor.rgb(newR, g, b)
                        onSelectColor(c)
                    }
                    RgbSliderRow("G", g, Color(0xFF22C55E)) { newG ->
                        val c = AndroidColor.rgb(r, newG, b)
                        onSelectColor(c)
                    }
                    RgbSliderRow("B", b, Color(0xFF3B82F6)) { newB ->
                        val c = AndroidColor.rgb(r, g, newB)
                        onSelectColor(c)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = hexText,
                            onValueChange = { input ->
                                hexText = input.uppercase().take(7)
                                val cleaned = hexText.removePrefix("#")
                                if (cleaned.length == 6) {
                                    cleaned.toIntOrNull(16)?.let { rgb ->
                                        onSelectColor(0xFF000000.toInt() or rgb)
                                    }
                                }
                            },
                            label = { Text("Hex") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hex_color_input")
                        )
                        Button(
                            onClick = { onSelectColor(previewArgb) },
                            modifier = Modifier.testTag("apply_hex_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = "Apply color")
                        }
                    }
                }

                2 -> {
                    STUDIO_PALETTES.forEach { palette ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                palette.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                palette.colors.forEach { argb ->
                                    SwatchDot(
                                        color = argb,
                                        selected = argb == state.activeColor,
                                        onClick = { onSelectColor(argb) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Colors
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Recent",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.recentColors.forEach { argb ->
                        SwatchDot(
                            color = argb,
                            selected = argb == state.activeColor,
                            onClick = { onSelectColor(argb) }
                        )
                    }
                }
            }

            // Saved Custom Swatches
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Saved Swatches (long-press to remove)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onSaveCustomSwatch(previewArgb) },
                        modifier = Modifier.testTag("save_custom_swatch_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (state.customSwatches.isEmpty()) {
                    Text(
                        "Tap Save to pin your favorite custom colors here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.customSwatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (argb == state.activeColor) 3.dp else 1.dp,
                                        color = if (argb == state.activeColor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .combinedClickable(
                                        onClick = { onSelectColor(argb) },
                                        onLongClick = { onRemoveCustomSwatch(argb) }
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbSliderRow(
    label: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(16.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.weight(1f)
        )
        Text(
            value.toString().padStart(3, ' '),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(30.dp)
        )
    }
}

@Composable
fun SwatchDot(
    color: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.5.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}
