package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenditureEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.OwnerAccountEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.RepoResult
import com.example.data.repository.SupplierRepository
import com.example.data.sync.AtlasSyncWorker
import com.example.data.sync.MongoSyncApi
import com.example.data.sync.SyncSessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val syncSessionStore = SyncSessionStore.get(application)
    private val repository = SupplierRepository(database, syncSessionStore)

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultOwnerSeeded()
            _authState.update {
                it.copy(
                    isCheckingSession = false,
                    isAuthenticated = false
                )
            }
        }

        viewModelScope.launch {
            syncSessionStore.status.collect { status ->
                _uiState.update { it.copy(syncStatus = status) }
                if (status.pending || !status.initialSyncComplete) {
                    try {
                        if (!syncSessionStore.getToken().isNullOrBlank()) {
                            AtlasSyncWorker.enqueue(getApplication())
                        }
                    } catch (e: Exception) {
                        syncSessionStore.setError(e.message ?: "Could not read the saved cloud session.")
                    }
                }
            }
        }

        viewModelScope.launch {
            combine(
                repository.clientsFlow,
                repository.transactionsFlow,
                repository.expendituresFlow,
                repository.historyFlow,
                repository.ownerFlow
            ) { clients, txns, exps, history, owner ->
                DataSnapshot(clients, txns, exps, history, owner, computeMetrics(clients, txns, exps))
            }.collect { snap ->
                _authState.update { it.copy(owner = snap.owner) }
                _uiState.update {
                    it.copy(
                        clients = snap.clients,
                        transactions = snap.transactions,
                        expenditures = snap.expenditures,
                        history = snap.history,
                        metrics = snap.metrics
                    )
                }
            }
        }
    }

    private data class DataSnapshot(
        val clients: List<ClientEntity>,
        val transactions: List<TransactionEntity>,
        val expenditures: List<ExpenditureEntity>,
        val history: List<HistoryEntity>,
        val owner: OwnerAccountEntity?,
        val metrics: DashboardMetrics
    )

    private fun computeMetrics(
        clients: List<ClientEntity>,
        txns: List<TransactionEntity>,
        exps: List<ExpenditureEntity>
    ): DashboardMetrics {
        val today = SupplierRepository.todayIso()
        val monthPrefix = SupplierRepository.currentMonthPrefix()
        val todayRev = txns.filter { it.dateIso == today }.sumOf { it.amount }
        val monthRev = txns.filter { it.dateIso.startsWith(monthPrefix) }.sumOf { it.amount }
        val settled = txns.sumOf { it.effectivePaid } + clients.sumOf { it.creditBalance.coerceAtLeast(0.0) }
        val receivable = txns.sumOf { it.balanceDue }
        val totalBilled = txns.sumOf { it.amount }
        val debits = exps.sumOf { it.amount }
        return DashboardMetrics(
            todayRevenue = todayRev,
            monthRevenue = monthRev,
            totalCredits = totalBilled,
            settledCredits = settled,
            receivableCredits = receivable,
            totalDebits = debits
        )
    }

    fun signIn(username: String, password: String) {
        viewModelScope.launch {
            _authState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = repository.login(username, password)) {
                is RepoResult.Success -> {
                    completeLocalSignIn(res.data)
                    viewModelScope.launch {
                        if (authenticateCloudWithRetry(username, password)) {
                            AtlasSyncWorker.enqueue(getApplication())
                        }
                    }
                }

                is RepoResult.Error -> {
                    val token = authenticateCloudWithRetry(username, password)
                    if (token) {
                        try {
                            val api = MongoSyncApi.create()
                                ?: error("Cloud sync is not configured in this app build.")
                            val snapshot = api.getSnapshot("Bearer ${syncSessionStore.getToken()}")
                            repository.replaceLedgerSnapshot(snapshot.snapshot.toEntities())
                            when (val localLogin = repository.login(username, password)) {
                                is RepoResult.Success -> completeLocalSignIn(localLogin.data)
                                is RepoResult.Error -> _authState.update {
                                    it.copy(isSubmitting = false, errorMessage = localLogin.message)
                                }
                            }
                            AtlasSyncWorker.enqueue(getApplication())
                        } catch (e: Exception) {
                            _authState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = e.message ?: "Could not load the account from the cloud."
                                )
                            }
                        }
                    } else {
                        _authState.update {
                            it.copy(isSubmitting = false, errorMessage = res.message)
                        }
                    }
                }
            }
        }
    }

    private fun completeLocalSignIn(owner: OwnerAccountEntity) {
        _authState.update {
            it.copy(
                isSubmitting = false,
                isAuthenticated = true,
                owner = owner,
                errorMessage = null
            )
        }
        _uiState.update { it.copy(currentDestination = AppDestination.DASHBOARD) }
    }

    private suspend fun authenticateCloudWithRetry(username: String, password: String): Boolean {
        val api = try {
            MongoSyncApi.create()
        } catch (e: IllegalArgumentException) {
            syncSessionStore.setError(e.message ?: "Invalid Atlas API URL.")
            return false
        } ?: run {
            syncSessionStore.setError("Cloud sync is not configured in this app build.")
            return false
        }

        var lastError = "Render API is unavailable."
        repeat(5) { attempt ->
            try {
                val response = api.login(com.example.data.sync.LoginRequest(username, password))
                syncSessionStore.saveToken(response.token)
                syncSessionStore.setError(null)
                return true
            } catch (e: HttpException) {
                if (e.code() in 400..499) {
                    syncSessionStore.setError("Cloud login was rejected. Check the owner credentials configured on Render.")
                    return false
                }
                lastError = "Render API is starting or temporarily unavailable (HTTP ${e.code()})."
            } catch (e: IOException) {
                lastError = "Waiting for the Render API to start; local records are safe."
            } catch (e: Exception) {
                lastError = e.message ?: "Cloud sign-in failed."
                return false
            }
            syncSessionStore.setError(lastError)
            if (attempt < 4) delay(5_000L * (attempt + 1))
        }
        syncSessionStore.setError("$lastError Cloud sync will resume after you sign in again.")
        return false
    }

    fun signOut() {
        repository.clearSession()
        _authState.update {
            it.copy(
                isAuthenticated = false,
                errorMessage = null
            )
        }
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.DASHBOARD,
                bannerMessage = null,
                credentialsMessage = null
            )
        }
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update {
            it.copy(
                currentDestination = destination,
                credentialsMessage = if (destination == AppDestination.SETTINGS) it.credentialsMessage else null
            )
        }
    }

    fun jumpToAddTransaction() {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.PAYMENTS,
                openTransactionDialogTrigger = it.openTransactionDialogTrigger + 1
            )
        }
    }

    fun jumpToAddExpenditure() {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.PAYMENTS,
                openExpenditureDialogTrigger = it.openExpenditureDialogTrigger + 1
            )
        }
    }

    fun jumpToClientTransactions(clientId: String) {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.PAYMENTS,
                selectedClientIdFilter = clientId,
                selectedDateFilter = "",
                settlementFilter = SettlementFilter.ALL
            )
        }
    }

    fun refreshData() {
        AtlasSyncWorker.enqueue(getApplication())
        showBanner("Cloud synchronization requested. Local records remain available.", isError = false)
    }

    fun updateClientSearch(query: String) {
        _uiState.update { it.copy(clientSearchQuery = query) }
    }

    fun addClient(name: String, phone: String, address: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.addClient(name, phone, address)) {
                is RepoResult.Success -> {
                    showBanner(res.notice ?: "Client saved.", isError = false)
                    onSuccess()
                }
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun updatePaymentClientFilter(clientId: String?) {
        _uiState.update { it.copy(selectedClientIdFilter = clientId) }
    }

    fun updatePaymentDateFilter(dateIso: String) {
        _uiState.update { it.copy(selectedDateFilter = dateIso) }
    }

    fun updateSettlementFilter(filter: SettlementFilter) {
        _uiState.update { it.copy(settlementFilter = filter) }
    }

    fun toggleShowAllPayments() {
        _uiState.update { it.copy(showAllPayments = !it.showAllPayments) }
    }

    fun clearPaymentFilters() {
        _uiState.update {
            it.copy(
                selectedClientIdFilter = null,
                selectedDateFilter = "",
                settlementFilter = SettlementFilter.ALL
            )
        }
    }

    fun saveTransaction(
        existingId: String?,
        clientId: String,
        clientName: String,
        quantity: String,
        amount: Double,
        paidAmount: Double,
        dateIso: String,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            when (
                val res = repository.saveTransaction(
                    existingId = existingId,
                    clientId = clientId,
                    clientName = clientName,
                    quantity = quantity,
                    amount = amount,
                    paidAmount = paidAmount,
                    dateIso = dateIso,
                    notes = notes
                )
            ) {
                is RepoResult.Success -> {
                    showBanner(res.notice ?: "Transaction saved.", isError = false)
                    onSuccess()
                }
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun recordClientPayment(txn: TransactionEntity, amountReceived: Double, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.recordClientPayment(txn, amountReceived)) {
                is RepoResult.Success -> {
                    showBanner(res.notice ?: "Payment recorded.", isError = false)
                    onSuccess()
                }
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun settleTransaction(txn: TransactionEntity) {
        viewModelScope.launch {
            when (val res = repository.settleTransaction(txn)) {
                is RepoResult.Success -> showBanner(res.notice ?: "Payment settled.", isError = false)
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun deleteTransaction(txn: TransactionEntity) {
        viewModelScope.launch {
            when (val res = repository.deleteTransaction(txn)) {
                is RepoResult.Success -> showBanner(res.notice ?: "Transaction deleted.", isError = false)
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun saveExpenditure(
        existingId: String?,
        dateIso: String,
        truckDriver: String,
        notes: String,
        amount: Double,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            when (
                val res = repository.saveExpenditure(
                    existingId = existingId,
                    dateIso = dateIso,
                    truckDriver = truckDriver,
                    notes = notes,
                    amount = amount
                )
            ) {
                is RepoResult.Success -> {
                    showBanner(res.notice ?: "Expenditure saved.", isError = false)
                    onSuccess()
                }
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun deleteExpenditure(exp: ExpenditureEntity) {
        viewModelScope.launch {
            when (val res = repository.deleteExpenditure(exp)) {
                is RepoResult.Success -> showBanner(res.notice ?: "Expenditure deleted.", isError = false)
                is RepoResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun updateHistorySearch(query: String) {
        _uiState.update { it.copy(historySearchQuery = query) }
    }

    fun updateHistoryDateFilter(dateIso: String) {
        _uiState.update { it.copy(historyDateFilter = dateIso) }
    }

    fun updateCredentials(
        currentPassword: String,
        newUsername: String,
        newEmail: String,
        newPassword: String,
        confirmPassword: String,
        onSuccess: () -> Unit
    ) {
        if (newPassword.isNotEmpty() && newPassword != confirmPassword) {
            _uiState.update {
                it.copy(
                    credentialsMessage = "New password and confirmation do not match.",
                    credentialsIsError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingCredentials = true, credentialsMessage = null) }
            when (
                val res = repository.updateCredentials(
                    currentPassword = currentPassword,
                    newUsername = newUsername,
                    newEmail = newEmail,
                    newPassword = newPassword
                )
            ) {
                is RepoResult.Success -> {
                    _authState.update { it.copy(owner = res.data) }
                    _uiState.update {
                        it.copy(
                            isUpdatingCredentials = false,
                            credentialsMessage = res.notice ?: "Account details updated.",
                            credentialsIsError = false
                        )
                    }
                    onSuccess()
                }

                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isUpdatingCredentials = false,
                            credentialsMessage = res.message,
                            credentialsIsError = true
                        )
                    }
                }
            }
        }
    }

    fun syncNow() {
        try {
            if (syncSessionStore.getToken().isNullOrBlank()) {
                syncSessionStore.setError("Sign in while the cloud server is available to authorize synchronization.")
                return
            }
            AtlasSyncWorker.enqueue(getApplication())
        } catch (e: Exception) {
            syncSessionStore.setError(e.message ?: "Could not start Atlas synchronization.")
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun clearAuthError() {
        _authState.update { it.copy(errorMessage = null) }
    }

    fun dismissSyncError() {
        syncSessionStore.setError(null)
    }

    fun dismissCredentialsMessage() {
        _uiState.update { it.copy(credentialsMessage = null) }
    }

    private fun showBanner(message: String, isError: Boolean) {
        _uiState.update { it.copy(bannerMessage = message, bannerIsError = isError) }
    }
}
