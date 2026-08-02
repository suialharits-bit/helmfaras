package com.example.helmfaras.ui

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.data.repository.HelmRepository
import com.example.helmfaras.data.repository.FirebaseRepository
import com.example.helmfaras.data.repository.FirebaseRealtimeRepository
import kotlinx.coroutines.launch
import android.util.Log

class MainViewModel(
    private val repository: HelmRepository,
    private val firebaseRepository: FirebaseRepository,
    private val firebaseRealtimeRepository: FirebaseRealtimeRepository = FirebaseRealtimeRepository(
        com.google.firebase.database.FirebaseDatabase.getInstance("https://galeryhelmet-default-rtdb.asia-southeast1.firebasedatabase.app")
    )
) : ViewModel() {

    fun syncExistingLocalDataToFirebase() {
        viewModelScope.launch {
            try {
                val roomMasters = repository.getAllMasters()
                val roomVariants = repository.getAllVariants()
                val roomHeaders = repository.getAllTransactions()
                val roomExpenses = repository.getAllExpenses()

                roomMasters.forEach { firebaseRealtimeRepository.saveProductMaster(it) }
                roomVariants.forEach { firebaseRealtimeRepository.saveProductVariant(it) }
                roomHeaders.forEach { header ->
                    val items = repository.getTransactionItems(header.id)
                    firebaseRealtimeRepository.saveTransaction(header, items)
                }
                roomExpenses.forEach { firebaseRealtimeRepository.saveExpense(it) }
                Log.d("Sync", "Semua data lama lokal berhasil diunggah ke Realtime Database!")
            } catch (e: Exception) {
                Log.e("Sync", "Gagal upload data lama lokal ke Realtime Database: ${e.message}", e)
            }
        }
    }

    fun migrateDataFromRoomToFirebase(onComplete: (Int, Int, Int) -> Unit) {
        viewModelScope.launch {
            val roomMasters = repository.getAllMasters()
            val roomHeaders = repository.getAllTransactions()

            if (roomMasters.isEmpty() && roomHeaders.isEmpty()) {
                // Local DB is empty, pull from Realtime Database
                try {
                    val fbMasters = firebaseRealtimeRepository.getAllMasters()
                    val fbVariants = firebaseRealtimeRepository.getAllVariants()
                    val fbHeaders = firebaseRealtimeRepository.getAllTransactions()
                    val fbItems = firebaseRealtimeRepository.getAllTransactionItems()
                    val fbExpenses = firebaseRealtimeRepository.getAllExpenses()

                    var restoredMasters = 0
                    var restoredTransactions = 0
                    var restoredExpenses = 0

                    fbMasters.forEach {
                        repository.addProductMaster(it)
                        restoredMasters++
                    }
                    fbVariants.forEach {
                        repository.addProductVariant(it)
                    }
                    fbHeaders.forEach { header ->
                        val items = fbItems.filter { it.transactionId == header.id }
                        repository.saveTransaction(header, items)
                        restoredTransactions++
                    }
                    fbExpenses.forEach {
                        repository.addExpense(it)
                        restoredExpenses++
                    }

                    loadMasters()
                    loadPosProducts()
                    loadHistory()
                    loadExpenses(date = System.currentTimeMillis())
                    loadCashBalance()

                    onComplete(restoredMasters, restoredTransactions, restoredExpenses)
                } catch (e: Exception) {
                    Log.e("Migration", "Gagal restore dari Realtime DB: ${e.message}", e)
                    onComplete(0, 0, 0)
                }
                return@launch
            }

            // If local DB has data, upload to Realtime Database
            val roomVariants = repository.getAllVariants()
            val roomExpenses = repository.getAllExpenses()

            var uploadedMasters = 0
            var uploadedHeaders = 0
            var uploadedExpenses = 0

            roomMasters.forEach {
                firebaseRealtimeRepository.saveProductMaster(it)
                uploadedMasters++
            }
            roomVariants.forEach {
                firebaseRealtimeRepository.saveProductVariant(it)
            }
            roomHeaders.forEach { header ->
                val items = repository.getTransactionItems(header.id)
                firebaseRealtimeRepository.saveTransaction(header, items)
                uploadedHeaders++
            }
            roomExpenses.forEach {
                firebaseRealtimeRepository.saveExpense(it)
                uploadedExpenses++
            }

            onComplete(uploadedMasters, uploadedHeaders, uploadedExpenses)
        }
    }

    // --- Product Management State ---

    // --- Product Management State ---
    private val _allMasters = MutableLiveData<List<ProductMaster>>()
    val allMasters: LiveData<List<ProductMaster>> = _allMasters

    private val _variantsForMaster = MutableLiveData<List<ProductVariant>>()
    val variantsForMaster: LiveData<List<ProductVariant>> = _variantsForMaster

    // Autocomplete Data
    private val _distinctBrands = MutableLiveData<List<String>>()
    val distinctBrands: LiveData<List<String>> = _distinctBrands
    
    private val _distinctColors = MutableLiveData<List<String>>()
    val distinctColors: LiveData<List<String>> = _distinctColors
    
    private val _distinctSizes = MutableLiveData<List<String>>()
    val distinctSizes: LiveData<List<String>> = _distinctSizes
    
    // For POS Grid
    data class PosProductItem(
        val master: ProductMaster,
        val displayPrice: Double, // e.g., min price or first variant price
        val displayCostPrice: Double = 0.0 // Modal
    )
    
    private val _posProducts = MutableLiveData<List<PosProductItem>>()
    // No longer public, we expose filtered list
    
    private val _selectedBrand = MutableLiveData<String?>(null) // null = All
    val selectedBrand: LiveData<String?> = _selectedBrand

    // MediatorLiveData or SwitchMap could work, but for simplicity let's use a function 
    // that recombines or just a separate LiveData updated whenever sources change.
    // Actually, distinct MediatorLiveData is best.
    private val _filteredPosProducts = androidx.lifecycle.MediatorLiveData<List<PosProductItem>>()
    val posProducts: LiveData<List<PosProductItem>> = _filteredPosProducts 
    // We keep the name 'posProducts' to avoid breaking Activity, but it's now filtered.
    // Or better, let's rename to 'filteredProducts' to be clear and update Activity.
    // Let's keep 'posProducts' as the RAW list and expose 'gridItems' as filtered.
    
    val gridItems: LiveData<List<PosProductItem>> = _filteredPosProducts

    init {
        _filteredPosProducts.addSource(_posProducts) { filterGrid() }
        _filteredPosProducts.addSource(_selectedBrand) { filterGrid() }
    }
    
    private fun filterGrid() {
        val currentList = _posProducts.value ?: emptyList()
        val brand = _selectedBrand.value
        
        if (brand == null || brand == "Semua") {
            _filteredPosProducts.value = currentList
        } else {
            _filteredPosProducts.value = currentList.filter { it.master.brand.equals(brand, ignoreCase = true) }
        }
    }

    private val _allVariants = MutableLiveData<List<ProductVariant>>()
    val allVariants: LiveData<List<ProductVariant>> = _allVariants

    // --- Cart State ---
    // Pair of (Variant, Quantity). Ideally Create a CartItem or similar model
    data class CartItem(
        val variant: ProductVariant,
        val productName: String, 
        val qty: Int,
        val customPrice: Double? = null, // Custom price for discounts/special pricing
        val notes: String? = null
    ) {
        // Get effective price (custom if set, otherwise variant price)
        fun getEffectivePrice(): Double = customPrice ?: variant.price
    }
    
    private val _cartItems = MutableLiveData<List<CartItem>>(emptyList())
    val cartItems: LiveData<List<CartItem>> = _cartItems

    private val _transactionNotes = MutableLiveData<String>("")
    val transactionNotes: LiveData<String> = _transactionNotes

    fun setTransactionNotes(notes: String) {
        _transactionNotes.value = notes
    }

    fun clearTransactionNotes() {
        _transactionNotes.value = ""
    }

    private val _totalPrice = MutableLiveData(0.0)
    val totalPrice: LiveData<Double> = _totalPrice
    
    // --- Transaction History ---
    data class TransactionDisplayItem(
        val header: TransactionHeader,
        val productSummary: String
    )

    private val _transactionHistory = MutableLiveData<List<TransactionDisplayItem>>()
    val transactionHistory: LiveData<List<TransactionDisplayItem>> = _transactionHistory

    private val _productHistory = MutableLiveData<List<TransactionDisplayItem>>()
    val productHistory: LiveData<List<TransactionDisplayItem>> = _productHistory




    // --- Expense State ---
    private val _expenses = MutableLiveData<List<com.example.helmfaras.data.local.entity.Expense>>()
    val expenses: LiveData<List<com.example.helmfaras.data.local.entity.Expense>> = _expenses
    
    // --- Profit Analysis State ---
    private val _salesProfit = MutableLiveData(0.0)
    val salesProfit: LiveData<Double> = _salesProfit
    
    private val _totalExpenses = MutableLiveData(0.0)
    val totalExpenses: LiveData<Double> = _totalExpenses
    
    private val _netProfit = MutableLiveData(0.0)
    val netProfit: LiveData<Double> = _netProfit

    private val _totalCashBalance = MutableLiveData(0.0)
    val totalCashBalance: LiveData<Double> = _totalCashBalance

    private val _totalCashIncome = MutableLiveData(0.0)
    val totalCashIncome: LiveData<Double> = _totalCashIncome

    private val _totalCashExpense = MutableLiveData(0.0)
    val totalCashExpense: LiveData<Double> = _totalCashExpense

    private val _topProducts = MutableLiveData<List<com.example.helmfaras.data.local.entity.TopProduct>>()
    val topProducts: LiveData<List<com.example.helmfaras.data.local.entity.TopProduct>> = _topProducts
    
    private val _revenue = MutableLiveData(0.0)
    val revenue: LiveData<Double> = _revenue

    private val _transactionCount = MutableLiveData(0)
    val transactionCount: LiveData<Int> = _transactionCount

    private val _totalItemsSold = MutableLiveData(0)
    val totalItemsSold: LiveData<Int> = _totalItemsSold

    // Functions
    fun loadMasters() {
        viewModelScope.launch {
            try {
                _allMasters.value = repository.getAllMasters()
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadMasters error: ${e.message}", e)
            }
        }
    }

    fun loadDistinctValues() {
        viewModelScope.launch {
            try {
                _distinctBrands.value = repository.getDistinctBrands()
                _distinctColors.value = repository.getDistinctColors()
                _distinctSizes.value = repository.getDistinctSizes()
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadDistinctValues error: ${e.message}", e)
            }
        }
    }
    
    fun selectBrand(brand: String?) {
        _selectedBrand.value = brand
    }

    fun loadPosProducts() {
        viewModelScope.launch {
            try {
                val masters = repository.getAllMasters()
                val variants = repository.getAllVariants()
                
                val items = masters.map { master ->
                    val masterVariants = variants.filter { it.masterId == master.id }
                    val price = masterVariants.minOfOrNull { it.price } ?: 0.0
                    val cost = masterVariants.minOfOrNull { it.costPrice } ?: 0.0
                    PosProductItem(master, price, cost)
                }.sortedBy { it.displayPrice }
                _posProducts.value = items
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadPosProducts error: ${e.message}", e)
                _posProducts.value = emptyList()
            }
        }
    }

    fun loadVariantsByMaster(masterId: Int) {
        viewModelScope.launch {
            try {
                _variantsForMaster.value = repository.getVariantsByMaster(masterId)
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadVariantsByMaster error: ${e.message}", e)
            }
        }
    }
    
    suspend fun getVariants(masterId: Int): List<ProductVariant> {
        return repository.getVariantsByMaster(masterId)
    }
    
    fun loadAllVariants() {
        viewModelScope.launch {
            _allVariants.value = repository.getAllVariants()
        }
    }
    
    suspend fun getMasterName(id: Int): String {
        return repository.getMasterById(id)?.let { "${it.brand} ${it.modelName}" } ?: "Unknown"
    }

    suspend fun getAllMasters(): List<ProductMaster> {
        return repository.getAllMasters()
    }

    suspend fun getAllVariants(): List<ProductVariant> {
        return repository.getAllVariants()
    }

    suspend fun exportProductsToCsv(): String {
        val masters = repository.getAllMasters()
        val variants = repository.getAllVariants()
        
        val sb = StringBuilder()
        sb.append("Merk;Model;Varian;Harga Jual;Harga Modal;Stok\n")
        
        masters.forEach { master ->
            val mVariants = variants.filter { it.masterId == master.id }
            mVariants.forEach { v ->
                val variantLabel = when {
                    v.color.isNotEmpty() && v.size.isNotEmpty() -> "${v.color} - ${v.size}"
                    v.color.isNotEmpty() -> v.color
                    v.size.isNotEmpty() -> v.size
                    else -> "Default"
                }
                sb.append("${master.brand};${master.modelName};$variantLabel;${v.price};${v.costPrice};${v.stock}\n")
            }
        }
        return sb.toString()
    }

    suspend fun exportDetailedReportToCsv(periodText: String, start: Long, end: Long): String {
        val headers = repository.getTransactionsByDateRange(start, end)
        val expensesList = repository.getExpensesByDateRange(start, end)
        val topSelling = repository.getTopSellingProductsInRange(start, end)
        
        val sb = StringBuilder()
        val sdf = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault())

        // 1. Header & Summary
        sb.append("LAPORAN KEUANGAN GALLERY HELMET PAYAKUMBUH\n")
        sb.append("Periode:;$periodText\n\n")
        
        val totalRevenue = _revenue.value ?: 0.0
        val totalExp = _totalExpenses.value ?: 0.0
        val net = _netProfit.value ?: 0.0
        
        sb.append("RINGKASAN\n")
        sb.append("Total Pendapatan (Omset);Rp ${String.format("%.0f", totalRevenue)}\n")
        sb.append("Total Pengeluaran;Rp ${String.format("%.0f", totalExp)}\n")
        sb.append("Laba Bersih;Rp ${String.format("%.0f", net)}\n\n")

        // 2. Detail Penjualan
        sb.append("DETAIL TRANSAKSI PENJUALAN\n")
        sb.append("Tanggal;Kasir;Jenis;Nama Produk;Varian;Qty;Harga Jual;Harga Modal;Total Pendapatan;Total Modal;Laba Kotor;Catatan\n")
        
        headers.sortedByDescending { it.dateTimestamp }.forEach { header ->
            val items = repository.getTransactionItems(header.id)
            val type = if (header.isPaidOff) "Lunas" else "DP/Cicilan"
            val itemsSum = items.sumOf { it.priceSnapshot * it.quantity }
            
            items.forEach { item ->
                val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else 0.0
                val revenue = item.priceSnapshot * item.quantity
                val totalCost = cost * item.quantity
                val profit = revenue - totalCost
                
                sb.append("${sdf.format(java.util.Date(header.dateTimestamp))};")
                sb.append("${header.cashierName};")
                sb.append("$type;")
                sb.append("${item.productNameSnapshot};")
                sb.append("${item.variantSnapshot};")
                sb.append("${item.quantity};")
                sb.append("${item.priceSnapshot};")
                sb.append("$cost;")
                sb.append("$revenue;")
                sb.append("$totalCost;")
                sb.append("$profit;")
                val itemNotes = if (!item.notes.isNullOrEmpty()) " [Catatan Item: ${item.notes}]" else ""
                val combinedNotes = "${header.notes ?: ""}$itemNotes".trim()
                sb.append("${combinedNotes.replace("\n", " ")};")
                sb.append("\n")
            }
            
            val discount = header.totalAmount - itemsSum
            if (kotlin.math.abs(discount) > 0.01) {
                val label = if (discount < 0) "Diskon Transaksi" else "Penyesuaian Transaksi"
                sb.append("${sdf.format(java.util.Date(header.dateTimestamp))};")
                sb.append("${header.cashierName};")
                sb.append("$type;")
                sb.append("$label;;")
                sb.append("1;")
                sb.append("$discount;")
                sb.append("0.0;")
                sb.append("$discount;")
                sb.append("0.0;")
                sb.append("$discount;")
                sb.append("${(header.notes ?: "").replace("\n", " ")};")
                sb.append("\n")
            }
        }
        sb.append("\n")

        // 3. Detail Pengeluaran & Pemasukan Manual
        sb.append("DETAIL PENGELUARAN & PEMASUKAN LAIN\n")
        sb.append("Tanggal;Jenis;Kategori;Nominal;Catatan\n")
        
        val nonReporting = listOf("Uang Masuk", "Uang Keluar")
        expensesList.filter { it.description !in nonReporting }.sortedByDescending { it.dateTimestamp }.forEach { exp ->
            val type = if (exp.isIncome) "Pemasukan" else "Pengeluaran"
            sb.append("${sdf.format(java.util.Date(exp.dateTimestamp))};")
            sb.append("$type;")
            sb.append("${exp.description};")
            sb.append("${exp.amount};")
            sb.append("${(exp.notes ?: "").replace("\n", " ")};")
            sb.append("\n")
        }
        sb.append("\n")

        // 4. Produk Terlaris
        sb.append("AKUMULASI PRODUK TERJUAL\n")
        sb.append("Nama Produk;Varian;Total Terjual;Total Omset;Total Laba\n")
        topSelling.forEach { ts ->
            sb.append("${ts.productName};")
            sb.append("${ts.variantName};")
            sb.append("${ts.totalQty};")
            sb.append("${ts.totalRevenue};")
            sb.append("${ts.totalProfit};")
            sb.append("\n")
        }

        return sb.toString()
    }

    fun loadTopProducts(date: Long? = null, month: Int? = null, year: Int? = null) {
        viewModelScope.launch {
            val start: Long
            val end: Long

            when {
                month != null && year != null -> {
                    val cal = java.util.Calendar.getInstance()
                    cal.set(year, month, 1, 0, 0, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    start = cal.timeInMillis
                    cal.add(java.util.Calendar.MONTH, 1)
                    end = cal.timeInMillis - 1
                    _topProducts.value = repository.getTopSellingProductsInRange(start, end)
                }
                date != null -> {
                    val cal = java.util.Calendar.getInstance()
                    cal.timeInMillis = date
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                    cal.set(java.util.Calendar.MINUTE, 0)
                    cal.set(java.util.Calendar.SECOND, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    start = cal.timeInMillis
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                    cal.set(java.util.Calendar.MINUTE, 59)
                    cal.set(java.util.Calendar.SECOND, 59)
                    end = cal.timeInMillis
                    _topProducts.value = repository.getTopSellingProductsInRange(start, end)
                }
                else -> {
                    _topProducts.value = repository.getTopSellingProducts()
                }
            }
        }
    }

    fun addProduct(brand: String, model: String, variants: List<ProductVariant>) {
        viewModelScope.launch {
            val masterId = repository.addProductMaster(ProductMaster(brand = brand, modelName = model))
            val masterObj = ProductMaster(id = masterId.toInt(), brand = brand, modelName = model)
            try {
                firebaseRepository.addProductMaster(masterObj)
                firebaseRealtimeRepository.saveProductMaster(masterObj)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal addProductMaster ke Firebase: ${e.message}")
            }
            variants.forEach { variant ->
                val variantId = repository.addProductVariant(variant.copy(masterId = masterId.toInt()))
                val variantObj = variant.copy(id = variantId.toInt(), masterId = masterId.toInt())
                try {
                    firebaseRepository.addProductVariant(variantObj)
                    firebaseRealtimeRepository.saveProductVariant(variantObj)
                } catch (e: Exception) {
                    Log.e("Firebase", "Gagal addProductVariant ke Firebase: ${e.message}")
                }
            }
            loadMasters() // Refresh
        }
    }
    
    fun addVariant(variant: ProductVariant, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val variantId = repository.addProductVariant(variant)
            val variantObj = variant.copy(id = variantId.toInt())
            try {
                firebaseRepository.addProductVariant(variantObj)
                firebaseRealtimeRepository.saveProductVariant(variantObj)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal addVariant ke Firebase: ${e.message}")
            }
            onComplete()
            loadPosProducts() // Refresh main grid if needed
        }
    }
    
    // Cart Logic
    fun updateProductMaster(id: Int, brand: String, model: String) = viewModelScope.launch {
        repository.updateProductMaster(id, brand, model)
        val masterObj = ProductMaster(id = id, brand = brand, modelName = model)
        try {
            firebaseRepository.updateProductMaster(id, brand, model)
            firebaseRealtimeRepository.saveProductMaster(masterObj)
        } catch (e: Exception) {
            Log.e("Firebase", "Gagal updateProductMaster ke Firebase: ${e.message}")
        }
        loadPosProducts() // Refresh list
    }

    fun updateProductVariant(id: Int, price: Double, cost: Double, stock: Int) = viewModelScope.launch {
        repository.updateProductVariant(id, price, cost, stock)
        try {
            firebaseRepository.updateProductVariant(id, price, cost, stock)
            // Fetch updated variant to save into Realtime Database
            allVariants.value?.find { it.id == id }?.let {
                firebaseRealtimeRepository.saveProductVariant(it.copy(price = price, costPrice = cost, stock = stock))
            }
        } catch (e: Exception) {
            Log.e("Firebase", "Gagal updateProductVariant ke Firebase: ${e.message}")
        }
        loadPosProducts() // Refresh list
    }
    
    fun deleteProduct(masterId: Int) = viewModelScope.launch {
        repository.deleteProductMaster(masterId)
        try {
            firebaseRepository.deleteProductMaster(masterId)
            firebaseRealtimeRepository.deleteProductMaster(masterId)
        } catch (e: Exception) {
            Log.e("Firebase", "Gagal deleteProductMaster ke Firebase: ${e.message}")
        }
        loadPosProducts()
    }

    fun deleteProductVariant(variantId: Int) = viewModelScope.launch {
        repository.deleteProductVariant(variantId)
        try {
            firebaseRepository.deleteProductVariant(variantId)
            firebaseRealtimeRepository.deleteProductVariant(variantId)
        } catch (e: Exception) {
            Log.e("Firebase", "Gagal deleteProductVariant ke Firebase: ${e.message}")
        }
        loadPosProducts()
    }

    private var customTotalPrice: Double? = null

    fun setCustomTotalPrice(price: Double?) {
        customTotalPrice = price
        if (price != null) {
            _totalPrice.value = price
        } else {
            calculateTotal()
        }
    }

    fun addToCart(variant: ProductVariant, masterName: String) {
        customTotalPrice = null
        val currentList = _cartItems.value?.toMutableList() ?: mutableListOf()
        val existingIndex = currentList.indexOfFirst { it.variant.id == variant.id }
        
        if (existingIndex != -1) {
            val existing = currentList[existingIndex]
            currentList[existingIndex] = existing.copy(qty = existing.qty + 1)
        } else {
            currentList.add(CartItem(variant, masterName, 1))
        }
        _cartItems.value = currentList
        calculateTotal()
    }
    
    fun clearCart() {
        customTotalPrice = null
        _cartItems.value = emptyList()
        clearTransactionNotes()
        calculateTotal()
    }
    
    private fun calculateTotal() {
        if (customTotalPrice != null) {
            _totalPrice.value = customTotalPrice
            return
        }
        var total = 0.0
        _cartItems.value?.forEach { 
            total += it.getEffectivePrice() * it.qty
        }
        _totalPrice.value = total
    }

    fun removeFromCart(item: CartItem) {
        customTotalPrice = null
        val currentList = _cartItems.value?.toMutableList() ?: return
        currentList.remove(item)
        _cartItems.value = currentList
        calculateTotal()
    }
    
    fun updateCartItemQty(item: CartItem, change: Int) {
        customTotalPrice = null
        val currentList = _cartItems.value?.toMutableList() ?: return
        val index = currentList.indexOfFirst { it.variant.id == item.variant.id }
        
        if (index != -1) {
            val existing = currentList[index]
            val newQty = existing.qty + change
            
            if (newQty <= 0) {
                removeFromCart(existing)
            } else {
                currentList[index] = existing.copy(qty = newQty)
                _cartItems.value = currentList
                calculateTotal()
            }
        }
    }
    
    fun updateCartItemPrice(item: CartItem, newPrice: Double) {
        customTotalPrice = null
        val currentList = _cartItems.value?.toMutableList() ?: return
        val index = currentList.indexOfFirst { it.variant.id == item.variant.id }
        
        if (index != -1) {
            val existing = currentList[index]
            currentList[index] = existing.copy(customPrice = newPrice)
            _cartItems.value = currentList
            calculateTotal()
        }
    }

    fun updateCartItemNotes(item: CartItem, notes: String?) {
        val currentList = _cartItems.value?.toMutableList() ?: return
        val index = currentList.indexOfFirst { it.variant.id == item.variant.id }
        
        if (index != -1) {
            val existing = currentList[index]
            currentList[index] = existing.copy(notes = notes)
            _cartItems.value = currentList
        }
    }

    fun addToCartByMaster(masterId: Int) {
        viewModelScope.launch {
            val variants = repository.getVariantsByMaster(masterId)
            if (variants.isNotEmpty()) {
                val defaultVariant = variants.first() // Pick first one for now
                val master = repository.getMasterById(masterId)
                val masterName = master?.let { "${it.brand} ${it.modelName}" } ?: "Unknown"
                addToCart(defaultVariant, masterName)
            }
        }
    }

    fun checkoutPayment(
        paymentMethod: String = "Cash", 
        cashAmount: Double = 0.0, 
        qrisAmount: Double = 0.0, 
        dateTimestamp: Long = System.currentTimeMillis(),
        notes: String? = null,
        cashierName: String = "Admin",
        onPrintReady: ((TransactionHeader, List<TransactionItem>) -> Unit)? = null
    ) {
        val currentCart = _cartItems.value ?: return
        if (currentCart.isEmpty()) return
        
        viewModelScope.launch {
            val total = _totalPrice.value ?: 0.0
            val transactionItems = currentCart.map { 
                TransactionItem(
                    transactionId = 0, // set in repo
                    variantId = it.variant.id,
                    productNameSnapshot = it.productName,
                    variantSnapshot = when {
                        it.variant.color.isNotEmpty() && it.variant.size.isNotEmpty() -> "${it.variant.color} - ${it.variant.size}"
                        it.variant.color.isNotEmpty() -> it.variant.color
                        it.variant.size.isNotEmpty() -> it.variant.size
                        else -> "Default"
                    },
                    priceSnapshot = it.getEffectivePrice(), // Use effective price which includes custom changes
                    costPriceSnapshot = it.variant.costPrice,
                    quantity = it.qty,
                    notes = it.notes
                )
            }
            
            val finalHeader = TransactionHeader(
                dateTimestamp = dateTimestamp,
                totalAmount = total,
                paymentMethod = paymentMethod,
                cashAmount = if (paymentMethod == "Cash" && cashAmount == 0.0) total else cashAmount, 
                qrisAmount = if (paymentMethod == "QRIS" && qrisAmount == 0.0) total else qrisAmount,
                notes = notes,
                cashierName = cashierName
            )
            
            // Correction: cashAmount should ideally be what was actually paid for the transaction portion.
            // But let's keep it simple for now as per user previous logic.
            
            val savedId = repository.saveTransaction(finalHeader, transactionItems)
            val completeHeader = finalHeader.copy(id = savedId) // include the ID

            // Mirror to Firestore and Firebase Realtime Database (background)
            launch {
                try {
                    val itemsWithId = repository.getTransactionItems(savedId)
                    firebaseRepository.saveTransaction(completeHeader, itemsWithId)
                    firebaseRealtimeRepository.saveTransaction(completeHeader, itemsWithId)
                } catch (e: Exception) {
                    Log.e("Firebase", "Gagal saveTransaction ke Firebase: ${e.message}")
                }
            }

            onPrintReady?.invoke(completeHeader, transactionItems)
            
            clearCart()
            loadHistory() // Refresh history
            loadCashBalance() // Refresh saldo
        }
    }

    fun loadHistory(date: Long? = null, month: Int? = null, year: Int? = null) {
        viewModelScope.launch {
            try {
                val headers = when {
                    month != null && year != null -> {
                        repository.getTransactionsByMonth(month, year)
                    }
                    date == null -> {
                        // Limit to last 5 days
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_YEAR, -4)
                        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                        cal.set(java.util.Calendar.MINUTE, 0)
                        cal.set(java.util.Calendar.SECOND, 0)
                        cal.set(java.util.Calendar.MILLISECOND, 0)
                        val start = cal.timeInMillis
                        val end = System.currentTimeMillis() // Until now
                        
                        repository.getTransactionsByDateRange(start, end)
                    }
                    else -> {
                        repository.getTransactionsByDate(date)
                    }
                }
                
                val transactionIds = headers.map { it.id }
                val allItems = if (transactionIds.isNotEmpty()) {
                    repository.getItemsForTransactions(transactionIds)
                } else {
                    emptyList()
                }
                val itemsGroupedByTransaction = allItems.groupBy { it.transactionId }
                
                val displayItems = headers.map { header ->
                    val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                    val summary = items.joinToString(", ") { "${it.productNameSnapshot} [${it.variantSnapshot}] (${it.quantity}x)" }
                    TransactionDisplayItem(header, summary)
                }
                _transactionHistory.value = displayItems
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadHistory error: ${e.message}", e)
                _transactionHistory.value = emptyList()
            }
        }
    }

    fun loadHistoryByMonth(month: Int, year: Int) {
        viewModelScope.launch {
            try {
                val headers = repository.getTransactionsByMonth(month, year)
                val transactionIds = headers.map { it.id }
                val allItems = if (transactionIds.isNotEmpty()) {
                    repository.getItemsForTransactions(transactionIds)
                } else {
                    emptyList()
                }
                val itemsGroupedByTransaction = allItems.groupBy { it.transactionId }
                
                val displayItems = headers.map { header ->
                    val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                    val summary = items.joinToString(", ") { "${it.productNameSnapshot} [${it.variantSnapshot}] (${it.quantity}x)" }
                    TransactionDisplayItem(header, summary)
                }
                _transactionHistory.value = displayItems
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadHistoryByMonth error: ${e.message}", e)
                _transactionHistory.value = emptyList()
            }
        }
    }

    /** Muat hanya transaksi DP yang belum lunas */
    fun loadPendingDpTransactions() {
        viewModelScope.launch {
            val headers = repository.getPendingDpTransactions()
            val transactionIds = headers.map { it.id }
            val allItems = if (transactionIds.isNotEmpty()) {
                repository.getItemsForTransactions(transactionIds)
            } else {
                emptyList()
            }
            val itemsGroupedByTransaction = allItems.groupBy { it.transactionId }
            
            val displayItems = headers.map { header ->
                val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                val summary = items.joinToString(", ") { "${it.productNameSnapshot} [${it.variantSnapshot}] (${it.quantity}x)" }
                TransactionDisplayItem(header, summary)
            }
            _transactionHistory.value = displayItems
        }
    }

    data class TransactionDetailItem(
        val item: TransactionItem,
        val costPrice: Double
    )

    suspend fun getTransactionItems(headerId: Int): List<TransactionDetailItem> {
        val items = repository.getTransactionItems(headerId)
        val allVariants = repository.getAllVariants()
        
        return items.map { item ->
            // Use snapshot if available (non-zero), otherwise fallback to variant (legacy)
            val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else {
                allVariants.find { it.id == item.variantId }?.costPrice ?: 0.0
            }
            TransactionDetailItem(item, cost)
        }
    }

    fun updateTransactionPrice(headerId: Int, items: List<TransactionItem>) {
        viewModelScope.launch {
            repository.updateTransactionPrice(headerId, items)
            try {
                firebaseRepository.updateTransactionPrice(headerId, items)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal updateTransactionPrice ke Firestore: ${e.message}")
            }
            loadHistory() // Refresh history list
            loadCashBalance() // Refresh saldo
        }
    }

    fun updateTransaction(
        headerId: Int,
        newDateTimestamp: Long,
        newCashierName: String,
        newPaymentMethod: String,
        newCashAmount: Double,
        newQrisAmount: Double,
        newNotes: String?,
        items: List<TransactionItem>
    ) {
        viewModelScope.launch {
            try {
                var newTotal = 0.0
                items.forEach { item ->
                    repository.updateTransactionItemPrice(item.id, item.priceSnapshot)
                    newTotal += (item.priceSnapshot * item.quantity)
                }

                val currentHeader = repository.getHeaderById(headerId) ?: return@launch
                val updatedHeader = currentHeader.copy(
                    dateTimestamp = newDateTimestamp,
                    cashierName = newCashierName,
                    paymentMethod = newPaymentMethod,
                    notes = newNotes,
                    totalAmount = newTotal,
                    cashAmount = newCashAmount,
                    qrisAmount = newQrisAmount
                )

                repository.updateTransactionHeader(updatedHeader)

                try {
                    val firebaseItems = repository.getTransactionItems(headerId)
                    firebaseRepository.saveTransaction(updatedHeader, firebaseItems)
                } catch (e: Exception) {
                    Log.e("Firebase", "Gagal sync updateTransaction ke Firestore: ${e.message}")
                }

                loadHistory()
                loadCashBalance()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Gagal updateTransaction: ${e.message}", e)
            }
        }
    }

    fun deleteTransaction(headerId: Int) {
        viewModelScope.launch {
            repository.deleteTransaction(headerId)
            try {
                firebaseRepository.deleteTransaction(headerId)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal deleteTransaction ke Firestore: ${e.message}")
            }
            loadHistory() // Refresh list
            loadCashBalance() // Refresh saldo
        }
    }

    // === Tukar Barang ===

    /** Data class untuk produk pengganti dalam tukar barang. Mendukung banyak produk. */
    data class ExchangeNewItem(
        val variant: ProductVariant,
        val productName: String,
        val price: Double,  // bisa di-override dari harga variant
        val qty: Int
    )

    /**
     * Proses tukar barang — mendukung 1 item lama → BANYAK item baru.
     * Selisih harga dihitung otomatis. Tidak mengubah stok.
     */
    fun processExchangeMulti(
        originalHeaderId: Int,
        oldItems: List<TransactionItem>,
        newItems: List<ExchangeNewItem>,
        paymentMethod: String,
        cashierName: String = "Admin",
        onComplete: ((TransactionHeader, List<TransactionItem>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val oldTotal = oldItems.sumOf { it.priceSnapshot * it.quantity }
            val newTotal = newItems.sumOf { it.price * it.qty }
            val selisih = newTotal - oldTotal
            val absSelisih = kotlin.math.abs(selisih)

            val transactionItems = newItems.map { item ->
                val variantSnapshot = when {
                    item.variant.color.isNotEmpty() && item.variant.size.isNotEmpty() -> "${item.variant.color} - ${item.variant.size}"
                    item.variant.color.isNotEmpty() -> item.variant.color
                    item.variant.size.isNotEmpty() -> item.variant.size
                    else -> "Default"
                }
                TransactionItem(
                    transactionId = 0,
                    variantId = item.variant.id,
                    productNameSnapshot = item.productName,
                    variantSnapshot = variantSnapshot,
                    priceSnapshot = item.price,
                    costPriceSnapshot = item.variant.costPrice,
                    quantity = item.qty
                )
            }

            val oldProductSummary = oldItems.joinToString(", ") { "${it.productNameSnapshot} [${it.variantSnapshot}]" }
            val notesTukar = if (selisih >= 0) {
                "Tukar dari #$originalHeaderId — $oldProductSummary"
            } else {
                "Tukar dari #$originalHeaderId — $oldProductSummary (Kembalian: Rp ${String.format("%.0f", absSelisih)})"
            }

            val exchangeHeader = TransactionHeader(
                dateTimestamp = System.currentTimeMillis(),
                totalAmount = selisih,
                paymentMethod = paymentMethod,
                cashAmount = if (selisih >= 0 && paymentMethod == "Cash") absSelisih else 0.0,
                qrisAmount = if (selisih >= 0 && paymentMethod == "QRIS") absSelisih else 0.0,
                isPaidOff = true,
                notes = notesTukar,
                cashierName = cashierName,
                isExchange = true,
                originalTransactionId = originalHeaderId
            )

            val savedId = repository.saveTransaction(exchangeHeader, transactionItems)
            val completeHeader = exchangeHeader.copy(id = savedId)

            // Mirror to Firestore (background)
            launch {
                try {
                    val itemsWithId = repository.getTransactionItems(savedId)
                    firebaseRepository.saveTransaction(completeHeader, itemsWithId)
                } catch (e: Exception) {
                    Log.e("Firebase", "Gagal processExchangeMulti ke Firestore: ${e.message}")
                }
            }

            onComplete?.invoke(completeHeader, transactionItems)
            loadHistory()
            loadCashBalance()
        }
    }


    /**
     * Checkout dengan pembayaran DP (uang muka).
     * cashAmount/qrisAmount diisi sejumlah DP saja, bukan total.
     * isPaidOff = false agar laporan kas tidak menghitung lebih.
     */
    fun checkoutPaymentDp(
        dpAmount: Double, 
        paymentMethod: String, 
        dateTimestamp: Long = System.currentTimeMillis(),
        notes: String? = null,
        cashierName: String = "Admin",
        onPrintReady: ((TransactionHeader, List<TransactionItem>) -> Unit)? = null
    ) {
        val currentCart = _cartItems.value ?: return
        if (currentCart.isEmpty()) return

        viewModelScope.launch {
            val total = _totalPrice.value ?: 0.0
            val transactionItems = currentCart.map {
                TransactionItem(
                    transactionId = 0,
                    variantId = it.variant.id,
                    productNameSnapshot = it.productName,
                    variantSnapshot = when {
                        it.variant.color.isNotEmpty() && it.variant.size.isNotEmpty() -> "${it.variant.color} - ${it.variant.size}"
                        it.variant.color.isNotEmpty() -> it.variant.color
                        it.variant.size.isNotEmpty() -> it.variant.size
                        else -> "Default"
                    },
                    priceSnapshot = it.getEffectivePrice(),
                    costPriceSnapshot = it.variant.costPrice,
                    quantity = it.qty,
                    notes = it.notes
                )
            }

            // cashAmount/qrisAmount = jumlah DP saja (yang sudah diterima)
            val cashPaid = if (paymentMethod == "DP-Cash") dpAmount else 0.0
            val qrisPaid = if (paymentMethod == "DP-QRIS") dpAmount else 0.0

            val finalHeader = TransactionHeader(
                dateTimestamp = dateTimestamp,
                totalAmount = total,
                paymentMethod = paymentMethod,
                cashAmount = cashPaid,
                qrisAmount = qrisPaid,
                dpAmount = dpAmount,
                isPaidOff = false, // Belum lunas!
                notes = notes,
                cashierName = cashierName
            )

            val savedId = repository.saveTransaction(finalHeader, transactionItems)
            val completeHeader = finalHeader.copy(id = savedId)

            // Mirror to Firestore (background)
            launch {
                try {
                    val itemsWithId = repository.getTransactionItems(savedId)
                    firebaseRepository.saveTransaction(completeHeader, itemsWithId)
                } catch (e: Exception) {
                    Log.e("Firebase", "Gagal checkoutPaymentDp ke Firestore: ${e.message}")
                }
            }

            onPrintReady?.invoke(completeHeader, transactionItems)

            clearCart()
            loadHistory()
            loadCashBalance()
        }
    }

    /**
     * Lunasi sisa pembayaran DP.
     * Menambahkan sisa bayar ke cashAmount/qrisAmount dan set isPaidOff = true.
     */
    fun lunasiDP(
        headerId: Int,
        totalAmount: Double,
        dpAmount: Double,
        sisaPaymentMethod: String, // "Cash" atau "QRIS"
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val header = repository.getHeaderById(headerId)
            if (header == null) return@launch

            val sisa = totalAmount - dpAmount
            
            // Start from existing amounts to preserve mixed payment portions
            var newCash = header.cashAmount
            var newQris = header.qrisAmount

            if (sisaPaymentMethod == "Cash") {
                newCash += sisa
            } else {
                newQris += sisa
            }

            repository.updateDpStatus(
                id = headerId,
                dp = totalAmount, // dpAmount sekarang = total (sudah lunas)
                paid = true,
                cash = newCash,
                qris = newQris
            )

            // Mirror to Firestore
            try {
                firebaseRepository.updateDpStatus(
                    id = headerId,
                    dp = totalAmount,
                    paid = true,
                    cash = newCash,
                    qris = newQris
                )
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal lunasiDP ke Firestore: ${e.message}")
            }

            loadCashBalance() // Update saldo kas
            loadHistory()     // Refresh riwayat
            onComplete()
        }
    }

    // Expense Functions
    fun addExpense(date: Long, amount: Double, desc: String, isIncome: Boolean, paymentMethod: String = "Cash", notes: String? = null) {
        viewModelScope.launch {
            val expense = com.example.helmfaras.data.local.entity.Expense(
                dateTimestamp = date, 
                amount = amount, 
                description = desc, 
                notes = notes,
                isIncome = isIncome,
                paymentMethod = paymentMethod
            )
            val expenseId = repository.addExpense(expense)
            val completeExpense = expense.copy(id = expenseId.toInt())
            try {
                firebaseRepository.addExpense(completeExpense)
                firebaseRealtimeRepository.saveExpense(completeExpense)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal addExpense ke Firebase: ${e.message}")
            }
            // Fragment will reload with correct date range after this
        }
    }
    
    fun updateExpense(id: Int, date: Long, amount: Double, desc: String, isIncome: Boolean, paymentMethod: String = "Cash", notes: String? = null) {
        viewModelScope.launch {
            val expense = com.example.helmfaras.data.local.entity.Expense(
                id = id, 
                dateTimestamp = date, 
                amount = amount, 
                description = desc, 
                notes = notes, 
                isIncome = isIncome,
                paymentMethod = paymentMethod
            )
            repository.updateExpense(expense)
            try {
                firebaseRepository.updateExpense(expense)
                firebaseRealtimeRepository.saveExpense(expense)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal updateExpense ke Firebase: ${e.message}")
            }
            // Fragment will reload with correct date range after this
        }
    }
    
    fun deleteExpense(id: Int) {
        viewModelScope.launch {
            repository.deleteExpense(id)
            try {
                firebaseRepository.deleteExpense(id)
                firebaseRealtimeRepository.deleteExpense(id)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal deleteExpense ke Firebase: ${e.message}")
            }
            // Fragment will reload with correct date range after this
        }
    }

    private val _reportSales = MutableLiveData<List<com.example.helmfaras.ui.adapter.ReportItem>>()
    val reportSales: LiveData<List<com.example.helmfaras.ui.adapter.ReportItem>> = _reportSales

    fun loadExpenses(date: Long? = null, month: Int? = null, year: Int? = null) {
        viewModelScope.launch {
            val start: Long
            val end: Long
            
            val currentExpenses: List<com.example.helmfaras.data.local.entity.Expense>
            val currentTransactions: List<TransactionHeader>

            when {
                month != null && year != null -> {
                    val cal = java.util.Calendar.getInstance()
                    cal.set(year, month, 1, 0, 0, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    start = cal.timeInMillis
                    cal.add(java.util.Calendar.MONTH, 1)
                    end = cal.timeInMillis - 1
                    
                    currentExpenses = repository.getExpensesByDateRange(start, end)
                    currentTransactions = repository.getTransactionsByMonth(month, year)
                }
                date != null -> {
                    val cal = java.util.Calendar.getInstance()
                    cal.timeInMillis = date
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                    cal.set(java.util.Calendar.MINUTE, 0)
                    cal.set(java.util.Calendar.SECOND, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    start = cal.timeInMillis
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                    cal.set(java.util.Calendar.MINUTE, 59)
                    cal.set(java.util.Calendar.SECOND, 59)
                    end = cal.timeInMillis
                    
                    currentExpenses = repository.getExpensesByDateRange(start, end)
                    currentTransactions = repository.getTransactionsByDate(date)
                }
                else -> {
                    // Limit to last 30 days
                    val cal = java.util.Calendar.getInstance()
                    cal.add(java.util.Calendar.DAY_OF_YEAR, -29)
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                    cal.set(java.util.Calendar.MINUTE, 0)
                    cal.set(java.util.Calendar.SECOND, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    start = cal.timeInMillis
                    end = System.currentTimeMillis()

                    currentExpenses = repository.getExpensesByDateRange(start, end)
                    currentTransactions = repository.getTransactionsByDateRange(start, end)
                }
            }
            
            _expenses.value = currentExpenses

            // Optimize: Use DB Sums instead of loading all time lists
            loadCashBalance()

            val allVariants = repository.getAllVariants()

            val exchangeOrigIds = currentTransactions.filter { it.isExchange && it.originalTransactionId != 0 }.map { it.originalTransactionId }
            val transactionIds = (currentTransactions.map { it.id } + exchangeOrigIds).distinct()
            val allItems = if (transactionIds.isNotEmpty()) {
                repository.getItemsForTransactions(transactionIds)
            } else {
                emptyList()
            }
            val itemsGroupedByTransaction = allItems.groupBy { it.transactionId }

            // Prepare detailed report items for sales
            val reportItems = currentTransactions.map { header ->
                val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                // Legacy check: If Paid but cash/qris are 0, assume totalAmount was received
                val paymentReceived = if (header.isPaidOff && (header.cashAmount + header.qrisAmount == 0.0)) {
                    header.totalAmount
                } else {
                    header.cashAmount + header.qrisAmount
                }
                
                var totalRealizedProfit = 0.0
                var detailString = ""

                if (header.isExchange) {
                    val oldItems = if (header.originalTransactionId != 0) {
                        itemsGroupedByTransaction[header.originalTransactionId] ?: emptyList()
                    } else emptyList()

                    val oldCostSum = oldItems.sumOf { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        cost * item.quantity
                    }

                    val newCostSum = items.sumOf { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        cost * item.quantity
                    }

                    totalRealizedProfit = paymentReceived + oldCostSum - newCostSum

                    val itemSummary = items.joinToString("\n") { "${it.productNameSnapshot} (${it.quantity})" }
                    val untungLabel = if (totalRealizedProfit >= 0) "Realisasi Untung Tukar: Rp ${String.format("%,.0f", totalRealizedProfit).replace(",", ".")}" else "Realisasi Rugi Tukar: Rp ${String.format("%,.0f", -totalRealizedProfit).replace(",", ".")}"
                    detailString = "$itemSummary\n$untungLabel"
                } else {
                    val proration = if (header.totalAmount > 0) paymentReceived / header.totalAmount else 1.0
                    detailString = items.joinToString("\n") { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val costPrice = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        val itemTotalProfit = (item.priceSnapshot - costPrice) * item.quantity
                        val realizedItemProfit = proration * itemTotalProfit
                        
                        totalRealizedProfit += realizedItemProfit

                        val itemUntungLabel = if (realizedItemProfit >= 0) "Realisasi Untung: Rp ${String.format("%,.0f", realizedItemProfit).replace(",", ".")}" else "Realisasi Rugi: Rp ${String.format("%,.0f", -realizedItemProfit).replace(",", ".")}"
                        "${item.productNameSnapshot} (${item.quantity})\n$itemUntungLabel"
                    }
                    
                    val itemsSum = items.sumOf { it.priceSnapshot * it.quantity }
                    val discount = header.totalAmount - itemsSum
                    if (kotlin.math.abs(discount) > 0.01) {
                        val realizedDiscount = proration * discount
                        totalRealizedProfit += realizedDiscount
                        val discountLabel = if (realizedDiscount < 0) {
                            "Diskon Transaksi: -Rp ${String.format("%,.0f", -realizedDiscount).replace(",", ".")}"
                        } else {
                            "Penyesuaian Transaksi: +Rp ${String.format("%,.0f", realizedDiscount).replace(",", ".")}"
                        }
                        detailString = "$detailString\n$discountLabel"
                    }
                }

                // Add DP Label and Payment status
                val isPartial = !header.isPaidOff || (header.dpAmount > 0 && header.cashAmount + header.qrisAmount < header.totalAmount)
                if (isPartial && !header.isExchange) {
                    val paidStr = String.format("%,.0f", paymentReceived).replace(",", ".")
                    val totalStr = String.format("%,.0f", header.totalAmount).replace(",", ".")
                    detailString = "[Cicilan/DP: $paidStr / $totalStr]\n$detailString"
                }

                val desc = when {
                    header.isExchange -> "Tukar Barang (${if (paymentReceived >= 0) "Lunas" else "Kembalian"})"
                    isPartial -> "Pemasukan (Sebagian)"
                    else -> "Penjualan (Lunas)"
                }

                com.example.helmfaras.ui.adapter.ReportItem(
                    description = desc,
                    amount = paymentReceived,
                    timestamp = header.dateTimestamp,
                    isIncome = true,
                    subDetail = detailString,
                    notes = header.notes,
                    profit = totalRealizedProfit
                )
            }
            _reportSales.value = reportItems
            
            // --- Profit Calculation ---
            val nonReportingCats = listOf("Uang Masuk", "Uang Keluar")
            val realExpenses = currentExpenses.filter { !it.isIncome && it.description !in nonReportingCats }
            val manualIncome = currentExpenses.filter { it.isIncome && it.description !in nonReportingCats }
            
            val totalExp = realExpenses.sumOf { it.amount }
            val totalManualIncome = manualIncome.sumOf { it.amount }
            
            _totalExpenses.value = totalExp
            
            var totalRevenue = 0.0
            var totalSalesProfit = 0.0
            
            currentTransactions.forEach { header ->
                // Legacy check
                val paymentReceived = if (header.isPaidOff && (header.cashAmount + header.qrisAmount == 0.0)) {
                    header.totalAmount
                } else {
                    header.cashAmount + header.qrisAmount
                }
                totalRevenue += paymentReceived
                
                val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                
                val realizedTransactionProfit = if (header.isExchange) {
                    val oldItems = if (header.originalTransactionId != 0) {
                        itemsGroupedByTransaction[header.originalTransactionId] ?: emptyList()
                    } else emptyList()

                    val oldCostSum = oldItems.sumOf { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        cost * item.quantity
                    }

                    val newCostSum = items.sumOf { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val cost = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        cost * item.quantity
                    }

                    paymentReceived + oldCostSum - newCostSum
                } else {
                    var potentialTransactionProfit = 0.0
                    items.forEach { item ->
                        val vCost = allVariants.find { v -> v.id == item.variantId }?.costPrice ?: 0.0
                        val costPrice = if (item.costPriceSnapshot > 0) item.costPriceSnapshot else if (vCost > 0) vCost else 0.0
                        potentialTransactionProfit += (item.priceSnapshot - costPrice) * item.quantity
                    }
                    
                    val itemsSum = items.sumOf { it.priceSnapshot * it.quantity }
                    val discount = header.totalAmount - itemsSum
                    val adjustedPotentialProfit = potentialTransactionProfit + discount
                    
                    if (header.totalAmount > 0) {
                        (paymentReceived / header.totalAmount) * adjustedPotentialProfit
                    } else adjustedPotentialProfit
                }
                
                totalSalesProfit += realizedTransactionProfit
            }
            
            _revenue.value = totalRevenue
            
            // Operational Metrics
            _transactionCount.value = currentTransactions.size
            
            var totalQty = 0
            currentTransactions.forEach { header ->
                val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                totalQty += items.sumOf { it.quantity }
            }
            _totalItemsSold.value = totalQty

            _salesProfit.value = totalSalesProfit
            _netProfit.value = totalSalesProfit + totalManualIncome - totalExp
            
            // Also update top products for this same range
            _topProducts.value = if (month != null && year != null || date != null) {
                repository.getTopSellingProductsInRange(start, end)
            } else {
                repository.getTopSellingProducts()
            }
        }
    }

    fun loadCashBalance() {
        viewModelScope.launch {
            try {
                val totalIncome = repository.getTotalCashIncomeAllTime()
                val totalExpense = repository.getTotalExpenseCashAllTime()
                val totalManualIncome = repository.getTotalManualIncomeCashAllTime()
                
                val totalInc = totalIncome + totalManualIncome
                
                _totalCashIncome.value = totalInc
                _totalCashExpense.value = totalExpense
                _totalCashBalance.value = totalInc - totalExpense
            } catch (e: Exception) {
                Log.e("MainViewModel", "loadCashBalance error: ${e.message}", e)
            }
        }
    }

    fun purgeOldData(months: Int, onComplete: () -> Unit) {
        viewModelScope.launch {
            val calendar = java.util.Calendar.getInstance()
            calendar.add(java.util.Calendar.MONTH, -months)
            val cutoff = calendar.timeInMillis
            
            repository.purgeHistory(cutoff)
            try {
                firebaseRepository.purgeHistory(cutoff)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal purgeHistory ke Firestore: ${e.message}")
            }
            
            // Refresh counts/data
            loadExpenses(date = System.currentTimeMillis())
            loadCashBalance()
            onComplete()
        }
    }

    fun purgeSpecificMonth(month: Int, year: Int, onComplete: () -> Unit) {
        viewModelScope.launch {
            val calendar = java.util.Calendar.getInstance()
            calendar.set(year, month, 1, 0, 0, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            val start = calendar.timeInMillis
            
            calendar.add(java.util.Calendar.MONTH, 1)
            val end = calendar.timeInMillis - 1
            
            repository.purgeHistoryInRange(start, end)
            try {
                firebaseRepository.purgeHistoryInRange(start, end)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal purgeHistoryInRange ke Firestore: ${e.message}")
            }
            
            // Refresh
            loadExpenses(date = System.currentTimeMillis())
            loadCashBalance()
            onComplete()
        }
    }

    fun purgeDataInRange(start: Long, end: Long, onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.purgeHistoryInRange(start, end)
            try {
                firebaseRepository.purgeHistoryInRange(start, end)
            } catch (e: Exception) {
                Log.e("Firebase", "Gagal purgeHistoryInRange ke Firestore: ${e.message}")
            }
            
            // Refresh
            loadExpenses(date = System.currentTimeMillis())
            loadCashBalance()
            onComplete()
        }
    }

    fun loadTransactionsByProduct(vId: Int, start: Long, end: Long) {
        viewModelScope.launch {
            val allVariants = repository.getAllVariants()
            val headers = repository.getTransactionsByVariantInRange(vId, start, end)
            
            val transactionIds = headers.map { it.id }
            val allItems = if (transactionIds.isNotEmpty()) {
                repository.getItemsForTransactions(transactionIds)
            } else {
                emptyList()
            }
            val itemsGroupedByTransaction = allItems.groupBy { it.transactionId }

            val displays = mutableListOf<TransactionDisplayItem>()
            headers.forEach { header ->
                val items = itemsGroupedByTransaction[header.id] ?: emptyList()
                // Legacy check
                val paymentReceived = if (header.isPaidOff && (header.cashAmount + header.qrisAmount == 0.0)) {
                    header.totalAmount
                } else {
                    header.cashAmount + header.qrisAmount
                }

                // Filter specifically for the variant being audited
                val targetItems = items.filter { it.variantId == vId }
                
                if (targetItems.isNotEmpty()) {
                    val totalQty = targetItems.sumOf { it.quantity }
                    val itemPrice = targetItems.first().priceSnapshot
                    val itemCost = if (targetItems.first().costPriceSnapshot > 0) targetItems.first().costPriceSnapshot else {
                        allVariants.find { it.id == vId }?.costPrice ?: 0.0
                    }
                    
                    val itemRevenue = totalQty * itemPrice
                    val itemProfit = totalQty * (itemPrice - itemCost)
                    
                    val itemsStr = "${targetItems.first().productNameSnapshot} (${totalQty} pcs)\n" +
                                   "Jual: Rp ${String.format("%,.0f", itemPrice).replace(",", ".")} | " +
                                   "Modal: Rp ${String.format("%,.0f", itemCost).replace(",", ".")} | " +
                                   "Untung: Rp ${String.format("%,.0f", itemProfit).replace(",", ".")}"
                                   
                    displays.add(TransactionDisplayItem(
                        header = header,
                        productSummary = itemsStr
                    ))
                }
            }
            _productHistory.value = displays
        }
    }
}

class HelmViewModelFactory(
    private val roomRepository: HelmRepository,
    private val firebaseRepository: FirebaseRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            val rtdb = com.google.firebase.database.FirebaseDatabase.getInstance("https://galeryhelmet-default-rtdb.asia-southeast1.firebasedatabase.app")
            val firebaseRealtimeRepo = com.example.helmfaras.data.repository.FirebaseRealtimeRepository(rtdb)
            return MainViewModel(roomRepository, firebaseRepository, firebaseRealtimeRepo) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
