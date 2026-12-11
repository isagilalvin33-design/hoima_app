package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AuthorityConfig
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.HandoverReceiverRole
import com.example.data.model.InvoiceEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.OfficerProfile
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSyncStatus
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import com.example.data.repository.DirectPaymentOutcome
import com.example.data.repository.QrLookupResult
import com.example.data.repository.TaxCollectionRepository
import com.example.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardSummary(
    val todayCollectedCents: Long = 0L,
    val todayPaymentsCount: Int = 0,
    val todayPendingHandoverCents: Long = 0L,
    val todayPendingHandoverCount: Int = 0,
    val outstandingInvoicesCount: Int = 0,
    val outstandingBalanceCents: Long = 0L,
    val overdueInvoicesCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val recentPayments: List<PaymentEntity> = emptyList(),
    val priorityInvoices: List<InvoiceEntity> = emptyList()
)

data class TaxpayerBalanceSummary(
    val totalBilledCents: Long = 0L,
    val totalPaidCents: Long = 0L,
    val outstandingCents: Long = 0L,
    val overdueCount: Int = 0
)

class FieldCollectionViewModel(
    private val repository: TaxCollectionRepository,
    val officer: OfficerProfile
) : ViewModel() {

    val authorityConfig: AuthorityConfig = repository.authorityConfig

    val taxTypes: StateFlow<List<TaxTypeEntity>> = repository.observeAuthorizedTaxTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val taxpayersState: StateFlow<UiState<List<TaxpayerEntity>>> = repository.observeTaxpayers(officer)
        .map<List<TaxpayerEntity>, UiState<List<TaxpayerEntity>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Unable to load taxpayers.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val invoicesState: StateFlow<UiState<List<InvoiceEntity>>> = repository.observeInvoices(officer)
        .map<List<InvoiceEntity>, UiState<List<InvoiceEntity>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Unable to load invoices.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val paymentsState: StateFlow<UiState<List<PaymentEntity>>> = repository.observePayments(officer)
        .map<List<PaymentEntity>, UiState<List<PaymentEntity>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Unable to load receipts.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(officer)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val handoversState: StateFlow<UiState<List<CollectionHandoverEntity>>> = repository.observeHandovers(officer)
        .map<List<CollectionHandoverEntity>, UiState<List<CollectionHandoverEntity>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Unable to load handover history.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dashboardState: StateFlow<UiState<DashboardSummary>> = combine(
        repository.observeInvoices(officer),
        repository.observePayments(officer),
        repository.observePendingSyncCount(officer)
    ) { invoices, payments, pendingCount ->
        val todayPayments = payments.filter { Formatters.isSameLocalDay(it.collectedAtMillis) }
        val todayCollected = todayPayments.sumOf { it.amountCents }
        val pendingHandoverPayments = todayPayments.filter {
            it.officerId == officer.id && it.handoverId == null
        }
        val openInvoices = invoices.filter { it.statusEnum() != InvoiceStatus.PAID }
        val overdueCount = openInvoices.count {
            it.statusEnum() == InvoiceStatus.OVERDUE || it.dueDateMillis < System.currentTimeMillis()
        }
        DashboardSummary(
            todayCollectedCents = todayCollected,
            todayPaymentsCount = todayPayments.size,
            todayPendingHandoverCents = pendingHandoverPayments.sumOf { it.amountCents },
            todayPendingHandoverCount = pendingHandoverPayments.size,
            outstandingInvoicesCount = openInvoices.size,
            outstandingBalanceCents = openInvoices.sumOf { it.remainingCents },
            overdueInvoicesCount = overdueCount,
            pendingSyncCount = pendingCount,
            recentPayments = payments.take(5),
            priorityInvoices = openInvoices.sortedWith(
                compareBy<InvoiceEntity> { it.statusEnum() != InvoiceStatus.OVERDUE }
                    .thenBy { it.dueDateMillis }
            ).take(5)
        )
    }
        .map<DashboardSummary, UiState<DashboardSummary>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Failed to load dashboard summary.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredTaxpayersState: StateFlow<UiState<List<TaxpayerEntity>>> = combine(
        taxpayersState,
        _searchQuery
    ) { state, query ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                if (q.isEmpty()) {
                    UiState.Success(state.data)
                } else {
                    UiState.Success(
                        state.data.filter { tp ->
                            tp.name.lowercase().contains(q) ||
                                tp.accountNumber.lowercase().contains(q) ||
                                tp.phone.lowercase().contains(q) ||
                                tp.businessOrProperty.lowercase().contains(q) ||
                                tp.qrCodePayload.lowercase().contains(q)
                        }
                    )
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun observeTaxpayer(taxpayerId: String): Flow<TaxpayerEntity?> =
        repository.observeTaxpayerDetail(taxpayerId, officer)

    fun observeInvoicesForTaxpayer(taxpayerId: String): Flow<List<InvoiceEntity>> =
        repository.observeInvoicesForTaxpayer(taxpayerId, officer)

    fun observePaymentsForTaxpayer(taxpayerId: String): Flow<List<PaymentEntity>> =
        repository.observePaymentsForTaxpayer(taxpayerId, officer)

    fun observeInvoice(invoiceId: String): Flow<InvoiceEntity?> =
        repository.observeInvoice(invoiceId, officer)

    fun observeReceipt(paymentId: String): Flow<PaymentEntity?> =
        repository.observeReceipt(paymentId, officer)

    suspend fun lookupByQr(payload: String): QrLookupResult =
        repository.lookupTaxpayerByQr(payload, officer)

    suspend fun registerTaxpayer(
        name: String,
        businessOrProperty: String,
        phone: String,
        email: String,
        address: String,
        customAccountNumber: String
    ): Result<TaxpayerEntity> {
        val result = repository.registerTaxpayer(
            officer = officer,
            name = name,
            businessOrProperty = businessOrProperty,
            phone = phone,
            email = email,
            address = address,
            customAccountNumber = customAccountNumber
        )
        result.onSuccess { tp ->
            _actionMessage.value = "Registered taxpayer ${tp.name} (${tp.accountNumber})."
        }
        return result
    }

    suspend fun createInvoice(
        taxpayerId: String,
        taxTypeId: String,
        enteredBaseCents: Long,
        dueDateMillis: Long,
        notes: String
    ): Result<InvoiceEntity> {
        val result = repository.createInvoice(
            officer = officer,
            taxpayerId = taxpayerId,
            taxTypeId = taxTypeId,
            enteredBaseCents = enteredBaseCents,
            dueDateMillis = dueDateMillis,
            notes = notes
        )
        result.onSuccess { inv ->
            _actionMessage.value = "Invoice ${inv.invoiceNumber} issued for ${inv.taxpayerName}."
        }
        return result
    }

    suspend fun recordPayment(
        invoiceId: String,
        amountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        isOfflineMode: Boolean
    ): Result<PaymentEntity> {
        val result = repository.recordPayment(
            officer = officer,
            invoiceId = invoiceId,
            amountCents = amountCents,
            method = method,
            externalReference = externalReference,
            idempotencyKey = idempotencyKey,
            isOfflineMode = isOfflineMode
        )
        result.onSuccess { payment ->
            val modeMsg = if (payment.syncEnum() == PaymentSyncStatus.PENDING_SYNC) {
                "Saved offline as Pending Sync (${payment.receiptNumber})."
            } else {
                "Payment confirmed (${payment.receiptNumber})."
            }
            _actionMessage.value = modeMsg
        }
        return result
    }

    suspend fun recordHotelDirectPayment(
        taxpayerId: String,
        @Suppress("UNUSED_PARAMETER") taxTypeId: String,
        assessmentBaseCents: Long,
        paymentAmountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        reconcileExistingInvoicesFirst: Boolean,
        isOfflineMode: Boolean,
        notes: String
    ): Result<DirectPaymentOutcome> {
        val resolvedTaxTypeId = repository.getHotelTaxTypeId()
        val result = repository.recordDirectPaymentBeforeInvoice(
            officer = officer,
            taxpayerId = taxpayerId,
            taxTypeId = resolvedTaxTypeId,
            assessmentBaseCents = assessmentBaseCents,
            paymentAmountCents = paymentAmountCents,
            method = method,
            externalReference = externalReference,
            idempotencyKey = idempotencyKey,
            reconcileExistingInvoicesFirst = reconcileExistingInvoicesFirst,
            isOfflineMode = isOfflineMode,
            notes = notes
        )
        result.onSuccess { outcome ->
            val syncedCount = outcome.syncedExistingInvoices.size
            val newInvNum = outcome.generatedInvoice?.invoiceNumber
            val syncNote = when {
                newInvNum != null && syncedCount > 0 ->
                    "Auto-synced $syncedCount invoice(s) & generated $newInvNum (${outcome.primaryReceipt.receiptNumber})."
                newInvNum != null ->
                    "Generated invoice $newInvNum & receipt ${outcome.primaryReceipt.receiptNumber}."
                else ->
                    "Synced $syncedCount existing invoice(s) (${outcome.primaryReceipt.receiptNumber})."
            }
            _actionMessage.value = syncNote
        }
        return result
    }

    suspend fun recordDirectPaymentBeforeInvoice(
        taxpayerId: String,
        taxTypeId: String,
        assessmentBaseCents: Long,
        paymentAmountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        reconcileExistingInvoicesFirst: Boolean,
        isOfflineMode: Boolean,
        notes: String
    ): Result<DirectPaymentOutcome> {
        val result = repository.recordDirectPaymentBeforeInvoice(
            officer = officer,
            taxpayerId = taxpayerId,
            taxTypeId = taxTypeId,
            assessmentBaseCents = assessmentBaseCents,
            paymentAmountCents = paymentAmountCents,
            method = method,
            externalReference = externalReference,
            idempotencyKey = idempotencyKey,
            reconcileExistingInvoicesFirst = reconcileExistingInvoicesFirst,
            isOfflineMode = isOfflineMode,
            notes = notes
        )
        result.onSuccess { outcome ->
            val syncedCount = outcome.syncedExistingInvoices.size
            val newInvNum = outcome.generatedInvoice?.invoiceNumber
            val syncNote = when {
                newInvNum != null && syncedCount > 0 ->
                    "Auto-synced $syncedCount invoice(s) & generated $newInvNum (${outcome.primaryReceipt.receiptNumber})."
                newInvNum != null ->
                    "Generated invoice $newInvNum & receipt ${outcome.primaryReceipt.receiptNumber}."
                else ->
                    "Synced $syncedCount existing invoice(s) (${outcome.primaryReceipt.receiptNumber})."
            }
            _actionMessage.value = syncNote
        }
        return result
    }

    suspend fun submitCollectionHandover(
        receiverName: String,
        receiverRole: HandoverReceiverRole,
        depositReference: String,
        declaredCashCents: Long,
        idempotencyKey: String,
        isOfflineMode: Boolean,
        notes: String
    ): Result<CollectionHandoverEntity> {
        val result = repository.submitCollectionHandover(
            officer = officer,
            receiverName = receiverName,
            receiverRole = receiverRole,
            depositReference = depositReference,
            declaredCashCents = declaredCashCents,
            idempotencyKey = idempotencyKey,
            isOfflineMode = isOfflineMode,
            notes = notes
        )
        result.onSuccess { handover ->
            _actionMessage.value = "Handover ${handover.handoverNumber} recorded (${handover.paymentCount} payment(s))."
        }
        return result
    }

    fun syncPendingPayments(isOfflineMode: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = repository.syncPendingPayments(officer, isOfflineMode)
            _actionMessage.value = result.fold(
                onSuccess = { synced ->
                    if (synced > 0) "$synced pending payment(s) synced and confirmed."
                    else "All payments are already synced."
                },
                onFailure = { err -> err.message ?: "Unable to sync pending payments." }
            )
            _isSyncing.value = false
        }
    }

    fun notifyReadOnlyRateRule() {
        val res = repository.attemptModifyTaxRate(officer)
        _actionMessage.value = res.exceptionOrNull()?.message
    }

    fun notifyReadOnlyRoleRule() {
        val res = repository.attemptGrantRole(officer)
        _actionMessage.value = res.exceptionOrNull()?.message
    }
}
