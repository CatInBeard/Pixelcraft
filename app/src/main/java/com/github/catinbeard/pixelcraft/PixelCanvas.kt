package com.github.catinbeard.pixelcraft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import java.util.LinkedList
import java.util.Queue

@Composable
fun PixelCanvas(
    state: PixelProjectState,
    modifier: Modifier = Modifier
) {
    val currentFrameIndex = state.currentFrameIndex
    val framesHash = state.frames.sumOf { it.contentHashCode() }

    key(currentFrameIndex) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                PixelCanvasView(context, state)
            },
            update = { view ->
                view.projectState = state
                if (framesHash != 0) {}
                view.invalidate()
            }
        )
    }
}

class PixelCanvasView(context: Context, var projectState: PixelProjectState) : View(context) {

    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private var isDraggingSelection = false
    private var dragStartX = 0
    private var dragStartY = 0

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scale = (scale * detector.scaleFactor).coerceIn(0.5f, 50f)
            invalidate()
            return true
        }
    })

    private val gridPaint = Paint().apply {
        color = android.graphics.Color.LTGRAY
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }

    private val selectionPaint = Paint().apply {
        color = android.graphics.Color.BLUE
        strokeWidth = 2f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
    }

    private val lightCheckPaint = Paint().apply { color = 0xFFE0E0E0.toInt() }
    private val darkCheckPaint = Paint().apply { color = 0xFFC0C0C0.toInt() }
    private val pixelPaint = Paint()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        val pointerIndex = event.actionIndex
        val toolType = event.getToolType(pointerIndex)
        val isStylus = (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER)
        val isFinger = (toolType == MotionEvent.TOOL_TYPE_FINGER)

        val shouldDraw = if (isStylus) {
            true
        } else if (isFinger) {
            !projectState.fingerDrawingLock
        } else {
            true
        }

        val action = event.actionMasked

        // If panning
        if ((!shouldToolDraw(projectState.currentTool, shouldDraw) && projectState.currentTool != PixelTool.SELECT_MOVE) || scaleDetector.isInProgress) {
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    offsetX += dx
                    offsetY += dy
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                }
            }
            return true
        }

        val canvasWidth = projectState.width
        val canvasHeight = projectState.height
        val minDim = minOf(width, height).toFloat()
        val maxCanvasDim = maxOf(canvasWidth, canvasHeight).toFloat()
        val pixelSize = (minDim / maxCanvasDim) * scale
        val gridPixelWidth = canvasWidth * pixelSize
        val gridPixelHeight = canvasHeight * pixelSize
        val startX = (width - gridPixelWidth) / 2f + offsetX
        val startY = (height - gridPixelHeight) / 2f + offsetY

        fun getPixelCoords(x: Float, y: Float): Pair<Int, Int>? {
            val localX = (x - startX) / pixelSize
            val localY = (y - startY) / pixelSize
            val px = localX.toInt()
            val py = localY.toInt()
            if (px in 0 until canvasWidth && py in 0 until canvasHeight) {
                return Pair(px, py)
            }
            return null
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val coords = getPixelCoords(event.x, event.y)
                if (coords != null) {
                    val (x, y) = coords
                    when (projectState.currentTool) {
                        PixelTool.BRUSH, PixelTool.ERASER -> {
                            projectState.saveStateToUndo()
                            val colorToDraw = if (projectState.currentTool == PixelTool.ERASER || projectState.currentColor == Color.Transparent || projectState.currentColor.alpha == 0f) {
                                0
                            } else {
                                projectState.currentColor.toArgb()
                            }
                            projectState.modifyCurrentFrame({ frame ->
                                frame[y * canvasWidth + x] = colorToDraw
                            }, saveUndo = false)
                            invalidate()
                        }
                        PixelTool.SELECT_MOVE -> {
                            val selected = projectState.selectedPixels
                            val shiftedSelected = selected?.map { (px, py) ->
                                Pair(px + projectState.selectionMoveDx, py + projectState.selectionMoveDy)
                            }?.toSet()

                            if (shiftedSelected != null && shiftedSelected.contains(Pair(x, y))) {
                                // Tapped inside active selection -> start moving
                                isDraggingSelection = true
                                dragStartX = x
                                dragStartY = y
                                if (projectState.floatingSelectionPixels == null) {
                                    projectState.saveStateToUndo()
                                    val floating = mutableMapOf<Pair<Int, Int>, Int>()
                                    projectState.modifyCurrentFrame({ frame ->
                                        selected.forEach { (px, py) ->
                                            val idx = py * canvasWidth + px
                                            val color = frame[idx]
                                            if (color != 0) {
                                                floating[Pair(px, py)] = color
                                                frame[idx] = 0 // Cut pixels from frame
                                            }
                                        }
                                    }, saveUndo = false)
                                    projectState.floatingSelectionPixels = floating
                                }
                            } else {
                                // Commit previous selection if any, and start new lasso
                                commitSelection()
                                projectState.lassoPathPoints = listOf(Pair(x, y))
                            }
                        }
                        PixelTool.EYEDROPPER -> {
                            val currentFrame = projectState.frames.getOrNull(projectState.currentFrameIndex)
                            if (currentFrame != null) {
                                val colorInt = currentFrame[y * canvasWidth + x]
                                if (colorInt != 0) {
                                    projectState.currentColor = Color(colorInt)
                                }
                            }
                        }
                        else -> {}
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val coords = getPixelCoords(event.x, event.y)
                if (coords != null) {
                    val (x, y) = coords
                    when (projectState.currentTool) {
                        PixelTool.BRUSH, PixelTool.ERASER -> {
                            val colorToDraw = if (projectState.currentTool == PixelTool.ERASER || projectState.currentColor == Color.Transparent || projectState.currentColor.alpha == 0f) {
                                0
                            } else {
                                projectState.currentColor.toArgb()
                            }
                            projectState.modifyCurrentFrame({ frame ->
                                frame[y * canvasWidth + x] = colorToDraw
                            }, saveUndo = false)
                            invalidate()
                        }
                        PixelTool.SELECT_MOVE -> {
                            if (isDraggingSelection) {
                                val dx = x - dragStartX
                                val dy = y - dragStartY
                                if (dx != 0 || dy != 0) {
                                    projectState.selectionMoveDx += dx
                                    projectState.selectionMoveDy += dy
                                    dragStartX = x
                                    dragStartY = y
                                }
                            } else {
                                // Draw lasso path
                                val currentPath = projectState.lassoPathPoints
                                if (currentPath.isEmpty() || currentPath.last() != Pair(x, y)) {
                                    projectState.lassoPathPoints = currentPath + Pair(x, y)
                                }
                            }
                            invalidate()
                        }
                        else -> {}
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (projectState.currentTool == PixelTool.SELECT_MOVE) {
                    if (isDraggingSelection) {
                        isDraggingSelection = false
                        commitSelection()
                    } else if (projectState.lassoPathPoints.isNotEmpty()) {
                        // Finish lasso selection
                        val path = projectState.lassoPathPoints
                        if (path.size >= 3) {
                            val computedPixels = computeLassoPixels(path, canvasWidth, canvasHeight)
                            projectState.selectedPixels = computedPixels
                            projectState.selectionMoveDx = 0
                            projectState.selectionMoveDy = 0
                        }
                        projectState.lassoPathPoints = emptyList()
                    }
                    invalidate()
                } else if (projectState.currentTool == PixelTool.FILL) {
                    val coords = getPixelCoords(event.x, event.y)
                    if (coords != null) {
                        val (startXCoord, startYCoord) = coords
                        val currentFrame = projectState.frames.getOrNull(projectState.currentFrameIndex)
                        if (currentFrame != null) {
                            val targetColor = currentFrame[startYCoord * canvasWidth + startXCoord]
                            val fillColor = if (projectState.currentColor == Color.Transparent || projectState.currentColor.alpha == 0f) {
                                0
                            } else {
                                projectState.currentColor.toArgb()
                            }
                            if (targetColor != fillColor) {
                                projectState.saveStateToUndo()
                                projectState.modifyCurrentFrame({ frame ->
                                    val queue: Queue<Pair<Int, Int>> = LinkedList()
                                    queue.add(Pair(startXCoord, startYCoord))
                                    val visited = BooleanArray(canvasWidth * canvasHeight)

                                    while (queue.isNotEmpty()) {
                                        val (cx, cy) = queue.poll() ?: break
                                        val idx = cy * canvasWidth + cx
                                        if (cx !in 0 until canvasWidth || cy !in 0 until canvasHeight) continue
                                        if (visited[idx]) continue
                                        visited[idx] = true

                                        if (frame[idx] == targetColor) {
                                            frame[idx] = fillColor
                                            queue.add(Pair(cx + 1, cy))
                                            queue.add(Pair(cx - 1, cy))
                                            queue.add(Pair(cx, cy + 1))
                                            queue.add(Pair(cx, cy - 1))
                                        }
                                    }
                                }, saveUndo = false)
                                invalidate()
                            }
                        }
                    }
                }
            }
        }
        return true
    }

    private fun commitSelection() {
        val floating = projectState.floatingSelectionPixels
        val selected = projectState.selectedPixels
        val dx = projectState.selectionMoveDx
        val dy = projectState.selectionMoveDy
        val canvasWidth = projectState.width
        val canvasHeight = projectState.height

        if (floating != null && selected != null) {
            projectState.modifyCurrentFrame({ frame ->
                floating.forEach { (coord, color) ->
                    val targetX = coord.first + dx
                    val targetY = coord.second + dy
                    if (targetX in 0 until canvasWidth && targetY in 0 until canvasHeight) {
                        frame[targetY * canvasWidth + targetX] = color
                    }
                }
            }, saveUndo = false)
            projectState.floatingSelectionPixels = null
            projectState.selectedPixels = selected.map { (px, py) -> Pair(px + dx, py + dy) }.toSet()
            projectState.selectionMoveDx = 0
            projectState.selectionMoveDy = 0
        }
    }

    private fun computeLassoPixels(points: List<Pair<Int, Int>>, width: Int, height: Int): Set<Pair<Int, Int>> {
        val minX = points.minOf { it.first }.coerceIn(0, width - 1)
        val maxX = points.maxOf { it.first }.coerceIn(0, width - 1)
        val minY = points.minOf { it.second }.coerceIn(0, height - 1)
        val maxY = points.maxOf { it.second }.coerceIn(0, height - 1)

        val result = mutableSetOf<Pair<Int, Int>>()
        for (py in minY..maxY) {
            for (px in minX..maxX) {
                if (isPointInPolygon(px, py, points)) {
                    result.add(Pair(px, py))
                }
            }
        }
        result.addAll(points)
        return result
    }

    private fun isPointInPolygon(px: Int, py: Int, polygon: List<Pair<Int, Int>>): Boolean {
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].first.toFloat()
            val yi = polygon[i].second.toFloat()
            val xj = polygon[j].first.toFloat()
            val yj = polygon[j].second.toFloat()

            val intersect = ((yi > py) != (yj > py)) && (px < (xj - xi) * (py - yi) / (yj - yi) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun shouldToolDraw(tool: PixelTool, shouldDraw: Boolean): Boolean {
        return tool == PixelTool.SELECT_MOVE || shouldDraw
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)

        val canvasWidth = projectState.width
        val canvasHeight = projectState.height
        val minDim = minOf(width, height).toFloat()
        val maxCanvasDim = maxOf(canvasWidth, canvasHeight).toFloat()
        val pixelSize = (minDim / maxCanvasDim) * scale
        val gridPixelWidth = canvasWidth * pixelSize
        val gridPixelHeight = canvasHeight * pixelSize
        val startX = (width - gridPixelWidth) / 2f + offsetX
        val startY = (height - gridPixelHeight) / 2f + offsetY

        canvas.save()
        canvas.translate(startX, startY)

        // Draw checkered background
        for (y in 0 until canvasHeight) {
            for (x in 0 until canvasWidth) {
                val paint = if ((x + y) % 2 == 0) lightCheckPaint else darkCheckPaint
                canvas.drawRect(
                    x * pixelSize,
                    y * pixelSize,
                    (x + 1) * pixelSize,
                    (y + 1) * pixelSize,
                    paint
                )
            }
        }

        // Draw onion skin
        if (projectState.onionSkinEnabled && projectState.currentFrameIndex > 0) {
            val prevFrame = projectState.frames.getOrNull(projectState.currentFrameIndex - 1)
            if (prevFrame != null) {
                drawFrame(canvas, prevFrame, canvasWidth, canvasHeight, pixelSize, alpha = projectState.onionSkinOpacity)
            }
        }

        // Draw current frame
        val currentFrame = projectState.frames.getOrNull(projectState.currentFrameIndex)
        if (currentFrame != null) {
            drawFrame(canvas, currentFrame, canvasWidth, canvasHeight, pixelSize, alpha = 1.0f)
        }

        // Draw floating selection pixels when moving
        projectState.floatingSelectionPixels?.let { floating ->
            val dx = projectState.selectionMoveDx
            val dy = projectState.selectionMoveDy
            floating.forEach { (coord, color) ->
                val targetX = coord.first + dx
                val targetY = coord.second + dy
                pixelPaint.color = color
                pixelPaint.alpha = 255
                canvas.drawRect(
                    targetX * pixelSize,
                    targetY * pixelSize,
                    (targetX + 1) * pixelSize,
                    (targetY + 1) * pixelSize,
                    pixelPaint
                )
            }
        }

        // Draw selected pixels outline / overlay
        projectState.selectedPixels?.let { selected ->
            val dx = projectState.selectionMoveDx
            val dy = projectState.selectionMoveDy
            selected.forEach { (px, py) ->
                val targetX = px + dx
                val targetY = py + dy
                canvas.drawRect(
                    targetX * pixelSize,
                    targetY * pixelSize,
                    (targetX + 1) * pixelSize,
                    (targetY + 1) * pixelSize,
                    selectionPaint
                )
            }
        }

        // Draw active lasso path while drawing
        val lassoPath = projectState.lassoPathPoints
        if (lassoPath.size > 1) {
            val path = Path()
            path.moveTo(lassoPath[0].first * pixelSize + pixelSize / 2f, lassoPath[0].second * pixelSize + pixelSize / 2f)
            for (i in 1 until lassoPath.size) {
                path.lineTo(lassoPath[i].first * pixelSize + pixelSize / 2f, lassoPath[i].second * pixelSize + pixelSize / 2f)
            }
            canvas.drawPath(path, selectionPaint)
        }

        // Draw grid lines
        if (pixelSize > 10f) {
            for (x in 0..canvasWidth) {
                canvas.drawLine(x * pixelSize, 0f, x * pixelSize, canvasHeight * pixelSize, gridPaint)
            }
            for (y in 0..canvasHeight) {
                canvas.drawLine(0f, y * pixelSize, canvasWidth * pixelSize, y * pixelSize, gridPaint)
            }
        }

        canvas.restore()
    }

    private fun drawFrame(canvas: AndroidCanvas, frame: IntArray, width: Int, height: Int, pixelSize: Float, alpha: Float) {
        val alphaInt = (alpha * 255).toInt()
        for (y in 0 until height) {
            for (x in 0 until width) {
                val colorInt = frame[y * width + x]
                if (colorInt != 0) {
                    pixelPaint.color = colorInt
                    pixelPaint.alpha = alphaInt
                    canvas.drawRect(
                        x * pixelSize,
                        y * pixelSize,
                        (x + 1) * pixelSize,
                        (y + 1) * pixelSize,
                        pixelPaint
                    )
                }
            }
        }
    }
}
