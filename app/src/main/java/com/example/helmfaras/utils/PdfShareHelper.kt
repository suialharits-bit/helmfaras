package com.example.helmfaras.utils

import android.content.Context
import android.content.Intent
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object PdfShareHelper {
    fun sharePdfFromWebView(context: Context, webView: WebView, fileName: String) {
        val printAdapter = webView.createPrintDocumentAdapter(fileName)
        val printAttributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val cacheDir = context.cacheDir
        val pdfFile = File(cacheDir, "$fileName.pdf")

        try {
            val pfd = ParcelFileDescriptor.open(
                pdfFile,
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            )

            val cancellationSignal = CancellationSignal()

            printAdapter.onLayout(
                null,
                printAttributes,
                cancellationSignal,
                object : android.print.PrintResultCallbackBridge.LayoutResultCallbackBridge() {
                    override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                        printAdapter.onWrite(
                            arrayOf(PageRange.ALL_PAGES),
                            pfd,
                            cancellationSignal,
                            object : android.print.PrintResultCallbackBridge.WriteResultCallbackBridge() {
                                override fun onWriteFinished(pages: Array<out PageRange>?) {
                                    try {
                                        pfd.close()
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                    sharePdfFile(context, pdfFile)
                                }

                                override fun onWriteFailed(error: CharSequence?) {
                                    try {
                                        pfd.close()
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                    Toast.makeText(context, "Gagal membuat PDF: $error", Toast.LENGTH_SHORT).show()
                                }

                                override fun onWriteCancelled() {
                                    try {
                                        pfd.close()
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                    Toast.makeText(context, "Pembuatan PDF dibatalkan", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    override fun onLayoutFailed(error: CharSequence?) {
                        try {
                            pfd.close()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        Toast.makeText(context, "Gagal menata halaman PDF: $error", Toast.LENGTH_SHORT).show()
                    }

                    override fun onLayoutCancelled() {
                        try {
                            pfd.close()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        Toast.makeText(context, "Penataan PDF dibatalkan", Toast.LENGTH_SHORT).show()
                    }
                },
                null
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membuka file PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sharePdfFile(context: Context, file: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan PDF melalui"))
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membagikan file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
