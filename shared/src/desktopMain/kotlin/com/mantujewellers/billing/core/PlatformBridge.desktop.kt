package com.mantujewellers.billing.core

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.ui.theme.DarkMaroon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun InvoiceHtmlPreview(
    html: String,
    paperSize: PaperSize,
    modifier: Modifier
) {
    var pages by remember(html, paperSize) { mutableStateOf<List<ImageBitmap>?>(null) }
    var renderError by remember(html, paperSize) { mutableStateOf<String?>(null) }

    LaunchedEffect(html, paperSize) {
        pages = null
        renderError = null
        runCatching {
            withContext(Dispatchers.IO) {
                val bytes = DesktopHtmlPdfRenderer.renderHtmlToPdfBytes(html, paperSize)
                DesktopHtmlPdfRenderer.renderPdfPagesToBitmaps(bytes)
            }
        }.onSuccess {
            pages = it
        }.onFailure {
            renderError = it.message ?: "Preview render failed"
        }
    }

    Box(
        modifier = modifier.background(Color(0xFFEAE4DC)),
        contentAlignment = Alignment.Center
    ) {
        when {
            renderError != null -> Text("Preview error: $renderError", color = Color.Red)
            pages == null -> CircularProgressIndicator(color = DarkMaroon)
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(pages!!) { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = "Invoice Page",
                        modifier = Modifier.fillMaxWidth().wrapContentHeight(),
                        contentScale = ContentScale.FillWidth
                    )
                }
            }
        }
    }
}

@Composable
actual fun rememberBackupFilePicker(
    onContentLoaded: (String) -> Unit
): () -> Unit {
    return {
        val dialog = FileDialog(null as Frame?, "Select MantuJewellers JSON Backup", FileDialog.LOAD).apply {
            setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
            isVisible = true
        }
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) {
            val content = runCatching { File(dir, file).readText(Charsets.UTF_8) }.getOrNull()
            if (content != null) onContentLoaded(content)
        }
    }
}
