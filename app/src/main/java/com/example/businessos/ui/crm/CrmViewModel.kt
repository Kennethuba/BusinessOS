package com.example.businessos.ui.crm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.businessos.data.local.entity.CustomerEntity
import com.example.businessos.data.local.entity.CustomerNoteEntity
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.repository.BusinessOsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CrmViewModel(
    private val authRepository: AuthRepository,
    private val repository: BusinessOsRepository
) : ViewModel() {

    val customers: StateFlow<List<CustomerEntity>> = repository.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rows = MutableStateFlow<List<CrmRow>>(emptyList())
    val rows: StateFlow<List<CrmRow>> = _rows

    private val _businessName = MutableStateFlow("")
    val businessName: StateFlow<String> = _businessName

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        refresh()
        viewModelScope.launch { _businessName.value = runCatching { repository.businessName() }.getOrDefault("") }
        viewModelScope.launch { repository.observeCustomers().collect { refresh() } }
    }

    fun clearError() { _error.value = null }

    fun refresh() {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { runCatching { repository.crmEngine().overview() }.getOrNull() }
            if (fresh != null) _rows.value = fresh
        }
    }

    suspend fun history(customerId: String): List<CrmHistoryLine> =
        withContext(Dispatchers.IO) { runCatching { repository.crmEngine().history(customerId) }.getOrDefault(emptyList()) }

    fun notes(customerId: String): Flow<List<CustomerNoteEntity>> = repository.observeCustomerNotes(customerId)

    fun addCustomer(name: String, phone: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            repository.createCustomer(name, phone).onSuccess { refresh(); onDone() }.onFailure { _error.value = it.message }
        }
    }

    fun saveProfile(
        id: String, name: String, phone: String, whatsapp: String, email: String, facebook: String,
        instagram: String, tiktok: String, town: String, tags: String, birthday: String, notes: String, onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _error.value = null
            repository.saveCustomerProfile(id, name, phone, whatsapp, email, facebook, instagram, tiktok, town, tags, birthday, notes)
                .onSuccess { refresh(); onDone() }.onFailure { _error.value = it.message }
        }
    }

    fun updateTerms(customerId: String, terms: com.example.businessos.data.model.PartyTerms) {
        viewModelScope.launch {
            _error.value = null
            repository.updateCustomerTerms(customerId, terms).onSuccess { refresh() }.onFailure { _error.value = it.message }
        }
    }

    fun addNote(customerId: String, kind: String, text: String, dueAt: Long?, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _error.value = null
            repository.addCustomerNote(customerId, kind, text, dueAt).onSuccess { refresh(); onDone() }.onFailure { _error.value = it.message }
        }
    }

    fun setDone(noteId: String, done: Boolean) {
        viewModelScope.launch { repository.setFollowUpDone(noteId, done).onSuccess { refresh() } }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { repository.deleteCustomerNote(noteId).onSuccess { refresh() } }
    }
}
