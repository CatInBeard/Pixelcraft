package com.github.catinbeard.pixelcraft

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import java.io.OutputStream
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val projectState = PixelProjectState()

    private val folderPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            projectState.exportDirectoryUri = uri.toString()
            exportFramesToFolder(uri)
        }
    }

    private val imageImportLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            importImages(uris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme()
            ) {
                PixelArtApp(
                    state = projectState,
                    onExportClicked = {
                        folderPickerLauncher.launch(null)
                    },
                    onImportClicked = {
                        imageImportLauncher.launch(arrayOf("image/*"))
                    }
                )
            }
        }
    }

    private fun importImages(uris: List<Uri>) {
        try {
            val bitmaps = mutableListOf<Bitmap>()
            for (uri in uris) {
                contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        bitmaps.add(bmp)
                    }
                }
            }

            if (bitmaps.isEmpty()) return

            val firstWidth = bitmaps[0].width
            val firstHeight = bitmaps[0].height
            val allSameSize = bitmaps.all { it.width == firstWidth && it.height == firstHeight }

            if (!allSameSize && bitmaps.size > 1) {
                Toast.makeText(this, "Images differ in size! Loaded only the first image.", Toast.LENGTH_LONG).show()
                val bmp = bitmaps[0]
                val scaledBmp = if (bmp.width != projectState.width || bmp.height != projectState.height) {
                    Bitmap.createScaledBitmap(bmp, projectState.width, projectState.height, false)
                } else {
                    bmp
                }
                val frameData = IntArray(projectState.width * projectState.height)
                scaledBmp.getPixels(frameData, 0, projectState.width, 0, 0, projectState.width, projectState.height)
                projectState.addFrameWithData(frameData)
            } else {
                val bmp = bitmaps[0]
                if (bmp.width != projectState.width || bmp.height != projectState.height) {
                    projectState.setCanvasSize(bmp.width, bmp.height)
                }

                bitmaps.forEachIndexed { idx, b ->
                    val scaledBmp = if (b.width != projectState.width || b.height != projectState.height) {
                        Bitmap.createScaledBitmap(b, projectState.width, projectState.height, false)
                    } else {
                        b
                    }
                    val frameData = IntArray(projectState.width * projectState.height)
                    scaledBmp.getPixels(frameData, 0, projectState.width, 0, 0, projectState.width, projectState.height)

                    if (idx == 0 && projectState.frames.size == 1 && projectState.frames[0].all { it == 0 }) {
                        projectState.setFrameData(0, frameData)
                    } else {
                        projectState.addFrameWithData(frameData)
                    }
                }
                Toast.makeText(this, "Successfully imported ${bitmaps.size} frames!", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportFramesToFolder(treeUri: Uri) {
        try {
            val docDir = DocumentFile.fromTreeUri(this, treeUri) ?: return
            val projectName = projectState.projectName.ifBlank { "animation" }

            projectState.frames.forEachIndexed { index, frameData ->
                val frameNumberString = String.format(Locale.US, "%03d", index + 1)
                val fileName = "${projectName}_frame_$frameNumberString.png"
                
                // Delete existing if any
                docDir.findFile(fileName)?.delete()

                val newFile = docDir.createFile("image/png", fileName) ?: return@forEachIndexed
                val outputStream: OutputStream? = contentResolver.openOutputStream(newFile.uri)

                if (outputStream != null) {
                    val bitmap = Bitmap.createBitmap(projectState.width, projectState.height, Bitmap.Config.ARGB_8888)
                    bitmap.setPixels(frameData, 0, projectState.width, 0, 0, projectState.width, projectState.height)
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                    outputStream.close()
                }
            }
            Toast.makeText(this, "Successfully exported ${projectState.frames.size} frames as PNG!", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelArtApp(
    state: PixelProjectState,
    onExportClicked: () -> Unit,
    onImportClicked: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.projectName) },
                actions = {
                    IconButton(onClick = onImportClicked) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Import Images")
                    }
                    IconButton(onClick = { state.undo() }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { state.redo() }) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                    IconButton(onClick = onExportClicked) {
                        Icon(Icons.Default.Save, contentDescription = "Export PNGs")
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.navigationBarsPadding()) {
                PaletteBar(state = state)
                AnimationTimeline(state = state)
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Toolbar(state = state)
                Box(modifier = Modifier.weight(1f)) {
                    PixelCanvas(state = state)
                }
            }

            if (showSettings) {
                SettingsDialog(
                    state = state,
                    onDismiss = { showSettings = false }
                )
            }
        }
    }
}

@Composable
fun Toolbar(state: PixelProjectState, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PixelTool.entries.forEach { tool ->
                val isSelected = state.currentTool == tool
                val icon = when (tool) {
                    PixelTool.BRUSH -> Icons.Default.Create
                    PixelTool.ERASER -> Icons.Default.Delete
                    PixelTool.FILL -> Icons.Default.FormatColorFill
                    PixelTool.EYEDROPPER -> Icons.Default.ColorLens
                    PixelTool.SELECT_MOVE -> Icons.Default.OpenWith
                }
                val label = when (tool) {
                    PixelTool.BRUSH -> "Brush"
                    PixelTool.ERASER -> "Eraser"
                    PixelTool.FILL -> "Fill"
                    PixelTool.EYEDROPPER -> "Eyedropper"
                    PixelTool.SELECT_MOVE -> "Select & Move"
                }

                FilledIconButton(
                    onClick = { state.currentTool = tool },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PaletteBar(state: PixelProjectState, modifier: Modifier = Modifier) {
    var showColorPicker by remember { mutableStateOf(false) }
    var editingColor by remember { mutableStateOf<Color?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Preset palette colors
            state.activePaletteColors.value.forEach { color ->
                val isTransparent = color == Color.Transparent || color.alpha == 0f
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isTransparent) Color.LightGray else color)
                        .border(
                            width = if (state.currentColor == color) 3.dp else 1.dp,
                            color = if (state.currentColor == color) Color.White else Color.Gray,
                            shape = CircleShape
                        )
                        .clickable {
                            if (state.currentColor == color && !isTransparent) {
                                editingColor = color
                                showColorPicker = true
                            } else {
                                state.currentColor = color
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isTransparent) {
                        Text("Ø", color = Color.Red, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.height(24.dp).width(1.dp))

            // Custom palette colors
            state.customPaletteColors.value.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (state.currentColor == color) 3.dp else 1.dp,
                            color = if (state.currentColor == color) Color.White else Color.Gray,
                            shape = CircleShape
                        )
                        .clickable {
                            if (state.currentColor == color) {
                                editingColor = color
                                showColorPicker = true
                            } else {
                                state.currentColor = color
                            }
                        }
                )
            }

            Button(onClick = { state.addCustomColor(state.currentColor) }) {
                Text("Save Color")
            }
        }
    }

    if (showColorPicker && editingColor != null) {
        ColorPickerDialog(
            initialColor = editingColor!!,
            onDismiss = { showColorPicker = false },
            onColorSelected = { newColor ->
                val activeList = state.activePaletteColors.value.toMutableList()
                val activeIndex = activeList.indexOf(editingColor)
                if (activeIndex != -1) {
                    activeList[activeIndex] = newColor
                    state.activePaletteColors.value = activeList
                } else {
                    val customList = state.customPaletteColors.value.toMutableList()
                    val customIndex = customList.indexOf(editingColor)
                    if (customIndex != -1) {
                        customList[customIndex] = newColor
                        state.customPaletteColors.value = customList
                    } else {
                        if (!customList.contains(newColor)) {
                            customList.add(newColor)
                        }
                    }
                }
                state.currentColor = newColor
            }
        )
    }
}

@Composable
fun SettingsDialog(
    state: PixelProjectState,
    onDismiss: () -> Unit
) {
    var customWidthText by remember { mutableStateOf(state.width.toString()) }
    var customHeightText by remember { mutableStateOf(state.height.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Drawing Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Project Name setting
                OutlinedTextField(
                    value = state.projectName,
                    onValueChange = { state.projectName = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Finger drawing lock setting
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Lock Finger Drawing\n(Finger = Scroll only, Stylus = Draw)")
                    Switch(
                        checked = state.fingerDrawingLock,
                        onCheckedChange = { state.fingerDrawingLock = it }
                    )
                }

                // Onion skin toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Onion Skin (Previous Frame)")
                    Switch(
                        checked = state.onionSkinEnabled,
                        onCheckedChange = { state.onionSkinEnabled = it }
                    )
                }

                // Canvas Size presets
                Text("Canvas Size Presets")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { 
                        state.setCanvasSize(16, 16)
                        customWidthText = "16"
                        customHeightText = "16"
                    }) { Text("16x16") }
                    Button(onClick = { 
                        state.setCanvasSize(32, 32)
                        customWidthText = "32"
                        customHeightText = "32"
                    }) { Text("32x32") }
                    Button(onClick = { 
                        state.setCanvasSize(64, 64)
                        customWidthText = "64"
                        customHeightText = "64"
                    }) { Text("64x64") }
                }

                // Custom Canvas Size inputs
                Text("Custom Canvas Size")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customWidthText,
                        onValueChange = { customWidthText = it },
                        label = { Text("Width") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Text("x")
                    OutlinedTextField(
                        value = customHeightText,
                        onValueChange = { customHeightText = it },
                        label = { Text("Height") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val w = customWidthText.toIntOrNull() ?: state.width
                        val h = customHeightText.toIntOrNull() ?: state.height
                        if (w in 4..256 && h in 4..256) {
                            state.setCanvasSize(w, h)
                        }
                    }) {
                        Text("Apply")
                    }
                }

                // Palette selector
                Text("Palette Preset")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PalettePresets.presets.forEach { palette ->
                        Button(
                            onClick = { state.setActivePalette(palette) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.activePaletteColors.value == palette.colors)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text(palette.name.split(" ").first())
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
