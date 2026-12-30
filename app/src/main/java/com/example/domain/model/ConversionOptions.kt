package com.example.domain.model

import android.net.Uri
import java.io.File

data class SelectedFileItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val pageCount: Int? = null,
)

enum class PageSizePreset(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("US Letter", 612, 792),
    FIT_IMAGE("Fit Image", 0, 0),
}

enum class PageOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
}

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Original"),
    DOCUMENT_ENHANCE("Enhanced"),
    BLACK_AND_WHITE("B&W Scan"),
}

data class ImageToPdfOptions(
    val pageSize: PageSizePreset = PageSizePreset.A4,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val marginDp: Int = 24,
    val scanFilter: ScanFilterMode = ScanFilterMode.ORIGINAL,
)

data class ExternalDocumentSession(
    val sourceUri: Uri,
    val localFile: File,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewPdfFile: File?,
    val isImage: Boolean,
    val pageCount: Int,
)

enum class CompressionLevel(
    val label: String,
    val description: String,
    val jpegQuality: Int,
    val targetDpi: Int,
) {
    LOW("High Quality", "Lighter reduction, sharpest text & photos", 82, 150),
    MEDIUM("Balanced", "Best mix of clarity and smaller size", 62, 120),
    HIGH("Smallest Size", "Maximum reduction for email & uploads", 40, 96),
}

enum class SplitMode(val label: String, val description: String) {
    RANGE("Custom Range", "Extract selected pages into one PDF (e.g. 1-3, 5)"),
    ALL_PAGES("Every Page", "Save each page as its own separate PDF"),
    FIXED_CHUNK("Split Every N Pages", "Divide into equal multi-page PDFs"),
}

data class SignaturePlacement(
    val pageIndex: Int = 0,
    val normalizedX: Float = 0.58f,
    val normalizedY: Float = 0.78f,
    val normalizedWidth: Float = 0.30f,
    val includeAuditStamp: Boolean = true,
    val signerName: String = "",
    val reason: String = "Approved & Signed",
)

data class OutputDocumentResult(
    val recordId: Long,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val originalSizeBytes: Long,
    val pageCount: Int,
    val sha256Hash: String,
    val signerName: String? = null,
    val toolId: String,
)

data class SignatureVerificationResult(
    val fileName: String,
    val isSignedByFolioCraft: Boolean,
    val isIntegrityValid: Boolean,
    val signerName: String?,
    val signedAtIso: String?,
    val reason: String?,
    val sha256Digest: String,
    val certificateId: String?,
    val summaryMessage: String,
)

sealed interface ProcessingState {
    data object Idle : ProcessingState
    data class Working(val message: String, val progress: Float? = null) : ProcessingState
    data class Success(val outputs: List<OutputDocumentResult>, val summary: String) : ProcessingState
    data class Error(val message: String) : ProcessingState
}
