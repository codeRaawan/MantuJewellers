package com.mantujewellers.billing.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.sync.BillUpdateEvent
import java.io.File

interface PlatformBridge {
    val filesDir: File
    val deviceName: String
    suspend fun loadAssetText(assetName: String): String
    suspend fun exportHtmlToPdf(html: String, paperSize: PaperSize, outFile: File): File
    suspend fun savePdfToPublicDownloads(sourcePdf: File, fileName: String): String
    fun shareOrOpenFile(file: File, title: String)
    fun printInvoice(html: String, jobName: String, paperSize: PaperSize)
    fun showBillUpdateNotification(event: BillUpdateEvent) {}
}

@Composable
expect fun InvoiceHtmlPreview(
    html: String,
    paperSize: PaperSize,
    modifier: Modifier = Modifier
)

@Composable
expect fun rememberBackupFilePicker(
    onContentLoaded: (String) -> Unit
): () -> Unit
