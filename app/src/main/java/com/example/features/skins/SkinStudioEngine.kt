package com.example.features.skins

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

enum class SkinTool {
    PENCIL,
    ERASER,
    COLOR_PICKER,
    FILL_BUCKET,
    LINE,
    RECTANGLE
}

enum class SkinModelType(val label: String) {
    CLASSIC("Classic (4px)"),
    SLIM("Slim (3px)")
}

enum class SkinBodyRegion(
    val label: String,
    val baseX: Int,
    val baseY: Int,
    val width: Int,
    val height: Int,
    val overlayX: Int,
    val overlayY: Int
) {
    HEAD_FRONT("Head Front", 8, 8, 8, 8, 40, 8),
    HEAD_BACK("Head Back", 24, 8, 8, 8, 56, 8),
    TORSO_FRONT("Torso Front", 20, 20, 8, 12, 20, 36),
    TORSO_BACK("Torso Back", 32, 20, 8, 12, 32, 36),
    RIGHT_ARM_FRONT("R. Arm Front", 44, 20, 4, 12, 44, 36),
    RIGHT_ARM_BACK("R. Arm Back", 52, 20, 4, 12, 52, 36),
    LEFT_ARM_FRONT("L. Arm Front", 36, 52, 4, 12, 52, 52),
    LEFT_ARM_BACK("L. Arm Back", 44, 52, 4, 12, 60, 52),
    RIGHT_LEG_FRONT("R. Leg Front", 4, 20, 4, 12, 4, 36),
    RIGHT_LEG_BACK("R. Leg Back", 12, 20, 4, 12, 12, 36),
    LEFT_LEG_FRONT("L. Leg Front", 20, 52, 4, 12, 4, 52),
    LEFT_LEG_BACK("L. Leg Back", 28, 52, 4, 12, 12, 52),
    FULL_SHEET("Full 64x64", 0, 0, 64, 64, 0, 0)
}

enum class SkinPresetStyle(val label: String) {
    ICE_PILOT("ICE Pilot"),
    FROST_KNIGHT("Frost Knight"),
    CLASSIC_STEVE("Classic")
}

enum class LocalCapeStyle(val id: String, val displayName: String, val subtitle: String) {
    ICE_FROST_WING("ice_frost_wing", "ICE Frost Wing", "Cryo cyan crest on obsidian cloak"),
    GLACIER_SHARD("glacier_shard", "Glacier Shard", "Arctic prism diamond weave"),
    OBSIDIAN_CORE("obsidian_core", "Obsidian Core", "Deep void armor cape with mint trim"),
    EMBER_BLAZE("ember_blaze", "Solar Ember", "Amber molten edge crest")
}

/**
 * Full 64x64 Minecraft Java skin pixel editor engine with Undo/Redo, Flood Fill,
 * smooth stroke dragging, Bresenham Line, Rectangle, Mirror Painting, Presets, and PNG Export/Import.
 */
class SkinCanvasState {
    val size = 64
    var pixels: IntArray = createDefaultIceSkin()
        private set

    private val undoStack = ArrayDeque<IntArray>()
    private val redoStack = ArrayDeque<IntArray>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    private fun pushUndoSnapshot() {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(pixels.copyOf())
        redoStack.clear()
    }

    fun beginStroke() {
        pushUndoSnapshot()
    }

    fun applyStrokePixel(
        x: Int,
        y: Int,
        erase: Boolean,
        colorArgb: Int,
        mirrorX: Boolean,
        regionWidth: Int = size,
        regionOriginX: Int = 0
    ) {
        if (x !in 0 until size || y !in 0 until size) return
        val value = if (erase) 0x00000000 else colorArgb
        setPixelInternal(x, y, value)
        if (mirrorX) {
            val mx = regionOriginX + (regionWidth - 1 - (x - regionOriginX))
            setPixelInternal(mx, y, value)
        }
    }

