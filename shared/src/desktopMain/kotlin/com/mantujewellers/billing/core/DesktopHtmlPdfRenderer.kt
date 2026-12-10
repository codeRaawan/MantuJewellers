package com.mantujewellers.billing.core

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.mantujewellers.billing.printing.PaperSize
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.PageSizeUnits
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.printing.PDFPageable
import org.apache.pdfbox.rendering.PDFRenderer
import org.jsoup.Jsoup
import org.jsoup.helper.W3CDom
import java.awt.print.PrinterJob
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

object DesktopHtmlPdfRenderer {

    private val tempDevanagariFont: File? by lazy {
        val stream = DesktopHtmlPdfRenderer::class.java.classLoader
            .getResourceAsStream("fonts/NotoSansDevanagari.ttf") ?: return@lazy null
        File.createTempFile("mj_devanagari", ".ttf").apply {
            deleteOnExit()
            outputStream().use { out -> stream.use { it.copyTo(out) } }
        }
    }

    private const val OPENHTML_COMPAT_CSS = """
        <style id="mj-openhtml-compat">
          .header-band {
            background-color: #4A0E18 !important;
          }
          .cancelled-watermark {
            position: absolute !important;
            top: 230px !important;
            left: 110px !important;
            transform: rotate(-28deg) !important;
          }
          body.paper-a5 .cancelled-watermark {
            top: 170px !important;
            left: 65px !important;
          }
          body.paper-thermal .cancelled-watermark {
            top: 130px !important;
            left: 24px !important;
          }
          body.paper-thermal .header-band {
            background-color: #FFFFFF !important;
          }
          .meta-band {
            display: table !important;
            width: 100% !important;
            padding: 0 !important;
            table-layout: fixed;
          }
          .meta-col-left {
            display: table-cell !important;
            width: 44% !important;
            padding: 10px 8px 10px 14px !important;
            vertical-align: top !important;
            text-align: left !important;
          }
          .meta-col-right {
            display: table-cell !important;
            width: 56% !important;
            padding: 10px 14px 10px 8px !important;
            vertical-align: top !important;
            text-align: right !important;
          }
          body.paper-thermal .meta-band {
            display: block !important;
            padding: 6px 4px !important;
          }
          body.paper-thermal .meta-col-left,
          body.paper-thermal .meta-col-right {
            display: block !important;
            width: 100% !important;
            padding: 0 !important;
            text-align: left !important;
          }
          .totals-section {
            display: block !important;
            width: 100% !important;
          }
          .totals-box {
            margin-left: auto !important;
            margin-right: 0 !important;
          }
          .totals-row {
            display: table !important;
            width: 100% !important;
            padding: 0 !important;
            table-layout: fixed;
          }
          .totals-row > span:first-child {
            display: table-cell !important;
            padding: 4px 6px 4px 10px !important;
            text-align: left !important;
            vertical-align: middle !important;
          }
          .totals-row > span:last-child {
            display: table-cell !important;
            padding: 4px 10px 4px 6px !important;
            text-align: right !important;
            vertical-align: middle !important;
          }
          .totals-row.gst-group {
            display: block !important;
            width: 100% !important;
            padding: 4px 10px !important;
          }
          .gst-subline {
            display: table !important;
            width: 100% !important;
            padding: 0 !important;
            table-layout: fixed;
          }
          .gst-subline > span:first-child {
            display: table-cell !important;
            text-align: left !important;
          }
          .gst-subline > span:last-child {
            display: table-cell !important;
            text-align: right !important;
          }
          .grand-total-panel {
            display: table !important;
            width: 100% !important;
            padding: 0 !important;
            table-layout: fixed;
          }
          .grand-total-label {
            display: table-cell !important;
            padding: 9px 6px 9px 10px !important;
            text-align: left !important;
            vertical-align: middle !important;
          }
          .grand-total-value {
            display: table-cell !important;
            padding: 9px 10px 9px 6px !important;
            text-align: right !important;
            vertical-align: middle !important;
          }
          .footer-band {
            display: table !important;
            width: 100% !important;
            padding: 0 !important;
            table-layout: fixed;
          }
          .footer-left {
            display: table-cell !important;
            width: 50% !important;
            padding: 16px 8px 14px 14px !important;
            text-align: left !important;
            vertical-align: bottom !important;
          }
          .footer-right {
            display: table-cell !important;
            width: 50% !important;
            padding: 16px 14px 14px 8px !important;
            text-align: right !important;
            vertical-align: bottom !important;
          }
          body.paper-thermal .footer-band {
            display: block !important;
            padding: 8px 4px !important;
          }
          body.paper-thermal .footer-left,
          body.paper-thermal .footer-right {
            display: block !important;
            width: 100% !important;
            padding: 0 !important;
            text-align: left !important;
          }
        </style>
    """

