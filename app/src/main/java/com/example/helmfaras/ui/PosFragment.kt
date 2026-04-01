package com.example.helmfaras.ui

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


class PosFragment : Fragment() {
    private var selectedTransactionDate: Long = System.currentTimeMillis()
    private var isManualDate: Boolean = false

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
            val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
            val factory = HelmViewModelFactory(repository)
            val viewModel = androidx.lifecycle.ViewModelProvider(this, factory)[MainViewModel::class.java]
            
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
                val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
                tvCartTotal.text = numberFormat.format(total).replace("Rp", "Rp ").replace(",00", "")
            }
            
            btnCheckout.setOnClickListener {
                if ((viewModel.cartItems.value?.size ?: 0) > 0) {
                    showPaymentMethodDialog(viewModel)
                } else {
                     android.widget.Toast.makeText(requireContext(), "Keranjang Kosong", android.widget.Toast.LENGTH_SHORT).show()
                }
            }

            // Date Selection logic
            val btnChangeDate = view.findViewById<View>(R.id.btn_change_pos_date)
            val tvPosDate = view.findViewById<TextView>(R.id.tv_pos_date)
            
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


    private fun showPaymentMethodDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_payment_method, null)
        val btnCash = dialogView.findViewById<View>(R.id.btn_payment_cash)
        val btnQris = dialogView.findViewById<View>(R.id.btn_payment_qris)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_dialog_cancel_payment)
        val btnDp = dialogView.findViewById<View>(R.id.btn_payment_dp)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCash.setOnClickListener {
            dialog.dismiss()
            showConfirmationDialog(viewModel, "Cash")
        }

        btnQris.setOnClickListener {
            dialog.dismiss()
            showConfirmationDialog(viewModel, "QRIS")
        }

        val btnMix = dialogView.findViewById<View>(R.id.btn_payment_mix)
        btnMix.setOnClickListener {
            dialog.dismiss()
            showMixPaymentDialog(viewModel)
        }

        btnDp.setOnClickListener {
            dialog.dismiss()
            showDpPaymentDialog(viewModel)
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun showDpPaymentDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_dp_payment, null)
        val tvTotalInfo = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_total_info)
        val etDpAmount = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_dp_amount)
        val tvRemaining = dialogView.findViewById<android.widget.TextView>(R.id.tv_dp_remaining)
        val rgMethod = dialogView.findViewById<android.widget.RadioGroup>(R.id.rg_dp_payment_method)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_dp_cancel)
        val btnConfirm = dialogView.findViewById<android.widget.Button>(R.id.btn_dp_confirm)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val totalBill = viewModel.totalPrice.value ?: 0.0
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
        val formatRp = { amount: Double -> numberFormat.format(amount).replace("Rp", "Rp ").replace(",00", "") }

        tvTotalInfo.text = "Total Tagihan: ${formatRp(totalBill)}"
        tvRemaining.text = "Sisa yang akan dilunasi: ${formatRp(totalBill)}"

        // Update info sisa saat user mengetik jumlah DP
        etDpAmount.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val dp = etDpAmount.text.toString().toDoubleOrNull() ?: 0.0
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
            val dp = etDpAmount.text.toString().toDoubleOrNull() ?: 0.0
            if (dp <= 0 || dp > totalBill) {
                android.widget.Toast.makeText(requireContext(), "Jumlah DP tidak valid", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val isQris = rgMethod.checkedRadioButtonId == R.id.rb_dp_qris
            val paymentMethod = if (isQris) "DP-QRIS" else "DP-Cash"

            if (!isManualDate) selectedTransactionDate = System.currentTimeMillis()

            viewModel.checkoutPaymentDp(dp, paymentMethod, selectedTransactionDate) { header, items ->
                activity?.runOnUiThread {
                    com.example.helmfaras.utils.PrintHelper.showPrintPreview(requireContext(), header, items)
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

    private fun showConfirmationDialog(viewModel: MainViewModel, paymentMethod: String) {
         val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_checkout_confirmation, null)
         val btnCancel = dialogView.findViewById<View>(R.id.btn_dialog_cancel)
         val btnConfirm = dialogView.findViewById<View>(R.id.btn_dialog_confirm)

         val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
         val dialog = builder.create()
         dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
         
         btnCancel.setOnClickListener { dialog.dismiss() }
         btnConfirm.setOnClickListener {
            
            // USE LIVE TIME if not Manual Date
            if (!isManualDate) {
                selectedTransactionDate = System.currentTimeMillis()
            }
             
            viewModel.checkoutPayment(paymentMethod, dateTimestamp = selectedTransactionDate) { header, items ->
                activity?.runOnUiThread {
                    com.example.helmfaras.utils.PrintHelper.showPrintPreview(requireContext(), header, items)
                }
            }
            android.widget.Toast.makeText(requireContext(), "Transaksi $paymentMethod Berhasil", android.widget.Toast.LENGTH_SHORT).show()
            
            // Reset date to today after success to avoid accidental repeat backdating
            selectedTransactionDate = System.currentTimeMillis()
            isManualDate = false
            view?.findViewById<TextView>(R.id.tv_pos_date)?.text = "Hari Ini"
            
            dialog.dismiss()
         }
         
         dialog.show()
    }

    private fun showMixPaymentDialog(viewModel: MainViewModel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_mix_payment, null)
        val tvTotal = dialogView.findViewById<TextView>(R.id.tv_total_bill)
        val etCash = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_mix_cash)
        val etQris = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_mix_qris)
        val tvRemaining = dialogView.findViewById<TextView>(R.id.tv_mix_remaining)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_mix)
        val btnPay = dialogView.findViewById<View>(R.id.btn_confirm_mix)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val totalBill = viewModel.totalPrice.value ?: 0.0
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
        tvTotal.text = "Total Tagihan: ${numberFormat.format(totalBill).replace("Rp", "Rp ").replace(",00", "")}"
        tvRemaining.text = "Sisa: ${numberFormat.format(totalBill).replace("Rp", "Rp ").replace(",00", "")}"

        val textWatcher = object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val cash = etCash.text.toString().toDoubleOrNull() ?: 0.0
                val qris = etQris.text.toString().toDoubleOrNull() ?: 0.0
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
            val cash = etCash.text.toString().toDoubleOrNull() ?: 0.0
            val qris = etQris.text.toString().toDoubleOrNull() ?: 0.0
            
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
            
            viewModel.checkoutPayment("Mix", cash, qris, dateTimestamp = selectedTransactionDate) { header, items ->
                activity?.runOnUiThread {
                    com.example.helmfaras.utils.PrintHelper.showPrintPreview(requireContext(), header, items)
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
        val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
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
                val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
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
        val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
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
        val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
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
        val etPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_edit_price_dialog)
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_edit_price)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_edit_price)
        val tvOriginalPrice = dialogView.findViewById<TextView>(R.id.tv_original_price_info)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        tvOriginalPrice.text = "Harga Normal: Rp ${String.format("%,.0f", item.variant.price).replace(",", ".")}"
        etPrice.setText(String.format("%.0f", item.getEffectivePrice()))
        etPrice.requestFocus()

        btnSave.setOnClickListener {
            val newPrice = etPrice.text.toString().toDoubleOrNull()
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

    // Adapter for Variant Edit List (Copied from PosActivity)
    class EditVariantAdapter(
        private val items: MutableList<com.example.helmfaras.data.local.entity.ProductVariant>,
        private val onSave: (com.example.helmfaras.data.local.entity.ProductVariant, Double, Double, Int) -> Unit,
        private val onDelete: (com.example.helmfaras.data.local.entity.ProductVariant) -> Unit
    ) : RecyclerView.Adapter<EditVariantAdapter.ViewHolder>() {
        
        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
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
            holder.etCost.setText(String.format("%.0f", item.costPrice))
            holder.etPrice.setText(String.format("%.0f", item.price))
            
            holder.btnSave.setOnClickListener {
                 val stock = holder.etStock.text.toString().toIntOrNull() ?: item.stock
                 val cost = holder.etCost.text.toString().toDoubleOrNull() ?: item.costPrice
                 val price = holder.etPrice.text.toString().toDoubleOrNull() ?: item.price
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
            val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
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
}
