package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import com.example.domain.model.SignaturePlacement
import com.example.domain.model.SignatureVerificationResult
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.max

data class StrokePoint(val x: Float, val y: Float)

class SecureSignEngine(private val context: Context) {

    data class SignedArtifact(
        val file: File,
        val pageCount: Int,
        val originalBytes: Long,
        val sha256Hash: String,
        val certId: String,
        val signerName: String,
    )

    suspend fun signPdf(
        uri: Uri,
        sourceName: String,
        signaturePngFile: File,
        placement: SignaturePlacement,
        outputDir: File,
    ): SignedArtifact = withContext(Dispatchers.IO) {
        require(signaturePngFile.exists()) { "Create or select a signature before signing." }
        val tempPdf = FileIoHelper.copyUriToTempFile(context, uri, "sign_src", "pdf")
        val originalBytes = tempPdf.length()
        val sigBitmap = BitmapFactory.decodeFile(signaturePngFile.absolutePath)
            ?: throw IllegalStateException("Could not decode saved signature image.")

        try {
            val signer = placement.signerName.trim().ifBlank { "Verified Signer" }
            val reason = placement.reason.trim().ifBlank { "Approved & Signed" }
            val certId = "FC-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val signedAtIso = isoFormat.format(Date())
            val outFile = FileIoHelper.uniqueOutputFile(
                outputDir,
                "${sourceName.substringBeforeLast('.')}_signed",
                "pdf",
            )

            var pageCount = 1
            PDDocument.load(tempPdf).use { doc ->
                pageCount = max(1, doc.numberOfPages)
                val safePageIdx = placement.pageIndex.coerceIn(0, doc.numberOfPages - 1)
                val page = doc.getPage(safePageIdx)
                val mediaBox = page.mediaBox
                val pageW = mediaBox.width
                val pageH = mediaBox.height

                val drawW = (pageW * placement.normalizedWidth.coerceIn(0.14f, 0.65f))
                val aspect = sigBitmap.height.toFloat() / max(1, sigBitmap.width).toFloat()
                val drawH = (drawW * aspect).coerceIn(24f, pageH * 0.25f)

                val centerX = pageW * placement.normalizedX.coerceIn(0.1f, 0.9f)
                val centerYFromTop = pageH * placement.normalizedY.coerceIn(0.1f, 0.9f)
                val pdfX = (centerX - drawW / 2f).coerceIn(12f, max(12f, pageW - drawW - 12f))
                // PDF coordinates originate at bottom-left
                val pdfY = (pageH - centerYFromTop - drawH / 2f).coerceIn(36f, max(36f, pageH - drawH - 12f))

                val pdImage = LosslessFactory.createFromImage(doc, sigBitmap)
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true,
                ).use { cs ->
                    cs.drawImage(pdImage, pdfX, pdfY, drawW, drawH)

                    if (placement.includeAuditStamp) {
                        val stampY = max(10f, pdfY - 20f)
                        cs.setNonStrokingColor(29, 91, 107)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 6.8f)
                        cs.newLineAtOffset(pdfX, stampY + 8f)
                        cs.showText(sanitizePdfAscii("Digitally sealed by $signer  |  $certId"))
                        cs.endText()

                        cs.setNonStrokingColor(90, 94, 102)
                        cs.beginText()
                        cs.setFont(PDType1Font.COURIER, 6.0f)
                        cs.newLineAtOffset(pdfX, stampY)
                        cs.showText(sanitizePdfAscii("$signedAtIso  •  $reason"))
                        cs.endText()
                    }
                }

                // Compute deterministic page-content digest AFTER embedding visual signature + stamp
                val contentDigest = computeDocumentContentDigest(doc)

                val info = doc.documentInformation
                info.setCustomMetadataValue(META_SIGNER, signer)
                info.setCustomMetadataValue(META_SIGNED_AT, signedAtIso)
                info.setCustomMetadataValue(META_REASON, reason)
                info.setCustomMetadataValue(META_CERT_ID, certId)
                info.setCustomMetadataValue(META_CONTENT_DIGEST, contentDigest)
                info.setCustomMetadataValue(META_SEAL_VERSION, "FolioCraft-SHA256-v1")

                doc.save(outFile)
            }

