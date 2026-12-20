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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
        projectState.initPaletteStorage(this)
        projectState.initSettings(this)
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
    val context = LocalContext.current
    var showColorPicker by remember { mutableStateOf(false) }
    var editingColor by remember { mutableStateOf<Color?>(null) }
    var showSavePaletteDialog by remember { mutableStateOf(false) }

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
            // Preset / Active palette colors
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

            IconButton(
                onClick = {
                    state.addColorToActivePalette(state.currentColor)
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Color to Palette"
                )
            }

            VerticalDivider(modifier = Modifier.height(24.dp).width(1.dp))

            Button(onClick = { showSavePaletteDialog = true }) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save Palette")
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
                }
                state.currentColor = newColor
            }
        )
    }

    if (showSavePaletteDialog) {
        SavePaletteDialog(
            onDismiss = { showSavePaletteDialog = false },
            onSave = { name ->
                state.saveCustomPalette(name)
                Toast.makeText(context, "Palette '$name' saved!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun SavePaletteDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var paletteName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Palette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter a name for the current palette:")
                OutlinedTextField(
                    value = paletteName,
                    onValueChange = { paletteName = it },
                    label = { Text("Palette Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (paletteName.isNotBlank()) {
                        onSave(paletteName.trim())
                        onDismiss()
                    }
                },
                enabled = paletteName.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

                // Animation speed slider
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Animation Speed")
                        Text("${state.animationFps} FPS", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = state.animationFps.toFloat(),
                        onValueChange = { state.animationFps = it.toInt() },
                        valueRange = 1f..30f,
                        steps = 29
                    )
                }

                HorizontalDivider()

                // Canvas Size presets
                Text("Canvas Size Presets", style = MaterialTheme.typography.titleMedium)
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
                Text("Custom Canvas Size", style = MaterialTheme.typography.titleMedium)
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

                HorizontalDivider()

                // Preset Palette selector
                Text("Preset Palettes", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PalettePresets.presets.forEach { palette ->
                        val isSelected = state.activePaletteId == palette.id
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { state.setActivePalette(palette) },
                                    label = { Text(palette.name) }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    palette.colors.take(6).forEach { color ->
                                        val isTransparent = color == Color.Transparent || color.alpha == 0f
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(if (isTransparent) Color.LightGray else color)
                                                .border(0.5.dp, Color.Gray, CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Custom Palettes section (added below preset palettes!)
                if (state.customPalettes.value.isNotEmpty()) {
                    Text("Custom Palettes", style = MaterialTheme.typography.titleMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.customPalettes.value.forEach { palette ->
                            val isSelected = state.activePaletteId == palette.id
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { state.setActivePalette(palette) },
                                        label = { Text(palette.name) }
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        palette.colors.take(6).forEach { color ->
                                            val isTransparent = color == Color.Transparent || color.alpha == 0f
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isTransparent) Color.LightGray else color)
                                                    .border(0.5.dp, Color.Gray, CircleShape)
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { state.deleteCustomPalette(palette) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Palette",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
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
