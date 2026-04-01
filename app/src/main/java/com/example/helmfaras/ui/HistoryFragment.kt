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
import com.example.helmfaras.R
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.example.helmfaras.databinding.ActivityHistoryBinding

class HistoryFragment : Fragment() {
    private var _binding: ActivityHistoryBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    private var selectedDateTimestamp: Long? = null
    private var isDpFilterActive: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        val db = AppDatabase.getDatabase(requireContext())
        val repository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]

        binding.btnBack.visibility = View.GONE

        // Setup RecyclerView
        binding.rvHistory.layoutManager = LinearLayoutManager(requireContext())
        val adapter = com.example.helmfaras.ui.adapter.HistoryAdapter { transactionHeader ->
            showEditDialog(transactionHeader)
        }
        adapter.onPrintClick = { transactionHeader ->
            printTransaction(transactionHeader)
        }
        binding.rvHistory.adapter = adapter
        
        viewModel.transactionHistory.observe(viewLifecycleOwner) { history ->
            adapter.submitList(history)
        }
        
        // Initial Load: bulan berjalan
        val cal = java.util.Calendar.getInstance()
        viewModel.loadHistoryByMonth(cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.YEAR))
        
        // Filter Tanggal
        binding.btnFilterDate.setOnClickListener {
            if (!isDpFilterActive) showFilterChoiceDialog()
        }
        
        binding.btnClearFilter.setOnClickListener {
            selectedDateTimestamp = null
            binding.btnFilterDate.text = "Filter Tanggal"
            binding.btnClearFilter.visibility = android.view.View.GONE
            val calNow = java.util.Calendar.getInstance()
            viewModel.loadHistoryByMonth(calNow.get(java.util.Calendar.MONTH), calNow.get(java.util.Calendar.YEAR))
        }

        // Chip Filter DP toggle
        binding.chipFilterDp.setOnCheckedChangeListener { _, isChecked ->
            isDpFilterActive = isChecked
            if (isChecked) {
                // Nonaktifkan filter tanggal dulu
                selectedDateTimestamp = null
                binding.btnFilterDate.text = "Filter Tanggal"
                binding.btnClearFilter.visibility = android.view.View.GONE
                // Load hanya DP belum lunas
                viewModel.loadPendingDpTransactions()
            } else {
                // Kembali ke tampilan bulan berjalan
                val calNow = java.util.Calendar.getInstance()
                viewModel.loadHistoryByMonth(calNow.get(java.util.Calendar.MONTH), calNow.get(java.util.Calendar.YEAR))
            }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun showFilterChoiceDialog() {
        val options = arrayOf("Pilih Tanggal (Harian)", "Pilih Bulan (Bulanan)")
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Mode Filter")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showDatePicker()
                    1 -> showMonthPicker()
                }
            }
            .show()
    }

    private fun showDatePicker() {
        val calendar = java.util.Calendar.getInstance()
        val year = calendar.get(java.util.Calendar.YEAR)
        val month = calendar.get(java.util.Calendar.MONTH)
        val day = calendar.get(java.util.Calendar.DAY_OF_MONTH)

        val datePickerDialog = android.app.DatePickerDialog(requireContext(), { _, selectedYear, selectedMonth, selectedDay ->
            val selectedCalendar = java.util.Calendar.getInstance()
            selectedCalendar.set(selectedYear, selectedMonth, selectedDay)
            val timestamp = selectedCalendar.timeInMillis
            
            selectedDateTimestamp = timestamp
            
            val format = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
            binding.btnFilterDate.text = format.format(selectedCalendar.time)
            binding.btnClearFilter.visibility = android.view.View.VISIBLE
            
            viewModel.loadHistory(timestamp)
            
        }, year, month, day)
        
        datePickerDialog.show()
    }

    private fun showMonthPicker() {
        val dialogView = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(50, 50, 50, 50)
        }

        val monthPicker = android.widget.NumberPicker(requireContext()).apply {
            minValue = 0
            maxValue = 11
            displayedValues = arrayOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
            value = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)
        }

        val yearPicker = android.widget.NumberPicker(requireContext()).apply {
            minValue = 2020
            maxValue = 2030
            value = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        }

        dialogView.addView(monthPicker)
        dialogView.addView(yearPicker)

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Pilih Bulan")
            .setView(dialogView)
            .setPositiveButton("Terapkan") { _, _ ->
                val month = monthPicker.value
                val year = yearPicker.value
                val monthName = monthPicker.displayedValues[month]
                
                binding.btnFilterDate.text = "$monthName $year"
                binding.btnClearFilter.visibility = android.view.View.VISIBLE
                
                viewModel.loadHistoryByMonth(month, year)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showEditDialog(transaction: com.example.helmfaras.data.local.entity.TransactionHeader) {
        val dialogView = android.view.LayoutInflater.from(requireContext()).inflate(R.layout.dialog_transaction_detail, null)
        val tvTitle = dialogView.findViewById<android.widget.TextView>(R.id.tv_dialog_title)
        val rvItems = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rv_transaction_items)
        val btnClose = dialogView.findViewById<android.view.View>(R.id.btn_close)
        val btnSave = dialogView.findViewById<android.view.View>(R.id.btn_save)
        val btnDelete = dialogView.findViewById<android.view.View>(R.id.btn_delete_transaction)
        val layoutDpStatus = dialogView.findViewById<android.view.View>(R.id.layout_dp_status)
        val tvDpStatus = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_status)
        val btnLunasi = dialogView.findViewById<android.widget.Button>(R.id.btn_lunasi_dp)

        tvTitle.text = "Detail Transaksi #${transaction.id}"

        // Tampilkan banner DP jika belum lunas
        if (!transaction.isPaidOff) {
            layoutDpStatus.visibility = android.view.View.VISIBLE
            val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
            val sisa = transaction.totalAmount - transaction.dpAmount
            val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }
            tvDpStatus.text = "⏳ DP — Belum Lunas\nDP: ${formatRp(transaction.dpAmount)}  |  Sisa: ${formatRp(sisa)}"
        } else {
            layoutDpStatus.visibility = android.view.View.GONE
        }

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)

        val editAdapter = com.example.helmfaras.ui.adapter.EditTransactionAdapter()
        rvItems.layoutManager = LinearLayoutManager(requireContext())
        rvItems.adapter = editAdapter

        btnClose.setOnClickListener { dialog.dismiss() }
        
        btnDelete.setOnClickListener {
             androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Hapus Transaksi?")
                .setMessage("Apakah Anda yakin ingin menghapus transaksi ini? Stok tidak akan dikembalikan secara otomatis (fitur belum tersedia).")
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

        // Tombol Lunasi DP
        btnLunasi.setOnClickListener {
            showLunasiDpDialog(transaction, dialog)
        }

        // Fetch Items
        lifecycleScope.launch {
            val items = viewModel.getTransactionItems(transaction.id)
            editAdapter.submitList(items)
            dialog.show()
        }
    }

    private fun showLunasiDpDialog(
        transaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        parentDialog: androidx.appcompat.app.AlertDialog
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }
        val sisa = transaction.totalAmount - transaction.dpAmount

        val options = arrayOf("Cash", "QRIS")

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Lunasi #${transaction.id}  •  Sisa: ${formatRp(sisa)}")
            .setItems(options) { _, which ->
                val method = options[which]
                viewModel.lunasiDP(
                    headerId = transaction.id,
                    totalAmount = transaction.totalAmount,
                    dpAmount = transaction.dpAmount,
                    sisaPaymentMethod = method
                ) {
                    activity?.runOnUiThread {
                        android.widget.Toast.makeText(
                            requireContext(),
                            "✅ Transaksi #${transaction.id} telah lunas!",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        parentDialog.dismiss()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun printTransaction(transaction: com.example.helmfaras.data.local.entity.TransactionHeader) {
        lifecycleScope.launch {
            val items = viewModel.getTransactionItems(transaction.id)
            com.example.helmfaras.utils.PrintHelper.showPrintPreview(
                requireContext(),
                transaction,
                items.map { it.item }
            )
        }
    }
}
