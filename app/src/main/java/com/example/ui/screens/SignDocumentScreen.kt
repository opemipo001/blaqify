package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.SavedSignatureEntity
import com.example.domain.engine.FileIoHelper
import com.example.domain.engine.StrokePoint
import com.example.domain.model.OutputDocumentResult
import com.example.domain.model.ProcessingState
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.SignaturePlacement
import com.example.ui.components.OutputResultCard
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.LocalFolioAccents
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignDocumentScreen(
    selectedFiles: List<SelectedFileItem>,
    signatures: List<SavedSignatureEntity>,
    processingState: ProcessingState,
    onBack: () -> Unit,
    onPickPdfUri: (android.net.Uri) -> Unit,
    onSaveDrawnSignature: (String, List<List<StrokePoint>>, Float, Float, Int, (Long) -> Unit) -> Unit,
    onSaveTypedSignature: (String, String, Int, Int, (Long) -> Unit) -> Unit,
    onSignDocument: (SelectedFileItem, SavedSignatureEntity, SignaturePlacement) -> Unit,
    onPreviewPdf: (File, String) -> Unit,
    onShareOutput: (OutputDocumentResult) -> Unit,
    onExportOutput: (OutputDocumentResult) -> Unit,
    onVerifySeal: (File, String) -> Unit,
) {
    val context = LocalContext.current
    val accents = LocalFolioAccents.current
    val selectedPdf = selectedFiles.firstOrNull()

    var currentPage by remember(selectedPdf?.uri) { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderingPage by remember { mutableStateOf(false) }

    var activeSigId by remember { mutableStateOf<Long?>(null) }
    val activeSignature = signatures.firstOrNull { it.id == activeSigId } ?: signatures.firstOrNull()
    var showSignaturePad by remember { mutableStateOf(false) }

    // Interactive draggable placement state (normalized 0f..1f)
    var normX by remember { mutableFloatStateOf(0.62f) }
    var normY by remember { mutableFloatStateOf(0.78f) }
    var normWidth by remember { mutableFloatStateOf(0.32f) }
    var includeAuditStamp by remember { mutableStateOf(true) }
    var signerName by remember { mutableStateOf("") }
    var signReason by remember { mutableStateOf("Approved & Signed") }
    var previewContainerSize by remember { mutableStateOf(IntSize(1, 1)) }

    LaunchedEffect(signatures) {
        if (activeSigId == null && signatures.isNotEmpty()) {
            activeSigId = signatures.first().id
        }
    }

    LaunchedEffect(selectedPdf?.uri, currentPage) {
        val uri = selectedPdf?.uri
        if (uri == null) {
            pageBitmap?.recycle()
            pageBitmap = null
            return@LaunchedEffect
        }
        renderingPage = true
        val prev = pageBitmap
        pageBitmap = FileIoHelper.renderPdfPageBitmap(context, uri, currentPage, maxWidthPx = 1100)
        prev?.recycle()
        renderingPage = false
    }

    DisposableEffect(Unit) {
        onDispose {
            pageBitmap?.recycle()
            pageBitmap = null
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onPickPdfUri(uri)
    }

    val isWorking = processingState is ProcessingState.Working
    val density = LocalDensity.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sign Document", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("sign_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
                // Step 1: Select PDF
                item(key = "pdf_pick") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, accents.signTeal.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = !isWorking) {
                                pdfPickerLauncher.launch(arrayOf("application/pdf"))
                            }
                            .testTag("sign_pick_pdf_card"),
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
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accents.signTealContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = "Choose PDF",
                                    tint = accents.signTeal,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedPdf?.displayName ?: "Choose PDF document to sign",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (selectedPdf != null) {
                                        "${FileIoHelper.formatFileSize(selectedPdf.sizeBytes)}  •  ${selectedPdf.pageCount ?: 1} page(s) — Tap to change"
                                    } else {
                                        "Zero uploads — signed and SHA-256 sealed offline"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Step 2: Signature Selector Row
                item(key = "sig_selector") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Signature", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = { showSignaturePad = true },
                                modifier = Modifier.testTag("sign_new_signature_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Signature")
                            }
                        }

                        if (signatures.isEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { showSignaturePad = true },
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Filled.Draw, contentDescription = null, tint = accents.signTeal)
                                    Text(
                                        text = "Tap to draw or type your signature",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(signatures, key = { it.id }) { sig ->
                                    val selected = activeSignature?.id == sig.id
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White,
                                        border = BorderStroke(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) accents.signTeal else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .width(148.dp)
                                            .height(74.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { activeSigId = sig.id }
                                            .testTag("saved_sig_chip_${sig.id}"),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                            AsyncImage(
                                                model = File(sig.filePath),
                                                contentDescription = sig.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 3: Interactive PDF Page Canvas with Draggable Signature Placement
                if (selectedPdf != null) {
                    item(key = "interactive_page") {
                        val totalPages = selectedPdf.pageCount ?: 1
                        val sigFile = activeSignature?.let { File(it.filePath) }
                        val sigAspect = remember(sigFile?.absolutePath) {
                            sigFile?.takeIf { it.exists() }?.let {
                                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(it.absolutePath, opts)
                                if (opts.outWidth > 0 && opts.outHeight > 0) {
                                    opts.outHeight.toFloat() / opts.outWidth.toFloat()
                                } else 0.4f
                            } ?: 0.4f
                        }

                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Drag signature to position",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = accents.signTeal,
                                    )
                                    if (totalPages > 1) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { if (currentPage > 0) currentPage-- },
                                                enabled = currentPage > 0,
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                                            }
                                            Text("${currentPage + 1}/$totalPages", style = MaterialTheme.typography.labelLarge)
                                            IconButton(
                                                onClick = { if (currentPage < totalPages - 1) currentPage++ },
                                                enabled = currentPage < totalPages - 1,
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                                            }
                                        }
                                    }
                                }

                                val bmp = pageBitmap
                                val aspect = if (bmp != null && bmp.height > 0) {
                                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 1.6f)
                                } else 0.72f

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                        .onSizeChanged { previewContainerSize = it },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (renderingPage || bmp == null) {
                                        CircularProgressIndicator()
                                    } else {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "PDF page ${currentPage + 1}",
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        if (sigFile != null && sigFile.exists() && previewContainerSize.width > 1) {
                                            val boxW = previewContainerSize.width.toFloat()
                                            val boxH = previewContainerSize.height.toFloat()
                                            val sigWpx = (boxW * normWidth).coerceIn(60f, boxW * 0.7f)
                                            val sigHpx = (sigWpx * sigAspect).coerceIn(28f, boxH * 0.3f)
                                            val offsetX = (boxW * normX - sigWpx / 2f).coerceIn(0f, boxW - sigWpx)
                                            val offsetY = (boxH * normY - sigHpx / 2f).coerceIn(0f, boxH - sigHpx)

                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                                                    .size(
                                                        width = with(density) { sigWpx.toDp() },
                                                        height = with(density) { sigHpx.toDp() },
                                                    )
                                                    .background(accents.signTeal.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                                    .border(1.5.dp, accents.signTeal, RoundedCornerShape(8.dp))
                                                    .pointerInput(previewContainerSize) {
                                                        detectDragGestures { change, dragAmount ->
                                                            change.consume()
                                                            normX = (normX + dragAmount.x / boxW).coerceIn(0.12f, 0.88f)
                                                            normY = (normY + dragAmount.y / boxH).coerceIn(0.08f, 0.90f)
                                                        }
                                                    }
                                                    .testTag("draggable_signature_overlay"),
                                            ) {
                                                AsyncImage(
                                                    model = sigFile,
                                                    contentDescription = "Placed signature",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(3.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Size slider
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text("Size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Slider(
                                        value = normWidth,
                                        onValueChange = { normWidth = it },
                                        valueRange = 0.16f..0.58f,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // Step 4: Cryptographic Seal Metadata
                    item(key = "seal_options") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = accents.signTeal)
                                    Text("Cryptographic Seal & Audit Stamp", style = MaterialTheme.typography.titleMedium)
                                }
                                OutlinedTextField(
                                    value = signerName,
                                    onValueChange = { signerName = it },
                                    label = { Text("Signer full name") },
                                    placeholder = { Text("e.g. Alex Morgan") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signer_name_input"),
                                )
                                OutlinedTextField(
                                    value = signReason,
                                    onValueChange = { signReason = it },
                                    label = { Text("Signing reason") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Print audit stamp under signature", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Adds UTC timestamp & Seal ID below signature",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = includeAuditStamp,
                                        onCheckedChange = { includeAuditStamp = it },
                                    )
                                }
                            }
                        }
                    }

                    // Step 5: Sign & Seal Button
                    item(key = "sign_cta") {
                        Button(
                            onClick = {
                                if (activeSignature != null) {
                                    onSignDocument(
                                        selectedPdf,
                                        activeSignature,
                                        SignaturePlacement(
                                            pageIndex = currentPage,
                                            normalizedX = normX,
                                            normalizedY = normY,
                                            normalizedWidth = normWidth,
                                            includeAuditStamp = includeAuditStamp,
                                            signerName = signerName.ifBlank { activeSignature.label },
                                            reason = signReason,
                                        ),
                                    )
                                }
                            },
                            enabled = !isWorking && activeSignature != null,
                            colors = ButtonDefaults.buttonColors(containerColor = accents.signTeal),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("sign_and_seal_button"),
                        ) {
                            if (isWorking) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("Sealing document…")
                            } else {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign & Cryptographically Seal PDF", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // Error & Success Feedback
                if (processingState is ProcessingState.Error) {
                    item(key = "sign_error") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text(processingState.message, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }

                if (processingState is ProcessingState.Success) {
                    item(key = "sign_success") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = processingState.summary,
                                style = MaterialTheme.typography.titleMedium,
                                color = accents.verifiedGreen,
                            )
                            processingState.outputs.forEach { out ->
                                OutputResultCard(
                                    output = out,
                                    onPreviewPdf = { onPreviewPdf(File(out.filePath), out.displayName) },
                                    onShare = { onShareOutput(out) },
                                    onExport = { onExportOutput(out) },
                                    onVerifySeal = { onVerifySeal(File(out.filePath), out.displayName) },
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSaveDrawn = { label, strokes, w, h, ink ->
                onSaveDrawnSignature(label, strokes, w, h, ink) { newId ->
                    activeSigId = newId
                }
                showSignaturePad = false
            },
            onSaveTyped = { label, text, ink, styleIdx ->
                onSaveTypedSignature(label, text, ink, styleIdx) { newId ->
                    activeSigId = newId
                }
                showSignaturePad = false
            },
        )
    }
}
