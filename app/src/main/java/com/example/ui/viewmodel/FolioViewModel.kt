package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.DocumentRecordEntity
import com.example.data.local.SavedSignatureEntity
import com.example.domain.engine.FileIoHelper
import com.example.domain.engine.StrokePoint
import com.example.domain.model.CompressionLevel
import com.example.domain.model.DocTool
import com.example.domain.model.ExternalDocumentSession
import com.example.domain.model.ImageToPdfOptions
import com.example.domain.model.OutputDocumentResult
import com.example.domain.model.ProcessingState
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.SignaturePlacement
import com.example.domain.model.SignatureVerificationResult
import com.example.domain.model.SplitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class FolioViewModel(
    private val appContext: Context,
    private val container: AppContainer,
) : ViewModel() {

    val documents: StateFlow<List<DocumentRecordEntity>> = container.documentRepository.documents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val signatures: StateFlow<List<SavedSignatureEntity>> = container.documentRepository.signatures
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFiles = MutableStateFlow<List<SelectedFileItem>>(emptyList())
    val selectedFiles: StateFlow<List<SelectedFileItem>> = _selectedFiles.asStateFlow()

    private val _processingState = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val processingState: StateFlow<ProcessingState> = _processingState.asStateFlow()

    private val _verificationResult = MutableStateFlow<SignatureVerificationResult?>(null)
    val verificationResult: StateFlow<SignatureVerificationResult?> = _verificationResult.asStateFlow()

    private val _verifying = MutableStateFlow(false)
    val verifying: StateFlow<Boolean> = _verifying.asStateFlow()

    private val _externalSession = MutableStateFlow<ExternalDocumentSession?>(null)
    val externalSession: StateFlow<ExternalDocumentSession?> = _externalSession.asStateFlow()

    private val _loadingExternalFile = MutableStateFlow(false)
    val loadingExternalFile: StateFlow<Boolean> = _loadingExternalFile.asStateFlow()

    private val _externalError = MutableStateFlow<String?>(null)
    val externalError: StateFlow<String?> = _externalError.asStateFlow()

    fun openExternalUri(uri: Uri, fallbackMime: String? = null) {
        viewModelScope.launch {
            _loadingExternalFile.value = true
            _externalError.value = null
            _externalSession.value = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val info = FileIoHelper.inspectUri(appContext, uri)
                    val mime = info.mimeType.takeIf { it != "application/octet-stream" }
                        ?: fallbackMime
                        ?: info.mimeType
                    val ext = info.displayName.substringAfterLast('.', "").lowercase().ifBlank {
                        when {
                            mime == "application/pdf" -> "pdf"
                            mime.startsWith("image/") -> "jpg"
                            mime.contains("word") -> "docx"
                            mime.contains("sheet") || mime.contains("excel") -> "xlsx"
                            mime.contains("presentation") || mime.contains("powerpoint") -> "pptx"
                            mime.contains("csv") -> "csv"
                            mime.contains("text") -> "txt"
                            else -> "bin"
                        }
                    }
                    val localCopy = FileIoHelper.copyUriToTempFile(appContext, uri, "ext_view", ext)
                    val isPdf = mime == "application/pdf" || ext == "pdf"
                    val isImage = mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "bmp")

                    val previewDir = File(appContext.cacheDir, "viewer_previews").apply { mkdirs() }
                    val localUri = FileIoHelper.getFileProviderUri(appContext, localCopy)
                    val previewPdf: File? = when {
                        isPdf -> localCopy
                        isImage -> null
                        ext in setOf("xlsx", "xls", "csv") || mime.contains("sheet") || mime.contains("excel") ->
                            container.officeToPdfEngine.excelToPdf(localUri, info.displayName, previewDir).file
                        ext in setOf("pptx", "ppt") || mime.contains("presentation") || mime.contains("powerpoint") ->
                            container.officeToPdfEngine.powerPointToPdf(localUri, info.displayName, previewDir).file
                        else ->
                            container.officeToPdfEngine.wordToPdf(localUri, info.displayName, previewDir).file
                    }

                    val pages = when {
                        isImage -> 1
                        previewPdf != null -> FileIoHelper.countPdfPages(previewPdf)
                        else -> 1
                    }

                    ExternalDocumentSession(
                        sourceUri = localUri,
                        localFile = localCopy,
                        displayName = info.displayName,
                        mimeType = mime,
                        sizeBytes = localCopy.length(),
                        previewPdfFile = previewPdf,
                        isImage = isImage,
                        pageCount = pages,
                    )
                }
            }.onSuccess { session ->
                _externalSession.value = session
            }.onFailure { err ->
                _externalError.value = err.message ?: "This file format could not be opened."
            }
            _loadingExternalFile.value = false
        }
    }

    fun preloadExternalSessionForTool(session: ExternalDocumentSession) {
        val item = SelectedFileItem(
            uri = session.sourceUri,
            displayName = session.displayName,
            sizeBytes = session.sizeBytes,
            mimeType = session.mimeType,
            pageCount = if (session.mimeType == "application/pdf") session.pageCount else null,
        )
        _selectedFiles.value = listOf(item)
        _processingState.value = ProcessingState.Idle
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun resetWorkspace() {
        _selectedFiles.value = emptyList()
        _processingState.value = ProcessingState.Idle
    }

    fun addSelectedUris(uris: List<Uri>, replaceExisting: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) {
                uris.map { FileIoHelper.inspectUri(appContext, it) }
            }
            _selectedFiles.update { current ->
                if (replaceExisting) inspected else current + inspected
            }
            _processingState.value = ProcessingState.Idle
        }
    }

    fun removeSelectedFile(index: Int) {
        _selectedFiles.update { list ->
            if (index in list.indices) list.toMutableList().apply { removeAt(index) } else list
        }
    }

    fun moveSelectedFile(fromIndex: Int, toIndex: Int) {
        _selectedFiles.update { list ->
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                list.toMutableList().apply {
                    val item = removeAt(fromIndex)
                    add(toIndex, item)
                }
            } else {
                list
            }
        }
    }

    fun runImageToPdf(
        options: ImageToPdfOptions,
        outputName: String,
        tool: DocTool = DocTool.IMAGE_TO_PDF,
    ) {
        val files = _selectedFiles.value
        if (files.isEmpty()) return
        val defaultName = if (tool == DocTool.SCAN_TO_PDF) "Scanned_Document" else "Images_Bundle"
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working(
                if (tool == DocTool.SCAN_TO_PDF) {
                    "Processing ${files.size} scanned page(s) into PDF…"
                } else {
                    "Rendering ${files.size} image(s) into PDF…"
                }
            )
            runCatching {
                val artifact = container.officeToPdfEngine.imagesToPdf(
                    imageUris = files.map { it.uri },
                    options = options,
                    outputDir = container.documentRepository.documentsDir(),
                    outputName = outputName.ifBlank { defaultName },
                )
                val out = persistOutput(
                    file = artifact.file,
                    tool = tool,
                    originalBytes = artifact.originalBytes,
                    pageCount = artifact.pageCount,
                )
                _processingState.value = ProcessingState.Success(
                    outputs = listOf(out),
                    summary = if (tool == DocTool.SCAN_TO_PDF) {
                        "Saved ${artifact.pageCount}-page scanned PDF (${options.scanFilter.label})."
                    } else {
                        "Created ${artifact.pageCount}-page PDF from ${files.size} photo(s)."
                    },
                )
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "Image conversion failed.")
            }
        }
    }

    fun runOfficeOrPdfConversion(tool: DocTool, customName: String?) {
        val file = _selectedFiles.value.firstOrNull() ?: return
        val baseName = customName?.takeIf { it.isNotBlank() } ?: file.displayName
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working("Converting ${file.displayName}…")
            runCatching {
                val outDir = container.documentRepository.documentsDir()
                val (outFile, pages, origBytes) = when (tool) {
                    DocTool.WORD_TO_PDF -> {
                        val a = container.officeToPdfEngine.wordToPdf(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    DocTool.EXCEL_TO_PDF -> {
                        val a = container.officeToPdfEngine.excelToPdf(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    DocTool.PPT_TO_PDF -> {
                        val a = container.officeToPdfEngine.powerPointToPdf(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    DocTool.PDF_TO_WORD -> {
                        val a = container.pdfToOfficeEngine.pdfToWord(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    DocTool.PDF_TO_EXCEL -> {
                        val a = container.pdfToOfficeEngine.pdfToExcel(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    DocTool.PDF_TO_PPT -> {
                        val a = container.pdfToOfficeEngine.pdfToPowerPoint(file.uri, baseName, outDir)
                        Triple(a.file, a.pageCount, a.originalBytes)
                    }
                    else -> error("Unsupported conversion tool.")
                }
                val out = persistOutput(outFile, tool, origBytes, pages)
                _processingState.value = ProcessingState.Success(
                    outputs = listOf(out),
                    summary = "Converted to ${tool.outputExtension.uppercase()} ($pages page${if (pages == 1) "" else "s"}).",
                )
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "Conversion failed.")
            }
        }
    }

    fun runMergePdf(outputName: String) {
        val files = _selectedFiles.value
        if (files.size < 2) {
            _processingState.value = ProcessingState.Error("Select at least 2 PDF files to merge.")
            return
        }
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working("Merging ${files.size} PDFs losslessly…")
            runCatching {
                val artifact = container.pdfToolsEngine.mergePdfs(
                    uris = files.map { it.uri },
                    outputName = outputName.ifBlank { "Merged_Document" },
                    outputDir = container.documentRepository.documentsDir(),
                )
                val out = persistOutput(artifact.file, DocTool.MERGE_PDF, artifact.originalBytes, artifact.pageCount)
                _processingState.value = ProcessingState.Success(
                    outputs = listOf(out),
                    summary = "Merged ${files.size} PDFs into ${artifact.pageCount} pages.",
                )
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "PDF merge failed.")
            }
        }
    }

    fun runSplitPdf(mode: SplitMode, rangeText: String, chunkSize: Int) {
        val file = _selectedFiles.value.firstOrNull() ?: return
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working("Splitting ${file.displayName}…")
            runCatching {
                val artifacts = container.pdfToolsEngine.splitPdf(
                    uri = file.uri,
                    sourceName = file.displayName,
                    mode = mode,
                    rangeText = rangeText,
                    chunkSize = chunkSize,
                    outputDir = container.documentRepository.documentsDir(),
                )
                val outputs = artifacts.map { a ->
                    persistOutput(a.file, DocTool.SPLIT_PDF, a.originalBytes, a.pageCount)
                }
                _processingState.value = ProcessingState.Success(
                    outputs = outputs,
                    summary = "Created ${outputs.size} split PDF file${if (outputs.size == 1) "" else "s"}.",
                )
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "PDF split failed.")
            }
        }
    }

    fun runCompressPdf(level: CompressionLevel) {
        val file = _selectedFiles.value.firstOrNull() ?: return
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working("Optimizing PDF (${level.label})…")
            runCatching {
                val artifact = container.pdfToolsEngine.compressPdf(
                    uri = file.uri,
                    sourceName = file.displayName,
                    level = level,
                    outputDir = container.documentRepository.documentsDir(),
                )
                val out = persistOutput(artifact.file, DocTool.COMPRESS_PDF, artifact.originalBytes, artifact.pageCount)
                val savedPct = if (artifact.originalBytes > 0) {
                    (((artifact.originalBytes - out.sizeBytes).toDouble() / artifact.originalBytes) * 100.0)
                        .toInt()
                        .coerceAtLeast(0)
                } else 0
                val summary = if (savedPct > 0) {
                    "Reduced file size by $savedPct% (${FileIoHelper.formatFileSize(artifact.originalBytes)} → ${FileIoHelper.formatFileSize(out.sizeBytes)})."
                } else {
                    "Optimized PDF streams (${FileIoHelper.formatFileSize(out.sizeBytes)})."
                }
                _processingState.value = ProcessingState.Success(outputs = listOf(out), summary = summary)
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "PDF compression failed.")
            }
        }
    }

    fun runSignPdf(
        file: SelectedFileItem,
        signatureEntity: SavedSignatureEntity,
        placement: SignaturePlacement,
    ) {
        viewModelScope.launch {
            _processingState.value = ProcessingState.Working("Embedding signature & SHA-256 cryptographic seal…")
            runCatching {
                val artifact = container.secureSignEngine.signPdf(
                    uri = file.uri,
                    sourceName = file.displayName,
                    signaturePngFile = File(signatureEntity.filePath),
                    placement = placement,
                    outputDir = container.documentRepository.documentsDir(),
                )
                val recordId = container.documentRepository.insertDocument(
                    DocumentRecordEntity(
                        displayName = artifact.file.name,
                        filePath = artifact.file.absolutePath,
                        mimeType = DocTool.SIGN_PDF.outputMimeType,
                        toolId = DocTool.SIGN_PDF.id,
                        sizeBytes = artifact.file.length(),
                        originalSizeBytes = artifact.originalBytes,
                        pageCount = artifact.pageCount,
                        sha256Hash = artifact.sha256Hash,
                        signerName = artifact.signerName,
                    )
                )
                val out = OutputDocumentResult(
                    recordId = recordId,
                    displayName = artifact.file.name,
                    filePath = artifact.file.absolutePath,
                    mimeType = DocTool.SIGN_PDF.outputMimeType,
                    sizeBytes = artifact.file.length(),
                    originalSizeBytes = artifact.originalBytes,
                    pageCount = artifact.pageCount,
                    sha256Hash = artifact.sha256Hash,
                    signerName = artifact.signerName,
                    toolId = DocTool.SIGN_PDF.id,
                )
                _processingState.value = ProcessingState.Success(
                    outputs = listOf(out),
                    summary = "Signed by ${artifact.signerName} • Seal ${artifact.certId}",
                )
            }.onFailure { err ->
                _processingState.value = ProcessingState.Error(err.message ?: "Document signing failed.")
            }
        }
    }

    fun saveDrawnSignature(
        label: String,
        strokes: List<List<StrokePoint>>,
        canvasWidth: Float,
        canvasHeight: Float,
        inkColorInt: Int,
        onSaved: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            runCatching {
                val png = container.secureSignEngine.renderStrokesToPng(
                    strokes = strokes,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    inkColorInt = inkColorInt,
                    outputDir = container.documentRepository.signaturesDir(),
                )
                val id = container.documentRepository.saveSignature(label, png.absolutePath)
                onSaved(id)
            }
        }
    }

    fun saveTypedSignature(
        label: String,
        typedName: String,
        inkColorInt: Int,
        styleIndex: Int,
        onSaved: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            runCatching {
                val png = container.secureSignEngine.renderTypedSignatureToPng(
                    typedName = typedName,
                    inkColorInt = inkColorInt,
                    styleIndex = styleIndex,
                    outputDir = container.documentRepository.signaturesDir(),
                )
                val id = container.documentRepository.saveSignature(label.ifBlank { typedName }, png.absolutePath)
                onSaved(id)
            }
        }
    }

    fun deleteSignature(signature: SavedSignatureEntity) {
        viewModelScope.launch {
            container.documentRepository.deleteSignature(signature)
        }
    }

    fun deleteDocument(record: DocumentRecordEntity) {
        viewModelScope.launch {
            container.documentRepository.deleteDocument(record)
        }
    }

    fun verifyPdfUri(uri: Uri) {
        viewModelScope.launch {
            _verifying.value = true
            runCatching {
                val info = withContext(Dispatchers.IO) { FileIoHelper.inspectUri(appContext, uri) }
                container.secureSignEngine.verifyPdfUri(uri, info.displayName)
            }.onSuccess { res ->
                _verificationResult.value = res
            }.onFailure { err ->
                _verificationResult.value = SignatureVerificationResult(
                    fileName = "Selected file",
                    isSignedByFolioCraft = false,
                    isIntegrityValid = false,
                    signerName = null,
                    signedAtIso = null,
                    reason = null,
                    sha256Digest = "",
                    certificateId = null,
                    summaryMessage = err.message ?: "Unable to inspect PDF file.",
                )
            }
            _verifying.value = false
        }
    }

    fun verifyPdfFile(file: File, displayName: String) {
        viewModelScope.launch {
            _verifying.value = true
            runCatching {
                container.secureSignEngine.verifyPdfFile(file, displayName)
            }.onSuccess { res ->
                _verificationResult.value = res
            }.onFailure { err ->
                _verificationResult.value = SignatureVerificationResult(
                    fileName = displayName,
                    isSignedByFolioCraft = false,
                    isIntegrityValid = false,
                    signerName = null,
                    signedAtIso = null,
                    reason = null,
                    sha256Digest = "",
                    certificateId = null,
                    summaryMessage = err.message ?: "Unable to inspect PDF file.",
                )
            }
            _verifying.value = false
        }
    }

    fun dismissVerification() {
        _verificationResult.value = null
    }

    private suspend fun persistOutput(
        file: File,
        tool: DocTool,
        originalBytes: Long,
        pageCount: Int,
    ): OutputDocumentResult = withContext(Dispatchers.IO) {
        val hash = FileIoHelper.computeSha256(file)
        val recordId = container.documentRepository.insertDocument(
            DocumentRecordEntity(
                displayName = file.name,
                filePath = file.absolutePath,
                mimeType = tool.outputMimeType,
                toolId = tool.id,
                sizeBytes = file.length(),
                originalSizeBytes = originalBytes,
                pageCount = pageCount,
                sha256Hash = hash,
            )
        )
        OutputDocumentResult(
            recordId = recordId,
            displayName = file.name,
            filePath = file.absolutePath,
            mimeType = tool.outputMimeType,
            sizeBytes = file.length(),
            originalSizeBytes = originalBytes,
            pageCount = pageCount,
            sha256Hash = hash,
            toolId = tool.id,
        )
    }

    companion object {
        fun factory(context: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return FolioViewModel(context.applicationContext, container) as T
                }
            }
    }
}
