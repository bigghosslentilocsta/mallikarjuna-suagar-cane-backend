package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ExpenditureEntity
import com.example.data.local.TransactionEntity
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DatePickerFieldButton
import com.example.ui.components.EmptyStateView
import com.example.ui.components.Formatters
import com.example.ui.components.StatusBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppBillHelper
import com.example.ui.state.MainUiState
import com.example.ui.state.SettlementFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(
    uiState: MainUiState,
    onClientFilterChange: (String?) -> Unit,
    onDateFilterChange: (String) -> Unit,
    onSettlementFilterChange: (SettlementFilter) -> Unit,
    onClearFilters: () -> Unit,
    onToggleShowAll: () -> Unit,
    onSaveTransaction: (String?, String, String, String, Double, Double, String, String, () -> Unit) -> Unit,
    onRecordPayment: (TransactionEntity, Double, () -> Unit) -> Unit,
    onSettleTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onSaveExpenditure: (String?, String, String, String, Double, () -> Unit) -> Unit,
    onDeleteExpenditure: (ExpenditureEntity) -> Unit,
    onNavigateToClients: () -> Unit
) {
    val context = LocalContext.current
    var showTxnDialog by remember { mutableStateOf(false) }
    var editingTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    var deletingTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    var payingTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    var billFeedback by remember { mutableStateOf<String?>(null) }

    var showExpDialog by remember { mutableStateOf(false) }
    var editingExp by remember { mutableStateOf<ExpenditureEntity?>(null) }
    var deletingExp by remember { mutableStateOf<ExpenditureEntity?>(null) }

    var clientDropdownExpanded by remember { mutableStateOf(false) }
    var showFilterDatePicker by remember { mutableStateOf(false) }

    // Honor quick-jump triggers from Dashboard
    LaunchedEffect(uiState.openTransactionDialogTrigger) {
        if (uiState.openTransactionDialogTrigger > 0) {
            editingTxn = null
            showTxnDialog = true
        }
    }
    LaunchedEffect(uiState.openExpenditureDialogTrigger) {
        if (uiState.openExpenditureDialogTrigger > 0) {
            editingExp = null
            showExpDialog = true
        }
    }

    val hasActiveFilters = uiState.selectedClientIdFilter != null ||
        uiState.selectedDateFilter.isNotBlank() ||
        uiState.settlementFilter != SettlementFilter.ALL

    val filteredTxns = remember(
        uiState.transactions,
        uiState.selectedClientIdFilter,
        uiState.selectedDateFilter,
        uiState.settlementFilter
    ) {
        uiState.transactions.filter { txn ->
            val matchesClient = uiState.selectedClientIdFilter == null || txn.clientId == uiState.selectedClientIdFilter
            val matchesDate = uiState.selectedDateFilter.isBlank() || txn.dateIso == uiState.selectedDateFilter
            val matchesStatus = when (uiState.settlementFilter) {
                SettlementFilter.ALL -> true
                SettlementFilter.PAID -> txn.isFullyPaid
                SettlementFilter.PARTIAL -> txn.isPartiallyPaid
                SettlementFilter.DUE -> txn.effectivePaid <= 0.0
            }
            matchesClient && matchesDate && matchesStatus
        }
    }

    val filteredExps = remember(uiState.expenditures, uiState.selectedDateFilter) {
        uiState.expenditures.filter { exp ->
            uiState.selectedDateFilter.isBlank() || exp.dateIso == uiState.selectedDateFilter
        }
    }

    val displayedTxns = if (!hasActiveFilters && !uiState.showAllPayments) filteredTxns.take(5) else filteredTxns
    val displayedExps = if (!hasActiveFilters && !uiState.showAllPayments) filteredExps.take(5) else filteredExps

    val selectedClientFilterName = uiState.clients
        .firstOrNull { it.id == uiState.selectedClientIdFilter }?.name ?: "All Saved Clients"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 780.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1080.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Filters Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.FilterList, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Filters", style = MaterialTheme.typography.titleMedium)
                            }
                            if (hasActiveFilters) {
                                TextButton(onClick = onClearFilters) { Text("Clear all") }
                            } else {
                                Text(
                                    text = if (uiState.showAllPayments) "Showing all" else "Latest 5 default",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExposedDropdownMenuBox(
                                    expanded = clientDropdownExpanded,
                                    onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded },
                                    modifier = Modifier.weight(1.2f)
                                ) {
                                    OutlinedTextField(
                                        value = selectedClientFilterName,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Client Name") },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    )
                                    ExposedDropdownMenu(
                                        expanded = clientDropdownExpanded,
                                        onDismissRequest = { clientDropdownExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("All Saved Clients") },
                                            onClick = {
                                                onClientFilterChange(null)
                                                clientDropdownExpanded = false
                                            }
                                        )
                                        uiState.clients.forEach { client ->
                                            DropdownMenuItem(
                                                text = { Text(client.name) },
                                                onClick = {
                                                    onClientFilterChange(client.id)
                                                    clientDropdownExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                DatePickerFieldButton(
                                    selectedDateIso = uiState.selectedDateFilter,
                                    placeholder = "Filter by date",
                                    onDateSelected = onDateFilterChange,
                                    onClear = { onDateFilterChange("") },
                                    showDialog = showFilterDatePicker,
                                    onShowDialogChange = { showFilterDatePicker = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            ExposedDropdownMenuBox(
                                expanded = clientDropdownExpanded,
                                onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedClientFilterName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Client Name") },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(
                                    expanded = clientDropdownExpanded,
                                    onDismissRequest = { clientDropdownExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Saved Clients") },
                                        onClick = {
                                            onClientFilterChange(null)
                                            clientDropdownExpanded = false
                                        }
                                    )
                                    uiState.clients.forEach { client ->
                                        DropdownMenuItem(
                                            text = { Text(client.name) },
                                            onClick = {
                                                onClientFilterChange(client.id)
                                                clientDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            DatePickerFieldButton(
                                selectedDateIso = uiState.selectedDateFilter,
                                placeholder = "Filter by date",
                                onDateSelected = onDateFilterChange,
                                onClear = { onDateFilterChange("") },
                                showDialog = showFilterDatePicker,
                                onShowDialogChange = { showFilterDatePicker = it },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SettlementFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = uiState.settlementFilter == filter,
                                    onClick = { onSettlementFilterChange(filter) },
                                    label = {
                                        Text(
                                            text = when (filter) {
                                                SettlementFilter.ALL -> "All"
                                                SettlementFilter.PAID -> "Paid"
                                                SettlementFilter.PARTIAL -> "Partial"
                                                SettlementFilter.DUE -> "Not Paid"
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                        if (!billFeedback.isNullOrBlank()) {
                            StatusBanner(
                                message = billFeedback.orEmpty(),
                                isError = true,
                                onDismiss = { billFeedback = null }
                            )
                        }

                        val selectedClientObj = uiState.clients.firstOrNull { it.id == uiState.selectedClientIdFilter }
                        if (selectedClientObj != null) {
                            val clientDue = WhatsAppBillHelper.getTotalBalanceDue(selectedClientObj.id, uiState.transactions)
                            val pendingCount = WhatsAppBillHelper.getPendingTransactions(selectedClientObj.id, uiState.transactions).size
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${selectedClientObj.name} • Balance Due",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.currency(clientDue)}${if (pendingCount > 0) " ($pendingCount pending)" else " (Settled)"}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (clientDue > 0.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                    )
                                    if (selectedClientObj.creditBalance > 0.0) {
                                        Text(
                                            text = "Credit: ${Formatters.currency(selectedClientObj.creditBalance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    enabled = clientDue > 0.0,
                                    onClick = {
                                        billFeedback = WhatsAppBillHelper.openWhatsAppBill(
                                            context = context,
                                            client = selectedClientObj,
                                            allTransactions = uiState.transactions
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF1E7E48),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("payments_whatsapp_bill_button")
                                ) {
                                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp Bill", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            // TABLE 1: CLIENT TRANSACTIONS
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Client Transactions",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Showing ${displayedTxns.size} of ${filteredTxns.size} records",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            editingTxn = null
                            showTxnDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_transaction_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add", maxLines = 1, softWrap = false)
                    }
                }
            }

            if (displayedTxns.isEmpty()) {
                item {
                    EmptyStateView(
                        title = if (uiState.clients.isEmpty()) "Add a client first" else "No client transactions",
                        subtitle = if (uiState.clients.isEmpty()) {
                            "Transactions select buyers strictly from your saved Clients directory."
                        } else {
                            "Record a sugarcane supply transaction or adjust the active filters."
                        },
                        actionLabel = if (uiState.clients.isEmpty()) "Go to Clients" else "Add Transaction",
                        onAction = {
                            if (uiState.clients.isEmpty()) onNavigateToClients()
                            else {
                                editingTxn = null
                                showTxnDialog = true
                            }
                        }
                    )
                }
            } else if (isWide) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Client", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.2f))
                                Text("Qty", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.9f))
                                Text("Amount", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.8f))
                                Text("Status", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.8f))
                                Text("Date", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.9f))
                                Text("Actions", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(156.dp))
                            }
                            displayedTxns.forEachIndexed { idx, txn ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(txn.clientName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(txn.quantity, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Column(modifier = Modifier.weight(0.8f)) {
                                        Text(Formatters.currency(txn.amount), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        if (txn.isPartiallyPaid) {
                                            Text(
                                                "Paid ${Formatters.currency(txn.effectivePaid)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Box(modifier = Modifier.weight(0.8f)) {
                                        val (label, bg, fg) = when {
                                            txn.isFullyPaid -> Triple("Paid", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                            txn.isPartiallyPaid -> Triple("Partial", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                            else -> Triple("Not Paid", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                        StatusPill(label = label, containerColor = bg, contentColor = fg)
                                    }
                                    Text(Formatters.displayDate(txn.dateIso), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
                                    Row(modifier = Modifier.width(156.dp), horizontalArrangement = Arrangement.End) {
                                        if (!txn.isFullyPaid) {
                                            IconButton(onClick = { payingTxn = txn }) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.cd_settle_payment), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        IconButton(onClick = { editingTxn = txn; showTxnDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit), modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { deletingTxn = txn }) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (idx < displayedTxns.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            } else {
                items(displayedTxns, key = { it.id }) { txn ->
                    TransactionCard(
                        txn = txn,
                        onAddPayment = { payingTxn = txn },
                        onEdit = { editingTxn = txn; showTxnDialog = true },
                        onDelete = { deletingTxn = txn }
                    )
                }
            }

            if (!hasActiveFilters && (filteredTxns.size > 5 || filteredExps.size > 5)) {
                item {
                    OutlinedButton(
                        onClick = onToggleShowAll,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (uiState.showAllPayments) "Show Latest 5 Only" else "Show All Records")
                    }
                }
            }

            // TABLE 2: EXPENDITURES (TRUCK / WAREHOUSE LOADS)
            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Expenditures (Truck / Warehouse)",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Driver payouts • Showing ${displayedExps.size} of ${filteredExps.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            editingExp = null
                            showExpDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_expenditure_button")
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Log", maxLines = 1, softWrap = false)
                    }
                }
            }

            if (displayedExps.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No expenditures logged",
                        subtitle = "Track payouts made to truck drivers when sugarcane loads arrive at the warehouse.",
                        actionLabel = "Log Truck Payout",
                        onAction = {
                            editingExp = null
                            showExpDialog = true
                        }
                    )
                }
            } else if (isWide) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Date", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.9f))
                                Text("Truck / Driver", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.3f))
                                Text("Notes", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.3f))
                                Text("Amount", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.8f))
                                Text("Actions", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(104.dp))
                            }
                            displayedExps.forEachIndexed { idx, exp ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(Formatters.displayDate(exp.dateIso), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
                                    Text(exp.truckDriver, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(exp.notes.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(Formatters.currency(exp.amount), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(0.8f))
                                    Row(modifier = Modifier.width(104.dp), horizontalArrangement = Arrangement.End) {
                                        IconButton(onClick = { editingExp = exp; showExpDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit), modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { deletingExp = exp }) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (idx < displayedExps.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            } else {
                items(displayedExps, key = { it.id }) { exp ->
                    ExpenditureCard(
                        exp = exp,
                        onEdit = { editingExp = exp; showExpDialog = true },
                        onDelete = { deletingExp = exp }
                    )
                }
            }
        }
    }

    if (showTxnDialog) {
        TransactionEditorDialog(
            clients = uiState.clients,
            allTransactions = uiState.transactions,
            existing = editingTxn,
            onSave = { id, cId, cName, qty, amt, paidAmt, date, notes ->
                onSaveTransaction(id, cId, cName, qty, amt, paidAmt, date, notes) {
                    showTxnDialog = false
                    editingTxn = null
                }
            },
            onDismiss = {
                showTxnDialog = false
                editingTxn = null
            }
        )
    }

    payingTxn?.let { txn ->
        RecordPaymentDialog(
            txn = txn,
            onRecordPayment = { amountReceived ->
                onRecordPayment(txn, amountReceived) {
                    payingTxn = null
                }
            },
            onDismiss = { payingTxn = null }
        )
    }

    if (showExpDialog) {
        ExpenditureEditorDialog(
            existing = editingExp,
            onSave = { id, date, driver, notes, amt ->
                onSaveExpenditure(id, date, driver, notes, amt) {
                    showExpDialog = false
                    editingExp = null
                }
            },
            onDismiss = {
                showExpDialog = false
                editingExp = null
            }
        )
    }

    deletingTxn?.let { txn ->
        ConfirmDeleteDialog(
            title = "Delete Transaction?",
            message = "Remove ${txn.clientName} (${Formatters.currency(txn.amount)}) from the ledger? This will be logged in History.",
            onConfirm = {
                onDeleteTransaction(txn)
                deletingTxn = null
            },
            onDismiss = { deletingTxn = null }
        )
    }

    deletingExp?.let { exp ->
        ConfirmDeleteDialog(
            title = "Delete Expenditure?",
            message = "Remove payout for ${exp.truckDriver} (${Formatters.currency(exp.amount)})? This will be logged in History.",
            onConfirm = {
                onDeleteExpenditure(exp)
                deletingExp = null
            },
            onDismiss = { deletingExp = null }
        )
    }
}

@Composable
private fun TransactionCard(
    txn: TransactionEntity,
    onAddPayment: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = txn.clientName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                val (label, bg, fg) = when {
                    txn.isFullyPaid -> Triple("Paid", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    txn.isPartiallyPaid -> Triple("Partial", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    else -> Triple("Not Paid", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                }
                StatusPill(label = label, containerColor = bg, contentColor = fg)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${txn.quantity} • ${Formatters.displayDate(txn.dateIso)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.currency(txn.amount),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!txn.isFullyPaid) {
                Text(
                    text = "Paid: ${Formatters.currency(txn.effectivePaid)}  •  Due: ${Formatters.currency(txn.balanceDue)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (txn.isPartiallyPaid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                )
            }
            if (txn.notes.isNotBlank()) {
                Text(
                    text = txn.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!txn.isFullyPaid) {
                    Button(
                        onClick = onAddPayment,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_payment_button_${txn.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Payment", maxLines = 1, softWrap = false)
                    }
                } else {
                    Text(
                        text = "Fully Settled",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit), modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenditureCard(
    exp: ExpenditureEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = exp.truckDriver,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.currency(exp.amount),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Text(
                text = Formatters.displayDate(exp.dateIso),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (exp.notes.isNotBlank()) {
                Text(
                    text = exp.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
