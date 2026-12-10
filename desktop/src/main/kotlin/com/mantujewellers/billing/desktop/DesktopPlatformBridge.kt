package com.mantujewellers.billing.desktop

import com.mantujewellers.billing.core.DesktopHtmlPdfRenderer
import com.mantujewellers.billing.core.PlatformBridge
import com.mantujewellers.billing.printing.PaperSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.InetAddress

class DesktopPlatformBridge(
    override val filesDir: File
) : PlatformBridge {

    init {
        filesDir.mkdirs()
    }

    override val deviceName: String
        get() = runCatching { "Windows (${InetAddress.getLocalHost().hostName})" }
            .getOrDefault("Windows PC")

    override suspend fun loadAssetText(assetName: String): String = withContext(Dispatchers.IO) {
        val stream = javaClass.classLoader.getResourceAsStream(assetName)
            ?: error("Bundled resource not found: $assetName")
        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    override suspend fun exportHtmlToPdf(html: String, paperSize: PaperSize, outFile: File): File =
        withContext(Dispatchers.IO) {
            DesktopHtmlPdfRenderer.exportHtmlToPdf(html, paperSize, outFile)
        }

    override suspend fun savePdfToPublicDownloads(sourcePdf: File, fileName: String): String =
        withContext(Dispatchers.IO) {
            val downloadsDir = File(System.getProperty("user.home"), "Downloads/MantuJewellers")
            downloadsDir.mkdirs()
            val dest = File(downloadsDir, fileName)
            sourcePdf.copyTo(dest, overwrite = true)
            dest.absolutePath
        }

    override fun shareOrOpenFile(file: File, title: String) {
        if (Desktop.isDesktopSupported() && file.exists()) {
            runCatching { Desktop.getDesktop().open(file) }
        }
    }

    override fun printInvoice(html: String, jobName: String, paperSize: PaperSize) {
        DesktopHtmlPdfRenderer.printHtml(html, jobName, paperSize)
    }
}
