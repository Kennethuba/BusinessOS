package com.example.businessos.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.businessos.data.local.entity.AppointmentEntity
import com.example.businessos.data.local.entity.CustomerEntity
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PartyTerms
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.model.Role
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.repository.BusinessOsRepository
import com.example.businessos.util.Periods
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModel(
    private val authRepository: AuthRepository,
    val repository: BusinessOsRepository
) : ViewModel() {

    private val practice = repository.practice()
    val session = authRepository.session

    private fun <T> kotlinx.coroutines.flow.Flow<T>.held(empty: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), empty)

    val appointments: StateFlow<List<AppointmentEntity>> = authRepository.session.map { it?.activeBusinessId }.distinctUntilChanged()
        .flatMapLatest { if (it == null) flowOf(emptyList()) else practice.observe(it) }.held(emptyList())
    val clients = repository.observeCustomers().held(emptyList())
    val invoices = repository.observeInvoices().held(emptyList())
    val expenses = repository.observeExpenses().held(emptyList())

    /** Money that came in today, from the books. */
    val receivedToday: StateFlow<Money> = combine(invoices, clients, expenses, repository.observeJournalEntries()) { _, _, _, _ -> Unit }
        .mapLatest { repository.cashbookTotals(Periods.start("today"), Periods.end("today")).getOrNull()?.moneyIn ?: Money.ZERO }
        .held(Money.ZERO)

    val message = MutableStateFlow<String?>(null)

    private val canWrite get() = session.value?.activeRole?.let { it != Role.VIEWER } == true

    private fun <T> act(done: (T) -> Unit = {}, block: suspend () -> Result<T>) {
        if (!canWrite) {
            message.value = "Your role can look but not change anything"
            return
        }
        viewModelScope.launch {
            block().onSuccess(done).onFailure { message.value = it.message ?: "Could not save" }
        }
    }

    fun book(clientId: String, start: Long, end: Long, online: Boolean, fee: Money, received: Money, method: PaymentMethod, done: (AppointmentEntity) -> Unit) =
        act(done) { practice.book(clientId, start, end, online, fee, received, method) }

    fun block(title: String, start: Long, end: Long, done: () -> Unit) = act<Unit>({ done() }) { practice.block(title, start, end) }
    fun unblock(id: String) = act<Unit> { runCatching { practice.unblock(id) } }
    fun invoice(id: String, done: () -> Unit) = act<Unit>({ done() }) { practice.invoice(id) }
    fun cancel(id: String, done: () -> Unit) = act<Unit>({ done() }) { practice.cancel(id) }
    fun postpone(id: String, start: Long?, end: Long?, done: () -> Unit) = act<Unit>({ done() }) { practice.postpone(id, start, end) }
    fun receive(clientId: String, amount: Money, method: PaymentMethod, done: () -> Unit) = act<Unit>({ done() }) { practice.receive(clientId, amount, method) }
    fun keepAsFee(clientId: String, amount: Money, done: () -> Unit) = act<Unit>({ done() }) { practice.keepAsFee(clientId, amount) }
    fun refund(clientId: String, amount: Money, method: PaymentMethod, done: () -> Unit) = act<Unit>({ done() }) { practice.refund(clientId, amount, method) }

    fun addClient(name: String, phone: String, email: String, done: (CustomerEntity) -> Unit) =
        act(done) { repository.createCustomer(name, phone, terms = PartyTerms(email = email.trim())) }

    fun addNote(clientId: String, text: String, done: () -> Unit) = act<Unit>({ done() }) { repository.addCustomerNote(clientId, "NOTE", text) }

    suspend fun creditOf(clientId: String) = practice.creditOf(clientId)
    suspend fun isFirstSession(clientId: String) = practice.isFirstSession(clientId)
}
