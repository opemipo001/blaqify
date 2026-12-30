package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.domain.model.ImageToPdfOptions
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ScanFilterMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OfficeToPdfEngine(private val context: Context) {

    data class ConversionArtifact(
        val file: File,
        val pageCount: Int,
        val originalBytes: Long,
    )

    suspend fun imagesToPdf(
        imageUris: List<Uri>,
        options: ImageToPdfOptions,
        outputDir: File,
        outputName: String,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        require(imageUris.isNotEmpty()) { "Select at least one image." }
        val pdfDocument = PdfDocument()
        var totalInputBytes = 0L
        try {
            imageUris.forEachIndexed { idx, uri ->
                val temp = FileIoHelper.copyUriToTempFile(context, uri, "img_$idx", "img")
                totalInputBytes += temp.length()
                try {
                    val bitmap = decodeScaledBitmap(temp, maxSide = 2200)
                        ?: throw IllegalStateException("Could not decode image #${idx + 1}.")
                    try {
                        val (pageW, pageH) = resolvePageSize(bitmap.width, bitmap.height, options)
                        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                        val page = pdfDocument.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        val margin = if (options.pageSize == PageSizePreset.FIT_IMAGE) 0f else options.marginDp.toFloat()
                        val availW = max(1f, pageW - margin * 2f)
                        val availH = max(1f, pageH - margin * 2f)
                        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                        val drawW = bitmap.width * scale
                        val drawH = bitmap.height * scale
                        val left = (pageW - drawW) / 2f
                        val top = (pageH - drawH) / 2f

                        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            colorFilter = buildScanColorFilter(options.scanFilter)
                        }
                        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
                        pdfDocument.finishPage(page)
                    } finally {
                        bitmap.recycle()
                    }
                } finally {
                    temp.delete()
                }
            }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, outputName, "pdf")
            FileOutputStream(outFile).use { pdfDocument.writeTo(it) }
            ConversionArtifact(outFile, imageUris.size, totalInputBytes)
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun wordToPdf(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val ext = sourceName.substringAfterLast('.', "docx").lowercase()
        val temp = FileIoHelper.copyUriToTempFile(context, uri, "word", ext)
        val originalBytes = temp.length()
        try {
            val blocks = if (ext == "docx" && isZipFile(temp)) {
                parseDocxBlocks(temp)
            } else {
                val rawText = temp.readText(Charsets.UTF_8)
                rawText.lines().map { WordBlock.Paragraph(it, isHeading = false, isBold = false) }
            }
            val safeBlocks = blocks.ifEmpty {
                listOf(WordBlock.Paragraph("(Empty document)", isHeading = false, isBold = false))
            }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "pdf")
            val pages = renderWordBlocksToPdf(safeBlocks, sourceName, outFile)
            ConversionArtifact(outFile, pages, originalBytes)
        } finally {
            temp.delete()
        }
    }

    suspend fun excelToPdf(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val ext = sourceName.substringAfterLast('.', "xlsx").lowercase()
        val temp = FileIoHelper.copyUriToTempFile(context, uri, "excel", ext)
        val originalBytes = temp.length()
        try {
            val sheets = if (ext == "xlsx" && isZipFile(temp)) {
                parseXlsxSheets(temp)
            } else {
                listOf(ParsedSheet(sourceName.substringBeforeLast('.'), parseCsv(temp.readText(Charsets.UTF_8))))
            }
            val safeSheets = sheets.ifEmpty { listOf(ParsedSheet("Sheet 1", listOf(listOf("(Empty sheet)")))) }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "pdf")
            val pages = renderSheetsToPdf(safeSheets, outFile)
            ConversionArtifact(outFile, pages, originalBytes)
        } finally {
            temp.delete()
        }
    }

    suspend fun powerPointToPdf(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val ext = sourceName.substringAfterLast('.', "pptx").lowercase()
        val temp = FileIoHelper.copyUriToTempFile(context, uri, "ppt", ext)
        val originalBytes = temp.length()
        try {
            val slides = if (isZipFile(temp)) {
                parsePptxSlides(temp)
            } else {
                listOf(ParsedSlide(1, sourceName.substringBeforeLast('.'), listOf("Unsupported legacy binary format — please save as .pptx."), null))
            }
            val safeSlides = slides.ifEmpty { listOf(ParsedSlide(1, sourceName.substringBeforeLast('.'), emptyList(), null)) }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "pdf")
            val pages = renderSlidesToPdf(safeSlides, outFile)
            ConversionArtifact(outFile, pages, originalBytes)
        } finally {
            temp.delete()
        }
    }

    private fun resolvePageSize(bmpW: Int, bmpH: Int, options: ImageToPdfOptions): Pair<Int, Int> {
        if (options.pageSize == PageSizePreset.FIT_IMAGE) {
            val maxPt = 1200f
            val scale = min(1f, maxPt / max(bmpW, bmpH).toFloat())
            return max(72, (bmpW * scale).roundToInt()) to max(72, (bmpH * scale).roundToInt())
        }
        val baseW = options.pageSize.widthPt
        val baseH = options.pageSize.heightPt
        return when (options.orientation) {
            PageOrientation.PORTRAIT -> baseW to baseH
            PageOrientation.LANDSCAPE -> baseH to baseW
            PageOrientation.AUTO -> if (bmpW > bmpH) baseH to baseW else baseW to baseH
        }
    }

    private fun buildScanColorFilter(mode: ScanFilterMode): ColorMatrixColorFilter? {
        return when (mode) {
            ScanFilterMode.ORIGINAL -> null
            ScanFilterMode.DOCUMENT_ENHANCE -> {
                val contrast = 1.28f
                val brightness = -18f
                ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, brightness,
                            0f, contrast, 0f, 0f, brightness,
                            0f, 0f, contrast, 0f, brightness,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            ScanFilterMode.BLACK_AND_WHITE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.65f
                val shift = -68f
                val highContrast = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                gray.postConcat(highContrast)
                ColorMatrixColorFilter(gray)
            }
        }
    }

    private fun decodeScaledBitmap(file: File, maxSide: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSide || opts.outHeight / sample > maxSide) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        val rotation = runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation == 0f) return raw
        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    private fun isZipFile(file: File): Boolean = runCatching {
        ZipFile(file).use { true }
    }.getOrDefault(false)

    // --- DOCX Parsing & PDF Rendering ---

    private sealed interface WordBlock {
        data class Paragraph(val text: String, val isHeading: Boolean, val isBold: Boolean) : WordBlock
        data class Table(val rows: List<List<String>>) : WordBlock
    }

    private fun parseDocxBlocks(file: File): List<WordBlock> {
        val blocks = mutableListOf<WordBlock>()
        ZipFile(file).use { zip ->
            val docEntry = zip.getEntry("word/document.xml") ?: return blocks
            val xmlBytes = zip.getInputStream(docEntry).readBytes()
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

            var inTable = false
            var inCell = false
            var inParagraph = false
            var isHeading = false
            var isBold = false
            val paragraphText = StringBuilder()
            val cellText = StringBuilder()
            val currentRow = mutableListOf<String>()
            val currentTableRows = mutableListOf<List<String>>()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "tbl" -> {
                                inTable = true
                                currentTableRows.clear()
                            }
                            "tr" -> if (inTable) currentRow.clear()
                            "tc" -> if (inTable) {
                                inCell = true
                                cellText.clear()
                            }
                            "p" -> {
                                inParagraph = true
                                isHeading = false
                                isBold = false
                                paragraphText.clear()
                            }
                            "pStyle" -> {
                                val styleVal = parser.getAttributeValue(null, "val")
                                    ?: (0 until parser.attributeCount).firstOrNull { parser.getAttributeName(it) == "val" }
                                        ?.let { parser.getAttributeValue(it) }
                                if (styleVal != null && (styleVal.contains("Heading", true) || styleVal.contains("Title", true))) {
                                    isHeading = true
                                }
                            }
                            "b" -> isBold = true
                            "br" -> if (inCell) cellText.append("\n") else paragraphText.append("\n")
                            "tab" -> if (inCell) cellText.append("  ") else paragraphText.append("    ")
                            "t" -> {
                                val text = parser.nextText()
                                if (inCell) cellText.append(text) else if (inParagraph) paragraphText.append(text)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "p" -> {
                                if (inCell) {
                                    if (cellText.isNotEmpty() && !cellText.endsWith("\n")) cellText.append("\n")
                                } else {
                                    val txt = paragraphText.toString().trimEnd()
                                    if (txt.isNotEmpty()) {
                                        blocks.add(WordBlock.Paragraph(txt, isHeading, isBold))
                                    }
                                }
                                inParagraph = false
                            }
                            "tc" -> if (inTable) {
                                currentRow.add(cellText.toString().trim())
                                inCell = false
                            }
                            "tr" -> if (inTable && currentRow.isNotEmpty()) {
                                currentTableRows.add(currentRow.toList())
                            }
                            "tbl" -> if (inTable) {
                                if (currentTableRows.isNotEmpty()) {
                                    blocks.add(WordBlock.Table(currentTableRows.toList()))
                                }
                                inTable = false
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        return blocks
    }

    private fun renderWordBlocksToPdf(blocks: List<WordBlock>, title: String, outFile: File): Int {
        val pageW = 595
        val pageH = 842
        val marginX = 48f
        val marginTop = 52f
        val marginBottom = 52f
        val contentW = (pageW - marginX * 2).toInt()

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(36, 39, 43)
            textSize = 10.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 10.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(125, 130, 138)
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(210, 206, 198)
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(244, 241, 236)
            style = Paint.Style.FILL
        }

        val pdf = PdfDocument()
        var pageNum = 1
        var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = currentPage.canvas
        canvas.drawColor(Color.WHITE)
        var cursorY = marginTop

        fun nextPage() {
            canvas.drawText("${title.substringBeforeLast('.')}  •  Page $pageNum", pageW - marginX, pageH - 24f, footerPaint)
            pdf.finishPage(currentPage)
            pageNum++
            currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = currentPage.canvas
            canvas.drawColor(Color.WHITE)
            cursorY = marginTop
        }

        try {
            for (block in blocks) {
                when (block) {
                    is WordBlock.Paragraph -> {
                        val paint = when {
                            block.isHeading -> headingPaint
                            block.isBold -> boldPaint
                            else -> bodyPaint
                        }
                        val layout = StaticLayout.Builder.obtain(block.text, 0, block.text.length, paint, contentW)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2.5f, 1.15f)
                            .build()
                        val blockHeight = layout.height.toFloat() + if (block.isHeading) 10f else 6f
                        if (cursorY + blockHeight > pageH - marginBottom && cursorY > marginTop) {
                            nextPage()
                        }
                        if (block.isHeading && cursorY > marginTop) cursorY += 4f
                        canvas.save()
                        canvas.translate(marginX, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += blockHeight
                    }
                    is WordBlock.Table -> {
                        val maxCols = max(1, block.rows.maxOfOrNull { it.size } ?: 1)
                        val colW = contentW.toFloat() / maxCols
                        block.rows.forEachIndexed { rIdx, row ->
                            val rowH = 22f
                            if (cursorY + rowH > pageH - marginBottom && cursorY > marginTop) {
                                nextPage()
                            }
                            if (rIdx == 0) {
                                canvas.drawRect(marginX, cursorY, marginX + contentW, cursorY + rowH, headerBgPaint)
                            }
                            for (c in 0 until maxCols) {
                                val cellRect = RectF(marginX + c * colW, cursorY, marginX + (c + 1) * colW, cursorY + rowH)
                                canvas.drawRect(cellRect, borderPaint)
                                val cellVal = row.getOrElse(c) { "" }.take(40)
                                val cellPaint = if (rIdx == 0) boldPaint else bodyPaint
                                canvas.drawText(cellVal, cellRect.left + 5f, cellRect.top + 14.5f, cellPaint)
                            }
                            cursorY += rowH
                        }
                        cursorY += 10f
                    }
                }
            }
            canvas.drawText("${title.substringBeforeLast('.')}  •  Page $pageNum", pageW - marginX, pageH - 24f, footerPaint)
            pdf.finishPage(currentPage)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            return pageNum
        } finally {
            pdf.close()
        }
    }

    // --- XLSX / CSV Parsing & PDF Rendering ---

    private data class ParsedSheet(val name: String, val rows: List<List<String>>)

    private fun parseCsv(raw: String): List<List<String>> {
        return raw.lines().filter { it.isNotBlank() }.map { line ->
            val cells = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            for (ch in line) {
                when {
                    ch == '"' -> inQuotes = !inQuotes
                    ch == ',' && !inQuotes -> {
                        cells.add(current.toString().trim())
                        current.clear()
                    }
                    else -> current.append(ch)
                }
            }
            cells.add(current.toString().trim())
            cells
        }
    }

    private fun parseXlsxSheets(file: File): List<ParsedSheet> {
        val result = mutableListOf<ParsedSheet>()
        ZipFile(file).use { zip ->
            val sharedStrings = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
                parser.setInput(zip.getInputStream(entry), "UTF-8")
                var inSi = false
                val sb = StringBuilder()
                var ev = parser.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    when (ev) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "si" -> {
                                inSi = true
                                sb.clear()
                            }
                            "t" -> if (inSi) sb.append(parser.nextText())
                        }
                        XmlPullParser.END_TAG -> if (parser.name == "si") {
                            sharedStrings.add(sb.toString())
                            inSi = false
                        }
                    }
                    ev = parser.next()
                }
            }

            val sheetNames = mutableListOf<String>()
            zip.getEntry("xl/workbook.xml")?.let { entry ->
                val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
                parser.setInput(zip.getInputStream(entry), "UTF-8")
                var ev = parser.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG && parser.name == "sheet") {
                        val name = parser.getAttributeValue(null, "name") ?: "Sheet ${sheetNames.size + 1}"
                        sheetNames.add(name)
                    }
                    ev = parser.next()
                }
            }

            val sheetEntries = zip.entries().toList()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name.filter(Char::isDigit).toIntOrNull() ?: 0 }

            sheetEntries.forEachIndexed { idx, entry ->
                val rows = parseWorksheetXml(zip.getInputStream(entry).readBytes(), sharedStrings)
                val title = sheetNames.getOrElse(idx) { "Sheet ${idx + 1}" }
                if (rows.isNotEmpty()) result.add(ParsedSheet(title, rows))
            }
        }
        return result
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var currentRowMap = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var cellType: String? = null
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        currentRowMap = mutableMapOf()
                        currentColIdx = 0
                    }
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t")
                        val ref = parser.getAttributeValue(null, "r")
                        currentColIdx = ref?.let { colLettersToIndex(it.takeWhile(Char::isLetter)) } ?: currentColIdx
                    }
                    "v" -> {
                        val raw = parser.nextText()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else {
                            raw
                        }
                        currentRowMap[currentColIdx] = resolved
                        currentColIdx++
                    }
                    "t" -> {
                        val inlineText = parser.nextText()
                        currentRowMap[currentColIdx] = (currentRowMap[currentColIdx] ?: "") + inlineText
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "row" && currentRowMap.isNotEmpty()) {
                    val maxCol = currentRowMap.keys.maxOrNull() ?: 0
                    val rowList = (0..maxCol).map { currentRowMap[it].orEmpty() }
                    rows.add(rowList)
                }
            }
            ev = parser.next()
        }
        return rows
    }

    private fun colLettersToIndex(letters: String): Int {
        var idx = 0
        for (ch in letters.uppercase()) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return max(0, idx - 1)
    }

    private fun renderSheetsToPdf(sheets: List<ParsedSheet>, outFile: File): Int {
        val pageW = 842 // A4 Landscape for spreadsheets
        val pageH = 595
        val margin = 36f
        val availW = pageW - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(14, 124, 75)
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(22, 32, 26)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(38, 42, 46)
            textSize = 9f
        }
        val headerBg = Paint().apply { color = Color.rgb(226, 245, 236) }
        val zebraBg = Paint().apply { color = Color.rgb(250, 249, 246) }
        val gridPaint = Paint().apply {
            color = Color.rgb(212, 218, 214)
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }

        val pdf = PdfDocument()
        var pageNum = 0
        try {
            for (sheet in sheets) {
                val maxCols = max(1, min(12, sheet.rows.maxOfOrNull { it.size } ?: 1))
                val colW = availW / maxCols
                val rowH = 22f
                var rowIdx = 0

                while (rowIdx < sheet.rows.size || rowIdx == 0) {
                    pageNum++
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    var y = margin + 14f
                    canvas.drawText(sheet.name, margin, y, titlePaint)
                    y += 14f

                    while (rowIdx < sheet.rows.size && y + rowH <= pageH - margin) {
                        val row = sheet.rows[rowIdx]
                        if (rowIdx == 0) {
                            canvas.drawRect(margin, y, margin + availW, y + rowH, headerBg)
                        } else if (rowIdx % 2 == 0) {
                            canvas.drawRect(margin, y, margin + availW, y + rowH, zebraBg)
                        }
                        for (c in 0 until maxCols) {
                            val left = margin + c * colW
                            canvas.drawRect(left, y, left + colW, y + rowH, gridPaint)
                            val rawText = row.getOrElse(c) { "" }
                            val paint = if (rowIdx == 0) headerTextPaint else cellTextPaint
                            val clipped = ellipsizeToWidth(rawText, paint, colW - 8f)
                            canvas.drawText(clipped, left + 4f, y + 14.5f, paint)
                        }
                        y += rowH
                        rowIdx++
                    }
                    pdf.finishPage(page)
                    if (sheet.rows.isEmpty()) break
                }
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            return max(1, pageNum)
        } finally {
            pdf.close()
        }
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    // --- PPTX Parsing & PDF Rendering ---

    private data class ParsedSlide(
        val index: Int,
        val title: String,
        val bullets: List<String>,
        val embeddedImageBytes: ByteArray?,
    )

    private fun parsePptxSlides(file: File): List<ParsedSlide> {
        val slides = mutableListOf<ParsedSlide>()
        ZipFile(file).use { zip ->
            val slideEntries = zip.entries().toList()
                .filter { it.name.matches(Regex("ppt/slides/slide\\d+\\.xml")) }
                .sortedBy { it.name.filter(Char::isDigit).toIntOrNull() ?: 0 }

            slideEntries.forEachIndexed { idx, entry ->
                val texts = extractPptSlideTexts(zip.getInputStream(entry).readBytes())
                val title = texts.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" }
                val bullets = if (texts.size > 1) texts.drop(1) else emptyList()

                // Look for linked slide image via slide rels
                val relsPath = "ppt/slides/_rels/${entry.name.substringAfterLast('/')}.rels"
                var imageBytes: ByteArray? = null
                zip.getEntry(relsPath)?.let { relsEntry ->
                    val target = findFirstImageTarget(zip.getInputStream(relsEntry).readBytes())
                    if (target != null) {
                        val normalized = target.replace("../", "ppt/")
                        zip.getEntry(normalized)?.let { mediaEntry ->
                            imageBytes = zip.getInputStream(mediaEntry).readBytes()
                        }
                    }
                }
                slides.add(ParsedSlide(idx + 1, title, bullets, imageBytes))
            }
        }
        return slides
    }

    private fun extractPptSlideTexts(xmlBytes: ByteArray): List<String> {
        val paragraphs = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        val sb = StringBuilder()
        var inParagraph = false
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "p" -> {
                        inParagraph = true
                        sb.clear()
                    }
                    "t" -> if (inParagraph) sb.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> if (parser.name == "p") {
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) paragraphs.add(line)
                    inParagraph = false
                }
            }
            ev = parser.next()
        }
        return paragraphs
    }

    private fun findFirstImageTarget(relsXml: ByteArray): String? {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(ByteArrayInputStream(relsXml), "UTF-8")
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val type = parser.getAttributeValue(null, "Type").orEmpty()
                val target = parser.getAttributeValue(null, "Target")
                if (type.contains("image", true) && target != null) {
                    return target
                }
            }
            ev = parser.next()
        }
        return null
    }

    private fun renderSlidesToPdf(slides: List<ParsedSlide>, outFile: File): Int {
        val pageW = 960
        val pageH = 540 // Crisp 16:9 widescreen slide aspect
        val pdf = PdfDocument()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bulletPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 60, 68)
            textSize = 17f
        }
        val accentBar = Paint().apply { color = Color.rgb(208, 84, 30) }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(130, 134, 142)
            textSize = 12f
            textAlign = Paint.Align.RIGHT
        }

        try {
            slides.forEach { slide ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, slide.index).create())
                val canvas = page.canvas
                canvas.drawColor(Color.rgb(252, 250, 247))

                val bmp = slide.embeddedImageBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                if (bmp != null && slide.bullets.isEmpty() && slide.title.startsWith("Slide ")) {
                    // Full-bleed image slide (e.g. converted from PDF)
                    val scale = min(pageW.toFloat() / bmp.width, pageH.toFloat() / bmp.height)
                    val w = bmp.width * scale
                    val h = bmp.height * scale
                    val l = (pageW - w) / 2f
                    val t = (pageH - h) / 2f
                    canvas.drawBitmap(bmp, null, RectF(l, t, l + w, t + h), Paint(Paint.FILTER_BITMAP_FLAG))
                    bmp.recycle()
                } else {
                    canvas.drawRect(0f, 0f, pageW.toFloat(), 8f, accentBar)
                    val textWidth = if (bmp != null) 510 else pageW - 112
                    val titleLayout = StaticLayout.Builder.obtain(slide.title, 0, slide.title.length, titlePaint, textWidth).build()
                    canvas.save()
                    canvas.translate(56f, 52f)
                    titleLayout.draw(canvas)
                    canvas.restore()

                    var y = 64f + titleLayout.height + 16f
                    for (bullet in slide.bullets) {
                        if (y > pageH - 56f) break
                        val line = "•  $bullet"
                        val bLayout = StaticLayout.Builder.obtain(line, 0, line.length, bulletPaint, textWidth).build()
                        canvas.save()
                        canvas.translate(64f, y)
                        bLayout.draw(canvas)
                        canvas.restore()
                        y += bLayout.height + 10f
                    }

                    if (bmp != null) {
                        val box = RectF(590f, 80f, pageW - 44f, pageH - 64f)
                        val scale = min(box.width() / bmp.width, box.height() / bmp.height)
                        val w = bmp.width * scale
                        val h = bmp.height * scale
                        val l = box.left + (box.width() - w) / 2f
                        val t = box.top + (box.height() - h) / 2f
                        canvas.drawBitmap(bmp, null, RectF(l, t, l + w, t + h), Paint(Paint.FILTER_BITMAP_FLAG))
                        bmp.recycle()
                    }
                    canvas.drawText("Slide ${slide.index} / ${slides.size}", pageW - 44f, pageH - 22f, badgePaint)
                }
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            return slides.size
        } finally {
            pdf.close()
        }
    }
}
