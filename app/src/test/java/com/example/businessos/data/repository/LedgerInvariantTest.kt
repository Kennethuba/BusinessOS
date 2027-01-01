package com.example.businessos.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.model.BomLineSpec
import com.example.businessos.data.model.MakeCost
import com.example.businessos.data.model.MakeLine
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.MoneyInSource
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.model.SaleLineItem
import com.example.businessos.data.model.SizeSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Real Room database in memory. After every operation the books must still balance. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerInvariantTest {

    private lateinit var db: AppDatabase
    private lateinit var auth: AuthRepository
    private lateinit var repo: BusinessOsRepository
    private lateinit var bizId: String

    @Before
    fun setUp() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        auth = AuthRepository(db, db.userDao(), db.businessDao(), db.businessMemberDao())
        assertTrue(auth.signup("Owner", "0712345678", "123456").isSuccess)
        assertTrue(auth.login("0712345678", "123456").isSuccess)
        val biz = auth.createBusiness(
            "Test Shop",
            openingCash = Money(100_000),
            openingMpesa = Money(50_000)
        ).getOrThrow()
        bizId = biz.id
        repo = BusinessOsRepository(
            database = db, authRepository = auth,
            businessDao = db.businessDao(), businessMemberDao = db.businessMemberDao(),
            userDao = db.userDao(), itemDao = db.itemDao(), saleDao = db.saleDao(),
            saleItemDao = db.saleItemDao(), stockMovementDao = db.stockMovementDao(),
            documentCounterDao = db.documentCounterDao(), customerDao = db.customerDao(),
            jobCardDao = db.jobCardDao(), jobPartDao = db.jobPartDao(),
            jobStageTransitionDao = db.jobStageTransitionDao(), auditLogDao = db.auditLogDao(),
            expenseDao = db.expenseDao(), accountDao = db.accountDao(),
            journalEntryDao = db.journalEntryDao(), journalLineDao = db.journalLineDao(),
            invoiceDao = db.invoiceDao(), invoiceItemDao = db.invoiceItemDao(),
            supplierDao = db.supplierDao(), paymentDao = db.paymentDao(),
            wagePaymentDao = db.wagePaymentDao(), layawayDao = db.layawayDao()
        )
    }

    @After
    fun tearDown() = db.close()

    private fun scalar(sql: String): Long =
        db.openHelper.readableDatabase.query(sql).use { c -> c.moveToFirst(); c.getLong(0) }

    private fun assertBooksBalance() {
        // Every journal entry: debits equal credits, and match the header totals.
        assertEquals(
            "unbalanced entries", 0L,
            scalar(
                """SELECT COUNT(*) FROM journal_entries e WHERE
                   (SELECT COALESCE(SUM(debitCents),0) FROM journal_lines l WHERE l.entryId = e.id)
                   != (SELECT COALESCE(SUM(creditCents),0) FROM journal_lines l WHERE l.entryId = e.id)
                   OR e.totalDebitCents != e.totalCreditCents"""
            )
        )
        // Every account balance equals the signed sum of its journal lines.
        assertEquals(
            "account balance drift", 0L,
            scalar(
                """SELECT COUNT(*) FROM accounts a WHERE a.balanceCents !=
                   (SELECT COALESCE(SUM(CASE WHEN a.category IN ('ASSET','EXPENSE')
                        THEN l.debitCents - l.creditCents ELSE l.creditCents - l.debitCents END),0)
                    FROM journal_lines l WHERE l.accountId = a.id)"""
            )
        )
        // Stock on hand equals the sum of its movements.
        assertEquals(
            "stock drift", 0L,
            scalar(
                """SELECT COUNT(*) FROM items i WHERE i.stockQty !=
                   (SELECT COALESCE(SUM(quantityDelta),0) FROM stock_movements m WHERE m.itemId = i.id)"""
            )
        )
        // For an item with sizes, the item total equals the sum of its sizes.
        assertEquals(
            "size drift", 0L,
            scalar(
                """SELECT COUNT(*) FROM items i WHERE EXISTS (SELECT 1 FROM item_sizes s WHERE s.itemId = i.id) AND i.stockQty !=
                   (SELECT COALESCE(SUM(s.stockQty),0) FROM item_sizes s WHERE s.itemId = i.id)"""
            )
        )
    }

    @Test
    fun sizedItemKeepsStockPerSizeAndBooksBalanced() = runBlocking {
        val item = repo.createItem(
            "Oxford", Money(150_000), Money(120_000), costPrice = Money(90_000),
            sizes = listOf(SizeSpec("41", 3_000L), SizeSpec("42", 5_000L, 160_000L))
        ).getOrThrow()
        assertEquals(8_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertBooksBalance()

        val sale = repo.recordSale(
            null, null,
            listOf(SaleLineItem(item.id, "Oxford (42)", 2_000L, Money(160_000), Money(90_000), sizeLabel = "42")),
            paymentMethod = PaymentMethod.CASH
        ).getOrThrow()
        assertEquals(3_000L, scalar("SELECT stockQty FROM item_sizes WHERE itemId='${item.id}' AND label='42'"))
        assertEquals(6_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(320_000L, sale.totalCents)

        // A sized item must be sold with a size.
        assertTrue(repo.recordSale(null, null, listOf(SaleLineItem(item.id, "Oxford", 1_000L, Money(150_000)))).isFailure)

        // Buying a size you did not have yet creates it.
        repo.receiveStock(item.id, 4_000L, Money(95_000), PaymentMethod.CASH, sizeLabel = "43").getOrThrow()
        assertEquals(4_000L, scalar("SELECT stockQty FROM item_sizes WHERE itemId='${item.id}' AND label='43'"))
        // Buying without a size is refused for a sized item.
        assertTrue(repo.receiveStock(item.id, 1_000L, Money(95_000), PaymentMethod.CASH).isFailure)
        assertBooksBalance()

        repo.voidSale(sale.id, "test").getOrThrow()
        assertEquals(5_000L, scalar("SELECT stockQty FROM item_sizes WHERE itemId='${item.id}' AND label='42'"))
        assertBooksBalance()
    }

    @Test
    fun partReturnsComeOutOfSalesStockAndCost() = runBlocking {
        val item = repo.createItem("Polish", Money(10_000), Money(8_000), costPrice = Money(6_000), initialStock = 10_000L).getOrThrow()
        val sale = repo.recordSale(null, null, listOf(SaleLineItem(item.id, "Polish", 4_000L, Money(10_000), Money(6_000))),
            discount = Money(4_000), paymentMethod = PaymentMethod.CASH).getOrThrow()
        val line = db.saleItemDao().getBySale(sale.id).single()
        val cashAfterSale = scalar("SELECT balanceCents FROM accounts WHERE code='1010' AND businessId='$bizId'")

        // One of four back: a quarter of what was really paid, after the discount.
        val first = repo.returnSale(sale.id, mapOf(line.id to 1_000L), PaymentMethod.CASH, "wrong colour").getOrThrow()
        assertEquals(-9_000L, first.totalCents)
        assertEquals(7_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(cashAfterSale - 9_000, scalar("SELECT balanceCents FROM accounts WHERE code='1010' AND businessId='$bizId'"))
        assertTrue(repo.voidSale(sale.id, "x").isFailure)
        assertTrue(repo.voidSale(first.id, "x").isFailure)
        assertTrue(repo.returnSale(sale.id, mapOf(line.id to 4_000L), PaymentMethod.CASH, "too many").isFailure)

        repo.returnSale(sale.id, mapOf(line.id to 3_000L), PaymentMethod.CASH, "rest").getOrThrow()
        assertEquals(0L, scalar("SELECT SUM(totalCents) FROM sales"))
        assertEquals(0L, scalar("SELECT balanceCents FROM accounts WHERE code='4010' AND businessId='$bizId'"))
        assertEquals(0L, scalar("SELECT balanceCents FROM accounts WHERE code='5010' AND businessId='$bizId'"))
        // Refunds count as money out; they do not cancel themselves out of the cashbook.
        val cash = repo.cashbookTotals(0L, Long.MAX_VALUE).getOrThrow()
        assertEquals(cash.moneyIn, cash.moneyOut)
        assertEquals(36_000L, cash.moneyOut.cents)
        assertBooksBalance()
    }

    @Test
    fun reorderListOpeningAPackAndTheBooksExport() = runBlocking {
        val bulk = repo.createItem("Soap 5L", Money(100_000), Money(90_000), costPrice = Money(50_000), initialStock = 2_000L).getOrThrow()
        val cup = repo.createItem("Soap cup", Money(5_000), Money(4_000)).getOrThrow()

        // Opening one pack into 20 cups carries the pack's cost across.
        repo.recordProduction(cup.id, null, 20_000L, listOf(MakeLine(bulk.id, null, 1_000L)), emptyList(), emptyList(), "1010", "Opened pack").getOrThrow()
        assertEquals(1_000L, scalar("SELECT stockQty FROM items WHERE id='${bulk.id}'"))
        assertEquals(20_000L, scalar("SELECT stockQty FROM items WHERE id='${cup.id}'"))
        assertEquals(2_500L, scalar("SELECT costPriceCents FROM items WHERE id='${cup.id}'"))

        repo.recordSale(null, null, listOf(SaleLineItem(cup.id, "Soap cup", 14_000L, Money(5_000))), paymentMethod = PaymentMethod.CASH).getOrThrow()
        val order = repo.reorderList(5).single { it.name == "Soap cup" }
        assertTrue(order.order > 0)

        val csv = repo.booksCsv(0L, Long.MAX_VALUE).getOrThrow()
        assertTrue(csv.startsWith("\"Date\""))
        assertTrue(csv.contains("700.00"))
        assertBooksBalance()
    }

    @Test
    fun theDayCountIsKept() = runBlocking {
        assertTrue(repo.saveDayCount(null, null).isFailure)
        repo.saveDayCount(Money(99_000), null).getOrThrow()
        assertEquals(1L, scalar("SELECT COUNT(*) FROM audit_logs WHERE actionType='DAY_CLOSED' AND afterValue LIKE '%difference%'"))
    }

    private fun balanceOf(code: String): Long =
        scalar("SELECT balanceCents FROM accounts WHERE code = '$code' AND businessId = '$bizId'")

    @Test
    fun receivingMoneyCountingAndExpenseTypesKeepBooksBalanced() = runBlocking {
        // Money in: income raises profit; owner money and loans do not.
        assertTrue(repo.recordMoneyIn(MoneyInSource.INCOME, Money(20_000), "1010", "Jane", "fee").isSuccess)
        assertTrue(repo.recordMoneyIn(MoneyInSource.OWNER, Money(30_000), "1020", "", "").isSuccess)
        assertTrue(repo.recordMoneyIn(MoneyInSource.LOAN, Money(40_000), "1030", "Bank", "").isSuccess)
        assertEquals(20_000L, balanceOf("4030"))
        assertEquals(30_000L, balanceOf("3010") - 150_000L)
        assertEquals(40_000L, balanceOf("2020"))
        assertEquals(40_000L, balanceOf("1030"))
        assertBooksBalance()

        // A new expense type, then an expense booked to exactly that type.
        val type = repo.createExpenseCategory("Staff Training").getOrThrow()
        assertTrue(repo.recordExpense(type.code, "Course", Money(5_000), PaymentMethod.CASH, "").isSuccess)
        assertEquals(5_000L, balanceOf(type.code))
        // "Salaries" goes to Salaries, not General.
        assertTrue(repo.recordExpense("Salaries", "Mwangi", Money(7_000), PaymentMethod.CASH, "").isSuccess)
        assertEquals(7_000L, balanceOf("6030"))
        assertEquals(0L, balanceOf("6070"))
        assertBooksBalance()

        // Count short: booked as a loss. Count over: booked to the chosen side.
        assertTrue(repo.recordCashAdjustment("1010", -1_000L, null).isSuccess)
        assertEquals(1_000L, balanceOf("6190"))
        assertTrue(repo.recordCashAdjustment("1020", 2_500L, MoneyInSource.OWNER).isSuccess)
        assertBooksBalance()

        // Account detail shows where each movement came from.
        val cash = db.accountDao().getAccountByCode("1010", bizId)!!
        val rows = repo.getAccountActivity(cash.id).getOrThrow()
        assertTrue(rows.any { it.otherAccounts.any { n -> n.startsWith("Other Income") } })
        assertEquals(cash.balanceCents, db.accountDao().getAccountById(cash.id, bizId)!!.balanceCents)
        assertEquals(rows.first().balanceAfter.cents, db.accountDao().getAccountById(cash.id, bizId)!!.balanceCents)

        // A mistaken money-in can be taken back once.
        val entry = db.journalEntryDao().observeJournalEntries(bizId).first()
            .first { it.sourceType == com.example.businessos.data.model.JournalSourceType.MONEY_IN }
        assertTrue(repo.reverseMoneyIn(entry.id).isSuccess)
        assertTrue(repo.reverseMoneyIn(entry.id).isFailure)
        assertBooksBalance()
    }

    @Test
    fun extraBankAccountsWorkForPayingReceivingAndMoving() = runBlocking {
        val equity = repo.createBankAccount("Equity", Money(80_000)).getOrThrow()
        assertEquals("1031", equity.code)
        val kcb = repo.createBankAccount("KCB", Money.ZERO).getOrThrow()
        assertEquals("1032", kcb.code)
        assertTrue(repo.createBankAccount("equity", Money.ZERO).isFailure)
        assertEquals(80_000L, balanceOf("1031"))
        assertBooksBalance()

        // Pay an expense from the new bank, then void it: the money goes back to that bank.
        val exp = repo.recordExpense("6020", "Water", Money(5_000), PaymentMethod.BANK, "", paidFromCode = "1031").getOrThrow()
        assertEquals(75_000L, balanceOf("1031"))
        assertEquals(0L, balanceOf("1030"))
        assertTrue(repo.voidExpense(exp.id, "mistake").isSuccess)
        assertEquals(80_000L, balanceOf("1031"))

        assertTrue(repo.recordMoneyIn(MoneyInSource.INCOME, Money(9_000), "1032", "", "").isSuccess)
        assertTrue(repo.recordAccountTransfer("1031", "1032", Money(10_000), null, null).isSuccess)
        assertEquals(70_000L, balanceOf("1031"))
        assertEquals(19_000L, balanceOf("1032"))
        assertBooksBalance()
    }

    @Test
    fun makingStockUsesMaterialsKeepsScrapAndCostsLabour() = runBlocking {
        val leather = repo.createItem("Leather", Money(15_000), Money(12_000), initialStock = 400_000L, unit = "sq ft", costPrice = Money(10_000)).getOrThrow()
        val sole = repo.createItem("Sole", Money(40_000), Money(35_000), costPrice = Money(30_000),
            sizes = listOf(SizeSpec("39", 30_000L), SizeSpec("44", 30_000L))).getOrThrow()
        val shoe = repo.createItem("School Shoe", Money(250_000), Money(200_000), sizes = listOf(SizeSpec("39", 0L))).getOrThrow()
        val offcuts = repo.createItem("Offcuts", Money(5_000), Money(4_000), unit = "sq ft").getOrThrow()
        assertBooksBalance()

        // A recipe: 12 sq ft of leather and one sole per pair, with a little scrap.
        assertTrue(repo.saveBom(shoe.id, 1_000L, listOf(
            BomLineSpec(leather.id, 12_000L), BomLineSpec(sole.id, 1_000L), BomLineSpec(offcuts.id, 500L, byProduct = true)
        )).isSuccess)
        assertEquals(1_000L, db.productionDao().getBomByItem(shoe.id)!!.outputQty)

        val cashBefore = balanceOf("1010")
        val stockValueBefore = balanceOf("1300")

        // Too much leather: refused, and nothing changes.
        assertTrue(repo.recordProduction(shoe.id, "44", 30_000L, listOf(MakeLine(leather.id, null, 900_000L), MakeLine(sole.id, "44", 30_000L)),
            emptyList(), emptyList(), "1010", "").isFailure)
        // A sized shoe needs a size.
        assertTrue(repo.recordProduction(shoe.id, null, 30_000L, listOf(MakeLine(leather.id, null, 360_000L), MakeLine(sole.id, "44", 30_000L)),
            emptyList(), emptyList(), "1010", "").isFailure)
        assertEquals(400_000L, scalar("SELECT stockQty FROM items WHERE id='${leather.id}'"))

        val made = repo.recordProduction(
            shoe.id, "44", 30_000L,
            used = listOf(MakeLine(leather.id, null, 360_000L), MakeLine(sole.id, "44", 30_000L)),
            scrap = listOf(MakeLine(offcuts.id, null, 10_000L, valueCents = 50_000L)),
            costs = listOf(MakeCost("Labour", Money(600_000))),
            paidFromCode = "1010", note = ""
        ).getOrThrow()

        // 3,600,000 leather + 900,000 soles + 600,000 labour - 50,000 scrap.
        assertEquals(5_050_000L, made.totalCostCents)
        assertEquals(168_333L, made.unitCostCents)
        assertEquals(40_000L, scalar("SELECT stockQty FROM items WHERE id='${leather.id}'"))
        assertEquals(0L, scalar("SELECT stockQty FROM item_sizes WHERE itemId='${sole.id}' AND label='44'"))
        assertEquals(30_000L, scalar("SELECT stockQty FROM item_sizes WHERE itemId='${shoe.id}' AND label='44'"))
        assertEquals(30_000L, scalar("SELECT stockQty FROM items WHERE id='${shoe.id}'"))
        assertEquals(10_000L, scalar("SELECT stockQty FROM items WHERE id='${offcuts.id}'"))
        assertEquals(168_333L, scalar("SELECT costPriceCents FROM items WHERE id='${shoe.id}'"))
        // Only the labour touched cash and stock value; materials just moved inside stock.
        assertEquals(cashBefore - 600_000L, balanceOf("1010"))
        assertEquals(stockValueBefore + 600_000L, balanceOf("1300"))
        assertBooksBalance()

        // The history says where it all went.
        val history = db.stockMovementDao().getByItem(leather.id)
        assertTrue(history.any { it.movementType == com.example.businessos.data.model.StockMovementType.PRODUCTION_USED && it.quantityDelta == -360_000L })
        assertEquals(1, db.stockMovementDao().getByItem(shoe.id).count { it.movementType == com.example.businessos.data.model.StockMovementType.PRODUCTION_OUTPUT })

        // Buying a second batch of hides blends the cost per sq ft (40 at 100 + 100 at 130 = 121.43).
        repo.receiveStock(leather.id, 100_000L, Money(13_000), PaymentMethod.CASH).getOrThrow()
        assertEquals(12_143L, scalar("SELECT costPriceCents FROM items WHERE id='${leather.id}'"))
        assertBooksBalance()
    }

    @Test
    fun reviewFixesHold() = runBlocking {
        val item = repo.createItem("Belt", Money(100_000), Money(80_000), initialStock = 10_000L, costPrice = Money(50_000)).getOrThrow()
        // The same name twice is refused (any capitalisation) and the first item survives.
        assertTrue(repo.createItem("belt", Money(1), Money(1)).isFailure)
        assertEquals(10_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        // A credit sale must name the customer who owes it.
        val line = SaleLineItem(item.id, "Belt", 1_000L, Money(100_000), Money(50_000))
        assertTrue(repo.recordSale(null, null, listOf(line), paymentMethod = PaymentMethod.CREDIT).isFailure)
        // A split sale, once voided, gives cash and M-Pesa back to where each came from.
        val cash0 = balanceOf("1010"); val mpesa0 = balanceOf("1020")
        val sale = repo.recordSale(
            null, null, listOf(line), paymentMethod = PaymentMethod.SPLIT,
            cashPaid = Money(30_000), mpesaPaid = Money(70_000)
        ).getOrThrow()
        assertEquals(cash0 + 30_000L, balanceOf("1010"))
        assertEquals(mpesa0 + 70_000L, balanceOf("1020"))
        repo.voidSale(sale.id, "test").getOrThrow()
        assertEquals(cash0, balanceOf("1010"))
        assertEquals(mpesa0, balanceOf("1020"))
        assertBooksBalance()
        // Huge numbers are refused instead of wrapping around.
        assertEquals(null, com.example.businessos.data.model.Qty.parse("12345678901234567890"))
    }

    @Test
    fun newBusinessOnlyHasOpeningBalances() {
        assertEquals(0L, scalar("SELECT COUNT(*) FROM items"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM customers"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM sales"))
        assertEquals(2L, scalar("SELECT COUNT(*) FROM journal_entries"))
        assertEquals(100_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1010'"))
        assertEquals(50_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1020'"))
        assertEquals(150_000L, scalar("SELECT balanceCents FROM accounts WHERE code='3010'"))
        assertBooksBalance()
    }

    @Test
    fun fractionalQuantitiesWorkForBuyingAndSelling() = runBlocking {
        val item = repo.createItem(
            "Hide", Money(10_000), Money(8_000), initialStock = 10_000L, costPrice = Money(6_000)
        ).getOrThrow()
        repo.receiveStock(item.id, 2_500L, Money(6_000), PaymentMethod.CASH).getOrThrow()
        val sale = repo.recordSale(
            null, null,
            listOf(SaleLineItem(item.id, item.name, 2_750L, Money(10_000), Money(6_000))),
            paymentMethod = PaymentMethod.CASH
        ).getOrThrow()
        assertEquals(9_750L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(27_500L, sale.totalCents)
        assertBooksBalance()
    }

    @Test
    fun saleKeepsBooksBalancedAndReducesStock() = runBlocking {
        val item = repo.createItem(
            "Shoe", Money(150_000), Money(120_000), initialStock = 10000L, costPrice = Money(90_000)
        ).getOrThrow()
        assertBooksBalance()
        val sale = repo.recordSale(
            null, null,
            listOf(SaleLineItem(item.id, item.name, 3000L, Money(150_000), Money(90_000))),
            paymentMethod = PaymentMethod.CASH
        ).getOrThrow()
        assertEquals(7000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(450_000L, sale.totalCents)
        assertBooksBalance()
    }

    @Test
    fun voidingASaleRestoresStockAndKeepsBooksBalanced() = runBlocking {
        val item = repo.createItem("Shoe", Money(150_000), Money(120_000), initialStock = 10000L).getOrThrow()
        val sale = repo.recordSale(
            null, null, listOf(SaleLineItem(item.id, item.name, 4000L, Money(150_000)))
        ).getOrThrow()
        assertTrue(repo.voidSale(sale.id, "customer returned").isSuccess)
        assertEquals(10000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        // The sale is kept (voided), never deleted.
        assertEquals(1L, scalar("SELECT COUNT(*) FROM sales WHERE id='${sale.id}'"))
        assertBooksBalance()
    }

    @Test
    fun creditSaleAndDeniPaymentKeepCustomerBalanceCorrect() = runBlocking {
        val customer = repo.createCustomer("Mama Wanjiru", "0722000111").getOrThrow()
        val item = repo.createItem("Bag", Money(100_000), Money(80_000), initialStock = 5000L).getOrThrow()
        repo.recordSale(
            customer.id, customer.name,
            listOf(SaleLineItem(item.id, item.name, 2000L, Money(100_000))),
            paymentMethod = PaymentMethod.CREDIT
        ).getOrThrow()
        assertEquals(200_000L, scalar("SELECT balanceCents FROM customers WHERE id='${customer.id}'"))
        repo.recordDeniPayment(customer.id, Money(50_000)).getOrThrow()
        assertEquals(150_000L, scalar("SELECT balanceCents FROM customers WHERE id='${customer.id}'"))
        assertBooksBalance()
    }

    @Test
    fun cannotSellMoreThanInStock() = runBlocking {
        // Owners may oversell by default; turn that off to test the stock guard.
        val userId = auth.session.value!!.userId
        val member = db.businessMemberDao().getMember(bizId, userId)!!
        db.businessMemberDao().insertMember(member.copy(canSellNegativeStock = false))
        val item = repo.createItem("Hat", Money(50_000), Money(40_000), initialStock = 2000L).getOrThrow()
        val result = repo.recordSale(
            null, null, listOf(SaleLineItem(item.id, item.name, 5000L, Money(50_000)))
        )
        assertTrue(result.isFailure)
        assertEquals(2000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertBooksBalance()
    }

    @Test
    fun deletingBusinessNeedsOwnerAndExactName() = runBlocking {
        assertTrue(auth.deleteBusiness(bizId, "wrong name").isFailure)
        assertEquals(1L, scalar("SELECT COUNT(*) FROM businesses"))
        assertTrue(auth.deleteBusiness(bizId, "Test Shop").isSuccess)
        assertEquals(0L, scalar("SELECT COUNT(*) FROM businesses"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM accounts"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM journal_entries"))
    }

    @Test
    fun sameCustomerPhoneIsNotAddedTwice() = runBlocking {
        assertTrue(repo.createCustomer("Mama Wanjiru", "0722000111").isSuccess)
        assertTrue(repo.createCustomer("Another", "+254 722 000 111").isFailure)
        assertEquals(1L, scalar("SELECT COUNT(*) FROM customers"))
        assertEquals("+254722000111", db.openHelper.readableDatabase.query("SELECT phone FROM customers").use { it.moveToFirst(); it.getString(0) })
    }

    @Test
    fun buyingStockOnCreditOwesTheSupplierAndKeepsBooksBalanced() = runBlocking {
        val item = repo.createItem("Shoe", Money(150_000), Money(120_000), initialStock = 2000L, costPrice = Money(90_000)).getOrThrow()
        assertBooksBalance()
        // Credit needs a named supplier, so the debt can be paid off later.
        assertTrue(repo.receiveStock(item.id, 10_000, Money(95_000), PaymentMethod.CREDIT).isFailure)
        repo.receiveStock(item.id, 10_000, Money(95_000), PaymentMethod.CREDIT, newSupplierName = "Leather Co").getOrThrow()
        assertEquals(950_000L, scalar("SELECT balanceCents FROM suppliers WHERE name='Leather Co'"))
        assertEquals(12000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(950_000L, scalar("SELECT balanceCents FROM accounts WHERE code='2010'"))
        assertBooksBalance()
        repo.receiveStock(item.id, 5_000, Money(95_000), PaymentMethod.CASH).getOrThrow()
        assertEquals(100_000L - 475_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1010'"))
        assertBooksBalance()
        assertTrue(repo.receiveStock(item.id, 0, Money(1)).isFailure)
    }

    @Test
    fun customerPaymentGetsAReceiptNumber() = runBlocking {
        val c = repo.createCustomer("Mama Wanjiru", "0722000111", initialCredit = Money(100_000)).getOrThrow()
        repo.recordDeniPayment(c.id, Money(40_000)).getOrThrow()
        assertEquals(1L, scalar("SELECT COUNT(*) FROM payments"))
        assertEquals(40_000L, scalar("SELECT amountCents FROM payments"))
        assertTrue(repo.recordDeniPayment(c.id, Money.ZERO).isFailure)
        assertBooksBalance()
    }

    @Test
    fun twoCompaniesNeverShareData() = runBlocking {
        // Company A (the one from setUp) gets an item, a customer and a sale.
        val itemA = repo.createItem("Hide", Money(100_000), Money(80_000), initialStock = 5000L).getOrThrow()
        repo.createCustomer("Mama A", "0722000111").getOrThrow()
        repo.recordSale(null, null, listOf(SaleLineItem(itemA.id, itemA.name, 1000L, Money(100_000)))).getOrThrow()

        // Company B is created next, as a garage, with its own opening cash.
        val b = auth.createBusiness("Garage B", isShopEnabled = false, isGarageEnabled = true, openingCash = Money(25_000)).getOrThrow()
        fun countFor(table: String, biz: String) =
            scalar("SELECT COUNT(*) FROM $table WHERE businessId='$biz'")
        assertEquals(0L, countFor("items", b.id))
        assertEquals(0L, countFor("customers", b.id))
        assertEquals(0L, countFor("sales", b.id))
        assertEquals(25_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1010' AND businessId='${b.id}'"))
        // A's cash is untouched by B's setup.
        assertEquals(100_000L + 100_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1010' AND businessId='$bizId'"))
        // The same phone number can be a customer in both companies.
        assertTrue(repo.createCustomer("Mama B", "0722000111").isSuccess)
        assertEquals(1L, countFor("customers", b.id))
        assertEquals(1L, countFor("customers", bizId))
        assertBooksBalance()
    }

    @Test
    fun payingASupplierReducesWhatIsOwed() = runBlocking {
        val item = repo.createItem("Sole", Money(5_000), Money(4_000), unit = "pairs").getOrThrow()
        repo.receiveStock(item.id, 10_000, Money(3_000), PaymentMethod.CREDIT, newSupplierName = "Sole Dealer").getOrThrow()
        val supplierId = db.openHelper.readableDatabase.query("SELECT id FROM suppliers WHERE name='Sole Dealer'").use { c -> c.moveToFirst(); c.getString(0) }
        assertEquals(30_000L, scalar("SELECT balanceCents FROM suppliers WHERE id='$supplierId'"))
        assertTrue(repo.paySupplier(supplierId, Money(40_000), "1010").isFailure)
        repo.paySupplier(supplierId, Money(10_000), "1020").getOrThrow()
        assertEquals(20_000L, scalar("SELECT balanceCents FROM suppliers WHERE id='$supplierId'"))
        assertEquals(20_000L, scalar("SELECT balanceCents FROM accounts WHERE code='2010'"))
        assertEquals(50_000L - 10_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1020'"))
        assertBooksBalance()
    }

    @Test
    fun layawayMoneyIsHeldThenBecomesASale() = runBlocking {
        val before = scalar("SELECT balanceCents FROM accounts WHERE code='1010'")
        val lay = repo.createLayaway("Mary", "0711111111", "Boots", Money(100_000), Money(30_000), System.currentTimeMillis() + 1000).getOrThrow()
        assertEquals(before + 30_000L, scalar("SELECT balanceCents FROM accounts WHERE code='1010'"))
        assertEquals(30_000L, scalar("SELECT balanceCents FROM accounts WHERE code='2040'"))
        assertBooksBalance()
        assertTrue(repo.recordLayawayPayment(lay.id, Money(80_000), PaymentMethod.CASH).isFailure)
        repo.recordLayawayPayment(lay.id, Money(70_000), PaymentMethod.MPESA).getOrThrow()
        assertEquals(0L, scalar("SELECT balanceCents FROM accounts WHERE code='2040'"))
        assertEquals(100_000L, scalar("SELECT balanceCents FROM accounts WHERE code='4010'"))
        assertBooksBalance()
    }

    @Test
    fun garageInvoiceBillsPartsAndMovesTheirCostOutOfStock() = runBlocking {
        val part = repo.createItem("Oil filter", Money(3_000), Money(2_500), initialStock = 5_000L, costPrice = Money(2_000)).getOrThrow()
        val job = repo.createJobCard("KDA 123A", "Toyota", "Axio", "Joe", "0722222222", "Service", laborCost = Money(10_000)).getOrThrow()
        repo.updateJobParts(job.id, listOf(com.example.businessos.data.model.PartItem(itemId = part.id, name = "Oil filter", unitPrice = Money(3_000), costPrice = Money(2_000), quantity = 2_000L))).getOrThrow()
        assertEquals(3_000L, scalar("SELECT stockQty FROM items WHERE id='${part.id}'"))
        repeat(6) { repo.advanceJobStage(job.id, null).getOrThrow() }
        // Labour 100.00 plus 2 filters at 30.00 each.
        assertEquals(16_000L, scalar("SELECT totalAmountCents FROM invoices"))
        assertEquals(2L, scalar("SELECT COUNT(*) FROM invoice_items"))
        assertEquals(4_000L, scalar("SELECT COALESCE(SUM(l.debitCents),0) FROM journal_lines l JOIN accounts a ON a.id=l.accountId WHERE a.code='5010'"))
        assertBooksBalance()
    }

    @Test
    fun everyKindOfEntryLeavesTheBooksCheckClean() = runBlocking {
        val shoe = repo.createItem("Shoe", Money(150_000), Money(120_000), initialStock = 10_000L, costPrice = Money(90_000)).getOrThrow()
        repo.receiveStock(shoe.id, 5_000L, Money(90_000), PaymentMethod.CASH).getOrThrow()
        repo.receiveStock(shoe.id, 5_000L, Money(90_000), PaymentMethod.CREDIT, newSupplierName = "Maker").getOrThrow()
        val sale = repo.recordSale(null, null, listOf(SaleLineItem(shoe.id, shoe.name, 2_000L, Money(150_000), Money(90_000))), paymentMethod = PaymentMethod.CASH).getOrThrow()
        repo.voidSale(sale.id, "wrong").getOrThrow()
        repo.recordSale(null, null, listOf(SaleLineItem(shoe.id, shoe.name, 1_000L, Money(150_000), Money(90_000))), paymentMethod = PaymentMethod.MPESA).getOrThrow()
        repo.updateStockItemCount(shoe.id, 18_000L, "counted").getOrThrow()
        repo.updateStockItemCount(shoe.id, 19_000L, "found one").getOrThrow()
        repo.recordExpense("6010", "Rent", Money(20_000)).getOrThrow()
        repo.recordExpense("6020", "Power bill", Money(7_000), PaymentMethod.CREDIT, paidFromCode = "2010", newSupplierName = "KPLC").getOrThrow()
        val supplierId = db.openHelper.readableDatabase.query("SELECT id FROM suppliers WHERE name='KPLC'").use { c -> c.moveToFirst(); c.getString(0) }
        assertEquals(7_000L, scalar("SELECT balanceCents FROM suppliers WHERE id='$supplierId'"))
        repo.paySupplier(supplierId, Money(7_000), "1010").getOrThrow()
        val lay = repo.createLayaway("Ann", "0733333333", "Boots", Money(50_000), Money(10_000), System.currentTimeMillis() + 1000).getOrThrow()
        repo.recordLayawayPayment(lay.id, Money(40_000), PaymentMethod.CASH).getOrThrow()
        val part = repo.createItem("Plug", Money(3_000), Money(2_500), initialStock = 5_000L, costPrice = Money(2_000)).getOrThrow()
        val job = repo.createJobCard("KDB 1B", "Honda", "Fit", "Sam", "0744444444", "Service", laborCost = Money(5_000)).getOrThrow()
        repo.updateJobParts(job.id, listOf(com.example.businessos.data.model.PartItem(itemId = part.id, name = "Plug", unitPrice = Money(3_000), quantity = 2_000L))).getOrThrow()
        repo.updateJobParts(job.id, emptyList()).getOrThrow()
        repo.updateJobParts(job.id, listOf(com.example.businessos.data.model.PartItem(itemId = part.id, name = "Plug", unitPrice = Money(3_000), quantity = 1_000L))).getOrThrow()
        repeat(6) { repo.advanceJobStage(job.id, null).getOrThrow() }
        assertBooksBalance()
        val table = com.example.businessos.ui.reports.ReportEngine(db) { bizId }.booksCheck(bizId)
        val bad = table.rows.filter { it[3] == "DIFFERS" }
        assertTrue("Books check found: $bad", bad.isEmpty())
        // The shelf count of the plug is 4, costed at the stock cost even though none was typed.
        assertEquals(4_000L, scalar("SELECT stockQty FROM items WHERE id='${part.id}'"))
    }

    @Test
    fun customerRelationsKeepDetailsFollowUpsAndHistory() = runBlocking {
        val jane = repo.createCustomer("Jane Wanjiku", "0712345678").getOrThrow()
        repo.createCustomer("Peter", "0722000111").getOrThrow()
        assertTrue(repo.saveCustomerProfile(jane.id, "Jane Wanjiku", "0722000111", "", "", "", "", "", "", "", "", "").isFailure) // phone taken
        assertTrue(repo.saveCustomerProfile(jane.id, "Jane Wanjiku", "0712345678", "", "", "", "", "", "", "", "13-45", "").isFailure) // bad birthday
        repo.saveCustomerProfile(jane.id, "Jane Wanjiku", "0712345678", "0733000222", "j@x.com", "jane.w", "@janeshoes", "", "Kariakor", "school, wholesale", "03-27", "Buys in bulk").getOrThrow()
        repo.addCustomerNote(jane.id, "FOLLOW_UP", "Call about school order", System.currentTimeMillis() - 1000).getOrThrow()
        assertTrue(repo.addCustomerNote(jane.id, "NOTE", "  ").isFailure)
        val shoe = repo.createItem("Shoe", Money(150_000), Money(120_000), initialStock = 10_000L, costPrice = Money(90_000)).getOrThrow()
        repo.recordSale(jane.id, jane.name, listOf(SaleLineItem(shoe.id, shoe.name, 2_000L, Money(150_000), Money(90_000))), paymentMethod = PaymentMethod.CASH).getOrThrow()
        val row = repo.crmEngine().overview().first { it.id == jane.id }
        assertEquals(300_000L, row.spentCents)
        assertEquals(1, row.visits)
        assertEquals(1, row.dueFollowUps)
        assertEquals("03-27", row.birthday)
        assertEquals(1, repo.crmEngine().history(jane.id).size)
        val saved = repo.observeCustomers().first().first { it.id == jane.id }
        assertEquals("+254733000222", saved.whatsapp)
        assertEquals("@janeshoes", saved.instagram)
    }

    private val now get() = System.currentTimeMillis()

    @Test
    fun aVoidedSaleLeavesMoneyInAndOut() = runBlocking {
        val item = repo.createItem("Soap", Money(100), Money(100), costPrice = Money(50), initialStock = 10_000L).getOrThrow()
        val from = now - 60_000
        val before = repo.cashbookTotals(from, now + 60_000).getOrThrow()
        val sale = repo.recordSale(null, null, listOf(SaleLineItem(item.id, "Soap", 2_000L, Money(100), Money(50)))).getOrThrow()
        repo.voidSale(sale.id, "mistake").getOrThrow()
        assertEquals(before, repo.cashbookTotals(from, now + 60_000).getOrThrow())
        assertBooksBalance()
    }

    @Test
    fun payingOffClearsTheDueDateAndInvoicesRespectTheLimit() = runBlocking {
        val item = repo.createItem("Soap", Money(100), Money(100), costPrice = Money(50), initialStock = 10_000L).getOrThrow()
        val cust = repo.createCustomer("Asha", "0722000000", terms = com.example.businessos.data.model.PartyTerms(creditDays = 7, creditLimit = Money(500))).getOrThrow()
        fun sell() = runBlocking {
            repo.recordSale(cust.id, "Asha", listOf(SaleLineItem(item.id, "Soap", 2_000L, Money(100), Money(50))), paymentMethod = PaymentMethod.CREDIT).getOrThrow()
        }
        fun due() = runBlocking { db.customerDao().getCustomerById(cust.id, bizId)!!.dueDate }
        sell()
        assertTrue(due()!! > now)
        repo.recordDeniPayment(cust.id, Money(200)).getOrThrow()
        assertEquals(null, due())
        sell()
        assertTrue(due()!! > now)
        val tooBig = repo.createInvoice(cust.id, "Asha", "0722000000", listOf(com.example.businessos.data.model.InvoiceLineItem(description = "Goods", qty = 1, unitPrice = Money(400))))
        assertTrue(tooBig.isFailure)
        assertEquals(200L, db.customerDao().getCustomerById(cust.id, bizId)!!.balanceCents)
        assertBooksBalance()
    }

    @Test
    fun aWrongPurchaseCanBeUndone() = runBlocking {
        val item = repo.createItem("Soap", Money(100), Money(100), costPrice = Money(50), initialStock = 10_000L).getOrThrow()
        repo.receiveStock(item.id, 5_000L, Money(80), PaymentMethod.CREDIT, newSupplierName = "Magyka").getOrThrow()
        fun entryId() = db.openHelper.readableDatabase.query("SELECT id FROM journal_entries WHERE sourceType='PURCHASE_BILL' AND isReversed=0")
            .use { c -> c.moveToFirst(); c.getString(0) }
        val id = entryId()
        repo.voidPurchase(id).getOrThrow()
        assertEquals(10_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertEquals(50L, scalar("SELECT costPriceCents FROM items WHERE id='${item.id}'"))
        assertEquals(0L, scalar("SELECT balanceCents FROM suppliers"))
        assertTrue(repo.voidPurchase(id).isFailure)
        val supplier = db.supplierDao().getSuppliers(bizId).single()
        assertEquals(0L, repo.getSupplierStatement(supplier.id).getOrThrow().sumOf { it.amountCents })
        assertBooksBalance()

        // Once some of it is sold, undoing is refused and nothing moves.
        repo.receiveStock(item.id, 5_000L, Money(80), PaymentMethod.CASH).getOrThrow()
        repo.recordSale(null, null, listOf(SaleLineItem(item.id, "Soap", 12_000L, Money(100), Money(60)))).getOrThrow()
        assertTrue(repo.voidPurchase(entryId()).isFailure)
        assertEquals(3_000L, scalar("SELECT stockQty FROM items WHERE id='${item.id}'"))
        assertBooksBalance()
    }
}
