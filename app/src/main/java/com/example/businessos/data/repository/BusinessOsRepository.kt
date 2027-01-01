@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.example.businessos.data.repository

import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import com.example.businessos.data.model.DocumentType
import com.example.businessos.data.model.PaymentType
import com.example.businessos.data.local.entity.SaleItemEntity
import com.example.businessos.data.local.entity.PaymentEntity
import androidx.room.withTransaction
import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.local.dao.*
import com.example.businessos.data.local.entity.*
import com.example.businessos.data.model.*
import com.example.businessos.data.security.PinSecurity
import com.example.businessos.util.KenyanPhone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

private const val DAY_MS = 86_400_000L

/** One thing to order, quantities in milli-units. */
data class ReorderLine(val name: String, val unit: String, val stock: Long, val order: Long)

class BusinessOsRepository(
    val database: AppDatabase,
    private val authRepository: AuthRepository,
    private val businessDao: BusinessDao,
    private val businessMemberDao: BusinessMemberDao,
    private val userDao: UserDao,
    private val itemDao: ItemDao,
    private val saleDao: SaleDao,
    private val saleItemDao: SaleItemDao,
    private val stockMovementDao: StockMovementDao,
    private val documentCounterDao: DocumentCounterDao,
    private val customerDao: CustomerDao,
    private val jobCardDao: JobCardDao,
    private val jobPartDao: JobPartDao,
    private val jobStageTransitionDao: JobStageTransitionDao,
    private val auditLogDao: AuditLogDao,
    private val expenseDao: ExpenseDao,
    private val accountDao: AccountDao,
    private val journalEntryDao: JournalEntryDao,
    private val journalLineDao: JournalLineDao,
    private val invoiceDao: InvoiceDao,
    private val invoiceItemDao: InvoiceItemDao,
    private val supplierDao: SupplierDao,
    private val paymentDao: PaymentDao,
    private val wagePaymentDao: WagePaymentDao,
    private val layawayDao: LayawayDao
) {

    // ── Session Helpers ──────────────────────────────────────────────────────

    fun getSession(): CurrentUserSession =
        authRepository.session.value ?: throw IllegalStateException("Not logged in")

    fun getActiveBusinessId(): String =
        getSession().activeBusinessId ?: throw IllegalStateException("No active business selected")

    fun getActiveUserId(): String = getSession().userId

    // ── Permission Guard (PLAN.md section 4.3) ───────────────────────────────

    /**
     * Throws [SecurityException] unless the signed-in user's role in the active business
     * grants [permission]. Called at the top of every write operation so access control
     * does not depend on the UI hiding buttons.
     */
    private suspend fun checkPermission(permission: Permission) {
        val session = getSession()
        val bizId = session.activeBusinessId
            ?: throw IllegalStateException("No active business selected")
        val member = businessMemberDao.getMember(bizId, session.userId)
            ?: throw SecurityException("You are not a member of this business")
        if (!RolePermissions.has(member.role, permission)) {
            throw SecurityException("Your role (${member.role.name.lowercase()}) is not allowed to do this")
        }
    }

    private fun newMovement(
        businessId: String,
        itemId: String,
        type: StockMovementType,
        delta: Long,
        balanceAfter: Long,
        referenceType: String,
        referenceId: String,
        notes: String,
        userId: String,
        unitCostCents: Long = 0L,
        sizeLabel: String? = null
    ) = StockMovementEntity(
        id = UUID.randomUUID().toString(),
        businessId = businessId,
        itemId = itemId,
        movementType = type,
        quantityDelta = delta,
        balanceAfter = balanceAfter,
        unitCostCents = unitCostCents,
        referenceType = referenceType,
        referenceId = referenceId,
        notes = notes,
        createdByUserId = userId,
        sizeLabel = sizeLabel
    )

    /** Moves one size's stock. [allowCreate] makes the size when it is new (buying a size you did not have). */
    private suspend fun adjustSize(itemId: String, bizId: String, label: String?, delta: Long, allowCreate: Boolean = false) {
        if (label == null) return
        val dao = database.itemSizeDao()
        val row = dao.find(itemId, label)
        if (row == null) {
            if (!allowCreate) throw IllegalArgumentException("Size $label not found")
            dao.insert(ItemSizeEntity(UUID.randomUUID().toString(), bizId, itemId, label, delta))
        } else {
            dao.adjust(row.id, delta)
        }
    }

    private suspend fun requireSizeIfSized(itemId: String, itemName: String, label: String?) {
        if (label == null && database.itemSizeDao().getByItem(itemId).isNotEmpty()) {
            throw IllegalArgumentException("Choose a size for $itemName")
        }
    }

    private suspend fun writeAudit(
        businessId: String,
        action: ActionType,
        userId: String,
        details: String,
        before: String? = null
    ) {
        auditLogDao.insertAuditLog(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                businessId = businessId,
                actionType = action,
                beforeValue = before,
                afterValue = details,
                performedByUserId = userId,
                performedByName = getSession().name
            )
        )
    }

    /** The expense account for a category: a 4-digit account code, or an older category name. */
    private fun expenseAccountCode(category: String): String {
        val c = category.trim()
        if (Regex("^6\\d{3}$").matches(c)) return c
        return when (c.lowercase()) {
            "rent" -> "6010"
            "utilities", "electricity", "water" -> "6020"
            "salary", "salaries", "wage", "wages" -> "6030"
            "transport", "delivery" -> "6040"
            "food", "meals" -> "6050"
            else -> "6070"
        }
    }

    private fun payAccountCode(method: PaymentMethod): String = when (method) {
        PaymentMethod.MPESA -> "1020"
        PaymentMethod.BANK -> "1030"
        else -> "1010"
    }

    // ── Business & Observables ───────────────────────────────────────────────

    /** The active company's id, changing whenever the user switches company. */
    private fun activeBusinessFlow(): Flow<String?> =
        authRepository.session.map { it?.activeBusinessId }.distinctUntilChanged()

    fun observeCurrentBusiness(): Flow<BusinessEntity?> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(null) else businessDao.observeBusinessById(bizId)
        }
    }

    suspend fun getBusiness(businessId: String): BusinessEntity? =
        businessDao.getBusinessById(businessId)

    suspend fun updateBusinessSettings(
        name: String,
        phone: String,
        address: String,
        receiptFooter: String,
        isShopEnabled: Boolean,
        isGarageEnabled: Boolean,
        allowNegativeStock: Boolean
    ): Result<Unit> = runCatching {
        checkPermission(Permission.EDIT_BUSINESS_SETTINGS)
        val bizId = getActiveBusinessId()
        val existing = businessDao.getBusinessById(bizId)
            ?: throw IllegalStateException("Business not found")
        val updated = existing.copy(
            name = name.trim(),
            phone = phone.trim(),
            address = address.trim(),
            receiptFooter = receiptFooter.trim(),
            isShopEnabled = isShopEnabled,
            isGarageEnabled = isGarageEnabled,
            allowNegativeStock = allowNegativeStock,
            updatedAt = System.currentTimeMillis()
        )
        businessDao.updateBusiness(updated)
    }

    fun observeItems(): Flow<List<ItemEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else itemDao.observeItems(bizId)
        }
    }

    fun observeItemSizes(): Flow<List<ItemSizeEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else database.itemSizeDao().observeForBusiness(bizId)
        }
    }

    fun observeCustomers(): Flow<List<CustomerEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else customerDao.observeCustomersForBusiness(bizId)
        }
    }

    fun observeDeniLedger(): Flow<List<CustomerEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else customerDao.observeDeniLedger(bizId)
        }
    }

    fun observeSales(): Flow<List<SaleEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else saleDao.observeSalesForBusiness(bizId)
        }
    }

    fun observeJobParts(jobCardId: String): Flow<List<PartItem>> =
        jobPartDao.observeByJob(jobCardId).map { rows ->
            rows.map {
                PartItem(
                    id = it.id,
                    itemId = it.itemId,
                    name = it.partName,
                    unitPrice = Money(it.unitPriceCents),
                    costPrice = Money(it.costPriceCents),
                    quantity = it.quantity,
                    isStockDeducted = it.isStockDeducted
                )
            }
        }

    fun observeJobHistory(jobCardId: String): Flow<List<StageTransition>> =
        jobStageTransitionDao.observeByJob(jobCardId).map { rows ->
            rows.map {
                StageTransition(
                    stage = runCatching { JobStage.valueOf(it.toStage) }.getOrDefault(JobStage.INTAKE),
                    timestamp = it.timestamp,
                    note = it.notes.ifBlank { null }
                )
            }
        }

    fun observeJobCards(): Flow<List<JobCardEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else jobCardDao.observeJobCardsForBusiness(bizId)
        }
    }

    fun observeExpenses(): Flow<List<ExpenseEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else expenseDao.observeExpenses(bizId)
        }
    }

    fun observeStaffMembers(): Flow<List<MemberWithUser>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else businessMemberDao.observeMembersWithUser(bizId)
        }
    }

    fun observeAuditLogs(): Flow<List<AuditLogEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else auditLogDao.observeAuditLogsForBusiness(bizId)
        }
    }

    fun observeAccounts(): Flow<List<AccountEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else accountDao.observeAccounts(bizId)
        }
    }

    fun observeJournalEntries(): Flow<List<JournalEntryEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else journalEntryDao.observeJournalEntries(bizId)
        }
    }

    fun observeInvoices(): Flow<List<InvoiceEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else invoiceDao.observeInvoices(bizId)
        }
    }

    fun observeSuppliers(): Flow<List<SupplierEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else supplierDao.observeSuppliers(bizId)
        }
    }

    suspend fun getSaleItems(saleId: String): List<SaleItemEntity> = saleItemDao.getBySale(saleId)

    fun reportEngine() = com.example.businessos.ui.reports.ReportEngine(database) { getActiveBusinessId() }

    suspend fun businessName(): String =
        businessDao.getBusinessById(getActiveBusinessId())?.name.orEmpty()

    fun observePayments(): Flow<List<PaymentEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else paymentDao.observePayments(bizId)
        }
    }

    fun observeWagePayments(): Flow<List<WagePaymentEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else wagePaymentDao.observeWagePayments(bizId)
        }
    }

    fun observeLayaways(): Flow<List<LayawayEntity>> {
        return activeBusinessFlow().flatMapLatest { bizId ->
            if (bizId == null) flowOf(emptyList()) else layawayDao.observeLayaways(bizId)
        }
    }

    // ── Item / Inventory Operations ──────────────────────────────────────────

    suspend fun createItem(
        name: String,
        retailPrice: Money,
        wholesalePrice: Money,
        initialStock: Long = 0L,
        lowStockThreshold: Long = 5000L,
        sku: String? = null,
        category: String? = null,
        unit: String = "pcs",
        costPrice: Money = Money.ZERO,
        sizes: List<SizeSpec> = emptyList(),
        paidFromCode: String = "3010"
    ): Result<ItemEntity> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        val cleanSizes = sizes.map { it.copy(label = it.label.trim()) }
        if (cleanSizes.any { it.label.isBlank() || it.qty < 0 }) throw IllegalArgumentException("Each size needs a name and a quantity")
        if (cleanSizes.map { it.label }.toSet().size != cleanSizes.size) throw IllegalArgumentException("The same size is listed twice")
        val stockTotal = if (cleanSizes.isEmpty()) initialStock else cleanSizes.sumOf { it.qty }
        val bizId = getActiveBusinessId()
        if (itemDao.countByName(bizId, name.trim()) > 0) throw IllegalArgumentException("You already have an item called ${name.trim()}")
        val itemId = UUID.randomUUID().toString()
        val item = ItemEntity(
            id = itemId,
            businessId = bizId,
            name = name.trim(),
            sku = sku?.trim()?.ifBlank { null },
            category = category?.trim()?.ifBlank { null },
            unit = unit.trim().ifBlank { "pcs" },
            costPriceCents = costPrice.cents,
            retailPriceCents = retailPrice.cents,
            wholesalePriceCents = wholesalePrice.cents,
            stockQty = stockTotal,
            lowStockThreshold = lowStockThreshold,
            isActive = true
        )

        database.withTransaction {
            itemDao.insertItem(item)
            val bizUser = getActiveUserId()
            if (cleanSizes.isNotEmpty()) {
                var running = 0L
                for (sp in cleanSizes) {
                    database.itemSizeDao().insert(ItemSizeEntity(UUID.randomUUID().toString(), bizId, itemId, sp.label, sp.qty, sp.priceCents))
                    if (sp.qty != 0L) {
                        running += sp.qty
                        stockMovementDao.insertMovement(
                            newMovement(
                                businessId = bizId, itemId = itemId, type = StockMovementType.OPENING, delta = sp.qty,
                                balanceAfter = running, referenceType = "ITEM", referenceId = itemId,
                                notes = "Initial opening stock", userId = bizUser, unitCostCents = costPrice.cents, sizeLabel = sp.label
                            )
                        )
                    }
                }
            }
            if (stockTotal != 0L) {
                if (cleanSizes.isEmpty()) stockMovementDao.insertMovement(
                    newMovement(
                        businessId = bizId,
                        itemId = itemId,
                        type = StockMovementType.OPENING,
                        delta = stockTotal,
                        balanceAfter = stockTotal,
                        referenceType = "ITEM",
                        referenceId = itemId,
                        notes = "Initial opening stock",
                        userId = bizUser,
                        unitCostCents = costPrice.cents
                    )
                )
                // Opening stock is worth money: Dr Inventory, Cr wherever it was paid from
                // (the owner's own stock by default, or cash, M-Pesa or bank).
                val value = costPrice.timesQty(stockTotal)
                val inventory = accountDao.getAccountByCode("1300", bizId)
                val capital = accountDao.getAccountByCode(paidFromCode, bizId)
                if (value > Money.ZERO && inventory != null && capital != null) {
                    postJournalEntry(
                        businessId = bizId,
                        date = System.currentTimeMillis(),
                        description = "Opening stock: ${item.name}",
                        sourceType = JournalSourceType.OPENING_BALANCE,
                        sourceId = itemId,
                        side = BusinessSide.SHOP,
                        lines = listOf(
                            JournalLineItem(inventory.id, inventory.code, inventory.name, debit = value),
                            JournalLineItem(capital.id, capital.code, capital.name, credit = value)
                        )
                    )
                }
            }
        }
        item
    }

    /**
     * Buys more of an existing item. Stock goes up, and the books record where the money went:
     * cash, M-Pesa or bank, or owed to the supplier when [paymentMethod] is CREDIT.
     */
    suspend fun receiveStock(
        itemId: String,
        quantity: Long,
        unitCost: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        note: String = "",
        sizeLabel: String? = null,
        paidFromCode: String? = null,
        supplierId: String? = null,
        newSupplierName: String? = null
    ): Result<Unit> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        if (quantity <= 0) throw IllegalArgumentException("Quantity must be more than zero")
        if (unitCost < Money.ZERO) throw IllegalArgumentException("Cost cannot be negative")
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val item = itemDao.getItemById(itemId, bizId)
                ?: throw IllegalArgumentException("Item not found")
            requireSizeIfSized(itemId, item.name, sizeLabel?.trim()?.ifBlank { null })
            val sizeKey = sizeLabel?.trim()?.ifBlank { null }
            val total = unitCost.timesQty(quantity)
            val newBalance = item.stockQty + quantity
            itemDao.adjustStock(itemId, bizId, quantity)
            adjustSize(itemId, bizId, sizeKey, quantity, allowCreate = true)
            if (unitCost > Money.ZERO) {
                // Weighted average: a 7x8 hide and a 4x8 hide bought at different prices blend into one cost per unit.
                val avgCents = if (item.stockQty > 0L && item.costPriceCents > 0L && newBalance > 0L) {
                    (item.costPriceCents * item.stockQty + unitCost.cents * quantity + newBalance / 2) / newBalance
                } else unitCost.cents
                itemDao.updateItem(item.copy(costPriceCents = avgCents, stockQty = newBalance, updatedAt = System.currentTimeMillis()))
            }
            val purchaseId = UUID.randomUUID().toString()
            stockMovementDao.insertMovement(
                newMovement(
                    businessId = bizId,
                    itemId = itemId,
                    type = StockMovementType.PURCHASE,
                    delta = quantity,
                    balanceAfter = newBalance,
                    referenceType = "PURCHASE",
                    referenceId = purchaseId,
                    notes = note.ifBlank { "Stock bought" },
                    userId = userId,
                    unitCostCents = unitCost.cents,
                    sizeLabel = sizeKey
                )
            )
            if (total > Money.ZERO) {
                val inventory = accountDao.getAccountByCode("1300", bizId)
                    ?: throw IllegalStateException("Inventory account missing")
                val payCode = paidFromCode ?: when (paymentMethod) {
                    PaymentMethod.CASH -> "1010"
                    PaymentMethod.MPESA -> "1020"
                    PaymentMethod.BANK -> "1030"
                    PaymentMethod.CREDIT -> "2010"
                    PaymentMethod.SPLIT -> throw IllegalArgumentException("Choose one way of paying")
                }
                val pay = accountDao.getAccountByCode(payCode, bizId)
                    ?: throw IllegalStateException("Payment account missing")
                var supplierTag: String? = null
                if (payCode == "2010") {
                    // Buying on credit: the money is owed to a named supplier, so it can be paid off later.
                    val sid = when {
                        !newSupplierName.isNullOrBlank() -> {
                            val s = SupplierEntity(id = UUID.randomUUID().toString(), businessId = bizId, name = newSupplierName.trim())
                            supplierDao.insertSupplier(s)
                            s.id
                        }
                        supplierId != null -> supplierId
                        else -> throw IllegalArgumentException("Choose the supplier you owe, or type a new supplier name")
                    }
                    val sup = supplierDao.getSuppliers(bizId).firstOrNull { it.id == sid }
                        ?: throw IllegalArgumentException("Supplier not found")
                    checkSupplierLimit(sup, total.cents)
                    supplierDao.adjustPayable(sup.id, bizId, total.cents)
                    supplierTag = "supplier:${sup.id}"
                }
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "Bought ${Qty.format(quantity)} ${item.unit} of ${item.name}${sizeKey?.let { " (size $it)" } ?: ""}",
                    sourceType = JournalSourceType.PURCHASE_BILL,
                    sourceId = purchaseId,
                    side = BusinessSide.SHOP,
                    lines = listOf(
                        JournalLineItem(inventory.id, inventory.code, inventory.name, debit = total),
                        JournalLineItem(pay.id, pay.code, pay.name, credit = total, narration = supplierTag)
                    )
                )
            }
        }
    }

    // ── Recipes (bill of materials) and making stock ─────────────────────────

    fun observeBoms(): Flow<List<BomEntity>> = activeBusinessFlow().flatMapLatest { bizId ->
        if (bizId == null) flowOf(emptyList()) else database.productionDao().observeBoms(bizId)
    }

    fun observeBomLines(): Flow<List<BomLineEntity>> = activeBusinessFlow().flatMapLatest { bizId ->
        if (bizId == null) flowOf(emptyList()) else database.productionDao().observeBomLines(bizId)
    }

    fun observeStockHistory(itemId: String): Flow<List<StockMovementEntity>> = stockMovementDao.observeByItem(itemId)

    /** Saves the recipe for a finished item. No lines removes the recipe. */
    suspend fun saveBom(itemId: String, outputQty: Long, lines: List<BomLineSpec>): Result<Unit> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        val bizId = getActiveBusinessId()
        val dao = database.productionDao()
        database.withTransaction {
            itemDao.getItemById(itemId, bizId) ?: throw IllegalArgumentException("Item not found")
            val existing = dao.getBomByItem(itemId)
            if (lines.isEmpty()) {
                existing?.let { dao.deleteBom(it.id) }
                return@withTransaction
            }
            if (outputQty <= 0) throw IllegalArgumentException("Say how much the recipe makes")
            if (lines.any { it.qty <= 0 }) throw IllegalArgumentException("Every material needs a quantity")
            if (lines.any { it.itemId == itemId && !it.byProduct }) throw IllegalArgumentException("A product cannot be made from itself")
            val bomId = existing?.id ?: UUID.randomUUID().toString()
            dao.deleteBomLines(bomId)
            dao.insertBom(BomEntity(bomId, bizId, itemId, outputQty))
            dao.insertBomLines(lines.map {
                BomLineEntity(UUID.randomUUID().toString(), bizId, bomId, it.itemId, it.qty, if (it.byProduct) "BYPRODUCT" else "COMPONENT")
            })
        }
    }

    /** The account money lands in when a customer pays by [method]. */
    private fun receiptAccountCode(method: PaymentMethod): String = when (method) {
        PaymentMethod.CASH -> "1010"
        PaymentMethod.MPESA -> "1020"
        PaymentMethod.BANK -> "1030"
        else -> throw IllegalArgumentException("Choose cash, M-Pesa or bank")
    }

    private fun blendCost(oldQty: Long, oldCents: Long, addQty: Long, addCents: Long): Long {
        val newQty = oldQty + addQty
        return if (oldQty > 0 && oldCents > 0 && newQty > 0) (oldCents * oldQty + addCents * addQty + newQty / 2) / newQty else addCents
    }

    private fun sizeSuffix(label: String?) = label?.let { " (size $it)" } ?: ""

    /**
     * Makes stock, like a Tally stock journal. Materials leave stock at their cost, scrap that is kept goes back
     * in, labour and other costs are paid from [paidFromCode], and the finished goods enter stock at
     * (materials + costs - scrap value) / quantity.
     */
    suspend fun recordProduction(
        itemId: String,
        sizeLabel: String?,
        qty: Long,
        used: List<MakeLine>,
        scrap: List<MakeLine>,
        costs: List<MakeCost>,
        paidFromCode: String,
        note: String
    ): Result<ProductionEntity> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        if (qty <= 0) throw IllegalArgumentException("Say how many were made")
        if (used.isEmpty()) throw IllegalArgumentException("Add at least one material that was used")
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        val sizes = database.itemSizeDao()
        val now = System.currentTimeMillis()
        database.withTransaction {
            val finished = itemDao.getItemById(itemId, bizId) ?: throw IllegalArgumentException("Item not found")
            val fSize = sizeLabel?.trim()?.ifBlank { null }
            requireSizeIfSized(itemId, finished.name, fSize)
            if (fSize != null && sizes.getByItem(itemId).isEmpty()) throw IllegalArgumentException("${finished.name} does not come in sizes")
            val dao = database.productionDao()
            val productionId = UUID.randomUUID().toString()
            val number = "MK-%04d".format(dao.countProductions(bizId) + 1)
            val what = "${finished.name}${sizeSuffix(fSize)}"
            val lines = mutableListOf<ProductionLineEntity>()

            var materials = 0L
            for (u in used) {
                if (u.qty <= 0) throw IllegalArgumentException("Every material needs a quantity")
                val comp = itemDao.getItemById(u.itemId, bizId) ?: throw IllegalArgumentException("Material not found")
                val sz = u.sizeLabel?.trim()?.ifBlank { null }
                requireSizeIfSized(comp.id, comp.name, sz)
                val available = sz?.let { sizes.find(comp.id, it)?.stockQty ?: 0L } ?: comp.stockQty
                if (u.qty > available) throw IllegalArgumentException("Not enough ${comp.name}${sizeSuffix(sz)}: only ${Qty.format(available)} ${comp.unit} left")
                val cost = Money(comp.costPriceCents).timesQty(u.qty)
                materials += cost.cents
                itemDao.adjustStock(comp.id, bizId, -u.qty)
                adjustSize(comp.id, bizId, sz, -u.qty)
                val after = itemDao.getItemById(comp.id, bizId)!!.stockQty
                stockMovementDao.insertMovement(
                    newMovement(bizId, comp.id, StockMovementType.PRODUCTION_USED, -u.qty, after, "PRODUCTION", productionId,
                        "Used in $number to make $what", userId, comp.costPriceCents, sz)
                )
                lines += ProductionLineEntity(UUID.randomUUID().toString(), productionId, bizId, comp.id, comp.name, sz, u.qty, cost.cents, "USED")
            }

            var scrapValue = 0L
            for (sc in scrap) {
                if (sc.qty <= 0) continue
                val item = itemDao.getItemById(sc.itemId, bizId) ?: throw IllegalArgumentException("Scrap item not found")
                val sz = sc.sizeLabel?.trim()?.ifBlank { null }
                requireSizeIfSized(item.id, item.name, sz)
                val value = sc.valueCents.coerceAtLeast(0L)
                scrapValue += value
                itemDao.adjustStock(item.id, bizId, sc.qty)
                adjustSize(item.id, bizId, sz, sc.qty, allowCreate = true)
                val after = itemDao.getItemById(item.id, bizId)!!
                val perUnit = if (value > 0) (value * 1000 + sc.qty / 2) / sc.qty else 0L
                if (value > 0) {
                    itemDao.updateItem(after.copy(costPriceCents = blendCost(after.stockQty - sc.qty, after.costPriceCents, sc.qty, perUnit), updatedAt = now))
                }
                stockMovementDao.insertMovement(
                    newMovement(bizId, item.id, StockMovementType.SCRAP_IN, sc.qty, after.stockQty, "PRODUCTION", productionId,
                        "Scrap from $number ($what)", userId, perUnit, sz)
                )
                lines += ProductionLineEntity(UUID.randomUUID().toString(), productionId, bizId, item.id, item.name, sz, sc.qty, value, "SCRAP")
            }

            val goodCosts = costs.filter { it.amount > Money.ZERO }
            val extra = goodCosts.sumOf { it.amount.cents }
            if (extra > 0) {
                val okCode = paidFromCode == "1010" || paidFromCode == "1020" || paidFromCode.toIntOrNull() in 1030..1099
                if (!okCode) throw IllegalArgumentException("Choose cash, M-Pesa or a bank to pay the costs from")
                val inventory = accountDao.getAccountByCode("1300", bizId) ?: throw IllegalStateException("Inventory account missing")
                val pay = accountDao.getAccountByCode(paidFromCode, bizId) ?: throw IllegalStateException("The account you paid from is missing")
                postJournalEntry(
                    businessId = bizId, date = now,
                    description = "Costs of making ${Qty.format(qty)} $what ($number)",
                    sourceType = JournalSourceType.PRODUCTION, sourceId = productionId, side = BusinessSide.SHOP,
                    lines = listOf(
                        JournalLineItem(inventory.id, inventory.code, inventory.name, debit = Money(extra)),
                        JournalLineItem(pay.id, pay.code, pay.name, credit = Money(extra))
                    )
                )
            }

            val total = (materials + extra - scrapValue).coerceAtLeast(0L)
            val unit = (total * 1000 + qty / 2) / qty
            itemDao.adjustStock(itemId, bizId, qty)
            adjustSize(itemId, bizId, fSize, qty, allowCreate = true)
            val after = itemDao.getItemById(itemId, bizId)!!
            itemDao.updateItem(after.copy(costPriceCents = blendCost(after.stockQty - qty, after.costPriceCents, qty, unit), updatedAt = now))
            stockMovementDao.insertMovement(
                newMovement(bizId, itemId, StockMovementType.PRODUCTION_OUTPUT, qty, after.stockQty, "PRODUCTION", productionId,
                    "Made in $number", userId, unit, fSize)
            )

            val production = ProductionEntity(
                productionId, bizId, number, itemId, finished.name, fSize, qty,
                materials, extra, scrapValue, total, unit, note.trim(), userId, now
            )
            dao.insertProduction(production)
            dao.insertProductionLines(lines)
            dao.insertProductionCosts(goodCosts.map {
                ProductionCostEntity(UUID.randomUUID().toString(), productionId, bizId, it.description.trim().ifBlank { "Cost" }, it.amount.cents, paidFromCode)
            })
            production
        }
    }

    suspend fun updateStockItemCount(
        itemId: String,
        physicalCount: Long,
        reason: String,
        sizeLabel: String? = null
    ): Result<Unit> = runCatching {
        checkPermission(Permission.STOCK_TAKE_ADJUST)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val item = itemDao.getItemById(itemId, bizId)
                ?: throw IllegalArgumentException("Item not found")
            val sizeRow = sizeLabel?.let { database.itemSizeDao().find(itemId, it) ?: throw IllegalArgumentException("Size $it not found") }
            requireSizeIfSized(itemId, item.name, sizeLabel)
            val delta = physicalCount - (sizeRow?.stockQty ?: item.stockQty)
            itemDao.adjustStock(itemId, bizId, delta)
            sizeRow?.let { database.itemSizeDao().adjust(it.id, delta) }
            stockMovementDao.insertMovement(
                newMovement(
                    businessId = bizId,
                    itemId = itemId,
                    type = StockMovementType.ADJUSTMENT,
                    delta = delta,
                    balanceAfter = item.stockQty + delta,
                    referenceType = "STOCK_AUDIT",
                    referenceId = itemId,
                    notes = reason.ifBlank { "Stock count adjustment" },
                    userId = userId,
                    unitCostCents = item.costPriceCents,
                    sizeLabel = sizeLabel
                )
            )
            // A count that differs from the book moves the stock asset, with the other side in Stock Loss / Gain.
            val worth = Money(item.costPriceCents).timesQty(Math.abs(delta))
            if (worth > Money.ZERO) {
                ensureDefaultAccounts(bizId)
                val inventory = accountDao.getAccountByCode("1300", bizId) ?: throw IllegalStateException("Inventory account missing")
                val loss = accountOrCreate(bizId, "6180", "Stock Loss and Gain (Hasara ya Mzigo)", AccountCategory.EXPENSE, AccountSubCategory.OPERATING_EXPENSE)
                postJournalEntry(
                    businessId = bizId, date = System.currentTimeMillis(),
                    description = "Stock count: ${item.name} ${if (delta < 0) "short" else "extra"} ${Qty.format(Math.abs(delta))}",
                    sourceType = JournalSourceType.STOCK_ADJUSTMENT, sourceId = itemId, side = BusinessSide.SHOP,
                    lines = if (delta < 0) listOf(
                        JournalLineItem(loss.id, loss.code, loss.name, debit = worth),
                        JournalLineItem(inventory.id, inventory.code, inventory.name, credit = worth)
                    ) else listOf(
                        JournalLineItem(inventory.id, inventory.code, inventory.name, debit = worth),
                        JournalLineItem(loss.id, loss.code, loss.name, credit = worth)
                    )
                )
            }
            writeAudit(
                bizId, ActionType.STOCK_ADJUSTED, userId,
                details = "Adjusted ${item.name} stock to ${Qty.format(physicalCount)}. Reason: $reason",
                before = "${item.name}: ${Qty.format(item.stockQty)}"
            )
        }
    }

    private suspend fun accountOrCreate(
        bizId: String, code: String, name: String, category: AccountCategory, sub: AccountSubCategory
    ): AccountEntity = accountDao.getAccountByCode(code, bizId) ?: AccountEntity(
        UUID.randomUUID().toString(), bizId, code, name, category, sub, isSystemAccount = true
    ).also { accountDao.insertAccount(it) }

    private var repairingSaleCosts = false

    /** Books the cost of goods for a sale (put = true) or takes it back for a voided one. */
    private suspend fun postSaleCost(
        bizId: String, description: String, cost: Money, put: Boolean, saleId: String, date: Long, side: BusinessSide
    ) {
        if (cost <= Money.ZERO) return
        val cogs = accountDao.getAccountByCode("5010", bizId) ?: return
        val inventory = accountDao.getAccountByCode("1300", bizId) ?: return
        postJournalEntry(
            businessId = bizId, date = date, description = description,
            sourceType = if (put) JournalSourceType.SALE_COST else JournalSourceType.VOID_REVERSAL, sourceId = saleId, side = side,
            lines = if (put) listOf(
                JournalLineItem(cogs.id, cogs.code, cogs.name, debit = cost),
                JournalLineItem(inventory.id, inventory.code, inventory.name, credit = cost)
            ) else listOf(
                JournalLineItem(inventory.id, inventory.code, inventory.name, debit = cost),
                JournalLineItem(cogs.id, cogs.code, cogs.name, credit = cost)
            )
        )
    }

    /** Sales recorded before cost of goods was booked get their cost booked once, dated as the sale. */
    private suspend fun repairSaleCosts(bizId: String) {
        if (repairingSaleCosts) return
        repairingSaleCosts = true
        try {
            val due = ArrayList<Array<String>>()
            database.openHelper.readableDatabase.query(
                "SELECT s.id, s.saleNumber, s.createdAt, s.side, SUM(si.quantity * CASE WHEN si.costPriceCents > 0 THEN si.costPriceCents ELSE COALESCE(i.costPriceCents,0) END / 1000) AS c " +
                    "FROM sales s JOIN sale_items si ON si.saleId = s.id LEFT JOIN items i ON i.id = si.itemId " +
                    "WHERE s.businessId = ? AND s.isVoided = 0 AND NOT EXISTS (SELECT 1 FROM journal_entries e WHERE e.sourceId = s.id AND e.sourceType = 'SALE_COST') " +
                    "GROUP BY s.id HAVING c > 0", arrayOf(bizId)
            ).use { c -> while (c.moveToNext()) due.add(Array(5) { c.getString(it) ?: "" }) }
            if (due.isEmpty()) return
            database.withTransaction {
                for (r in due) {
                    val side = runCatching { BusinessSide.valueOf(r[3]) }.getOrDefault(BusinessSide.SHOP)
                    postSaleCost(bizId, "Cost of goods: sale ${r[1]}", Money(r[4].toLong()), put = true, saleId = r[0], date = r[2].toLong(), side = side)
                }
            }
        } finally {
            repairingSaleCosts = false
        }
    }

    /** Cost of spare parts moving between stock and a job: out of stock into cost of goods, or back. */
    private suspend fun postPartsCost(bizId: String, description: String, cost: Money, put: Boolean, sourceId: String) {
        if (cost <= Money.ZERO) return
        ensureDefaultAccounts(bizId)
        val cogs = accountDao.getAccountByCode("5010", bizId) ?: throw IllegalStateException("Cost of goods account missing")
        val inventory = accountDao.getAccountByCode("1300", bizId) ?: throw IllegalStateException("Inventory account missing")
        postJournalEntry(
            businessId = bizId, date = System.currentTimeMillis(), description = description,
            sourceType = if (put) JournalSourceType.INVOICE else JournalSourceType.VOID_REVERSAL, sourceId = sourceId,
            side = BusinessSide.GARAGE,
            lines = if (put) listOf(
                JournalLineItem(cogs.id, cogs.code, cogs.name, debit = cost),
                JournalLineItem(inventory.id, inventory.code, inventory.name, credit = cost)
            ) else listOf(
                JournalLineItem(inventory.id, inventory.code, inventory.name, debit = cost),
                JournalLineItem(cogs.id, cogs.code, cogs.name, credit = cost)
            )
        )
    }

    // ── Journal Posting Engine (Debits == Credits Invariant) ──────────────────

    /**
     * Posts a balanced journal entry. Throws if debits != credits so that, when called inside
     * a withTransaction block, the whole operation rolls back instead of leaving the books
     * half-written.
     */
    private suspend fun postJournalEntry(
        businessId: String,
        date: Long,
        description: String,
        sourceType: JournalSourceType,
        sourceId: String?,
        side: BusinessSide,
        lines: List<JournalLineItem>
    ): JournalEntryEntity {
        val totalDebit = lines.fold(Money.ZERO) { acc, l -> acc + l.debit }
        val totalCredit = lines.fold(Money.ZERO) { acc, l -> acc + l.credit }

        if (totalDebit != totalCredit || totalDebit <= Money.ZERO) {
            throw IllegalArgumentException(
                "Unbalanced journal: total debits (${totalDebit.formatted}) must equal total credits (${totalCredit.formatted}) and be greater than 0"
            )
        }

        return database.withTransaction {
            val entryNum = documentCounterDao.nextNumber(businessId, DocumentType.JOURNAL, "JRN-")
            val entryId = UUID.randomUUID().toString()

            val entry = JournalEntryEntity(
                id = entryId,
                businessId = businessId,
                entryNumber = entryNum,
                date = date,
                description = description.trim(),
                sourceType = sourceType,
                sourceId = sourceId,
                totalDebitCents = totalDebit.cents,
                totalCreditCents = totalCredit.cents,
                side = side,
                isReversed = false,
                reversedByEntryId = null,
                createdAt = System.currentTimeMillis()
            )
            journalEntryDao.insertEntry(entry)

            val childLines = lines.map { l ->
                JournalLineEntity(
                    id = UUID.randomUUID().toString(),
                    entryId = entryId,
                    accountId = l.accountId,
                    debitCents = l.debit.cents,
                    creditCents = l.credit.cents,
                    notes = l.narration ?: ""
                )
            }
            journalLineDao.insertLines(childLines)

            // Adjust account balances atomically:
            // Assets & Expenses: balance += debit - credit
            // Liabilities, Equity, Revenue: balance += credit - debit
            for (line in lines) {
                val account = accountDao.getAccountById(line.accountId, businessId)
                    ?: continue
                val delta = when (account.category) {
                    AccountCategory.ASSET, AccountCategory.EXPENSE ->
                        line.debit.cents - line.credit.cents
                    AccountCategory.LIABILITY, AccountCategory.EQUITY, AccountCategory.INCOME ->
                        line.credit.cents - line.debit.cents
                }
                accountDao.adjustBalance(line.accountId, businessId, delta)
            }
            entry
        }
    }

    // ── Sales Engine & Void Operations ───────────────────────────────────────

    suspend fun recordSale(
        customerId: String?,
        customerName: String?,
        items: List<SaleLineItem>,
        discount: Money = Money.ZERO,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        mpesaReference: String? = null,
        side: BusinessSide = BusinessSide.SHOP,
        cashPaid: Money? = null,
        mpesaPaid: Money? = null
    ): Result<SaleEntity> = runCatching {
        checkPermission(Permission.MAKE_SALE)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        if (items.isEmpty()) throw IllegalArgumentException("Cannot record an empty sale")
        if (paymentMethod == PaymentMethod.CREDIT && customerId == null) {
            throw IllegalArgumentException("Choose the customer who owes this, so the debt is not lost")
        }

        val subtotal = items.fold(Money.ZERO) { acc, item -> acc + item.subtotal }
        val total = (subtotal - discount).coerceAtLeast(Money.ZERO)

        if (paymentMethod == PaymentMethod.SPLIT) {
            val paid = (cashPaid ?: Money.ZERO) + (mpesaPaid ?: Money.ZERO)
            if (paid != total) throw IllegalArgumentException("Cash and M-Pesa must add up to the sale total")
        }
        if (paymentMethod == PaymentMethod.MPESA && mpesaPaid != null && mpesaPaid != total) {
            throw IllegalArgumentException("M-Pesa amount must match the sale total")
        }

        val member = businessMemberDao.getMember(bizId, userId)
        val biz = businessDao.getBusinessById(bizId)
        val canSellNegative = (member?.canSellNegativeStock == true) || (biz?.allowNegativeStock == true)

        database.withTransaction {
            // Verify stock constraints before writing
            for (line in items) {
                val dbItem = itemDao.getItemById(line.itemId, bizId)
                    ?: throw IllegalArgumentException("Item ${line.itemName} not found")
                requireSizeIfSized(line.itemId, dbItem.name, line.sizeLabel)
                val available = line.sizeLabel?.let { database.itemSizeDao().find(line.itemId, it)?.stockQty ?: 0L } ?: dbItem.stockQty
                if (!canSellNegative && available < line.qty) {
                    throw IllegalStateException("Insufficient stock for ${dbItem.name}. In stock: ${Qty.format(available)}${line.sizeLabel?.let { " (size $it)" } ?: ""}, selling: ${Qty.format(line.qty)}")
                }
            }

            val saleNum = documentCounterDao.nextNumber(bizId, DocumentType.SALE, "SAL-")
            val saleId = UUID.randomUUID().toString()

            val sale = SaleEntity(
                id = saleId,
                businessId = bizId,
                saleNumber = saleNum,
                customerId = customerId,
                customerName = customerName,
                subtotalCents = subtotal.cents,
                discountCents = discount.cents,
                totalCents = total.cents,
                paymentMethod = paymentMethod,
                mpesaReference = mpesaReference?.trim()?.ifBlank { null },
                side = side,
                userId = userId,
                createdAt = System.currentTimeMillis()
            )
            saleDao.insertSale(sale)

            // Every line carries the cost it was bought at; a line sent with no cost is costed from the stock record.
            val costed = items.map { l ->
                if (l.costPrice > Money.ZERO) l else l.copy(costPrice = Money(itemDao.getItemById(l.itemId, bizId)?.costPriceCents ?: 0L))
            }
            val childItems = costed.map { l ->
                SaleItemEntity(
                    id = UUID.randomUUID().toString(),
                    saleId = saleId,
                    itemId = l.itemId,
                    itemName = l.itemName,
                    quantity = l.qty,
                    unitPriceCents = l.unitPrice.cents,
                    costPriceCents = l.costPrice.cents,
                    subtotalCents = l.subtotal.cents,
                    sizeLabel = l.sizeLabel
                )
            }
            saleItemDao.insertSaleItems(childItems)

            // Deduct stock and write stock movements
            for (line in items) {
                itemDao.adjustStock(line.itemId, bizId, -line.qty)
                adjustSize(line.itemId, bizId, line.sizeLabel, -line.qty, allowCreate = true)
                val currentItem = itemDao.getItemById(line.itemId, bizId)
                val balanceAfter = currentItem?.stockQty ?: 0L
                stockMovementDao.insertMovement(
                    newMovement(
                        businessId = bizId,
                        itemId = line.itemId,
                        type = StockMovementType.SALE,
                        delta = -line.qty,
                        balanceAfter = balanceAfter,
                        referenceType = "SALE",
                        referenceId = saleId,
                        notes = "Sale $saleNum",
                        userId = userId,
                        unitCostCents = line.costPrice.cents,
                        sizeLabel = line.sizeLabel
                    )
                )
            }

            // Customer Deni update if credit
            if (paymentMethod == PaymentMethod.CREDIT && customerId != null) {
                val cust = customerDao.getCustomerById(customerId, bizId)
                if (cust != null && cust.creditLimitCents > 0 && cust.balanceCents + total.cents > cust.creditLimitCents) {
                    throw IllegalArgumentException(
                        "${cust.name}'s credit limit is ${Money(cust.creditLimitCents).formatted}. They already owe ${Money(cust.balanceCents).formatted}, so this sale of ${total.formatted} is over the limit."
                    )
                }
                customerDao.updateBalanceCents(customerId, bizId, total.cents)
                // Someone who owed nothing starts a fresh due date; an old one must not make this sale overdue.
                if (cust != null && (cust.balanceCents <= 0L || cust.dueDate == null)) {
                    val due = if (cust.creditDays > 0) System.currentTimeMillis() + cust.creditDays * DAY_MS else null
                    customerDao.updateCustomer(cust.copy(dueDate = due, balanceCents = cust.balanceCents + total.cents))
                }
            }

            // What the goods cost leaves stock and becomes cost of goods sold, so profit is real profit.
            val saleCost = costed.fold(Money.ZERO) { acc, l -> acc + l.costPrice.timesQty(l.qty) }
            postSaleCost(bizId, "Cost of goods: sale $saleNum", saleCost, put = true, saleId = saleId, date = sale.createdAt, side = side)

            // Financial Posting
            val cashAccCode = when (paymentMethod) {
                PaymentMethod.CASH -> "1010"
                PaymentMethod.MPESA -> "1020"
                PaymentMethod.BANK -> "1030"
                PaymentMethod.CREDIT -> "1200"
                PaymentMethod.SPLIT -> "1010"
            }
            val cashAccount = accountDao.getAccountByCode(cashAccCode, bizId)
            val revenueAccount = accountDao.getAccountByCode("4010", bizId)

            if (cashAccount != null && revenueAccount != null && total > Money.ZERO) {
                // A split sale debits the cash account and the M-Pesa account with what each really received.
                val debitLines = if (paymentMethod == PaymentMethod.SPLIT) {
                    val mpesaAcc = accountDao.getAccountByCode("1020", bizId)
                    val cashAcc = accountDao.getAccountByCode("1010", bizId)
                    listOfNotNull(
                        cashAcc?.takeIf { (cashPaid ?: Money.ZERO) > Money.ZERO }?.let { JournalLineItem(it.id, it.code, it.name, debit = cashPaid!!) },
                        mpesaAcc?.takeIf { (mpesaPaid ?: Money.ZERO) > Money.ZERO }?.let { JournalLineItem(it.id, it.code, it.name, debit = mpesaPaid!!) }
                    ).takeIf { lines -> lines.sumOf { it.debit.cents } == total.cents }
                } else null
                postJournalEntry(
                    businessId = bizId,
                    date = sale.createdAt,
                    description = "Sale $saleNum to ${customerName ?: "Cash Customer"}",
                    sourceType = JournalSourceType.SALE,
                    sourceId = saleId,
                    side = side,
                    lines = (debitLines ?: listOf(JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, debit = total))) +
                        JournalLineItem(revenueAccount.id, revenueAccount.code, revenueAccount.name, credit = total)
                )
            }

            sale
        }
    }

    suspend fun voidSale(saleId: String, reason: String): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        if (reason.isBlank()) throw IllegalArgumentException("A reason is required to void a sale")
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()

        database.withTransaction {
            val sale = saleDao.getSaleById(saleId, bizId)
                ?: throw IllegalArgumentException("Sale not found")
            if (sale.isVoided) throw IllegalStateException("Sale is already voided")
            if (sale.returnOfSaleId != null) throw IllegalStateException("A return cannot be voided. Record a new sale instead.")
            if (returnsOf(bizId, saleId).isNotEmpty()) throw IllegalStateException("Some of this sale has been returned. Return the rest instead of voiding it.")

            saleDao.markVoided(saleId, bizId, reason.trim(), userId)

            // Restore inventory
            val saleItems = saleItemDao.getBySale(saleId)
            for (item in saleItems) {
                itemDao.adjustStock(item.itemId, bizId, item.quantity)
                adjustSize(item.itemId, bizId, item.sizeLabel, item.quantity, allowCreate = true)
                val current = itemDao.getItemById(item.itemId, bizId)
                stockMovementDao.insertMovement(
                    newMovement(
                        businessId = bizId,
                        itemId = item.itemId,
                        type = StockMovementType.VOID_SALE,
                        delta = item.quantity,
                        balanceAfter = current?.stockQty ?: 0L,
                        referenceType = "SALE",
                        referenceId = saleId,
                        notes = "Void Sale ${sale.saleNumber}: $reason",
                        userId = userId,
                        unitCostCents = item.costPriceCents,
                        sizeLabel = item.sizeLabel
                    )
                )
            }

            // Put the cost back into stock, but only if this sale's cost was ever booked.
            if (journalEntryDao.getBySource(bizId, JournalSourceType.SALE_COST, saleId).isNotEmpty()) {
                val back = saleItems.fold(Money.ZERO) { acc, i -> acc + Money(i.costPriceCents).timesQty(i.quantity) }
                postSaleCost(bizId, "VOID cost of goods: sale ${sale.saleNumber}", back, put = false, saleId = saleId, date = System.currentTimeMillis(), side = sale.side)
            }

            // Restore customer balance if credit sale
            if (sale.paymentMethod == PaymentMethod.CREDIT && sale.customerId != null) {
                val before = customerDao.getCustomerById(sale.customerId, bizId)
                val autoDue = before?.let { oldestUnpaidDue(it) }
                customerDao.updateBalanceCents(sale.customerId, bizId, -sale.totalCents)
                refreshDueDate(sale.customerId, bizId, before?.dueDate, autoDue)
            }

            // Post Reversing Journal Entry
            val cashAccCode = when (sale.paymentMethod) {
                PaymentMethod.CASH -> "1010"
                PaymentMethod.MPESA -> "1020"
                PaymentMethod.BANK -> "1030"
                PaymentMethod.CREDIT -> "1200"
                PaymentMethod.SPLIT -> "1010"
            }
            val cashAccount = accountDao.getAccountByCode(cashAccCode, bizId)
            val revenueAccount = accountDao.getAccountByCode("4010", bizId)
            val saleMoney = Money(sale.totalCents)

            if (sale.paymentMethod == PaymentMethod.SPLIT && revenueAccount != null && saleMoney > Money.ZERO) {
                // A split sale was paid partly in cash and partly M-Pesa: give each back to where it went.
                val paidLines = journalEntryDao.getBySource(bizId, JournalSourceType.SALE, saleId)
                    .flatMap { journalLineDao.getByEntry(it.id) }
                    .filter { l ->
                        l.debitCents > 0 && accountDao.getAccountById(l.accountId, bizId)?.code.let { it == "1010" || it == "1020" }
                    }
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "VOID Sale ${sale.saleNumber} ($reason)",
                    sourceType = JournalSourceType.VOID_REVERSAL,
                    sourceId = saleId,
                    side = sale.side,
                    lines = listOf(JournalLineItem(revenueAccount.id, revenueAccount.code, revenueAccount.name, debit = saleMoney)) +
                        paidLines.mapNotNull { l ->
                            accountDao.getAccountById(l.accountId, bizId)?.let { a ->
                                JournalLineItem(a.id, a.code, a.name, credit = Money(l.debitCents))
                            }
                        }
                )
            } else if (cashAccount != null && revenueAccount != null && saleMoney > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "VOID Sale ${sale.saleNumber} ($reason)",
                    sourceType = JournalSourceType.VOID_REVERSAL,
                    sourceId = saleId,
                    side = sale.side,
                    lines = listOf(
                        JournalLineItem(revenueAccount.id, revenueAccount.code, revenueAccount.name, debit = saleMoney),
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, credit = saleMoney)
                    )
                )
            }

            writeAudit(
                bizId, ActionType.SALE_VOIDED, userId,
                details = "Voided sale ${sale.saleNumber}. Reason: $reason",
                before = "${sale.saleNumber}: ${Money(sale.totalCents).formatted}"
            )
        }
    }

    private suspend fun returnsOf(bizId: String, saleId: String): List<SaleEntity> {
        val ids = ArrayList<String>()
        database.openHelper.readableDatabase.query(
            "SELECT id FROM sales WHERE businessId=? AND returnOfSaleId=? AND isVoided=0", arrayOf<Any?>(bizId, saleId)
        ).use { c -> while (c.moveToNext()) ids.add(c.getString(0)) }
        return ids.mapNotNull { saleDao.getSaleById(it, bizId) }
    }

    /** How much of each line of a sale has already come back, by sale line id. */
    suspend fun returnedQuantities(saleId: String): Map<String, Long> {
        val bizId = getActiveBusinessId()
        val back = HashMap<Triple<String, String?, Long>, Long>()
        returnsOf(bizId, saleId).forEach { r ->
            saleItemDao.getBySale(r.id).forEach {
                val key = Triple(it.itemId, it.sizeLabel, it.unitPriceCents)
                back[key] = (back[key] ?: 0L) - it.quantity
            }
        }
        // The same goods can be on two lines of one sale: fill them one after the other.
        return saleItemDao.getBySale(saleId).associate { line ->
            val key = Triple(line.itemId, line.sizeLabel, line.unitPriceCents)
            val here = minOf(back[key] ?: 0L, line.quantity)
            back[key] = (back[key] ?: 0L) - here
            line.id to here
        }
    }

    /**
     * Takes back part or all of a sale. The sale is never altered: the return is its own entry with negative
     * amounts, so sales totals, profit and stock all come out net. [quantities] is sale line id to quantity.
     */
    suspend fun returnSale(saleId: String, quantities: Map<String, Long>, method: PaymentMethod, reason: String): Result<SaleEntity> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        require(reason.isNotBlank()) { "Say why it came back" }
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val sale = saleDao.getSaleById(saleId, bizId) ?: throw IllegalArgumentException("Sale not found")
            check(!sale.isVoided && sale.returnOfSaleId == null) { "Nothing can be returned on this receipt" }
            require(method != PaymentMethod.SPLIT) { "Choose one way to give the money back" }
            require(method != PaymentMethod.CREDIT || sale.customerId != null) { "This sale has no customer, so give cash or M-Pesa back" }

            val lines = saleItemDao.getBySale(saleId)
            val already = returnedQuantities(saleId)
            val chosen = lines.mapNotNull { l -> quantities[l.id]?.takeIf { it > 0 }?.let { l to it } }
            require(chosen.isNotEmpty()) { "Enter how many came back" }
            chosen.forEach { (l, q) ->
                require(q <= l.quantity - (already[l.id] ?: 0L)) { "Only ${Qty.format(l.quantity - (already[l.id] ?: 0L))} of ${l.itemName} can still be returned" }
            }

            val prior = -returnsOf(bizId, saleId).sumOf { it.totalCents }
            val left = sale.totalCents - prior
            val allBack = lines.all { l -> (already[l.id] ?: 0L) + (chosen.firstOrNull { it.first.id == l.id }?.second ?: 0L) >= l.quantity }
            // A discount on the sale comes off what is given back in the same proportion.
            val shares = chosen.map { (l, q) -> Money(l.unitPriceCents).timesQty(q).cents }
            val gross = shares.sum()
            val refund = if (allBack) left else minOf(left, if (sale.subtotalCents > 0) Math.round(gross.toDouble() * sale.totalCents / sale.subtotalCents) else 0L)

            val number = documentCounterDao.nextNumber(bizId, DocumentType.SALE, "RET-")
            val id = UUID.randomUUID().toString()
            val back = sale.copy(
                id = id, saleNumber = number, subtotalCents = -refund, discountCents = 0L, totalCents = -refund,
                paymentMethod = method, mpesaReference = null, userId = userId, createdAt = System.currentTimeMillis(), returnOfSaleId = saleId
            )
            saleDao.insertSale(back)

            var unshared = refund
            saleItemDao.insertSaleItems(chosen.mapIndexed { i, (l, q) ->
                val part = if (i == chosen.lastIndex) unshared else if (gross > 0) shares[i] * refund / gross else 0L
                unshared -= part
                SaleItemEntity(
                    id = UUID.randomUUID().toString(), saleId = id, itemId = l.itemId, itemName = l.itemName, quantity = -q,
                    unitPriceCents = l.unitPriceCents, costPriceCents = l.costPriceCents, subtotalCents = -part, sizeLabel = l.sizeLabel
                )
            })

            var cost = Money.ZERO
            chosen.forEach { (l, q) ->
                itemDao.adjustStock(l.itemId, bizId, q)
                adjustSize(l.itemId, bizId, l.sizeLabel, q, allowCreate = true)
                cost += Money(l.costPriceCents).timesQty(q)
                stockMovementDao.insertMovement(
                    newMovement(
                        businessId = bizId, itemId = l.itemId, type = StockMovementType.RETURN, delta = q,
                        balanceAfter = itemDao.getItemById(l.itemId, bizId)?.stockQty ?: 0L, referenceType = "SALE", referenceId = id,
                        notes = "Return $number of ${sale.saleNumber}: ${reason.trim()}", userId = userId,
                        unitCostCents = l.costPriceCents, sizeLabel = l.sizeLabel
                    )
                )
            }

            if (method == PaymentMethod.CREDIT && sale.customerId != null && refund > 0) {
                val before = customerDao.getCustomerById(sale.customerId, bizId)
                val autoDue = before?.let { oldestUnpaidDue(it) }
                customerDao.updateBalanceCents(sale.customerId, bizId, -refund)
                refreshDueDate(sale.customerId, bizId, before?.dueDate, autoDue)
            }

            val revenue = accountDao.getAccountByCode("4010", bizId) ?: throw IllegalStateException("Sales account missing")
            val paidFrom = accountDao.getAccountByCode(if (method == PaymentMethod.CREDIT) "1200" else receiptAccountCode(method), bizId)
                ?: throw IllegalStateException("Payment account missing")
            if (refund > 0) {
                postJournalEntry(
                    bizId, back.createdAt, "Return $number of ${sale.saleNumber}", JournalSourceType.SALE, id, sale.side,
                    listOf(
                        JournalLineItem(revenue.id, revenue.code, revenue.name, debit = Money(refund)),
                        JournalLineItem(paidFrom.id, paidFrom.code, paidFrom.name, credit = Money(refund))
                    )
                )
            }
            // The goods are back on the shelf, so their cost comes back too. Only if the sale booked it.
            val cogs = accountDao.getAccountByCode("5010", bizId)
            val stock = accountDao.getAccountByCode("1300", bizId)
            if (cost > Money.ZERO && cogs != null && stock != null && journalEntryDao.getBySource(bizId, JournalSourceType.SALE_COST, saleId).isNotEmpty()) {
                postJournalEntry(
                    bizId, back.createdAt, "Cost of goods returned: $number", JournalSourceType.SALE_COST, id, sale.side,
                    listOf(
                        JournalLineItem(stock.id, stock.code, stock.name, debit = cost),
                        JournalLineItem(cogs.id, cogs.code, cogs.name, credit = cost)
                    )
                )
            }

            writeAudit(
                bizId, ActionType.SALE_RETURNED, userId,
                details = "Return $number of ${sale.saleNumber}, ${Money(refund).formatted}. Reason: ${reason.trim()}"
            )
            back
        }
    }

    /** Keeps the count made at closing time: what the books expected, what was there, and who counted. */
    suspend fun saveDayCount(countedCash: Money?, countedMpesa: Money?): Result<Unit> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        require(countedCash != null || countedMpesa != null) { "Enter what you counted first" }
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        val accounts = accountDao.getAccounts(bizId)
        val who = getSession().name
        val parts = listOf(Triple("Cash", "1010", countedCash), Triple("M-Pesa", "1020", countedMpesa)).mapNotNull { (name, code, counted) ->
            counted?.let {
                val expected = Money(accounts.firstOrNull { a -> a.code == code }?.balanceCents ?: 0L)
                "$name: expected ${expected.formatted}, counted ${it.formatted}, difference ${(it - expected).formatted}"
            }
        }
        writeAudit(bizId, ActionType.DAY_CLOSED, userId, details = parts.joinToString("\n") + "\nCounted by $who")
    }

    /**
     * The due date of the oldest credit still unpaid, taking payments as clearing the oldest first.
     * Null when nothing is owed or the customer has no credit days.
     */
    private fun oldestUnpaidDue(c: CustomerEntity): Long? {
        if (c.balanceCents <= 0L || c.creditDays <= 0) return null
        val term = c.creditDays * DAY_MS
        val charges = queryPairs("SELECT createdAt + $term, totalCents FROM sales WHERE businessId=? AND customerId=? AND paymentMethod='CREDIT' AND isVoided=0 AND totalCents>0", c.businessId, c.id) +
            queryPairs("SELECT dueDate, totalAmountCents FROM invoices WHERE businessId=? AND customerId=?", c.businessId, c.id)
        var left = c.balanceCents
        var oldest: Long? = null
        for ((due, cents) in charges.sortedByDescending { it.first ?: 0L }) {
            if (left <= 0L) break
            left -= cents
            oldest = due
        }
        return oldest
    }

    /** After a payment or a void: clear the date when nothing is owed; move an automatic date on. A date typed by hand stays. */
    private suspend fun refreshDueDate(customerId: String, bizId: String, oldDue: Long?, oldAutoDue: Long?) {
        val now = customerDao.getCustomerById(customerId, bizId) ?: return
        val next = when {
            now.balanceCents <= 0L -> null
            oldDue != null && oldAutoDue != null && Math.abs(oldDue - oldAutoDue) < DAY_MS -> oldestUnpaidDue(now)
            else -> return
        }
        if (next != now.dueDate) customerDao.updateCustomer(now.copy(dueDate = next))
    }

    /** Takes back a purchase entered by mistake: the goods, the money or supplier debt, with the history kept. */
    suspend fun voidPurchase(entryId: String): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val entry = journalEntryDao.getEntryById(entryId, bizId) ?: throw IllegalArgumentException("Entry not found")
            val purchaseId = entry.sourceId
            if (entry.sourceType != JournalSourceType.PURCHASE_BILL || purchaseId == null) throw IllegalArgumentException("This is not a purchase")
            if (entry.isReversed) throw IllegalStateException("Already taken back")

            for (m in stockMovementDao.getByReference(bizId, "PURCHASE", purchaseId)) {
                val item = itemDao.getItemById(m.itemId, bizId) ?: throw IllegalArgumentException("Item not found")
                val qty = m.quantityDelta
                val inStock = m.sizeLabel?.let { database.itemSizeDao().find(item.id, it)?.stockQty ?: 0L } ?: item.stockQty
                if (inStock < qty || item.stockQty < qty) throw IllegalStateException(
                    "Some of the ${item.name} from this purchase is already sold or used, so it cannot be undone."
                )
                // Take this purchase out of the average cost.
                val left = item.stockQty - qty
                val value = item.costPriceCents * item.stockQty - m.unitCostCents * qty
                val cost = if (left > 0L && value > 0L) (value + left / 2) / left else item.costPriceCents
                itemDao.updateItem(item.copy(stockQty = left, costPriceCents = cost, updatedAt = System.currentTimeMillis()))
                adjustSize(item.id, bizId, m.sizeLabel, -qty)
                stockMovementDao.insertMovement(
                    newMovement(
                        businessId = bizId, itemId = item.id, type = StockMovementType.ADJUSTMENT, delta = -qty,
                        balanceAfter = left, referenceType = "PURCHASE_VOID", referenceId = purchaseId,
                        notes = "Purchase undone", userId = userId, unitCostCents = m.unitCostCents, sizeLabel = m.sizeLabel
                    )
                )
            }

            var tag: String? = null
            val original = journalLineDao.getByEntry(entryId)
            for (l in original) {
                if (l.creditCents > 0 && l.notes.startsWith("supplier:")) {
                    tag = l.notes
                    val sup = supplierDao.getSuppliers(bizId).firstOrNull { it.id == l.notes.removePrefix("supplier:") }
                    if (sup != null) {
                        if (sup.balanceCents < l.creditCents) throw IllegalStateException(
                            "You have already paid ${sup.name} for some of this, so it cannot be undone."
                        )
                        supplierDao.adjustPayable(sup.id, bizId, -l.creditCents)
                    }
                }
            }
            val lines = original.map { l ->
                val a = accountDao.getAccountById(l.accountId, bizId) ?: throw IllegalStateException("Account missing")
                JournalLineItem(a.id, a.code, a.name, debit = Money(l.creditCents), credit = Money(l.debitCents),
                    narration = if (l.creditCents > 0) tag else null)
            }
            val rev = postJournalEntry(
                bizId, System.currentTimeMillis(), "Purchase undone: ${entry.description}",
                JournalSourceType.VOID_REVERSAL, purchaseId, entry.side, lines
            )
            journalEntryDao.markReversed(entryId, rev.id)
        }
    }

    // ── Customer & Deni Operations ───────────────────────────────────────────

    // ── Terms, reorder list and books export ──

    suspend fun updateSupplierDetails(id: String, name: String, phone: String, t: com.example.businessos.data.model.PartyTerms): Result<Unit> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        require(name.isNotBlank()) { "Enter the supplier's name" }
        val bizId = getActiveBusinessId()
        val current = supplierDao.getSuppliers(bizId).firstOrNull { it.id == id } ?: throw IllegalArgumentException("Supplier not found")
        supplierDao.updateSupplier(
            current.copy(
                name = name.trim(), phone = phone.trim(), email = t.email, payMethod = t.payMethod, payBank = t.payBank,
                payNumber = t.payNumber, payAccount = t.payAccount, creditDays = t.creditDays, creditLimitCents = t.creditLimit.cents
            )
        )
    }

    suspend fun updateCustomerTerms(id: String, t: com.example.businessos.data.model.PartyTerms): Result<Unit> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        val bizId = getActiveBusinessId()
        val current = customerDao.getCustomerById(id, bizId) ?: throw IllegalArgumentException("Customer not found")
        customerDao.updateCustomer(
            current.copy(
                email = t.email, payMethod = t.payMethod, payBank = t.payBank, payNumber = t.payNumber, payAccount = t.payAccount,
                creditDays = t.creditDays, creditLimitCents = t.creditLimit.cents, updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** What to order so stock lasts [coverDays], judged by what left the shelf since it was last bought. */
    suspend fun reorderList(coverDays: Int, now: Long = System.currentTimeMillis()): List<ReorderLine> {
        val bizId = getActiveBusinessId()
        val out = ArrayList<ReorderLine>()
        database.openHelper.readableDatabase.query(
            "SELECT i.name, i.unit, i.stockQty, i.lowStockThreshold, " +
                "(SELECT MAX(createdAt) FROM stock_movements m WHERE m.itemId=i.id AND m.movementType='PURCHASE'), " +
                "(SELECT MIN(createdAt) FROM stock_movements m WHERE m.itemId=i.id), i.id FROM items i WHERE i.businessId=? AND i.isActive=1 ORDER BY i.name",
            arrayOf<Any?>(bizId)
        ).use { c ->
            while (c.moveToNext()) {
                val first = if (c.isNull(5)) now else c.getLong(5)
                // At least two weeks of history where there is that much, so one busy day does not mislead.
                val since = maxOf(first, minOf(if (c.isNull(4)) first else c.getLong(4), now - 14 * DAY_MS))
                var sold = 0L
                database.openHelper.readableDatabase.query(
                    "SELECT COALESCE(-SUM(quantityDelta),0) FROM stock_movements WHERE itemId=? AND createdAt>=? AND " +
                        "movementType IN ('SALE','RETURN','VOID_SALE','JOB_PART','VOID_JOB','PRODUCTION_USED')",
                    arrayOf<Any?>(c.getString(6), since)
                ).use { m -> if (m.moveToFirst()) sold = m.getLong(0) }
                val days = maxOf(1L, (now - since + DAY_MS - 1) / DAY_MS)
                val order = com.example.businessos.util.Reorder.suggest(c.getLong(2), c.getLong(3), sold, days, coverDays)
                if (order > 0) out.add(ReorderLine(c.getString(0), c.getString(1), c.getLong(2), order))
            }
        }
        return out
    }

    /** Every entry in the books as a spreadsheet, for an accountant. Owner and manager only. */
    suspend fun booksCsv(from: Long, to: Long): Result<String> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        val bizId = getActiveBusinessId()
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        buildString {
            appendLine(com.example.businessos.util.csvLine("Date", "Entry", "Description", "Account", "Account name", "Debit (KSh)", "Credit (KSh)"))
            database.openHelper.readableDatabase.query(
                "SELECT e.date, e.id, e.description, a.code, a.name, l.debitCents, l.creditCents FROM journal_lines l " +
                    "JOIN journal_entries e ON e.id=l.entryId JOIN accounts a ON a.id=l.accountId " +
                    "WHERE e.businessId=? AND e.date>=? AND e.date<? ORDER BY e.date, e.id",
                arrayOf<Any?>(bizId, from, to)
            ).use { c ->
                while (c.moveToNext()) appendLine(
                    com.example.businessos.util.csvLine(
                        day.format(java.util.Date(c.getLong(0))), c.getString(1).take(8), c.getString(2), c.getString(3), c.getString(4),
                        Money(c.getLong(5)).toFormattedDouble(), Money(c.getLong(6)).toFormattedDouble()
                    )
                )
            }
        }
    }

    // ── Counselling practice ──

    fun practice() = com.example.businessos.data.practice.PracticeRepository(database, this)

    // ── Customer relations (CRM) ──

    fun crmEngine() = com.example.businessos.ui.crm.CrmEngine(database) { getActiveBusinessId() }

    fun observeCustomerNotes(customerId: String): Flow<List<CustomerNoteEntity>> = activeBusinessFlow().flatMapLatest { bizId ->
        if (bizId == null) flowOf(emptyList()) else database.crmDao().observeNotes(customerId, bizId)
    }

    suspend fun saveCustomerProfile(
        customerId: String, name: String, phone: String, whatsapp: String, email: String,
        facebook: String, instagram: String, tiktok: String, town: String, tags: String, birthday: String, notes: String
    ): Result<Unit> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        val bizId = getActiveBusinessId()
        val current = customerDao.getCustomerById(customerId, bizId) ?: throw IllegalArgumentException("Customer not found")
        if (name.isBlank()) throw IllegalArgumentException("Enter the customer's name")
        val normalized = if (phone.isBlank()) "" else com.example.businessos.util.KenyanPhone.normalize(phone)
            ?: throw IllegalArgumentException("Enter a valid phone number, for example 0712345678")
        if (normalized.isNotEmpty()) {
            customerDao.getByPhone(bizId, normalized)?.takeIf { it.id != customerId }?.let {
                throw IllegalArgumentException("${it.name} already uses this phone number")
            }
        }
        val wa = if (whatsapp.isBlank()) "" else com.example.businessos.util.KenyanPhone.normalize(whatsapp)
            ?: throw IllegalArgumentException("Enter a valid WhatsApp number, or leave it empty to use the phone number")
        val bday = birthday.trim()
        if (bday.isNotEmpty() && !Regex("^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$").matches(bday)) {
            throw IllegalArgumentException("Write the birthday as month-day, for example 03-27")
        }
        customerDao.updateCustomer(
            current.copy(
                name = name.trim(), phone = normalized, whatsapp = wa, email = email.trim(), facebook = facebook.trim(),
                instagram = instagram.trim(), tiktok = tiktok.trim(), town = town.trim(), tags = tags.trim(),
                birthday = bday, notes = notes.trim(), updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addCustomerNote(customerId: String, kind: String, text: String, dueAt: Long? = null): Result<Unit> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        val bizId = getActiveBusinessId()
        if (text.isBlank()) throw IllegalArgumentException("Write the note first")
        if (customerDao.getCustomerById(customerId, bizId) == null) throw IllegalArgumentException("Customer not found")
        database.crmDao().insertNote(
            CustomerNoteEntity(UUID.randomUUID().toString(), bizId, customerId, kind, text.trim(), dueAt)
        )
    }

    suspend fun setFollowUpDone(noteId: String, done: Boolean): Result<Unit> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        database.crmDao().setDone(noteId, getActiveBusinessId(), if (done) System.currentTimeMillis() else null)
    }

    suspend fun deleteCustomerNote(noteId: String): Result<Unit> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        database.crmDao().deleteNote(noteId, getActiveBusinessId())
    }

    suspend fun createCustomer(
        name: String,
        phone: String,
        initialCredit: Money = Money.ZERO,
        dueDate: Long? = null,
        notes: String? = null,
        terms: com.example.businessos.data.model.PartyTerms = com.example.businessos.data.model.PartyTerms()
    ): Result<CustomerEntity> = runCatching {
        checkPermission(Permission.CREATE_CUSTOMER)
        val bizId = getActiveBusinessId()
        if (name.isBlank()) throw IllegalArgumentException("Enter the customer's name")
        // One customer per phone number: Kenyan numbers are stored in one standard form.
        val normalizedPhone = if (phone.isBlank()) "" else
            com.example.businessos.util.KenyanPhone.normalize(phone)
                ?: throw IllegalArgumentException("Enter a valid phone number, for example 0712345678")
        if (normalizedPhone.isNotEmpty()) {
            customerDao.getByPhone(bizId, normalizedPhone)?.let {
                throw IllegalArgumentException("${it.name} already uses this phone number")
            }
        }
        val customerId = UUID.randomUUID().toString()
        val customer = CustomerEntity(
            id = customerId,
            businessId = bizId,
            name = name.trim(),
            phone = normalizedPhone,
            balanceCents = initialCredit.cents,
            dueDate = dueDate,
            notes = notes?.trim().orEmpty(),
            email = terms.email.trim(),
            payMethod = terms.payMethod, payBank = terms.payBank, payNumber = terms.payNumber.trim(), payAccount = terms.payAccount.trim(),
            creditDays = terms.creditDays, creditLimitCents = terms.creditLimit.cents
        )

        database.withTransaction {
            customerDao.insertCustomer(customer)
            if (initialCredit > Money.ZERO) {
                val arAccount = accountDao.getAccountByCode("1200", bizId)
                val equityAccount = accountDao.getAccountByCode("3010", bizId)
                if (arAccount != null && equityAccount != null) {
                    postJournalEntry(
                        businessId = bizId,
                        date = System.currentTimeMillis(),
                        description = "Opening Deni balance for ${customer.name}",
                        sourceType = JournalSourceType.OPENING_BALANCE,
                        sourceId = customerId,
                        side = BusinessSide.SHOP,
                        lines = listOf(
                            JournalLineItem(arAccount.id, arAccount.code, arAccount.name, debit = initialCredit),
                            JournalLineItem(equityAccount.id, equityAccount.code, equityAccount.name, credit = initialCredit)
                        )
                    )
                }
            }
        }
        customer
    }

    suspend fun recordDeniPayment(
        customerId: String,
        amountPaid: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        mpesaCode: String? = null
    ): Result<Unit> = runCatching {
        checkPermission(Permission.TAKE_PAYMENT)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val customer = customerDao.getCustomerById(customerId, bizId)
                ?: throw IllegalArgumentException("Customer not found")

            if (amountPaid <= Money.ZERO) throw IllegalArgumentException("Enter an amount more than zero")
            val autoDue = oldestUnpaidDue(customer)
            customerDao.updateBalanceCents(customerId, bizId, -amountPaid.cents)
            refreshDueDate(customerId, bizId, customer.dueDate, autoDue)

            // A receipt record, so the payment can be listed and shared later.
            paymentDao.insertPayment(
                PaymentEntity(
                    id = UUID.randomUUID().toString(),
                    businessId = bizId,
                    paymentNumber = documentCounterDao.nextNumber(bizId, DocumentType.PAYMENT, "RCT-"),
                    paymentType = PaymentType.CUSTOMER_RECEIPT,
                    amountCents = amountPaid.cents,
                    paymentMethod = paymentMethod,
                    referenceId = customerId,
                    mpesaCode = mpesaCode,
                    notes = customer.name,
                    createdByUserId = getActiveUserId()
                )
            )

            val cashAccount = accountDao.getAccountByCode(receiptAccountCode(paymentMethod), bizId)
            val arAccount = accountDao.getAccountByCode("1200", bizId)

            if (cashAccount != null && arAccount != null && amountPaid > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "Deni repayment from ${customer.name} (${mpesaCode ?: paymentMethod.name})",
                    sourceType = JournalSourceType.CUSTOMER_PAYMENT,
                    sourceId = customerId,
                    side = BusinessSide.SHOP,
                    lines = listOf(
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, debit = amountPaid),
                        JournalLineItem(arAccount.id, arAccount.code, arAccount.name, credit = amountPaid)
                    )
                )
            }
        }
    }

    suspend fun updateCustomerReminder(
        customerId: String,
        dueDate: Long?,
        notes: String?
    ): Result<Unit> = runCatching {
        val bizId = getActiveBusinessId()
        val customer = customerDao.getCustomerById(customerId, bizId)
            ?: throw IllegalArgumentException("Customer not found")
        customerDao.updateCustomer(
            customer.copy(dueDate = dueDate, notes = notes?.trim().orEmpty())
        )
    }

    // ── Garage Job Cards & Workflows ─────────────────────────────────────────

    suspend fun createJobCard(
        vehiclePlate: String,
        vehicleMake: String,
        vehicleModel: String,
        customerName: String,
        customerPhone: String,
        issueDescription: String,
        laborCost: Money = Money.ZERO,
        partsCost: Money = Money.ZERO,
        estimateTotal: Money = Money.ZERO,
        targetDeliveryDate: Long? = null,
        kind: JobOrderKind = JobOrderKind.CLIENT_ORDER
    ): Result<JobCardEntity> = runCatching {
        checkPermission(Permission.INTAKE_JOB)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        val jobId = UUID.randomUUID().toString()

        database.withTransaction {
            val jobNum = documentCounterDao.nextNumber(bizId, DocumentType.INVOICE, "JOB-")
            val jobCard = JobCardEntity(
                id = jobId,
                businessId = bizId,
                jobNumber = jobNum,
                kind = kind,
                vehiclePlate = vehiclePlate.trim().uppercase(),
                vehicleMake = vehicleMake.trim(),
                vehicleModel = vehicleModel.trim(),
                customerName = customerName.trim(),
                customerPhone = customerPhone.trim(),
                issueDescription = issueDescription.trim(),
                laborCostCents = laborCost.cents,
                partsCostCents = partsCost.cents,
                estimateTotalCents = estimateTotal.cents,
                targetDeliveryDate = targetDeliveryDate,
                stage = JobStage.INTAKE,
                assignedTechnicianId = userId,
                invoiceId = null,
                isVoided = false
            )
            jobCardDao.insertJobCard(jobCard)
            jobStageTransitionDao.insertTransition(
                JobStageTransitionEntity(
                    id = UUID.randomUUID().toString(),
                    jobCardId = jobId,
                    fromStage = "",
                    toStage = JobStage.INTAKE.name,
                    notes = "Initial intake",
                    userId = userId
                )
            )
            jobCard
        }
    }

    suspend fun updateJobParts(jobCardId: String, newParts: List<PartItem>): Result<Unit> = runCatching {
        checkPermission(Permission.UPDATE_JOB_STAGE)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()

        database.withTransaction {
            val job = jobCardDao.getJobCardById(jobCardId, bizId)
                ?: throw IllegalArgumentException("Job card not found")

            val existingParts = jobPartDao.getByJob(jobCardId)
            // Restore stock for removed parts that had stock deducted
            for (p in existingParts) {
                if (p.isStockDeducted && p.itemId != null && newParts.none { it.id == p.id }) {
                    itemDao.adjustStock(p.itemId, bizId, p.quantity)
                    postPartsCost(bizId, "Parts returned from ${job.jobNumber} (${job.vehiclePlate})", Money(p.costPriceCents).timesQty(p.quantity), put = false, sourceId = jobCardId)
                    val cur = itemDao.getItemById(p.itemId, bizId)
                    stockMovementDao.insertMovement(
                        newMovement(
                            businessId = bizId,
                            itemId = p.itemId,
                            type = StockMovementType.VOID_JOB,
                            delta = p.quantity,
                            balanceAfter = cur?.stockQty ?: 0L,
                            referenceType = "JOB_CARD",
                            referenceId = jobCardId,
                            notes = "Removed from Job ${job.jobNumber}",
                            userId = userId,
                            unitCostCents = p.costPriceCents
                        )
                    )
                }
            }

            jobPartDao.deleteByJob(jobCardId)

            val childParts = newParts.map { p0 ->
                var p = p0
                var stockDeducted = p.isStockDeducted
                if (p0.itemId != null && !stockDeducted) {
                    val stockItem = itemDao.getItemById(p0.itemId, bizId)
                        ?: throw IllegalArgumentException("${p.name} is not in stock records")
                    if (stockItem.stockQty < p.quantity) {
                        throw IllegalArgumentException("Only ${Qty.format(stockItem.stockQty)} ${stockItem.unit} of ${stockItem.name} in stock")
                    }
                    // A part with no cost typed in is costed at the stock cost, so profit per job is true.
                    if (p.costPrice <= Money.ZERO) p = p.copy(costPrice = Money(stockItem.costPriceCents))
                    itemDao.adjustStock(p0.itemId, bizId, -p.quantity)
                    postPartsCost(bizId, "Parts used on ${job.jobNumber} (${job.vehiclePlate})", p.costPrice.timesQty(p.quantity), put = true, sourceId = jobCardId)
                    val cur = itemDao.getItemById(p0.itemId, bizId)
                    stockMovementDao.insertMovement(
                        newMovement(
                            businessId = bizId,
                            itemId = p0.itemId,
                            type = StockMovementType.JOB_PART,
                            delta = -p.quantity,
                            balanceAfter = cur?.stockQty ?: 0L,
                            referenceType = "JOB_CARD",
                            referenceId = jobCardId,
                            notes = "Assigned to Job ${job.jobNumber}",
                            userId = userId,
                            unitCostCents = p.costPrice.cents
                        )
                    )
                    stockDeducted = true
                }

                JobPartEntity(
                    id = p.id,
                    jobCardId = jobCardId,
                    itemId = p.itemId,
                    partName = p.name,
                    unitPriceCents = p.unitPrice.cents,
                    costPriceCents = p.costPrice.cents,
                    quantity = p.quantity,
                    isStockDeducted = stockDeducted
                )
            }
            jobPartDao.insertJobParts(childParts)

            val totalParts = newParts.fold(Money.ZERO) { acc, p -> acc + p.total }
            jobCardDao.updateJobCard(
                job.copy(
                    partsCostCents = totalParts.cents,
                    estimateTotalCents = job.laborCostCents + totalParts.cents
                )
            )
        }
    }

    suspend fun advanceJobStage(jobCardId: String, note: String?): Result<JobStage?> = runCatching {
        checkPermission(Permission.UPDATE_JOB_STAGE)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val job = jobCardDao.getJobCardById(jobCardId, bizId)
                ?: throw IllegalArgumentException("Job card not found")
            val next = job.stage.next() ?: return@withTransaction job.stage

            jobCardDao.updateStage(jobCardId, bizId, next)
            jobStageTransitionDao.insertTransition(
                JobStageTransitionEntity(
                    id = UUID.randomUUID().toString(),
                    jobCardId = jobCardId,
                    fromStage = job.stage.name,
                    toStage = next.name,
                    notes = note.orEmpty(),
                    userId = userId
                )
            )

            // Entering INVOICED: bill labour and every part used, and move the parts' cost out of stock.
            if (next == JobStage.INVOICED && job.invoiceId == null) {
                val parts = jobPartDao.getByJob(jobCardId)
                val lines = ArrayList<InvoiceLineItem>()
                if (job.laborCostCents > 0L) {
                    lines.add(
                        InvoiceLineItem(
                            description = "Labour for ${job.vehiclePlate} (${job.vehicleMake} ${job.vehicleModel})".trim(),
                            unitPrice = Money(job.laborCostCents)
                        )
                    )
                }
                for (p in parts) {
                    val whole = p.quantity % 1000L == 0L && p.quantity >= 1000L
                    lines.add(
                        if (whole) InvoiceLineItem(
                            itemId = p.itemId, description = p.partName, qty = (p.quantity / 1000L).toInt(),
                            unitPrice = Money(p.unitPriceCents), costPrice = Money(p.costPriceCents)
                        ) else InvoiceLineItem(
                            itemId = p.itemId, description = "${p.partName} (x${Qty.format(p.quantity)})", qty = 1,
                            unitPrice = Money(p.unitPriceCents).timesQty(p.quantity),
                            costPrice = Money(p.costPriceCents).timesQty(p.quantity)
                        )
                    )
                }
                val invRes = createInvoice(
                    customerId = job.customerId,
                    customerName = job.customerName,
                    customerPhone = job.customerPhone,
                    items = lines,
                    side = BusinessSide.GARAGE
                )
                val invoice = invRes.getOrThrow()
                jobCardDao.linkInvoice(jobCardId, bizId, invoice.id)

            }
            next
        }
    }

    suspend fun reopenJobStage(jobCardId: String, targetStage: JobStage, reason: String?): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()
        database.withTransaction {
            val job = jobCardDao.getJobCardById(jobCardId, bizId)
                ?: throw IllegalArgumentException("Job card not found")
            jobCardDao.updateStage(jobCardId, bizId, targetStage)
            jobStageTransitionDao.insertTransition(
                JobStageTransitionEntity(
                    id = UUID.randomUUID().toString(),
                    jobCardId = jobCardId,
                    fromStage = job.stage.name,
                    toStage = targetStage.name,
                    notes = reason.orEmpty(),
                    userId = userId
                )
            )
        }
    }

    // ── Expense Engine & Voids ───────────────────────────────────────────────

    suspend fun recordExpense(
        category: String,
        title: String,
        amount: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        notes: String? = null,
        side: BusinessSide = BusinessSide.SHOP,
        paidFromCode: String? = null,
        supplierId: String? = null,
        newSupplierName: String? = null
    ): Result<ExpenseEntity> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        if (amount <= Money.ZERO) throw IllegalArgumentException("Enter an amount more than zero")
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()

        ensureDefaultAccounts(bizId)
        val expCode = expenseAccountCode(category)
        database.withTransaction {
            val expNum = documentCounterDao.nextNumber(bizId, DocumentType.EXPENSE, "EXP-")
            val expId = UUID.randomUUID().toString()

            val expense = ExpenseEntity(
                id = expId,
                businessId = bizId,
                expenseNumber = expNum,
                category = expCode,
                title = title.trim(),
                amountCents = amount.cents,
                paymentMethod = paymentMethod,
                notes = notes?.trim()?.ifBlank { null },
                side = side,
                userId = userId,
                createdAt = System.currentTimeMillis()
            )
            expenseDao.insertExpense(expense)

            val expAccount = accountDao.getAccountByCode(expCode, bizId)
                ?: throw IllegalStateException("That expense type no longer exists")
            val cashAccount = accountDao.getAccountByCode(paidFromCode ?: payAccountCode(paymentMethod), bizId)
                ?: throw IllegalStateException("The account you paid from is missing")

            // A bill to pay later is owed to a named supplier, so it shows in what you owe and can be paid off.
            var supplierNote: String? = null
            if (cashAccount.code == "2010") {
                val sid = when {
                    !newSupplierName.isNullOrBlank() -> {
                        val s = SupplierEntity(id = UUID.randomUUID().toString(), businessId = bizId, name = newSupplierName.trim())
                        supplierDao.insertSupplier(s)
                        s.id
                    }
                    supplierId != null -> supplierId
                    else -> throw IllegalArgumentException("Choose who you owe, or type a new name")
                }
                val sup = supplierDao.getSuppliers(bizId).firstOrNull { it.id == sid }
                    ?: throw IllegalArgumentException("Supplier not found")
                checkSupplierLimit(sup, amount.cents)
                supplierDao.adjustPayable(sup.id, bizId, amount.cents)
                supplierNote = "supplier:${sup.id}"
            }

            if (amount > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = expense.createdAt,
                    description = "Expense $expNum: ${expense.title}",
                    sourceType = JournalSourceType.EXPENSE,
                    sourceId = expId,
                    side = side,
                    lines = listOf(
                        JournalLineItem(expAccount.id, expAccount.code, expAccount.name, debit = amount),
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, credit = amount, narration = supplierNote)
                    )
                )
            }

            expense
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> = voidExpense(expenseId, "User deleted expense")

    suspend fun voidExpense(expenseId: String, reason: String): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        if (reason.isBlank()) throw IllegalArgumentException("A reason is required to void an expense")
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()

        database.withTransaction {
            val expense = expenseDao.getExpenseById(expenseId, bizId)
                ?: throw IllegalArgumentException("Expense not found")
            if (expense.isVoided) throw IllegalStateException("Expense is already voided")

            expenseDao.markVoided(expenseId, bizId, reason.trim(), userId)

            // Balanced reversal of the original posting (debit cash, credit expense)
            val amount = Money(expense.amountCents)
            val expAccount = accountDao.getAccountByCode(expenseAccountCode(expense.category), bizId)
            // Put the money back into whichever account it was really paid from.
            val originalPaidFrom = journalEntryDao.getBySource(bizId, JournalSourceType.EXPENSE, expenseId).firstOrNull()
                ?.let { en -> journalLineDao.getByEntry(en.id).firstOrNull { it.creditCents > 0 } }
                ?.let { accountDao.getAccountById(it.accountId, bizId) }
            val cashAccount = originalPaidFrom ?: accountDao.getAccountByCode(payAccountCode(expense.paymentMethod), bizId)
            if (cashAccount?.code == "2010") {
                // An unpaid bill being cancelled: take it off the supplier too.
                val tag = journalEntryDao.getBySource(bizId, JournalSourceType.EXPENSE, expenseId).firstOrNull()
                    ?.let { en -> journalLineDao.getByEntry(en.id).firstOrNull { it.creditCents > 0 }?.notes }
                val sid = tag?.removePrefix("supplier:")?.takeIf { tag.startsWith("supplier:") }
                if (sid != null) {
                    val sup = supplierDao.getSuppliers(bizId).firstOrNull { it.id == sid }
                    if (sup != null) {
                        if (sup.balanceCents < expense.amountCents) {
                            throw IllegalStateException("Part of this bill is already paid to ${sup.name}. Cancel that payment first.")
                        }
                        supplierDao.adjustPayable(sid, bizId, -expense.amountCents)
                    }
                }
            }
            if (expAccount != null && cashAccount != null && amount > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "VOID Expense ${expense.expenseNumber} ($reason)",
                    sourceType = JournalSourceType.VOID_REVERSAL,
                    sourceId = expenseId,
                    side = expense.side,
                    lines = listOf(
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, debit = amount),
                        JournalLineItem(expAccount.id, expAccount.code, expAccount.name, credit = amount)
                    )
                )
            }

            writeAudit(
                bizId, ActionType.EXPENSE_VOIDED, userId,
                details = "Voided expense ${expense.expenseNumber}. Reason: $reason",
                before = "${expense.expenseNumber}: ${amount.formatted}"
            )
        }
    }

    // ── Wages & Layaways ─────────────────────────────────────────────────────

    suspend fun recordWagePayment(
        staffUserId: String,
        staffName: String,
        amount: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        notes: String? = null
    ): Result<WagePaymentEntity> = runCatching {
        checkPermission(Permission.PAY_WAGES)
        val bizId = getActiveBusinessId()
        val userId = getActiveUserId()

        database.withTransaction {
            val wageNum = documentCounterDao.nextNumber(bizId, DocumentType.WAGE, "WAG-")
            val wageId = UUID.randomUUID().toString()

            val wage = WagePaymentEntity(
                id = wageId,
                businessId = bizId,
                paymentNumber = wageNum,
                staffUserId = staffUserId,
                staffName = staffName.trim(),
                amountCents = amount.cents,
                paymentMethod = paymentMethod,
                notes = notes?.trim()?.ifBlank { null },
                paidByUserId = userId,
                createdAt = System.currentTimeMillis()
            )
            wagePaymentDao.insertWagePayment(wage)

            val wageAccount = accountDao.getAccountByCode("6030", bizId)
            val cashAccount = accountDao.getAccountByCode(if (paymentMethod == PaymentMethod.MPESA) "1020" else "1010", bizId)

            if (wageAccount != null && cashAccount != null && amount > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = wage.createdAt,
                    description = "Wage payment $wageNum to $staffName",
                    sourceType = JournalSourceType.WAGE,
                    sourceId = wageId,
                    side = BusinessSide.SHOP,
                    lines = listOf(
                        JournalLineItem(wageAccount.id, wageAccount.code, wageAccount.name, debit = amount),
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, credit = amount)
                    )
                )
            }

            writeAudit(
                bizId, ActionType.WAGE_PAID, userId,
                details = "Paid ${amount.formatted} to $staffName ($wageNum)"
            )

            wage
        }
    }

    suspend fun createLayaway(
        customerName: String,
        customerPhone: String,
        itemDescription: String,
        totalAmount: Money,
        depositAmount: Money,
        dueDate: Long,
        depositMethod: PaymentMethod = PaymentMethod.CASH
    ): Result<LayawayEntity> = runCatching {
        checkPermission(Permission.MAKE_SALE)
        val bizId = getActiveBusinessId()
        if (customerName.isBlank()) throw IllegalArgumentException("Enter the customer's name")
        if (totalAmount <= Money.ZERO) throw IllegalArgumentException("Enter the total price")
        if (depositAmount < Money.ZERO) throw IllegalArgumentException("Deposit cannot be negative")
        if (depositAmount > totalAmount) throw IllegalArgumentException("The deposit is more than the total price")
        val balanceDue = (totalAmount - depositAmount).coerceAtLeast(Money.ZERO)

        database.withTransaction {
            val layNum = documentCounterDao.nextNumber(bizId, DocumentType.LAYAWAY, "LAY-")
            val layaway = LayawayEntity(
                id = UUID.randomUUID().toString(),
                businessId = bizId,
                layawayNumber = layNum,
                customerName = customerName.trim(),
                customerPhone = customerPhone.trim(),
                itemDescription = itemDescription.trim(),
                totalAmountCents = totalAmount.cents,
                depositAmountCents = depositAmount.cents,
                balanceDueCents = balanceDue.cents,
                dueDate = dueDate,
                status = if (balanceDue == Money.ZERO) "COMPLETED" else "ACTIVE"
            )
            layawayDao.insertLayaway(layaway)
            postLayawayMoney(bizId, layaway, depositAmount, depositMethod, "Deposit")
            layaway
        }
    }

    /** Money held for a customer's layaway is a liability until it is paid in full, then it becomes a sale. */
    private suspend fun postLayawayMoney(bizId: String, layaway: LayawayEntity, amount: Money, method: PaymentMethod, what: String) {
        if (amount <= Money.ZERO) return
        ensureDefaultAccounts(bizId)
        val held = accountDao.getAccountByCode("2040", bizId) ?: AccountEntity(
            UUID.randomUUID().toString(), bizId, "2040", "Customer Deposits (Layaway)",
            AccountCategory.LIABILITY, AccountSubCategory.CURRENT_LIABILITY, isSystemAccount = true
        ).also { accountDao.insertAccount(it) }
        val money = accountDao.getAccountByCode(receiptAccountCode(method), bizId)
            ?: throw IllegalStateException("Payment account missing")
        postJournalEntry(
            businessId = bizId,
            date = System.currentTimeMillis(),
            description = "$what on ${layaway.layawayNumber} (${layaway.customerName})",
            sourceType = JournalSourceType.CUSTOMER_PAYMENT,
            sourceId = layaway.id,
            side = BusinessSide.SHOP,
            lines = listOf(
                JournalLineItem(money.id, money.code, money.name, debit = amount),
                JournalLineItem(held.id, held.code, held.name, credit = amount)
            )
        )
    }

    suspend fun recordLayawayPayment(
        layawayId: String,
        paymentAmount: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH
    ): Result<Unit> = runCatching {
        checkPermission(Permission.TAKE_PAYMENT)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val layaway = layawayDao.getLayawayById(layawayId)
                ?: throw IllegalArgumentException("Layaway not found")
            if (paymentAmount <= Money.ZERO) throw IllegalArgumentException("Enter an amount more than zero")
            if (paymentAmount.cents > layaway.balanceDueCents) {
                throw IllegalArgumentException("That is more than the ${Money(layaway.balanceDueCents).formatted} still owed")
            }
            val newDeposit = Money(layaway.depositAmountCents) + paymentAmount
            val newBalance = (Money(layaway.totalAmountCents) - newDeposit).coerceAtLeast(Money.ZERO)
            val updated = layaway.copy(
                depositAmountCents = newDeposit.cents,
                balanceDueCents = newBalance.cents,
                status = if (newBalance == Money.ZERO) "COMPLETED" else "ACTIVE"
            )
            layawayDao.updateLayaway(updated)
            postLayawayMoney(bizId, layaway, paymentAmount, paymentMethod, "Payment")
            if (newBalance == Money.ZERO) {
                // Paid in full: the money held becomes a sale.
                val held = accountDao.getAccountByCode("2040", bizId)
                val sales = accountDao.getAccountByCode("4010", bizId)
                if (held != null && sales != null) {
                    val total = Money(layaway.totalAmountCents)
                    postJournalEntry(
                        businessId = bizId,
                        date = System.currentTimeMillis(),
                        description = "Layaway ${layaway.layawayNumber} paid in full (${layaway.customerName})",
                        sourceType = JournalSourceType.SALE,
                        sourceId = layaway.id,
                        side = BusinessSide.SHOP,
                        lines = listOf(
                            JournalLineItem(held.id, held.code, held.name, debit = total),
                            JournalLineItem(sales.id, sales.code, sales.name, credit = total)
                        )
                    )
                }
            }
        }
    }

    // ── Invoicing & Accounts Receivable ──────────────────────────────────────

    suspend fun createInvoice(
        customerId: String?,
        customerName: String,
        customerPhone: String,
        items: List<InvoiceLineItem>,
        side: BusinessSide = BusinessSide.SHOP
    ): Result<InvoiceEntity> = runCatching {
        val bizId = getActiveBusinessId()
        val total = items.fold(Money.ZERO) { acc, i -> acc + i.total }

        database.withTransaction {
            val cust = customerId?.let { customerDao.getCustomerById(it, bizId) }
            if (cust != null && cust.creditLimitCents > 0 && cust.balanceCents + total.cents > cust.creditLimitCents) {
                throw IllegalArgumentException(
                    "${cust.name}'s credit limit is ${Money(cust.creditLimitCents).formatted}. They already owe ${Money(cust.balanceCents).formatted}, so this invoice of ${total.formatted} is over the limit."
                )
            }
            val invNum = documentCounterDao.nextNumber(bizId, DocumentType.INVOICE, "INV-")
            val invId = UUID.randomUUID().toString()

            val invoice = InvoiceEntity(
                id = invId,
                businessId = bizId,
                invoiceNumber = invNum,
                customerId = customerId,
                customerName = customerName.trim(),
                customerPhone = customerPhone.trim(),
                issueDate = System.currentTimeMillis(),
                dueDate = System.currentTimeMillis() + (30L * 24 * 3600 * 1000),
                totalAmountCents = total.cents,
                paidAmountCents = 0L,
                balanceDueCents = total.cents,
                status = InvoiceStatus.UNPAID,
                side = side
            )
            invoiceDao.insertInvoice(invoice)

            val childItems = items.map { i ->
                InvoiceItemEntity(
                    id = UUID.randomUUID().toString(),
                    invoiceId = invId,
                    itemId = i.itemId,
                    description = i.description,
                    quantity = i.qty,
                    unitPriceCents = i.unitPrice.cents,
                    costPriceCents = i.costPrice.cents,
                    subtotalCents = i.total.cents
                )
            }
            invoiceItemDao.insertInvoiceItems(childItems)

            if (customerId != null) {
                customerDao.updateBalanceCents(customerId, bizId, total.cents)
            }

            val arAccount = accountDao.getAccountByCode("1200", bizId)
            val revAccount = accountDao.getAccountByCode(if (side == BusinessSide.GARAGE) "4020" else "4010", bizId)

            if (arAccount != null && revAccount != null && total > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = invoice.issueDate,
                    description = "Invoice $invNum for $customerName",
                    sourceType = JournalSourceType.INVOICE,
                    sourceId = invId,
                    side = side,
                    lines = listOf(
                        JournalLineItem(arAccount.id, arAccount.code, arAccount.name, debit = total),
                        JournalLineItem(revAccount.id, revAccount.code, revAccount.name, credit = total)
                    )
                )
            }

            invoice
        }
    }

    suspend fun recordInvoicePayment(
        invoiceId: String,
        amount: Money,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        reference: String? = null,
        description: String? = null
    ): Result<Unit> = runCatching {
        checkPermission(Permission.TAKE_PAYMENT)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val inv = invoiceDao.getInvoiceById(invoiceId, bizId)
                ?: throw IllegalArgumentException("Invoice not found")
            if (amount <= Money.ZERO) throw IllegalArgumentException("Enter an amount more than zero")
            if (amount.cents > inv.balanceDueCents) throw IllegalArgumentException("That is more than the ${Money(inv.balanceDueCents).formatted} still owed on this invoice")

            val newPaid = Money(inv.paidAmountCents) + amount
            val newBalance = (Money(inv.totalAmountCents) - newPaid).coerceAtLeast(Money.ZERO)
            val newStatus = if (newBalance == Money.ZERO) InvoiceStatus.PAID else InvoiceStatus.PARTIALLY_PAID

            val before = inv.customerId?.let { customerDao.getCustomerById(it, bizId) }
            val autoDue = before?.let { oldestUnpaidDue(it) }
            invoiceDao.recordInvoicePayment(invoiceId, bizId, amount.cents, newStatus)

            if (inv.customerId != null) {
                customerDao.updateBalanceCents(inv.customerId, bizId, -amount.cents)
                refreshDueDate(inv.customerId, bizId, before?.dueDate, autoDue)
            }

            val cashAccount = accountDao.getAccountByCode(receiptAccountCode(paymentMethod), bizId)
            val arAccount = accountDao.getAccountByCode("1200", bizId)

            if (cashAccount != null && arAccount != null && amount > Money.ZERO) {
                postJournalEntry(
                    businessId = bizId,
                    date = System.currentTimeMillis(),
                    description = "Payment on ${inv.invoiceNumber} (${reference ?: paymentMethod.name})",
                    sourceType = JournalSourceType.CUSTOMER_PAYMENT,
                    sourceId = invoiceId,
                    side = inv.side,
                    lines = listOf(
                        JournalLineItem(cashAccount.id, cashAccount.code, cashAccount.name, debit = amount),
                        JournalLineItem(arAccount.id, arAccount.code, arAccount.name, credit = amount)
                    )
                )
            }
        }
    }

    /** Gives a client back money they paid in advance. */
    suspend fun refundClient(customerId: String, amount: Money, method: PaymentMethod): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val client = customerDao.getCustomerById(customerId, bizId) ?: throw IllegalArgumentException("Client not found")
            val money = accountDao.getAccountByCode(receiptAccountCode(method), bizId) ?: throw IllegalStateException("Payment account missing")
            val owed = accountDao.getAccountByCode("1200", bizId) ?: throw IllegalStateException("Receivable account missing")
            customerDao.updateBalanceCents(customerId, bizId, amount.cents)
            postJournalEntry(
                bizId, System.currentTimeMillis(), "Refund to ${client.name}", JournalSourceType.CUSTOMER_PAYMENT, customerId, BusinessSide.SHOP,
                listOf(JournalLineItem(owed.id, owed.code, owed.name, debit = amount), JournalLineItem(money.id, money.code, money.name, credit = amount))
            )
        }
    }

    // ── Supplier Management ──────────────────────────────────────────────────

    private fun checkSupplierLimit(sup: SupplierEntity, addCents: Long) {
        if (sup.creditLimitCents > 0 && sup.balanceCents + addCents > sup.creditLimitCents) {
            throw IllegalArgumentException(
                "${sup.name} allows credit up to ${Money(sup.creditLimitCents).formatted}. You already owe ${Money(sup.balanceCents).formatted}, so ${Money(addCents).formatted} more is over the limit."
            )
        }
    }

    suspend fun createSupplier(name: String, phone: String, email: String?, terms: com.example.businessos.data.model.PartyTerms = com.example.businessos.data.model.PartyTerms()): Result<SupplierEntity> = runCatching {
        val bizId = getActiveBusinessId()
        if (name.isBlank()) throw IllegalArgumentException("Enter the supplier's name")
        val supplier = SupplierEntity(
            id = UUID.randomUUID().toString(),
            businessId = bizId,
            name = name.trim(),
            phone = phone.trim(),
            email = (email?.trim().orEmpty()).ifBlank { terms.email.trim() },
            balanceCents = 0L,
            payMethod = terms.payMethod, payBank = terms.payBank, payNumber = terms.payNumber.trim(), payAccount = terms.payAccount.trim(),
            creditDays = terms.creditDays, creditLimitCents = terms.creditLimit.cents
        )
        supplierDao.insertSupplier(supplier)
        supplier
    }

    /** Pays money owed to a supplier from cash, M-Pesa or a bank. */
    suspend fun paySupplier(supplierId: String, amount: Money, paidFromCode: String, note: String = ""): Result<Unit> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val sup = supplierDao.getSuppliers(bizId).firstOrNull { it.id == supplierId }
                ?: throw IllegalArgumentException("Supplier not found")
            if (amount <= Money.ZERO) throw IllegalArgumentException("Enter an amount more than zero")
            if (amount.cents > sup.balanceCents) {
                throw IllegalArgumentException("You only owe ${sup.name} ${Money(sup.balanceCents).formatted}")
            }
            val payable = accountDao.getAccountByCode("2010", bizId) ?: throw IllegalStateException("Payables account missing")
            val from = accountDao.getAccountByCode(paidFromCode, bizId) ?: throw IllegalArgumentException("Choose where the money came from")
            supplierDao.adjustPayable(sup.id, bizId, -amount.cents)
            postJournalEntry(
                businessId = bizId,
                date = System.currentTimeMillis(),
                description = "Paid ${sup.name}${if (note.isBlank()) "" else " ($note)"}",
                sourceType = JournalSourceType.SUPPLIER_PAYMENT,
                sourceId = sup.id,
                side = BusinessSide.SHOP,
                lines = listOf(
                    JournalLineItem(payable.id, payable.code, payable.name, debit = amount),
                    JournalLineItem(from.id, from.code, from.name, credit = amount)
                )
            )
        }
    }

    // ── Staff Management & Security ──────────────────────────────────────────

    suspend fun inviteOrAddStaff(name: String, phone: String, role: Role, pin: String): Result<Unit> = runCatching {
        checkPermission(Permission.MANAGE_STAFF)
        if (role == Role.OWNER) throw IllegalArgumentException("A business can only have one owner")
        val bizId = getActiveBusinessId()
        val cleanPhone = KenyanPhone.normalize(phone)
            ?: throw IllegalArgumentException("Enter a valid phone number, for example 0712345678")

        var user = userDao.getUserByPhone(cleanPhone)
        if (user == null) {
            if (name.isBlank()) throw IllegalArgumentException("Please enter the person's name")
            if (!PinSecurity.isValidPin(pin)) {
                throw IllegalArgumentException("Set a ${PinSecurity.PIN_LENGTH}-digit PIN for this person")
            }
            val salt = PinSecurity.generateSalt()
            user = UserEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                phone = cleanPhone,
                pinSalt = salt,
                pinHash = PinSecurity.hashPin(pin, salt)
            )
            userDao.insertUser(user)
        }

        val existingMember = businessMemberDao.getMember(bizId, user.id)
        if (existingMember != null) {
            throw IllegalStateException("User is already a member of this business")
        }

        val member = BusinessMemberEntity(
            businessId = bizId,
            userId = user.id,
            role = role,
            canSellNegativeStock = (role == Role.OWNER || role == Role.MANAGER)
        )
        businessMemberDao.insertMember(member)
    }

    /** Owner sets a new PIN for a staff member who forgot theirs. Own PIN goes through changePin. */
    suspend fun resetStaffPin(userId: String, newPin: String): Result<Unit> = runCatching {
        checkPermission(Permission.MANAGE_STAFF)
        if (userId == getActiveUserId()) throw IllegalArgumentException("Use Change PIN to change your own PIN")
        if (!PinSecurity.isValidPin(newPin)) {
            throw IllegalArgumentException("The PIN must be exactly ${PinSecurity.PIN_LENGTH} digits")
        }
        val bizId = getActiveBusinessId()
        businessMemberDao.getMember(bizId, userId)
            ?: throw IllegalStateException("This person is not in your business")
        val user = userDao.getUserById(userId) ?: throw IllegalStateException("User not found")
        val salt = PinSecurity.generateSalt()
        userDao.updateUser(
            user.copy(pinSalt = salt, pinHash = PinSecurity.hashPin(newPin, salt), failedAttempts = 0, lockoutUntil = 0L)
        )
    }

    suspend fun updateStaffRole(userId: String, newRole: Role): Result<Unit> = runCatching {
        checkPermission(Permission.MANAGE_STAFF)
        if (newRole == Role.OWNER) throw IllegalArgumentException("A business can only have one owner")
        val bizId = getActiveBusinessId()
        val member = businessMemberDao.getMember(bizId, userId)
            ?: throw IllegalArgumentException("Staff member not found")
        if (member.role == Role.OWNER) throw IllegalStateException("The owner's role cannot be changed")
        businessMemberDao.updateMember(
            member.copy(role = newRole, updatedAt = System.currentTimeMillis())
        )
        writeAudit(
            bizId, ActionType.ROLE_CHANGED, getActiveUserId(),
            details = "Role changed to ${newRole.name}",
            before = member.role.name
        )
    }

    suspend fun removeStaff(userId: String): Result<Unit> = runCatching {
        checkPermission(Permission.MANAGE_STAFF)
        val bizId = getActiveBusinessId()
        val member = businessMemberDao.getMember(bizId, userId)
            ?: throw IllegalArgumentException("Staff member not found")
        if (member.role == Role.OWNER) throw IllegalStateException("The owner cannot be removed")
        businessMemberDao.deleteMember(bizId, userId)
    }

    // ── Financial Reports Engine (Computed via Money) ─────────────────────────

    suspend fun generateTrialBalance(): Result<TrialBalanceReport> = runCatching {
        val bizId = getActiveBusinessId()
        val accounts = accountDao.getAccounts(bizId)

        var totalDebit = Money.ZERO
        var totalCredit = Money.ZERO
        val items = accounts.map { acc ->
            val moneyBalance = Money(acc.balanceCents)
            val debit: Money
            val credit: Money
            when (acc.category) {
                AccountCategory.ASSET, AccountCategory.EXPENSE -> {
                    debit = moneyBalance
                    credit = Money.ZERO
                    totalDebit += debit
                }
                AccountCategory.LIABILITY, AccountCategory.EQUITY, AccountCategory.INCOME -> {
                    debit = Money.ZERO
                    credit = moneyBalance
                    totalCredit += credit
                }
            }
            TrialBalanceItem(acc.code, acc.name, acc.category, debit, credit)
        }

        TrialBalanceReport(
            items = items,
            totalDebit = totalDebit,
            totalCredit = totalCredit,
            isBalanced = totalDebit == totalCredit
        )
    }

    suspend fun generateProfitAndLoss(from: Long = 0L, to: Long = Long.MAX_VALUE): Result<ProfitAndLossReport> = runCatching {
        val bizId = getActiveBusinessId()
        val accounts = accountDao.getAccounts(bizId)
        val ranged = from > 0L || to != Long.MAX_VALUE
        val moved = if (ranged) accountMovement(bizId, from, to) else emptyMap()
        // All time uses the balances; a period adds up only what moved inside it.
        fun amt(a: AccountEntity): Long = if (!ranged) a.balanceCents else {
            val (d, c) = moved[a.id] ?: (0L to 0L)
            if (a.category == AccountCategory.INCOME) c - d else d - c
        }

        val revenues = accounts.filter { it.category == AccountCategory.INCOME }
            .map { AccountAmountItem(it.code, it.name, Money(amt(it))) }
        val totalRevenue = revenues.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val cogs = accounts.filter { it.category == AccountCategory.EXPENSE && it.subCategory == AccountSubCategory.DIRECT_COST }
            .map { AccountAmountItem(it.code, it.name, Money(amt(it))) }
        val totalCogs = cogs.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val opEx = accounts.filter { it.category == AccountCategory.EXPENSE && it.subCategory != AccountSubCategory.DIRECT_COST && amt(it) != 0L }
            .map { AccountAmountItem(it.code, it.name, Money(amt(it))) }
        val totalOpEx = opEx.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val gross = totalRevenue - totalCogs
        val net = gross - totalOpEx

        ProfitAndLossReport(
            revenueItems = revenues,
            totalRevenue = totalRevenue,
            costOfSalesItems = cogs,
            totalCostOfSales = totalCogs,
            grossProfit = gross,
            operatingExpenses = opEx,
            totalOperatingExpenses = totalOpEx,
            netProfit = net
        )
    }

    suspend fun generateBalanceSheet(): Result<BalanceSheetReport> = runCatching {
        val bizId = getActiveBusinessId()
        val accounts = accountDao.getAccounts(bizId)

        val curAssets = accounts.filter { it.category == AccountCategory.ASSET && it.subCategory == AccountSubCategory.CURRENT_ASSET }
            .map { AccountAmountItem(it.code, it.name, Money(it.balanceCents)) }
        val totCurAssets = curAssets.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val fixAssets = accounts.filter { it.category == AccountCategory.ASSET && it.subCategory == AccountSubCategory.FIXED_ASSET }
            .map { AccountAmountItem(it.code, it.name, Money(it.balanceCents)) }
        val totFixAssets = fixAssets.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val curLiab = accounts.filter { it.category == AccountCategory.LIABILITY && it.subCategory == AccountSubCategory.CURRENT_LIABILITY }
            .map { AccountAmountItem(it.code, it.name, Money(it.balanceCents)) }
        val totCurLiab = curLiab.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val ltLiab = accounts.filter { it.category == AccountCategory.LIABILITY && it.subCategory == AccountSubCategory.LONG_TERM_LIABILITY }
            .map { AccountAmountItem(it.code, it.name, Money(it.balanceCents)) }
        val totLtLiab = ltLiab.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val equity = accounts.filter { it.category == AccountCategory.EQUITY }
            .map { AccountAmountItem(it.code, it.name, Money(it.balanceCents)) }
        val totEquity = equity.fold(Money.ZERO) { acc, i -> acc + i.amount }

        val pnl = generateProfitAndLoss().getOrNull()
        val currentNetProfit = pnl?.netProfit ?: Money.ZERO

        BalanceSheetReport(
            currentAssets = curAssets,
            totalCurrentAssets = totCurAssets,
            fixedAssets = fixAssets,
            totalFixedAssets = totFixAssets,
            currentLiabilities = curLiab,
            totalCurrentLiabilities = totCurLiab,
            longTermLiabilities = ltLiab,
            totalLongTermLiabilities = totLtLiab,
            equityItems = equity,
            currentPeriodNetProfit = currentNetProfit,
            totalEquity = totEquity + currentNetProfit
        )
    }

    /** Spreads what is still owed over the newest bills first (payments settle the oldest), then sorts each part into age bands. */
    private fun ageFifo(balance: Long, charges: List<Pair<Long?, Long>>): AgeingBucket {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val b = LongArray(5)
        var left = balance
        for ((date, amount) in charges) {
            if (left <= 0L) break
            val take = minOf(left, amount)
            left -= take
            val age = if (date == null) Long.MAX_VALUE else (now - date) / day
            val i = when { age <= 0L -> 0; age <= 30L -> 1; age <= 60L -> 2; age <= 90L -> 3; else -> 4 }
            b[i] += take
        }
        b[4] += maxOf(left, 0L) // an earlier balance with no dated bill behind it
        return AgeingBucket(Money(b[0]), Money(b[1]), Money(b[2]), Money(b[3]), Money(b[4]))
    }

    private fun queryPairs(sql: String, vararg args: Any?): List<Pair<Long?, Long>> {
        val out = ArrayList<Pair<Long?, Long>>()
        database.openHelper.readableDatabase.query(sql, arrayOf(*args)).use { c ->
            while (c.moveToNext()) out.add((if (c.isNull(0)) null else c.getLong(0)) to c.getLong(1))
        }
        return out
    }

    /** Age counts from the invoice due date, or from the sale date when there is no due date. */
    suspend fun generateAccountsReceivableAgeing(): Result<AccountsReceivableAgeingReport> = runCatching {
        val bizId = getActiveBusinessId()
        val customers = customerDao.getCustomers(bizId).filter { it.balanceCents > 0 }
        val items = customers.map { c ->
            val charges = queryPairs("SELECT dueDate, balanceDueCents FROM invoices WHERE businessId=? AND customerId=? AND balanceDueCents>0 ORDER BY issueDate DESC", bizId, c.id) +
                queryPairs("SELECT createdAt, totalCents FROM sales WHERE businessId=? AND customerId=? AND paymentMethod='CREDIT' AND isVoided=0 ORDER BY createdAt DESC", bizId, c.id)
            EntityAgeingItem(c.id, c.name, c.phone, ageFifo(c.balanceCents, charges))
        }
        AccountsReceivableAgeingReport(overall = sumBuckets(items.map { it.bucket }), customers = items)
    }

    /** Age counts from the bill date. Money owed from before bills were dated shows as 90+ days. */
    suspend fun generateAccountsPayableAgeing(): Result<AccountsPayableAgeingReport> = runCatching {
        val bizId = getActiveBusinessId()
        val suppliers = supplierDao.getSuppliers(bizId).filter { it.balanceCents > 0 }
        val items = suppliers.map { sup ->
            val bills = queryPairs(
                "SELECT e.date, l.creditCents FROM journal_lines l JOIN journal_entries e ON e.id=l.entryId WHERE e.businessId=? AND l.notes=? AND l.creditCents>0 AND e.isReversed=0 ORDER BY e.date DESC",
                bizId, "supplier:${sup.id}"
            )
            EntityAgeingItem(sup.id, sup.name, sup.phone, ageFifo(sup.balanceCents, bills))
        }
        AccountsPayableAgeingReport(overall = sumBuckets(items.map { it.bucket }), suppliers = items)
    }

    private fun sumBuckets(list: List<AgeingBucket>) = AgeingBucket(
        Money(list.sumOf { it.current.cents }), Money(list.sumOf { it.days1to30.cents }), Money(list.sumOf { it.days31to60.cents }),
        Money(list.sumOf { it.days61to90.cents }), Money(list.sumOf { it.days90Plus.cents })
    )

    /** Money in and out of cash, M-Pesa and bank in a period (moves between your own accounts and opening balances are not counted). */
    suspend fun homeSummary(from: Long, to: Long): Result<com.example.businessos.data.model.HomeSummary> = runCatching {
        val bizId = getActiveBusinessId()
        val moved = accountMovement(bizId, from, to)
        val accounts = accountDao.getAccounts(bizId)
        fun movement(code: String, creditSide: Boolean): Long {
            val a = accounts.firstOrNull { it.code == code } ?: return 0L
            val (d, c) = moved[a.id] ?: (0L to 0L)
            return if (creditSide) c - d else d - c
        }
        var purchases = 0L
        database.openHelper.readableDatabase.query(
            "SELECT COALESCE(SUM(l.debitCents),0) FROM journal_lines l JOIN journal_entries e ON e.id=l.entryId JOIN accounts a ON a.id=l.accountId " +
                "WHERE e.businessId=? AND e.date>=? AND e.date<? AND e.sourceType='PURCHASE_BILL' AND e.isReversed=0 AND a.code='1300'",
            arrayOf<Any?>(bizId, from, to)
        ).use { q -> if (q.moveToFirst()) purchases = q.getLong(0) }
        val cash = cashbookTotals(from, to).getOrThrow()
        val profit = generateProfitAndLoss(from, to).getOrThrow().netProfit
        com.example.businessos.data.model.HomeSummary(
            sales = Money(movement("4010", true)), purchases = Money(purchases),
            moneyIn = cash.moneyIn, moneyOut = cash.moneyOut, profit = profit,
            owedToYou = Money(accounts.firstOrNull { it.code == "1200" }?.balanceCents ?: 0L),
            youOwe = Money(accounts.firstOrNull { it.code == "2010" }?.balanceCents ?: 0L)
        )
    }

    suspend fun cashbookTotals(from: Long, to: Long): Result<CashbookTotals> = runCatching {
        val bizId = getActiveBusinessId()
        var d = 0L; var c = 0L
        database.openHelper.readableDatabase.query(
            "SELECT COALESCE(SUM(l.debitCents),0), COALESCE(SUM(l.creditCents),0) FROM journal_lines l " +
                "JOIN journal_entries e ON e.id=l.entryId JOIN accounts a ON a.id=l.accountId " +
                "WHERE e.businessId=? AND e.date>=? AND e.date<? AND a.category='ASSET' AND a.code>='1010' AND a.code<='1099' " +
                "AND e.sourceType NOT IN ('TRANSFER','OPENING_BALANCE') " +
                // A mistake voided within the same period never happened: leave out both the entry and its reversal.
                "AND NOT EXISTS (SELECT 1 FROM journal_entries o WHERE o.businessId=e.businessId AND o.date>=? AND o.date<? AND o.id!=e.id AND (" +
                "(e.sourceType='VOID_REVERSAL' AND o.sourceType!='VOID_REVERSAL' AND (e.sourceId=o.sourceId OR e.sourceId=o.id)) OR " +
                "(e.sourceType!='VOID_REVERSAL' AND o.sourceType='VOID_REVERSAL' AND (o.sourceId=e.sourceId OR o.sourceId=e.id))))",
            arrayOf<Any?>(bizId, from, to, from, to)
        ).use { q -> if (q.moveToFirst()) { d = q.getLong(0); c = q.getLong(1) } }
        CashbookTotals(Money(d), Money(c))
    }

    suspend fun recordAccountTransfer(
        fromAccountCode: String,
        toAccountCode: String,
        amount: Money,
        reference: String?,
        description: String?
    ): Result<Unit> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        val bizId = getActiveBusinessId()
        val from = accountDao.getAccountByCode(fromAccountCode, bizId)
            ?: throw IllegalArgumentException("Source account $fromAccountCode not found")
        val to = accountDao.getAccountByCode(toAccountCode, bizId)
            ?: throw IllegalArgumentException("Destination account $toAccountCode not found")

        postJournalEntry(
            businessId = bizId,
            date = System.currentTimeMillis(),
            description = description ?: "Transfer from ${from.name} to ${to.name}",
            sourceType = JournalSourceType.TRANSFER,
            sourceId = reference,
            side = BusinessSide.SHOP,
            lines = listOf(
                JournalLineItem(to.id, to.code, to.name, debit = amount),
                JournalLineItem(from.id, from.code, from.name, credit = amount)
            )
        )
        Unit
    }

    // ── Backwards-compatibility and No-op Stubs ──────────────────────────────

    suspend fun ensureDefaultAccounts(businessId: String) {
        val existing = accountDao.getAccounts(businessId)
        val defs = com.example.businessos.data.local.DefaultAccounts.createDefaultAccounts(businessId)
        val have = existing.map { it.code }.toSet()
        val missing = defs.filter { it.code !in have }
        if (missing.isNotEmpty()) accountDao.insertAccounts(missing)
        repairExpensePostings(businessId)
        repairSaleCosts(businessId)
        // Older books call 6020 "Electricity & Water"; it now covers all utilities.
        existing.firstOrNull { it.code == "6020" && it.name.startsWith("Electricity & Water") }?.let {
            accountDao.updateAccount(it.copy(name = defs.first { d -> d.code == "6020" }.name, updatedAt = System.currentTimeMillis()))
        }
    }

    /**
     * Older expenses stored a word like "Salaries" and some were booked to General & Miscellaneous
     * by mistake. This moves each one to the account its category names, once, and stores the code.
     */
    private suspend fun repairExpensePostings(businessId: String) {
        val stale = expenseDao.getActiveExpenses(businessId).filter { !Regex("^6\\d{3}$").matches(it.category) }
        if (stale.isEmpty()) return
        database.withTransaction {
            for (e in stale) {
                val code = expenseAccountCode(e.category)
                val target = accountDao.getAccountByCode(code, businessId) ?: continue
                for (entry in journalEntryDao.getBySource(businessId, JournalSourceType.EXPENSE, e.id)) {
                    val line = journalLineDao.getByEntry(entry.id).firstOrNull { it.debitCents > 0 } ?: continue
                    if (line.accountId != target.id) {
                        accountDao.adjustBalance(line.accountId, businessId, -line.debitCents)
                        accountDao.adjustBalance(target.id, businessId, line.debitCents)
                        journalLineDao.moveLine(line.id, target.id)
                    }
                }
                expenseDao.setCategory(e.id, code)
            }
        }
    }

    /** Adds another bank account (code 1031 to 1099) with the balance it has today. */
    suspend fun createBankAccount(name: String, openingBalance: Money): Result<AccountEntity> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        val bizId = getActiveBusinessId()
        ensureDefaultAccounts(bizId)
        val clean = name.trim()
        if (clean.isBlank()) throw IllegalArgumentException("Type the bank's name")
        if (openingBalance < Money.ZERO) throw IllegalArgumentException("The balance cannot be negative")
        val accounts = accountDao.getAccounts(bizId)
        if (accounts.any { it.code in "1030".."1099" && it.code.length == 4 && englishAccountName(it.name).equals(clean, ignoreCase = true) })
            throw IllegalArgumentException("You already have a bank called $clean")
        val next = (accounts.mapNotNull { it.code.toIntOrNull() }.filter { it in 1030..1099 }.maxOrNull() ?: 1029) + 1
        if (next > 1099) throw IllegalStateException("Too many bank accounts")
        val acc = AccountEntity(
            UUID.randomUUID().toString(), bizId, next.toString(), clean,
            AccountCategory.ASSET, AccountSubCategory.CURRENT_ASSET, isSystemAccount = false
        )
        database.withTransaction {
            accountDao.insertAccount(acc)
            val capital = accountDao.getAccountByCode("3010", bizId)
            if (openingBalance > Money.ZERO && capital != null) {
                postJournalEntry(
                    bizId, System.currentTimeMillis(), "Opening balance: $clean",
                    JournalSourceType.MONEY_IN, null, BusinessSide.SHOP,
                    listOf(
                        JournalLineItem(acc.id, acc.code, acc.name, debit = openingBalance),
                        JournalLineItem(capital.id, capital.code, capital.name, credit = openingBalance)
                    )
                )
            }
        }
        acc
    }

    /** Adds a new expense type of the user's own. */
    suspend fun createExpenseCategory(name: String): Result<AccountEntity> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        val bizId = getActiveBusinessId()
        ensureDefaultAccounts(bizId)
        val clean = name.trim()
        if (clean.isBlank()) throw IllegalArgumentException("Type a name for the expense type")
        val accounts = accountDao.getAccounts(bizId)
        accounts.firstOrNull {
            it.category == AccountCategory.EXPENSE &&
                englishAccountName(it.name).equals(clean, ignoreCase = true)
        }?.let { return@runCatching it }
        val next = maxOf(6199, accounts.mapNotNull { it.code.toIntOrNull() }.filter { it in 6000..6999 }.maxOrNull() ?: 0) + 1
        if (next > 6999) throw IllegalStateException("Too many expense types")
        val acc = AccountEntity(
            UUID.randomUUID().toString(), bizId, next.toString(), clean,
            AccountCategory.EXPENSE, AccountSubCategory.OPERATING_EXPENSE, isSystemAccount = false
        )
        accountDao.insertAccount(acc)
        acc
    }

    /** Money that came in that is not a sale: income, the owner's own money, or a loan. */
    suspend fun recordMoneyIn(
        source: MoneyInSource,
        amount: Money,
        toAccountCode: String,
        who: String,
        note: String
    ): Result<JournalEntryEntity> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        if (amount <= Money.ZERO) throw IllegalArgumentException("Enter an amount above zero")
        val bizId = getActiveBusinessId()
        ensureDefaultAccounts(bizId)
        val to = accountDao.getAccountByCode(toAccountCode, bizId) ?: throw IllegalStateException("Account missing")
        val from = accountDao.getAccountByCode(source.accountCode, bizId) ?: throw IllegalStateException("Account missing")
        val detail = listOf(who.trim(), note.trim()).filter { it.isNotBlank() }.joinToString(" - ")
        postJournalEntry(
            businessId = bizId,
            date = System.currentTimeMillis(),
            description = "Money received: ${source.label}" + if (detail.isNotBlank()) " ($detail)" else "",
            sourceType = JournalSourceType.MONEY_IN,
            sourceId = null,
            side = BusinessSide.SHOP,
            lines = listOf(
                JournalLineItem(to.id, to.code, to.name, debit = amount),
                JournalLineItem(from.id, from.code, from.name, credit = amount)
            )
        )
    }

    /** Takes back a money-in entry that was a mistake, with a balancing reversal. */
    suspend fun reverseMoneyIn(entryId: String): Result<Unit> = runCatching {
        checkPermission(Permission.VOID_RECORD)
        val bizId = getActiveBusinessId()
        database.withTransaction {
            val entry = journalEntryDao.getEntryById(entryId, bizId) ?: throw IllegalArgumentException("Entry not found")
            if (entry.isReversed) throw IllegalStateException("Already taken back")
            if (entry.sourceType != JournalSourceType.MONEY_IN && entry.sourceType != JournalSourceType.CASH_ADJUSTMENT)
                throw IllegalArgumentException("Only money received can be taken back here")
            val lines = journalLineDao.getByEntry(entryId).mapNotNull { l ->
                val a = accountDao.getAccountById(l.accountId, bizId) ?: return@mapNotNull null
                JournalLineItem(a.id, a.code, a.name, debit = Money(l.creditCents), credit = Money(l.debitCents))
            }
            val rev = postJournalEntry(
                bizId, System.currentTimeMillis(), "Taken back: ${entry.description}",
                JournalSourceType.VOID_REVERSAL, entryId, entry.side, lines
            )
            journalEntryDao.markReversed(entryId, rev.id)
        }
    }

    /**
     * The count at close of day did not match the books. This records the difference so the books
     * match what is really there. A shortage is booked as a loss, extra money as the owner's own
     * money (or opening balance) or as other income.
     */
    suspend fun recordCashAdjustment(
        accountCode: String,
        differenceCents: Long,
        extraAs: MoneyInSource?
    ): Result<Unit> = runCatching {
        checkPermission(Permission.RECORD_EXPENSE)
        if (differenceCents == 0L) return@runCatching
        val bizId = getActiveBusinessId()
        ensureDefaultAccounts(bizId)
        val acct = accountDao.getAccountByCode(accountCode, bizId) ?: throw IllegalStateException("Account missing")
        val amount = Money(kotlin.math.abs(differenceCents))
        if (differenceCents < 0) {
            val loss = accountDao.getAccountByCode("6190", bizId) ?: throw IllegalStateException("Account missing")
            postJournalEntry(
                bizId, System.currentTimeMillis(), "Count adjustment: short on ${englishAccountName(acct.name)}",
                JournalSourceType.CASH_ADJUSTMENT, null, BusinessSide.SHOP,
                listOf(
                    JournalLineItem(loss.id, loss.code, loss.name, debit = amount),
                    JournalLineItem(acct.id, acct.code, acct.name, credit = amount)
                )
            )
        } else {
            val src = extraAs ?: MoneyInSource.OWNER
            val from = accountDao.getAccountByCode(src.accountCode, bizId) ?: throw IllegalStateException("Account missing")
            postJournalEntry(
                bizId, System.currentTimeMillis(), "Count adjustment: extra on ${englishAccountName(acct.name)} (${src.label})",
                JournalSourceType.CASH_ADJUSTMENT, null, BusinessSide.SHOP,
                listOf(
                    JournalLineItem(acct.id, acct.code, acct.name, debit = amount),
                    JournalLineItem(from.id, from.code, from.name, credit = amount)
                )
            )
        }
        Unit
    }

    /** Every movement in one account, newest first, with where the money came from or went to. */
    suspend fun getAccountActivity(accountId: String, from: Long = 0L, to: Long = Long.MAX_VALUE): Result<List<AccountActivityRow>> = runCatching {
        val bizId = getActiveBusinessId()
        val acct = accountDao.getAccountById(accountId, bizId) ?: throw IllegalArgumentException("Account not found")
        val debitNormal = acct.category == AccountCategory.ASSET || acct.category == AccountCategory.EXPENSE
        val lines = journalLineDao.getByAccount(accountId)
        var running = 0L
        val rows = ArrayList<AccountActivityRow>()
        for (l in lines) {
            val e = journalEntryDao.getEntryById(l.entryId, bizId) ?: continue
            val effect = if (debitNormal) l.debitCents - l.creditCents else l.creditCents - l.debitCents
            running += effect
            val others = journalLineDao.getByEntry(l.entryId).filter { it.accountId != accountId }
                .mapNotNull { accountDao.getAccountById(it.accountId, bizId)?.name }.distinct()
            rows.add(AccountActivityRow(e.id, e.date, e.entryNumber, e.description, e.sourceType, Money(effect), others, Money(running)))
        }
        rows.filter { it.date >= from && it.date < to }.reversed()
    }

    private fun accountMovement(bizId: String, from: Long, to: Long): Map<String, Pair<Long, Long>> {
        val out = HashMap<String, Pair<Long, Long>>()
        database.openHelper.readableDatabase.query(
            "SELECT l.accountId, SUM(l.debitCents), SUM(l.creditCents) FROM journal_lines l JOIN journal_entries e ON e.id = l.entryId " +
                "WHERE e.businessId = ? AND e.date >= ? AND e.date < ? GROUP BY l.accountId",
            arrayOf<Any?>(bizId, from, to)
        ).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) to c.getLong(2) }
        return out
    }

    /** One entry in full: what it is, who entered it and which accounts moved. */
    suspend fun getEntryDetail(entryId: String): Result<EntryDetail> = runCatching {
        val bizId = getActiveBusinessId()
        val e = journalEntryDao.getEntryById(entryId, bizId) ?: throw IllegalArgumentException("Entry not found")
        val lines = journalLineDao.getByEntry(entryId).map { l ->
            val a = accountDao.getAccountById(l.accountId, bizId)
            EntryLineView(a?.name ?: "", Money(l.debitCents), Money(l.creditCents), if (l.notes.startsWith("supplier:")) "" else l.notes)
        }
        val who = if (e.createdByUserId.isBlank()) "" else (userDao.getUserById(e.createdByUserId)?.name ?: "")
        EntryDetail(e.id, e.entryNumber, e.date, e.description, e.sourceType, who, e.isReversed, lines)
    }

    /** Bills and payments with one supplier, newest first. */
    suspend fun getSupplierStatement(supplierId: String): Result<List<SupplierStatementRow>> = runCatching {
        val bizId = getActiveBusinessId()
        val rows = ArrayList<SupplierStatementRow>()
        database.openHelper.readableDatabase.query(
            "SELECT e.id, e.date, e.entryNumber, e.description, e.sourceType, e.totalDebitCents FROM journal_entries e " +
                "WHERE e.businessId = ? AND ((e.sourceType = 'SUPPLIER_PAYMENT' AND e.sourceId = ?) " +
                "OR e.id IN (SELECT entryId FROM journal_lines WHERE notes = ?)) ORDER BY e.date DESC",
            arrayOf<Any?>(bizId, supplierId, "supplier:$supplierId")
        ).use { c ->
            while (c.moveToNext()) {
                val pay = c.getString(4) == "SUPPLIER_PAYMENT"
                val less = pay || c.getString(4) == "VOID_REVERSAL"
                rows.add(SupplierStatementRow(c.getString(0), c.getLong(1), c.getString(2), c.getString(3), if (less) -c.getLong(5) else c.getLong(5)))
            }
        }
        rows
    }

    /** Several items bought together. Extra costs such as transport are spread over the items by value. */
    suspend fun receiveStockBatch(
        lines: List<PurchaseLine>,
        paymentMethod: PaymentMethod,
        paidFromCode: String?,
        supplierId: String?,
        newSupplierName: String?,
        extraCost: Money,
        note: String
    ): Result<Unit> = runCatching {
        checkPermission(Permission.EDIT_STOCK)
        if (lines.isEmpty()) throw IllegalArgumentException("Add at least one item")
        if (extraCost < Money.ZERO) throw IllegalArgumentException("The extra cost cannot be negative")
        val bizId = getActiveBusinessId()
        database.withTransaction {
            var sid = supplierId
            val credit = paidFromCode == "2010" || (paidFromCode == null && paymentMethod == PaymentMethod.CREDIT)
            if (credit && sid == null) {
                if (newSupplierName.isNullOrBlank()) throw IllegalArgumentException("Choose the supplier you owe, or type a new supplier name")
                val sup = SupplierEntity(id = UUID.randomUUID().toString(), businessId = bizId, name = newSupplierName.trim())
                supplierDao.insertSupplier(sup)
                sid = sup.id
            }
            val totalCents = lines.sumOf { it.unitCost.timesQty(it.quantity).cents }
            var allocated = 0L
            lines.forEachIndexed { i, l ->
                val lineCents = l.unitCost.timesQty(l.quantity).cents
                val share = when {
                    extraCost.cents <= 0L -> 0L
                    totalCents <= 0L -> if (i == lines.lastIndex) extraCost.cents - allocated else 0L
                    i == lines.lastIndex -> extraCost.cents - allocated
                    else -> extraCost.cents * lineCents / totalCents
                }
                allocated += share
                val perUnit = if (l.quantity > 0L) ((lineCents + share) * 1000L + l.quantity / 2) / l.quantity else 0L
                receiveStock(
                    l.itemId, l.quantity, Money(perUnit), paymentMethod,
                    note = note, sizeLabel = l.sizeLabel,
                    paidFromCode = paidFromCode, supplierId = if (credit) sid else null
                ).getOrThrow()
            }
        }
    }

    suspend fun seedDemoData(type: BusinessType? = null) {
        // Safe no-op in production baseline; Demo data is isolated to DEMO workspace
    }
}
