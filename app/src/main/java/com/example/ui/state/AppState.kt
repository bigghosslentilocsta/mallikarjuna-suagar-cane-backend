package com.example.ui.state

import com.example.data.local.ClientEntity
import com.example.data.local.ExpenditureEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.OwnerAccountEntity
import com.example.data.local.TransactionEntity
import com.example.data.sync.CloudSyncStatus

enum class AppDestination(val label: String, val testTag: String) {
    DASHBOARD("Dashboard", "nav_dashboard"),
    CLIENTS("Clients", "nav_clients"),
    PAYMENTS("Payments", "nav_payments"),
    HISTORY("History", "nav_history"),
    PROFILE("Profile", "nav_profile"),
    SETTINGS("Settings", "nav_settings")
}

enum class SettlementFilter(val label: String) {
    ALL("All"),
    PAID("Paid / Settled"),
    PARTIAL("Partial"),
    DUE("Not Paid")
}

data class DashboardMetrics(
    val todayRevenue: Double = 0.0,
    val monthRevenue: Double = 0.0,
    val totalCredits: Double = 0.0,
    val settledCredits: Double = 0.0,
    val receivableCredits: Double = 0.0,
    val totalDebits: Double = 0.0
)

data class AuthUiState(
    val isAuthenticated: Boolean = false,
    val isCheckingSession: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val owner: OwnerAccountEntity? = null
)

data class MainUiState(
    val currentDestination: AppDestination = AppDestination.DASHBOARD,
    val isRefreshing: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val metrics: DashboardMetrics = DashboardMetrics(),
    val clients: List<ClientEntity> = emptyList(),
    val clientSearchQuery: String = "",
    val transactions: List<TransactionEntity> = emptyList(),
    val expenditures: List<ExpenditureEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    // Payments filters
    val selectedClientIdFilter: String? = null,
    val selectedDateFilter: String = "",
    val settlementFilter: SettlementFilter = SettlementFilter.ALL,
    val showAllPayments: Boolean = false,
    // History filters
    val historySearchQuery: String = "",
    val historyDateFilter: String = "",
    // Quick action dialog triggers
    val openTransactionDialogTrigger: Int = 0,
    val openExpenditureDialogTrigger: Int = 0,
    // Settings credentials feedback
    val credentialsMessage: String? = null,
    val credentialsIsError: Boolean = false,
    val isUpdatingCredentials: Boolean = false,
    val syncStatus: CloudSyncStatus = CloudSyncStatus()
)
