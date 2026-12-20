package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.HistoryEntity
import com.example.ui.components.DatePickerFieldButton
import com.example.ui.components.EmptyStateView
import com.example.ui.components.Formatters
import com.example.ui.components.MetricIconBadge
import com.example.ui.state.MainUiState

@Composable
fun HistoryScreen(
    uiState: MainUiState,
    onSearchChange: (String) -> Unit,
    onDateFilterChange: (String) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val query = uiState.historySearchQuery.trim()
    val filtered = remember(uiState.history, query, uiState.historyDateFilter) {
        uiState.history.filter { entry ->
            val matchesQuery = query.isEmpty() ||
                entry.clientName.contains(query, ignoreCase = true) ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.subtitle.contains(query, ignoreCase = true)
            val matchesDate = uiState.historyDateFilter.isBlank() || entry.dateIso == uiState.historyDateFilter
            matchesQuery && matchesDate
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.historySearchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text("Search by client or activity") },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search))
                            },
                            trailingIcon = {
                                if (uiState.historySearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_search_input")
                        )
                        DatePickerFieldButton(
                            selectedDateIso = uiState.historyDateFilter,
                            placeholder = "Filter by date",
                            onDateSelected = onDateFilterChange,
                            onClear = { onDateFilterChange("") },
                            showDialog = showDatePicker,
                            onShowDialogChange = { showDatePicker = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Text(
                    text = "${filtered.size} audit event${if (filtered.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        title = if (uiState.history.isEmpty()) "No activity recorded yet" else "No matching events",
                        subtitle = if (uiState.history.isEmpty()) {
                            "Every settlement, transaction update, deletion, and truck payout appears here chronologically."
                        } else {
                            "Try clearing the search query or date filter."
                        }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    HistoryLogCard(item)
                }
            }
        }
    }
}

@Composable
private fun HistoryLogCard(entry: HistoryEntity) {
    val (icon, bg, tint) = when {
        entry.eventType.contains("SETTLED") -> Triple(
            Icons.Filled.CheckCircle,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary
        )
        entry.eventType.contains("DELETED") -> Triple(
            Icons.Filled.DeleteOutline,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error
        )
        entry.eventType.contains("EDITED") -> Triple(
            Icons.Filled.Edit,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.secondary
        )
        entry.eventType.startsWith("EXPENDITURE") -> Triple(
            Icons.Filled.LocalShipping,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.tertiary
        )
        entry.eventType == "CLIENT_CREDIT_ADDED" -> Triple(
            Icons.Filled.AccountBalanceWallet,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary
        )
        entry.eventType.startsWith("CLIENT") -> Triple(
            Icons.Filled.PersonAdd,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        entry.eventType.startsWith("TRANSACTION") -> Triple(
            Icons.Filled.AddCard,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary
        )
        else -> Triple(
            Icons.Filled.History,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricIconBadge(icon = icon, containerColor = bg, tint = tint)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    entry.amount?.let { amt ->
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Formatters.currency(amt),
                            style = MaterialTheme.typography.titleSmall,
                            color = tint
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${Formatters.displayDate(entry.dateIso)} • ${Formatters.displayTimestamp(entry.timestamp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