    fun loadPreset(style: SkinPresetStyle) {
        pushUndoSnapshot()
        pixels = when (style) {
            SkinPresetStyle.ICE_PILOT -> createDefaultIceSkin()
            SkinPresetStyle.FROST_KNIGHT -> createFrostKnightSkin()
            SkinPresetStyle.CLASSIC_STEVE -> createClassicSteveSkin()
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(pixels.copyOf())
        pixels = prev
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(pixels.copyOf())
        pixels = next
    }

    fun getPixel(x: Int, y: Int): Int {
        if (x !in 0 until size || y !in 0 until size) return 0
        return pixels[y * size + x]
    }

    fun applyPointTool(
        x: Int,
        y: Int,
        tool: SkinTool,
        colorArgb: Int,
        mirrorX: Boolean,
        regionWidth: Int = size,
        regionOriginX: Int = 0
    ): Int? {
        if (x !in 0 until size || y !in 0 until size) return null
        if (tool == SkinTool.COLOR_PICKER) {
            return getPixel(x, y)
        }
        pushUndoSnapshot()
        when (tool) {
            SkinTool.PENCIL -> {
                setPixelInternal(x, y, colorArgb)
                if (mirrorX) {
                    val mx = regionOriginX + (regionWidth - 1 - (x - regionOriginX))
                    setPixelInternal(mx, y, colorArgb)
                }
            }
            SkinTool.ERASER -> {
                setPixelInternal(x, y, 0x00000000)
                if (mirrorX) {
                    val mx = regionOriginX + (regionWidth - 1 - (x - regionOriginX))
                    setPixelInternal(mx, y, 0x00000000)
                }
            }
            SkinTool.FILL_BUCKET -> floodFill(x, y, colorArgb)
            else -> Unit
        }
        return null
    }

    fun applyLine(x0: Int, y0: Int, x1: Int, y1: Int, colorArgb: Int, mirrorX: Boolean) {
        pushUndoSnapshot()
        var cx = x0
        var cy = y0
        val dx = abs(x1 - x0)
        val sx = if (x0 < x1) 1 else -1
        val dy = -abs(y1 - y0)
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            setPixelInternal(cx, cy, colorArgb)
            if (mirrorX) setPixelInternal(size - 1 - cx, cy, colorArgb)
            if (cx == x1 && cy == y1) break
            val e2 = 2 * err
            if (e2 >= dy) {
                err += dy
                cx += sx
            }
            if (e2 <= dx) {
                err += dx
                cy += sy
            }
        }
    }

