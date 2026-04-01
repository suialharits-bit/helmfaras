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
import com.example.helmfaras.databinding.FragmentReportBinding
import com.example.helmfaras.ui.adapter.ReportDetailAdapter
import com.example.helmfaras.ui.adapter.ReportItem
import com.example.helmfaras.ui.adapter.TopProductAdapter
import java.text.SimpleDateFormat
import java.util.*

class ReportFragment : Fragment() {
    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    
    private var currentFilterDate: Long? = null
    private var currentFilterMode: String = "Harian"
    
    private val topProductAdapter = TopProductAdapter()
    private val incomeAdapter = ReportDetailAdapter(isIncomeMode = true)
    private val expenseAdapter = ReportDetailAdapter(isIncomeMode = false)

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
        
        // Initial load: default ke Bulan Ini agar konsisten dengan halaman Kas
        val cal = Calendar.getInstance()
        val currentMonth = cal.get(Calendar.MONTH)
        val currentYear = cal.get(Calendar.YEAR)
        currentFilterDate = null
        currentFilterMode = "Bulanan"
        updatePeriodDisplay(cal.timeInMillis, mode = "Bulanan")
        viewModel.loadExpenses(month = currentMonth, year = currentYear)
        viewModel.loadHistory(month = currentMonth, year = currentYear)
    }

    private fun setupViewModel() {
        val db = AppDatabase.getDatabase(requireContext())
        val repository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]
    }

    private fun setupRecyclerViews() {
        binding.rvTopProducts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTopProducts.adapter = topProductAdapter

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
            checkPermissionAndExportPdf()
        }
    }
    
    private fun checkPermissionAndExportPdf() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            // Android 10+: No permission needed
            exportToPdf()
        } else {
            // Android 9 and below: Check permission
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    requireContext(),
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                exportToPdf()
            } else {
                requestPermissions(
                    arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
                    100
                )
            }
        }
    }
    
    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && 
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            exportToPdf()
        } else {
            android.widget.Toast.makeText(
                requireContext(),
                "Permission diperlukan untuk menyimpan PDF",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    private fun exportToPdf() {
        val periodText = binding.tvCurrentDate.text.toString()
        val revenue = viewModel.revenue.value ?: 0.0
        val expenses = viewModel.totalExpenses.value ?: 0.0
        val netProfit = viewModel.netProfit.value ?: 0.0
        
        // Prepare data for PDF
        // Prepare data for PDF
        // Use reportSales which already has details populated in ViewModel
        val sales = viewModel.reportSales.value ?: emptyList()
        
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        val manualIncomeList = viewModel.expenses.value?.filter { it.isIncome && it.description !in nonReporting }?.map {
            val note = it.notes ?: "-"
            ReportItem(it.description, it.amount, it.dateTimestamp, true, "$note (${it.paymentMethod})")
        } ?: emptyList()
        val incomeList = (sales + manualIncomeList).sortedByDescending { it.timestamp }
        
        val expenseList = viewModel.expenses.value?.filter { !it.isIncome && it.description !in nonReporting }?.map {
            val note = it.notes ?: "-"
            ReportItem(it.description, it.amount, it.dateTimestamp, false, "$note (${it.paymentMethod})")
        }?.sortedByDescending { it.timestamp } ?: emptyList()

        val sdf = java.text.SimpleDateFormat("dd/MM, HH:mm", java.util.Locale.getDefault())

        // Create HTML content for PDF
        val htmlContent = """
            <html>
            <head><style>
                body { font-family: Arial, sans-serif; padding: 20px; color: #333; }
                h1 { color: #212121; text-align: center; margin-bottom: 5px; }
                .period { text-align: center; color: #666; margin-bottom: 30px; }
                
                .summary-table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }
                .summary-table td { padding: 15px; border: 1px solid #EEEEEE; }
                .summary-box { background: #EEEEEE; border-radius: 8px; padding: 10px; }
                .summary-label { font-size: 12px; color: #666; }
                .summary-value { font-size: 18px; font-weight: bold; color: #212121; }
                .net-profit { background: #212121; color: white; }
                .net-profit { color: #EEEEEE; }
                .net-profit .summary-value { color: white; }

                .split-container { display: flex; gap: 20px; }
                .column { flex: 1; }
                
                h3 { border-bottom: 2px solid #EEE; padding-bottom: 5px; margin-top: 20px; }
                .income-header { color: #212121; border-color: #212121; }
                .expense-header { color: #C62828; border-color: #C62828; }

                table { width: 100%; border-collapse: collapse; font-size: 12px; }
                th { text-align: left; padding: 8px; border-bottom: 1px solid #EEE; color: #666; }
                td { padding: 8px; border-bottom: 1px solid #FAFAFA; }
                .amount-plus { color: #212121; font-weight: bold; }
                .amount-minus { color: #C62828; font-weight: bold; }
                .time { color: #999; font-size: 10px; }
                
                .top-products { margin-top: 30px; padding: 15px; background: #F5F5F5; border-radius: 8px; }
                .top-products h3 { margin-top: 0; }
            </style></head>
            <body>
                <h1>LAPORAN KEUANGAN</h1>
                <p class="period">Periode: $periodText</p>
                
                <table class="summary-table">
                    <tr>
                        <td>
                            <div class="summary-box">
                                <div class="summary-label">Uang Masuk (+)</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", revenue + manualIncomeList.sumOf { it.amount }).replace(",", ".")}</div>
                            </div>
                        </td>
                        <td>
                            <div class="summary-box">
                                <div class="summary-label">Uang Keluar (-)</div>
                                <div class="summary-value" style="color: #C62828;">Rp ${String.format("%,.0f", expenses).replace(",", ".")}</div>
                            </div>
                        </td>
                        <td width="40%">
                            <div class="summary-box net-profit">
                                <div class="summary-label">Laba Bersih</div>
                                <div class="summary-value">Rp ${String.format("%,.0f", netProfit).replace(",", ".")}</div>
                            </div>
                        </td>
                    </tr>
                </table>

                <div class="split-container">
                    <div class="column">
                        <h3 class="income-header">Rincian Pemasukan</h3>
                        <table>
                            <thead><tr><th>Deskripsi</th><th align="right">Nominal</th></tr></thead>
                            <tbody>
                                ${
                                    // Group Items
                                    incomeList.groupBy { it.description }.entries.sortedByDescending { it.value.sumOf { i -> i.amount } }
                                    .joinToString("") { (groupName, items) ->
                                        val groupTotal = items.sumOf { it.amount }
                                        val headerRow = "<tr style='background-color: #F5F5F5; font-weight: bold;'><td>$groupName (${items.size})</td><td align='right' class='amount-plus'>+ ${String.format("%,.0f", groupTotal).replace(",", ".")}</td></tr>"
                                        val itemRows = items.sortedByDescending { it.timestamp }.joinToString("") { item ->
                                            val detailHtml = if (!item.subDetail.isNullOrEmpty()) "<br><span class='time'>${item.subDetail}</span>" else ""
                                            "<tr><td style='padding-left: 16px;'>$detailHtml<br><span class='time'>${sdf.format(java.util.Date(item.timestamp))}</span></td><td align='right'>${String.format("%,.0f", item.amount).replace(",", ".")}</td></tr>"
                                        }
                                        headerRow + itemRows
                                    }
                                }
                            </tbody>
                        </table>
                    </div>
                    <div class="column">
                        <h3 class="expense-header">Rincian Pengeluaran</h3>
                        <table>
                            <thead><tr><th>Deskripsi</th><th align="right">Nominal</th></tr></thead>
                            <tbody>
                                ${
                                    // Group Items
                                    expenseList.groupBy { it.description }.entries.sortedByDescending { it.value.sumOf { i -> i.amount } }
                                    .joinToString("") { (groupName, items) ->
                                        val groupTotal = items.sumOf { it.amount }
                                        val headerRow = "<tr style='background-color: #F5F5F5; font-weight: bold;'><td>$groupName (${items.size})</td><td align='right' class='amount-minus'>- ${String.format("%,.0f", groupTotal).replace(",", ".")}</td></tr>"
                                        val itemRows = items.sortedByDescending { it.timestamp }.joinToString("") { item ->
                                            val detailHtml = if (!item.subDetail.isNullOrEmpty()) "<br><span class='time'>${item.subDetail}</span>" else ""
                                            "<tr><td style='padding-left: 16px;'>$detailHtml<br><span class='time'>${sdf.format(java.util.Date(item.timestamp))}</span></td><td align='right'>${String.format("%,.0f", item.amount).replace(",", ".")}</td></tr>"
                                        }
                                        headerRow + itemRows
                                    }
                                }
                            </tbody>
                        </table>
                    </div>
                </div>

                <div class="top-products">
                    <h3>Produk Terlaris</h3>
                    <table>
                        <thead><tr><th>Produk</th><th align="right">Terjual</th></tr></thead>
                        <tbody>
                            ${viewModel.topProducts.value?.take(5)?.joinToString("") { 
                                "<tr><td>${it.productName}</td><td align='right'>${it.totalQty} pcs</td></tr>"
                            } ?: "<tr><td colspan='2'>Belum ada data</td></tr>"}
                        </tbody>
                    </table>
                </div>
            </body>
            </html>
        """.trimIndent()
        
        // Use WebView to print HTML as PDF
        val webView = android.webkit.WebView(requireContext())
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
        
        webView.setWebViewClient(object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                createPdfFromWebView(webView)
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
        viewModel.netProfit.observe(viewLifecycleOwner) { net ->
            binding.tvNetProfit.text = String.format("Rp %,.0f", net).replace(",", ".")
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
            val note = it.notes ?: "-"
            ReportItem(it.description, it.amount, it.dateTimestamp, true, "$note (${it.paymentMethod})")
        } ?: emptyList()

        incomeAdapter.submitList((sales + manualIncome).sortedByDescending { it.timestamp })
        
        // Update combined total income display
        val total = (viewModel.revenue.value ?: 0.0) + (manualIncome.sumOf { it.amount })
        binding.tvTotalIncome.text = String.format("Rp %,.0f", total).replace(",", ".")
    }

    private fun updateExpenseAdapter() {
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        val expenses = viewModel.expenses.value?.filter { !it.isIncome && it.description !in nonReporting }?.map {
            val note = it.notes ?: "-"
            ReportItem(it.description, it.amount, it.dateTimestamp, false, "$note (${it.paymentMethod})")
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
        
        val adapter = com.example.helmfaras.ui.adapter.HistoryAdapter { }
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

    private fun updatePeriodDisplay(timestamp: Long, mode: String = "Harian") {
        val pattern = if (mode == "Bulanan") "MMMM yyyy" else "dd MMM yyyy"
        val format = SimpleDateFormat(pattern, Locale("id", "ID"))
        binding.tvCurrentDate.text = if (mode == "Semua Waktu") mode else "$mode (${format.format(Date(timestamp))})"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
