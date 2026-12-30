package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

class PdfToOfficeEngine(private val context: Context) {

    data class ConversionArtifact(
        val file: File,
        val pageCount: Int,
        val originalBytes: Long,
    )

    suspend fun pdfToWord(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val tempPdf = FileIoHelper.copyUriToTempFile(context, uri, "pdf2word", "pdf")
        val originalBytes = tempPdf.length()
        try {
            val pagesText = extractPagesText(tempPdf)
            val pageCount = max(1, pagesText.size)
            val hasMeaningfulText = pagesText.any { it.trim().length > 8 }

            val fallbackImages = if (!hasMeaningfulText) {
                renderAllPdfPagesToPng(tempPdf, maxWidthPx = 1100)
            } else {
                emptyList()
            }

            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "docx")
            writeDocxPackage(outFile, pagesText, fallbackImages)
            ConversionArtifact(outFile, pageCount, originalBytes)
        } finally {
            tempPdf.delete()
        }
    }

    suspend fun pdfToExcel(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val tempPdf = FileIoHelper.copyUriToTempFile(context, uri, "pdf2xlsx", "pdf")
        val originalBytes = tempPdf.length()
        try {
            val pagesText = extractPagesText(tempPdf)
            val sheets = pagesText.mapIndexed { idx, pageText ->
                val rows = pageText.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { line -> splitPdfLineIntoColumns(line) }
                    .ifEmpty { listOf(listOf("Page ${idx + 1}", "No extractable text found (may be scanned image)")) }
                "Page_${idx + 1}" to rows
            }.ifEmpty {
                listOf("Page_1" to listOf(listOf("No text content detected")))
            }

            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "xlsx")
            writeXlsxPackage(outFile, sheets)
            ConversionArtifact(outFile, sheets.size, originalBytes)
        } finally {
            tempPdf.delete()
        }
    }

    suspend fun pdfToPowerPoint(
        uri: Uri,
        sourceName: String,
        outputDir: File,
    ): ConversionArtifact = withContext(Dispatchers.IO) {
        val tempPdf = FileIoHelper.copyUriToTempFile(context, uri, "pdf2pptx", "pdf")
        val originalBytes = tempPdf.length()
        try {
            val slidePngs = renderAllPdfPagesToPng(tempPdf, maxWidthPx = 1280)
            require(slidePngs.isNotEmpty()) { "Could not render PDF pages for presentation." }
            val outFile = FileIoHelper.uniqueOutputFile(outputDir, sourceName, "pptx")
            writePptxPackage(outFile, slidePngs)
            ConversionArtifact(outFile, slidePngs.size, originalBytes)
        } finally {
            tempPdf.delete()
        }
    }

    private fun extractPagesText(pdfFile: File): List<String> {
        val result = mutableListOf<String>()
        PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val count = max(1, doc.numberOfPages)
            for (p in 1..count) {
                stripper.startPage = p
                stripper.endPage = p
                result.add(runCatching { stripper.getText(doc) }.getOrDefault(""))
            }
        }
        return result
    }

    private fun splitPdfLineIntoColumns(line: String): List<String> {
        return when {
            line.contains('\t') -> line.split('\t').map { it.trim() }
            line.contains("  ") -> line.split(Regex("\\s{2,}")).map { it.trim() }
            line.contains('|') -> line.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            else -> listOf(line)
        }
    }

    private data class RenderedSlideImage(val pngBytes: ByteArray, val widthPx: Int, val heightPx: Int)

    private fun renderAllPdfPagesToPng(pdfFile: File, maxWidthPx: Int): List<RenderedSlideImage> {
        val images = mutableListOf<RenderedSlideImage>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val bmp = FileIoHelper.renderPageToWhiteBitmap(page, maxWidthPx)
                        try {
                            val baos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                            images.add(RenderedSlideImage(baos.toByteArray(), bmp.width, bmp.height))
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        return images
    }

    // --- OpenXML DOCX Writer ---

    private fun writeDocxPackage(
        outFile: File,
        pagesText: List<String>,
        fallbackImages: List<RenderedSlideImage>,
    ) {
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            val hasImages = fallbackImages.isNotEmpty()
            putTextEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    ${if (hasImages) """<Default Extension="png" ContentType="image/png"/>""" else ""}
                    <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                </Relationships>""".trimIndent(),
            )

            val docRels = StringBuilder(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""".trimIndent()
            )
            val bodyXml = StringBuilder()

            if (hasImages) {
                fallbackImages.forEachIndexed { idx, img ->
                    val rId = "rId${idx + 1}"
                    val mediaName = "image${idx + 1}.png"
                    putBytesEntry(zip, "word/media/$mediaName", img.pngBytes)
                    docRels.append("""<Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/$mediaName"/>""")

                    val cx = 5600000L // ~6.1 in EMUs
                    val cy = ((cx.toDouble() * img.heightPx) / max(1, img.widthPx)).toLong()
                    bodyXml.append(
                        """<w:p><w:r><w:drawing><wp:inline xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
                        <wp:extent cx="$cx" cy="$cy"/><wp:docPr id="${idx + 1}" name="Page ${idx + 1}"/>
                        <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                        <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                        <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                        <pic:nvPicPr><pic:cNvPr id="${idx + 1}" name="$mediaName"/><pic:cNvPicPr/></pic:nvPicPr>
                        <pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>
                        <pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>
                        </pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
                    )
                }
            } else {
                pagesText.forEachIndexed { pageIdx, text ->
                    text.lines().forEach { line ->
                        val escaped = FileIoHelper.escapeXml(line.trimEnd())
                        bodyXml.append("""<w:p><w:r><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>""")
                    }
                    if (pageIdx < pagesText.lastIndex) {
                        bodyXml.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                    }
                }
            }

            docRels.append("</Relationships>")
            putTextEntry(zip, "word/_rels/document.xml.rels", docRels.toString())

            val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                    <w:body>
                        $bodyXml
                        <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>
                    </w:body>
                </w:document>""".trimIndent()
            putTextEntry(zip, "word/document.xml", documentXml)
        }
    }

    // --- OpenXML XLSX Writer ---

    private fun writeXlsxPackage(outFile: File, sheets: List<Pair<String, List<List<String>>>>) {
        val sharedList = mutableListOf<String>()
        val sharedIndex = mutableMapOf<String, Int>()
        fun intern(value: String): Int = sharedIndex.getOrPut(value) {
            sharedList.add(value)
            sharedList.lastIndex
        }

        val sheetXmls = sheets.map { (_, rows) ->
            val rowsXml = StringBuilder()
            rows.forEachIndexed { rIdx, cols ->
                rowsXml.append("""<row r="${rIdx + 1}">""")
                cols.forEachIndexed { cIdx, cellVal ->
                    val ref = "${indexToColLetters(cIdx)}${rIdx + 1}"
                    val numeric = cellVal.toDoubleOrNull()
                    if (numeric != null && !cellVal.startsWith("0") || cellVal == "0") {
                        rowsXml.append("""<c r="$ref"><v>$cellVal</v></c>""")
                    } else {
                        val sIdx = intern(cellVal)
                        rowsXml.append("""<c r="$ref" t="s"><v>$sIdx</v></c>""")
                    }
                }
                rowsXml.append("</row>")
            }
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                <sheetData>$rowsXml</sheetData>
            </worksheet>""".trimIndent()
        }

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            val overrides = sheets.indices.joinToString("\n") { i ->
                """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            putTextEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
                    $overrides
                </Types>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent(),
            )
            val sheetsTag = sheets.mapIndexed { i, (name, _) ->
                """<sheet name="${FileIoHelper.escapeXml(name.take(31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            putTextEntry(
                zip,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                    <sheets>$sheetsTag</sheets>
                </workbook>""".trimIndent(),
            )
            val wbRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                sheets.indices.forEach { i ->
                    append("""<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""")
                }
                append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""")
                append("</Relationships>")
            }
            putTextEntry(zip, "xl/_rels/workbook.xml.rels", wbRels)

            val ssXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedList.size}" uniqueCount="${sharedList.size}">""")
                sharedList.forEach { str ->
                    append("""<si><t xml:space="preserve">${FileIoHelper.escapeXml(str)}</t></si>""")
                }
                append("</sst>")
            }
            putTextEntry(zip, "xl/sharedStrings.xml", ssXml)

            sheetXmls.forEachIndexed { i, xml ->
                putTextEntry(zip, "xl/worksheets/sheet${i + 1}.xml", xml)
            }
        }
    }

    private fun indexToColLetters(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    // --- OpenXML PPTX Writer (16:9 Widescreen) ---

    private fun writePptxPackage(outFile: File, slides: List<RenderedSlideImage>) {
        val slideCx = 12192000L // 13.333 in (16:9)
        val slideCy = 6858000L  // 7.5 in

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            val slideOverrides = slides.indices.joinToString("\n") { i ->
                """<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
            }
            putTextEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Default Extension="png" ContentType="image/png"/>
                    <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
                    <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
                    <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
                    $slideOverrides
                </Types>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
                </Relationships>""".trimIndent(),
            )
            val sldIdLst = slides.indices.joinToString("\n") { i ->
                """<p:sldId id="${256 + i}" r:id="rId${i + 2}"/>"""
            }
            putTextEntry(
                zip,
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                                xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                    <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
                    <p:sldIdLst>$sldIdLst</p:sldIdLst>
                    <p:sldSz cx="$slideCx" cy="$slideCy"/>
                    <p:notesSz cx="$slideCy" cy="$slideCx"/>
                </p:presentation>""".trimIndent(),
            )
            val presRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
                slides.indices.forEach { i ->
                    append("""<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>""")
                }
                append("</Relationships>")
            }
            putTextEntry(zip, "ppt/_rels/presentation.xml.rels", presRels)

            putTextEntry(
                zip,
                "ppt/slideMasters/slideMaster1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                    <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
                    <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
                    <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
                </p:sldMaster>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
                </Relationships>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "ppt/slideLayouts/slideLayout1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
                    <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
                </p:sldLayout>""".trimIndent(),
            )
            putTextEntry(
                zip,
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
                </Relationships>""".trimIndent(),
            )

            slides.forEachIndexed { idx, img ->
                val num = idx + 1
                putBytesEntry(zip, "ppt/media/slide$num.png", img.pngBytes)

                // Fit image proportionally inside 16:9 canvas
                val scale = minOf(
                    slideCx.toDouble() / max(1, img.widthPx),
                    slideCy.toDouble() / max(1, img.heightPx),
                )
                val drawCx = (img.widthPx * scale).toLong()
                val drawCy = (img.heightPx * scale).toLong()
                val offX = (slideCx - drawCx) / 2L
                val offY = (slideCy - drawCy) / 2L

                putTextEntry(
                    zip,
                    "ppt/slides/_rels/slide$num.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
                        <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/slide$num.png"/>
                    </Relationships>""".trimIndent(),
                )
                putTextEntry(
                    zip,
                    "ppt/slides/slide$num.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                           xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                           xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                        <p:cSld>
                            <p:spTree>
                                <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                                <p:grpSpPr/>
                                <p:pic>
                                    <p:nvPicPr>
                                        <p:cNvPr id="2" name="SlideImage$num"/>
                                        <p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr>
                                        <p:nvPr/>
                                    </p:nvPicPr>
                                    <p:blipFill>
                                        <a:blip r:embed="rId2"/>
                                        <a:stretch><a:fillRect/></a:stretch>
                                    </p:blipFill>
                                    <p:spPr>
                                        <a:xfrm><a:off x="$offX" y="$offY"/><a:ext cx="$drawCx" cy="$drawCy"/></a:xfrm>
                                        <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                                    </p:spPr>
                                </p:pic>
                            </p:spTree>
                        </p:cSld>
                    </p:sld>""".trimIndent(),
                )
            }
        }
    }

    private fun putTextEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun putBytesEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }
}