            val fileSha256 = FileIoHelper.computeSha256(outFile)
            SignedArtifact(
                file = outFile,
                pageCount = pageCount,
                originalBytes = originalBytes,
                sha256Hash = fileSha256,
                certId = certId,
                signerName = signer,
            )
        } finally {
            sigBitmap.recycle()
            tempPdf.delete()
        }
    }

    suspend fun verifyPdfUri(uri: Uri, fileName: String): SignatureVerificationResult =
        withContext(Dispatchers.IO) {
            val temp = FileIoHelper.copyUriToTempFile(context, uri, "verify_src", "pdf")
            try {
                verifyPdfFile(temp, fileName)
            } finally {
                temp.delete()
            }
        }

    suspend fun verifyPdfFile(file: File, displayName: String = file.name): SignatureVerificationResult =
        withContext(Dispatchers.IO) {
            val fileSha = FileIoHelper.computeSha256(file)
            PDDocument.load(file).use { doc ->
                val info = doc.documentInformation
                val signer = info.getCustomMetadataValue(META_SIGNER)
                val signedAt = info.getCustomMetadataValue(META_SIGNED_AT)
                val reason = info.getCustomMetadataValue(META_REASON)
                val certId = info.getCustomMetadataValue(META_CERT_ID)
                val storedDigest = info.getCustomMetadataValue(META_CONTENT_DIGEST)

                if (signer.isNullOrBlank() || storedDigest.isNullOrBlank()) {
                    return@withContext SignatureVerificationResult(
                        fileName = displayName,
                        isSignedByFolioCraft = false,
                        isIntegrityValid = false,
                        signerName = null,
                        signedAtIso = null,
                        reason = null,
                        sha256Digest = fileSha,
                        certificateId = null,
                        summaryMessage = "No Blaqify cryptographic seal was found in this PDF.",
                    )
                }

                val recomputedDigest = computeDocumentContentDigest(doc)
                val intact = recomputedDigest.equals(storedDigest, ignoreCase = true)
                SignatureVerificationResult(
                    fileName = displayName,
                    isSignedByFolioCraft = true,
                    isIntegrityValid = intact,
                    signerName = signer,
                    signedAtIso = signedAt,
                    reason = reason,
                    sha256Digest = fileSha,
                    certificateId = certId,
                    summaryMessage = if (intact) {
                        "Verified intact: Page content matches the cryptographic SHA-256 seal recorded at signing."
                    } else {
                        "Warning: Document content was modified after it was sealed by $signer."
                    },
                )
            }
        }

    private fun computeDocumentContentDigest(doc: PDDocument): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("FolioCraftSealV1:${doc.numberOfPages}".toByteArray(Charsets.UTF_8))
        for (i in 0 until doc.numberOfPages) {
            val page = doc.getPage(i)
            val box = page.mediaBox
            md.update("|P$i:${box.width}x${box.height}|".toByteArray(Charsets.UTF_8))
            page.contents?.use { stream ->
                val buf = ByteArray(4096)
                var n = stream.read(buf)
                while (n != -1) {
                    md.update(buf, 0, n)
                    n = stream.read(buf)
                }
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun renderStrokesToPng(
        strokes: List<List<StrokePoint>>,
        canvasWidth: Float,
        canvasHeight: Float,
        inkColorInt: Int,
        outputDir: File,
    ): File = withContext(Dispatchers.IO) {
        val nonEmpty = strokes.filter { it.isNotEmpty() }
        require(nonEmpty.isNotEmpty()) { "Draw your signature first." }

        val targetW = 900
        val targetH = 360
        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val scaleX = targetW / max(1f, canvasWidth)
        val scaleY = targetH / max(1f, canvasHeight)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorInt
            style = Paint.Style.STROKE
            strokeWidth = 9.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in nonEmpty) {
            if (stroke.size == 1) {
                canvas.drawPoint(stroke[0].x * scaleX, stroke[0].y * scaleY, paint)
                continue
            }
            val path = Path()
            path.moveTo(stroke[0].x * scaleX, stroke[0].y * scaleY)
            for (i in 1 until stroke.size) {
                val prev = stroke[i - 1]
                val curr = stroke[i]
                val midX = ((prev.x + curr.x) / 2f) * scaleX
                val midY = ((prev.y + curr.y) / 2f) * scaleY
                path.quadTo(prev.x * scaleX, prev.y * scaleY, midX, midY)
            }
            val last = stroke.last()
            path.lineTo(last.x * scaleX, last.y * scaleY)
            canvas.drawPath(path, paint)
        }

        val file = File(outputDir, "sig_${System.currentTimeMillis()}.png")
        try {
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        file
    }

    suspend fun renderTypedSignatureToPng(
        typedName: String,
        inkColorInt: Int,
        styleIndex: Int,
        outputDir: File,
    ): File = withContext(Dispatchers.IO) {
        val text = typedName.trim()
        require(text.isNotEmpty()) { "Enter your name to generate a signature." }

        val width = 900
        val height = 320
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val typeface = when (styleIndex) {
            0 -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            1 -> Typeface.create("cursive", Typeface.ITALIC)
            else -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorInt
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
            textSize = 112f
            textSkewX = -0.22f
        }
        // Fit text cleanly within width
        while (paint.measureText(text) > width - 80f && paint.textSize > 34f) {
            paint.textSize -= 4f
        }
        val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, width / 2f, baseline, paint)

        // Subtle signature flourish underline
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorInt
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            alpha = 190
        }
        val textW = paint.measureText(text).coerceAtMost(width - 120f)
        val startX = (width - textW) / 2f
        val endX = startX + textW
        val flourishPath = Path().apply {
            moveTo(startX, baseline + 24f)
            quadTo(width / 2f, baseline + 10f, endX, baseline + 22f)
        }
        canvas.drawPath(flourishPath, underlinePaint)

        val file = File(outputDir, "sig_typed_${System.currentTimeMillis()}.png")
        try {
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        file
    }

    private fun sanitizePdfAscii(text: String): String {
        return text.map { ch -> if (ch.code in 32..126) ch else '-' }.joinToString("")
    }

    companion object {
        private const val META_SIGNER = "FolioCraft_Signer"
        private const val META_SIGNED_AT = "FolioCraft_SignedAt"
        private const val META_REASON = "FolioCraft_Reason"
        private const val META_CERT_ID = "FolioCraft_CertId"
        private const val META_CONTENT_DIGEST = "FolioCraft_ContentDigest"
        private const val META_SEAL_VERSION = "FolioCraft_SealVersion"
    }
}
