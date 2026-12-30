package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.engine.FileIoHelper
import com.example.domain.engine.StrokePoint
import com.example.domain.model.DocTool
import com.example.domain.model.OutputDocumentResult
import com.example.domain.model.SignatureVerificationResult
import com.example.domain.model.ToolAccentKey
import com.example.ui.theme.LocalFolioAccents
import java.io.File

data class ToolVisualStyle(
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
)

@Composable
fun rememberToolStyle(tool: DocTool): ToolVisualStyle {
    val accents = LocalFolioAccents.current
    val (accent, container) = when (tool.accentKey) {
        ToolAccentKey.IMAGE -> accents.imagePlum to accents.imagePlumContainer
        ToolAccentKey.WORD -> accents.wordBlue to accents.wordBlueContainer
        ToolAccentKey.EXCEL -> accents.excelGreen to accents.excelGreenContainer
        ToolAccentKey.POWERPOINT -> accents.pptCoral to accents.pptCoralContainer
        ToolAccentKey.PDF -> accents.pdfCrimson to accents.pdfCrimsonContainer
        ToolAccentKey.SIGN -> accents.signTeal to accents.signTealContainer
    }
    val icon = when (tool) {
        DocTool.SCAN_TO_PDF -> Icons.Filled.DocumentScanner
        DocTool.IMAGE_TO_PDF -> Icons.Filled.Image
        DocTool.WORD_TO_PDF, DocTool.PDF_TO_WORD -> Icons.Filled.Description
        DocTool.EXCEL_TO_PDF, DocTool.PDF_TO_EXCEL -> Icons.Filled.GridOn
        DocTool.PPT_TO_PDF, DocTool.PDF_TO_PPT -> Icons.Filled.Slideshow
        DocTool.MERGE_PDF -> Icons.AutoMirrored.Filled.MergeType
        DocTool.SPLIT_PDF -> Icons.Filled.CallSplit
        DocTool.COMPRESS_PDF -> Icons.Filled.Compress
        DocTool.SIGN_PDF -> Icons.Filled.Draw
    }
    return ToolVisualStyle(icon, accent, container)
}

@Composable
fun ToolBadgePill(
    text: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = container,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutputResultCard(
    output: OutputDocumentResult,
    onPreviewPdf: (() -> Unit)?,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onVerifySeal: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accents = LocalFolioAccents.current
    val isPdf = output.mimeType == "application/pdf"
    val savedPercent = if (output.toolId == DocTool.COMPRESS_PDF.id && output.originalSizeBytes > output.sizeBytes && output.originalSizeBytes > 0) {
        (((output.originalSizeBytes - output.sizeBytes).toDouble() / output.originalSizeBytes) * 100).toInt()
    } else null

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accents.verifiedGreen.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accents.verifiedGreenContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (output.signerName != null) Icons.Filled.VerifiedUser else Icons.Filled.CheckCircle,
                        contentDescription = "Output ready",
                        tint = accents.verifiedGreen,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = output.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(FileIoHelper.formatFileSize(output.sizeBytes))
                            append("  •  ")
                            append("${output.pageCount} page${if (output.pageCount == 1) "" else "s"}")
                            if (savedPercent != null && savedPercent > 0) {
                                append("  •  -$savedPercent%")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (output.sha256Hash.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "SHA-256",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = output.sha256Hash.take(24) + "…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isPdf && onPreviewPdf != null) {
                    FilledTonalButton(
                        onClick = onPreviewPdf,
                        modifier = Modifier.testTag("output_preview_button"),
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Preview")
                    }
                }
                Button(
                    onClick = onShare,
                    modifier = Modifier.testTag("output_share_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("output_export_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Copy")
                }
                if (onVerifySeal != null) {
                    OutlinedButton(
                        onClick = onVerifySeal,
                        modifier = Modifier.testTag("output_verify_button"),
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Verify Seal")
                    }
                }
            }
        }
    }
}

