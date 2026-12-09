package com.google.android.apps.markers

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff

enum class BrushType(
    val id: Int,
    val displayName: String,
    val defaultMinWidth: Float,
    val defaultMaxWidth: Float,
    val defaultOpacity: Float
) {
    WHITEBOARD(Slate.TYPE_WHITEBOARD, "Marker", 2f, 24f, 1.0f),
    FELTTIP(Slate.TYPE_FELTTIP, "Felt Tip", 2f, 22f, 0.85f),
    AIRBRUSH(Slate.TYPE_AIRBRUSH, "Airbrush", 8f, 52f, 0.7f),
    BRISTLES(Slate.TYPE_BRISTLES, "Bristles", 6f, 38f, 0.92f),
    FOUNTAIN_PEN(Slate.TYPE_FOUNTAIN_PEN, "Fountain", 1.5f, 20f, 1.0f),
    LEAKY_FOUNTAIN(Slate.TYPE_LEAKY_FOUNTAIN, "Leaky Pen", 2f, 22f, 1.0f),
    PENCIL(Slate.TYPE_PENCIL, "Pencil", 1f, 8f, 0.85f),
    HIGHLIGHTER(Slate.TYPE_HIGHLIGHTER, "Highlight", 14f, 36f, 0.45f);

    companion object {
        @JvmStatic
        fun fromId(id: Int): BrushType = entries.firstOrNull { it.id == id } ?: WHITEBOARD
    }
}

enum class ToolMode(val id: Int, val label: String) {
    BRUSH(Slate.TOOL_BRUSH, "Draw"),
    ERASER(Slate.TOOL_ERASER, "Erase"),
    EYEDROPPER(Slate.TOOL_EYEDROPPER, "Pick"),
    PAN_ZOOM(Slate.TOOL_PAN_ZOOM, "Pan/Zoom");

    companion object {
        @JvmStatic
        fun fromId(id: Int): ToolMode = entries.firstOrNull { it.id == id } ?: BRUSH
    }
}

enum class LayerBlendMode(val label: String, val porterDuffMode: PorterDuff.Mode) {
    NORMAL("Normal", PorterDuff.Mode.SRC_OVER),
    MULTIPLY("Multiply", PorterDuff.Mode.MULTIPLY),
    SCREEN("Screen", PorterDuff.Mode.SCREEN),
    DARKEN("Darken", PorterDuff.Mode.DARKEN),
    LIGHTEN("Lighten", PorterDuff.Mode.LIGHTEN);

    companion object {
        @JvmStatic
        fun fromName(name: String?): LayerBlendMode =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

enum class PaperStyle(val label: String, val argb: Int, val isDark: Boolean) {
    WHITE("Paper White", Color.WHITE, false),
    WARM_CREAM("Warm Sketch", 0xFFFBF5E6.toInt(), false),
    COOL_GRAY("Draft Gray", 0xFFECEFF4.toInt(), false),
    DARK_SLATE("Chalkboard", 0xFF1A1D24.toInt(), true),
    TRANSPARENT("Transparent", Color.TRANSPARENT, false);

    companion object {
        @JvmStatic
        fun fromName(name: String?): PaperStyle =
            entries.firstOrNull { it.name == name } ?: WHITE
    }
}

enum class CanvasGuide(val id: Int, val label: String) {
    NONE(Slate.GUIDE_NONE, "None"),
    DOT_GRID(Slate.GUIDE_DOT_GRID, "Dot Grid"),
    SQUARE_GRID(Slate.GUIDE_SQUARE_GRID, "Grid"),
    RULE_OF_THIRDS(Slate.GUIDE_THIRDS, "Thirds");

    companion object {
        @JvmStatic
        fun fromId(id: Int): CanvasGuide = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class SymmetryMode(val id: Int, val label: String) {
    NONE(Slate.SYMMETRY_NONE, "Off"),
    VERTICAL(Slate.SYMMETRY_VERTICAL, "Mirror V"),
    HORIZONTAL(Slate.SYMMETRY_HORIZONTAL, "Mirror H"),
    QUADRANT(Slate.SYMMETRY_QUADRANT, "4-Way");

    companion object {
        @JvmStatic
        fun fromId(id: Int): SymmetryMode = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class CanvasAspectPreset(val label: String) {
    SCREEN("Fit Screen"),
    SQUARE("1:1 Square"),
    FOUR_THREE("4:3 Sketch"),
    SIXTEEN_NINE("16:9 Wide")
}

data class LayerUiState(
    val id: String,
    val name: String,
    val visible: Boolean,
    val locked: Boolean,
    val opacity: Float,
    val blendMode: LayerBlendMode,
    val thumbnail: Bitmap?,
    val version: Long
)

data class SwatchPalettePreset(
    val name: String,
    val colors: List<Int>
)

enum class StudioThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        @JvmStatic
        fun fromName(name: String?): StudioThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

