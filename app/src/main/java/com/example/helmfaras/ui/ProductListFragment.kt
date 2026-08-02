package com.example.helmfaras.ui

import com.example.helmfaras.utils.CurrencyUtils
import com.example.helmfaras.utils.SecurityUtils
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.R
import com.example.helmfaras.ui.MainViewModel
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.material.textfield.TextInputEditText
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProductListFragment : Fragment() {

    private lateinit var viewModel: MainViewModel
    private var printWebView: WebView? = null // Reference to prevent GC during printing
    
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
    
    // Callback to open Add Product page
    // Since we are replacing the main NavHostFragment content, we might need a way to navigate.
    // Assuming MainActivity handles fragment transactions or we just replace here.
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_product_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup ViewModel
        val db = com.example.helmfaras.data.local.AppDatabase.getDatabase(requireContext())
        val roomRepository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = com.example.helmfaras.data.repository.FirebaseRepository(com.google.firebase.firestore.FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        viewModel = ViewModelProvider(requireActivity(), factory)[MainViewModel::class.java]

        // Setup Adapters
        // Setup ChipGroup Filter
        val cgBrandFilter = view.findViewById<com.google.android.material.chip.ChipGroup>(R.id.cg_brand_filter_list)

        val rvProductList = view.findViewById<RecyclerView>(R.id.rv_product_list)
        rvProductList.layoutManager = androidx.recyclerview.widget.GridLayoutManager(requireContext(), 3)
        val productAdapter = ProductListAdapter { master ->
            // On Edit 
            showEditProductDialog(master)
        }
        rvProductList.adapter = productAdapter

        // Export PDF logic
        view.findViewById<View>(R.id.btn_export_pdf).setOnClickListener {
            SecurityUtils.showPasswordConfirmationDialog(requireContext()) {
                showPdfOptionMenu()
            }
        }

        // Sync Cloud logic
        view.findViewById<View>(R.id.btn_sync_cloud)?.setOnClickListener {
            android.widget.Toast.makeText(requireContext(), "Memulai sinkronisasi dengan Firebase Cloud...", android.widget.Toast.LENGTH_SHORT).show()
            viewModel.syncExistingLocalDataToFirebase()
            android.widget.Toast.makeText(requireContext(), "Proses kirim data ke Firebase selesai!", android.widget.Toast.LENGTH_LONG).show()
        }

        // OBSERVERS
        viewModel.posProducts.observe(viewLifecycleOwner) { items ->
             productAdapter.submitList(items)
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
                
                // Compact Style Matching POS - Black Button
                chip.setChipBackgroundColorResource(android.R.color.black)
                chip.setTextColor(android.graphics.Color.WHITE)
                chip.chipStrokeWidth = 0f
                // chip.setChipStrokeColorResource(android.R.color.darker_gray)
                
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

        // FAB
        view.findViewById<View>(R.id.fab_add_product).setOnClickListener {
             androidx.navigation.fragment.NavHostFragment.findNavController(this).navigate(R.id.nav_add_product)
        }
        
        // Initial Loads
        viewModel.loadPosProducts()
        viewModel.loadDistinctValues()
    }

    private fun showEditProductDialog(master: com.example.helmfaras.data.local.entity.ProductMaster) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_product, null)
        val etBrand = dialogView.findViewById<TextInputEditText>(R.id.et_edit_brand)
        val etModel = dialogView.findViewById<TextInputEditText>(R.id.et_edit_model)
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
                         androidx.appcompat.app.AlertDialog.Builder(requireContext())
                            .setTitle("Hapus Varian?")
                            .setMessage("Hapus varian ${variant.color} ${variant.size}?")
                            .setPositiveButton("Hapus") { _, _ ->
                                viewModel.deleteProductVariant(variant.id)
                                loadVariants() // Refresh list
                                android.widget.Toast.makeText(requireContext(), "Varian Dihapus", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Batal", null)
                            .show()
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
        // Fields removed from layout
        val btnSave = dialogView.findViewById<View>(R.id.btn_save_new_variant)
        val btnCancel = dialogView.findViewById<View>(R.id.btn_cancel_add_variant)

        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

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
             
             // Relaxed validation: color or size can be empty
             if (color.isEmpty() && size.isEmpty()) {
                 // But at least one of them should ideally be filled, 
                 // though the request says "or neither". 
                 // If both empty, we allow it as a 'Default' variant.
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

    private fun showPdfOptionMenu() {
        val options = arrayOf("Cetak PDF (Print)", "Bagikan PDF (Share)")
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
        lifecycleScope.launch {
            try {
                val masters = viewModel.getAllMasters()
                val variants = viewModel.getAllVariants()
                
                val sdf = SimpleDateFormat("dd MMMM yyyy HH:mm", Locale.Builder().setLanguage("id").setRegion("ID").build())
                val formattedDate = sdf.format(Date())
                
                val totalMasters = masters.size
                val totalVariants = variants.size
                
                var totalCostValue = 0.0
                var hasRealStock = false
                variants.forEach { v ->
                    if (v.stock < 999999) {
                        totalCostValue += v.costPrice * v.stock
                        hasRealStock = true
                    }
                }
                val totalCostValueFormatted = if (hasRealStock) {
                    CurrencyUtils.formatRp(totalCostValue)
                } else {
                    "-"
                }
                
                var rowNumber = 1
                val sb = StringBuilder()
                masters.forEach { master ->
                    val mVariants = variants.filter { it.masterId == master.id }
                    mVariants.forEach { v ->
                        val variantLabel = when {
                            v.color.isNotEmpty() && v.size.isNotEmpty() -> "${v.color} - ${v.size}"
                            v.color.isNotEmpty() -> v.color
                            v.size.isNotEmpty() -> v.size
                            else -> "Default"
                        }
                        sb.append("<tr>")
                        sb.append("<td class=\"num-col\">$rowNumber</td>")
                        sb.append("<td><strong>${master.brand}</strong> ${master.modelName}</td>")
                        sb.append("<td>$variantLabel</td>")
                        sb.append("<td class=\"right-col\">${CurrencyUtils.formatRp(v.costPrice)}</td>")
                        sb.append("<td class=\"right-col\">${CurrencyUtils.formatRp(v.price)}</td>")
                        sb.append("</tr>")
                        rowNumber++
                    }
                }
                val rowsHtml = sb.toString()
                
                val htmlContent = """
                    <html>
                    <head><style>
                        body { font-family: Arial, sans-serif; padding: 30px; color: #1A1A1A; line-height: 1.4; }
                        .header { text-align: center; margin-bottom: 40px; border-bottom: 3px solid #000; padding-bottom: 10px; }
                        h1 { margin: 0; font-size: 24px; text-transform: uppercase; letter-spacing: 1px; }
                        .period { font-size: 14px; color: #444; margin-top: 5px; }
                        
                        .summary-table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }
                        .summary-box { background: #F8F8F8; padding: 15px; border-radius: 4px; text-align: center; border: 1px solid #EEE; }
                        .summary-label { font-size: 11px; color: #666; text-transform: uppercase; margin-bottom: 5px; }
                        .summary-value { font-size: 18px; font-weight: bold; }
                        
                        table { width: 100%; border-collapse: collapse; margin-bottom: 20px; }
                        th { text-align: left; padding: 10px; border-bottom: 2px solid #000; font-size: 12px; text-transform: uppercase; background-color: #F5F5F5; }
                        td { padding: 10px; border-bottom: 1px solid #EEE; font-size: 12px; }
                        .num-col { text-align: center; width: 40px; }
                        .right-col { text-align: right; }
                        .stock-infinity { color: #888; font-style: italic; }
                    </style></head>
                    <body>
                        <div class="header">
                            <h1>Laporan Data Produk & Modal Barang</h1>
                            <div class="period">Gallery Helmet Payakumbuh</div>
                            <div class="period" style="font-size: 11px; color: #666; margin-top: 8px;">Dicetak pada: $formattedDate</div>
                        </div>
                        
                        <table class="summary-table">
                            <tr>
                                <td width="50%">
                                    <div class="summary-box">
                                        <div class="summary-label">Total Jenis Produk</div>
                                        <div class="summary-value">$totalMasters</div>
                                    </div>
                                </td>
                                <td width="50%">
                                    <div class="summary-box">
                                        <div class="summary-label">Total Varian</div>
                                        <div class="summary-value">$totalVariants</div>
                                    </div>
                                </td>
                            </tr>
                        </table>
        
                        <table>
                            <thead>
                                <tr>
                                    <th class="num-col">No</th>
                                    <th>Merk & Model</th>
                                    <th>Varian</th>
                                    <th class="right-col">Harga Modal</th>
                                    <th class="right-col">Harga Jual</th>
                                </tr>
                            </thead>
                            <tbody>
                                $rowsHtml
                            </tbody>
                        </table>
                    </body>
                    </html>
                """.trimIndent()
                
                // Show immediate feedback to user
                android.widget.Toast.makeText(requireContext(), "Menyiapkan cetak laporan...", android.widget.Toast.LENGTH_SHORT).show()

                val webView = WebView(requireContext())
                printWebView = webView // Keep a strong reference to prevent GC during printing
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (shouldShare) {
                            val fileName = "Database_Modal_Barang_${System.currentTimeMillis()}"
                            com.example.helmfaras.utils.PdfShareHelper.sharePdfFromWebView(requireContext(), webView, fileName)
                        } else {
                            createPdfFromWebView(webView)
                        }
                    }
                }
            } catch (e: Exception) {
                android.widget.Toast.makeText(requireContext(), "Gagal menyiapkan PDF: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun createPdfFromWebView(webView: WebView) {
        val printManager = requireContext().getSystemService(android.content.Context.PRINT_SERVICE) as PrintManager
        val printAdapter = webView.createPrintDocumentAdapter("Database_Modal_Barang_${System.currentTimeMillis()}")
        val jobName = "Database_Modal_Barang_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}"
        
        printManager.print(jobName, printAdapter, PrintAttributes.Builder().build())
        android.widget.Toast.makeText(requireContext(), "Membuka dialog cetak...", android.widget.Toast.LENGTH_SHORT).show()
    }

    // Adapter for Variant Edit List (Copied Logic)
    inner class EditVariantAdapter(
        private val items: MutableList<com.example.helmfaras.data.local.entity.ProductVariant>,
        private val onSave: (com.example.helmfaras.data.local.entity.ProductVariant, Double, Double, Int) -> Unit,
        private val onDelete: (com.example.helmfaras.data.local.entity.ProductVariant) -> Unit
    ) : RecyclerView.Adapter<EditVariantAdapter.ViewHolder>() {
        
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_variant_name)
            val etStock: TextInputEditText = view.findViewById(R.id.et_stock)
            val etCost: TextInputEditText = view.findViewById(R.id.et_cost)
            val etPrice: TextInputEditText = view.findViewById(R.id.et_price)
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
                 
                 // Strip symbols before parsing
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
}

// Helper Class to avoid massive duplication if possible, 
// OR just put the Adapter class here.
class ProductListAdapter(private val onEdit: (com.example.helmfaras.data.local.entity.ProductMaster) -> Unit) : RecyclerView.Adapter<ProductListAdapter.ViewHolder>() {
    
    private var items = listOf<MainViewModel.PosProductItem>()

    fun submitList(newItems: List<MainViewModel.PosProductItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvBrand: TextView = view.findViewById(R.id.tv_brand)
        val tvTitle: TextView = view.findViewById(R.id.tv_title)
        val tvPrice: TextView = view.findViewById(R.id.tv_price)
        val tvCost: TextView = view.findViewById(R.id.tv_cost_price)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_product_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvBrand.text = item.master.brand
        holder.tvTitle.text = item.master.modelName
        
        // Format price
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
        val priceStr = numberFormat.format(item.displayPrice).replace("Rp", "Rp ").replace(",00", "")
        val costStr = numberFormat.format(item.displayCostPrice).replace("Rp", "Rp ").replace(",00", "")
        
        holder.tvPrice.text = priceStr
        holder.tvCost.text = "Modal: $costStr"
        
        holder.root.setOnClickListener { onEdit(item.master) }
    }

    override fun getItemCount() = items.size
}

// Since I cannot easily share the Edit Logic without refactoring PosFragment, 
// I will temporarily implement a Toast, OR checking previous files 
// checking PosFragment.kt again, the logic is self contained. 
// I will copy it into a new file `EditProductHelper.kt` or `UiUtils.kt` to share it?
// Or just copy paste into this fragment file for speed and safety.
// I will copy paste it to ProductListFragment.kt for now. 
