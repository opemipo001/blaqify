package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.domain.model.CompressionLevel
import com.example.domain.model.SplitMode
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PdfToolsEngine(private val context: Context) {

    data class PdfArtifact(
        val file: File,
        val pageCount: Int,
        val originalBytes: Long,
    )

    suspend fun mergePdfs(
        uris: List<Uri>,
        outputName: String,
        outputDir: File,
    ): PdfArtifact = withContext(Dispatchers.IO) {
        require(uris.size >= 2) { "Select at least two PDF files to merge." }
        val tempFiles = mutableListOf<File>()
        var totalInputBytes = 0L
        try {
            val merger = PDFMergerUtility()
            uris.forEachIndexed { idx, uri ->
                val temp = FileIoHelper.copyUriToTempFile(context, uri, "merge_$idx", "pdf")
                tempFiles.add(temp)
                totalInputBytes += temp.length()
                merger.addSource(temp)
            }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, outputName, "pdf")
            merger.destinationFileName = outFile.absolutePath
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            val pages = FileIoHelper.countPdfPages(outFile)
            PdfArtifact(outFile, pages, totalInputBytes)
        } finally {
            tempFiles.forEach { it.delete() }
        }
    }

    suspend fun splitPdf(
        uri: Uri,
        sourceName: String,
        mode: SplitMode,
        rangeText: String,
        chunkSize: Int,
        outputDir: File,
    ): List<PdfArtifact> = withContext(Dispatchers.IO) {
        val tempFile = FileIoHelper.copyUriToTempFile(context, uri, "split_src", "pdf")
        val originalBytes = tempFile.length()
        val artifacts = mutableListOf<PdfArtifact>()
        try {
            PDDocument.load(tempFile).use { sourceDoc ->
                val totalPages = sourceDoc.numberOfPages
                require(totalPages >= 1) { "Selected PDF has no pages." }
                val baseName = sourceName.substringBeforeLast('.')

                when (mode) {
                    SplitMode.RANGE -> {
                        val indices = parsePageRange(rangeText, totalPages)
                        require(indices.isNotEmpty()) { "Enter valid page numbers between 1 and $totalPages (e.g. 1-3, 5)." }
                        val outFile = FileIoHelper.uniqueOutputFile(outputDir, "${baseName}_pages", "pdf")
                        extractPages(sourceDoc, indices, outFile)
                        artifacts.add(PdfArtifact(outFile, indices.size, originalBytes))
                    }
                    SplitMode.ALL_PAGES -> {
                        val cap = min(totalPages, 50)
                        for (i in 0 until cap) {
                            val outFile = FileIoHelper.uniqueOutputFile(outputDir, "${baseName}_p${i + 1}", "pdf")
                            extractPages(sourceDoc, listOf(i), outFile)
                            artifacts.add(PdfArtifact(outFile, 1, originalBytes))
                        }
                    }
                    SplitMode.FIXED_CHUNK -> {
                        val step = chunkSize.coerceIn(1, totalPages)
                        var start = 0
                        var part = 1
                        while (start < totalPages) {
                            val endExclusive = min(totalPages, start + step)
                            val indices = (start until endExclusive).toList()
                            val outFile = FileIoHelper.uniqueOutputFile(outputDir, "${baseName}_part$part", "pdf")
                            extractPages(sourceDoc, indices, outFile)
                            artifacts.add(PdfArtifact(outFile, indices.size, originalBytes))
                            start = endExclusive
                            part++
                        }
                    }
                }
            }
            artifacts
        } finally {
            tempFile.delete()
        }
    }

    suspend fun compressPdf(
        uri: Uri,
        sourceName: String,
        level: CompressionLevel,
        outputDir: File,
    ): PdfArtifact = withContext(Dispatchers.IO) {
        val tempFile = FileIoHelper.copyUriToTempFile(context, uri, "compress_src", "pdf")
        val originalBytes = tempFile.length()
        val reencodedTemp = File(context.cacheDir, "compressed_reenc_${System.nanoTime()}.pdf")
        val strippedTemp = File(context.cacheDir, "compressed_strip_${System.nanoTime()}.pdf")
        try {
            // Strategy 1: Lossless metadata strip + Flate stream re-save
            var pageCount = 1
            PDDocument.load(tempFile).use { doc ->
                pageCount = max(1, doc.numberOfPages)
                doc.documentInformation.creator = null
                doc.documentInformation.producer = "Blaqify"
                doc.documentCatalog.metadata = null
                doc.save(strippedTemp)
            }

            // Strategy 2: Controlled DPI + JPEG compression via PdfRenderer + PDFBox
            val qualityFraction = (level.jpegQuality / 100f).coerceIn(0.25f, 0.92f)
            val targetMaxWidth = when (level) {
                CompressionLevel.LOW -> 1400
                CompressionLevel.MEDIUM -> 1080
                CompressionLevel.HIGH -> 820
            }
            PDDocument().use { outDoc ->
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = max(1, renderer.pageCount)
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val pdfW = page.width.toFloat()
                                val pdfH = page.height.toFloat()
                                val renderW = min(targetMaxWidth, max(480, (pdfW * level.targetDpi / 72f).roundToInt()))
                                val bitmap: Bitmap = FileIoHelper.renderPageToWhiteBitmap(page, renderW)
                                try {
                                    val pdPage = PDPage(PDRectangle(pdfW, pdfH))
                                    outDoc.addPage(pdPage)
                                    val xImage = JPEGFactory.createFromImage(outDoc, bitmap, qualityFraction)
                                    PDPageContentStream(outDoc, pdPage).use { cs ->
                                        cs.drawImage(xImage, 0f, 0f, pdfW, pdfH)
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
                outDoc.save(reencodedTemp)
            }

            val bestCandidate = listOf(reencodedTemp, strippedTemp)
                .filter { it.exists() && it.length() > 0L }
                .minByOrNull { it.length() }
                ?: strippedTemp

            val outFile = FileIoHelper.uniqueOutputFile(
                outputDir,
                "${sourceName.substringBeforeLast('.')}_compressed",
                "pdf",
            )
            bestCandidate.copyTo(outFile, overwrite = true)
            PdfArtifact(outFile, pageCount, originalBytes)
        } finally {
            tempFile.delete()
            reencodedTemp.delete()
            strippedTemp.delete()
        }
    }

    private fun extractPages(sourceDoc: PDDocument, zeroBasedIndices: List<Int>, outFile: File) {
        PDDocument().use { target ->
            for (idx in zeroBasedIndices) {
                if (idx in 0 until sourceDoc.numberOfPages) {
                    target.importPage(sourceDoc.getPage(idx))
                }
            }
            target.save(outFile)
        }
    }

    companion object {
        fun parsePageRange(input: String, maxPages: Int): List<Int> {
            val cleaned = input.trim()
            if (cleaned.isEmpty()) return emptyList()
            val result = linkedSetOf<Int>()
            val tokens = cleaned.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            for (token in tokens) {
                if (token.contains('-')) {
                    val parts = token.split('-')
                    if (parts.size == 2) {
                        val start = parts[0].trim().toIntOrNull()
                        val end = parts[1].trim().toIntOrNull()
                        if (start != null && end != null) {
                            val lo = min(start, end).coerceIn(1, maxPages)
                            val hi = max(start, end).coerceIn(1, maxPages)
                            for (p in lo..hi) result.add(p - 1)
                        }
                    }
                } else {
                    val single = token.toIntOrNull()
                    if (single != null && single in 1..maxPages) {
                        result.add(single - 1)
                    }
                }
            }
            return result.toList()
        }
    }
}
