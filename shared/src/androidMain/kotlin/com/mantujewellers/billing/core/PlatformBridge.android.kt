package com.mantujewellers.billing.core

import android.app.Activity
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.mantujewellers.billing.printing.PaperSize
import java.lang.ref.WeakReference

object AndroidWebViewHolder {
    var currentWebView: WeakReference<WebView>? = null
    var currentActivity: WeakReference<Activity>? = null
}

@Composable
actual fun InvoiceHtmlPreview(
    html: String,
    paperSize: PaperSize,
    modifier: Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = WebViewClient()
                AndroidWebViewHolder.currentWebView = WeakReference(this)
            }
        },
        update = { wv ->
            AndroidWebViewHolder.currentWebView = WeakReference(wv)
            wv.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null)
        }
    )
}

@Composable
actual fun rememberBackupFilePicker(
    onContentLoaded: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (content != null) onContentLoaded(content)
        }
    }
    return { launcher.launch("application/json") }
}
