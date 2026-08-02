package com.example.helmfaras.ui

import com.example.helmfaras.utils.CurrencyUtils
import com.example.helmfaras.utils.SecurityUtils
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
        val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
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
                refreshData()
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
                            
                            refreshData()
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
            
            refreshData()
        }

        view.findViewById<com.google.android.material.floatingactionbutton.FloatingActionButton>(R.id.fab_add_cash).setOnClickListener {
             showAddChoiceDialog()
        }

        // Initial data loading using refreshData()
        refreshData()
    }
    
    private fun updateDateButtonText() {
        if (isMonthlyMode) {
            val format = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            btnFilterDate.text = format.format(java.util.Date(currentDate))
            btnClearDate.visibility = View.VISIBLE
        } else {
            val format = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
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

    private fun refreshData() {
        updateDateButtonText()
        if (selectedFilter == "Cash") {
            if (isMonthlyMode) {
                viewModel.loadExpenses(month = currentMonth, year = currentYear)
            } else {
                if (isSameDay(currentDate, System.currentTimeMillis())) {
                    viewModel.loadHistory()
                    viewModel.loadExpenses()
                } else {
                    viewModel.loadExpenses(currentDate)
                }
            }
        } else {
            if (isMonthlyMode) {
                viewModel.loadHistory(month = currentMonth, year = currentYear)
                viewModel.loadExpenses(month = currentMonth, year = currentYear)
            } else {
                viewModel.loadHistory(date = currentDate)
                viewModel.loadExpenses(date = currentDate)
            }
        }
    }

    private fun refreshUI() {
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        var totalIncome = 0.0
        var totalExpense = 0.0
        val combinedList = mutableListOf<CashFlowItem>()
        
        // Cutoff untuk 5 hari terakhir (sama dengan loadHistory())
        val fiveDayCutoff = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, -4)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val isFilterActive = isMonthlyMode || btnClearDate.visibility == View.VISIBLE

        if (selectedFilter == "Cash") {
            // Cash Logic - Ranged for Cards, All-Time for Saldo
            
            // 1. Everything with Cash component (Normal Cash, Mix, DP-Cash)
            val cashTransactions = currentTransactions.filter { 
                it.header.cashAmount > 0
            }
            
            // Expenses & Manual Income (Cash - In loaded range)
            val filteredAllExpenses = currentExpenses.filter { 
                it.paymentMethod.equals("Cash", ignoreCase = true)
            }
            
            // Split: pengeluaran tampil 30 hari terakhir, pemasukan manual hanya 5 hari
            val realExpensesLocal = filteredAllExpenses.filter { !it.isIncome }
            val manualIncomeLocal = filteredAllExpenses.filter { it.isIncome && it.dateTimestamp >= fiveDayCutoff }
            
            cashTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.cashAmount, it.productSummary)) }
            realExpensesLocal.forEach { combinedList.add(CashFlowItem.Outcome(it)) }
            manualIncomeLocal.forEach { combinedList.add(CashFlowItem.ManualIncome(it)) }
            
            // Calculate Sums for Visible Cards
            val rangeIncome = combinedList.filterIsInstance<CashFlowItem.Income>().sumOf { it.displayAmount } + 
                              combinedList.filterIsInstance<CashFlowItem.ManualIncome>().sumOf { it.data.amount }
            val rangeExpense = combinedList.filterIsInstance<CashFlowItem.Outcome>().sumOf { it.data.amount }
            
            totalIncome = rangeIncome
            totalExpense = rangeExpense
            
            tvLabelIncome?.text = "Riwayat Pemasukan (Cash)" 
            btnFilterDate.visibility = View.VISIBLE
            updateDateButtonText() // Restore visibility based on date
        } else {
            // QRIS Logic - STILL DAILY/MONTHLY
            btnFilterDate.visibility = View.VISIBLE
            updateDateButtonText() // Restore visibility based on date

            // 1. Everything with QRIS component (Normal QRIS, Mix, DP-QRIS)
            val qrisTransactions = currentTransactions.filter { 
                it.header.qrisAmount > 0
            }
            
            totalIncome = qrisTransactions.sumOf { it.header.qrisAmount }
            
            // Expenses & Manual Income (QRIS)
            val filteredAllExpenses = currentExpenses.filter { 
                    it.paymentMethod.equals("QRIS", ignoreCase = true)
            }
            // Split
            val realExpenses = filteredAllExpenses.filter { !it.isIncome }
            val manualIncome = filteredAllExpenses.filter { it.isIncome }
            
            totalExpense = realExpenses.sumOf { it.amount }
            val totalManualIncome = manualIncome.sumOf { it.amount }
            totalIncome += totalManualIncome
            
            qrisTransactions.forEach { combinedList.add(CashFlowItem.Income(it.header, it.header.qrisAmount, it.productSummary)) }
            realExpenses.forEach { combinedList.add(CashFlowItem.Outcome(it)) }
            manualIncome.forEach { combinedList.add(CashFlowItem.ManualIncome(it)) }
            
            tvLabelIncome?.text = "Pemasukan (QRIS + Mix)" 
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
        
        // Set dynamic title saldo based on selected filter
        if (selectedFilter == "Cash") {
            tvTitleSaldo?.text = if (isMonthlyMode) "Saldo Kas Bulan Ini" else "Total Saldo Kas"
        } else {
            tvTitleSaldo?.text = if (isMonthlyMode) "Saldo QRIS Bulan Ini" else "Total Saldo QRIS"
        }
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
            currentMonth = pickerMonth.value
            currentYear = pickerYear.value
            val cal = java.util.Calendar.getInstance()
            cal.set(java.util.Calendar.YEAR, currentYear)
            cal.set(java.util.Calendar.MONTH, currentMonth)
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            currentDate = cal.timeInMillis
            isMonthlyMode = true
            
            refreshData()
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
        val layoutDpStatus = dialogView.findViewById<android.view.View>(R.id.layout_dp_status)
        val btnTukarBarang = dialogView.findViewById<android.view.View>(R.id.btn_tukar_barang)

        // Hide DP payoff and Exchange buttons in Kas fragment
        layoutDpStatus.visibility = android.view.View.GONE
        btnTukarBarang.visibility = android.view.View.GONE

        // Bind New Edit Views
        val tvEditDate = dialogView.findViewById<android.widget.TextView>(R.id.tv_edit_date)
        val spinnerCashier = dialogView.findViewById<android.widget.Spinner>(R.id.spinner_edit_cashier)
        val spinnerPaymentMethod = dialogView.findViewById<android.widget.Spinner>(R.id.spinner_edit_payment_method)
        val layoutMixAmounts = dialogView.findViewById<android.view.View>(R.id.layout_edit_mix_amounts)
        val etCash = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_cash_amount)
        val etQris = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_qris_amount)
        val etNotes = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_notes)

        tvTitle.text = "Detail Transaksi #${transaction.id}"

        // Date Picker Setup
        var tempSelectedDate = transaction.dateTimestamp
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy HH:mm", java.util.Locale.getDefault())
        tvEditDate.text = sdf.format(java.util.Date(tempSelectedDate))
        
        tvEditDate.setOnClickListener {
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = tempSelectedDate
            
            android.app.DatePickerDialog(requireContext(), { _, year, month, day ->
                val timeCalendar = java.util.Calendar.getInstance()
                timeCalendar.timeInMillis = tempSelectedDate
                
                android.app.TimePickerDialog(requireContext(), { _, hour, minute ->
                    val resultCalendar = java.util.Calendar.getInstance()
                    resultCalendar.set(year, month, day, hour, minute)
                    tempSelectedDate = resultCalendar.timeInMillis
                    tvEditDate.text = sdf.format(resultCalendar.time)
                }, timeCalendar.get(java.util.Calendar.HOUR_OF_DAY), timeCalendar.get(java.util.Calendar.MINUTE), true).show()
                
            }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH), calendar.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }

        // Cashier Spinner Setup
        val cashiers = arrayOf("Admin", "Intan", "Gina")
        val cashierAdapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, cashiers)
        cashierAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCashier.adapter = cashierAdapter
        val cashierIndex = cashiers.indexOf(transaction.cashierName)
        if (cashierIndex != -1) spinnerCashier.setSelection(cashierIndex)

        // Payment Method Spinner Setup
        val paymentMethods = if (transaction.isPaidOff) {
            arrayOf("Cash", "QRIS", "Mix")
        } else {
            arrayOf("DP-Cash", "DP-QRIS")
        }
        val paymentAdapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, paymentMethods)
        paymentAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerPaymentMethod.adapter = paymentAdapter
        val paymentIndex = paymentMethods.indexOf(transaction.paymentMethod)
        if (paymentIndex != -1) spinnerPaymentMethod.setSelection(paymentIndex)

        // Setup currency formatter for Mix inputs
        com.example.helmfaras.utils.CurrencyUtils.setupCurrencyFormat(etCash)
        com.example.helmfaras.utils.CurrencyUtils.setupCurrencyFormat(etQris)

        // Adapter to calculate item list
        val editAdapter = com.example.helmfaras.ui.adapter.EditTransactionAdapter()

        spinnerPaymentMethod.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                val selected = paymentMethods[position]
                if (selected == "Mix") {
                    layoutMixAmounts.visibility = android.view.View.VISIBLE
                    if (transaction.paymentMethod == "Mix") {
                        etCash.setText(com.example.helmfaras.utils.CurrencyUtils.formatIndonesian(transaction.cashAmount))
                        etQris.setText(com.example.helmfaras.utils.CurrencyUtils.formatIndonesian(transaction.qrisAmount))
                    } else {
                        var newTotal = 0.0
                        editAdapter.currentItems.forEach { newTotal += (it.priceSnapshot * it.quantity) }
                        etCash.setText(com.example.helmfaras.utils.CurrencyUtils.formatIndonesian(newTotal))
                        etQris.setText("0")
                    }
                } else {
                    layoutMixAmounts.visibility = android.view.View.GONE
                }
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        // Set notes input
        etNotes.setText(transaction.notes ?: "")

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)

        rvItems.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        rvItems.adapter = editAdapter

        btnClose.setOnClickListener { dialog.dismiss() }
        
        btnDelete.setOnClickListener {
            SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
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
        }
        
        btnSave.setOnClickListener {
            val items = editAdapter.currentItems
            val selectedCashier = spinnerCashier.selectedItem.toString()
            val selectedPaymentMethod = spinnerPaymentMethod.selectedItem.toString()
            val notesText = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
            
            var newTotal = 0.0
            items.forEach { newTotal += (it.priceSnapshot * it.quantity) }
            
            var cashAmt = 0.0
            var qrisAmt = 0.0
            
            when (selectedPaymentMethod) {
                "Cash" -> {
                    cashAmt = newTotal
                    qrisAmt = 0.0
                }
                "QRIS" -> {
                    cashAmt = 0.0
                    qrisAmt = newTotal
                }
                "Mix" -> {
                    val cashInput = com.example.helmfaras.utils.CurrencyUtils.cleanNumberString(etCash.text.toString()).toDoubleOrNull() ?: 0.0
                    val qrisInput = com.example.helmfaras.utils.CurrencyUtils.cleanNumberString(etQris.text.toString()).toDoubleOrNull() ?: 0.0
                    
                    if (kotlin.math.abs((cashInput + qrisInput) - newTotal) > 0.01) {
                        android.widget.Toast.makeText(requireContext(), "Total Cash + QRIS harus sama dengan total transaksi (Rp " + com.example.helmfaras.utils.CurrencyUtils.formatIndonesian(newTotal) + ")", android.widget.Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    cashAmt = cashInput
                    qrisAmt = qrisInput
                }
                "DP-Cash" -> {
                    cashAmt = transaction.dpAmount
                    qrisAmt = 0.0
                }
                "DP-QRIS" -> {
                    cashAmt = 0.0
                    qrisAmt = transaction.dpAmount
                }
            }
            
            SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
                viewModel.updateTransaction(
                    headerId = transaction.id,
                    newDateTimestamp = tempSelectedDate,
                    newCashierName = selectedCashier,
                    newPaymentMethod = selectedPaymentMethod,
                    newCashAmount = cashAmt,
                    newQrisAmount = qrisAmt,
                    newNotes = notesText,
                    items = items
                )
                android.widget.Toast.makeText(requireContext(), "Transaksi Diperbarui", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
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
        val categories = mutableListOf("Uang Masuk", "Uang Keluar", "Konsumsi", "Ongkos Pengiriman", "Operasional", "Peralatan", "Sewa", "Gaji dan Upah")
        val adapter = android.widget.ArrayAdapter(requireContext(), R.layout.item_autocomplete, categories)
        (dialogBinding.etExpenseNote as? android.widget.AutoCompleteTextView)?.setAdapter(adapter)
        (dialogBinding.etExpenseNote as? android.widget.AutoCompleteTextView)?.setText(defaultCat, false)
        
        expense?.amount?.let { dialogBinding.etExpenseAmount.setText(CurrencyUtils.formatIndonesian(it)) }
        expense?.notes?.let { dialogBinding.etExpenseDetails.setText(it) }
        
        CurrencyUtils.setupCurrencyFormat(dialogBinding.etExpenseAmount)
        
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
                SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
                    androidx.appcompat.app.AlertDialog.Builder(requireContext())
                        .setTitle("Hapus?")
                        .setMessage("Hapus data ini?")
                        .setPositiveButton("Hapus") { _, _ ->
                            viewModel.deleteExpense(expense!!.id)
                            refreshData()
                            dialog.dismiss()
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                }
            }
        }
        
        dialogBinding.btnSave.setOnClickListener {
            val amountStr = CurrencyUtils.cleanNumberString(dialogBinding.etExpenseAmount.text.toString())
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
            refreshData()
              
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
            val fmt = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            val dateFmt = java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault())
            holder.itemView.setOnClickListener { onItemClick(item) }
            when (item) {
                is CashFlowItem.Income -> {
                    val summary = item.productSummary.ifBlank { "Penjualan" }
                    val desc = if (item.data.notes.isNullOrEmpty()) summary else "$summary (${item.data.notes})"
                    holder.tvDesc.text = desc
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
            val fmt = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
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