@Composable
fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onSaveDrawn: (label: String, strokes: List<List<StrokePoint>>, width: Float, height: Float, inkArgb: Int) -> Unit,
    onSaveTyped: (label: String, typedText: String, inkArgb: Int, styleIndex: Int) -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var label by remember { mutableStateOf("") }
    var typedName by remember { mutableStateOf("") }
    var typedStyle by remember { mutableIntStateOf(0) }

    val inkOptions = listOf(
        "Obsidian" to Color(0xFF16181D),
        "Navy" to Color(0xFF153D73),
        "Crimson" to Color(0xFFA82420),
    )
    var selectedInkIdx by remember { mutableIntStateOf(0) }
    val selectedInk = inkOptions[selectedInkIdx].second

    val completedStrokes = remember { mutableStateListOf<List<StrokePoint>>() }
    var currentStroke by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    var padWidth by remember { mutableFloatStateOf(900f) }
    var padHeight by remember { mutableFloatStateOf(360f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Create Signature", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("sig_pad_close")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close signature creator")
                    }
                }

                TabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Draw") },
                        modifier = Modifier.testTag("sig_tab_draw"),
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Type") },
                        modifier = Modifier.testTag("sig_tab_type"),
                    )
                }

                // Ink color swatches with guaranteed 48dp touch targets
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Ink:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inkOptions.forEachIndexed { idx, (name, color) ->
                        val isSelected = selectedInkIdx == idx
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .clickable { selectedInkIdx = idx }
                                .testTag("sig_ink_$name"),
                        )
                    }
                }

                if (activeTab == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                            .onSizeChanged {
                                padWidth = it.width.toFloat().coerceAtLeast(1f)
                                padHeight = it.height.toFloat().coerceAtLeast(1f)
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        currentStroke = listOf(StrokePoint(offset.x, offset.y))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentStroke = currentStroke + StrokePoint(change.position.x, change.position.y)
                                    },
                                    onDragEnd = {
                                        if (currentStroke.isNotEmpty()) {
                                            completedStrokes.add(currentStroke)
                                            currentStroke = emptyList()
                                        }
                                    },
                                    onDragCancel = { currentStroke = emptyList() },
                                )
                            }
                            .testTag("signature_draw_canvas"),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subtle baseline guide
                            val guideY = size.height * 0.78f
                            drawLine(
                                color = Color(0xFFE3DDD3),
                                start = Offset(28f, guideY),
                                end = Offset(size.width - 28f, guideY),
                                strokeWidth = 2f,
                            )

                            val all = completedStrokes + listOfNotNull(currentStroke.takeIf { it.isNotEmpty() })
                            for (stroke in all) {
                                if (stroke.size == 1) {
                                    drawCircle(selectedInk, radius = 4f, center = Offset(stroke[0].x, stroke[0].y))
                                } else {
                                    val path = Path().apply {
                                        moveTo(stroke[0].x, stroke[0].y)
                                        for (i in 1 until stroke.size) {
                                            val prev = stroke[i - 1]
                                            val curr = stroke[i]
                                            quadraticTo(
                                                prev.x,
                                                prev.y,
                                                (prev.x + curr.x) / 2f,
                                                (prev.y + curr.y) / 2f,
                                            )
                                        }
                                        lineTo(stroke.last().x, stroke.last().y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = selectedInk,
                                        style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                    )
                                }
                            }
                        }

                        if (completedStrokes.isEmpty() && currentStroke.isEmpty()) {
                            Text(
                                text = "Sign here with your finger",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF9C968C),
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { if (completedStrokes.isNotEmpty()) completedStrokes.removeAt(completedStrokes.lastIndex) },
                            enabled = completedStrokes.isNotEmpty(),
                            modifier = Modifier.testTag("sig_undo_button"),
                        ) {
                            Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Undo")
                        }
                        OutlinedButton(
                            onClick = {
                                completedStrokes.clear()
                                currentStroke = emptyList()
                            },
                            enabled = completedStrokes.isNotEmpty(),
                            modifier = Modifier.testTag("sig_clear_button"),
                        ) {
                            Text("Clear")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = typedName,
                        onValueChange = { typedName = it },
                        label = { Text("Full name or initials") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sig_typed_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Classic", "Script", "Modern").forEachIndexed { idx, styleName ->
                            FilterChip(
                                selected = typedStyle == idx,
                                onClick = { typedStyle = idx },
                                label = { Text(styleName) },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val previewFamily = when (typedStyle) {
                            0 -> FontFamily.Serif
                            1 -> FontFamily.Cursive
                            else -> FontFamily.SansSerif
                        }
                        Text(
                            text = typedName.ifBlank { "Your Signature" },
                            fontFamily = previewFamily,
                            fontStyle = FontStyle.Italic,
                            fontWeight = if (typedStyle == 0) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 34.sp,
                            color = if (typedName.isBlank()) Color(0xFFB5AFA6) else selectedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Signature label (optional)") },
                    placeholder = { Text("e.g. Executive Signature") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sig_label_input"),
                )

                Button(
                    onClick = {
                        if (activeTab == 0) {
                            onSaveDrawn(
                                label.ifBlank { "Drawn Signature" },
                                completedStrokes.toList(),
                                padWidth,
                                padHeight,
                                selectedInk.toArgb(),
                            )
                        } else {
                            onSaveTyped(
                                label.ifBlank { typedName.trim() },
                                typedName.trim(),
                                selectedInk.toArgb(),
                                typedStyle,
                            )
                        }
                    },
                    enabled = if (activeTab == 0) completedStrokes.isNotEmpty() else typedName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sig_save_button"),
                ) {
                    Text("Save Signature")
                }
            }
        }
    }
}

