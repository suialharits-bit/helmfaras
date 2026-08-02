package com.example.helmfaras.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.helmfaras.data.local.AppDatabase
import com.example.helmfaras.data.repository.HelmRepository
import com.example.helmfaras.data.repository.FirebaseRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.example.helmfaras.databinding.FragmentReportBinding
import com.example.helmfaras.ui.adapter.ReportDetailAdapter
import com.example.helmfaras.ui.adapter.ReportItem
import com.example.helmfaras.ui.adapter.TopProductAdapter
import androidx.activity.result.contract.ActivityResultContracts
import com.example.helmfaras.utils.SecurityUtils
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class ReportFragment : Fragment() {
    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    
    private var currentFilterDate: Long? = null
    private var currentFilterMode: String = "Harian"
    private var currentFilterMonth: Int = -1 // 0-11
    private var currentFilterYear: Int = -1
    private var printWebView: android.webkit.WebView? = null // Reference to prevent GC during printing
    
    private var sharePdfAfterPermission = false
    
    private val requestStoragePermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            exportToPdf(sharePdfAfterPermission)
        } else {
            android.widget.Toast.makeText(
                requireContext(),
                "Permission diperlukan untuk menyimpan PDF",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    private val topProductAdapter = TopProductAdapter()
    private val incomeAdapter = ReportDetailAdapter(isIncomeMode = true)
    private val expenseAdapter = ReportDetailAdapter(isIncomeMode = false)

    private var pendingCsvContent: String? = null
    private val excelExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            writeCsvToUri(it)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupViewModel()
        setupRecyclerViews()
        setupObservers()
        setupFilter()
        setupPrintButton()
        setupExcelButton()
        setupSyncButton()
        setupMaintenanceButton()
        
        // Initial load: default ke Hari Ini
        val today = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        currentFilterDate = today
        currentFilterMode = "Harian"
        currentFilterMonth = cal.get(Calendar.MONTH)
        currentFilterYear = cal.get(Calendar.YEAR)
        updatePeriodDisplay(today, mode = "Harian")
        viewModel.loadExpenses(date = today)
        viewModel.loadHistory(date = today)
    }

    private fun setupViewModel() {
        val db = AppDatabase.getDatabase(requireContext())
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]
    }

    private fun setupRecyclerViews() {
        binding.rvTopProducts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTopProducts.adapter = topProductAdapter
        
        topProductAdapter.onItemClick = { item ->
            val range = getCurrentFilterRange()
            viewModel.loadTransactionsByProduct(item.variantId, range.first, range.second)
            showProductTransactionsDialog(item.productName)
        }

        binding.rvIncomeList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvIncomeList.adapter = incomeAdapter

        binding.rvExpenseList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvExpenseList.adapter = expenseAdapter
    }
    
    private fun setupCardClickListeners() {
        // No longer needed as we show details directly on screen
    }
    
    private fun setupPrintButton() {
        binding.btnPrintReport.setOnClickListener {
            SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
                showPdfOptionMenu()
            }
        }
    }

    private fun showPdfOptionMenu() {
        val options = arrayOf("Cetak Laporan (Print)", "Bagikan PDF (Share)")
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Opsi PDF")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> checkPermissionAndExportPdf(shouldShare = false)
                    1 -> checkPermissionAndExportPdf(shouldShare = true)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }
    
    private fun setupExcelButton() {
        binding.btnExportExcel.setOnClickListener {
            SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
                exportToExcel()
            }
        }
    }

    private fun setupSyncButton() {
        binding.btnSyncData.setOnClickListener {
            runManualSync()
        }
    }

    private fun runManualSync() {
        val progressDialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("⏳ Sinkronisasi Data")
            .setMessage("Sedang sinkronisasi data dengan server...\nMohon tunggu dan jangan tutup aplikasi.")
            .setCancelable(false)
            .create()

        progressDialog.show()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.migrateDataFromRoomToFirebase { masterCount, transCount, expenseCount ->
                    progressDialog.dismiss()

                    val msg = buildString {
                        if (masterCount > 0 || transCount > 0 || expenseCount > 0) {
                            append("✅ Data berhasil disinkronisasi!\n")
                            if (masterCount > 0) append("• $masterCount produk baru\n")
                            if (transCount > 0) append("• $transCount transaksi baru\n")
                            if (expenseCount > 0) append("• $expenseCount catatan kas baru")
                        } else {
                            append("✅ Semua data sudah sinkron, tidak ada yang baru.")
                        }
                    }
                    androidx.appcompat.app.AlertDialog.Builder(requireContext())
                        .setTitle("Sinkronisasi Selesai")
                        .setMessage(msg)
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                progressDialog.dismiss()
                android.widget.Toast.makeText(
                    requireContext(),
                    "Error sinkronisasi: ${e.message}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    
    private fun exportToExcel() {
        val range = getCurrentFilterRange()
        val periodText = binding.tvCurrentDate.text.toString()
        
        viewLifecycleOwner.lifecycleScope.launch {
            val csv = viewModel.exportDetailedReportToCsv(periodText, range.first, range.second)
            pendingCsvContent = csv
            
            val fileName = "Laporan_${periodText.replace(" ", "_").replace("(", "").replace(")", "")}_${System.currentTimeMillis()}.csv"
            excelExportLauncher.launch(fileName)
        }
    }

    private fun writeCsvToUri(uri: android.net.Uri) {
        val content = pendingCsvContent ?: return
        try {
            requireContext().contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(content.toByteArray())
            }
            android.widget.Toast.makeText(requireContext(), "Laporan Excel berhasil disimpan", android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(requireContext(), "Gagal menyimpan file: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
        } finally {
            pendingCsvContent = null
        }
    }
    
    private fun setupMaintenanceButton() {
        binding.btnMaintenance.setOnClickListener {
            showPurgeOptionsDialog()
        }
    }
    
    private fun showPurgeOptionsDialog() {
        val options = arrayOf("Data > 3 Bulan Lalu", "Data > 6 Bulan Lalu", "Data > 1 Tahun Lalu", "Hapus Bulan Tertentu", "Hapus Rentang Tanggal")
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Bersihkan Riwayat Data")
            .setItems(options) { _, which ->
                when(which) {
                    0 -> confirmPurgeDialog(3)
                    1 -> confirmPurgeDialog(6)
                    2 -> confirmPurgeDialog(12)
                    3 -> showMonthYearPurgePicker()
                    4 -> showDateRangePurgePicker()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmPurgeDialog(months: Int) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Konfirmasi Hapus Permanen")
            .setMessage("PERHATIAN: Seluruh riwayat transaksi & pengeluaran lebih dari $months bulan akan DIHAPUS PERMANEN. Stok produk tetap aman. Lanjutkan?")
            .setPositiveButton("Hapus Sekarang") { _, _ ->
                viewModel.purgeOldData(months) {
                    android.widget.Toast.makeText(requireContext(), "Pembersihan Data Berhasil", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showMonthYearPurgePicker() {
        val calendar = java.util.Calendar.getInstance()
        val layout = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        
        val pickerMonth = android.widget.NumberPicker(requireContext()).apply {
            minValue = 0
            maxValue = 11
            displayedValues = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
            value = calendar.get(java.util.Calendar.MONTH)
        }
        
        val pickerYear = android.widget.NumberPicker(requireContext()).apply {
            minValue = 2020
            maxValue = 2030
            value = calendar.get(java.util.Calendar.YEAR)
        }
        
        layout.addView(pickerMonth)
        layout.addView(pickerYear)
        
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Pilih Bulan untuk Dihapus")
            .setView(layout)
            .setPositiveButton("Hapus") { _, _ ->
                confirmMonthPurge(pickerMonth.value, pickerYear.value)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmMonthPurge(month: Int, year: Int) {
        val monthNames = arrayOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
        val monthName = monthNames[month]
        
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Hapus Data $monthName $year?")
            .setMessage("Seluruh riwayat transaksi & pengeluaran pada bulan $monthName $year akan DIHAPUS PERMANEN. Lanjutkan?")
            .setPositiveButton("Ya, Hapus") { _, _ ->
                viewModel.purgeSpecificMonth(month, year) {
                    android.widget.Toast.makeText(requireContext(), "Data $monthName $year telah dibersihkan", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showDateRangePurgePicker() {
        val builder = com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
        builder.setTitleText("Pilih Rentang Tanggal")
        val picker = builder.build()
        picker.addOnPositiveButtonClickListener { range ->
            val start = range.first
            val end = range.second
            if (start != null && end != null) {
                // Adjust end to end of day (23:59:59)
                val cal = java.util.Calendar.getInstance()
                cal.timeInMillis = end
                cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                cal.set(java.util.Calendar.MINUTE, 59)
                cal.set(java.util.Calendar.SECOND, 59)
                confirmRangePurge(start, cal.timeInMillis)
            }
        }
        picker.show(childFragmentManager, "PURGE_RANGE_PICKER")
    }

    private fun confirmRangePurge(start: Long, end: Long) {
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
        val rangeStr = "${sdf.format(java.util.Date(start))} - ${sdf.format(java.util.Date(end))}"
        
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Hapus Data Rentang?")
            .setMessage("Seluruh riwayat transaksi & pengeluaran pada rentang $rangeStr akan DIHAPUS PERMANEN. Lanjutkan?")
            .setPositiveButton("Ya, Hapus") { _, _ ->
                viewModel.purgeDataInRange(start, end) {
                    android.widget.Toast.makeText(requireContext(), "Data rentang $rangeStr telah dibersihkan", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun checkPermissionAndExportPdf(shouldShare: Boolean) {
        sharePdfAfterPermission = shouldShare
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            // Android 10+: No permission needed
            exportToPdf(shouldShare)
        } else {
            // Android 9 and below: Check permission
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    requireContext(),
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                exportToPdf(shouldShare)
            } else {
                requestStoragePermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }
    
    private fun exportToPdf(shouldShare: Boolean) {
        val periodText = binding.tvCurrentDate.text.toString()
        val revenue = viewModel.revenue.value ?: 0.0
        val expenses = viewModel.totalExpenses.value ?: 0.0
        val salesProfit = viewModel.salesProfit.value ?: 0.0
        val netProfit = viewModel.netProfit.value ?: 0.0
        
        // Prepare data for PDF
        // Use reportSales which already has details populated in ViewModel
        val sales = viewModel.reportSales.value ?: emptyList()
        
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        val manualIncomeList = viewModel.expenses.value?.filter { it.isIncome && it.description !in nonReporting }?.map {
            ReportItem(it.description, it.amount, it.dateTimestamp, true, notes = it.notes, profit = it.amount)
        } ?: emptyList()
        val labaKotor = salesProfit + manualIncomeList.sumOf { it.amount }
        val incomeList = (sales + manualIncomeList).sortedByDescending { it.timestamp }
        
        val expenseList = viewModel.expenses.value?.filter { !it.isIncome && it.description !in nonReporting }?.map {
            ReportItem(it.description, it.amount, it.dateTimestamp, false, notes = it.notes)
        }?.sortedByDescending { it.timestamp } ?: emptyList()

        val sdf = java.text.SimpleDateFormat("dd/MM, HH:mm", java.util.Locale.getDefault())
        val dateGroupSdf = java.text.SimpleDateFormat("dd MMMM yyyy", java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val monthGroupSdf = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())

        val dailyProfits = (incomeList + expenseList).groupBy { dateGroupSdf.format(java.util.Date(it.timestamp)) }
            .mapValues { (_, items) ->
                items.sumOf { if (it.isIncome) it.profit else 0.0 }
            }

        val timeOnlySdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        val fullTimeSdf = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())

        val dailyTransactionsHtml = (incomeList + expenseList).groupBy { dateGroupSdf.format(java.util.Date(it.timestamp)) }
            .entries.sortedByDescending { it.value.first().timestamp }.joinToString("") { (dateKey, items) ->
                val dailyProfit = dailyProfits[dateKey] ?: 0.0
                val profitColor = if (dailyProfit >= 0) "#2E7D32" else "#C62828"
                val dailyOmset = items.filter { it.isIncome }.sumOf { it.amount }
                val dailyExpense = items.filter { !it.isIncome }.sumOf { it.amount }
                val expenseHtml = if (dailyExpense > 0) " | Pengeluaran: <span style='color:#C62828;'>Rp ${String.format("%,.0f", dailyExpense).replace(",", ".")}</span>" else ""
                val headerRow = "<tr class='group-row'><td>$dateKey <span style='font-weight:normal; font-size:10px; color:#555; margin-left:8px;'>(Omset Kotor: <span style='color:#2E7D32; font-weight:bold;'>Rp ${String.format("%,.0f", dailyOmset).replace(",", ".")}</span> | Laba Kotor: <span style='color:$profitColor;'>Rp ${String.format("%,.0f", dailyProfit).replace(",", ".")}</span>$expenseHtml)</span></td><td align='right'></td></tr>"
                val itemRows = items.sortedByDescending { it.timestamp }.joinToString("") { item ->
                    val noteHtml = if (!item.notes.isNullOrEmpty()) "<br>Note: ${item.notes}" else ""
                    val detailHtml = if (!item.subDetail.isNullOrEmpty()) {
                        val formattedSub = item.subDetail
                            .replace("Realisasi Rugi Tukar:", "<span style='color:#C62828; font-weight:bold;'>Realisasi Rugi Tukar:</span>")
                            .replace("Realisasi Rugi:", "<span style='color:#C62828; font-weight:bold;'>Realisasi Rugi:</span>")
                            .replace("\n", " | ")
                        " - $formattedSub"
                    } else ""
                    
                    val (prefix, color) = when {
                        !item.isIncome || item.amount < 0 -> Pair("- ", "#C62828")
                        item.amount > 0 -> Pair("+ ", "#2E7D32")
                        else -> Pair("", "#757575")
                    }
                    
                    val displayAmount = when {
                        !item.isIncome -> "- ${String.format("%,.0f", item.amount).replace(",", ".")}"
                        item.amount < 0 -> "- ${String.format("%,.0f", kotlin.math.abs(item.amount)).replace(",", ".")}"
                        item.amount > 0 -> "+ ${String.format("%,.0f", item.amount).replace(",", ".")}"
                        else -> "0"
                    }

                    "<tr class='detail-row'><td>${item.description}$detailHtml$noteHtml<br><span class='time'>${timeOnlySdf.format(java.util.Date(item.timestamp))}</span></td><td align='right' style='color:$color; font-weight:bold;'>$displayAmount</td></tr>"
                }
                headerRow + itemRows
            }

        val expenseByCategoryHtml = expenseList.groupBy { it.description }
            .entries.sortedByDescending { it.value.sumOf { e -> e.amount } }
            .joinToString("") { (category, items) ->
                val total = items.sumOf { it.amount }
                val headerRow = "<tr class='master-row'><td>$category</td><td align='right'>Rp ${String.format("%,.0f", total).replace(",", ".")}</td></tr>"
                val itemRows = items.sortedByDescending { it.timestamp }.joinToString("") { item ->
                    val noteHtml = if (!item.notes.isNullOrEmpty()) " (${item.notes})" else ""
                    "<tr class='variant-row'><td>&bull; ${fullTimeSdf.format(java.util.Date(item.timestamp))}$noteHtml</td><td align='right'>Rp ${String.format("%,.0f", item.amount).replace(",", ".")}</td></tr>"
                }
                headerRow + itemRows
            }

        val topProductsHtml = viewModel.topProducts.value?.groupBy { it.productName }?.entries
            ?.sortedByDescending { it.value.sumOf { p -> p.totalQty } }
            ?.joinToString("") { (productName, variants) ->
                val masterTotal = variants.sumOf { it.totalQty }
                val masterRow = "<tr class='master-row'><td>$productName</td><td align='right'>$masterTotal pcs</td></tr>"
                val variantRows = variants.sortedByDescending { it.totalQty }.joinToString("") { v ->
                    val vName = if (v.variantName.isEmpty()) "-" else v.variantName
                    "<tr class='variant-row'><td>&bull; Varian: $vName</td><td align='right'>${v.totalQty} pcs</td></tr>"
                }
                masterRow + variantRows
            } ?: "<tr><td colspan='2'>Tidak ada data penjualan</td></tr>"

        // Create HTML content for PDF (Simplified & Stacked)
        val htmlContent = """
            <html>
            <head><style>
                body { font-family: Arial, sans-serif; padding: 30px; color: #1A1A1A; line-height: 1.4; }
                .header { text-align: center; margin-bottom: 40px; border-bottom: 3px solid #000; padding-bottom: 10px; }
                h1 { margin: 0; font-size: 24px; text-transform: uppercase; letter-spacing: 1px; }
                .period { font-size: 14px; color: #444; margin-top: 5px; }
                
                .summary-table { width: 100%; border-collapse: collapse; margin-bottom: 40px; }
                .summary-box { background: #F8F8F8; padding: 15px; border-radius: 4px; text-align: center; border: 1px solid #EEE; }
                .summary-label { font-size: 11px; color: #666; text-transform: uppercase; margin-bottom: 5px; }
                .summary-value { font-size: 18px; font-weight: bold; }
                .profit-box { background: #222; color: #FFF; border: none; }
                
                table { width: 100%; border-collapse: collapse; margin-bottom: 20px; }
                th { text-align: left; padding: 10px; border-bottom: 2px solid #000; font-size: 12px; text-transform: uppercase; }
                td { padding: 8px; border-bottom: 1px solid #EEE; font-size: 12px; }
                
                .section-title { font-size: 16px; font-weight: bold; margin: 30px 0 10px 0; border-left: 5px solid #000; padding-left: 10px; text-transform: uppercase; }
                .income-title { color: #000; border-color: #000; }
                .expense-title { color: #000; border-color: #666; }
                
                .group-row { background-color: #F9F9F9; font-weight: bold; font-size: 12px; }
                .detail-row td { color: #555; padding-left: 20px; font-size: 11px; border-bottom: 1px dashed #EEE; }
                .amount { font-weight: bold; white-space: nowrap; }
                .time { color: #999; font-size: 10px; font-weight: normal; }
                
                .top-products { margin-top: 40px; border: 2px solid #EEE; padding: 15px; border-radius: 4px; }
                .variant-row td { color: #666; padding-left: 20px; font-style: italic; font-size: 11px; }
                .master-row { background-color: #F5F5F5; font-weight: bold; }
            </style></head>
            <body>
                <div class="header">
                    <h1>Laporan Keuangan Gallery Helmet Payakumbuh</h1>
                    <div class="period">Periode: $periodText</div>
                </div>
                
                <table class="summary-table">
                    <tr>
                        <td width="25%">
                            <div class="summary-box">
                                <div class="summary-label">Omset Kotor</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", revenue + manualIncomeList.sumOf { it.amount }).replace(",", ".")}</div>
                            </div>
                        </td>
                        <td width="25%">
                            <div class="summary-box">
                                <div class="summary-label">Pengeluaran</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", expenses).replace(",", ".")}</div>
                            </div>
                        </td>
                        <td width="25%">
                            <div class="summary-box">
                                <div class="summary-label">Laba Kotor</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", labaKotor).replace(",", ".")}</div>
                            </div>
                        </td>
                        <td width="25%">
                            <div class="summary-box profit-box">
                                <div class="summary-label" style="color:#AAA">Laba Bersih</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", netProfit).replace(",", ".")}</div>
                            </div>
                        </td>
                    </tr>
                </table>

                <div class="section-title income-title">Riwayat Transaksi Harian</div>
                <table>
                    <thead><tr><th>Deskripsi / Waktu</th><th align="right">Nominal</th></tr></thead>
                    <tbody>
                        $dailyTransactionsHtml
                    </tbody>
                </table>

                <div class="section-title expense-title">Ringkasan Pengeluaran Per Kategori</div>
                <table>
                    <thead><tr><th>Kategori</th><th align="right">Total</th></tr></thead>
                    <tbody>
                        $expenseByCategoryHtml
                    </tbody>
                </table>


                <div class="top-products">
                    <div class="section-title" style="margin:0 0 10px 0; border:none; padding:0;">Akumulasi Produk Terjual</div>
                    <table>
                        <thead><tr><th>Nama Produk / Varian</th><th align="right">Total Terjual</th></tr></thead>
                        <tbody>
                            $topProductsHtml
                        </tbody>
                    </table>
                </div>
            </body>
            </html>
        """.trimIndent()
        
        // Show immediate feedback to user
        android.widget.Toast.makeText(requireContext(), "Menyiapkan cetak laporan...", android.widget.Toast.LENGTH_SHORT).show()

        // Use WebView to print HTML as PDF
        val webView = android.webkit.WebView(requireContext())
        printWebView = webView // Keep a strong reference to prevent GC during printing
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
        
        webView.setWebViewClient(object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                if (shouldShare) {
                    val fileName = "Laporan_${periodText.replace(" ", "_").replace("(", "").replace(")", "")}_${System.currentTimeMillis()}"
                    com.example.helmfaras.utils.PdfShareHelper.sharePdfFromWebView(requireContext(), webView, fileName)
                } else {
                    createPdfFromWebView(webView)
                }
            }
        })
    }
    
    private fun createPdfFromWebView(webView: android.webkit.WebView) {
        val printManager = requireContext().getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
        val printAdapter = webView.createPrintDocumentAdapter("Laporan_${System.currentTimeMillis()}")
        val jobName = "Laporan_${java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())}"
        
        printManager.print(jobName, printAdapter, android.print.PrintAttributes.Builder().build())
        
        android.widget.Toast.makeText(requireContext(), "Membuka dialog cetak...", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun setupObservers() {
        viewModel.revenue.observe(viewLifecycleOwner) { rev ->
            binding.tvTotalIncome.text = String.format("Rp %,.0f", (rev ?: 0.0) + (getManualIncomeSum())).replace(",", ".")
        }
        viewModel.totalExpenses.observe(viewLifecycleOwner) { exp ->
            binding.tvTotalExpense.text = String.format("Rp %,.0f", exp).replace(",", ".")
        }
        viewModel.transactionCount.observe(viewLifecycleOwner) { count ->
            binding.tvTransactionCount.text = "$count Transaksi"
        }
        viewModel.totalItemsSold.observe(viewLifecycleOwner) { count ->
            binding.tvTotalItemsSold.text = "$count Pcs"
        }
        viewModel.topProducts.observe(viewLifecycleOwner) { list ->
            topProductAdapter.submitList(list)
        }
        
        // Detailed Lists
        viewModel.reportSales.observe(viewLifecycleOwner) { 
            updateIncomeAdapter()
        }
        
        viewModel.expenses.observe(viewLifecycleOwner) { expenses ->
            updateIncomeAdapter()
            updateExpenseAdapter()
        }
    }

    private fun getManualIncomeSum(): Double {
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        return viewModel.expenses.value?.filter { it.isIncome && it.description !in nonReporting }?.sumOf { it.amount } ?: 0.0
    }

    private fun updateIncomeAdapter() {
        val sales = viewModel.reportSales.value ?: emptyList()

        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        val manualIncome = viewModel.expenses.value?.filter { it.isIncome && it.description !in nonReporting }?.map {
            ReportItem(it.description, it.amount, it.dateTimestamp, true, notes = it.notes, profit = it.amount)
        } ?: emptyList()

        incomeAdapter.submitList((sales + manualIncome).sortedByDescending { it.timestamp })
        
        // Update combined total income display
        val total = (viewModel.revenue.value ?: 0.0) + (manualIncome.sumOf { it.amount })
        binding.tvTotalIncome.text = String.format("Rp %,.0f", total).replace(",", ".")
    }

    private fun updateExpenseAdapter() {
        if (currentFilterMode == "Bulanan") {
            binding.rvExpenseList.visibility = View.GONE
        } else {
            binding.rvExpenseList.visibility = View.VISIBLE
        }
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        val expenses = viewModel.expenses.value?.filter { !it.isIncome && it.description !in nonReporting }?.map {
            ReportItem(it.description, it.amount, it.dateTimestamp, false, notes = it.notes)
        } ?: emptyList()

        expenseAdapter.submitList(expenses.sortedByDescending { it.timestamp })
    }

    private fun setupFilter() {
        binding.btnChangeFilter.setOnClickListener {
            showFilterChoiceDialog()
        }
    }

    private fun showFilterChoiceDialog() {
        val options = arrayOf("Hari Ini", "Bulan Ini", "Pilih Bulan Khusus", "Pilih Tanggal Khusus", "Semua Waktu")
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Pilih Periode Laporan")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { // Hari Ini
                        val today = Calendar.getInstance().timeInMillis
                        currentFilterDate = today
                        currentFilterMode = "Harian"
                        updatePeriodDisplay(today, mode = "Harian")
                        viewModel.loadExpenses(date = today)
                        viewModel.loadHistory(date = today)
                    }
                    1 -> { // Bulan Ini
                        val cal = Calendar.getInstance()
                        val month = cal.get(Calendar.MONTH)
                        val year = cal.get(Calendar.YEAR)
                        currentFilterDate = null
                        currentFilterMode = "Bulanan"
                        currentFilterMonth = month
                        currentFilterYear = year
                        updatePeriodDisplay(cal.timeInMillis, mode = "Bulanan")
                        viewModel.loadExpenses(month = month, year = year)
                        viewModel.loadHistory(month = month, year = year)
                    }
                    2 -> { // Pilih Bulan Khusus
                        showMonthYearPicker()
                    }
                    3 -> { // Pilih Tanggal Khusus
                        showCustomDatePicker()
                    }
                    4 -> { // Semua Waktu
                        currentFilterDate = null
                        currentFilterMode = "Semua Waktu"
                        binding.tvCurrentDate.text = "Semua Waktu"
                        viewModel.loadExpenses(null)
                        viewModel.loadHistory(null)
                    }
                }
            }
            .show()
    }
    
    private fun showMonthYearPicker() {
        val calendar = Calendar.getInstance()
        val layout = android.widget.LinearLayout(requireContext())
        layout.orientation = android.widget.LinearLayout.HORIZONTAL
        layout.gravity = android.view.Gravity.CENTER
        layout.setPadding(32, 32, 32, 32)
        
        val pickerMonth = android.widget.NumberPicker(requireContext())
        pickerMonth.minValue = 0
        pickerMonth.maxValue = 11
        pickerMonth.displayedValues = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agt", "Sep", "Okt", "Nov", "Des")
        pickerMonth.value = calendar.get(Calendar.MONTH)
        
        val pickerYear = android.widget.NumberPicker(requireContext())
        pickerYear.minValue = 2020
        pickerYear.maxValue = 2030
        pickerYear.value = calendar.get(Calendar.YEAR)
        
        layout.addView(pickerMonth)
        layout.addView(pickerYear)
        
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Pilih Bulan & Tahun")
            .setView(layout)
            .setPositiveButton("Pilih") { _, _ ->
                val month = pickerMonth.value
                val year = pickerYear.value
                val cal = Calendar.getInstance()
                cal.set(year, month, 1)
                
                currentFilterDate = null
                currentFilterMode = "Bulanan"
                currentFilterMonth = month
                currentFilterYear = year
                updatePeriodDisplay(cal.timeInMillis, mode = "Bulanan")
                viewModel.loadExpenses(month = month, year = year)
                viewModel.loadHistory(month = month, year = year)
            }
            .setNegativeButton("Batal", null)
            .show()
    }
    
    private fun showCustomDatePicker() {
        val calendar = Calendar.getInstance()
        val datePickerDialog = android.app.DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val selectedCalendar = Calendar.getInstance()
                selectedCalendar.set(year, month, dayOfMonth)
                val selectedDate = selectedCalendar.timeInMillis
                
                currentFilterDate = selectedDate
                currentFilterMode = "Tanggal Khusus"
                updatePeriodDisplay(selectedDate, mode = "Tanggal Khusus")
                viewModel.loadExpenses(selectedDate)
                viewModel.loadHistory(selectedDate)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        
        // Set max date to today (can't select future dates)
        datePickerDialog.datePicker.maxDate = System.currentTimeMillis()
        
        datePickerDialog.show()
    }
    
    private fun showOmsetDetailDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(
            com.example.helmfaras.R.layout.dialog_omset_detail, null
        )
        
        val rvTransactions = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(
            com.example.helmfaras.R.id.rv_transactions
        )
        val btnClose = dialogView.findViewById<android.widget.Button>(
            com.example.helmfaras.R.id.btn_close
        )
        
        val adapter = com.example.helmfaras.ui.adapter.HistoryAdapter(onItemClick = { })
        rvTransactions.layoutManager = LinearLayoutManager(requireContext())
        rvTransactions.adapter = adapter
        
        // Get current transaction history from ViewModel
        viewModel.transactionHistory.value?.let { transactions ->
            adapter.submitList(transactions)
        }
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        
        btnClose.setOnClickListener {
            dialog.dismiss()
        }
        
        dialog.show()
    }
    
    private fun showPengeluaranDetailDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(
            com.example.helmfaras.R.layout.dialog_pengeluaran_detail, null
        )
        
        val rvExpenses = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(
            com.example.helmfaras.R.id.rv_expenses
        )
        val btnClose = dialogView.findViewById<android.widget.Button>(
            com.example.helmfaras.R.id.btn_close
        )
        
        val adapter = com.example.helmfaras.ui.adapter.ExpenseAdapter()
        rvExpenses.layoutManager = LinearLayoutManager(requireContext())
        rvExpenses.adapter = adapter
        
        // Get current expenses from ViewModel
        viewModel.expenses.value?.let { expenses ->
            // Filter only expenses (not income)
            val realExpenses = expenses.filter { !it.isIncome }
            adapter.submitList(realExpenses)
        }
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        
        btnClose.setOnClickListener {
            dialog.dismiss()
        }
        
        dialog.show()
    }

    private fun showProductTransactionsDialog(productName: String) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(
            com.example.helmfaras.R.layout.dialog_omset_detail, null
        )
        
        val tvTitle = dialogView.findViewById<android.widget.TextView>(com.example.helmfaras.R.id.tv_dialog_title)
        tvTitle?.text = "Nota: $productName"

        val rvTransactions = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(
            com.example.helmfaras.R.id.rv_transactions
        )
        val btnClose = dialogView.findViewById<android.widget.Button>(
            com.example.helmfaras.R.id.btn_close
        )
        
        val adapter = com.example.helmfaras.ui.adapter.HistoryAdapter(showTotalAmount = false, onItemClick = { })
        rvTransactions.layoutManager = LinearLayoutManager(requireContext())
        rvTransactions.adapter = adapter
        
        viewModel.productHistory.observe(viewLifecycleOwner) { transactions ->
            adapter.submitList(transactions)
        }
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        
        btnClose.setOnClickListener {
            dialog.dismiss()
        }
        
        dialog.show()
    }

    private fun getCurrentFilterRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        val start: Long
        val end: Long

        when (currentFilterMode) {
            "Semua Waktu" -> {
                start = 0L
                end = Long.MAX_VALUE
            }
            "Bulanan" -> {
                if (currentFilterMonth != -1 && currentFilterYear != -1) {
                    cal.set(currentFilterYear, currentFilterMonth, 1, 0, 0, 0)
                } else {
                    cal.timeInMillis = System.currentTimeMillis()
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                }
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                start = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                end = cal.timeInMillis - 1
            }
            else -> { // Harian or Tanggal Khusus
                cal.timeInMillis = currentFilterDate ?: System.currentTimeMillis()
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                start = cal.timeInMillis
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                end = cal.timeInMillis
            }
        }
        return Pair(start, end)
    }

    private fun updatePeriodDisplay(timestamp: Long, mode: String = "Harian") {
        val pattern = if (mode == "Bulanan") "MMMM yyyy" else "dd MMM yyyy"
        val format = SimpleDateFormat(pattern, Locale.Builder().setLanguage("id").setRegion("ID").build())
        binding.tvCurrentDate.text = if (mode == "Semua Waktu") mode else "$mode (${format.format(Date(timestamp))})"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
