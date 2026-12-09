package com.google.android.apps.markers

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LoadedWipProject(
    val width: Int,
    val height: Int,
    val paperStyle: PaperStyle,
    val guide: CanvasGuide,
    val activeLayerIndex: Int,
    val layers: List<Slate.RestoredLayerInput>
)

data class StudioPreferences(
    val recentColors: List<Int> = defaultRecentColors(),
    val customSwatches: List<Int> = emptyList(),
    val activeColor: Int = Color.BLACK,
    val brushType: BrushType = BrushType.WHITEBOARD,
    val minWidth: Float = 2f,
    val maxWidth: Float = 24f,
    val brushOpacity: Float = 1.0f,
    val pressureExponent: Float = 2.0f,
    val smoothingLevel: Float = 0.5f,
    val stylusOnlyMode: Boolean = false,
    val twoFingerGestures: Boolean = true,
    val themeMode: StudioThemeMode = StudioThemeMode.SYSTEM,
    val fillTolerance: Float = 0.22f,
    val fillFeather: Float = 0.75f
) {
    companion object {
        fun defaultRecentColors(): List<Int> = listOf(
            0xFF111827.toInt(),
            0xFFEF4444.toInt(),
            0xFFF97316.toInt(),
            0xFFFACC15.toInt(),
            0xFF22C55E.toInt(),
            0xFF06B6D4.toInt(),
            0xFF3B82F6.toInt(),
            0xFFA855F7.toInt()
        )
    }
}

object DrawingStorageManager {
    private const val WIP_DIR = "wip"
    private const val WIP_META_FILE = "layers.json"
    private const val SHARED_DIR = "shared"
    private const val PREFS_NAME = "MarkersStudioPrefs"

    private const val KEY_RECENT_COLORS = "recent_colors"
    private const val KEY_CUSTOM_SWATCHES = "custom_swatches"
    private const val KEY_ACTIVE_COLOR = "active_color"
    private const val KEY_BRUSH_TYPE = "brush_type"
    private const val KEY_MIN_WIDTH = "min_width"
    private const val KEY_MAX_WIDTH = "max_width"
    private const val KEY_BRUSH_OPACITY = "brush_opacity"
    private const val KEY_PRESSURE_EXP = "pressure_exp"
    private const val KEY_SMOOTHING = "smoothing"
    private const val KEY_STYLUS_ONLY = "stylus_only"
    private const val KEY_TWO_FINGER = "two_finger"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_FILL_TOLERANCE = "fill_tolerance"
    private const val KEY_FILL_FEATHER = "fill_feather"