    fun applyRectangle(x0: Int, y0: Int, x1: Int, y1: Int, colorArgb: Int) {
        pushUndoSnapshot()
        val minX = minOf(x0, x1).coerceIn(0, size - 1)
        val maxX = maxOf(x0, x1).coerceIn(0, size - 1)
        val minY = minOf(y0, y1).coerceIn(0, size - 1)
        val maxY = maxOf(y0, y1).coerceIn(0, size - 1)
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                setPixelInternal(x, y, colorArgb)
            }
        }
    }

    private fun setPixelInternal(x: Int, y: Int, argb: Int) {
        if (x in 0 until size && y in 0 until size) {
            pixels[y * size + x] = argb
        }
    }

    private fun floodFill(startX: Int, startY: Int, replacement: Int) {
        val target = getPixel(startX, startY)
        if (target == replacement) return
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(startX to startY)
        val visited = BooleanArray(size * size)
        while (queue.isNotEmpty()) {
            val (x, y) = queue.removeFirst()
            if (x !in 0 until size || y !in 0 until size) continue
            val idx = y * size + x
            if (visited[idx] || pixels[idx] != target) continue
            visited[idx] = true
            pixels[idx] = replacement
            queue.add((x + 1) to y)
            queue.add((x - 1) to y)
            queue.add(x to (y + 1))
            queue.add(x to (y - 1))
        }
    }

    fun toBitmap(): Bitmap {
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    fun toPngBytes(): ByteArray {
        val bmp = toBitmap()
        return ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }

    fun loadFromBitmap(bitmap: Bitmap) {
        pushUndoSnapshot()
        val scaled = if (bitmap.width == 64 && bitmap.height == 64) {
            bitmap
        } else if (bitmap.width == 64 && bitmap.height == 32) {
            // Upgrade legacy 64x32 skin into 64x64 layout cleanly
            val out = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val legacyPixels = IntArray(64 * 32)
            bitmap.getPixels(legacyPixels, 0, 64, 0, 0, 64, 32)
            out.setPixels(legacyPixels, 0, 64, 0, 0, 64, 32)
            out
        } else {
            Bitmap.createScaledBitmap(bitmap, 64, 64, false)
        }
        val arr = IntArray(64 * 64)
        scaled.getPixels(arr, 0, 64, 0, 0, 64, 64)
        pixels = arr
    }

    companion object {
        private fun fillRectIn(arr: IntArray, rx: Int, ry: Int, rw: Int, rh: Int, argb: Int) {
            for (y in ry until (ry + rh)) {
                for (x in rx until (rx + rw)) {
                    if (x in 0..63 && y in 0..63) arr[y * 64 + x] = argb
                }
            }
        }

        fun createDefaultIceSkin(): IntArray {
            val arr = IntArray(64 * 64) { 0x00000000 }
            val skin = Color(0xFFE0B495).toArgb()
            val hair = Color(0xFF0F172A).toArgb()
            val cyan = Color(0xFF38BDF8).toArgb()
            val deepNavy = Color(0xFF0C4A6E).toArgb()
            val darkSlate = Color(0xFF1E293B).toArgb()
            val white = Color(0xFFF8FAFC).toArgb()

            fillRectIn(arr, 0, 0, 32, 16, skin)
            fillRectIn(arr, 8, 0, 8, 8, hair)
            fillRectIn(arr, 24, 8, 8, 8, hair)
            fillRectIn(arr, 8, 8, 8, 2, hair)
            arr[11 * 64 + 9] = white; arr[11 * 64 + 10] = cyan
            arr[11 * 64 + 13] = cyan; arr[11 * 64 + 14] = white
            fillRectIn(arr, 16, 16, 24, 16, deepNavy)
            fillRectIn(arr, 22, 21, 4, 6, cyan)
            fillRectIn(arr, 34, 21, 4, 6, cyan)
            fillRectIn(arr, 40, 16, 16, 16, darkSlate)
            fillRectIn(arr, 44, 29, 4, 3, skin)
            fillRectIn(arr, 32, 48, 16, 16, darkSlate)
            fillRectIn(arr, 36, 61, 4, 3, skin)
            fillRectIn(arr, 0, 16, 16, 16, hair)
            fillRectIn(arr, 16, 48, 16, 16, hair)
            return arr
        }

        fun createFrostKnightSkin(): IntArray {
            val arr = IntArray(64 * 64) { 0x00000000 }
            val visor = Color(0xFF38BDF8).toArgb()
            val steel = Color(0xFF334155).toArgb()
            val darkArmor = Color(0xFF0F172A).toArgb()
            val trim = Color(0xFF2DD4BF).toArgb()

            fillRectIn(arr, 0, 0, 32, 16, steel)
            fillRectIn(arr, 9, 11, 6, 2, visor)
            fillRectIn(arr, 16, 16, 24, 16, darkArmor)
            fillRectIn(arr, 21, 20, 6, 8, trim)
            fillRectIn(arr, 33, 20, 6, 8, trim)
            fillRectIn(arr, 40, 16, 16, 16, steel)
            fillRectIn(arr, 32, 48, 16, 16, steel)
            fillRectIn(arr, 0, 16, 16, 16, darkArmor)
            fillRectIn(arr, 16, 48, 16, 16, darkArmor)
            return arr
        }

        fun createClassicSteveSkin(): IntArray {
            val arr = IntArray(64 * 64) { 0x00000000 }
            val skin = Color(0xFFC69570).toArgb()
            val hair = Color(0xFF3B2417).toArgb()
            val eyeBlue = Color(0xFF3B82F6).toArgb()
            val white = Color(0xFFF8FAFC).toArgb()
            val shirt = Color(0xFF0891B2).toArgb()
            val pants = Color(0xFF1D4ED8).toArgb()

            fillRectIn(arr, 0, 0, 32, 16, skin)
            fillRectIn(arr, 8, 0, 8, 8, hair)
            fillRectIn(arr, 24, 8, 8, 8, hair)
            fillRectIn(arr, 8, 8, 8, 2, hair)
            arr[11 * 64 + 9] = white; arr[11 * 64 + 10] = eyeBlue
            arr[11 * 64 + 13] = eyeBlue; arr[11 * 64 + 14] = white
            fillRectIn(arr, 16, 16, 24, 16, shirt)
            fillRectIn(arr, 40, 16, 16, 16, skin)
            fillRectIn(arr, 40, 16, 16, 4, shirt)
            fillRectIn(arr, 32, 48, 16, 16, skin)
            fillRectIn(arr, 32, 48, 16, 4, shirt)
            fillRectIn(arr, 0, 16, 16, 16, pants)
            fillRectIn(arr, 16, 48, 16, 16, pants)
            return arr
        }
    }
}

