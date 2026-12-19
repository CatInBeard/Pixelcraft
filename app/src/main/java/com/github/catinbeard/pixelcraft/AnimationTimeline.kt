package com.github.catinbeard.pixelcraft

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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

@Composable
fun AnimationTimeline(
    state: PixelProjectState,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }

    // Animation playback loop
    LaunchedEffect(isPlaying) {
        if (isPlaying && state.frames.size > 1) {
            while (isPlaying) {
                delay(200L) // 5 fps playback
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
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Timeline frames scrollable row
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

            Spacer(modifier = Modifier.width(8.dp))

            // Action buttons: Add, Duplicate, Delete, Play/Pause
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { state.addFrame() }) {
                    Text("+")
                }
                Button(onClick = { state.duplicateFrame(state.currentFrameIndex) }) {
                    Text("Copy")
                }
                Button(
                    onClick = { state.deleteFrame(state.currentFrameIndex) },
                    enabled = state.frames.size > 1
                ) {
                    Text("Del")
                }
                Button(onClick = { isPlaying = !isPlaying }) {
                    Text(if (isPlaying) "Pause" else "Play")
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
            .size(56.dp)
            .border(2.dp, borderColor, MaterialTheme.shapes.small)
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
            text = String.format("%03d", index + 1),
            color = Color.Black,
            fontSize = 10.sp,
            modifier = Modifier
                .background(Color.White.copy(alpha = 0.7f), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 2.dp)
        )
    }
}
