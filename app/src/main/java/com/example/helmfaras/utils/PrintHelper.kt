package com.example.helmfaras.utils

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

object PrintHelper {

    fun showPrintPreview(
        context: Context,
        header: TransactionHeader,
        items: List<TransactionItem>
    ) {
        val htmlContent = generateHtml(header, items)
        
        val dialogView = android.view.LayoutInflater.from(context).inflate(com.example.helmfaras.R.layout.dialog_receipt_preview, null)
        val webView = dialogView.findViewById<WebView>(com.example.helmfaras.R.id.wv_receipt_preview)
        val btnClose = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_close_preview)
        val btnPrint = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_print_now)

        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnClose.setOnClickListener { dialog.dismiss() }
        btnPrint.setOnClickListener {
            printReceipt(context, header, items)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun printReceipt(
        context: Context,
        header: TransactionHeader,
        items: List<TransactionItem>
    ) {
        val webView = WebView(context)
        val htmlContent = generateHtml(header, items)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = webView.createPrintDocumentAdapter("Struk_${header.id}")
                
                val printAttributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A8)
                    .setMinMargins(PrintAttributes.Margins(0,0,0,0))
                    .build()

                printManager.print("HelmFaras_Receipt_${header.id}", printAdapter, printAttributes)
            }
        }
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
    }

    private fun generateHtml(header: TransactionHeader, items: List<TransactionItem>): String {
        val nf = NumberFormat.getInstance(Locale("id", "ID"))
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val sdfTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val date = Date(header.dateTimestamp)

        val totalPay = header.cashAmount + header.qrisAmount
        val change = totalPay - header.totalAmount

        val itemsHtml = StringBuilder()
        items.forEach { item ->
            itemsHtml.append("""
                <div class="item">
                    <div class="item-name">${item.productNameSnapshot}</div>
                    <div class="item-details">
                        <span class="qty-price">${item.quantity} X ${nf.format(item.priceSnapshot)}</span>
                        <span class="item-total">${nf.format(item.priceSnapshot * item.quantity)}</span>
                    </div>
                </div>
            """.trimIndent())
        }

        return """
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
                @page {
                    margin: 0;
                }
                body {
                    font-family: 'Courier New', Courier, monospace;
                    font-size: 11px;
                    width: 52mm;
                    height: 74mm;
                    margin: 0;
                    padding: 2mm;
                    color: black;
                    box-sizing: border-box;
                    overflow: hidden;
                }
                .header {
                    text-align: center;
                    margin-bottom: 2px;
                }
                .store-name {
                    font-size: 12px;
                    font-weight: bold;
                    text-transform: uppercase;
                }
                .address {
                    font-size: 9px;
                    line-height: 1.1;
                }
                .divider {
                    border-top: 1px dashed black;
                    margin: 3px 0;
                    width: 100%;
                }
                .meta {
                    display: flex;
                    justify-content: space-between;
                    margin-bottom: 2px;
                    font-size: 9px;
                }
                .item {
                    margin-bottom: 3px;
                }
                .item-name {
                    font-weight: normal;
                }
                .item-details {
                    display: flex;
                    justify-content: space-between;
                }
                .totals-row {
                    display: flex;
                    justify-content: space-between;
                    margin: 1px 0;
                }
                .bold { font-weight: bold; }
                .footer {
                    text-align: center;
                    margin-top: 5px;
                    font-size: 9px;
                }
            </style>
            </head>
            <body>
                <div class="header">
                    <div class="store-name">GALLERY HELMET PAYAKUMBUH</div>
                    <div class="address" style="margin-top: 1px;">
                        Jalan Soekarno-Hatta, No. 163,<br>
                        Kel. Parit Rantang, Kec. Payakumbuh Barat
                    </div>
                </div>
                
                <div class="divider"></div>
                
                <div class="meta">
                    <div style="text-align: left;">
                        ${sdfDate.format(date)}<br>
                        ${sdfTime.format(date)}
                    </div>
                    <div style="text-align: right;">
                        Cashier : admin<br>
                        ID : #${header.id}
                    </div>
                </div>
                
                <div class="divider"></div>
                
                <div style="max-height: 30mm; overflow: hidden;">
                    ${itemsHtml.toString()}
                </div>
                
                <div class="divider"></div>
                
                <div class="totals-row">
                    <span>Subtotal</span>
                    <span>${nf.format(header.totalAmount)}</span>
                </div>
                
                <div class="totals-row bold" style="font-size: 16px; margin-top: 5px; margin-bottom: 5px;">
                    <span>TOTAL</span>
                    <span>${nf.format(header.totalAmount)}</span>
                </div>
                
                <div class="divider"></div>
                
                <div class="totals-row">
                    <span>Tunai (Cash)</span>
                    <span>${nf.format(header.cashAmount)}</span>
                </div>
                
                <div class="totals-row">
                    <span>QRIS / Transfer</span>
                    <span>${nf.format(header.qrisAmount)}</span>
                </div>
                
                <div class="divider"></div>
                
                <div class="footer">
                    Terima Kasih Atas Kunjungan Anda<br>
                    Barang Yang Sudah Dibeli<br>
                    Tidak Dapat Ditukar/Dikembalikan
                </div>
                
                <div class="spacer-bottom"></div>
            </body>
            </html>
        """.trimIndent()
    }
}
