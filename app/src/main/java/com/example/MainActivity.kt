package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.AppShell
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.AppDestination
import com.example.ui.state.MainViewModel
import com.example.ui.theme.MallikarjunaTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MallikarjunaTheme {
                MallikarjunaApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun MallikarjunaApp(viewModel: MainViewModel) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when {
        authState.isCheckingSession -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        !authState.isAuthenticated -> {
            LoginScreen(
                authState = authState,
                onSignIn = viewModel::signIn,
                onDismissError = viewModel::clearAuthError
            )
        }

        else -> {
            AppShell(
                authState = authState,
                uiState = uiState,
                onNavigate = viewModel::navigateTo,
                onRefresh = viewModel::refreshData,
                onDismissBanner = viewModel::dismissBanner,
                onSignOut = viewModel::signOut
            ) {
                when (uiState.currentDestination) {
                    AppDestination.DASHBOARD -> DashboardScreen(
                        uiState = uiState,
                        onAddClientTransaction = viewModel::jumpToAddTransaction,
                        onLogTruckExpenditure = viewModel::jumpToAddExpenditure,
                        onOpenHistory = { viewModel.navigateTo(AppDestination.HISTORY) },
                        onOpenClients = { viewModel.navigateTo(AppDestination.CLIENTS) }
                    )

                    AppDestination.CLIENTS -> ClientsScreen(
                        uiState = uiState,
                        onSearchChange = viewModel::updateClientSearch,
                        onAddClient = viewModel::addClient,
                        onViewClientTransactions = viewModel::jumpToClientTransactions
                    )

                    AppDestination.PAYMENTS -> PaymentsScreen(
                        uiState = uiState,
                        onClientFilterChange = viewModel::updatePaymentClientFilter,
                        onDateFilterChange = viewModel::updatePaymentDateFilter,
                        onSettlementFilterChange = viewModel::updateSettlementFilter,
                        onClearFilters = viewModel::clearPaymentFilters,
                        onToggleShowAll = viewModel::toggleShowAllPayments,
                        onSaveTransaction = viewModel::saveTransaction,
                        onRecordPayment = viewModel::recordClientPayment,
                        onSettleTransaction = viewModel::settleTransaction,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onSaveExpenditure = viewModel::saveExpenditure,
                        onDeleteExpenditure = viewModel::deleteExpenditure,
                        onNavigateToClients = { viewModel.navigateTo(AppDestination.CLIENTS) }
                    )

                    AppDestination.HISTORY -> HistoryScreen(
                        uiState = uiState,
                        onSearchChange = viewModel::updateHistorySearch,
                        onDateFilterChange = viewModel::updateHistoryDateFilter
                    )

                    AppDestination.PROFILE -> ProfileScreen(
                        authState = authState,
                        onSignOut = viewModel::signOut
                    )

                    AppDestination.SETTINGS -> SettingsScreen(
                        authState = authState,
                        uiState = uiState,
                        onUpdateCredentials = viewModel::updateCredentials,
                        onSyncNow = viewModel::syncNow,
                        onDismissSyncError = viewModel::dismissSyncError,
                        onDismissCredentialsMessage = viewModel::dismissCredentialsMessage,
                        onSignOut = viewModel::signOut
                    )
                }
            }
        }
    }
}
