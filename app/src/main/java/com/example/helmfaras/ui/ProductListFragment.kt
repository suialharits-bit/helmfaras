package com.example.helmfaras.ui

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

class ProductListFragment : Fragment() {

    private lateinit var viewModel: MainViewModel
    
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
        val repository = com.example.helmfaras.data.repository.HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val factory = HelmViewModelFactory(repository)
        viewModel = ViewModelProvider(requireActivity(), factory)[MainViewModel::class.java]

        // Setup Adapters
        // Setup ChipGroup Filter
        val cgBrandFilter = view.findViewById<com.google.android.material.chip.ChipGroup>(R.id.cg_brand_filter_list)

        val rvProductList = view.findViewById<RecyclerView>(R.id.rv_product_list)
        rvProductList.layoutManager = LinearLayoutManager(requireContext())
        val productAdapter = ProductListAdapter { master ->
            // On Edit 
            showEditProductDialog(master)
        }
        rvProductList.adapter = productAdapter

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

    // Adapter for Variant Edit List (Copied Logic)
    class EditVariantAdapter(
        private val items: MutableList<com.example.helmfaras.data.local.entity.ProductVariant>,
        private val onSave: (com.example.helmfaras.data.local.entity.ProductVariant, Double, Double, Int) -> Unit,
        private val onDelete: (com.example.helmfaras.data.local.entity.ProductVariant) -> Unit
    ) : RecyclerView.Adapter<EditVariantAdapter.ViewHolder>() {
        
        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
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
        val tvName: TextView = view.findViewById(R.id.tv_product_name_list)
        val tvDetails: TextView = view.findViewById(R.id.tv_product_details_list)
        val btnEdit: View = view.findViewById(R.id.btn_edit_item_list)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_product_list, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvName.text = "${item.master.brand} ${item.master.modelName}"
        
        // Format price
        val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("id", "ID"))
        val priceStr = numberFormat.format(item.displayPrice).replace("Rp", "Rp ").replace(",00", "")
        
        holder.tvDetails.text = "Mulai dari $priceStr"
        
        holder.root.setOnClickListener { onEdit(item.master) }
        holder.btnEdit.setOnClickListener { onEdit(item.master) }
    }

    override fun getItemCount() = items.size
}

// Since I cannot easily share the Edit Logic without refactoring PosFragment, 
// I will temporarily implement a Toast, OR checking previous files 
// checking PosFragment.kt again, the logic is self contained. 
// I will copy it into a new file `EditProductHelper.kt` or `UiUtils.kt` to share it?
// Or just copy paste into this fragment file for speed and safety.
// I will copy paste it to ProductListFragment.kt for now. 
