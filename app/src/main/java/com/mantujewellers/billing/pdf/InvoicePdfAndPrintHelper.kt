package com.mantujewellers.billing.pdf

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.mantujewellers.billing.printing.PaperSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil

object InvoicePdfAndPrintHelper {

    fun printViaAndroidPrintManager(
        activity: Activity,
        webView: WebView,
        jobName: String,
        paperSize: PaperSize
    ) {
        Handler(Looper.getMainLooper()).post {
            val printManager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val adapter = webView.createPrintDocumentAdapter(jobName)
            val mediaSize = when (paperSize) {
                PaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
                PaperSize.A5 -> PrintAttributes.MediaSize.ISO_A5
                PaperSize.THERMAL_80MM -> PrintAttributes.MediaSize(
                    "THERMAL_80MM",
                    "80mm Thermal Roll",
                    3150, // 80mm in mils
                    11811 // 300mm roll segment
                )
            }
            val attributes = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attributes)
        }
    }

    suspend fun savePdfToDownloads(
        context: Context,
        sourcePdf: File,
        fileName: String
    ): String = withContext(Dispatchers.IO) {
        require(sourcePdf.exists()) { "PDF file not found" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MantuJewellers")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Downloads folder mein file nahi ban payi")
            resolver.openOutputStream(uri)?.use { out ->
                sourcePdf.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("PDF write failed")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/MantuJewellers/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "MantuJewellers"
            )
            downloadsDir.mkdirs()
            val dest = File(downloadsDir, fileName)
            sourcePdf.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
    }

    /**
     * Renders the exact HTML (the single source of truth) in a temporarily attached
     * software-layered WebView and writes a multi-page-capable PdfDocument to [outputFile].
     */
    suspend fun exportHtmlToPdf(
        context: Context,
        activity: Activity?,
        html: String,
        paperSize: PaperSize,
        outputFile: File
    ): File = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            var webView: WebView? = null
            var decorView: android.view.ViewGroup? = null
            var completed = false

            fun cleanup() {
                runCatching {
                    val wv = webView ?: return@runCatching
                    decorView?.removeView(wv)
                    wv.destroy()
                }
            }

            val timeoutRunnable = Runnable {
                if (!completed) {
                    completed = true
                    cleanup()
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("PDF render timeout"))
                    }
                }
            }
            mainHandler.postDelayed(timeoutRunnable, 12_000L)

            try {
                val (pageWidthPt, pageHeightPt) = when (paperSize) {
                    PaperSize.A4 -> 595 to 842
                    PaperSize.A5 -> 420 to 595
                    PaperSize.THERMAL_80MM -> 227 to 800
                }
                val hostContext: Context = activity ?: context
                val wv = WebView(hostContext).apply {
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    visibility = View.INVISIBLE
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = true
                    settings.useWideViewPort = false
                    settings.loadWithOverviewMode = false
                    setInitialScale(100)
                }
                webView = wv

                if (activity != null) {
                    val root = activity.window?.decorView as? android.view.ViewGroup
                    if (root != null) {
                        decorView = root
                        root.addView(
                            wv,
                            android.view.ViewGroup.LayoutParams(pageWidthPt, pageHeightPt)
                        )
                    }
                }

                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.postDelayed({
                            if (completed) return@postDelayed
                            completed = true
                            mainHandler.removeCallbacks(timeoutRunnable)
                            try {
                                val widthSpec = View.MeasureSpec.makeMeasureSpec(
                                    pageWidthPt,
                                    View.MeasureSpec.EXACTLY
                                )
                                val heightSpec = View.MeasureSpec.makeMeasureSpec(
                                    0,
                                    View.MeasureSpec.UNSPECIFIED
                                )
                                view.measure(widthSpec, heightSpec)
                                val contentHeight = view.measuredHeight.coerceAtLeast(pageHeightPt)
                                view.layout(0, 0, pageWidthPt, contentHeight)

                                val effectivePageHeight = if (paperSize == PaperSize.THERMAL_80MM) {
                                    contentHeight
                                } else {
                                    pageHeightPt
                                }
                                val totalPages = ceil(contentHeight.toDouble() / effectivePageHeight.toDouble())
                                    .toInt()
                                    .coerceAtLeast(1)

                                val pdfDocument = PdfDocument()
                                for (pageIndex in 0 until totalPages) {
                                    val pageInfo = PdfDocument.PageInfo.Builder(
                                        pageWidthPt,
                                        effectivePageHeight,
                                        pageIndex + 1
                                    ).create()
                                    val page = pdfDocument.startPage(pageInfo)
                                    val canvas = page.canvas
                                    canvas.save()
                                    canvas.translate(0f, -(pageIndex * effectivePageHeight).toFloat())
                                    view.draw(canvas)
                                    canvas.restore()
                                    pdfDocument.finishPage(page)
                                }

                                outputFile.parentFile?.mkdirs()
                                FileOutputStream(outputFile).use { fos ->
                                    pdfDocument.writeTo(fos)
                                }
                                pdfDocument.close()
                                cleanup()
                                if (cont.isActive) cont.resume(outputFile)
                            } catch (t: Throwable) {
                                cleanup()
                                if (cont.isActive) cont.resumeWithException(t)
                            }
                        }, 300L)
                    }
                }

                wv.loadDataWithBaseURL(
                    "file:///android_asset/",
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
            } catch (t: Throwable) {
                if (!completed) {
                    completed = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    cleanup()
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }
        }
    }

    fun shareFile(context: Context, activity: Activity?, file: File, title: String, mimeType: String = "*/*") {
        require(file.exists() && file.length() > 0L) { "PDF file taiyar nahi hui" }
        val launchContext: Context = activity ?: context
        val uri = FileProvider.getUriForFile(
            launchContext,
            "${launchContext.packageName}.fileprovider",
            file
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title — MANTU JEWELLERS")
            clipData = android.content.ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(baseIntent, title).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (activity == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        launchContext.startActivity(chooser)
    }

    fun sharePdfFile(context: Context, activity: Activity?, pdfFile: File, title: String) {
        shareFile(context, activity, pdfFile, title, "application/pdf")
    }

    fun shareCsvFile(context: Context, activity: Activity?, csvFile: File, title: String) {
        shareFile(context, activity, csvFile, title, "text/csv")
    }

    fun shareExcelFile(context: Context, activity: Activity?, excelFile: File, title: String) {
        shareFile(context, activity, excelFile, title, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    }
}
