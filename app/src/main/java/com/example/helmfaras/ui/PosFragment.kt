package com.example.helmfaras.ui

import com.example.helmfaras.utils.CurrencyUtils
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.R

import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.util.TypedValue


class PosFragment : Fragment() {
    private var selectedTransactionDate: Long = System.currentTimeMillis()
    private var isManualDate: Boolean = false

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
    ): View? {
        return inflater.inflate(R.layout.activity_pos, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        try {
            // Setup 3 Columns Grid
            val rvGrid = view.findViewById<RecyclerView>(R.id.rv_pos_grid)
            rvGrid.layoutManager = GridLayoutManager(requireContext(), 3)
            val adapter = SimpleGridAdapter()
            rvGrid.adapter = adapter

            // Initialize ViewModel
            val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
            val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
            val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
            val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
            val viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]
            
            val btnAddTempItem = view.findViewById<View>(R.id.btn_add_temp_item)
            btnAddTempItem?.setOnClickListener {
                showAddTempItemDialog(viewModel)
            }
            
            val btnSearchProducts = view.findViewById<View>(R.id.btn_search_products)
            btnSearchProducts?.setOnClickListener {
                showSearchProductsDialog(viewModel)
            }
            
            // Setup Brand Filter ChipGroup
            val cgBrandFilter = view.findViewById<com.google.android.material.chip.ChipGroup>(R.id.cg_brand_filter)
            
            // Observe Data
            viewModel.posProducts.observe(viewLifecycleOwner) { items ->
                adapter.submitList(items)
            }
            
            viewModel.distinctBrands.observe(viewLifecycleOwner) { brands ->
                cgBrandFilter.removeAllViews()
                val allBrands = mutableListOf("Semua")
                allBrands.addAll(brands)
                
                allBrands.forEach { brand ->
                    val chip = com.google.android.material.chip.Chip(requireContext())
                    chip.text = brand
                    chip.isCheckable = true
                    chip.isClickable = true
                    
                    // Compact Style - Black Button
                    chip.setChipBackgroundColorResource(android.R.color.black)
                    chip.setTextColor(android.graphics.Color.WHITE)
                    chip.chipStrokeWidth = 0f
                    
                    // Larger Text and size
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    chip.chipMinHeight = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48f, resources.displayMetrics)
                    chip.chipStartPadding = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, resources.displayMetrics)
                    chip.chipEndPadding = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, resources.displayMetrics)
                    
                    // chip.setChipStrokeColorResource(android.R.color.border_color)
                    
                    // Checked State Logic manual if needed, or use style
                    
                    // Checked State Logic manual if needed, or use style
                    // Since we want dynamic styling similar to 'Choice'
                    // Simpler to rely on ChipGroup singleSelection
                    
                    if (brand == "Semua") {
                        chip.isChecked = true
                    }
                    
                    chip.setOnCheckedChangeListener { _, isChecked ->
                        if (isChecked) {
                            viewModel.selectBrand(brand)
                        }
                    }
                    
                    cgBrandFilter.addView(chip)
                }
            }
            
            viewModel.loadPosProducts() // Load combined data
            viewModel.loadDistinctValues() // Load filter data

            // Unified Bottom Sheet
            val layoutBottomSheet = view.findViewById<View>(R.id.layout_bottom_sheet_container)
            val rvCartInline = view.findViewById<RecyclerView>(R.id.rv_cart_inline)
            val tvCartCount = view.findViewById<TextView>(R.id.tv_cart_count)

            // Setup Inline Cart Adapter
            val cartAdapter = com.example.helmfaras.ui.adapter.EditableCartAdapter(
                onUpdateQty = { item, change -> 
                    viewModel.updateCartItemQty(item, change)
                },
                onUpdatePrice = { item ->
                    showEditCartPriceDialog(item, viewModel)
                },
                onUpdateNotes = { item ->
                    showEditItemNotesDialog(item, viewModel)
                }
            )
            rvCartInline.layoutManager = LinearLayoutManager(requireContext())
            rvCartInline.adapter = cartAdapter

            // Toggle Cart Visibility Logic
            val btnToggleCart = view.findViewById<View>(R.id.btn_toggle_cart_visibility)
            val ivToggleArrow = view.findViewById<android.widget.ImageView>(R.id.iv_cart_toggle_arrow)
            
            btnToggleCart.setOnClickListener {
                if (rvCartInline.visibility == View.VISIBLE) {
                    rvCartInline.visibility = View.GONE
                    ivToggleArrow.setImageResource(R.drawable.ic_expand_more)
                } else {
                    rvCartInline.visibility = View.VISIBLE
                    ivToggleArrow.setImageResource(R.drawable.ic_expand_less)
                }
            }

            viewModel.cartItems.observe(viewLifecycleOwner) { items ->
                val totalQty = items.sumOf { it.qty }
                tvCartCount.text = "$totalQty Item"
                cartAdapter.submitList(items)
                
                if (totalQty > 0) {
                    layoutBottomSheet.visibility = View.VISIBLE
                } else {
                    layoutBottomSheet.visibility = View.GONE
                }
            }
            
            // Cart Bottom Bar UI Elements
            val tvCartTotal = view.findViewById<TextView>(R.id.tv_cart_total)
            val btnCheckout = view.findViewById<View>(R.id.btn_checkout)

            viewModel.totalPrice.observe(viewLifecycleOwner) { total ->
                val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
                tvCartTotal.text = numberFormat.format(total).replace("Rp", "Rp ").replace(",00", "")
            }
            
            btnCheckout.setOnClickListener {
                if ((viewModel.cartItems.value?.size ?: 0) > 0) {
                    showPaymentMethodDialog(viewModel)
                } else {
                     android.widget.Toast.makeText(requireContext(), "Keranjang Kosong", android.widget.Toast.LENGTH_SHORT).show()
                }
            }

            val btnEditCartTotal = view.findViewById<View>(R.id.btn_edit_cart_total)
            btnEditCartTotal?.setOnClickListener {
                if ((viewModel.cartItems.value?.size ?: 0) > 0) {
                    showEditCartTotalDialog(viewModel)
                } else {
                    android.widget.Toast.makeText(requireContext(), "Keranjang Kosong", android.widget.Toast.LENGTH_SHORT).show()
                }
            }

            val etTransactionNote = view.findViewById<android.widget.EditText>(R.id.et_transaction_note)
            etTransactionNote?.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    viewModel.setTransactionNotes(s?.toString() ?: "")
                }
            })
            
            viewModel.transactionNotes.observe(viewLifecycleOwner) { notes ->
                if (etTransactionNote != null && etTransactionNote.text.toString() != notes) {
                    etTransactionNote.setText(notes)
                }
            }

            // Date Selection logic
            val btnChangeDate = view.findViewById<View>(R.id.btn_change_pos_date)
            val tvPosDate = view.findViewById<TextView>(R.id.tv_pos_date)
            val btnPrinterSettings = view.findViewById<View>(R.id.btn_printer_settings)

            btnPrinterSettings?.setOnClickListener {
                if (com.example.helmfaras.utils.BluetoothPrintHelper.isPermissionGranted(requireContext())) {
                    com.example.helmfaras.utils.PrintHelper.openPrinterSettings(requireContext())
                } else {
                    requestBluetoothPermissions()
                }
            }
            
            btnChangeDate.setOnClickListener {
                val calendar = java.util.Calendar.getInstance()
                // Use current time if !isManualDate to avoid jumping to old 'selectedTransactionDate' if user re-opens picker
                if (isManualDate) {
                     calendar.timeInMillis = selectedTransactionDate
                } else {
                     calendar.timeInMillis = System.currentTimeMillis()
                }
                
                android.app.DatePickerDialog(requireContext(), { _, year, month, day ->
                    val selected = java.util.Calendar.getInstance()
                    selected.set(year, month, day)
                    
                    // If selected today, turn OFF manual mode so we use LIVE TIME on checkout
                    val today = java.util.Calendar.getInstance()
                    if (selected.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR) &&
                        selected.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR)) {
                        
                        isManualDate = false
                        selectedTransactionDate = System.currentTimeMillis()
                        tvPosDate.text = "Hari Ini"
                    } else {
                        // Selected Past Date -> Turn ON manual mode
                        isManualDate = true
                        
                        selected.set(java.util.Calendar.HOUR_OF_DAY, 12)
                        selected.set(java.util.Calendar.MINUTE, 0)
                        selectedTransactionDate = selected.timeInMillis
                        
                        val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                        tvPosDate.text = sdf.format(selected.time)
                    }
                }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH), calendar.get(java.util.Calendar.DAY_OF_MONTH)).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                    show()
                }
            }
            
            
            // Click listener for adapter
            adapter.setOnItemClickListener { item ->
                showVariantSelectionDialog(item.master)
            }
            
            adapter.setOnItemLongClickListener { item ->
                showEditProductDialog(item.master)
            }
            
            // Back Button Listener REMOVED as Fragment doesn't finish()
            view.findViewById<View>(R.id.btn_back_dashboard).visibility = View.GONE
            
        } catch (e: Exception) {
            android.widget.Toast.makeText(requireContext(), "Error: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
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


    private fun showPaymentMethodDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_payment_method, null)
        val btnCash = dialogView.findViewById<View>(R.id.btn_payment_cash)
        val btnQris = dialogView.findViewById<View>(R.id.btn_payment_qris)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_dialog_cancel_payment)
        val btnDp = dialogView.findViewById<View>(R.id.btn_payment_dp)

        // Cashier selection cards binding
        val cardAdmin = dialogView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.card_cashier_admin)
        val cardIntan = dialogView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.card_cashier_intan)
        val cardGina = dialogView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.card_cashier_gina)
        val tvAdmin = dialogView.findViewById<TextView>(R.id.tv_cashier_admin)
        val tvIntan = dialogView.findViewById<TextView>(R.id.tv_cashier_intan)
        val tvGina = dialogView.findViewById<TextView>(R.id.tv_cashier_gina)

        var selectedCashier = "Admin"
        val density = resources.displayMetrics.density
        val activeWidth = (2 * density).toInt()
        val inactiveWidth = (1 * density).toInt()

        val updateCashierUI = {
            // Reset all to default unselected state
            cardAdmin.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0")))
            cardAdmin.strokeWidth = inactiveWidth
            tvAdmin.setTextColor(android.graphics.Color.parseColor("#757575"))

            cardIntan.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0")))
            cardIntan.strokeWidth = inactiveWidth
            tvIntan.setTextColor(android.graphics.Color.parseColor("#757575"))

            cardGina.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0")))
            cardGina.strokeWidth = inactiveWidth
            tvGina.setTextColor(android.graphics.Color.parseColor("#757575"))

            // Set active selection styling
            when (selectedCashier) {
                "Admin" -> {
                    cardAdmin.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#212121")))
                    cardAdmin.strokeWidth = activeWidth
                    tvAdmin.setTextColor(android.graphics.Color.parseColor("#212121"))
                }
                "Intan" -> {
                    cardIntan.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#212121")))
                    cardIntan.strokeWidth = activeWidth
                    tvIntan.setTextColor(android.graphics.Color.parseColor("#212121"))
                }
                "Gina" -> {
                    cardGina.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#212121")))
                    cardGina.strokeWidth = activeWidth
                    tvGina.setTextColor(android.graphics.Color.parseColor("#212121"))
                }
            }
        }

        // Set click listeners for cashiers
        cardAdmin.setOnClickListener {
            selectedCashier = "Admin"
            updateCashierUI()
        }
        cardIntan.setOnClickListener {
            selectedCashier = "Intan"
            updateCashierUI()
        }
        cardGina.setOnClickListener {
            selectedCashier = "Gina"
            updateCashierUI()
        }

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCash.setOnClickListener {
            dialog.dismiss()
            showConfirmationDialog(viewModel, "Cash", selectedCashier)
        }

        btnQris.setOnClickListener {
            dialog.dismiss()
            showConfirmationDialog(viewModel, "QRIS", selectedCashier)
        }

        val btnMix = dialogView.findViewById<View>(R.id.btn_payment_mix)
        btnMix.setOnClickListener {
            dialog.dismiss()
            showMixPaymentDialog(viewModel, selectedCashier)
        }

        btnDp.setOnClickListener {
            dialog.dismiss()
            showDpPaymentDialog(viewModel, selectedCashier)
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun showDpPaymentDialog(viewModel: MainViewModel, cashierName: String) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_dp_payment, null)
        val tvTotalInfo = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_total_info)
        val etDpAmount = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_dp_amount)
        val tvRemaining = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_remaining)
        val rgMethod = dialogView.findViewById<android.widget.RadioGroup>(R.id.rg_dp_payment_method)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_dp_cancel)
        val btnConfirm = dialogView.findViewById<android.widget.Button>(R.id.btn_dp_confirm)
        val etNotes = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_dp_notes)
        etNotes.setText(viewModel.transactionNotes.value ?: "")
        val rgPrintCount = dialogView.findViewById<android.widget.RadioGroup>(R.id.rg_print_count)
        
        // Shortcut Buttons Logic
        val btnMinus10k = dialogView.findViewById<android.view.View>(R.id.btn_dp_minus_10k)
        val btnMinus5k = dialogView.findViewById<android.view.View>(R.id.btn_dp_minus_5k)
        val btnPlus5k = dialogView.findViewById<android.view.View>(R.id.btn_dp_plus_5k)
        val btnPlus10k = dialogView.findViewById<android.view.View>(R.id.btn_dp_plus_10k_alt)

        val adjustDp = { offset: Double ->
            val currentStr = CurrencyUtils.cleanNumberString(etDpAmount.text.toString())
            val current = currentStr.toDoubleOrNull() ?: 0.0
            val newVal = Math.max(0.0, current + offset)
            etDpAmount.setText(CurrencyUtils.formatIndonesian(newVal))
            etDpAmount.setSelection(etDpAmount.text?.length ?: 0)
        }
        
        CurrencyUtils.setupCurrencyFormat(etDpAmount)

        btnMinus10k.setOnClickListener { adjustDp(-10000.0) }
        btnMinus5k.setOnClickListener { adjustDp(-5000.0) }
        btnPlus5k.setOnClickListener { adjustDp(5000.0) }
        btnPlus10k.setOnClickListener { adjustDp(10000.0) }

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val totalBill = viewModel.totalPrice.value ?: 0.0
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val formatRp = { amount: Double -> numberFormat.format(amount).replace("Rp", "Rp ").replace(",00", "") }

        tvTotalInfo.text = "Total Tagihan: ${formatRp(totalBill)}"
        tvRemaining.text = "Sisa yang akan dilunasi: ${formatRp(totalBill)}"

        // Update info sisa saat user mengetik jumlah DP
        etDpAmount.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val dpStr = CurrencyUtils.cleanNumberString(etDpAmount.text.toString())
                val dp = dpStr.toDoubleOrNull() ?: 0.0
                val sisa = totalBill - dp
                if (sisa < 0) {
                    tvRemaining.text = "⚠️ DP melebihi total tagihan!"
                    tvRemaining.setTextColor(android.graphics.Color.RED)
                    btnConfirm.isEnabled = false
                } else {
                    tvRemaining.text = "Sisa yang akan dilunasi: ${formatRp(sisa)}"
                    tvRemaining.setTextColor(android.graphics.Color.parseColor("#FF8F00"))
                    btnConfirm.isEnabled = dp > 0
                }
            }
        })

        btnConfirm.isEnabled = false

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val dpStr = CurrencyUtils.cleanNumberString(etDpAmount.text.toString())
            val dp = dpStr.toDoubleOrNull() ?: 0.0
            if (dp <= 0 || dp > totalBill) {
                android.widget.Toast.makeText(requireContext(), "Jumlah DP tidak valid", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val isQris = rgMethod.checkedRadioButtonId == R.id.rb_dp_qris
            val paymentMethod = if (isQris) "DP-QRIS" else "DP-Cash"

            if (!isManualDate) selectedTransactionDate = System.currentTimeMillis()

            val notes = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
            val printCount = if (rgPrintCount?.checkedRadioButtonId == R.id.rb_print_2) 2 else 1
            viewModel.checkoutPaymentDp(dp, paymentMethod, selectedTransactionDate, notes, cashierName = cashierName) { header, items ->
                activity?.runOnUiThread {
                    com.example.helmfaras.utils.PrintHelper.printDirect(requireContext(), header, items, printCount)
                }
            }

            android.widget.Toast.makeText(requireContext(), "DP berhasil dicatat! Sisa: ${formatRp(totalBill - dp)}", android.widget.Toast.LENGTH_LONG).show()

            // Reset tanggal
            selectedTransactionDate = System.currentTimeMillis()
            isManualDate = false
            view?.findViewById<android.widget.TextView>(R.id.tv_pos_date)?.text = "Hari Ini"

            dialog.dismiss()
        }

        dialog.show()
        etDpAmount.requestFocus()
    }

    private fun showConfirmationDialog(viewModel: MainViewModel, paymentMethod: String, cashierName: String) {
         val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_checkout_confirmation, null)
         val btnPrint1 = dialogView.findViewById<android.view.View>(R.id.btn_print_1)
         val btnPrint2 = dialogView.findViewById<android.view.View>(R.id.btn_print_2)
         val etNotes = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_checkout_notes)
         etNotes.setText(viewModel.transactionNotes.value ?: "")

         val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
             .setView(dialogView)
         val dialog = builder.create()
         dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
         
         val performCheckout = { printCount: Int ->
             // USE LIVE TIME if not Manual Date
             if (!isManualDate) {
                 selectedTransactionDate = System.currentTimeMillis()
             }
              
             val notes = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
             viewModel.checkoutPayment(paymentMethod, dateTimestamp = selectedTransactionDate, notes = notes, cashierName = cashierName) { header, items ->
                 activity?.runOnUiThread {
                     com.example.helmfaras.utils.PrintHelper.printDirect(requireContext(), header, items, printCount)
                 }
             }
             android.widget.Toast.makeText(requireContext(), "Transaksi $paymentMethod Berhasil", android.widget.Toast.LENGTH_SHORT).show()
             
             // Reset date to today after success to avoid accidental repeat backdating
             selectedTransactionDate = System.currentTimeMillis()
             isManualDate = false
             view?.findViewById<TextView>(R.id.tv_pos_date)?.text = "Hari Ini"
             
             dialog.dismiss()
         }

         btnPrint1.setOnClickListener { performCheckout(1) }
         btnPrint2.setOnClickListener { performCheckout(2) }
         
         dialog.show()
    }

    private fun showMixPaymentDialog(viewModel: MainViewModel, cashierName: String) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_mix_payment, null)
        val tvTotal = dialogView.findViewById<TextView>(R.id.tv_total_bill)
        val etCash = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_mix_cash)
        val etQris = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_mix_qris)
        val tvRemaining = dialogView.findViewById<TextView>(R.id.tv_mix_remaining)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_mix)
        val btnPay = dialogView.findViewById<View>(R.id.btn_confirm_mix)
        val etNotes = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_mix_notes)
        etNotes.setText(viewModel.transactionNotes.value ?: "")
        val rgPrintCount = dialogView.findViewById<android.widget.RadioGroup>(R.id.rg_print_count)

        // Shortcut Buttons Logic
        val btnMinus10k = dialogView.findViewById<android.view.View>(R.id.btn_mix_minus_10k)
        val btnMinus5k = dialogView.findViewById<android.view.View>(R.id.btn_mix_minus_5k)
        val btnPlus5k = dialogView.findViewById<android.view.View>(R.id.btn_mix_plus_5k)
        val btnPlus10k = dialogView.findViewById<android.view.View>(R.id.btn_mix_plus_10k_alt)

        val adjustCash = { offset: Double ->
            val currentStr = CurrencyUtils.cleanNumberString(etCash.text.toString())
            val current = currentStr.toDoubleOrNull() ?: 0.0
            val newVal = Math.max(0.0, current + offset)
            etCash.setText(CurrencyUtils.formatIndonesian(newVal))
            etCash.setSelection(etCash.text?.length ?: 0)
        }
        
        CurrencyUtils.setupCurrencyFormat(etCash)
        CurrencyUtils.setupCurrencyFormat(etQris)
        

        btnMinus10k.setOnClickListener { adjustCash(-10000.0) }
        btnMinus5k.setOnClickListener { adjustCash(-5000.0) }
        btnPlus5k.setOnClickListener { adjustCash(5000.0) }
        btnPlus10k.setOnClickListener { adjustCash(10000.0) }

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val totalBill = viewModel.totalPrice.value ?: 0.0
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        tvTotal.text = "Total Tagihan: ${numberFormat.format(totalBill).replace("Rp", "Rp ").replace(",00", "")}"
        tvRemaining.text = "Sisa: ${numberFormat.format(totalBill).replace("Rp", "Rp ").replace(",00", "")}"

        val textWatcher = object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val cashStr = CurrencyUtils.cleanNumberString(etCash.text.toString())
                val qrisStr = CurrencyUtils.cleanNumberString(etQris.text.toString())
                val cash = cashStr.toDoubleOrNull() ?: 0.0
                val qris = qrisStr.toDoubleOrNull() ?: 0.0
                val totalInput = cash + qris
                val remaining = totalBill - totalInput
                
                if (remaining > 0) {
                     tvRemaining.text = "Sisa: ${numberFormat.format(remaining).replace("Rp", "Rp ").replace(",00", "")}"
                     tvRemaining.setTextColor(android.graphics.Color.RED)
                     btnPay.isEnabled = false
                     btnPay.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.GRAY)
                } else if (remaining < 0) {
                     tvRemaining.text = "Kembalian: ${numberFormat.format(java.lang.Math.abs(remaining)).replace("Rp", "Rp ").replace(",00", "")}"
                     tvRemaining.setTextColor(android.graphics.Color.parseColor("#212121")) // Gray Primary
                     btnPay.isEnabled = true
                     btnPay.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#212121"))
                } else {
                     tvRemaining.text = "Pas"
                     tvRemaining.setTextColor(android.graphics.Color.BLUE)
                     btnPay.isEnabled = true
                     btnPay.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#212121"))
                }
            }
        }
        
        etCash.addTextChangedListener(textWatcher)
        etQris.addTextChangedListener(textWatcher)
        
        // Initial state
        btnPay.isEnabled = false
        btnPay.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.GRAY)

        btnCancel.setOnClickListener { dialog.dismiss() }
        
        btnPay.setOnClickListener {
            val cashStr = CurrencyUtils.cleanNumberString(etCash.text.toString())
            val qrisStr = CurrencyUtils.cleanNumberString(etQris.text.toString())
            val cash = cashStr.toDoubleOrNull() ?: 0.0
            val qris = qrisStr.toDoubleOrNull() ?: 0.0
            
            // Check if exact match or simple overpayment allowed?
            // Usually mix payment expects exact distribution, but cash can have change.
            // Let's allow if Total Input >= Total Bill.
            // But we need to record exact cash/qris used for the bill.
            // If cash + qris > total, usually the excess is change from CASH.
            // So recorded Cash = Total - Qris? Or just record input?
            // Let's record input for now.

            // USE LIVE TIME if not Manual Date
            if (!isManualDate) {
                selectedTransactionDate = System.currentTimeMillis()
            }
            
            val notes = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
            val printCount = if (rgPrintCount?.checkedRadioButtonId == R.id.rb_print_2) 2 else 1
            viewModel.checkoutPayment("Mix", cash, qris, dateTimestamp = selectedTransactionDate, notes = notes, cashierName = cashierName) { header, items ->
                activity?.runOnUiThread {
                    com.example.helmfaras.utils.PrintHelper.printDirect(requireContext(), header, items, printCount)
                }
            }
            android.widget.Toast.makeText(requireContext(), "Transaksi Mix Berhasil", android.widget.Toast.LENGTH_SHORT).show()
            
            // Reset date to today
            selectedTransactionDate = System.currentTimeMillis()
            isManualDate = false
            view?.findViewById<TextView>(R.id.tv_pos_date)?.text = "Hari Ini"
            
            dialog.dismiss()
        }
        
        dialog.show()
    }

    private fun showVariantSelectionDialog(master: com.example.helmfaras.data.local.entity.ProductMaster) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_product_detail, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val tvPrice = dialogView.findViewById<TextView>(R.id.tv_dialog_price)
        val etColor = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.et_dialog_color)
        val etSize = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.et_dialog_size)
        val tvQty = dialogView.findViewById<TextView>(R.id.tv_qty)
        val btnPlus = dialogView.findViewById<View>(R.id.btn_plus)
        val btnMinus = dialogView.findViewById<View>(R.id.btn_minus)
        val btnAdd = dialogView.findViewById<View>(R.id.btn_add_to_cart_dialog)

        tvTitle.text = "${master.brand} ${master.modelName}"

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
        val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        val viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]

        lifecycleScope.launch {
            val variants = viewModel.getVariants(master.id)
            if (variants.isEmpty()) {
                android.widget.Toast.makeText(requireContext(), "Tidak ada varian tersedia", android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }

            // Setup Color Adapter
            // Sort colors by cheapest variant price first
            val colors = variants.groupBy { it.color }
                .mapValues { entry -> entry.value.minOf { it.price } }
                .toList()
                .sortedBy { it.second }
                .map { it.first }

            val colorAdapter = android.widget.ArrayAdapter(requireContext(), R.layout.item_autocomplete, colors)
            etColor.setAdapter(colorAdapter)
            etColor.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
            
            // Helper for dropdown
            val setupDropdown = { tv: android.widget.AutoCompleteTextView ->
                tv.setOnClickListener { tv.showDropDown() }
                tv.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) tv.showDropDown() }
                tv.threshold = 1
            }
            setupDropdown(etColor)
            setupDropdown(etSize)

            // Helper to update price
            val updatePriceDisplay = {
                val color = etColor.text.toString()
                val size = etSize.text.toString()
                
                // Try to find exact variant first
                var selectedVariant = variants.find { it.color.equals(color, true) && it.size.equals(size, true) }
                
                // If not found, but Color is selected, find ANY variant with that color (assuming price is per-model/color)
                if (selectedVariant == null && color.isNotEmpty()) {
                    selectedVariant = variants.find { it.color.equals(color, true) }
                }
                
                val displayPrice = selectedVariant?.price ?: (variants.minOfOrNull { it.price } ?: 0.0)
                val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
                tvPrice.text = numberFormat.format(displayPrice).replace("Rp", "Rp ").replace(",00", "")
            }

            // Initial Price
            updatePriceDisplay()

            // On Color Selected
            etColor.setOnItemClickListener { _, _, _, _ ->
                val selectedColor = etColor.text.toString()
                // Sort sizes by price for this color
                val sizes = variants.filter { it.color.equals(selectedColor, true) }
                                    .sortedBy { it.price }
                                    .map { it.size }
                                    .distinct()
                
                val sizeAdapter = android.widget.ArrayAdapter(requireContext(), R.layout.item_autocomplete, sizes)
                etSize.setAdapter(sizeAdapter)
                etSize.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
                etSize.text = null // Clear previous size
                etSize.showDropDown() // Auto show sizes
                
                updatePriceDisplay()
            }
            
            etSize.setOnItemClickListener { _, _, _, _ ->
                updatePriceDisplay()
            }

            // Quantity Logic
            var qty = 1
            btnPlus.setOnClickListener { 
                qty++
                tvQty.text = qty.toString()
            }
            btnMinus.setOnClickListener {
                if (qty > 1) {
                    qty--
                    tvQty.text = qty.toString()
                }
            }

            btnAdd.setOnClickListener {
                val color = etColor.text.toString()
                val size = etSize.text.toString()
                
                if (color.isEmpty() && size.isEmpty()) {
                    // Allow both empty
                }

                val selectedVariant = variants.find { it.color.equals(color, true) && it.size.equals(size, true) }
                
                if (selectedVariant != null) {
                    val masterName = "${master.brand} ${master.modelName}"
                    // Add to cart 'qty' times
                    for (i in 1..qty) {
                        viewModel.addToCart(selectedVariant, masterName)
                    }
                    dialog.dismiss()
                    android.widget.Toast.makeText(requireContext(), "Produk ditambahkan", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(requireContext(), "Varian tidak ditemukan", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            
            dialog.show()
        }
    }

    private fun showEditProductDialog(master: com.example.helmfaras.data.local.entity.ProductMaster) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_product, null)
        val etBrand = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_brand)
        val etModel = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_model)
        val btnUpdateMaster = dialogView.findViewById<View>(R.id.btn_save_master)
        val rvVariants = dialogView.findViewById<RecyclerView>(R.id.rv_variants_edit)
        val btnClose = dialogView.findViewById<View>(R.id.btn_close_edit)
        val btnDelete = dialogView.findViewById<View>(R.id.btn_delete_product)
        val btnAddVariant = dialogView.findViewById<View>(R.id.btn_add_new_variant)

        etBrand.setText(master.brand)
        etModel.setText(master.modelName)
        
        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        // Setup ViewModel
        val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
        val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        val viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]

        // Load Variants
        rvVariants.layoutManager = LinearLayoutManager(requireContext())
        
        // Load Variants
        rvVariants.layoutManager = LinearLayoutManager(requireContext())
        
        fun loadVariants() {
            lifecycleScope.launch {
                val variants = viewModel.getVariants(master.id)
                val variantAdapter = EditVariantAdapter(variants.toMutableList(), 
                    onSave = { variant, price, cost, stock ->
                        viewModel.updateProductVariant(variant.id, price, cost, stock)
                        android.widget.Toast.makeText(requireContext(), "Varian diupdate", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onDelete = { variant ->
                         android.widget.Toast.makeText(requireContext(), "Fitur Hapus Varian belum aktif", android.widget.Toast.LENGTH_SHORT).show()
                    }
                )
                rvVariants.adapter = variantAdapter
            }
        }
        
        loadVariants()
        
        btnAddVariant.setOnClickListener {
            showAddVariantDialog(master) {
                loadVariants()
            }
        }

        btnUpdateMaster.setOnClickListener {
            val newBrand = etBrand.text.toString()
            val newModel = etModel.text.toString()
            if (newBrand.isNotEmpty() && newModel.isNotEmpty()) {
                viewModel.updateProductMaster(master.id, newBrand, newModel)
                android.widget.Toast.makeText(requireContext(), "Info Produk Diupdate", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        
        btnDelete.setOnClickListener {
             androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Hapus Produk?")
                .setMessage("Semua varian produk ini akan dihapus permanen.")
                .setPositiveButton("Hapus") { _, _ ->
                    viewModel.deleteProduct(master.id)
                    dialog.dismiss()
                    android.widget.Toast.makeText(requireContext(), "Produk Dihapus", android.widget.Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        
        dialog.show()
    }
    

    private fun showAddVariantDialog(master: com.example.helmfaras.data.local.entity.ProductMaster, onVariantAdded: () -> Unit) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_variant, null)
        val etColor = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.et_add_color)
        val etSize = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.et_add_size)
        // Fields removed
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_new_variant)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_add_variant)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
        val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        val viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]

        // Setup AutoComplete for Color/Size
        viewModel.distinctColors.observe(viewLifecycleOwner) { colors ->
             val adapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, colors)
             etColor.setAdapter(adapter)
             etColor.threshold = 1
             etColor.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
        }
        viewModel.distinctSizes.observe(viewLifecycleOwner) { sizes ->
             val adapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, sizes)
             etSize.setAdapter(adapter)
             etSize.threshold = 1
             etSize.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
        }
        
        btnSave.setOnClickListener {
             val color = etColor.text.toString().trim()
             val size = etSize.text.toString().trim()
             
             // Relaxed validation
             if (color.isEmpty() && size.isEmpty()) {
                 // Allow
             }

             // Auto-fill from sibling variants
             viewLifecycleOwner.lifecycleScope.launch {
                 val variants = viewModel.getVariants(master.id)
                 val defaultCost = variants.firstOrNull()?.costPrice ?: 0.0
                 val defaultPrice = variants.firstOrNull()?.price ?: 0.0
                 val defaultStock = 999999
                 
                 val newVariant = com.example.helmfaras.data.local.entity.ProductVariant(
                     masterId = master.id,
                     color = color,
                     size = size,
                     stock = defaultStock,
                     costPrice = defaultCost,
                     price = defaultPrice
                 )
                 
                 viewModel.addVariant(newVariant) {
                     activity?.runOnUiThread {
                         onVariantAdded()
                         dialog.dismiss()
                         android.widget.Toast.makeText(requireContext(), "Varian Baru Ditambahkan", android.widget.Toast.LENGTH_SHORT).show()
                     }
                 }
             }
        }
        
        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showEditCartPriceDialog(item: MainViewModel.CartItem, viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_price, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val tilPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.til_edit_price_dialog)
        val etPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_price_dialog)
        val tilTotalPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.til_edit_total_price)
        val etTotalPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_total_price_dialog)
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_edit_price)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_edit_price)
        val tvOriginalPrice = dialogView.findViewById<TextView>(R.id.tv_original_price_info)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        tvTitle?.text = "Ubah Harga Item"
        tilPrice?.hint = "Harga Satuan"
        tilTotalPrice?.visibility = View.VISIBLE

        val unitPrice = item.getEffectivePrice()
        val qty = item.qty
        val totalPrice = unitPrice * qty

        tvOriginalPrice.text = "Harga Normal: Rp ${CurrencyUtils.formatIndonesian(item.variant.price)} | Jumlah: $qty"
        
        CurrencyUtils.setupCurrencyFormat(etPrice)
        CurrencyUtils.setupCurrencyFormat(etTotalPrice)
        
        etPrice.setText(CurrencyUtils.formatIndonesian(unitPrice))
        etTotalPrice.setText(CurrencyUtils.formatIndonesian(totalPrice))
        etPrice.requestFocus()

        // Two-way sync with isUpdating flag to prevent loops
        var isUpdating = false
        etPrice.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (!isUpdating) {
                    isUpdating = true
                    val unitPriceStr = CurrencyUtils.cleanNumberString(s.toString())
                    val unitVal = unitPriceStr.toDoubleOrNull() ?: 0.0
                    val totalVal = unitVal * qty
                    etTotalPrice.setText(CurrencyUtils.formatIndonesian(totalVal))
                    isUpdating = false
                }
            }
        })

        etTotalPrice.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (!isUpdating) {
                    isUpdating = true
                    val totalPriceStr = CurrencyUtils.cleanNumberString(s.toString())
                    val totalVal = totalPriceStr.toDoubleOrNull() ?: 0.0
                    val unitVal = totalVal / qty
                    etPrice.setText(CurrencyUtils.formatIndonesian(unitVal))
                    isUpdating = false
                }
            }
        })

        // Shortcut Buttons Logic (adjusts Unit Price)
        val btnMinus10k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_minus_10k)
        val btnMinus5k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_minus_5k)
        val btnPlus5k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_plus_5k)
        val btnPlus10k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_plus_10k_alt)

        val adjustPrice = { offset: Double ->
            val currentStr = CurrencyUtils.cleanNumberString(etPrice.text.toString())
            val current = currentStr.toDoubleOrNull() ?: 0.0
            val newVal = Math.max(0.0, current + offset)
            etPrice.setText(CurrencyUtils.formatIndonesian(newVal))
            etPrice.setSelection(etPrice.text?.length ?: 0)
        }

        btnMinus10k.setOnClickListener { adjustPrice(-10000.0) }
        btnMinus5k.setOnClickListener { adjustPrice(-5000.0) }
        btnPlus5k.setOnClickListener { adjustPrice(5000.0) }
        btnPlus10k.setOnClickListener { adjustPrice(10000.0) }

        btnSave.setOnClickListener {
            val newPriceStr = CurrencyUtils.cleanNumberString(etPrice.text.toString())
            val newPrice = newPriceStr.toDoubleOrNull()
            if (newPrice != null) {
                viewModel.updateCartItemPrice(item, newPrice)
                dialog.dismiss()
            } else {
                android.widget.Toast.makeText(requireContext(), "Harga tidak valid", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showEditItemNotesDialog(item: MainViewModel.CartItem, viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_item_note, null)
        val tvProductTitle = dialogView.findViewById<TextView>(R.id.tv_product_title)
        val etNotes = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_item_note)
        val btnSave = dialogView.findViewById<View>(R.id.btn_confirm)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        tvProductTitle.text = "Masukkan catatan untuk ${item.productName}"
        etNotes.setText(item.notes ?: "")
        etNotes.requestFocus()

        btnSave.setOnClickListener {
            val noteText = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
            viewModel.updateCartItemNotes(item, noteText)
            dialog.dismiss()
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
    }

    private fun showEditCartTotalDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_price, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val tilPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.til_edit_price_dialog)
        val etPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_price_dialog)
        val tilTotalPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.til_edit_total_price)
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_edit_price)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_edit_price)
        val tvOriginalPrice = dialogView.findViewById<TextView>(R.id.tv_original_price_info)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        tvTitle?.text = "Ubah Total Belanja"
        tilPrice?.hint = "Total Baru"
        tilTotalPrice?.visibility = View.GONE

        val normalTotal = viewModel.cartItems.value?.sumOf { it.getEffectivePrice() * it.qty } ?: 0.0
        val currentTotal = viewModel.totalPrice.value ?: 0.0

        tvOriginalPrice.text = "Total Normal: Rp ${CurrencyUtils.formatIndonesian(normalTotal)}"
        
        CurrencyUtils.setupCurrencyFormat(etPrice)
        etPrice.setText(CurrencyUtils.formatIndonesian(currentTotal))
        etPrice.requestFocus()

        // Shortcut Buttons Logic (adjusts Total Price)
        val btnMinus10k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_minus_10k)
        val btnMinus5k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_minus_5k)
        val btnPlus5k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_plus_5k)
        val btnPlus10k = dialogView.findViewById<android.view.View>(R.id.btn_edit_price_plus_10k_alt)

        val adjustPrice = { offset: Double ->
            val currentStr = CurrencyUtils.cleanNumberString(etPrice.text.toString())
            val current = currentStr.toDoubleOrNull() ?: 0.0
            val newVal = Math.max(0.0, current + offset)
            etPrice.setText(CurrencyUtils.formatIndonesian(newVal))
            etPrice.setSelection(etPrice.text?.length ?: 0)
        }

        btnMinus10k.setOnClickListener { adjustPrice(-10000.0) }
        btnMinus5k.setOnClickListener { adjustPrice(-5000.0) }
        btnPlus5k.setOnClickListener { adjustPrice(5000.0) }
        btnPlus10k.setOnClickListener { adjustPrice(10000.0) }

        btnSave.setOnClickListener {
            val newTotalStr = CurrencyUtils.cleanNumberString(etPrice.text.toString())
            val newTotal = newTotalStr.toDoubleOrNull()
            if (newTotal != null) {
                viewModel.setCustomTotalPrice(newTotal)
                dialog.dismiss()
            } else {
                android.widget.Toast.makeText(requireContext(), "Total tidak valid", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showAddTempItemDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_temp_item, null)
        val etName = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_temp_item_name)
        val etPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_temp_item_price)
        val etCost = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_temp_item_cost)
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_temp_item)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_temp_item)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        CurrencyUtils.setupCurrencyFormat(etPrice)
        CurrencyUtils.setupCurrencyFormat(etCost)

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val priceStr = CurrencyUtils.cleanNumberString(etPrice.text.toString())
            val costStr = CurrencyUtils.cleanNumberString(etCost.text.toString())
            val price = priceStr.toDoubleOrNull() ?: 0.0
            val cost = costStr.toDoubleOrNull() ?: 0.0

            if (name.isEmpty()) {
                android.widget.Toast.makeText(requireContext(), "Nama produk tidak boleh kosong", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (price <= 0) {
                android.widget.Toast.makeText(requireContext(), "Harga tidak valid", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Create a dummy variant for the temporary item
            val tempVariant = com.example.helmfaras.data.local.entity.ProductVariant(
                id = -(System.currentTimeMillis() % 1000000).toInt() - 1,
                masterId = 0,
                color = "",
                size = "",
                price = price,
                costPrice = cost,
                stock = 1
            )

            viewModel.addToCart(tempVariant, name)
            android.widget.Toast.makeText(requireContext(), "$name ditambahkan", android.widget.Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // Adapter for Variant Edit List (Copied from PosActivity)
    inner class EditVariantAdapter(
        private val items: MutableList<com.example.helmfaras.data.local.entity.ProductVariant>,
        private val onSave: (com.example.helmfaras.data.local.entity.ProductVariant, Double, Double, Int) -> Unit,
        private val onDelete: (com.example.helmfaras.data.local.entity.ProductVariant) -> Unit
    ) : RecyclerView.Adapter<EditVariantAdapter.ViewHolder>() {
        
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_variant_name)
            val etStock: com.google.android.material.textfield.TextInputEditText = view.findViewById(R.id.et_stock)
            val etCost: com.google.android.material.textfield.TextInputEditText = view.findViewById(R.id.et_cost)
            val etPrice: com.google.android.material.textfield.TextInputEditText = view.findViewById(R.id.et_price)
            val btnSave: View = view.findViewById(R.id.btn_save_variant)
            val btnDelete: View = view.findViewById(R.id.btn_delete_variant)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_variant_edit, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val displayName = when {
                item.color.isNotEmpty() && item.size.isNotEmpty() -> "${item.color} - ${item.size}"
                item.color.isNotEmpty() -> item.color
                item.size.isNotEmpty() -> item.size
                else -> "Default / No Variant"
            }
            holder.tvName.text = displayName
            
            // Populate fields
            holder.etStock.setText(item.stock.toString())
            holder.etCost.setText(CurrencyUtils.formatIndonesian(item.costPrice))
            holder.etPrice.setText(CurrencyUtils.formatIndonesian(item.price))
            
            CurrencyUtils.setupCurrencyFormat(holder.etCost)
            CurrencyUtils.setupCurrencyFormat(holder.etPrice)
            
            holder.btnSave.setOnClickListener {
                 val stock = holder.etStock.text.toString().toIntOrNull() ?: item.stock
                 val costStr = CurrencyUtils.cleanNumberString(holder.etCost.text.toString())
                 val priceStr = CurrencyUtils.cleanNumberString(holder.etPrice.text.toString())
                 
                 val cost = costStr.toDoubleOrNull() ?: item.costPrice
                 val price = priceStr.toDoubleOrNull() ?: item.price
                 onSave(item, price, cost, stock)
            }
            
            holder.btnDelete.setOnClickListener {
                onDelete(item)
            }
        }

        override fun getItemCount() = items.size
    }
    // Grid Adapter
    class SimpleGridAdapter : RecyclerView.Adapter<SimpleGridAdapter.GridViewHolder>() {
        private var items = listOf<MainViewModel.PosProductItem>()
        private var onItemClick: ((MainViewModel.PosProductItem) -> Unit)? = null
        private var onItemLongClick: ((MainViewModel.PosProductItem) -> Unit)? = null

        fun submitList(newItems: List<MainViewModel.PosProductItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        fun setOnItemClickListener(listener: (MainViewModel.PosProductItem) -> Unit) {
            onItemClick = listener
        }

        fun setOnItemLongClickListener(listener: (MainViewModel.PosProductItem) -> Unit) {
            onItemLongClick = listener
        }

        class GridViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvProductName: TextView = view.findViewById(R.id.tv_product_name)
            val tvPrice: TextView = view.findViewById(R.id.tv_price)
            val root: View = view
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_pos_box, parent, false)
            return GridViewHolder(view)
        }

        override fun onBindViewHolder(holder: GridViewHolder, position: Int) {
            val item = items[position]
            // Format: BRAND - Model
            holder.tvProductName.text = "${item.master.brand} ${item.master.modelName}"
            
            // Format Price: Rp 150.000
            val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            holder.tvPrice.text = numberFormat.format(item.displayPrice).replace("Rp", "Rp ").replace(",00", "")
            
            holder.root.setOnClickListener {
                onItemClick?.invoke(item)
            }
            
            holder.root.setOnLongClickListener {
                onItemLongClick?.invoke(item)
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    // --- Product Search Pop-up ---
    
    data class SearchProductItem(
        val master: com.example.helmfaras.data.local.entity.ProductMaster,
        val variant: com.example.helmfaras.data.local.entity.ProductVariant
    )

    class SearchProductAdapter(
        private val onItemClick: (SearchProductItem) -> Unit
    ) : RecyclerView.Adapter<SearchProductAdapter.ViewHolder>() {
        
        private var items = listOf<SearchProductItem>()
        
        fun submitList(newItems: List<SearchProductItem>) {
            items = newItems
            notifyDataSetChanged()
        }
        
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_search_product_name)
            val tvVariant: TextView = view.findViewById(R.id.tv_search_product_variant)
            val tvStock: TextView = view.findViewById(R.id.tv_search_product_stock)
            val tvPrice: TextView = view.findViewById(R.id.tv_search_product_price)
            val btnAdd: View = view.findViewById(R.id.btn_add_search_product)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_search_product, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvName.text = "${item.master.brand} ${item.master.modelName}"
            
            val variantLabel = when {
                item.variant.color.isNotEmpty() && item.variant.size.isNotEmpty() -> "${item.variant.color} - ${item.variant.size}"
                item.variant.color.isNotEmpty() -> item.variant.color
                item.variant.size.isNotEmpty() -> item.variant.size
                else -> "Default / No Variant"
            }
            holder.tvVariant.text = variantLabel
            
            holder.tvStock.visibility = View.GONE
            holder.itemView.alpha = 1.0f
            
            val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            holder.tvPrice.text = numberFormat.format(item.variant.price).replace("Rp", "Rp ").replace(",00", "")
            
            val clickAction = {
                onItemClick(item)
            }
            holder.btnAdd.setOnClickListener { clickAction() }
            holder.itemView.setOnClickListener { clickAction() }
        }

        override fun getItemCount() = items.size
    }

    private fun showSearchProductsDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_search_products, null)
        val etSearchQuery = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_search_query)
        val rvSearchResults = dialogView.findViewById<RecyclerView>(R.id.rv_search_results)
        val btnClose = dialogView.findViewById<View>(R.id.btn_close_search)
        val tvResultCount = dialogView.findViewById<android.widget.TextView>(R.id.tv_search_result_count)
        val layoutEmpty = dialogView.findViewById<View>(R.id.layout_search_empty)
        val tvEmptyLabel = dialogView.findViewById<android.widget.TextView>(R.id.tv_empty_search_label)
        val tvCartCount = dialogView.findViewById<android.widget.TextView>(R.id.tv_search_cart_count)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnClose.setOnClickListener { dialog.dismiss() }

        rvSearchResults.layoutManager = LinearLayoutManager(requireContext())

        // Helper: update tampilan jumlah hasil
        val updateResultUI = { list: List<SearchProductItem>, query: String ->
            tvResultCount.text = if (list.isNotEmpty()) "${list.size} produk ditemukan" else ""
            
            if (list.isEmpty()) {
                rvSearchResults.visibility = View.GONE
                layoutEmpty.visibility = View.VISIBLE
                tvEmptyLabel.text = if (query.isEmpty()) "Ketik nama helm, warna, atau ukuran..."
                                    else "Tidak ada produk untuk \"$query\""
            } else {
                rvSearchResults.visibility = View.VISIBLE
                layoutEmpty.visibility = View.GONE
            }
        }

        // Helper: update badge keranjang
        val updateCartBadge = {
            val totalQty = viewModel.cartItems.value?.sumOf { it.qty } ?: 0
            if (totalQty > 0) {
                tvCartCount.text = "🛒 $totalQty item di keranjang"
                tvCartCount.visibility = View.VISIBLE
            } else {
                tvCartCount.visibility = View.GONE
            }
        }

        val searchAdapter = SearchProductAdapter { item ->
            viewModel.addToCart(item.variant, "${item.master.brand} ${item.master.modelName}")
            // Update badge saat tambah
            dialogView.post { updateCartBadge() }
            android.widget.Toast.makeText(
                requireContext(),
                "✓ ${item.master.brand} ${item.master.modelName} ditambahkan",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        rvSearchResults.adapter = searchAdapter

        // Tampilkan badge keranjang awal
        updateCartBadge()
        // Observe live update badge saat keranjang berubah
        viewModel.cartItems.observe(viewLifecycleOwner) { _ ->
            if (dialog.isShowing) updateCartBadge()
        }

        lifecycleScope.launch {
            try {
                val masters = viewModel.getAllMasters()
                val variants = viewModel.getAllVariants()
                val searchList = mutableListOf<SearchProductItem>()

                for (variant in variants) {
                    val master = masters.find { it.id == variant.masterId }
                    if (master != null) {
                        searchList.add(SearchProductItem(master, variant))
                    }
                }

                // Urutkan per nama helm
                val sortedList = searchList.sortedBy { "${it.master.brand} ${it.master.modelName}" }

                // Initial load: tampilkan semua
                searchAdapter.submitList(sortedList)
                updateResultUI(sortedList, "")

                etSearchQuery.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val query = s.toString().trim().lowercase()
                        val filtered = if (query.isEmpty()) {
                            sortedList
                        } else {
                            val queryWords = query.split("\\s+".toRegex())
                            sortedList.filter { item ->
                                val fullName = "${item.master.brand} ${item.master.modelName} ${item.variant.color} ${item.variant.size}".lowercase()
                                queryWords.all { word -> fullName.contains(word) }
                            }
                        }
                        searchAdapter.submitList(filtered)
                        updateResultUI(filtered, query)
                    }
                })

            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    requireContext(),
                    "Gagal memuat produk: ${e.message}",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }

        dialog.show()
        etSearchQuery.requestFocus()
    }
}
