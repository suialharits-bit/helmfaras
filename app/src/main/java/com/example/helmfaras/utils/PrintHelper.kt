package com.example.helmfaras.utils

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.util.Log
import android.content.SharedPreferences
import android.widget.Toast
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

object PrintHelper {
    private const val PREFS_NAME = "printer_prefs"
    private const val KEY_PRINTER_ADDRESS = "printer_address"
    private var activeWebView: WebView? = null

    private fun getOldProductSummaryFromNotes(notes: String?): String? {
        if (notes == null) return null
        val index = notes.indexOf(" — ")
        if (index == -1) return null
        val afterDash = notes.substring(index + 3)
        val kembalianIndex = afterDash.indexOf(" (Kembalian: ")
        return if (kembalianIndex != -1) {
            afterDash.substring(0, kembalianIndex)
        } else {
            afterDash
        }
    }

    private fun wordWrap(text: String, limit: Int = 32): List<String> {
        if (text.length <= limit) return listOf(text)
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()

        for (word in words) {
            if (word.isEmpty()) continue
            if (currentLine.isEmpty()) {
                currentLine.append(word)
            } else if (currentLine.length + 1 + word.length <= limit) {
                currentLine.append(" ").append(word)
            } else {
                lines.add(currentLine.toString())
                currentLine = StringBuilder(word)
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine.toString())
        }
        return lines
    }

    private fun getOriginalHeader(context: Context, id: Int): TransactionHeader? = runBlocking {
        try {
            AppDatabase.getDatabase(context).transactionDao().getHeaderById(id)
        } catch (e: Exception) {
            null
        }
    }

    private fun getDailySequence(context: Context, id: Int, timestamp: Long): Int = runBlocking {
        try {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = timestamp
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            val startOfDay = cal.timeInMillis

            cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
            cal.set(java.util.Calendar.MINUTE, 59)
            cal.set(java.util.Calendar.SECOND, 59)
            cal.set(java.util.Calendar.MILLISECOND, 999)
            val endOfDay = cal.timeInMillis

            val db = AppDatabase.getDatabase(context)
            val count = db.transactionDao().getDailySequenceCount(startOfDay, endOfDay, id)
            if (count > 0) count else 1
        } catch (e: Exception) {
            1
        }
    }

    private fun formatTransactionId(context: Context, id: Int, timestamp: Long): String {
        val sdfDatePrefix = SimpleDateFormat("yyMMdd", Locale.getDefault())
        val datePrefix = sdfDatePrefix.format(Date(timestamp))
        val sequence = getDailySequence(context, id, timestamp)
        return "$datePrefix-$sequence"
    }

    private fun formatOriginalId(context: Context, originalId: Int): String {
        val origHeader = getOriginalHeader(context, originalId)
        return if (origHeader != null) {
            formatTransactionId(context, originalId, origHeader.dateTimestamp)
        } else {
            val sdfDatePrefix = SimpleDateFormat("yyMMdd", Locale.getDefault())
            val datePrefix = sdfDatePrefix.format(Date())
            "$datePrefix-$originalId"
        }
    }

    fun printDirect(
        context: Context,
        header: TransactionHeader,
        items: List<TransactionItem>,
        printCount: Int = 1
    ) {
        val address = getPrinterAddress(context)
        if (address != null && BluetoothPrintHelper.isPermissionGranted(context)) {
            printToBluetooth(context, header, items, printCount)
        } else {
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            for (i in 0 until printCount) {
                handler.postDelayed({
                    printReceipt(context, header, items)
                }, i * 5000L) // Default 5 seconds delay between prints
            }
        }
    }

