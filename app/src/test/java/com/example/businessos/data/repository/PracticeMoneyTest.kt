package com.example.businessos.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.practice.PracticeRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A counselling practice: booking rules, invoicing, advance payments, refunds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PracticeMoneyTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: BusinessOsRepository
    private lateinit var practice: PracticeRepository
    private lateinit var bizId: String
    private lateinit var client: String

    private val hour = 3_600_000L
    private val start = 1_800_000_000_000L
    private val fee = Money(300_000)

    @Before
    fun setUp() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val auth = AuthRepository(db, db.userDao(), db.businessDao(), db.businessMemberDao())
        assertTrue(auth.signup("Owner", "0712345678", "123456").isSuccess)
        assertTrue(auth.login("0712345678", "123456").isSuccess)
        bizId = auth.createBusiness("Practice", isShopEnabled = false, isPracticeEnabled = true).getOrThrow().id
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
        practice = repo.practice()
        client = repo.createCustomer("Client A", "0722000000").getOrThrow().id
    }

    @After
    fun tearDown() = db.close()

    private fun scalar(sql: String): Long =
        db.openHelper.readableDatabase.query(sql).use { c -> c.moveToFirst(); c.getLong(0) }

    private fun balance() = scalar("SELECT balanceCents FROM customers WHERE id='$client'")
    private fun account(code: String) = scalar("SELECT balanceCents FROM accounts WHERE code='$code' AND businessId='$bizId'")
    private fun unpaid() = scalar("SELECT COALESCE(SUM(balanceDueCents),0) FROM invoices")

    private fun assertBooksBalance() = assertEquals(
        0L,
        scalar(
            "SELECT COUNT(*) FROM journal_entries e WHERE (SELECT COALESCE(SUM(debitCents),0) FROM journal_lines l WHERE l.entryId=e.id) " +
                "!= (SELECT COALESCE(SUM(creditCents),0) FROM journal_lines l WHERE l.entryId=e.id)"
        )
    )

    private suspend fun book(at: Long, received: Money = Money.ZERO) =
        practice.book(client, at, at + hour, false, fee, received, PaymentMethod.MPESA)

    @Test
    fun firstSessionIsPaidBeforeBookingAndTheAdvanceSettlesItsInvoice() = runBlocking {
        assertTrue(book(start).isFailure)
        val first = book(start, fee).getOrThrow()
        assertEquals(-fee.cents, balance())
        practice.invoice(first.id).getOrThrow()
        assertEquals(0L, balance())
        assertEquals(0L, unpaid())
        assertTrue(practice.invoice(first.id).isFailure)
        // Later sessions need no payment first; the money settles the invoice when it comes.
        val second = book(start + 24 * hour).getOrThrow()
        practice.invoice(second.id).getOrThrow()
        assertEquals(fee.cents, unpaid())
        practice.receive(client, Money(100_000), PaymentMethod.CASH).getOrThrow()
        assertEquals(fee.cents - 100_000, unpaid())
        assertEquals(fee.cents - 100_000, balance())
        assertBooksBalance()
    }

    @Test
    fun takenTimesAreRefusedAndPostponingMovesTheSession() = runBlocking {
        val a = book(start, fee).getOrThrow()
        assertTrue(practice.block("Personal time", start + hour / 2, start + 2 * hour).isFailure)
        practice.block("Court", start + 2 * hour, start + 3 * hour).getOrThrow()
        assertTrue(practice.postpone(a.id, start + 2 * hour, start + 3 * hour).isFailure)
        practice.postpone(a.id, null, null).getOrThrow()
        practice.postpone(a.id, start + 5 * hour, start + 6 * hour).getOrThrow()
        assertEquals(1L, scalar("SELECT COUNT(*) FROM appointments WHERE status='BOOKED' AND isBlock=0"))
        assertEquals(1L, scalar("SELECT COUNT(*) FROM appointments WHERE status='POSTPONED'"))
    }

    @Test
    fun cancelledAdvanceCanBeRefundedOrKeptAsAFee() = runBlocking {
        val mpesa = account("1020")
        val a = book(start, fee).getOrThrow()
        practice.cancel(a.id).getOrThrow()
        practice.refund(client, Money(100_000), PaymentMethod.MPESA).getOrThrow()
        assertEquals(-200_000L, balance())
        assertEquals(mpesa + 200_000, account("1020"))
        assertTrue(practice.keepAsFee(client, fee).isFailure)
        practice.keepAsFee(client, Money(200_000)).getOrThrow()
        assertEquals(0L, balance())
        assertEquals(0L, account("1200"))
        assertBooksBalance()
    }
}
