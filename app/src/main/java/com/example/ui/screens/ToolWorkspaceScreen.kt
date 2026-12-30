package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.engine.FileIoHelper
import com.example.domain.model.CompressionLevel
import com.example.domain.model.DocTool
import com.example.domain.model.ImageToPdfOptions
import com.example.domain.model.OutputDocumentResult
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ProcessingState
import com.example.domain.model.ScanFilterMode
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.SplitMode
import com.example.ui.components.OutputResultCard
import com.example.ui.components.ToolBadgePill
import com.example.ui.components.rememberToolStyle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolWorkspaceScreen(
    tool: DocTool,
    selectedFiles: List<SelectedFileItem>,
    processingState: ProcessingState,
    onBack: () -> Unit,
    onAddUris: (List<android.net.Uri>, replace: Boolean) -> Unit,
    onRemoveFile: (Int) -> Unit,
    onMoveFile: (Int, Int) -> Unit,
    onRunImageToPdf: (ImageToPdfOptions, String, DocTool) -> Unit,
    onRunConversion: (DocTool, String?) -> Unit,
    onRunMerge: (String) -> Unit,
    onRunSplit: (SplitMode, String, Int) -> Unit,
    onRunCompress: (CompressionLevel) -> Unit,
    onPreviewPdf: (File, String) -> Unit,
    onShareOutput: (OutputDocumentResult) -> Unit,
    onExportOutput: (OutputDocumentResult) -> Unit,
) {
    val context = LocalContext.current
    val style = rememberToolStyle(tool)
    val isImageBasedTool = tool == DocTool.IMAGE_TO_PDF || tool == DocTool.SCAN_TO_PDF

    // Tool-specific option states
    var outputName by remember(tool) { mutableStateOf("") }
    var imageOptions by remember(tool) {
        mutableStateOf(
            ImageToPdfOptions(
                scanFilter = if (tool == DocTool.SCAN_TO_PDF) ScanFilterMode.DOCUMENT_ENHANCE else ScanFilterMode.ORIGINAL,
            )
        )
    }
    var compressionLevel by remember(tool) { mutableStateOf(CompressionLevel.MEDIUM) }
    var splitMode by remember(tool) { mutableStateOf(SplitMode.RANGE) }
    var splitRangeText by remember(tool) { mutableStateOf("1") }
    var splitChunkSize by remember(tool) { mutableIntStateOf(2) }
    var pendingScanUri by remember { mutableStateOf<android.net.Uri?>(null) }

    LaunchedEffect(selectedFiles.firstOrNull()?.pageCount) {
        val total = selectedFiles.firstOrNull()?.pageCount
        if (tool == DocTool.SPLIT_PDF && total != null && total > 1 && splitRangeText == "1") {
            splitRangeText = "1-${minOf(2, total)}"
        }
    }

    // Zero-permission camera capture via system camera app for Scan to PDF
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val capturedUri = pendingScanUri
        pendingScanUri = null
        if (success && capturedUri != null) {
            onAddUris(listOf(capturedUri), false)
        }
    }

    // Zero-permission Android Photo Picker for Image to PDF & optional scan gallery import
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30),
    ) { uris ->
        if (uris.isNotEmpty()) onAddUris(uris, false)
    }

    // Zero-permission SAF OpenDocument / OpenMultipleDocuments for PDFs & Office files
    val singleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onAddUris(listOf(uri), true)
    }

    val multiDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onAddUris(uris, false)
    }

    fun launchCameraScan() {
        val (_, uri) = FileIoHelper.createScanPhotoTarget(context)
        pendingScanUri = uri
        cameraCaptureLauncher.launch(uri)
    }

    fun launchPicker() {
        when {
            tool == DocTool.SCAN_TO_PDF -> launchCameraScan()
            tool == DocTool.IMAGE_TO_PDF -> {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            tool.allowMultipleInputs -> {
                multiDocLauncher.launch(tool.inputMimeTypes.toTypedArray())
            }
            else -> {
                singleDocLauncher.launch(tool.inputMimeTypes.toTypedArray())
            }
        }
    }

    val isWorking = processingState is ProcessingState.Working
    val canRun = when {
        isWorking -> false
        tool == DocTool.MERGE_PDF -> selectedFiles.size >= 2
        else -> selectedFiles.isNotEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(tool.titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("workspace_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Tool Banner Card
                item(key = "banner") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = style.container),
                        border = BorderStroke(1.dp, style.accent.copy(alpha = 0.25f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(style.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = style.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ToolBadgePill(
                                    text = tool.badgeText,
                                    accent = style.accent,
                                    container = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                )
                                Text(
                                    text = stringResource(tool.descRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // File Picker Drop Zone
                item(key = "picker") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.5.dp, style.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = !isWorking) { launchPicker() }
                            .testTag("workspace_pick_files_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(style.container),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (tool) {
                                        DocTool.SCAN_TO_PDF -> Icons.Filled.CameraAlt
                                        DocTool.IMAGE_TO_PDF -> Icons.Filled.PhotoLibrary
                                        else -> Icons.Filled.FolderOpen
                                    },
                                    contentDescription = if (tool == DocTool.SCAN_TO_PDF) "Snap document" else "Choose files",
                                    tint = style.accent,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = when {
                                    tool == DocTool.SCAN_TO_PDF && selectedFiles.isNotEmpty() -> "Snap another page"
                                    tool == DocTool.SCAN_TO_PDF -> "Open camera to snap document"
                                    tool == DocTool.IMAGE_TO_PDF && selectedFiles.isNotEmpty() -> "Add more photos"
                                    tool == DocTool.IMAGE_TO_PDF -> "Choose photos from gallery"
                                    tool == DocTool.MERGE_PDF && selectedFiles.isNotEmpty() -> "Add more PDFs to merge"
                                    tool == DocTool.MERGE_PDF -> "Select 2 or more PDF files"
                                    selectedFiles.isNotEmpty() -> "Choose a different file"
                                    else -> "Choose ${tool.badgeText.substringBefore(' ')} file from device"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (tool == DocTool.SCAN_TO_PDF) {
                                    "Snap one or multiple pages, enhance clarity, and export as PDF"
                                } else {
                                    "Processed privately on your device — no internet required"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (tool == DocTool.SCAN_TO_PDF) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isWorking,
                                    modifier = Modifier.testTag("scan_add_from_gallery_button"),
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Or import photo")
                                }
                            }
                        }
                    }
                }

                // Selected Files Queue
                if (selectedFiles.isNotEmpty()) {
                    item(key = "queue_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Selected (${selectedFiles.size})",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (tool.allowMultipleInputs) {
                                Text(
                                    text = "Use arrows to reorder",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    itemsIndexed(selectedFiles, key = { idx, item -> "${item.uri}_$idx" }) { idx, item ->
                        SelectedFileRow(
                            item = item,
                            index = idx,
                            total = selectedFiles.size,
                            isImage = isImageBasedTool,
                            allowReorder = tool.allowMultipleInputs,
                            onMoveUp = { onMoveFile(idx, idx - 1) },
                            onMoveDown = { onMoveFile(idx, idx + 1) },
                            onRemove = { onRemoveFile(idx) },
                        )
                    }
                }

                // Tool-Specific Configuration Controls
                if (selectedFiles.isNotEmpty()) {
                    item(key = "options") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text("Options", style = MaterialTheme.typography.titleMedium)

                                when (tool) {
                                    DocTool.IMAGE_TO_PDF, DocTool.SCAN_TO_PDF -> {
                                        Text("Scan Filter", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ScanFilterMode.entries.forEach { mode ->
                                                FilterChip(
                                                    selected = imageOptions.scanFilter == mode,
                                                    onClick = { imageOptions = imageOptions.copy(scanFilter = mode) },
                                                    label = { Text(mode.label) },
                                                    modifier = Modifier.testTag("scan_filter_${mode.name}"),
                                                )
                                            }
                                        }
                                        Text("Page Size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            PageSizePreset.entries.forEach { preset ->
                                                FilterChip(
                                                    selected = imageOptions.pageSize == preset,
                                                    onClick = { imageOptions = imageOptions.copy(pageSize = preset) },
                                                    label = { Text(preset.label) },
                                                )
                                            }
                                        }
                                        if (imageOptions.pageSize != PageSizePreset.FIT_IMAGE) {
                                            Text("Orientation", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                PageOrientation.entries.forEach { orient ->
                                                    FilterChip(
                                                        selected = imageOptions.orientation == orient,
                                                        onClick = { imageOptions = imageOptions.copy(orientation = orient) },
                                                        label = { Text(orient.label) },
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = outputName,
                                            onValueChange = { outputName = it },
                                            label = { Text("Output PDF name (optional)") },
                                            placeholder = {
                                                Text(if (tool == DocTool.SCAN_TO_PDF) "Scanned_Document" else "Images_Bundle")
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    DocTool.MERGE_PDF -> {
                                        val totalPages = selectedFiles.sumOf { it.pageCount ?: 0 }
                                        if (totalPages > 0) {
                                            Text(
                                                text = "Combined document will contain $totalPages total pages.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        OutlinedTextField(
                                            value = outputName,
                                            onValueChange = { outputName = it },
                                            label = { Text("Merged PDF name (optional)") },
                                            placeholder = { Text("Merged_Document") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    DocTool.SPLIT_PDF -> {
                                        val totalPages = selectedFiles.firstOrNull()?.pageCount ?: 1
                                        Text(
                                            text = "Source PDF has $totalPages page${if (totalPages == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = style.accent,
                                        )
                                        SplitMode.entries.forEach { mode ->
                                            val selected = splitMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (selected) style.container else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) style.accent else MaterialTheme.colorScheme.outlineVariant,
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { splitMode = mode },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (selected) style.accent else MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Column {
                                                        Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }

                                        if (splitMode == SplitMode.RANGE) {
                                            OutlinedTextField(
                                                value = splitRangeText,
                                                onValueChange = { splitRangeText = it },
                                                label = { Text("Pages to extract (1–$totalPages)") },
                                                placeholder = { Text("e.g. 1-3, 5") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("split_range_input"),
                                            )
                                        } else if (splitMode == SplitMode.FIXED_CHUNK) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text("Pages per split file", style = MaterialTheme.typography.bodyMedium)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = { if (splitChunkSize > 1) splitChunkSize-- },
                                                        enabled = splitChunkSize > 1,
                                                    ) {
                                                        Icon(Icons.Filled.Remove, contentDescription = "Decrease chunk size")
                                                    }
                                                    Text(
                                                        text = "$splitChunkSize",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        modifier = Modifier.padding(horizontal = 8.dp),
                                                    )
                                                    IconButton(
                                                        onClick = { if (splitChunkSize < totalPages) splitChunkSize++ },
                                                        enabled = splitChunkSize < totalPages,
                                                    ) {
                                                        Icon(Icons.Filled.Add, contentDescription = "Increase chunk size")
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    DocTool.COMPRESS_PDF -> {
                                        CompressionLevel.entries.forEach { level ->
                                            val selected = compressionLevel == level
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (selected) style.container else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) style.accent else MaterialTheme.colorScheme.outlineVariant,
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { compressionLevel = level }
                                                    .testTag("compress_level_${level.name}"),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (selected) style.accent else MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Column {
                                                        Text(level.label, style = MaterialTheme.typography.titleSmall)
                                                        Text(level.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        OutlinedTextField(
                                            value = outputName,
                                            onValueChange = { outputName = it },
                                            label = { Text("Custom output filename (optional)") },
                                            placeholder = {
                                                Text(selectedFiles.first().displayName.substringBeforeLast('.'))
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Primary Action Button
                item(key = "run_cta") {
                    Button(
                        onClick = {
                            when (tool) {
                                DocTool.IMAGE_TO_PDF, DocTool.SCAN_TO_PDF -> onRunImageToPdf(imageOptions, outputName, tool)
                                DocTool.MERGE_PDF -> onRunMerge(outputName)
                                DocTool.SPLIT_PDF -> onRunSplit(splitMode, splitRangeText, splitChunkSize)
                                DocTool.COMPRESS_PDF -> onRunCompress(compressionLevel)
                                else -> onRunConversion(tool, outputName)
                            }
                        },
                        enabled = canRun,
                        colors = ButtonDefaults.buttonColors(containerColor = style.accent),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("workspace_run_button"),
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.surface,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text((processingState as ProcessingState.Working).message)
                        } else {
                            Text(
                                text = when (tool) {
                                    DocTool.SCAN_TO_PDF -> "Save ${selectedFiles.size} Scanned Page${if (selectedFiles.size == 1) "" else "s"} to PDF"
                                    DocTool.MERGE_PDF -> "Merge ${selectedFiles.size} PDFs"
                                    DocTool.SPLIT_PDF -> "Split PDF"
                                    DocTool.COMPRESS_PDF -> "Compress PDF"
                                    else -> "Convert to ${tool.outputExtension.uppercase()}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Error Banner
                item(key = "error") {
                    AnimatedVisibility(visible = processingState is ProcessingState.Error) {
                        val err = processingState as? ProcessingState.Error
                        if (err != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(err.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                    }
                }

                // Success Outputs
                if (processingState is ProcessingState.Success) {
                    item(key = "success_summary") {
                        Text(
                            text = processingState.summary,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    itemsIndexed(processingState.outputs, key = { _, o -> o.recordId }) { _, out ->
                        OutputResultCard(
                            output = out,
                            onPreviewPdf = if (out.mimeType == "application/pdf") {
                                { onPreviewPdf(File(out.filePath), out.displayName) }
                            } else null,
                            onShare = { onShareOutput(out) },
                            onExport = { onExportOutput(out) },
                        )
                    }
                }

                item(key = "bottom_pad") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SelectedFileRow(
    item: SelectedFileItem,
    index: Int,
    total: Int,
    isImage: Boolean,
    allowReorder: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isImage) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        if (item.sizeBytes > 0) append(FileIoHelper.formatFileSize(item.sizeBytes))
                        if (item.pageCount != null) {
                            if (isNotEmpty()) append("  •  ")
                            append("${item.pageCount} pg")
                        }
                    }.ifBlank { item.mimeType },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (allowReorder && total > 1) {
                IconButton(onClick = onMoveUp, enabled = index > 0) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onMoveDown, enabled = index < total - 1) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(20.dp))
                }
            }

            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = "Remove file", modifier = Modifier.size(20.dp))
            }
        }
    }
}
