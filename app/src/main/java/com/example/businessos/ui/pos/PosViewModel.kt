package com.example.businessos.ui.pos

import com.example.businessos.ui.util.AppLanguageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.businessos.data.local.entity.CustomerEntity
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.model.CurrentUserSession
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.model.PriceType
import com.example.businessos.data.model.Qty
import com.example.businessos.data.model.timesQty
import com.example.businessos.data.model.Role
import com.example.businessos.data.model.SaleLineItem
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.repository.BusinessOsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CartItem(
    val item: ItemEntity,
    var qty: Long = Qty.ONE,
    var priceType: PriceType = PriceType.RETAIL,
    var customPrice: Money? = null,
    val sizeLabel: String? = null,
    val sizePriceCents: Long? = null
) {
    /** The same item in two sizes is two cart lines, so the line is identified by item and size. */
    val key: String get() = item.id + "|" + (sizeLabel ?: "")
    val displayName: String get() = if (sizeLabel == null) item.name else "${item.name} (${sizeLabel})"

    val unitPrice: Money
        get() = customPrice
            ?: if (priceType == PriceType.RETAIL) Money(sizePriceCents ?: item.retailPriceCents) else Money(item.wholesalePriceCents)

    val subtotal: Money
        get() = unitPrice.timesQty(qty)
}

