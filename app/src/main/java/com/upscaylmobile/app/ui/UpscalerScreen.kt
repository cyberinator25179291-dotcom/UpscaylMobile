package com.upscaylmobile.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.upscaylmobile.app.ui.components.BeforeAfterSlider
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpscalerScreen(viewModel: UpscalerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showImportDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadImageFromUri(uri)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = "Upscayl Mobile",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = state.backendInfo,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { viewModel.runSelfTest() },
                        enabled = !state.isProcessing && !state.isRunningSelfTest,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        if (state.isRunningSelfTest) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Science,
                                contentDescription = "Self-Test",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Self-Test")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Image Preview / Interactive Before-After Slider
            PreviewSection(
                state = state,
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )

            // Live Inference Progress Card
            if (state.isProcessing) {
                ProgressCard(
                    completedTiles = state.completedTiles,
                    totalTiles = state.totalTiles,
                    elapsedMs = state.elapsedMs,
                    onCancel = { viewModel.cancelUpscale() }
                )
            }

            // Primary Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !state.isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Photo")
                }

                Button(
                    onClick = { viewModel.startUpscale() },
                    enabled = state.inputBitmap != null && state.selectedModel != null && !state.isProcessing,
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upscale ${state.scale}x")
                }
            }

            if (state.outputBitmap != null) {
                FilledTonalButton(
                    onClick = { viewModel.saveUpscaledToGallery() },
                    enabled = !state.isSaving && !state.isProcessing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.isSaving) "Saving PNG..." else "Save to Gallery (Pictures/UpscaylMobile)")
                }
            }

            // Controls Card (Model, Scale, Tile Size, Vulkan GPU toggle)
            ControlsCard(
                state = state,
                onSelectModel = { viewModel.selectModel(it) },
                onDeleteCustomModel = { viewModel.deleteCustomModel(it) },
                onOpenImportDialog = { showImportDialog = true },
                onSelectScale = { viewModel.setScale(it) },
                onSelectTileSize = { viewModel.setTileSize(it) },
                onToggleGpu = { viewModel.setUseGpu(it) }
            )

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showImportDialog) {
        ImportCustomModelDialog(
            onDismiss = { showImportDialog = false },
            onImport = { name, paramUri, binUri ->
                showImportDialog = false
                viewModel.importCustomModel(name, paramUri, binUri)
            }
        )
    }

    state.selfTestReport?.let { report ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissSelfTestReport() },
            icon = {
                Icon(
                    imageVector = if (report.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (report.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(if (report.passed) "Self-Test Passed" else "Self-Test Failed")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Backend: ${report.backendInfo}", fontWeight = FontWeight.SemiBold)
                    Text("Model: ${report.modelName}")
                    Text("Output: ${report.outputResolution}")
                    Text("Time: ${report.elapsedMs} ms")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(report.details, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissSelfTestReport() }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun PreviewSection(
    state: UpscalerUiState,
    onPickPhoto: () -> Unit
) {
    val input = state.inputBitmap
    val output = state.outputBitmap

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        when {
            input != null && output != null -> {
                BeforeAfterSlider(
                    beforeBitmap = input,
                    afterBitmap = output,
                    modifier = Modifier.fillMaxSize()
                )
            }
            input != null -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = input.asImageBitmap(),
                        contentDescription = "Selected photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = "Input: ${input.width}×${input.height}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Offline AI Image Upscaler",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Select an image from your gallery to run local Real-ESRGAN super-resolution with NCNN + Vulkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onPickPhoto) {
                            Text("Select Photo")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(
    completedTiles: Int,
    totalTiles: Int,
    elapsedMs: Long,
    onCancel: () -> Unit
) {
    val progress = if (totalTiles > 0) completedTiles.toFloat() / totalTiles.toFloat() else 0f
    val elapsedSec = elapsedMs / 1000.0
    val formattedTime = String.format(Locale.US, "%.1fs", elapsedSec)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (totalTiles > 0) {
                        "Tile $completedTiles / $totalTiles (${(progress * 100).toInt()}%)"
                    } else {
                        "Initializing NCNN model..."
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onCancel, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (totalTiles > 0) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlsCard(
    state: UpscalerUiState,
    onSelectModel: (com.upscaylmobile.app.model.UpscaleModel) -> Unit,
    onDeleteCustomModel: (com.upscaylmobile.app.model.UpscaleModel) -> Unit,
    onOpenImportDialog: () -> Unit,
    onSelectScale: (Int) -> Unit,
    onSelectTileSize: (Int) -> Unit,
    onToggleGpu: (Boolean) -> Unit
) {
    var modelMenuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Model Selector Dropdown + Import Custom Model
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Model",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onOpenImportDialog,
                    enabled = !state.isProcessing
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import .param/.bin")
                }
            }

            ExposedDropdownMenuBox(
                expanded = modelMenuExpanded,
                onExpandedChange = { if (!state.isProcessing) modelMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = state.selectedModel?.displayName ?: "No model available",
                    onValueChange = {},
                    readOnly = true,
                    enabled = !state.isProcessing,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded) },
                    supportingText = state.selectedModel?.let { { Text(it.description) } },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false }
                ) {
                    state.availableModels.forEach { model ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(model.displayName, fontWeight = FontWeight.Medium)
                                    Text(
                                        model.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            trailingIcon = if (!model.isBundledAsset) {
                                {
                                    IconButton(onClick = {
                                        modelMenuExpanded = false
                                        onDeleteCustomModel(model)
                                    }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete custom model",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            onClick = {
                                modelMenuExpanded = false
                                onSelectModel(model)
                            }
                        )
                    }
                }
            }

            // Scale Selector
            val scales = listOf(2, 3, 4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Scale Factor",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    scales.forEachIndexed { idx, value ->
                        SegmentedButton(
                            selected = state.scale == value,
                            onClick = { onSelectScale(value) },
                            enabled = !state.isProcessing,
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = scales.size)
                        ) {
                            Text("${value}x")
                        }
                    }
                }
            }

            // Tile Size Selector
            val tileSizes = listOf(128, 256, 512)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tile Size (16px overlap pad)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tileSizes.forEachIndexed { idx, size ->
                        SegmentedButton(
                            selected = state.tileSize == size,
                            onClick = { onSelectTileSize(size) },
                            enabled = !state.isProcessing,
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tileSizes.size)
                        ) {
                            Text("${size}px")
                        }
                    }
                }
            }

            HorizontalDivider()

            // Vulkan GPU / CPU Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Vulkan GPU Acceleration",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "FP16 compute with automatic CPU fallback",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = state.useGpu,
                    onCheckedChange = onToggleGpu,
                    enabled = !state.isProcessing
                )
            }
        }
    }
}

@Composable
private fun ImportCustomModelDialog(
    onDismiss: () -> Unit,
    onImport: (name: String, paramUri: Uri, binUri: Uri) -> Unit
) {
    var modelName by remember { mutableStateOf("") }
    var paramUri by remember { mutableStateOf<Uri?>(null) }
    var binUri by remember { mutableStateOf<Uri?>(null) }

    val paramPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) paramUri = uri
    }
    val binPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) binUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Custom NCNN Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Select a matching Real-ESRGAN / OpenModelDB .param and .bin pair (input blob 'data', output blob 'output').",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model Name (e.g. realesrgan-x4plus)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { paramPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (paramUri != null) ".param selected ✓" else "Choose .param file")
                }
                OutlinedButton(
                    onClick = { binPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (binUri != null) ".bin selected ✓" else "Choose .bin file")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = paramUri
                    val b = binUri
                    if (p != null && b != null) {
                        onImport(modelName, p, b)
                    }
                },
                enabled = paramUri != null && binUri != null
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
