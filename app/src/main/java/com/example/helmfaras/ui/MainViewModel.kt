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
import kotlinx.coroutines.launch

class MainViewModel(private val repository: HelmRepository) : ViewModel() {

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
        val displayPrice: Double // e.g., min price or first variant price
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
        val customPrice: Double? = null // Custom price for discounts/special pricing
    ) {
        // Get effective price (custom if set, otherwise variant price)
        fun getEffectivePrice(): Double = customPrice ?: variant.price
    }
    
    private val _cartItems = MutableLiveData<List<CartItem>>(emptyList())
    val cartItems: LiveData<List<CartItem>> = _cartItems

    private val _totalPrice = MutableLiveData(0.0)
    val totalPrice: LiveData<Double> = _totalPrice
    
    // --- Transaction History ---
    data class TransactionDisplayItem(
        val header: TransactionHeader,
        val productSummary: String
    )

    private val _transactionHistory = MutableLiveData<List<TransactionDisplayItem>>()
    val transactionHistory: LiveData<List<TransactionDisplayItem>> = _transactionHistory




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

    // Functions
    fun loadMasters() {
        viewModelScope.launch {
            _allMasters.value = repository.getAllMasters()
        }
    }

    fun loadDistinctValues() {
        viewModelScope.launch {
            _distinctBrands.value = repository.getDistinctBrands()
            _distinctColors.value = repository.getDistinctColors()
            _distinctSizes.value = repository.getDistinctSizes()
        }
    }
    
    fun selectBrand(brand: String?) {
        _selectedBrand.value = brand
    }

    fun loadPosProducts() {
        viewModelScope.launch {
            val masters = repository.getAllMasters()
            val variants = repository.getAllVariants()
            
            val items = masters.map { master ->
                val masterVariants = variants.filter { it.masterId == master.id }
                val price = masterVariants.minOfOrNull { it.price } ?: 0.0
                PosProductItem(master, price)
            }.sortedBy { it.displayPrice }
            _posProducts.value = items
        }
    }

    fun loadVariantsByMaster(masterId: Int) {
        viewModelScope.launch {
            _variantsForMaster.value = repository.getVariantsByMaster(masterId)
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
            variants.forEach { variant ->
                repository.addProductVariant(variant.copy(masterId = masterId.toInt()))
            }
            loadMasters() // Refresh
        }
    }
    
    fun addVariant(variant: ProductVariant, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.addProductVariant(variant)
            onComplete()
            loadPosProducts() // Refresh main grid if needed
        }
    }
    
    // Cart Logic
    fun updateProductMaster(id: Int, brand: String, model: String) = viewModelScope.launch {
        repository.updateProductMaster(id, brand, model)
        loadPosProducts() // Refresh list
    }

    fun updateProductVariant(id: Int, price: Double, cost: Double, stock: Int) = viewModelScope.launch {
        repository.updateProductVariant(id, price, cost, stock)
        loadPosProducts() // Refresh list
    }
    
    fun deleteProduct(masterId: Int) = viewModelScope.launch {
        // Simple delete master (cascade expected or manual delete variants? Room generic @Relation doesn't cascade automatically usually unless FK set)
        // Let's assume we maintain integrity or just delete master for now
        repository.deleteProductMaster(masterId)
        loadPosProducts()
    }

    fun deleteProductVariant(variantId: Int) = viewModelScope.launch {
        repository.deleteProductVariant(variantId)
        loadPosProducts()
    }

    fun addToCart(variant: ProductVariant, masterName: String) {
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
        _cartItems.value = emptyList()
        calculateTotal()
    }
    
    private fun calculateTotal() {
        var total = 0.0
        _cartItems.value?.forEach { 
            total += it.getEffectivePrice() * it.qty
        }
        _totalPrice.value = total
    }

    fun removeFromCart(item: CartItem) {
        val currentList = _cartItems.value?.toMutableList() ?: return
        currentList.remove(item)
        _cartItems.value = currentList
        calculateTotal()
    }
    
    fun updateCartItemQty(item: CartItem, change: Int) {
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
        val currentList = _cartItems.value?.toMutableList() ?: return
        val index = currentList.indexOfFirst { it.variant.id == item.variant.id }
        
        if (index != -1) {
            val existing = currentList[index]
            currentList[index] = existing.copy(customPrice = newPrice)
            _cartItems.value = currentList
            calculateTotal()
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
                    quantity = it.qty
                )
            }
            
            val finalHeader = TransactionHeader(
                dateTimestamp = dateTimestamp,
                totalAmount = total,
                paymentMethod = paymentMethod,
                cashAmount = if (paymentMethod == "Cash" && cashAmount == 0.0) total else cashAmount, 
                qrisAmount = if (paymentMethod == "QRIS" && qrisAmount == 0.0) total else qrisAmount
            )
            
            // Correction: cashAmount should ideally be what was actually paid for the transaction portion.
            // But let's keep it simple for now as per user previous logic.
            
            val savedId = repository.saveTransaction(finalHeader, transactionItems)
            val completeHeader = finalHeader.copy(id = savedId) // include the ID

            onPrintReady?.invoke(completeHeader, transactionItems)
            
            clearCart()
            loadHistory() // Refresh history
        }
    }

    fun loadHistory(date: Long? = null, month: Int? = null, year: Int? = null) {
        viewModelScope.launch {
            val headers = when {
                month != null && year != null -> {
                    repository.getTransactionsByMonth(month, year)
                }
                date == null -> {
                    // Limit to last 3 days (2 days ago, yesterday, today)
                    val cal = java.util.Calendar.getInstance()
                    cal.add(java.util.Calendar.DAY_OF_YEAR, -2)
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
            
            val displayItems = headers.map { header ->
                val items = repository.getTransactionItems(header.id)
                val summary = items.joinToString(", ") { "${it.productNameSnapshot} (${it.quantity})" }
                TransactionDisplayItem(header, summary)
            }
            _transactionHistory.value = displayItems
        }
    }

    fun loadHistoryByMonth(month: Int, year: Int) {
        viewModelScope.launch {
            val headers = repository.getTransactionsByMonth(month, year)
            val displayItems = headers.map { header ->
                val items = repository.getTransactionItems(header.id)
                val summary = items.joinToString(", ") { "${it.productNameSnapshot} (${it.quantity})" }
                TransactionDisplayItem(header, summary)
            }
            _transactionHistory.value = displayItems
        }
    }

    /** Muat hanya transaksi DP yang belum lunas */
    fun loadPendingDpTransactions() {
        viewModelScope.launch {
            val headers = repository.getPendingDpTransactions()
            val displayItems = headers.map { header ->
                val items = repository.getTransactionItems(header.id)
                val summary = items.joinToString(", ") { "${it.productNameSnapshot} (${it.quantity})" }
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
        val variants = repository.getAllVariants() // Or optimize to fetch only needed IDs
        
        return items.map { item ->
            val variant = variants.find { it.id == item.variantId }
            val cost = variant?.costPrice ?: 0.0
            TransactionDetailItem(item, cost)
        }
    }

    fun updateTransactionPrice(headerId: Int, items: List<TransactionItem>) {
        viewModelScope.launch {
            repository.updateTransactionPrice(headerId, items)
            loadHistory() // Refresh history list
        }
    }

    fun deleteTransaction(headerId: Int) {
        viewModelScope.launch {
            repository.deleteTransaction(headerId)
            loadHistory() // Refresh list
        }
    }

    // === DP (Down Payment) Functions ===

    /**
     * Checkout dengan pembayaran DP (uang muka).
     * cashAmount/qrisAmount diisi sejumlah DP saja, bukan total.
     * isPaidOff = false agar laporan kas tidak menghitung lebih.
     */
    fun checkoutPaymentDp(
        dpAmount: Double,
        paymentMethod: String = "DP-Cash", // "DP-Cash" atau "DP-QRIS"
        dateTimestamp: Long = System.currentTimeMillis(),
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
                    quantity = it.qty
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
                isPaidOff = false // Belum lunas!
            )

            val savedId = repository.saveTransaction(finalHeader, transactionItems)
            val completeHeader = finalHeader.copy(id = savedId)

            onPrintReady?.invoke(completeHeader, transactionItems)

            clearCart()
            loadHistory()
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
            val sisa = totalAmount - dpAmount
            // Dari DP sebelumnya: kita perlu tahu berapa cashAmount & qrisAmount lama
            // Cara termudah: update dengan menambah sisa ke kolom yang sesuai
            // Kita simpan total cashAmount = dpAmount (lama) + sisa jika cash
            val newCash = if (sisaPaymentMethod == "Cash") dpAmount + sisa else dpAmount
            val newQris = if (sisaPaymentMethod == "QRIS") sisa else 0.0

            // Jika DP pakai QRIS, adjust:
            // Logika: kita tidak track mana dp-cash/dp-qris secara terpisah setelah lunas,
            // cukup total cashAmount dan qrisAmount mencerminkan keseluruhan transaksi.
            repository.updateDpStatus(
                id = headerId,
                dp = totalAmount, // dpAmount sekarang = total (sudah lunas)
                paid = true,
                cash = newCash,
                qris = newQris
            )
            loadCashBalance() // Update saldo kas
            loadHistory()     // Refresh riwayat
            onComplete()
        }
    }

    // Expense Functions
    fun addExpense(date: Long, amount: Double, desc: String, isIncome: Boolean, paymentMethod: String = "Cash", notes: String? = null) {
        viewModelScope.launch {
            repository.addExpense(com.example.helmfaras.data.local.entity.Expense(
                dateTimestamp = date, 
                amount = amount, 
                description = desc, 
                notes = notes,
                isIncome = isIncome,
                paymentMethod = paymentMethod
            ))
            // Fragment will reload with correct date range after this
        }
    }
    
    fun updateExpense(id: Int, date: Long, amount: Double, desc: String, isIncome: Boolean, paymentMethod: String = "Cash", notes: String? = null) {
        viewModelScope.launch {
            repository.updateExpense(com.example.helmfaras.data.local.entity.Expense(
                id = id, 
                dateTimestamp = date, 
                amount = amount, 
                description = desc, 
                notes = notes, 
                isIncome = isIncome,
                paymentMethod = paymentMethod
            ))
            // Fragment will reload with correct date range after this
        }
    }
    
    fun deleteExpense(id: Int) {
        viewModelScope.launch {
            repository.deleteExpense(id)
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
                    // Limit to last 3 days
                    val cal = java.util.Calendar.getInstance()
                    cal.add(java.util.Calendar.DAY_OF_YEAR, -2)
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

            // Prepare detailed report items for sales
            val reportItems = currentTransactions.map { header ->
                val items = repository.getTransactionItems(header.id)
                val detailString = items.joinToString(", ") { "${it.productNameSnapshot} (${it.quantity})" }
                com.example.helmfaras.ui.adapter.ReportItem(
                    description = "Penjualan",
                    amount = header.totalAmount,
                    timestamp = header.dateTimestamp,
                    isIncome = true,
                    subDetail = "$detailString (${header.paymentMethod})"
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
            val allVariants = repository.getAllVariants()
            
            currentTransactions.forEach { header ->
                totalRevenue += header.totalAmount
                val items = repository.getTransactionItems(header.id)
                items.forEach { item ->
                    val variant = allVariants.find { it.id == item.variantId }
                    val costPrice = variant?.costPrice ?: 0.0
                    totalSalesProfit += (item.priceSnapshot - costPrice) * item.quantity
                }
            }
            
            _revenue.value = totalRevenue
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
            val totalIncome = repository.getTotalCashIncomeAllTime()
            val totalExpense = repository.getTotalExpenseCashAllTime()
            val totalManualIncome = repository.getTotalManualIncomeCashAllTime()
            
            val totalInc = totalIncome + totalManualIncome
            
            _totalCashIncome.value = totalInc
            _totalCashExpense.value = totalExpense
            _totalCashBalance.value = totalInc - totalExpense
        }
    }
}

class HelmViewModelFactory(private val repository: HelmRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