@Composable
fun PdfPreviewDialog(
    file: File,
    displayName: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
) {
    val pageCount = remember(file) { FileIoHelper.countPdfPages(file) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(file, currentPage) {
        loading = true
        val prev = pageBitmap
        pageBitmap = FileIoHelper.renderPdfFilePageBitmap(file, currentPage, maxWidthPx = 1280)
        prev?.recycle()
        loading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            pageBitmap?.recycle()
            pageBitmap = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("pdf_preview_close")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.74f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = pageBitmap
                    if (loading || bmp == null) {
                        CircularProgressIndicator()
                    } else {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page ${currentPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { if (currentPage > 0) currentPage-- },
                        enabled = currentPage > 0,
                        modifier = Modifier.testTag("pdf_prev_page"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                    }
                    Text(
                        text = "Page ${currentPage + 1} of $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    IconButton(
                        onClick = { if (currentPage < pageCount - 1) currentPage++ },
                        enabled = currentPage < pageCount - 1,
                        modifier = Modifier.testTag("pdf_next_page"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onExport,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Copy")
                    }
                    Button(
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}

@Composable
fun VerificationResultDialog(
    result: SignatureVerificationResult,
    onDismiss: () -> Unit,
) {
    val accents = LocalFolioAccents.current
    val statusColor = when {
        result.isSignedByFolioCraft && result.isIntegrityValid -> accents.verifiedGreen
        result.isSignedByFolioCraft && !result.isIntegrityValid -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    val statusBg = when {
        result.isSignedByFolioCraft && result.isIntegrityValid -> accents.verifiedGreenContainer
        result.isSignedByFolioCraft && !result.isIntegrityValid -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val statusTitle = when {
        result.isSignedByFolioCraft && result.isIntegrityValid -> "Cryptographic Seal Verified"
        result.isSignedByFolioCraft && !result.isIntegrityValid -> "Tampering Detected"
        else -> "No Blaqify Seal Found"
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(statusBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (result.isIntegrityValid) Icons.Filled.VerifiedUser else Icons.Filled.ErrorOutline,
                            contentDescription = statusTitle,
                            tint = statusColor,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(statusTitle, style = MaterialTheme.typography.titleLarge, color = statusColor)
                        Text(
                            result.fileName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(result.summaryMessage, style = MaterialTheme.typography.bodyMedium)

                if (result.isSignedByFolioCraft) {
                    HorizontalDivider()
                    MetadataRow("Signer", result.signerName.orEmpty())
                    MetadataRow("Seal ID", result.certificateId.orEmpty())
                    MetadataRow("Signed (UTC)", result.signedAtIso.orEmpty())
                    MetadataRow("Reason", result.reason.orEmpty())
                }

                if (result.sha256Digest.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Document SHA-256 Digest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.height(4.dp))
                            Text(result.sha256Digest, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = statusColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verify_dialog_done"),
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
