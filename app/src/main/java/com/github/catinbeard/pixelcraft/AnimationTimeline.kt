package com.github.catinbeard.pixelcraft

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun AnimationTimeline(
    state: PixelProjectState,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }

    // Animation playback loop
    LaunchedEffect(isPlaying, state.animationFps) {
        if (isPlaying && state.frames.size > 1) {
            while (isPlaying) {
                val delayMs = (1000L / state.animationFps).coerceAtLeast(10L)
                delay(delayMs)
                val nextIndex = (state.currentFrameIndex + 1) % state.frames.size
                state.selectFrame(nextIndex)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Frame management functions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { state.addFrame() }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Frame")
                }
                IconButton(onClick = { state.duplicateFrame(state.currentFrameIndex) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Frame")
                }
                IconButton(
                    onClick = { state.deleteFrame(state.currentFrameIndex) },
                    enabled = state.frames.size > 1
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete Frame",
                        tint = if (state.frames.size > 1) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
                    )
                }
                IconButton(onClick = { isPlaying = !isPlaying }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
            }

            // Row 2: Frames thumbnails scrollable row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.frames.forEachIndexed { index, frame ->
                    val isSelected = index == state.currentFrameIndex
                    FrameThumbnail(
                        frame = frame,
                        width = state.width,
                        height = state.height,
                        index = index,
                        isSelected = isSelected,
                        onClick = { state.selectFrame(index) }
                    )
                }
            }
        }
    }
}

@Composable
fun FrameThumbnail(
    frame: IntArray,
    width: Int,
    height: Int,
    index: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bitmap = remember(frame, width, height) {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(frame, 0, width, 0, 0, width, height)
        bmp
    }

    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent

    Box(
        modifier = Modifier
            .size(72.dp)
            .border(3.dp, borderColor, MaterialTheme.shapes.small)
            .background(Color.White, MaterialTheme.shapes.small)
            .clickable { onClick() }
            .padding(2.dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(
                image = bitmap.asImageBitmap(),
                dstSize = IntSize(size.width.toInt(), size.height.toInt())
            )
        }
        Text(
            text = String.format(Locale.US, "%03d", index + 1),
            color = Color.Black,
            fontSize = 12.sp,
            modifier = Modifier
                .background(Color.White.copy(alpha = 0.8f), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 3.dp, vertical = 1.dp)
        )
    }
}
