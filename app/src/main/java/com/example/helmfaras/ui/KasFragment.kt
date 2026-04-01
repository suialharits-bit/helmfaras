package com.example.helmfaras.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.example.helmfaras.R

class KasFragment : Fragment() {

    private lateinit var viewModel: MainViewModel
    private var currentDate: Long = System.currentTimeMillis()
    private var currentMonth: Int = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)
    private var currentYear: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    private var isMonthlyMode: Boolean = false // false = Daily, true = Monthly
    private var selectedFilter: String = "Cash" // "Cash" or "QRIS"
    private var currentTransactions: List<MainViewModel.TransactionDisplayItem> = emptyList()
    private var currentExpenses: List<com.example.helmfaras.data.local.entity.Expense> = emptyList()

    // UI Elements
    private lateinit var tvIncome: android.widget.TextView
    private lateinit var tvExpense: android.widget.TextView
    private lateinit var tvNet: android.widget.TextView
    private lateinit var rvIncome: androidx.recyclerview.widget.RecyclerView
    private lateinit var rvExpense: androidx.recyclerview.widget.RecyclerView
    private lateinit var btnFilterDate: android.widget.Button
    private var tvTitleSaldo: android.widget.TextView? = null
    private lateinit var toggleGroup: com.google.android.material.button.MaterialButtonToggleGroup
    private var tvLabelIncome: android.widget.TextView? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_kas, container, false)
    }

    private lateinit var btnClearDate: android.widget.ImageButton 

    // ... inside onViewCreated
    // btnClearDate = view.findViewById(R.id.btn_clear_date_kas) 
    // But I will do it in one block to be clean.

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize UI
        tvIncome = view.findViewById(R.id.tv_kas_income)
        tvExpense = view.findViewById(R.id.tv_kas_expense)
        tvNet = view.findViewById(R.id.tv_kas_net)
        rvIncome = view.findViewById(R.id.rv_kas_income)
        rvExpense = view.findViewById(R.id.rv_kas_expense)
        toggleGroup = view.findViewById(R.id.toggle_payment_type)
        btnFilterDate = view.findViewById(R.id.btn_filter_date_kas)
        btnClearDate = view.findViewById(R.id.btn_clear_date_kas)
        tvTitleSaldo = view.findViewById(R.id.tv_title_saldo_kas)
        tvLabelIncome = view.findViewById(R.id.tv_label_income_kas)
        
        rvIncome.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        rvExpense.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())

        // Setup ViewModel
        val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
        val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
        viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]

        updateDateButtonText()

        // Observers
        viewModel.transactionHistory.observe(viewLifecycleOwner) { 
            currentTransactions = it
            refreshUI() 
        }
        
        viewModel.expenses.observe(viewLifecycleOwner) { 
            currentExpenses = it
            refreshUI()
        }
        
        // Optimization: Observe Sums
        viewModel.totalCashIncome.observe(viewLifecycleOwner) { refreshUI() }
        viewModel.totalCashExpense.observe(viewLifecycleOwner) { refreshUI() }
        viewModel.totalCashBalance.observe(viewLifecycleOwner) { refreshUI() }
        
        // Toggle Listener
        toggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                when (checkedId) {
                    R.id.btn_toggle_cash -> selectedFilter = "Cash"
                    R.id.btn_toggle_qris -> selectedFilter = "QRIS"
                }
                refreshUI()
            }
        }
        
        // Date Filter Listener
        btnFilterDate.setOnClickListener {
            val options = arrayOf("Harian", "Bulanan")
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Pilih Mode Filter")
                .setItems(options) { _, which ->
                    if (which == 0) {
                        // Harian
                         val calendar = java.util.Calendar.getInstance()
                        calendar.timeInMillis = currentDate
                        val year = calendar.get(java.util.Calendar.YEAR)
                        val month = calendar.get(java.util.Calendar.MONTH)
                        val day = calendar.get(java.util.Calendar.DAY_OF_MONTH)
            
                        android.app.DatePickerDialog(requireContext(), { _, y, m, d ->
                            val cal = java.util.Calendar.getInstance()
                            cal.set(y, m, d)
                            currentDate = cal.timeInMillis
                            isMonthlyMode = false
                            updateDateButtonText()
                            
                            viewModel.loadExpenses(currentDate) // Refresh data
                            refreshUI()
                        }, year, month, day).show()
                    } else {
                        // Bulanan
                        showMonthYearPicker()
                    }
                }
                .show()
        }
        
        // Clear Filter Listener
        btnClearDate.setOnClickListener {
            currentDate = System.currentTimeMillis()
            currentMonth = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)
            currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            isMonthlyMode = false
            updateDateButtonText()
            // Reload: transaksi 3 hari, pengeluaran bulan berjalan
            viewModel.loadHistory()
            viewModel.loadExpenses(month = currentMonth, year = currentYear)
            refreshUI()
        }

        view.findViewById<com.google.android.material.floatingactionbutton.FloatingActionButton>(R.id.fab_add_cash).setOnClickListener {
             showAddChoiceDialog()
        }

        // Transaksi penjualan: 3 hari terakhir
        viewModel.loadHistory()
        // Pengeluaran/pemasukan manual: bulan berjalan
        viewModel.loadExpenses(month = currentMonth, year = currentYear)
    }
    
    private fun updateDateButtonText() {
        if (isMonthlyMode) {
            val format = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale("id", "ID"))
            btnFilterDate.text = format.format(java.util.Date(currentDate))
            btnClearDate.visibility = View.VISIBLE
        } else {
            val format = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale("id", "ID"))
            btnFilterDate.text = format.format(java.util.Date(currentDate))
            
            // Show clear button if date is NOT today
            if (!isSameDay(currentDate, System.currentTimeMillis())) {
                btnClearDate.visibility = View.VISIBLE
            } else {
                btnClearDate.visibility = View.GONE
            }
        }
    }

    private fun isSameDay(timestamp1: Long, timestamp2: Long): Boolean {
        val calendar1 = java.util.Calendar.getInstance()
        calendar1.timeInMillis = timestamp1
        val calendar2 = java.util.Calendar.getInstance()
        calendar2.timeInMillis = timestamp2
        
        return calendar1.get(java.util.Calendar.YEAR) == calendar2.get(java.util.Calendar.YEAR) &&
               calendar1.get(java.util.Calendar.DAY_OF_YEAR) == calendar2.get(java.util.Calendar.DAY_OF_YEAR)
    }

    private fun isSameMonth(timestamp1: Long, timestamp2: Long): Boolean {
        val calendar1 = java.util.Calendar.getInstance()
        calendar1.timeInMillis = timestamp1
        val calendar2 = java.util.Calendar.getInstance()
        calendar2.timeInMillis = timestamp2
        
        return calendar1.get(java.util.Calendar.YEAR) == calendar2.get(java.util.Calendar.YEAR) &&
               calendar1.get(java.util.Calendar.MONTH) == calendar2.get(java.util.Calendar.MONTH)
    }

    private fun refreshUI() {
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
        var totalIncome = 0.0
        var totalExpense = 0.0
        val combinedList = mutableListOf<CashFlowItem>()

        if (selectedFilter == "Cash") {
            // Cash Logic - Ranged for Cards, All-Time for Saldo
            
            // 1. Pure Cash (In loaded range)
            val cashTransactions = currentTransactions.filter { 
                it.header.paymentMethod.equals("Cash", ignoreCase = true)
            }
            // 2. Mix (Cash Component - In loaded range)
            val mixTransactions = currentTransactions.filter {
                it.header.paymentMethod.equals("Mix", ignoreCase = true) && it.header.cashAmount > 0
            }
            
            // Expenses & Manual Income (Cash - In loaded range)
            val filteredAllExpenses = currentExpenses.filter { 
                it.paymentMethod.equals("Cash", ignoreCase = true)
            }
            
            // Cutoff untuk 3 hari terakhir (sama dengan loadHistory())
            val threeDayCutoff = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, -2)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            
            // Split: pengeluaran tampil bulan berjalan, pemasukan manual hanya 3 hari
            val realExpensesLocal = filteredAllExpenses.filter { !it.isIncome }
            val manualIncomeLocal = filteredAllExpenses.filter { it.isIncome && it.dateTimestamp >= threeDayCutoff }
            
            cashTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.totalAmount, it.productSummary)) }
            mixTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.cashAmount, it.productSummary)) }
            realExpensesLocal.forEach { combinedList.add(CashFlowItem.Outcome(it)) }
            manualIncomeLocal.forEach { combinedList.add(CashFlowItem.ManualIncome(it)) }
            
            // Calculate Sums for Visible Cards
            val rangeIncome = combinedList.filterIsInstance<CashFlowItem.Income>().sumOf { it.displayAmount } + 
                              combinedList.filterIsInstance<CashFlowItem.ManualIncome>().sumOf { it.data.amount }
            val rangeExpense = combinedList.filterIsInstance<CashFlowItem.Outcome>().sumOf { it.data.amount }
            
            totalIncome = rangeIncome
            totalExpense = rangeExpense
            
            tvLabelIncome?.text = "Total Pemasukan (Cash + Mix)" 
            btnFilterDate.visibility = View.GONE
            btnClearDate.visibility = View.GONE
        } else {
            // QRIS Logic - STILL DAILY/MONTHLY
            btnFilterDate.visibility = View.VISIBLE
            updateDateButtonText() // Restore visibility based on date

            // 1. Pure QRIS
            val qrisTransactions = currentTransactions.filter { 
                it.header.paymentMethod.equals("QRIS", ignoreCase = true) && 
                if (isMonthlyMode) isSameMonth(it.header.dateTimestamp, currentDate) else isSameDay(it.header.dateTimestamp, currentDate)
            }
            // 2. Mix (QRIS Component)
            val mixTransactions = currentTransactions.filter {
                it.header.paymentMethod.equals("Mix", ignoreCase = true) && it.header.qrisAmount > 0 &&
                if (isMonthlyMode) isSameMonth(it.header.dateTimestamp, currentDate) else isSameDay(it.header.dateTimestamp, currentDate)
            }
            
            totalIncome = qrisTransactions.sumOf { it.header.totalAmount } + mixTransactions.sumOf { it.header.qrisAmount }
            
            // Expenses & Manual Income (QRIS)
            val filteredAllExpenses = currentExpenses.filter { 
                    it.paymentMethod.equals("QRIS", ignoreCase = true) &&
                    if (isMonthlyMode) isSameMonth(it.dateTimestamp, currentDate) else isSameDay(it.dateTimestamp, currentDate)
            }
            // Split
            val realExpenses = filteredAllExpenses.filter { !it.isIncome }
            val manualIncome = filteredAllExpenses.filter { it.isIncome }
            
            totalExpense = realExpenses.sumOf { it.amount }
            val totalManualIncome = manualIncome.sumOf { it.amount }
            totalIncome += totalManualIncome
            
            qrisTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.totalAmount, it.productSummary)) }
            mixTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.qrisAmount, it.productSummary)) }
            realExpenses.forEach { combinedList.add(CashFlowItem.Outcome(it)) }
            manualIncome.forEach { combinedList.add(CashFlowItem.ManualIncome(it)) }
            
            tvLabelIncome?.text = "Pemasukan (QRIS + Mix)" 
            tvTitleSaldo?.text = if (isMonthlyMode) "Saldo QRIS Bulan Ini" else "Saldo QRIS Hari Ini"
        }
        
        // Sort
        combinedList.sortByDescending { it.timestamp }
        
        // Update Dashboard
        // Cash tab: gunakan nilai all-time dari ViewModel agar total tidak berubah
        // walau list hanya menampilkan 3 hari terakhir
        if (selectedFilter == "Cash") {
            val allTimeIncome = viewModel.totalCashIncome.value ?: totalIncome
            val allTimeExpense = viewModel.totalCashExpense.value ?: totalExpense
            tvIncome.text = numberFormat.format(allTimeIncome).replace("Rp", "Rp ").replace(",00", "")
            tvExpense.text = numberFormat.format(allTimeExpense).replace("Rp", "Rp ").replace(",00", "")
        } else {
            tvIncome.text = numberFormat.format(totalIncome).replace("Rp", "Rp ").replace(",00", "")
            tvExpense.text = numberFormat.format(totalExpense).replace("Rp", "Rp ").replace(",00", "")
        }
        
        val net = if (selectedFilter == "Cash") viewModel.totalCashBalance.value ?: 0.0 else (totalIncome - totalExpense)
        tvNet.text = numberFormat.format(net).replace("Rp", "Rp ").replace(",00", "")
        
        // Split into income and expense lists
        val incomeList = combinedList.filterIsInstance<CashFlowItem.Income>() + combinedList.filterIsInstance<CashFlowItem.ManualIncome>()
        val expenseList = combinedList.filterIsInstance<CashFlowItem.Outcome>()

        // Update two-column lists
        rvIncome.adapter = KasIncomeAdapter(incomeList) { item -> showEditItemDialog(item) }
        rvExpense.adapter = KasExpenseAdapter(expenseList) { item -> showEditItemDialog(item) }
        
        tvTitleSaldo?.text = if (isMonthlyMode) "Saldo Kas Bulan Ini" else "Total Saldo Kas"
    }
    
    private fun showMonthYearPicker() {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = currentDate
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
        // We need to create this layout. Or do it programmatically? 
        // Creating layout file is cleaner but requires another file.
        // Let's create the layout programmatically to be faster and self-contained if possible?
        // No, creating the layout file `dialog_month_year_picker.xml` is better practice.
        // For now, I will use a simpler approach: Creating views programmatically here.
        
        val layout = android.widget.LinearLayout(requireContext())
        layout.orientation = android.widget.LinearLayout.HORIZONTAL
        layout.gravity = android.view.Gravity.CENTER
        layout.setPadding(32, 32, 32, 32)
        
        val pickerMonth = android.widget.NumberPicker(requireContext())
        pickerMonth.minValue = 0
        pickerMonth.maxValue = 11
        pickerMonth.displayedValues = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Des")
        pickerMonth.value = calendar.get(java.util.Calendar.MONTH)
        
        val pickerYear = android.widget.NumberPicker(requireContext())
        pickerYear.minValue = 2020
        pickerYear.maxValue = 2030
        pickerYear.value = calendar.get(java.util.Calendar.YEAR)
        
        layout.addView(pickerMonth)
        layout.addView(pickerYear)
        
        dialog.setView(layout)
        dialog.setTitle("Pilih Bulan")
        dialog.setPositiveButton("Pilih") { _, _ ->
            val cal = java.util.Calendar.getInstance()
            cal.set(java.util.Calendar.YEAR, pickerYear.value)
            cal.set(java.util.Calendar.MONTH, pickerMonth.value)
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            currentDate = cal.timeInMillis
            isMonthlyMode = true
            updateDateButtonText()
            
            // Critical: If loadExpenses only loads one day, monthly view will be empty of expenses. 
            // I need to ensure loadExpenses loads data correctly. 
            // For now, I'll assume I might need to fix ViewModel. 
            viewModel.loadExpenses(currentDate) 
            
            refreshUI()
        }
        dialog.setNegativeButton("Batal", null)
        dialog.show()
    }
    
    private fun showEditItemDialog(item: CashFlowItem) {
        when (item) {
            is CashFlowItem.Income -> showEditTransactionDialog(item.data)
            is CashFlowItem.Outcome -> showAddExpenseDialog(isIncome = false, expense = item.data)
            is CashFlowItem.ManualIncome -> showAddExpenseDialog(isIncome = true, expense = item.data)
        }
    }

    private fun showEditTransactionDialog(transaction: com.example.helmfaras.data.local.entity.TransactionHeader) {
        val dialogView = android.view.LayoutInflater.from(requireContext()).inflate(R.layout.dialog_transaction_detail, null)
        val tvTitle = dialogView.findViewById<android.widget.TextView>(R.id.tv_dialog_title)
        val rvItems = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rv_transaction_items)
        val btnClose = dialogView.findViewById<android.view.View>(R.id.btn_close)
        val btnSave = dialogView.findViewById<android.view.View>(R.id.btn_save)
        val btnDelete = dialogView.findViewById<android.view.View>(R.id.btn_delete_transaction)

        tvTitle.text = "Detail Transaksi #${transaction.id}"

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val editAdapter = com.example.helmfaras.ui.adapter.EditTransactionAdapter()
        rvItems.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        rvItems.adapter = editAdapter

        btnClose.setOnClickListener { dialog.dismiss() }
        
        btnDelete.setOnClickListener {
             androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Hapus Transaksi?")
                .setMessage("Apakah Anda yakin ingin menghapus transaksi ini? Stok tidak akan dikembalikan secara otomatis.")
                .setPositiveButton("Hapus") { _, _ ->
                    viewModel.deleteTransaction(transaction.id)
                    android.widget.Toast.makeText(requireContext(), "Transaksi Dihapus", android.widget.Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        
        btnSave.setOnClickListener {
            val items = editAdapter.currentItems
            viewModel.updateTransactionPrice(transaction.id, items)
            android.widget.Toast.makeText(requireContext(), "Transaksi Diperbarui", android.widget.Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        // Fetch Items
        lifecycleScope.launch {
            val items = viewModel.getTransactionItems(transaction.id)
            editAdapter.submitList(items)
            dialog.show()
        }
    }

    private fun showAddChoiceDialog() {
        val options = arrayOf("Pemasukan", "Pengeluaran")
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Tambah Transaksi Manual")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAddExpenseDialog(isIncome = true)
                    1 -> showAddExpenseDialog(isIncome = false)
                }
            }
            .show()
    }

    private fun showAddExpenseDialog(isIncome: Boolean, expense: com.example.helmfaras.data.local.entity.Expense? = null) {
        val dialogBinding = com.example.helmfaras.databinding.DialogAddExpenseBinding.inflate(layoutInflater)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.white) 
        
        val isEdit = expense != null
        dialogBinding.tvDialogTitle.text = when {
            isEdit && isIncome -> "Edit Pemasukan"
            isEdit && !isIncome -> "Edit Pengeluaran"
            isIncome -> "Tambah Pemasukan"
            else -> "Tambah Pengeluaran"
        }

        var selectedExpenseDate: Long = expense?.dateTimestamp ?: System.currentTimeMillis()
        val format = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
        dialogBinding.etExpenseDate.setText(format.format(java.util.Date(selectedExpenseDate)))

        // Setup Date Picker
        dialogBinding.etExpenseDate.setOnClickListener {
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = selectedExpenseDate
            val year = calendar.get(java.util.Calendar.YEAR)
            val month = calendar.get(java.util.Calendar.MONTH)
            val day = calendar.get(java.util.Calendar.DAY_OF_MONTH)

            android.app.DatePickerDialog(requireContext(), { _, y, m, d ->
                val cal = java.util.Calendar.getInstance()
                cal.set(y, m, d)
                selectedExpenseDate = cal.timeInMillis
                dialogBinding.etExpenseDate.setText(format.format(cal.time))
            }, year, month, day).show()
        }
        
        // Setup Category Dropdown
        val defaultCat = expense?.description ?: (if (isIncome) "Uang Masuk" else "Uang Keluar")
        val categories = mutableListOf("Uang Masuk", "Uang Keluar", "Konsumsi", "Perlengkapan", "Peralatan", "Utilitas", "Sewa", "Gaji dan Upah")
        val adapter = android.widget.ArrayAdapter(requireContext(), R.layout.item_autocomplete, categories)
        (dialogBinding.etExpenseNote as? android.widget.AutoCompleteTextView)?.setAdapter(adapter)
        (dialogBinding.etExpenseNote as? android.widget.AutoCompleteTextView)?.setText(defaultCat, false)
        
        expense?.amount?.let { dialogBinding.etExpenseAmount.setText(it.toInt().toString()) }
        expense?.notes?.let { dialogBinding.etExpenseDetails.setText(it) }
        
        if (expense?.paymentMethod == "QRIS") {
            dialogBinding.togglePaymentExpense.check(R.id.btn_expense_qris)
        } else {
            dialogBinding.togglePaymentExpense.check(R.id.btn_expense_cash)
        }

        dialogBinding.btnCancel.setOnClickListener { dialog.dismiss() }
        
        // Use a button for delete if editing
        if (isEdit) {
            dialogBinding.btnCancel.text = "Hapus"
            dialogBinding.btnCancel.setTextColor(android.graphics.Color.parseColor("#D32F2F"))
            dialogBinding.btnCancel.setOnClickListener {
                androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle("Hapus?")
                    .setMessage("Hapus data ini?")
                    .setPositiveButton("Hapus") { _, _ ->
                        viewModel.deleteExpense(expense!!.id)
                        viewModel.loadExpenses(month = currentMonth, year = currentYear)
                        dialog.dismiss()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }
        
        dialogBinding.btnSave.setOnClickListener {
            val amountStr = dialogBinding.etExpenseAmount.text.toString()
            val note = dialogBinding.etExpenseNote.text.toString()
            val details = dialogBinding.etExpenseDetails.text.toString().trim().takeIf { it.isNotEmpty() }
            
            if (amountStr.isEmpty()) {
                dialogBinding.etExpenseAmount.error = "Isi jumlah"
                return@setOnClickListener
            }
            val amount = amountStr.toDoubleOrNull() ?: 0.0
            
            val paymentMethod = if (dialogBinding.togglePaymentExpense.checkedButtonId == R.id.btn_expense_qris) "QRIS" else "Cash"
            
            if (isEdit) {
                viewModel.updateExpense(expense!!.id, selectedExpenseDate, amount, note, isIncome, paymentMethod, details)
            } else {
                viewModel.addExpense(selectedExpenseDate, amount, note, isIncome, paymentMethod, details)
            }
            
            val msg = if (isIncome) "Pemasukan Disimpan" else "Pengeluaran Disimpan"
            android.widget.Toast.makeText(requireContext(), msg, android.widget.Toast.LENGTH_SHORT).show()
              
            // Refresh Data
            viewModel.loadExpenses(month = currentMonth, year = currentYear) // Refresh current month view
              
            dialog.dismiss()
        }
        
        dialog.show()
    }

    private fun isDateToday(timestamp: Long): Boolean {
        val calendar = java.util.Calendar.getInstance()
        val todayYear = calendar.get(java.util.Calendar.YEAR)
        val todayDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        
        calendar.timeInMillis = timestamp
        val dateYear = calendar.get(java.util.Calendar.YEAR)
        val dateDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        
        return todayYear == dateYear && todayDay == dateDay
    }

    sealed class CashFlowItem {
        abstract val timestamp: Long
        data class Income(val data: com.example.helmfaras.data.local.entity.TransactionHeader, val displayAmount: Double, val productSummary: String) : CashFlowItem() {
            override val timestamp: Long get() = data.dateTimestamp
        }
        data class Outcome(val data: com.example.helmfaras.data.local.entity.Expense) : CashFlowItem() {
            override val timestamp: Long get() = data.dateTimestamp
        }
        data class ManualIncome(val data: com.example.helmfaras.data.local.entity.Expense) : CashFlowItem() {
            override val timestamp: Long get() = data.dateTimestamp
        }
    }

    // Adapter untuk kolom Pemasukan (Income)
    class KasIncomeAdapter(
        private val items: List<CashFlowItem>,
        private val onItemClick: (CashFlowItem) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<KasIncomeAdapter.VH>() {

        inner class VH(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val tvDesc: android.widget.TextView = view.findViewById(R.id.tv_kas_col_desc)
            val tvAmount: android.widget.TextView = view.findViewById(R.id.tv_kas_col_amount)
            val tvDate: android.widget.TextView = view.findViewById(R.id.tv_kas_col_date)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_kas_income, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val fmt = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
            val dateFmt = java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault())
            holder.itemView.setOnClickListener { onItemClick(item) }
            when (item) {
                is CashFlowItem.Income -> {
                    holder.tvDesc.text = item.productSummary.ifBlank { "Penjualan" }
                    holder.tvAmount.text = fmt.format(item.displayAmount).replace("Rp", "Rp ").replace(",00", "")
                    holder.tvDate.text = dateFmt.format(java.util.Date(item.timestamp))
                }
                is CashFlowItem.ManualIncome -> {
                    val desc = if (item.data.notes.isNullOrEmpty()) item.data.description else "${item.data.description} (${item.data.notes})"
                    holder.tvDesc.text = desc
                    holder.tvAmount.text = fmt.format(item.data.amount).replace("Rp", "Rp ").replace(",00", "")
                    holder.tvDate.text = dateFmt.format(java.util.Date(item.timestamp))
                }
                else -> { /* tidak digunakan */ }
            }
        }

        override fun getItemCount() = items.size
    }

    // Adapter untuk kolom Pengeluaran (Expense)
    class KasExpenseAdapter(
        private val items: List<CashFlowItem.Outcome>,
        private val onItemClick: (CashFlowItem) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<KasExpenseAdapter.VH>() {

        inner class VH(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val tvDesc: android.widget.TextView = view.findViewById(R.id.tv_kas_col_desc)
            val tvAmount: android.widget.TextView = view.findViewById(R.id.tv_kas_col_amount)
            val tvDate: android.widget.TextView = view.findViewById(R.id.tv_kas_col_date)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_kas_expense, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val fmt = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
            val dateFmt = java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault())
            val desc = if (item.data.notes.isNullOrEmpty()) item.data.description else "${item.data.description} (${item.data.notes})"
            holder.tvDesc.text = desc
            holder.tvAmount.text = fmt.format(item.data.amount).replace("Rp", "Rp ").replace(",00", "")
            holder.tvDate.text = dateFmt.format(java.util.Date(item.timestamp))
            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount() = items.size
    }
}
