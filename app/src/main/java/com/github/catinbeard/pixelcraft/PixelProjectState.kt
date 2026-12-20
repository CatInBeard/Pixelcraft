package com.github.catinbeard.pixelcraft

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class PixelProjectState(
    initialWidth: Int = 32,
    initialHeight: Int = 32
) {
    var width by mutableStateOf(initialWidth)
        private set

    var height by mutableStateOf(initialHeight)
        private set

    // Each frame is a 1D IntArray of ARGB colors of size width * height
    var frames by mutableStateOf(listOf(IntArray(initialWidth * initialHeight) { 0 }))
        private set

    var currentFrameIndex by mutableStateOf(0)
        private set

    private var _currentTool = mutableStateOf(PixelTool.BRUSH)
    var currentTool: PixelTool
        get() = _currentTool.value
        set(value) {
            if (_currentTool.value == PixelTool.SELECT_MOVE && value != PixelTool.SELECT_MOVE) {
                selectedPixels = null
                floatingSelectionPixels = null
                lassoPathPoints = emptyList()
                selectionMoveDx = 0
                selectionMoveDy = 0
            }
            _currentTool.value = value
        }

    var currentColor by mutableStateOf(Color.Black)

    var activePaletteId by mutableStateOf<String>(PalettePresets.bit8.id)
        private set

    var activePaletteColors = mutableStateOf(PalettePresets.bit8.colors.toMutableList())
        private set

    fun setActivePalette(palette: ColorPalette) {
        activePaletteId = palette.id
        activePaletteColors.value = palette.colors.toMutableList()
        val firstOpaque = palette.colors.firstOrNull { it != Color.Transparent && it.alpha > 0f }
        if (firstOpaque != null) {
            currentColor = firstOpaque
        }
    }

    var customPalettes = mutableStateOf<List<ColorPalette>>(emptyList())
        private set

    private var paletteStorage: PaletteStorage? = null

    fun initPaletteStorage(context: Context) {
        val storage = PaletteStorage(context)
        paletteStorage = storage
        customPalettes.value = storage.loadCustomPalettes()
    }

    fun saveCustomPalette(name: String): ColorPalette {
        val newPalette = ColorPalette(
            name = name.ifBlank { "Custom Palette" },
            colors = activePaletteColors.value.toList(),
            isCustom = true
        )
        val updated = customPalettes.value + newPalette
        customPalettes.value = updated
        paletteStorage?.saveCustomPalettes(updated)
        setActivePalette(newPalette)
        return newPalette
    }

    fun deleteCustomPalette(palette: ColorPalette) {
        val updated = customPalettes.value.filter { it.id != palette.id }
        customPalettes.value = updated
        paletteStorage?.saveCustomPalettes(updated)
        if (activePaletteId == palette.id) {
            setActivePalette(PalettePresets.bit8)
        }
    }

    fun addColorToActivePalette(color: Color) {
        val list = activePaletteColors.value.toMutableList()
        if (!list.contains(color)) {
            list.add(color)
            activePaletteColors.value = list
        }
    }

    fun removeColorFromActivePalette(color: Color) {
        if (activePaletteColors.value.size <= 1) return // Keep at least 1 color
        val list = activePaletteColors.value.toMutableList()
        list.remove(color)
        activePaletteColors.value = list
    }

    private var settingsStorage: SettingsStorage? = null

    fun initSettings(context: Context) {
        val storage = SettingsStorage(context)
        settingsStorage = storage
        _onionSkinEnabled.value = storage.loadOnionSkinEnabled(true)
        _onionSkinOpacity.value = storage.loadOnionSkinOpacity(0.3f)
        _fingerDrawingLock.value = storage.loadFingerDrawingLock(true)
        _projectName.value = storage.loadProjectName("sprite")
        _animationFps.value = storage.loadAnimationFps(6)
    }

    private val _onionSkinEnabled = mutableStateOf(true)
    var onionSkinEnabled: Boolean
        get() = _onionSkinEnabled.value
        set(value) {
            _onionSkinEnabled.value = value
            settingsStorage?.saveOnionSkinEnabled(value)
        }

    private val _onionSkinOpacity = mutableStateOf(0.3f)
    var onionSkinOpacity: Float
        get() = _onionSkinOpacity.value
        set(value) {
            _onionSkinOpacity.value = value
            settingsStorage?.saveOnionSkinOpacity(value)
        }

    private val _fingerDrawingLock = mutableStateOf(true)
    var fingerDrawingLock: Boolean
        get() = _fingerDrawingLock.value
        set(value) {
            _fingerDrawingLock.value = value
            settingsStorage?.saveFingerDrawingLock(value)
        }

    private val _projectName = mutableStateOf("sprite")
    var projectName: String
        get() = _projectName.value
        set(value) {
            _projectName.value = value
            settingsStorage?.saveProjectName(value)
        }

    private val _animationFps = mutableStateOf(6)
    var animationFps: Int
        get() = _animationFps.value
        set(value) {
            _animationFps.value = value.coerceIn(1, 30)
            settingsStorage?.saveAnimationFps(_animationFps.value)
        }

    var exportDirectoryUri by mutableStateOf<String?>(null)

    // Selection state for SELECT_MOVE tool (Lasso & Move)
    var selectedPixels by mutableStateOf<Set<Pair<Int, Int>>?>(null)
    var lassoPathPoints by mutableStateOf<List<Pair<Int, Int>>>(emptyList())
    var floatingSelectionPixels by mutableStateOf<Map<Pair<Int, Int>, Int>?>(null)
    var selectionMoveDx by mutableStateOf(0)
    var selectionMoveDy by mutableStateOf(0)

    // Undo / Redo per frame or global
    private val undoStack = mutableListOf<List<IntArray>>()
    private val redoStack = mutableListOf<List<IntArray>>()

    init {
        saveStateToUndo()
    }

    fun saveStateToUndo() {
        val snapshot = frames.map { it.clone() }
        undoStack.add(snapshot)
        if (undoStack.size > 50) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun modifyCurrentFrame(action: (IntArray) -> Unit, saveUndo: Boolean = true) {
        if (saveUndo) {
            saveStateToUndo()
        }
        val newFrames = frames.mapIndexed { idx, frame ->
            if (idx == currentFrameIndex) {
                val copy = frame.clone()
                action(copy)
                copy
            } else {
                frame.clone()
            }
        }
        frames = newFrames
    }

    fun setCanvasSize(newWidth: Int, newHeight: Int) {
        width = newWidth
        height = newHeight
        frames = listOf(IntArray(newWidth * newHeight) { 0 })
        currentFrameIndex = 0
        undoStack.clear()
        redoStack.clear()
        saveStateToUndo()
    }

    fun addFrame() {
        saveStateToUndo()
        val newFrame = IntArray(width * height) { 0 }
        // Optionally copy previous frame or leave blank. Blank is standard for pixel animation.
        frames = frames + newFrame
        currentFrameIndex = frames.size - 1
    }

    fun addFrameWithData(frameData: IntArray) {
        saveStateToUndo()
        frames = frames + frameData
        currentFrameIndex = frames.size - 1
    }

    fun setFrameData(index: Int, frameData: IntArray) {
        if (index in frames.indices) {
            saveStateToUndo()
            val mutableList = frames.toMutableList()
            mutableList[index] = frameData
            frames = mutableList
        }
    }

    fun duplicateFrame(index: Int) {
        if (index !in frames.indices) return
        saveStateToUndo()
        val copy = frames[index].clone()
        val mutableList = frames.toMutableList()
        mutableList.add(index + 1, copy)
        frames = mutableList
        currentFrameIndex = index + 1
    }

    fun deleteFrame(index: Int) {
        if (frames.size <= 1) return // Keep at least one frame
        saveStateToUndo()
        val mutableList = frames.toMutableList()
        mutableList.removeAt(index)
        frames = mutableList
        currentFrameIndex = minOf(currentFrameIndex, frames.size - 1)
    }

    fun selectFrame(index: Int) {
        if (index in frames.indices) {
            currentFrameIndex = index
        }
    }

    fun undo() {
        if (undoStack.size > 1) {
            val current = undoStack.removeAt(undoStack.size - 1)
            redoStack.add(current)
            frames = undoStack.last().map { it.clone() }
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            val next = redoStack.removeAt(redoStack.size - 1)
            undoStack.add(next)
            frames = next.map { it.clone() }
        }
    }
}

data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
    fun contains(x: Int, y: Int): Boolean = x in left..right && y in top..bottom
}
