package com.example.businessos.data.practice

import androidx.room.withTransaction
import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.local.entity.AppointmentEntity
import com.example.businessos.data.model.InvoiceLineItem
import com.example.businessos.data.model.InvoiceStatus
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.repository.BusinessOsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** The diary of a counselling practice, and how each session turns into money. */
class PracticeRepository(private val database: AppDatabase, private val repo: BusinessOsRepository) {

    private val dao get() = database.appointmentDao()
    private val biz get() = repo.getActiveBusinessId()

    fun observe(businessId: String) = dao.observe(businessId)
    suspend fun upcoming() = dao.upcoming(biz, System.currentTimeMillis())

    private fun when_(at: Long) = SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault()).format(Date(at))

    private suspend fun requireFree(start: Long, end: Long, except: String = "") {
        require(end > start) { "The end time must be after the start time" }
        dao.clash(biz, start, end, except)?.let { throw IllegalStateException("That time is taken: ${it.title}, ${when_(it.startAt)}") }
    }

    /** What the client has paid that no session has used yet. */
    suspend fun creditOf(customerId: String): Money =
        Money(maxOf(0L, -(database.customerDao().getCustomerById(customerId, biz)?.balanceCents ?: 0L)))

    suspend fun isFirstSession(customerId: String): Boolean = dao.countLive(biz, customerId, "") == 0

    /** Books a session. A client's first one must be paid for before it goes in the diary. */
    suspend fun book(
        customerId: String, start: Long, end: Long, online: Boolean, fee: Money,
        received: Money = Money.ZERO, method: PaymentMethod = PaymentMethod.MPESA
    ): Result<AppointmentEntity> = runCatching {
        require(fee >= Money.ZERO && received >= Money.ZERO) { "Amounts cannot be negative" }
        database.withTransaction {
            val client = database.customerDao().getCustomerById(customerId, biz) ?: throw IllegalArgumentException("Choose the client")
            requireFree(start, end)
            if (isFirstSession(customerId) && creditOf(customerId) + received < fee) {
                throw IllegalStateException("A first session is paid before booking. Enter the ${(fee - creditOf(customerId)).formatted} received.")
            }
            if (received > Money.ZERO) receive(customerId, received, method).getOrThrow()
            AppointmentEntity(
                id = UUID.randomUUID().toString(), businessId = biz, customerId = customerId, title = client.name,
                startAt = start, endAt = end, isOnline = online, feeCents = fee.cents
            ).also { dao.save(it) }
        }
    }

    suspend fun block(title: String, start: Long, end: Long): Result<Unit> = runCatching {
        database.withTransaction {
            requireFree(start, end)
            dao.save(AppointmentEntity(UUID.randomUUID().toString(), biz, null, title.trim().ifBlank { "Personal time" }, start, end, isBlock = true))
        }
    }

    suspend fun unblock(id: String) = dao.deleteBlock(id, biz)

    private suspend fun session(id: String, vararg allowed: String): AppointmentEntity {
        val a = dao.get(id, biz) ?: throw IllegalArgumentException("Session not found")
        check(!a.isBlock && a.status in allowed) { "This session has already been dealt with" }
        return a
    }

    /** Raises the invoice for a session and uses up anything the client already paid. */
    suspend fun invoice(id: String): Result<Unit> = runCatching {
        database.withTransaction {
            val a = session(id, "BOOKED")
            val client = database.customerDao().getCustomerById(a.customerId!!, biz) ?: throw IllegalArgumentException("Client not found")
            var invoiceId: String? = null
            if (a.feeCents > 0) invoiceId = charge(client.id, "Session, ${when_(a.startAt)}", Money(a.feeCents))
            dao.save(a.copy(status = "INVOICED", invoiceId = invoiceId))
        }
    }

    private suspend fun charge(customerId: String, description: String, amount: Money): String {
        val client = database.customerDao().getCustomerById(customerId, biz) ?: throw IllegalArgumentException("Client not found")
        val credit = creditOf(customerId).cents
        val inv = repo.createInvoice(client.id, client.name, client.phone, listOf(InvoiceLineItem(description = description, unitPrice = amount))).getOrThrow()
        val used = minOf(credit, amount.cents)
        if (used > 0) {
            database.invoiceDao().recordInvoicePayment(inv.id, biz, used, if (used == amount.cents) InvoiceStatus.PAID else InvoiceStatus.PARTIALLY_PAID)
        }
        return inv.id
    }

    suspend fun cancel(id: String): Result<Unit> = runCatching {
        database.withTransaction { dao.save(session(id, "BOOKED", "WAITING").copy(status = "CANCELLED")) }
    }

    /** Moves a session. With no [start] it waits on the reschedule list. */
    suspend fun postpone(id: String, start: Long?, end: Long?): Result<Unit> = runCatching {
        database.withTransaction {
            val a = session(id, "BOOKED", "WAITING")
            if (start == null || end == null) {
                dao.save(a.copy(status = "WAITING"))
            } else {
                requireFree(start, end, a.id)
                dao.save(a.copy(status = "POSTPONED"))
                dao.save(a.copy(id = UUID.randomUUID().toString(), startAt = start, endAt = end, status = "BOOKED", createdAt = System.currentTimeMillis()))
            }
        }
    }

    /** Money received from a client. It settles their oldest unpaid invoices first; any extra is held for later. */
    suspend fun receive(customerId: String, amount: Money, method: PaymentMethod): Result<Unit> = runCatching {
        database.withTransaction {
            repo.recordDeniPayment(customerId, amount, method).getOrThrow()
            var left = amount.cents
            val open = ArrayList<Pair<String, Long>>()
            database.openHelper.readableDatabase.query(
                "SELECT id, balanceDueCents FROM invoices WHERE businessId=? AND customerId=? AND balanceDueCents>0 AND status!='VOIDED' ORDER BY issueDate",
                arrayOf<Any?>(biz, customerId)
            ).use { c -> while (c.moveToNext()) open.add(c.getString(0) to c.getLong(1)) }
            for ((invoiceId, due) in open) {
                if (left <= 0) break
                val part = minOf(left, due)
                database.invoiceDao().recordInvoicePayment(invoiceId, biz, part, if (part == due) InvoiceStatus.PAID else InvoiceStatus.PARTIALLY_PAID)
                left -= part
            }
        }
    }

    /** Keeps some of a client's unused money as a late cancellation fee. */
    suspend fun keepAsFee(customerId: String, amount: Money): Result<Unit> = runCatching {
        database.withTransaction {
            require(amount > Money.ZERO && amount <= creditOf(customerId)) { "That is more than the client has paid in advance" }
            charge(customerId, "Cancellation fee", amount)
            Unit
        }
    }

    suspend fun refund(customerId: String, amount: Money, method: PaymentMethod): Result<Unit> = runCatching {
        database.withTransaction {
            require(amount > Money.ZERO && amount <= creditOf(customerId)) { "That is more than the client has paid in advance" }
            repo.refundClient(customerId, amount, method).getOrThrow()
        }
    }
}
