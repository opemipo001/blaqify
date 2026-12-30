package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.engine.FileIoHelper
import com.example.domain.model.DocTool
import com.example.domain.model.ExternalDocumentSession
import com.example.ui.theme.LocalFolioAccents
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExternalFileViewerScreen(
    session: ExternalDocumentSession?,
    isLoading: Boolean,
    errorMessage: String?,
    onBackToHome: () -> Unit,
    onOpenInTool: (ExternalDocumentSession, DocTool) -> Unit,
    onVerifyPdf: (File, String) -> Unit,
    onShareFile: (File, String) -> Unit,
    onSaveCopy: (File, String, String) -> Unit,
) {
    val accents = LocalFolioAccents.current
    var currentPage by remember(session?.localFile?.absolutePath) { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderingPage by remember { mutableStateOf(false) }

    var zoomScale by remember(session?.localFile?.absolutePath, currentPage) { mutableFloatStateOf(1f) }
    var panOffset by remember(session?.localFile?.absolutePath, currentPage) { mutableStateOf(Offset.Zero) }

    val pdfToDisplay = session?.previewPdfFile
    LaunchedEffect(pdfToDisplay?.absolutePath, currentPage) {
        if (pdfToDisplay == null || !pdfToDisplay.exists()) {
            pageBitmap?.recycle()
            pageBitmap = null
            return@LaunchedEffect
        }
        renderingPage = true
        val prev = pageBitmap
        pageBitmap = FileIoHelper.renderPdfFilePageBitmap(pdfToDisplay, currentPage, maxWidthPx = 1400)
        prev?.recycle()
        renderingPage = false
    }

    DisposableEffect(Unit) {
        onDispose {
            pageBitmap?.recycle()
            pageBitmap = null
        }
    }

    val isPdfOriginal = session?.mimeType == "application/pdf" ||
        session?.displayName?.endsWith(".pdf", ignoreCase = true) == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = session?.displayName ?: "Document Viewer",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (session != null) {
                            Text(
                                text = buildString {
                                    append(FileIoHelper.formatFileSize(session.sizeBytes))
                                    if (!session.isImage) {
                                        append("  •  ${session.pageCount} page${if (session.pageCount == 1) "" else "s"}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackToHome, modifier = Modifier.testTag("viewer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Blaqify")
                    }
                },
                actions = {
                    if (session != null) {
                        val shareTarget = if (isPdfOriginal || session.isImage) session.localFile else (session.previewPdfFile ?: session.localFile)
                        val shareMime = if (isPdfOriginal || session.isImage) session.mimeType else "application/pdf"
                        IconButton(
                            onClick = { onShareFile(shareTarget, shareMime) },
                            modifier = Modifier.testTag("viewer_share_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share document")
                        }
                        IconButton(
                            onClick = {
                                val exportName = if (shareTarget == session.previewPdfFile && !isPdfOriginal) {
                                    "${session.displayName.substringBeforeLast('.')}.pdf"
                                } else {
                                    session.displayName
                                }
                                onSaveCopy(shareTarget, exportName, shareMime)
                            },
                            modifier = Modifier.testTag("viewer_save_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = "Save copy")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Main Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newZoom = (zoomScale * zoom).coerceIn(1f, 3.5f)
                            zoomScale = newZoom
                            panOffset = if (newZoom > 1.02f) {
                                Offset(
                                    (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                    (panOffset.y + pan.y).coerceIn(-800f, 800f),
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text("Opening file in Blaqify…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    errorMessage != null -> {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(44.dp),
                            )
                            Text("Could not open file", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = onBackToHome) {
                                Text("Open Blaqify Tools")
                            }
                        }
                    }
                    session != null && session.isImage -> {
                        AsyncImage(
                            model = session.localFile,
                            contentDescription = session.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffset.x,
                                    translationY = panOffset.y,
                                ),
                        )
                    }
                    session != null && pdfToDisplay != null -> {
                        val bmp = pageBitmap
                        if (renderingPage || bmp == null) {
                            CircularProgressIndicator()
                        } else {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Page ${currentPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = panOffset.x,
                                        translationY = panOffset.y,
                                    ),
                            )
                        }
                    }
                }
            }

            // Bottom Navigation & Quick Actions Panel
            if (session != null && !isLoading) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Page stepper & Zoom bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!session.isImage && session.pageCount > 1) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (currentPage > 0) currentPage-- },
                                        enabled = currentPage > 0,
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                                    }
                                    Text(
                                        text = "${currentPage + 1} / ${session.pageCount}",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    IconButton(
                                        onClick = { if (currentPage < session.pageCount - 1) currentPage++ },
                                        enabled = currentPage < session.pageCount - 1,
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                                    }
                                }
                            } else {
                                Text(
                                    text = if (session.isImage) "Image preview" else "Page 1 of 1",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        zoomScale = (zoomScale - 0.5f).coerceAtLeast(1f)
                                        if (zoomScale <= 1.02f) panOffset = Offset.Zero
                                    },
                                    enabled = zoomScale > 1f,
                                ) {
                                    Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
                                }
                                IconButton(
                                    onClick = {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    },
                                    enabled = zoomScale != 1f,
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Reset zoom")
                                }
                                IconButton(
                                    onClick = { zoomScale = (zoomScale + 0.5f).coerceAtMost(3.5f) },
                                    enabled = zoomScale < 3.5f,
                                ) {
                                    Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
                                }
                            }
                        }

                        // Contextual Blaqify Action Chips
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isPdfOriginal) {
                                item {
                                    ViewerActionChip(
                                        label = "Sign PDF",
                                        icon = Icons.Filled.Draw,
                                        tint = accents.signTeal,
                                        onClick = { onOpenInTool(session, DocTool.SIGN_PDF) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "Compress",
                                        icon = Icons.Filled.Compress,
                                        tint = accents.pdfCrimson,
                                        onClick = { onOpenInTool(session, DocTool.COMPRESS_PDF) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "Split",
                                        icon = Icons.Filled.CallSplit,
                                        tint = accents.pdfCrimson,
                                        onClick = { onOpenInTool(session, DocTool.SPLIT_PDF) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "To Word",
                                        icon = Icons.Filled.Description,
                                        tint = accents.wordBlue,
                                        onClick = { onOpenInTool(session, DocTool.PDF_TO_WORD) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "To Excel",
                                        icon = Icons.Filled.GridOn,
                                        tint = accents.excelGreen,
                                        onClick = { onOpenInTool(session, DocTool.PDF_TO_EXCEL) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "To PPT",
                                        icon = Icons.Filled.Slideshow,
                                        tint = accents.pptCoral,
                                        onClick = { onOpenInTool(session, DocTool.PDF_TO_PPT) },
                                    )
                                }
                                item {
                                    ViewerActionChip(
                                        label = "Verify Seal",
                                        icon = Icons.Filled.VerifiedUser,
                                        tint = accents.verifiedGreen,
                                        onClick = { onVerifyPdf(session.localFile, session.displayName) },
                                    )
                                }
                            } else if (session.isImage) {
                                item {
                                    ViewerActionChip(
                                        label = "Convert to PDF",
                                        icon = Icons.Filled.PictureAsPdf,
                                        tint = accents.imagePlum,
                                        onClick = { onOpenInTool(session, DocTool.IMAGE_TO_PDF) },
                                    )
                                }
                            } else {
                                // Office file opened from WhatsApp / external app
                                val matchingTool = when {
                                    session.displayName.endsWith(".xlsx", true) ||
                                        session.displayName.endsWith(".csv", true) ||
                                        session.mimeType.contains("sheet", true) ||
                                        session.mimeType.contains("excel", true) -> DocTool.EXCEL_TO_PDF
                                    session.displayName.endsWith(".pptx", true) ||
                                        session.mimeType.contains("presentation", true) ||
                                        session.mimeType.contains("powerpoint", true) -> DocTool.PPT_TO_PDF
                                    else -> DocTool.WORD_TO_PDF
                                }
                                item {
                                    ViewerActionChip(
                                        label = "Convert & Save PDF",
                                        icon = Icons.Filled.PictureAsPdf,
                                        tint = accents.pdfCrimson,
                                        onClick = { onOpenInTool(session, matchingTool) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerActionChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
    )
}
