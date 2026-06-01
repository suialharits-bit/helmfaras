package com.example.helmfaras.ui

import com.example.helmfaras.utils.CurrencyUtils
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.helmfaras.R
import com.example.helmfaras.data.local.AppDatabase
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.repository.HelmRepository
import com.example.helmfaras.data.repository.FirebaseRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.example.helmfaras.databinding.ActivityProductBinding
import com.example.helmfaras.ui.adapter.TempVariantAdapter
import com.google.android.material.textfield.TextInputLayout

class ProductFragment : Fragment() {
    private var _binding: ActivityProductBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    private lateinit var tempAdapter: TempVariantAdapter
    
    private val tempVariants = mutableListOf<ProductVariant>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityProductBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val db = AppDatabase.getDatabase(requireContext())
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]

        setupAdapter()
        setupDynamicInputs()
        setupListeners()
        setupObservers()

        CurrencyUtils.setupCurrencyFormat(binding.etBulkPrice)
        CurrencyUtils.setupCurrencyFormat(binding.etBulkCostPrice)
        viewModel.loadDistinctValues()
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupAdapter() {
        tempAdapter = TempVariantAdapter { variant ->
            tempVariants.remove(variant)
            tempAdapter.submitList(tempVariants)
        }
        binding.rvTempVariants.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTempVariants.adapter = tempAdapter
    }
    
    private fun setupObservers() {
        viewModel.distinctBrands.observe(viewLifecycleOwner) { brands ->
            val adapter = ArrayAdapter(requireContext(), R.layout.item_autocomplete, brands)
            binding.etBrand.setAdapter(adapter)
            binding.etBrand.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
            setupAutoComplete(binding.etBrand)
        }
        
        viewModel.distinctColors.observe(viewLifecycleOwner) { colors ->
            val adapter = ArrayAdapter(requireContext(), R.layout.item_autocomplete, colors)
            binding.etManualColor.setAdapter(adapter)
            binding.etManualColor.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
            setupAutoComplete(binding.etManualColor)
        }
        
        viewModel.distinctSizes.observe(viewLifecycleOwner) { sizes ->
            val adapter = ArrayAdapter(requireContext(), R.layout.item_autocomplete, sizes)
            binding.etManualSize.setAdapter(adapter)
            binding.etManualSize.setDropDownBackgroundResource(R.drawable.bg_autocomplete_popup)
            setupAutoComplete(binding.etManualSize)
        }
    }
    
    private fun setupDynamicInputs() {
        // No dynamic inputs anymore
    }

    private fun setupListeners() {
        // Back button
        binding.btnBack.visibility = View.VISIBLE
        binding.btnBack.setOnClickListener {
             androidx.navigation.fragment.NavHostFragment.findNavController(this).popBackStack()
        }
        
        binding.btnAddManualVariant.setOnClickListener {
            addManualVariant()
        }
        
        binding.btnSaveProduct.setOnClickListener {
            saveProduct()
        }
    }

    private fun setupAutoComplete(textView: AutoCompleteTextView) {
        textView.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                textView.showDropDown()
            }
        }
        textView.setOnClickListener {
            textView.showDropDown()
        }
        textView.threshold = 1 
    }

    private fun addManualVariant() {
        val color = binding.etManualColor.text.toString().trim()
        val size = binding.etManualSize.text.toString().trim()
        
        val priceStr = CurrencyUtils.cleanNumberString(binding.etBulkPrice.text.toString())
        val price = priceStr.toDoubleOrNull()
        
        val costPriceStr = CurrencyUtils.cleanNumberString(binding.etBulkCostPrice.text.toString())
        val costPrice = costPriceStr.toDoubleOrNull() ?: 0.0
        
        // Stock removed as per request (default to infinity/high number)
        val stock = 999999
        
        if (price == null) {
            Toast.makeText(requireContext(), "Isi Harga Jual (Default)", Toast.LENGTH_SHORT).show()
            return
        }

        // Improved duplicate check: only block if BOTH color and size are the same AND not "-"
        // This allows multiple variants with "-" for color or size
        val exists = tempVariants.any { existing ->
            val sameColor = existing.color.equals(color, true)
            val sameSize = existing.size.equals(size, true)
            
            // Only consider it a duplicate if:
            // 1. Both color and size match, AND
            // 2. At least one of them is not "-" (to allow multiple generic variants)
            // Allow multiple variants with both color and size empty
            sameColor && sameSize && !(color.isEmpty() && size.isEmpty())
        }
        
        if (exists) {
            Toast.makeText(requireContext(), "Varian ini sudah ada!", Toast.LENGTH_SHORT).show()
            return
        }

        val variant = ProductVariant(
            masterId = 0,
            color = color,
            size = size,
            price = price,
            costPrice = costPrice,
            stock = stock
        )
        tempVariants.add(variant)
        tempAdapter.submitList(tempVariants)
        
        // Clear Color/Size for next input, but keep Price/Stock
        binding.etManualColor.setText("")
        binding.etManualSize.setText("")
        binding.etManualColor.requestFocus()
        
        Toast.makeText(requireContext(), "Varian ditambahkan", Toast.LENGTH_SHORT).show()
    }

    private fun saveProduct() {
        val brand = binding.etBrand.text.toString().trim()
        val model = binding.etModel.text.toString().trim()
        
        if (brand.isEmpty() || model.isEmpty()) {
             Toast.makeText(requireContext(), "Merk dan Model wajib diisi", Toast.LENGTH_SHORT).show()
             return
        }
        
        // Optional variants: If empty, generate default
        val variantsToSave = if (tempVariants.isEmpty()) {
             val priceStr = CurrencyUtils.cleanNumberString(binding.etBulkPrice.text.toString())
             val costPriceStr = CurrencyUtils.cleanNumberString(binding.etBulkCostPrice.text.toString())
             
             if (priceStr.isEmpty()) {
                  Toast.makeText(requireContext(), "Harga Jual wajib diisi (untuk varian default)", Toast.LENGTH_SHORT).show()
                  return
             }
             
             val price = priceStr.toDoubleOrNull() ?: 0.0
             val costPrice = costPriceStr.toDoubleOrNull() ?: 0.0
             val stock = 999999
             
             listOf(ProductVariant(
                 masterId = 0,
                 color = "",
                 size = "",
                 price = price,
                 costPrice = costPrice,
                 stock = stock
             ))
        } else {
             tempVariants.toList()
        }
        
        viewModel.addProduct(brand, model, variantsToSave)
        
        Toast.makeText(requireContext(), "Disimpan ke Database!", Toast.LENGTH_SHORT).show()
        
        // Clear fields instead of finish
        binding.etBrand.setText("")
        binding.etModel.setText("")
        binding.etBulkPrice.setText("")
        binding.etBulkCostPrice.setText("")
        tempVariants.clear()
        tempAdapter.submitList(tempVariants)
        binding.etManualColor.setText("")
        binding.etManualSize.setText("")
    }

}