class SkinStorageManager(private val context: Context) {
    private val skinsDir: File
        get() = File(context.filesDir, "ice_skins").apply { mkdirs() }

    private val capesDir: File
        get() = File(context.filesDir, "ice_capes").apply { mkdirs() }

    fun saveSkinPng(fileName: String, pngBytes: ByteArray): File {
        val clean = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
        val file = File(skinsDir, if (clean.endsWith(".png", true)) clean else "$clean.png")
        file.writeBytes(pngBytes)
        return file
    }

    fun loadSkinBitmap(fileName: String): Bitmap? {
        val file = File(skinsDir, fileName)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun saveActiveLocalCapePng(pngBytes: ByteArray): File {
        val file = File(capesDir, "active_local_cape.png")
        file.writeBytes(pngBytes)
        return file
    }

    fun loadActiveLocalCapeBitmap(): Bitmap? {
        val file = File(capesDir, "active_local_cape.png")
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun generateLocalCapeBitmap(style: LocalCapeStyle): Bitmap {
        val w = 64
        val h = 32
        val pixels = IntArray(w * h) { 0x00000000 }
        fun fill(rx: Int, ry: Int, rw: Int, rh: Int, argb: Int) {
            for (y in ry until (ry + rh)) {
                for (x in rx until (rx + rw)) {
                    if (x in 0 until w && y in 0 until h) pixels[y * w + x] = argb
                }
            }
        }
        val baseColor: Int
        val borderColor: Int
        val emblemColor: Int
        when (style) {
            LocalCapeStyle.ICE_FROST_WING -> {
                baseColor = Color(0xFF0A1428).toArgb()
                borderColor = Color(0xFF38BDF8).toArgb()
                emblemColor = Color(0xFF7DD3FC).toArgb()
            }
            LocalCapeStyle.GLACIER_SHARD -> {
                baseColor = Color(0xFF0F2942).toArgb()
                borderColor = Color(0xFF2DD4BF).toArgb()
                emblemColor = Color(0xFFE0F2FE).toArgb()
            }
            LocalCapeStyle.OBSIDIAN_CORE -> {
                baseColor = Color(0xFF141126).toArgb()
                borderColor = Color(0xFFA78BFA).toArgb()
                emblemColor = Color(0xFF2DD4BF).toArgb()
            }
            LocalCapeStyle.EMBER_BLAZE -> {
                baseColor = Color(0xFF2A0F14).toArgb()
                borderColor = Color(0xFFFBBF24).toArgb()
                emblemColor = Color(0xFFFB7185).toArgb()
            }
        }
        // Standard Minecraft cape front (1..10, 1..16) and back (12..21, 1..16)
        fill(1, 1, 10, 16, baseColor)
        fill(12, 1, 10, 16, baseColor)
        // Top/bottom edges
        fill(1, 0, 10, 1, borderColor)
        fill(11, 0, 10, 1, borderColor)
        // Outer rim on front cape
        fill(1, 1, 10, 1, borderColor)
        fill(1, 16, 10, 1, borderColor)
        fill(1, 1, 1, 16, borderColor)
        fill(10, 1, 1, 16, borderColor)
        // Center ICE diamond emblem (x=4..7, y=5..12)
        fill(5, 5, 2, 8, emblemColor)
        fill(4, 7, 4, 4, emblemColor)
        fill(3, 8, 6, 2, borderColor)
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun importPngFromUri(uri: Uri): Result<Bitmap> {
        return try {
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: error("Invalid PNG image.")
            Result.success(bmp)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportPngToUri(uri: Uri, pngBytes: ByteArray): Result<Unit> {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(pngBytes) }
                ?: error("Unable to open destination file.")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
