package com.google.android.apps.markers.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.apps.markers.BrushType
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushAndPressureSheet(
    state: StudioUiState,
    onSelectBrush: (BrushType) -> Unit,
    onWidthsChange: (Float, Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onPressureExponentChange: (Float) -> Unit,
    onSmoothingChange: (Float) -> Unit,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Brush & Pressure Studio", style = MaterialTheme.typography.titleMedium)
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_brush_studio")
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close brush studio",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Live Pressure Taper Stroke Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(state.paperStyle.argb.let {
                        if (it == 0) 0xFFFFFFFF.toInt() else it
                    }))
            ) {
                val strokeColor = Color(state.activeColor).copy(alpha = state.brushOpacity)
                val minR = (state.minWidth * 0.5f).coerceIn(0.5f, 24f)
                val maxR = (state.maxWidth * 0.5f).coerceIn(minR, 30f)
                val exp = state.pressureExponent
                Canvas(modifier = Modifier.fillMaxWidth().height(68.dp)) {
                    val steps = 110
                    val pad = 28.dp.toPx()
                    val span = (size.width - pad * 2).coerceAtLeast(10f)
                    val cy = size.height * 0.5f
                    val amp = size.height * 0.22f
                    if (state.brushType == BrushType.BRISTLES) {
                        val bristleOffsets = floatArrayOf(-0.9f, -0.65f, -0.4f, -0.15f, 0.1f, 0.35f, 0.6f, 0.85f)
                        val bristleAlphas = floatArrayOf(0.5f, 0.85f, 0.65f, 0.95f, 0.9f, 0.7f, 0.88f, 0.52f)
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val x = pad + t * span
                            val y = cy + sin(t * 2f * PI.toFloat()) * amp
                            val simP = sin(t * PI.toFloat()).coerceIn(0f, 1f)
                            val r = minR + (maxR - minR) * simP.pow(exp)
                            bristleOffsets.forEachIndexed { idx, off ->
                                val by = y + off * r * 0.95f
                                val br = (r * 0.11f).coerceAtLeast(0.8f)
                                drawCircle(
                                    color = strokeColor.copy(alpha = strokeColor.alpha * bristleAlphas[idx]),
                                    radius = br,
                                    center = Offset(x, by)
                                )
                            }
                        }
                    } else {
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val x = pad + t * span
                            val y = cy + sin(t * 2f * PI.toFloat()) * amp
                            val simP = sin(t * PI.toFloat()).coerceIn(0f, 1f)
                            val r = minR + (maxR - minR) * simP.pow(exp)
                            drawCircle(
                                color = strokeColor,
                                radius = r,
                                center = Offset(x, y)
                            )
                        }
                        if (state.brushType == BrushType.LEAKY_FOUNTAIN) {
                            val sx = pad + span * 0.82f
                            val sy = cy - amp * 0.45f
                            val splatR = (maxR * 0.65f).coerceIn(5f, 14f)
                            drawCircle(color = strokeColor, radius = splatR, center = Offset(sx, sy))
                            val dropAngles = floatArrayOf(-0.5f, 0.35f, 1.2f, 2.3f, -1.7f, -2.5f)
                            val dropDists = floatArrayOf(1.6f, 2.2f, 1.9f, 2.5f, 1.5f, 2.1f)
                            val dropSizes = floatArrayOf(0.28f, 0.18f, 0.22f, 0.14f, 0.24f, 0.16f)
                            dropAngles.forEachIndexed { idx, ang ->
                                val dx = sx + kotlin.math.cos(ang) * splatR * dropDists[idx]
                                val dy = sy + kotlin.math.sin(ang) * splatR * dropDists[idx]
                                drawCircle(
                                    color = strokeColor,
                                    radius = (splatR * dropSizes[idx]).coerceAtLeast(1.2f),
                                    center = Offset(dx, dy)
                                )
                            }
                        }
                    }
                }
            }

            // Brush Type Grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrushType.entries.forEach { brush ->
                    val selected = brush == state.brushType
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clickable { onSelectBrush(brush) }
                            .testTag("brush_type_${brush.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = brushIcon(brush),
                                contentDescription = brush.displayName,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                brush.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Min & Max Width Sliders
            LabeledSlider(
                label = "Min Tip",
                valueText = "${state.minWidth.toInt()} px",
                value = state.minWidth,
                range = 0.5f..40f,
                onValueChange = { newMin ->
                    val nextMax = maxOf(newMin, state.maxWidth)
                    onWidthsChange(newMin, nextMax)
                }
            )

            LabeledSlider(
                label = "Max Pressure Size",
                valueText = "${state.maxWidth.toInt()} px",
                value = state.maxWidth,
                range = 2f..80f,
                onValueChange = { newMax ->
                    val nextMin = minOf(state.minWidth, newMax)
                    onWidthsChange(nextMin, newMax)
                }
            )

            LabeledSlider(
                label = "Flow / Opacity",
                valueText = "${(state.brushOpacity * 100).toInt()}%",
                value = state.brushOpacity,
                range = 0.05f..1.0f,
                onValueChange = onOpacityChange
            )

            LabeledSlider(
                label = "Stroke Smoothing",
                valueText = "${(state.smoothingLevel * 100).toInt()}%",
                value = state.smoothingLevel,
                range = 0f..1.0f,
                onValueChange = onSmoothingChange
            )

            LabeledSlider(
                label = "Pressure Curve",
                valueText = String.format("%.1fx", state.pressureExponent),
                value = state.pressureExponent,
                range = 0.5f..3.0f,
                onValueChange = onPressureExponentChange
            )

            // Live Pressure Meter + Recalibration
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Live Pressure Response", style = MaterialTheme.typography.labelMedium)
                        Text(
                            String.format("%.2f", state.pressureTelemetry.adjustedPressure),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.pressureTelemetry.adjustedPressure.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    OutlinedButton(
                        onClick = onRecalibratePressure,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recalibrate Touch Pressure")
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

fun brushIcon(brush: BrushType): ImageVector = when (brush) {
    BrushType.WHITEBOARD -> Icons.Rounded.Brush
    BrushType.FELTTIP -> Icons.Rounded.Draw
    BrushType.AIRBRUSH -> Icons.Rounded.BlurOn
    BrushType.BRISTLES -> Icons.Rounded.FormatPaint
    BrushType.FOUNTAIN_PEN -> Icons.Rounded.Create
    BrushType.LEAKY_FOUNTAIN -> Icons.Rounded.WaterDrop
    BrushType.PENCIL -> Icons.Rounded.Edit
    BrushType.HIGHLIGHTER -> Icons.Rounded.Highlight
}
