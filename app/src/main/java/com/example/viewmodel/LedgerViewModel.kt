package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerFilter
import com.example.data.LedgerFormat
import com.example.data.LedgerSummary
import com.example.data.MilkEntry
import com.example.data.MilkLedgerRepository
import com.example.data.MilkPayment
import com.example.data.MilkSession
import com.example.data.PaymentMode
import com.example.data.UserSettings
import com.example.data.round2
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LedgerUiState {
    data object Loading : LedgerUiState
    data class Error(val message: String) : LedgerUiState
    data class Success(
        val settings: UserSettings,
        val selectedMonthKey: String,
        val showAllTime: Boolean,
        val selectedFilter: LedgerFilter,
        val monthEntries: List<MilkEntry>,
        val filteredEntries: List<MilkEntry>,
        val monthPayments: List<MilkPayment>,
        val summary: LedgerSummary,
        val overallBalance: Double
    ) : LedgerUiState
}

class LedgerViewModel(
    private val repository: MilkLedgerRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedMonthKey = MutableStateFlow(LedgerFormat.currentMonthKey())
    private val _showAllTime = MutableStateFlow(false)
    private val _selectedFilter = MutableStateFlow(LedgerFilter.ALL)
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    private val settingsFlow = repository.observeUserSettings(currentUserId)
    private val entriesFlow = repository.observeMilkEntries(currentUserId)
    private val paymentsFlow = repository.observePayments(currentUserId)

    private val dataFlow = combine(settingsFlow, entriesFlow, paymentsFlow) { settings, entries, payments ->
        Triple(settings, entries, payments)
    }

    private val controlsFlow = combine(_selectedMonthKey, _showAllTime, _selectedFilter) { month, allTime, filter ->
        Triple(month, allTime, filter)
    }

    val uiState: StateFlow<LedgerUiState> = combine(dataFlow, controlsFlow) { (settings, allEntries, allPayments), (monthKey, showAllTime, filter) ->
        val scopedEntries = if (showAllTime) {
            allEntries
        } else {
            allEntries.filter { it.monthKey == monthKey }
        }
        val scopedPayments = if (showAllTime) {
            allPayments
        } else {
            allPayments.filter { it.monthKey == monthKey }
        }

        val filteredEntries = when (filter) {
            LedgerFilter.ALL -> scopedEntries
            LedgerFilter.UNPAID -> scopedEntries.filter { !it.settled }
            LedgerFilter.PAID -> scopedEntries.filter { it.settled }
            LedgerFilter.PAYMENTS -> emptyList()
        }

        val totalLiters = round2(scopedEntries.sumOf { it.liters })
        val totalBill = round2(scopedEntries.sumOf { it.amount })
        val entryPaidTotal = round2(scopedEntries.sumOf { it.paidAmount })
        val extraPaymentsTotal = round2(scopedPayments.sumOf { it.amount })
        val totalPaid = round2(entryPaidTotal + extraPaymentsTotal)
        val balance = round2(totalBill - totalPaid)

        val overallBill = allEntries.sumOf { it.amount }
        val overallPaid = allEntries.sumOf { it.paidAmount } + allPayments.sumOf { it.amount }
        val overallBalance = round2(overallBill - overallPaid)

        LedgerUiState.Success(
            settings = settings,
            selectedMonthKey = monthKey,
            showAllTime = showAllTime,
            selectedFilter = filter,
            monthEntries = scopedEntries,
            filteredEntries = filteredEntries,
            monthPayments = scopedPayments,
            summary = LedgerSummary(
                totalLiters = totalLiters,
                totalBill = totalBill,
                entryPaidTotal = entryPaidTotal,
                extraPaymentsTotal = extraPaymentsTotal,
                totalPaid = totalPaid,
                balance = balance,
                entryCount = scopedEntries.size,
                paymentCount = scopedPayments.size
            ),
            overallBalance = overallBalance
        ) as LedgerUiState
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing milk ledger", rootError)
            emit(LedgerUiState.Error(rootError.localizedMessage ?: "Failed to load milk ledger."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LedgerUiState.Loading
        )

    fun previousMonth() {
        _showAllTime.value = false
        _selectedMonthKey.value = LedgerFormat.shiftMonth(_selectedMonthKey.value, -1)
    }

    fun nextMonth() {
        _showAllTime.value = false
        _selectedMonthKey.value = LedgerFormat.shiftMonth(_selectedMonthKey.value, 1)
    }

    fun toggleAllTime() {
        _showAllTime.value = !_showAllTime.value
    }

    fun setFilter(filter: LedgerFilter) {
        _selectedFilter.value = filter
    }

    fun updateRateSettings(rate: Double, dairyName: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveUserSettings(rate, dairyName)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Rate updated to ${LedgerFormat.rupees(rate)}/L")
                    onSuccess()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.message ?: "Could not save rate settings.")
                }
            )
        }
    }

    fun saveMilkEntry(
        existingId: String?,
        dateKey: String,
        session: MilkSession,
        ratePerLiter: Double,
        amount: Double,
        liters: Double,
        paidAmount: Double,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingId.isNullOrBlank()) {
                repository.addMilkEntry(
                    dateKey = dateKey,
                    session = session,
                    ratePerLiter = ratePerLiter,
                    amount = amount,
                    liters = liters,
                    paidAmount = paidAmount,
                    note = note
                )
            } else {
                repository.updateMilkEntry(
                    entryId = existingId,
                    dateKey = dateKey,
                    session = session,
                    ratePerLiter = ratePerLiter,
                    amount = amount,
                    liters = liters,
                    paidAmount = paidAmount,
                    note = note
                )
            }
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val entryMonth = LedgerFormat.monthKeyFromDateKey(dateKey)
                    if (!_showAllTime.value && _selectedMonthKey.value != entryMonth) {
                        _selectedMonthKey.value = entryMonth
                    }
                    _snackbarMessages.tryEmit(
                        if (existingId.isNullOrBlank()) {
                            "Saved ${LedgerFormat.liters(liters)} (${LedgerFormat.rupees(amount)})"
                        } else {
                            "Entry updated"
                        }
                    )
                    onSuccess()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.message ?: "Failed to save entry.")
                }
            )
        }
    }

    fun markEntryFullyPaid(entry: MilkEntry) {
        viewModelScope.launch {
            val result = repository.markEntryPaid(entry.id, entry.amount)
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Marked ${LedgerFormat.shortDate(entry.dateKey)} as Paid")
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.message ?: "Could not update payment status.")
                }
            )
        }
    }

    fun deleteMilkEntry(entryId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteMilkEntry(entryId)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Entry deleted")
                    onSuccess()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.message ?: "Could not delete entry.")
                }
            )
        }
    }

    fun addPayment(
        dateKey: String,
        amount: Double,
        mode: PaymentMode,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addPayment(
                dateKey = dateKey,
                amount = amount,
                mode = mode,
                note = note
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val payMonth = LedgerFormat.monthKeyFromDateKey(dateKey)
                    if (!_showAllTime.value && _selectedMonthKey.value != payMonth) {
                        _selectedMonthKey.value = payMonth
                    }
                    _snackbarMessages.tryEmit("Payment of ${LedgerFormat.rupees(amount)} recorded")
                    onSuccess()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.message ?: "Could not record payment.")
                }
            )
        }
    }

    fun deletePayment(paymentId: String) {
        viewModelScope.launch {
            val result = repository.deletePayment(paymentId)
            result.fold(
                onSuccess = { _snackbarMessages.tryEmit("Payment removed") },
                onFailure = { e -> _snackbarMessages.tryEmit(e.message ?: "Could not delete payment.") }
            )
        }
    }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
