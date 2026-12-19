package com.github.catinbeard.pixelcraft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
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
    // Read state properties so Compose triggers recomposition and AndroidView update when frames or frame index change
    val currentFrameIndex = state.currentFrameIndex
    val frames = state.frames
    val currentTool = state.currentTool

    remember(currentFrameIndex, frames, currentTool) {
        // Track state changes to trigger recomposition
        true
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            PixelCanvasView(context, state)
        },
        update = { view ->
            view.projectState = state
            view.invalidate()
        }
    )
}

class PixelCanvasView(context: Context, var projectState: PixelProjectState) : View(context) {

    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private var lastTouchX = 0f
    private var lastTouchY = 0f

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

    private val lightCheckPaint = Paint().apply { color = 0xFFE0E0E0.toInt() }
    private val darkCheckPaint = Paint().apply { color = 0xFFC0C0C0.toInt() }
    private val pixelPaint = Paint()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        val pointerIndex = event.actionIndex
        val toolType = event.getToolType(pointerIndex)
        val isStylus = (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER)
        val isFinger = (toolType == MotionEvent.TOOL_TYPE_FINGER)

        // Determine if this action should draw or pan
        val shouldDraw = if (isStylus) {
            true // Stylus always draws when touching
        } else if (isFinger) {
            !projectState.fingerDrawingLock // Touch draws only if finger drawing lock is false
        } else {
            true // Default fallback
        }

        val action = event.actionMasked

        if (!shouldDraw || scaleDetector.isInProgress) {
            // Handle panning with finger when locked or during multi-touch pinch zoom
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

        // Drawing handling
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
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val coords = getPixelCoords(event.x, event.y)
                if (coords != null) {
                    val (x, y) = coords
                    when (projectState.currentTool) {
                        PixelTool.BRUSH -> {
                            val colorToDraw = if (projectState.currentColor == Color.Transparent || projectState.currentColor.alpha == 0f) {
                                0
                            } else {
                                projectState.currentColor.toArgb()
                            }
                            projectState.modifyCurrentFrame { frame ->
                                frame[y * canvasWidth + x] = colorToDraw
                            }
                            invalidate()
                        }
                        PixelTool.ERASER -> {
                            projectState.modifyCurrentFrame { frame ->
                                frame[y * canvasWidth + x] = 0
                            }
                            invalidate()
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
            MotionEvent.ACTION_UP -> {
                if (projectState.currentTool == PixelTool.FILL) {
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
                                projectState.modifyCurrentFrame { frame ->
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
                                }
                                invalidate()
                            }
                        }
                    }
                }
            }
        }
        return true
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
                drawFrame(canvas, prevFrame, canvasWidth, canvasHeight, pixelSize, alpha = (projectState.onionSkinOpacity * 255).toInt())
            }
        }

        // Draw current frame
        val currentFrame = projectState.frames.getOrNull(projectState.currentFrameIndex)
        if (currentFrame != null) {
            drawFrame(canvas, currentFrame, canvasWidth, canvasHeight, pixelSize, alpha = 255)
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

    private fun drawFrame(canvas: AndroidCanvas, frame: IntArray, width: Int, height: Int, pixelSize: Float, alpha: Int) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                val colorInt = frame[y * width + x]
                if (colorInt != 0) {
                    pixelPaint.color = colorInt
                    pixelPaint.alpha = alpha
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
