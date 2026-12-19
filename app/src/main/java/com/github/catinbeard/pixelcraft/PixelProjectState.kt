package com.github.catinbeard.pixelcraft

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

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

    var activePaletteColors = mutableStateOf(PalettePresets.bit8.colors.toMutableList())
        private set

    fun setActivePalette(palette: ColorPalette) {
        activePaletteColors.value = palette.colors.toMutableList()
    }

    var customPaletteColors = mutableStateOf(mutableListOf<Color>(Color.Red, Color.Blue, Color.Yellow, Color.Green))

    var onionSkinEnabled by mutableStateOf(true)

    var onionSkinOpacity by mutableStateOf(0.3f)

    var fingerDrawingLock by mutableStateOf(true) // true = touch scrolls only, stylus draws

    var projectName by mutableStateOf("sprite")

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

    fun addCustomColor(color: Color) {
        val list = customPaletteColors.value.toMutableList()
        if (!list.contains(color)) {
            list.add(color)
            customPaletteColors.value = list
        }
    }
}

data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
    fun contains(x: Int, y: Int): Boolean = x in left..right && y in top..bottom
}