    fun renderHtmlToPdfBytes(html: String, paperSize: PaperSize): ByteArray {
        val cleanedHtml = html
            .replace("file:///android_asset/", "")
            .replace("</head>", "$OPENHTML_COMPAT_CSS</head>")

        val jsoupDoc = Jsoup.parse(cleanedHtml)
        jsoupDoc.outputSettings().syntax(org.jsoup.nodes.Document.OutputSettings.Syntax.xml)
        val w3cDoc = W3CDom().fromJsoup(jsoupDoc)

        val baos = ByteArrayOutputStream()
        val builder = PdfRendererBuilder()
        builder.useFastMode()
        when (paperSize) {
            PaperSize.A4 -> builder.useDefaultPageSize(210f, 297f, PageSizeUnits.MM)
            PaperSize.A5 -> builder.useDefaultPageSize(148f, 210f, PageSizeUnits.MM)
            PaperSize.THERMAL_80MM -> builder.useDefaultPageSize(80f, 297f, PageSizeUnits.MM)
        }

        // Register bundled Devanagari font (also supports ₹ glyph)
        tempDevanagariFont?.let { fontFile ->
            builder.useFont(fontFile, "NotoSansDevanagari", 400, FontStyle.NORMAL, true)
            builder.useFont(fontFile, "NotoSansDevanagari", 700, FontStyle.NORMAL, true)
            builder.useFont(fontFile, "Playfair Display", 700, FontStyle.NORMAL, true)
            builder.useFont(fontFile, "Georgia", 400, FontStyle.NORMAL, true)
            builder.useFont(fontFile, "Georgia", 400, FontStyle.ITALIC, true)
        }

        // Register Windows system fonts for crisp UI & Rupee symbol rendering
        val winFonts = File("C:\\Windows\\Fonts")
        val fontMappings = listOf(
            Triple("segoeui.ttf", "Segoe UI", 400 to FontStyle.NORMAL),
            Triple("segoeuib.ttf", "Segoe UI", 700 to FontStyle.NORMAL),
            Triple("arial.ttf", "Arial", 400 to FontStyle.NORMAL),
            Triple("arialbd.ttf", "Arial", 700 to FontStyle.NORMAL),
            Triple("georgia.ttf", "Georgia", 400 to FontStyle.NORMAL),
            Triple("georgiab.ttf", "Georgia", 700 to FontStyle.NORMAL),
            Triple("georgiai.ttf", "Georgia", 400 to FontStyle.ITALIC),
            Triple("times.ttf", "Times New Roman", 400 to FontStyle.NORMAL),
            Triple("timesbd.ttf", "Times New Roman", 700 to FontStyle.NORMAL),
            Triple("timesi.ttf", "Times New Roman", 400 to FontStyle.ITALIC)
        )
        for ((fileName, family, weightStyle) in fontMappings) {
            val f = File(winFonts, fileName)
            if (f.exists()) {
                builder.useFont(f, family, weightStyle.first, weightStyle.second, true)
            }
        }

        builder.withW3cDocument(w3cDoc, null)
        builder.toStream(baos)
        builder.run()
        return baos.toByteArray()
    }

    fun exportHtmlToPdf(html: String, paperSize: PaperSize, outFile: File): File {
        outFile.parentFile?.mkdirs()
        val bytes = renderHtmlToPdfBytes(html, paperSize)
        outFile.writeBytes(bytes)
        return outFile
    }

    fun renderPdfPagesToBitmaps(pdfBytes: ByteArray): List<ImageBitmap> {
        PDDocument.load(pdfBytes).use { doc ->
            val renderer = PDFRenderer(doc)
            return (0 until doc.numberOfPages).map { pageIndex ->
                val buffered = renderer.renderImageWithDPI(pageIndex, 144f)
                val pngOut = ByteArrayOutputStream()
                ImageIO.write(buffered, "PNG", pngOut)
                org.jetbrains.skia.Image.makeFromEncoded(pngOut.toByteArray()).toComposeImageBitmap()
            }
        }
    }

    fun printHtml(html: String, jobName: String, paperSize: PaperSize) {
        val bytes = renderHtmlToPdfBytes(html, paperSize)
        PDDocument.load(bytes).use { doc ->
            val job = PrinterJob.getPrinterJob()
            job.jobName = jobName
            job.setPageable(PDFPageable(doc))
            if (job.printDialog()) {
                job.print()
            }
        }
    }
}