    fun loadPreferences(context: Context): StudioPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recent = parseColorList(prefs.getString(KEY_RECENT_COLORS, null))
            .ifEmpty { StudioPreferences.defaultRecentColors() }
        val custom = parseColorList(prefs.getString(KEY_CUSTOM_SWATCHES, null))
        val brushId = prefs.getInt(KEY_BRUSH_TYPE, BrushType.WHITEBOARD.id)
        val themeMode = StudioThemeMode.fromName(prefs.getString(KEY_THEME_MODE, StudioThemeMode.SYSTEM.name))
        return StudioPreferences(
            recentColors = recent,
            customSwatches = custom,
            activeColor = prefs.getInt(KEY_ACTIVE_COLOR, Color.BLACK),
            brushType = BrushType.fromId(brushId),
            minWidth = prefs.getFloat(KEY_MIN_WIDTH, 2f),
            maxWidth = prefs.getFloat(KEY_MAX_WIDTH, 24f),
            brushOpacity = prefs.getFloat(KEY_BRUSH_OPACITY, 1.0f),
            pressureExponent = prefs.getFloat(KEY_PRESSURE_EXP, 2.0f),
            smoothingLevel = prefs.getFloat(KEY_SMOOTHING, 0.5f),
            stylusOnlyMode = prefs.getBoolean(KEY_STYLUS_ONLY, false),
            twoFingerGestures = prefs.getBoolean(KEY_TWO_FINGER, true),
            themeMode = themeMode,
            fillTolerance = prefs.getFloat(KEY_FILL_TOLERANCE, 0.22f),
            fillFeather = prefs.getFloat(KEY_FILL_FEATHER, 0.75f)
        )
    }

    fun savePreferences(context: Context, state: StudioPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_RECENT_COLORS, encodeColorList(state.recentColors))
            .putString(KEY_CUSTOM_SWATCHES, encodeColorList(state.customSwatches))
            .putInt(KEY_ACTIVE_COLOR, state.activeColor)
            .putInt(KEY_BRUSH_TYPE, state.brushType.id)
            .putFloat(KEY_MIN_WIDTH, state.minWidth)
            .putFloat(KEY_MAX_WIDTH, state.maxWidth)
            .putFloat(KEY_BRUSH_OPACITY, state.brushOpacity)
            .putFloat(KEY_PRESSURE_EXP, state.pressureExponent)
            .putFloat(KEY_SMOOTHING, state.smoothingLevel)
            .putBoolean(KEY_STYLUS_ONLY, state.stylusOnlyMode)
            .putBoolean(KEY_TWO_FINGER, state.twoFingerGestures)
            .putString(KEY_THEME_MODE, state.themeMode.name)
            .putFloat(KEY_FILL_TOLERANCE, state.fillTolerance)
            .putFloat(KEY_FILL_FEATHER, state.fillFeather)
            .apply()
    }

    private fun parseColorList(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toIntOrNull() }
    }

    private fun encodeColorList(colors: List<Int>): String =
        colors.joinToString(",")

    suspend fun saveWipProject(context: Context, snapshot: Slate.WipProjectSnapshot) =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, WIP_DIR)
                if (!dir.exists()) dir.mkdirs()

                val expectedFiles = mutableSetOf(WIP_META_FILE)
                val layersArray = JSONArray()

                snapshot.layers.forEach { layer ->
                    val fileName = "layer_${layer.id}.png"
                    expectedFiles.add(fileName)
                    val outFile = File(dir, fileName)
                    FileOutputStream(outFile).use { os ->
                        layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)
                    }
                    if (!layer.bitmap.isRecycled) {
                        layer.bitmap.recycle()
                    }
                    layersArray.put(JSONObject().apply {
                        put("id", layer.id)
                        put("name", layer.name)
                        put("visible", layer.visible)
                        put("locked", layer.locked)
                        put("opacity", layer.opacity.toDouble())
                        put("blendMode", layer.blendMode.name)
                        put("file", fileName)
                    })
                }

                // Clean up stale layer files
                dir.listFiles()?.forEach { file ->
                    if (file.name !in expectedFiles) {
                        file.delete()
                    }
                }

                val root = JSONObject().apply {
                    put("width", snapshot.width)
                    put("height", snapshot.height)
                    put("paperStyle", snapshot.paperStyle.name)
                    put("guide", snapshot.guide.name)
                    put("activeLayerIndex", snapshot.activeLayerIndex)
                    put("layers", layersArray)
                }
                File(dir, WIP_META_FILE).writeText(root.toString())
            } catch (_: Exception) {
                snapshot.layers.forEach {
                    if (!it.bitmap.isRecycled) it.bitmap.recycle()
                }
            }
        }

    suspend fun loadWipProject(context: Context): LoadedWipProject? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, WIP_DIR)
                val metaFile = File(dir, WIP_META_FILE)
                if (!metaFile.exists()) return@withContext null

                val root = JSONObject(metaFile.readText())
                val width = root.optInt("width", 0)
                val height = root.optInt("height", 0)
                if (width <= 0 || height <= 0) return@withContext null

                val paperStyle = PaperStyle.fromName(root.optString("paperStyle", PaperStyle.WHITE.name))
                val guideName = root.optString("guide", CanvasGuide.NONE.name)
                val guide = CanvasGuide.entries.firstOrNull { it.name == guideName } ?: CanvasGuide.NONE
                val activeIndex = root.optInt("activeLayerIndex", 0)

                val layersArray = root.optJSONArray("layers") ?: return@withContext null
                val restored = mutableListOf<Slate.RestoredLayerInput>()
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inScaled = false
                }

                for (i in 0 until layersArray.length()) {
                    val obj = layersArray.getJSONObject(i)
                    val file = File(dir, obj.getString("file"))
                    if (!file.exists()) continue
                    val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: continue
                    restored.add(
                        Slate.RestoredLayerInput(
                            obj.optString("id", "layer_$i"),
                            obj.optString("name", "Layer ${i + 1}"),
                            obj.optBoolean("visible", true),
                            obj.optBoolean("locked", false),
                            obj.optDouble("opacity", 1.0).toFloat(),
                            LayerBlendMode.fromName(obj.optString("blendMode", LayerBlendMode.NORMAL.name)),
                            bmp
                        )
                    )
                }

                if (restored.isEmpty()) return@withContext null
                LoadedWipProject(width, height, paperStyle, guide, activeIndex, restored)
            } catch (_: Exception) {
                null
            }
        }

    fun createTimestampFilename(): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "Markers_${fmt.format(Date())}.png"
    }

    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val filename = createTimestampFilename()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Markers"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Could not create MediaStore entry")
                    resolver.openOutputStream(uri)?.use { os ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)) {
                            throw IllegalStateException("PNG compression failed")
                        }
                    } ?: throw IllegalStateException("Could not open output stream")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success("Saved to Pictures/Markers/$filename")
                } else {
                    val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                        ?: context.filesDir
                    val dir = File(baseDir, "Markers").apply { if (!exists()) mkdirs() }
                    val file = File(dir, filename)
                    FileOutputStream(file).use { os ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(file.absolutePath),
                        arrayOf("image/png"),
                        null
                    )
                    Result.success("Saved $filename")
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

    suspend fun exportToUri(context: Context, bitmap: Bitmap, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)) {
                        throw IllegalStateException("Failed to write PNG")
                    }
                } ?: throw IllegalStateException("Cannot open destination URI")
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

    suspend fun createShareIntent(context: Context, bitmap: Bitmap): Intent? =
        withContext(Dispatchers.IO) {
            try {
                val shareDir = File(context.cacheDir, SHARED_DIR).apply { if (!exists()) mkdirs() }
                val file = File(shareDir, "Markers_drawing.png")
                FileOutputStream(file).use { os ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                Intent.createChooser(sendIntent, "Share drawing")
            } catch (_: Exception) {
                null
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

    suspend fun decodeImageUriSafely(context: Context, uri: Uri, maxDim: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val w = boundsOpts.outWidth
                val h = boundsOpts.outHeight
                if (w <= 0 || h <= 0) return@withContext null

                var sampleSize = 1
                while (w / sampleSize > maxDim || h / sampleSize > maxDim) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (_: Exception) {
                null
            }
        }
}
