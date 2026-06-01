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

    private val requestBluetoothPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.entries.all { it.value }
        if (granted) {
            com.example.helmfaras.utils.PrintHelper.openPrinterSettings(requireContext())
        } else {
            android.widget.Toast.makeText(requireContext(), "Izin Bluetooth diperlukan untuk menyambung ke printer", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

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
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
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

        binding.btnPrinterSettingsHistory.setOnClickListener {
            if (com.example.helmfaras.utils.BluetoothPrintHelper.isPermissionGranted(requireContext())) {
                com.example.helmfaras.utils.PrintHelper.openPrinterSettings(requireContext())
            } else {
                requestBluetoothPermissions()
            }
        }
    }

    private fun requestBluetoothPermissions() {
        val permissions = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            arrayOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                android.Manifest.permission.BLUETOOTH,
                android.Manifest.permission.BLUETOOTH_ADMIN,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        requestBluetoothPermissionLauncher.launch(permissions)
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
        val tvNotes = dialogView.findViewById<android.widget.TextView>(R.id.tv_dialog_notes)
        val layoutDpStatus = dialogView.findViewById<android.view.View>(R.id.layout_dp_status)
        val tvDpStatus = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_status)
        val btnLunasi = dialogView.findViewById<android.widget.Button>(R.id.btn_lunasi_dp)
        val btnTukarBarang = dialogView.findViewById<android.widget.Button>(R.id.btn_tukar_barang)

        tvTitle.text = "Detail Transaksi #${transaction.id}"
        
        if (!transaction.notes.isNullOrEmpty()) {
            tvNotes.text = "Catatan: ${transaction.notes}"
            tvNotes.visibility = android.view.View.VISIBLE
        } else {
            tvNotes.visibility = android.view.View.GONE
        }

        // Tampilkan banner DP jika belum lunas
        if (!transaction.isPaidOff) {
            layoutDpStatus.visibility = android.view.View.VISIBLE
            val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            val sisa = transaction.totalAmount - transaction.dpAmount
            val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }
            tvDpStatus.text = "⏳ DP — Belum Lunas\nDP: ${formatRp(transaction.dpAmount)}  |  Sisa: ${formatRp(sisa)}"
        } else {
            layoutDpStatus.visibility = android.view.View.GONE
        }

        // Tampilkan tombol Tukar Barang hanya untuk transaksi lunas & bukan transaksi tukar
        if (transaction.isPaidOff && !transaction.isExchange) {
            btnTukarBarang.visibility = android.view.View.VISIBLE
        } else {
            btnTukarBarang.visibility = android.view.View.GONE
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

        // Tombol Tukar Barang
        btnTukarBarang.setOnClickListener {
            lifecycleScope.launch {
                val items = viewModel.getTransactionItems(transaction.id)
                if (items.isEmpty()) {
                    android.widget.Toast.makeText(requireContext(), "Tidak ada item di transaksi ini", android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                dialog.dismiss()
                showExchangeStep1Dialog(transaction, items.map { it.item })
            }
        }

        // Fetch Items
        lifecycleScope.launch {
            val items = viewModel.getTransactionItems(transaction.id)
            editAdapter.submitList(items)
            dialog.show()
        }
    }

    // === TUKAR BARANG — Step 1: Pilih item yang akan ditukar ===
    private fun showExchangeStep1Dialog(
        originalTransaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        items: List<com.example.helmfaras.data.local.entity.TransactionItem>
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }

        // Build label untuk setiap item: "KYT NFR [Merah - L] x2 — Rp 350.000"
        val itemLabels = items.map { item ->
            val label = "${item.productNameSnapshot} [${item.variantSnapshot}] x${item.quantity} — ${formatRp(item.priceSnapshot * item.quantity)}"
            label
        }.toTypedArray()

        val checkedItems = BooleanArray(items.size) { false }

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🔄 Tukar Barang\nPilih item yang ditukar:")
            .setMultiChoiceItems(itemLabels, checkedItems) { _, which, isChecked ->
                checkedItems[which] = isChecked
            }
            .setPositiveButton("Lanjut →") { _, _ ->
                val selectedItems = items.filterIndexed { index, _ -> checkedItems[index] }
                if (selectedItems.isEmpty()) {
                    android.widget.Toast.makeText(requireContext(), "Pilih minimal 1 item", android.widget.Toast.LENGTH_SHORT).show()
                    showExchangeStep1Dialog(originalTransaction, items)
                    return@setPositiveButton
                }
                showExchangeStep2Dialog(originalTransaction, selectedItems)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // === TUKAR BARANG — Step 2: Keranjang Produk Pengganti (bisa banyak) ===
    private fun showExchangeStep2Dialog(
        originalTransaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        oldItems: List<com.example.helmfaras.data.local.entity.TransactionItem>,
        exchangeCart: MutableList<MainViewModel.ExchangeNewItem> = mutableListOf()
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }
        val oldTotal = oldItems.sumOf { it.priceSnapshot * it.quantity }

        // Build dialog container
        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(56, 32, 56, 16)
        }

        // Header info barang lama
        val tvLama = android.widget.TextView(requireContext()).apply {
            text = "📦 Barang Lama:\n" + oldItems.joinToString("\n") {
                "  • ${it.productNameSnapshot} [${it.variantSnapshot}] x${it.quantity} = ${formatRp(it.priceSnapshot * it.quantity)}"
            } + "\n  Total: ${formatRp(oldTotal)}"
            textSize = 12f
            setTextColor(android.graphics.Color.parseColor("#555555"))
            setPadding(0, 0, 0, 16)
        }
        container.addView(tvLama)

        // Divider
        val divider = android.view.View(requireContext()).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(android.graphics.Color.parseColor("#E0E0E0"))
        }
        container.addView(divider)

        // Header keranjang baru
        val tvNewHeader = android.widget.TextView(requireContext()).apply {
            text = "🛒 Produk Pengganti:"
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 16, 0, 8)
            setTextColor(android.graphics.Color.parseColor("#212121"))
        }
        container.addView(tvNewHeader)

        // Tampilkan isi keranjang atau pesan kosong
        if (exchangeCart.isEmpty()) {
            val tvEmpty = android.widget.TextView(requireContext()).apply {
                text = "  Belum ada produk dipilih. Tekan tombol di bawah."
                textSize = 13f
                setTextColor(android.graphics.Color.parseColor("#9E9E9E"))
                setPadding(0, 0, 0, 8)
            }
            container.addView(tvEmpty)
        } else {
            exchangeCart.forEachIndexed { idx, item ->
                val varLabel = when {
                    item.variant.color.isNotEmpty() && item.variant.size.isNotEmpty() -> "${item.variant.color} - ${item.variant.size}"
                    item.variant.color.isNotEmpty() -> item.variant.color
                    item.variant.size.isNotEmpty() -> item.variant.size
                    else -> "Default"
                }
                val tvItem = android.widget.TextView(requireContext()).apply {
                    text = "  ${idx + 1}. ${item.productName} [$varLabel] x${item.qty}\n     = ${formatRp(item.price * item.qty)}"
                    textSize = 13f
                    setTextColor(android.graphics.Color.parseColor("#212121"))
                    setPadding(0, 4, 0, 4)
                }
                container.addView(tvItem)
            }

            val newTotal = exchangeCart.sumOf { it.price * it.qty }
            val selisih = newTotal - oldTotal
            val selisihText = when {
                selisih > 0  -> "➕ Pembeli bayar: ${formatRp(selisih)}"
                selisih < 0  -> "➖ Kembalian ke pembeli: ${formatRp(-selisih)}"
                else         -> "✅ Harga sama persis"
            }
            val tvSelisih = android.widget.TextView(requireContext()).apply {
                text = "\nTotal Baru: ${formatRp(newTotal)}\n$selisihText"
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(if (selisih >= 0) android.graphics.Color.parseColor("#1565C0") else android.graphics.Color.parseColor("#C62828"))
                setPadding(0, 8, 0, 8)
            }
            container.addView(tvSelisih)
        }

        // Tombol Tambah Produk
        val btnTambah = android.widget.Button(requireContext()).apply {
            text = "+ Tambah Produk Pengganti"
            setBackgroundColor(android.graphics.Color.parseColor("#1565C0"))
            setTextColor(android.graphics.Color.WHITE)
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 16 }
        }
        container.addView(btnTambah)

        val scrollView = android.widget.ScrollView(requireContext())
        scrollView.addView(container)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🔄 Tukar Barang — Produk Pengganti")
            .setView(scrollView)
            .setPositiveButton("Lanjut ke Konfirmasi →") { _, _ ->
                if (exchangeCart.isEmpty()) {
                    android.widget.Toast.makeText(requireContext(), "Tambahkan minimal 1 produk pengganti", android.widget.Toast.LENGTH_SHORT).show()
                    showExchangeStep2Dialog(originalTransaction, oldItems, exchangeCart)
                    return@setPositiveButton
                }
                showExchangeConfirmDialog(originalTransaction, oldItems, exchangeCart)
            }
            .setNegativeButton("← Kembali") { _, _ ->
                showExchangeStep1Dialog(originalTransaction, oldItems)
            }
            .create()

        btnTambah.setOnClickListener {
            dialog.dismiss()
            showProductPickerForExchange(originalTransaction, oldItems, exchangeCart)
        }

        dialog.show()
    }

    // === Sub-dialog: Pilih produk untuk ditambah ke keranjang tukar ===
    private fun showProductPickerForExchange(
        originalTransaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        oldItems: List<com.example.helmfaras.data.local.entity.TransactionItem>,
        exchangeCart: MutableList<MainViewModel.ExchangeNewItem>
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }

        lifecycleScope.launch {
            val masters = viewModel.getAllMasters()
            val allVariants = viewModel.getAllVariants()

            val masterLabels = masters.map { master ->
                val minPrice = allVariants.filter { it.masterId == master.id }.minOfOrNull { it.price } ?: 0.0
                "${master.brand} ${master.modelName} — mulai ${formatRp(minPrice)}"
            }.toTypedArray()

            var selectedMasterIndex = -1

            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Pilih Produk Pengganti")
                .setSingleChoiceItems(masterLabels, -1) { _, which -> selectedMasterIndex = which }
                .setPositiveButton("Pilih Varian →") { _, _ ->
                    if (selectedMasterIndex == -1) {
                        android.widget.Toast.makeText(requireContext(), "Pilih produk dulu", android.widget.Toast.LENGTH_SHORT).show()
                        showProductPickerForExchange(originalTransaction, oldItems, exchangeCart)
                        return@setPositiveButton
                    }
                    val selectedMaster = masters[selectedMasterIndex]
                    val variants = allVariants.filter { it.masterId == selectedMaster.id }

                    val variantLabels = variants.map { v ->
                        val vl = when {
                            v.color.isNotEmpty() && v.size.isNotEmpty() -> "${v.color} - ${v.size}"
                            v.color.isNotEmpty() -> v.color
                            v.size.isNotEmpty() -> v.size
                            else -> "Default"
                        }
                        "$vl — ${formatRp(v.price)}"
                    }.toTypedArray()

                    var selectedVariantIndex = -1

                    androidx.appcompat.app.AlertDialog.Builder(requireContext())
                        .setTitle("${selectedMaster.brand} ${selectedMaster.modelName}\nPilih Varian:")
                        .setSingleChoiceItems(variantLabels, -1) { _, which -> selectedVariantIndex = which }
                        .setPositiveButton("Tentukan Qty & Harga →") { _, _ ->
                            if (selectedVariantIndex == -1) {
                                android.widget.Toast.makeText(requireContext(), "Pilih varian dulu", android.widget.Toast.LENGTH_SHORT).show()
                                return@setPositiveButton
                            }
                            val selectedVariant = variants[selectedVariantIndex]
                            val masterName = "${selectedMaster.brand} ${selectedMaster.modelName}"
                            showQtyPricePickerForExchange(originalTransaction, oldItems, exchangeCart, selectedVariant, masterName)
                        }
                        .setNegativeButton("← Kembali") { _, _ ->
                            showProductPickerForExchange(originalTransaction, oldItems, exchangeCart)
                        }
                        .show()
                }
                .setNegativeButton("← Kembali") { _, _ ->
                    showExchangeStep2Dialog(originalTransaction, oldItems, exchangeCart)
                }
                .show()
        }
    }

    // === Sub-dialog: Atur jumlah & harga produk baru ===
    private fun showQtyPricePickerForExchange(
        originalTransaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        oldItems: List<com.example.helmfaras.data.local.entity.TransactionItem>,
        exchangeCart: MutableList<MainViewModel.ExchangeNewItem>,
        variant: com.example.helmfaras.data.local.entity.ProductVariant,
        productName: String
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }
        val varLabel = when {
            variant.color.isNotEmpty() && variant.size.isNotEmpty() -> "${variant.color} - ${variant.size}"
            variant.color.isNotEmpty() -> variant.color
            variant.size.isNotEmpty() -> variant.size
            else -> "Default"
        }

        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(60, 32, 60, 16)
        }

        val tvInfo = android.widget.TextView(requireContext()).apply {
            text = "$productName [$varLabel]\nHarga: ${formatRp(variant.price)}"
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 16)
        }
        container.addView(tvInfo)

        // Edit harga
        val tilHarga = com.google.android.material.textfield.TextInputLayout(requireContext()).apply { hint = "Harga (Rp)" }
        val etHarga = com.google.android.material.textfield.TextInputEditText(requireContext()).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(variant.price.toLong().toString())
        }
        tilHarga.addView(etHarga)
        container.addView(tilHarga)

        // Qty picker
        val layoutQty = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 16, 0, 8)
        }
        val tvQtyLabel = android.widget.TextView(requireContext()).apply {
            text = "Jumlah:"
            textSize = 14f
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnMinus = android.widget.Button(requireContext()).apply { text = "−"; textSize = 18f }
        val tvQty = android.widget.TextView(requireContext()).apply {
            text = "1"; textSize = 16f; textAlignment = android.view.View.TEXT_ALIGNMENT_CENTER; setPadding(24, 0, 24, 0)
        }
        val btnPlus = android.widget.Button(requireContext()).apply { text = "+"; textSize = 18f }
        var qty = 1
        btnMinus.setOnClickListener { if (qty > 1) { qty--; tvQty.text = qty.toString() } }
        btnPlus.setOnClickListener { qty++; tvQty.text = qty.toString() }
        layoutQty.addView(tvQtyLabel); layoutQty.addView(btnMinus); layoutQty.addView(tvQty); layoutQty.addView(btnPlus)
        container.addView(layoutQty)

        val scrollView = android.widget.ScrollView(requireContext())
        scrollView.addView(container)

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Atur Produk Pengganti")
            .setView(scrollView)
            .setPositiveButton("Tambah ke Keranjang ✓") { _, _ ->
                val harga = etHarga.text.toString().toLongOrNull()?.toDouble() ?: variant.price
                exchangeCart.add(MainViewModel.ExchangeNewItem(variant, productName, harga, qty))
                showExchangeStep2Dialog(originalTransaction, oldItems, exchangeCart)
            }
            .setNegativeButton("← Kembali") { _, _ ->
                showProductPickerForExchange(originalTransaction, oldItems, exchangeCart)
            }
            .show()
    }

    // === TUKAR BARANG — Step 3: Konfirmasi & Metode Bayar ===
    private fun showExchangeConfirmDialog(
        originalTransaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        oldItems: List<com.example.helmfaras.data.local.entity.TransactionItem>,
        exchangeCart: List<MainViewModel.ExchangeNewItem>
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amt: Double -> nf.format(amt).replace("Rp", "Rp ").replace(",00", "") }

        val oldTotal = oldItems.sumOf { it.priceSnapshot * it.quantity }
        val newTotal = exchangeCart.sumOf { it.price * it.qty }
        val selisih = newTotal - oldTotal
        val absSelisih = kotlin.math.abs(selisih)

        val oldSummary = oldItems.joinToString("\n") { "  • ${it.productNameSnapshot} [${it.variantSnapshot}] x${it.quantity} = ${formatRp(it.priceSnapshot * it.quantity)}" }
        val newSummary = exchangeCart.joinToString("\n") { item ->
            val vl = when {
                item.variant.color.isNotEmpty() && item.variant.size.isNotEmpty() -> "${item.variant.color} - ${item.variant.size}"
                item.variant.color.isNotEmpty() -> item.variant.color
                item.variant.size.isNotEmpty() -> item.variant.size
                else -> "Default"
            }
            "  • ${item.productName} [$vl] x${item.qty} = ${formatRp(item.price * item.qty)}"
        }

        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(60, 32, 60, 16)
        }

        val selisihLabel = when {
            selisih > 0 -> "➕ Pembeli bayar selisih: ${formatRp(selisih)}"
            selisih < 0 -> "➖ Toko kembalikan: ${formatRp(absSelisih)}"
            else        -> "✅ Harga sama persis, tidak ada selisih"
        }

        val tvRingkasan = android.widget.TextView(requireContext()).apply {
            text = "BARANG LAMA:\n$oldSummary\n  Total Lama: ${formatRp(oldTotal)}" +
                   "\n\n──────────────\n\nBARANG BARU:\n$newSummary\n  Total Baru: ${formatRp(newTotal)}" +
                   "\n\n$selisihLabel"
            textSize = 13f
            setTextColor(android.graphics.Color.parseColor("#212121"))
            setPadding(0, 0, 0, 16)
        }
        container.addView(tvRingkasan)

        // Metode bayar (hanya tampil jika ada selisih)
        val tvMetode = android.widget.TextView(requireContext()).apply {
            text = "Metode Bayar Selisih:"
            textSize = 14f
            setPadding(0, 12, 0, 4)
            visibility = if (selisih != 0.0) android.view.View.VISIBLE else android.view.View.GONE
        }
        val rgMetode = android.widget.RadioGroup(requireContext()).apply {
            orientation = android.widget.RadioGroup.HORIZONTAL
            visibility = if (selisih != 0.0) android.view.View.VISIBLE else android.view.View.GONE
        }
        val rbCash = android.widget.RadioButton(requireContext()).apply { text = "Cash"; id = android.view.View.generateViewId(); isChecked = true }
        val rbQris = android.widget.RadioButton(requireContext()).apply { text = "QRIS"; id = android.view.View.generateViewId() }
        rgMetode.addView(rbCash); rgMetode.addView(rbQris)
        container.addView(tvMetode); container.addView(rgMetode)

        // Kasir
        val tvKasir = android.widget.TextView(requireContext()).apply { text = "Kasir:"; textSize = 14f; setPadding(0, 12, 0, 4) }
        val rgKasir = android.widget.RadioGroup(requireContext()).apply { orientation = android.widget.RadioGroup.HORIZONTAL }
        val rbAdmin  = android.widget.RadioButton(requireContext()).apply { text = "Admin";  id = android.view.View.generateViewId(); isChecked = true }
        val rbIntan  = android.widget.RadioButton(requireContext()).apply { text = "Intan";  id = android.view.View.generateViewId() }
        val rbAzizah = android.widget.RadioButton(requireContext()).apply { text = "Azizah"; id = android.view.View.generateViewId() }
        rgKasir.addView(rbAdmin); rgKasir.addView(rbIntan); rgKasir.addView(rbAzizah)
        container.addView(tvKasir); container.addView(rgKasir)

        val scrollView = android.widget.ScrollView(requireContext())
        scrollView.addView(container)

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("✅ Konfirmasi Tukar Barang")
            .setView(scrollView)
            .setPositiveButton("Proses Tukar") { _, _ ->
                val paymentMethod = if (rbQris.isChecked) "QRIS" else "Cash"
                val cashierName = when { rbIntan.isChecked -> "Intan"; rbAzizah.isChecked -> "Azizah"; else -> "Admin" }

                viewModel.processExchangeMulti(
                    originalHeaderId = originalTransaction.id,
                    oldItems = oldItems,
                    newItems = exchangeCart,
                    paymentMethod = paymentMethod,
                    cashierName = cashierName
                ) { header, items ->
                    activity?.runOnUiThread {
                        android.widget.Toast.makeText(
                            requireContext(),
                            "✅ Tukar berhasil! Transaksi #${header.id}",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        com.example.helmfaras.utils.PrintHelper.showPrintPreview(requireContext(), header, items)
                    }
                }
            }
            .setNegativeButton("← Kembali") { _, _ ->
                showExchangeStep2Dialog(originalTransaction, oldItems, exchangeCart.toMutableList())
            }
            .show()
    }



    private fun showLunasiDpDialog(
        transaction: com.example.helmfaras.data.local.entity.TransactionHeader,
        parentDialog: androidx.appcompat.app.AlertDialog
    ) {
        val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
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