class PosViewModel(
    private val authRepository: AuthRepository,
    private val repository: BusinessOsRepository
) : ViewModel() {

    val session: StateFlow<CurrentUserSession?> = authRepository.session

    val items: StateFlow<List<ItemEntity>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Sizes of every item, grouped by item id. */
    val itemSizes: StateFlow<Map<String, List<com.example.businessos.data.local.entity.ItemSizeEntity>>> = repository.observeItemSizes()
        .map { list -> list.groupBy { it.itemId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val accounts: StateFlow<List<com.example.businessos.data.local.entity.AccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val boms: StateFlow<List<com.example.businessos.data.local.entity.BomEntity>> = repository.observeBoms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bomLines: StateFlow<List<com.example.businessos.data.local.entity.BomLineEntity>> = repository.observeBomLines()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun stockHistory(itemId: String) = repository.observeStockHistory(itemId)

    fun saveBom(itemId: String, outputQty: Long, lines: List<com.example.businessos.data.model.BomLineSpec>, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.saveBom(itemId, outputQty, lines)
                .onSuccess { _successMessage.value = "Recipe saved"; onDone() }
                .onFailure { onError(it.message ?: "Could not save the recipe") }
        }
    }

    fun makeStock(
        itemId: String, sizeLabel: String?, qty: Long,
        used: List<com.example.businessos.data.model.MakeLine>, scrap: List<com.example.businessos.data.model.MakeLine>,
        costs: List<com.example.businessos.data.model.MakeCost>, paidFromCode: String, note: String,
        onDone: () -> Unit, onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.recordProduction(itemId, sizeLabel, qty, used, scrap, costs, paidFromCode, note)
                .onSuccess { _successMessage.value = "${it.number} saved: ${Qty.format(it.qty)} made"; onDone() }
                .onFailure { onError(it.message ?: "Could not save") }
        }
    }

    suspend fun reorderList(days: Int) = repository.reorderList(days)

    val customers: StateFlow<List<CustomerEntity>> = repository.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addToCart(item: ItemEntity, size: com.example.businessos.data.local.entity.ItemSizeEntity? = null, qty: Long = Qty.ONE) {
        val currentList = _cart.value.toMutableList()
        val label = size?.label
        val existingIndex = currentList.indexOfFirst { it.item.id == item.id && it.sizeLabel == label }
        if (existingIndex >= 0) {
            val existing = currentList[existingIndex]
            currentList[existingIndex] = existing.copy(qty = existing.qty + qty)
        } else {
            currentList.add(CartItem(item = item, qty = qty, sizeLabel = label, sizePriceCents = size?.priceCents))
        }
        _cart.value = currentList
    }

    fun setCartQty(itemId: String, milli: Long) = updateCartQty(itemId, milli - (_cart.value.firstOrNull { it.key == itemId }?.qty ?: milli))

    fun updateCartQty(itemId: String, delta: Long) {
        val currentList = _cart.value.toMutableList()
        val index = currentList.indexOfFirst { it.key == itemId }
        if (index >= 0) {
            val current = currentList[index]
            val newQty = current.qty + delta
            if (newQty <= 0) {
                currentList.removeAt(index)
            } else {
                currentList[index] = current.copy(qty = newQty)
            }
            _cart.value = currentList
        }
    }

    fun togglePriceType(itemId: String) {
        val currentList = _cart.value.toMutableList()
        val index = currentList.indexOfFirst { it.key == itemId }
        if (index >= 0) {
            val current = currentList[index]
            val nextType = if (current.priceType == PriceType.RETAIL) PriceType.WHOLESALE else PriceType.RETAIL
            currentList[index] = current.copy(priceType = nextType, customPrice = null)
            _cart.value = currentList
        }
    }

    fun overrideItemPrice(itemId: String, newPrice: Money) {
        val userRole = session.value?.activeRole ?: Role.CASHIER
        if (userRole == Role.CASHIER || userRole == Role.VIEWER) {
            _errorMessage.value = "Cashiers are not allowed to override prices."
            return
        }
        val currentList = _cart.value.toMutableList()
        val index = currentList.indexOfFirst { it.key == itemId }
        if (index >= 0) {
            currentList[index] = currentList[index].copy(customPrice = newPrice)
            _cart.value = currentList
        }
    }

    fun clearCart() {
        _cart.value = emptyList()
    }

    fun addItemToInventory(
        name: String,
        retail: Money,
        wholesale: Money,
        stock: Long,
        minStockLevel: Long = 3000L,
        cost: Money = Money.ZERO,
        category: String? = null,
        unit: String = "pcs",
        sizes: List<com.example.businessos.data.model.SizeSpec> = emptyList(),
        paidFromCode: String = "3010",
        onItemCreated: ((ItemEntity) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _errorMessage.value = null
            val result = repository.createItem(
                name = name,
                retailPrice = retail,
                wholesalePrice = wholesale,
                initialStock = stock,
                lowStockThreshold = minStockLevel,
                costPrice = cost,
                category = category,
                unit = unit,
                sizes = sizes,
                paidFromCode = paidFromCode
            )
            result.onSuccess {
                _successMessage.value = com.example.businessos.ui.util.AppLanguageManager.tr("${it.name} added to stock", "Bidhaa ${it.name} imeongezwa dukani")
                onItemCreated?.invoke(it)
            }.onFailure {
                _errorMessage.value = it.message
            }
        }
    }

    fun checkout(
        paymentMethod: PaymentMethod,
        customerId: String? = null,
        mpesaCode: String? = null,
        cashPaid: Money? = null,
        mpesaPaid: Money? = null,
        onComplete: () -> Unit
    ) {
        if (_cart.value.isEmpty()) {
            _errorMessage.value = "Cart is empty"
            return
        }

        val lineItems = _cart.value.map {
            SaleLineItem(
                itemId = it.item.id,
                itemName = it.displayName,
                qty = it.qty,
                unitPrice = it.unitPrice,
                costPrice = Money(it.item.costPriceCents),
                priceType = it.priceType,
                sizeLabel = it.sizeLabel
            )
        }

        viewModelScope.launch {
            _errorMessage.value = null
            val result = repository.recordSale(
                customerId = customerId,
                customerName = customers.value.find { it.id == customerId }?.name,
                items = lineItems,
                paymentMethod = paymentMethod,
                mpesaReference = mpesaCode,
                cashPaid = cashPaid,
                mpesaPaid = mpesaPaid
            )
            result.onSuccess {
                clearCart()
                _successMessage.value = "Sale recorded successfully (${Money(it.totalCents).formatted})"
                onComplete()
            }.onFailure {
                _errorMessage.value = it.message ?: "Failed to complete checkout"
            }
        }
    }

    val suppliers: StateFlow<List<com.example.businessos.data.local.entity.SupplierEntity>> = repository.observeSuppliers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun receiveStock(itemId: String, qty: Long, unitCost: Money, method: PaymentMethod, sizeLabel: String? = null, paidFromCode: String? = null, supplierId: String? = null, newSupplierName: String? = null, note: String = "", onDone: () -> Unit) {
        viewModelScope.launch {
            _errorMessage.value = null
            repository.receiveStock(itemId, qty, unitCost, method, note = note, sizeLabel = sizeLabel, paidFromCode = paidFromCode, supplierId = supplierId, newSupplierName = newSupplierName)
                .onSuccess { _successMessage.value = "Stock added"; onDone() }
                .onFailure { _errorMessage.value = it.message }
        }
    }

    fun createSupplierQuick(name: String, phone: String, terms: com.example.businessos.data.model.PartyTerms, onCreated: (com.example.businessos.data.local.entity.SupplierEntity) -> Unit) {
        viewModelScope.launch {
            repository.createSupplier(name, phone, null, terms).onSuccess { onCreated(it) }.onFailure { _errorMessage.value = it.message }
        }
    }

    fun createCustomerQuick(name: String, phone: String, terms: com.example.businessos.data.model.PartyTerms, onCreated: (com.example.businessos.data.local.entity.CustomerEntity) -> Unit) {
        viewModelScope.launch {
            repository.createCustomer(name, phone, terms = terms).onSuccess { onCreated(it) }.onFailure { _errorMessage.value = it.message }
        }
    }

    fun receivePurchase(
        lines: List<com.example.businessos.data.model.PurchaseLine>, method: PaymentMethod, paidFromCode: String?,
        supplierId: String?, newSupplierName: String?, extra: Money, note: String, onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _errorMessage.value = null
            repository.receiveStockBatch(lines, method, paidFromCode, supplierId, newSupplierName, extra, note)
                .onSuccess { _successMessage.value = "Purchase saved"; onDone() }
                .onFailure { _errorMessage.value = it.message }
        }
    }

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    suspend fun updateStockItemCount(itemId: String, physicalCount: Long, sizeLabel: String? = null) {
        repository.updateStockItemCount(itemId, physicalCount, "Ukaguzi wa akiba (Stock Take)", sizeLabel)
    }
}