    fun showPrintPreview(
        context: Context,
        header: TransactionHeader,
        items: List<TransactionItem>
    ) {
        val htmlContent = generateHtml(context, header, items)
        
        val dialogView = android.view.LayoutInflater.from(context).inflate(com.example.helmfaras.R.layout.dialog_receipt_preview, null)
        val webView = dialogView.findViewById<WebView>(com.example.helmfaras.R.id.wv_receipt_preview)
        val btnClose = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_close_preview)
        val btnPrint = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_print_now)
        val btnBluetooth = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_print_bluetooth) ?: null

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
        
        btnBluetooth?.setOnClickListener {
            printToBluetooth(context, header, items)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun getPrinterAddress(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PRINTER_ADDRESS, null)
    }

    fun setPrinterAddress(context: Context, address: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PRINTER_ADDRESS, address).apply()
    }

    fun openPrinterSettings(context: Context) {
        if (!BluetoothPrintHelper.isPermissionGranted(context)) {
            Toast.makeText(context, "Izin Bluetooth diperlukan", Toast.LENGTH_SHORT).show()
            // We should ideally request permissions here, but for now we assume they are handled in Fragment
            return
        }

        val dialogView = android.view.LayoutInflater.from(context).inflate(com.example.helmfaras.R.layout.dialog_printer_settings, null)
        val rvList = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(com.example.helmfaras.R.id.rv_printer_list)
        val tvEmpty = dialogView.findViewById<android.widget.TextView>(com.example.helmfaras.R.id.tv_empty_printer)
        val btnClose = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_close_settings)
        val btnTest = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_test_print)

        val devices = BluetoothPrintHelper.getPairedDevices(context)
        if (devices.isEmpty()) {
            tvEmpty.visibility = android.view.View.VISIBLE
            rvList.visibility = android.view.View.GONE
        } else {
            tvEmpty.visibility = android.view.View.GONE
            rvList.visibility = android.view.View.VISIBLE
            
            rvList.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(context)
            val currentAddress = getPrinterAddress(context)
            
            rvList.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): androidx.recyclerview.widget.RecyclerView.ViewHolder {
                    val view = android.view.LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false)
                    return object : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {}
                }

                override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) {
                    val device = devices[position]
                    val tv1 = holder.itemView.findViewById<android.widget.TextView>(android.R.id.text1)
                    val tv2 = holder.itemView.findViewById<android.widget.TextView>(android.R.id.text2)
                    
                    @android.annotation.SuppressLint("MissingPermission")
                    tv1.text = device.name ?: "Unknown Device"
                    tv2.text = device.address
                    
                    if (device.address == currentAddress) {
                        tv1.setTextColor(android.graphics.Color.BLUE)
                        tv1.text = "${tv1.text} (Terpilih)"
                    } else {
                        tv1.setTextColor(android.graphics.Color.BLACK)
                    }
                    
                    holder.itemView.setOnClickListener {
                        setPrinterAddress(context, device.address)
                        notifyDataSetChanged()
                        Toast.makeText(context, "Printer terpilih: ${tv1.text}", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun getItemCount(): Int = devices.size
            }
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnTest.setOnClickListener {
            val address = getPrinterAddress(context)
            if (address == null) {
                Toast.makeText(context, "Pilih printer terlebih dahulu", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Menghubungkan ke printer...", Toast.LENGTH_SHORT).show()
                Thread {
                    if (BluetoothPrintHelper.connect(context, address)) {
                        try {
                            BluetoothPrintHelper.resetPrinter()
                            BluetoothPrintHelper.setAlignCenter()
                            BluetoothPrintHelper.setBold(true)
                            BluetoothPrintHelper.printText("TEST PRINT\n")
                            BluetoothPrintHelper.printText("GALLERY HELMET\n")
                            BluetoothPrintHelper.setBold(false)
                            BluetoothPrintHelper.printText("Bluetooth Printer OK\n")
                            BluetoothPrintHelper.printNewLine()
                            BluetoothPrintHelper.printNewLine()
                            (context as? android.app.Activity)?.runOnUiThread {
                                Toast.makeText(context, "Test print terkirim", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Log.e("PrintHelper", "Error during test print", e)
                        } finally {
                            BluetoothPrintHelper.disconnect()
                        }
                    } else {
                        (context as? android.app.Activity)?.runOnUiThread {
                            Toast.makeText(context, "Gagal menyambung ke printer", Toast.LENGTH_SHORT).show()
                        }
                    }
                }.start()
            }
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun printToBluetooth(context: Context, header: TransactionHeader, items: List<TransactionItem>, printCount: Int = 1) {
        val address = getPrinterAddress(context)
        if (address == null) {
            Toast.makeText(context, "Printer belum diatur. Silakan atur di ikon printer.", Toast.LENGTH_LONG).show()
            openPrinterSettings(context)
            return
        }

        // Run in background thread to avoid UI freeze
        Thread {
            if (BluetoothPrintHelper.connect(context, address)) {
                try {
                    val nf = NumberFormat.getInstance(Locale.Builder().setLanguage("id").setRegion("ID").build())
                    val sdfDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    val sdfTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    val date = Date(header.dateTimestamp)

                    for (p in 1..printCount) {
                        BluetoothPrintHelper.resetPrinter()
                        
                        // Header
                        BluetoothPrintHelper.setAlignCenter()
                        BluetoothPrintHelper.setBold(true)
                        BluetoothPrintHelper.setFontSize(1)
                        BluetoothPrintHelper.printText("GALLERY HELMET\n")
                        BluetoothPrintHelper.printText("PAYAKUMBUH\n")
                        BluetoothPrintHelper.setBold(false)
                        BluetoothPrintHelper.setFontSize(0)
                        wordWrap("Jl. Soekarno-Hatta No. 163, Parit Rantang", 32).forEach { line ->
                            BluetoothPrintHelper.printText("$line\n")
                        }
                        
                        BluetoothPrintHelper.printLineSeparator()
                        
                        // Meta
                        BluetoothPrintHelper.setAlignLeft()
                        BluetoothPrintHelper.printText("Tgl: ${sdfDate.format(date)} ${sdfTime.format(date)}\n")
                        val formattedId = formatTransactionId(context, header.id, header.dateTimestamp)
                        val metaLine = "ID : $formattedId | Kasir: ${header.cashierName}"
                        wordWrap(metaLine, 32).forEach { line ->
                            BluetoothPrintHelper.printText("$line\n")
                        }
                        if (header.isExchange && header.originalTransactionId != 0) {
                            val formattedOrigId = formatOriginalId(context, header.originalTransactionId)
                            BluetoothPrintHelper.printText("Tukar dari: $formattedOrigId\n")
                        }
                        
                        // Show old items returned
                        val oldSummary = getOldProductSummaryFromNotes(header.notes)
                        if (header.isExchange && !oldSummary.isNullOrEmpty()) {
                            BluetoothPrintHelper.printLineSeparator()
                            BluetoothPrintHelper.setAlignLeft()
                            BluetoothPrintHelper.setBold(true)
                            BluetoothPrintHelper.printText("Barang yang Ditukar:\n")
                            BluetoothPrintHelper.setBold(false)
                            oldSummary.split(", ").forEach { item ->
                                wordWrap(item, 30).forEach { line ->
                                    BluetoothPrintHelper.printText("- $line\n")
                                }
                            }
                        }

                        if (header.isExchange) {
                            BluetoothPrintHelper.printLineSeparator()
                            BluetoothPrintHelper.setAlignLeft()
                            BluetoothPrintHelper.setBold(true)
                            BluetoothPrintHelper.printText("Produk Pengganti:\n")
                            BluetoothPrintHelper.setBold(false)
                        } else {
                            BluetoothPrintHelper.printLineSeparator()
                        }
                        
                        // Items
                        items.forEach { item ->
                            BluetoothPrintHelper.setAlignLeft()
                            val displayName = if (item.variantSnapshot.isNotEmpty()) {
                                "${item.productNameSnapshot} (${item.variantSnapshot})"
                            } else {
                                item.productNameSnapshot
                            }
                            wordWrap(displayName, 32).forEach { line ->
                                BluetoothPrintHelper.printText("$line\n")
                            }
                            
                            val itemNotes = item.notes
                            if (!itemNotes.isNullOrEmpty()) {
                                BluetoothPrintHelper.printText(" * Catatan: $itemNotes\n")
                            }
                            
                            val qtyPrice = "${item.quantity} x ${nf.format(item.priceSnapshot)}"
                            val total = nf.format(item.priceSnapshot * item.quantity)
                            
                            // Simple padding for right align total
                            val spaces = 32 - qtyPrice.length - total.length
                            val padding = if (spaces > 0) " ".repeat(spaces) else " "
                            
                            BluetoothPrintHelper.printText("$qtyPrice$padding$total\n")
                        }
                        
                        BluetoothPrintHelper.printLineSeparator()
                        
                        // Totals
                        val itemsSum = items.sumOf { it.priceSnapshot * it.quantity }
                        if (header.isExchange) {
                            val oldTotal = itemsSum - header.totalAmount
                            
                            val subLabel = "Total Produk Baru"
                            val subVal = nf.format(itemsSum)
                            val sSpaces = 32 - subLabel.length - subVal.length
                            val sPadding = if (sSpaces > 0) " ".repeat(sSpaces) else " "
                            BluetoothPrintHelper.printText("$subLabel$sPadding$subVal\n")
                            
                            val oldLabel = "Nilai Barang Lama"
                            val oldVal = "-${nf.format(oldTotal)}"
                            val oSpaces = 32 - oldLabel.length - oldVal.length
                            val oPadding = if (oSpaces > 0) " ".repeat(oSpaces) else " "
                            BluetoothPrintHelper.printText("$oldLabel$oPadding$oldVal\n")
                            
                            BluetoothPrintHelper.printLineSeparator()
                            
                            val totalLabel = if (header.totalAmount >= 0) "TOTAL SISA BAYAR" else "TOTAL KEMBALIAN"
                            val totalVal = nf.format(java.lang.Math.abs(header.totalAmount))
                            val tSpaces = 32 - totalLabel.length - totalVal.length
                            val tPadding = if (tSpaces > 0) " ".repeat(tSpaces) else " "
                            
                            BluetoothPrintHelper.setBold(true)
                            BluetoothPrintHelper.printText("$totalLabel$tPadding$totalVal\n")
                            BluetoothPrintHelper.setBold(false)
                        } else {
                            if (itemsSum != header.totalAmount) {
                                val subLabel = "Subtotal"
                                val subVal = nf.format(itemsSum)
                                val sSpaces = 32 - subLabel.length - subVal.length
                                val sPadding = if (sSpaces > 0) " ".repeat(sSpaces) else " "
                                BluetoothPrintHelper.printText("$subLabel$sPadding$subVal\n")
                                
                                val diff = java.lang.Math.abs(itemsSum - header.totalAmount)
                                val sign = if (header.totalAmount < itemsSum) "-" else "+"
                                val label = if (header.totalAmount < itemsSum) "Diskon" else "Penyesuaian"
                                val formattedDiff = "$sign${nf.format(diff)}"
                                val dSpaces = 32 - label.length - formattedDiff.length
                                val dPadding = if (dSpaces > 0) " ".repeat(dSpaces) else " "
                                BluetoothPrintHelper.printText("$label$dPadding$formattedDiff\n")
                            }
                            
                            val totalLabel = "TOTAL"
                            val totalVal = nf.format(header.totalAmount)
                            val tSpaces = 32 - totalLabel.length - totalVal.length
                            val tPadding = if (tSpaces > 0) " ".repeat(tSpaces) else " "
                            
                            BluetoothPrintHelper.setBold(true)
                            BluetoothPrintHelper.printText("$totalLabel$tPadding$totalVal\n")
                            BluetoothPrintHelper.setBold(false)
                        }
                        
                        // Payments
                        if (header.isExchange) {
                            if (header.totalAmount > 0) {
                                val pL = header.paymentMethod
                                val pV = nf.format(if(header.paymentMethod == "Cash") header.cashAmount else header.qrisAmount)
                                val pS = 32 - pL.length - pV.length
                                BluetoothPrintHelper.printText("$pL${" ".repeat(if(pS>0) pS else 1)}$pV\n")
                            } else if (header.totalAmount < 0) {
                                val refundLabel = "Kembalian (Tunai)"
                                val refundVal = nf.format(java.lang.Math.abs(header.totalAmount))
                                val rS = 32 - refundLabel.length - refundVal.length
                                BluetoothPrintHelper.printText("$refundLabel${" ".repeat(if(rS>0) rS else 1)}$refundVal\n")
                            } else {
                                val statusLabel = "Status"
                                val statusVal = "TUKAR SEPADAN"
                                val stS = 32 - statusLabel.length - statusVal.length
                                BluetoothPrintHelper.printText("$statusLabel${" ".repeat(if(stS>0) stS else 1)}$statusVal\n")
                            }
                        } else {
                            if (header.paymentMethod.startsWith("DP")) {
                                val dpLabel = "DP Paid"
                                val dpVal = nf.format(header.dpAmount)
                                val dpS = 32 - dpLabel.length - dpVal.length
                                BluetoothPrintHelper.printText("$dpLabel${" ".repeat(if(dpS>0) dpS else 1)}$dpVal\n")
                                
                                val sisaLabel = "SISA"
                                val sisaVal = nf.format(header.totalAmount - header.dpAmount)
                                val sisaS = 32 - sisaLabel.length - sisaVal.length
                                BluetoothPrintHelper.printText("$sisaLabel${" ".repeat(if(sisaS>0) sisaS else 1)}$sisaVal\n")
                            } else if (header.paymentMethod == "Mix") {
                                val cL = "Tunai"
                                val cV = nf.format(header.cashAmount)
                                val cS = 32 - cL.length - cV.length
                                BluetoothPrintHelper.printText("$cL${" ".repeat(if(cS>0) cS else 1)}$cV\n")
                                
                                val qL = "QRIS"
                                val qV = nf.format(header.qrisAmount)
                                val qS = 32 - qL.length - qV.length
                                BluetoothPrintHelper.printText("$qL${" ".repeat(if(qS>0) qS else 1)}$qV\n")
                            } else {
                                val pL = header.paymentMethod
                                val pV = nf.format(if(header.paymentMethod == "Cash") header.cashAmount else header.qrisAmount)
                                val pS = 32 - pL.length - pV.length
                                BluetoothPrintHelper.printText("$pL${" ".repeat(if(pS>0) pS else 1)}$pV\n")
                            }
                        }
                        
                        BluetoothPrintHelper.printLineSeparator()
                        
                        // Footer
                        BluetoothPrintHelper.setAlignCenter()
                        BluetoothPrintHelper.printText("Terima Kasih\n")
                        wordWrap("Barang tidak dapat ditukar/dikembalikan", 32).forEach { line ->
                            BluetoothPrintHelper.printText("$line\n")
                        }
                        
                        BluetoothPrintHelper.printNewLine()
                        BluetoothPrintHelper.printNewLine()
                        
                        // Feed/Cut space if printing multiple copies
                        if (p < printCount) {
                            BluetoothPrintHelper.printNewLine()
                            BluetoothPrintHelper.printNewLine()
                            try {
                                Thread.sleep(5000L) // Delay 5 seconds between copies
                            } catch (e: InterruptedException) {
                                Log.e("PrintHelper", "Delay interrupted", e)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("PrintHelper", "Error during bluetooth print", e)
                } finally {
                    BluetoothPrintHelper.disconnect()
                }
            } else {
                (context as? android.app.Activity)?.runOnUiThread {
                    Toast.makeText(context, "Gagal menyambung ke printer. Pastikan printer menyala.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun printReceipt(
        context: Context,
        header: TransactionHeader,
        items: List<TransactionItem>
    ) {
        Toast.makeText(context, "Menyiapkan cetak struk...", Toast.LENGTH_SHORT).show()
        val webView = WebView(context)
        activeWebView = webView // Keep a strong reference to prevent GC during printing

        val htmlContent = generateHtml(context, header, items)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = webView.createPrintDocumentAdapter("Struk_${header.id}")
                
                val printAttributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A8)
                    .setMinMargins(PrintAttributes.Margins(0,0,0,0))
                    .build()

                printManager.print("GalleryHelmetPayakumbuh_Receipt_${header.id}", printAdapter, printAttributes)
            }
        }
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
    }

    private fun generateHtml(context: Context, header: TransactionHeader, items: List<TransactionItem>): String {
        val nf = NumberFormat.getInstance(Locale.Builder().setLanguage("id").setRegion("ID").build())
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val sdfTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val date = Date(header.dateTimestamp)

        val totalPay = header.cashAmount + header.qrisAmount
        val change = totalPay - header.totalAmount
        val itemsSum = items.sumOf { it.priceSnapshot * it.quantity }

        val itemsHtml = StringBuilder()
        items.forEach { item ->
            val noteHtml = if (!item.notes.isNullOrEmpty()) {
                "<div class=\"item-notes\" style=\"font-size: 9px; font-style: italic; color: #555;\">Catatan: ${item.notes}</div>"
            } else ""
            val displayName = if (item.variantSnapshot.isNotEmpty()) {
                "${item.productNameSnapshot} (${item.variantSnapshot})"
            } else {
                item.productNameSnapshot
            }
            itemsHtml.append("""
                <div class="item">
                    <div class="item-name">$displayName</div>
                    <div class="item-details">
                        <span class="qty-price">${item.quantity} X ${nf.format(item.priceSnapshot)}</span>
                        <span class="item-total">${nf.format(item.priceSnapshot * item.quantity)}</span>
                    </div>
                    $noteHtml
                </div>
            """.trimIndent())
        }

        val oldSummary = getOldProductSummaryFromNotes(header.notes)
        val oldSummaryHtml = if (header.isExchange && !oldSummary.isNullOrEmpty()) {
            val bulletPoints = oldSummary.split(", ").joinToString("") { "<li style=\"margin-bottom: 2px;\">$it</li>" }
            """
            <div class="divider"></div>
            <div style="font-size: 9px; margin: 4px 0;">
                <div class="bold" style="text-transform: uppercase; font-size: 9px; margin-bottom: 2px;">Barang yang Ditukar:</div>
                <ul style="margin: 0; padding-left: 12px; list-style-type: square;">
                    $bulletPoints
                </ul>
            </div>
            """.trimIndent()
        } else ""

        val totalsHtml = if (header.isExchange) {
            val oldTotal = itemsSum - header.totalAmount
            """
            <div class="totals-row"><span>Total Produk Baru</span><span>${nf.format(itemsSum)}</span></div>
            <div class="totals-row"><span>Nilai Barang Lama</span><span>-${nf.format(oldTotal)}</span></div>
            """.trimIndent()
        } else {
            if (itemsSum != header.totalAmount) {
                val diff = java.lang.Math.abs(itemsSum - header.totalAmount)
                val sign = if (header.totalAmount < itemsSum) "-" else "+"
                val label = if (header.totalAmount < itemsSum) "Diskon" else "Penyesuaian"
                "<div class=\"totals-row\"><span>Subtotal</span><span>${nf.format(itemsSum)}</span></div><div class=\"totals-row\"><span>$label</span><span>$sign${nf.format(diff)}</span></div>"
            } else {
                ""
            }
        }

        val paymentsHtml = if (header.isExchange) {
            if (header.totalAmount > 0) {
                if (header.paymentMethod == "Cash") {
                    """
                    <div class="totals-row">
                        <span>Tunai (Cash)</span>
                        <span>${nf.format(header.totalAmount)}</span>
                    </div>
                    """.trimIndent()
                } else {
                    """
                    <div class="totals-row">
                        <span>QRIS / Transfer</span>
                        <span>${nf.format(header.totalAmount)}</span>
                    </div>
                    """.trimIndent()
                }
            } else if (header.totalAmount < 0) {
                """
                <div class="totals-row">
                    <span>Kembalian (Tunai)</span>
                    <span>${nf.format(java.lang.Math.abs(header.totalAmount))}</span>
                </div>
                """.trimIndent()
            } else {
                """
                <div class="totals-row">
                    <span>Status</span>
                    <span class="bold">TUKAR SEPADAN</span>
                </div>
                """.trimIndent()
            }
        } else {
            """
            <div class="totals-row">
                <span>Tunai (Cash)</span>
                <span>${nf.format(header.cashAmount)}</span>
            </div>
            
            <div class="totals-row">
                <span>QRIS / Transfer</span>
                <span>${nf.format(header.qrisAmount)}</span>
            </div>
            """.trimIndent()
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
                    margin: 0;
                    padding: 2mm;
                    color: black;
                    box-sizing: border-box;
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
                    ${if (header.isExchange) "<div class=\"store-name\" style=\"font-size: 11px; margin-top: 3px; color: #d32f2f;\">STRUK TUKAR BARANG</div>" else ""}
                    <div class="address" style="margin-top: 1px;">
                        Jl. Soekarno-Hatta No. 163, Parit Rantang
                    </div>
                </div>
                
                <div class="divider"></div>
                
                <div class="meta">
                    <div style="text-align: left;">
                        ${sdfDate.format(date)} ${sdfTime.format(date)}<br>
                        Cashier: ${header.cashierName}
                        ${if (header.isExchange && header.originalTransactionId != 0) "<br/><span class=\"bold\">Tukar ${formatOriginalId(context, header.originalTransactionId)}</span>" else ""}
                    </div>
                    <div style="text-align: right;">
                        ID: ${formatTransactionId(context, header.id, header.dateTimestamp)}
                    </div>
                </div>
                
                $oldSummaryHtml
                
                <div class="divider"></div>
                
                ${if (header.isExchange) "<div class=\"bold\" style=\"font-size: 9px; margin-bottom: 4px; text-transform: uppercase;\">Produk Pengganti:</div>" else ""}
                
                <div>
                    ${itemsHtml.toString()}
                </div>
                
                <div class="divider"></div>
                
                $totalsHtml
                
                <div class="totals-row bold" style="font-size: 14px; margin-top: 5px; margin-bottom: 5px;">
                    <span>${if (header.isExchange) { if (header.totalAmount >= 0) "TOTAL SISA BAYAR" else "TOTAL KEMBALIAN" } else "TOTAL"}</span>
                    <span>${nf.format(if (header.isExchange) java.lang.Math.abs(header.totalAmount) else header.totalAmount)}</span>
                </div>
                
                <div class="divider"></div>
                
                $paymentsHtml
                
                <div class="divider"></div>
                
                <div class="footer">
                    Terima Kasih<br>
                    Barang tidak dapat ditukar/dikembalikan
                </div>
                
                <div class="spacer-bottom"></div>
            </body>
            </html>
        """.trimIndent()
    }
}
