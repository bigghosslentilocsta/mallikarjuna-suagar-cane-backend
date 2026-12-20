package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenditureEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.SupplierRepository
import com.example.ui.components.DatePickerFieldButton
import com.example.ui.components.Formatters

private fun formatCleanNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorDialog(
    clients: List<ClientEntity>,
    allTransactions: List<TransactionEntity>,
    existing: TransactionEntity?,
    onSave: (
        existingId: String?,
        clientId: String,
        clientName: String,
        quantity: String,
        amount: Double,
        paidAmount: Double,
        dateIso: String,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedClientId by remember { mutableStateOf(existing?.clientId ?: clients.firstOrNull()?.id.orEmpty()) }
    var selectedClientName by remember { mutableStateOf(existing?.clientName ?: clients.firstOrNull()?.name.orEmpty()) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    var quantity by remember { mutableStateOf(existing?.quantity.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.amount?.let(::formatCleanNumber).orEmpty()) }
    var paidAmountText by remember {
        mutableStateOf(
            if (existing != null) formatCleanNumber(existing.effectivePaid) else "0"
        )
    }
    var dateIso by remember { mutableStateOf(existing?.dateIso ?: SupplierRepository.todayIso()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedTotal = amountText.trim().toDoubleOrNull() ?: 0.0
    val parsedPaid = (paidAmountText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val clampedPaid = if (parsedTotal > 0.0) parsedPaid.coerceAtMost(parsedTotal) else 0.0
    val remainingDue = (parsedTotal - clampedPaid).coerceAtLeast(0.0)
    val extraOverpayment = if (parsedTotal > 0.0) (parsedPaid - parsedTotal).coerceAtLeast(0.0) else 0.0

    val selectedClient = remember(clients, selectedClientId) {
        clients.firstOrNull { it.id == selectedClientId }
    }
    val selectedClientOldDue = remember(allTransactions, selectedClientId, existing?.id) {
        allTransactions
            .filter { it.clientId == selectedClientId && it.id != existing?.id && it.balanceDue > 0.0 }
            .sumOf { it.balanceDue }
    }
    val selectedClientCredit = (selectedClient?.creditBalance ?: 0.0).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Add Client Transaction" else "Edit Transaction",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (clients.isEmpty()) {
                    Text(
                        text = "No clients are saved yet. Add a client in the Clients section before recording a transaction.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = dropdownExpanded,
                        onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedClientName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Client Name") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("txn_client_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            clients.forEach { client ->
                                DropdownMenuItem(
                                    text = { Text(client.name) },
                                    onClick = {
                                        selectedClientId = client.id
                                        selectedClientName = client.name
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (existing == null && (selectedClientOldDue > 0.0 || selectedClientCredit > 0.0)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (selectedClientOldDue > 0.0) {
                                    Text(
                                        text = "Old balance due: ${Formatters.currency(selectedClientOldDue)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                if (selectedClientCredit > 0.0) {
                                    Text(
                                        text = "Available credit: ${Formatters.currency(selectedClientCredit)} (auto-applied if underpaid)",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantity (loads / tonnage)") },
                    placeholder = { Text("e.g., 2 loads or 14.5 tons") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_quantity_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Total Bill Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_amount_input")
                )

                // Paid / Partial Amount Input + Quick Chips
                OutlinedTextField(
                    value = paidAmountText,
                    onValueChange = {
                        paidAmountText = it
                        validationError = null
                    },
                    label = { Text("Amount Paid (₹)") },
                    placeholder = { Text("0, partial, full, or extra to clear old due") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_paid_amount_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = parsedPaid <= 0.0,
                        onClick = { paidAmountText = "0" },
                        label = { Text("Not Paid (₹0)", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = parsedTotal > 0.0 && parsedPaid == parsedTotal,
                        enabled = parsedTotal > 0.0,
                        onClick = {
                            if (parsedTotal > 0.0) {
                                paidAmountText = formatCleanNumber(parsedTotal)
                            }
                        },
                        label = { Text("Full Paid", maxLines = 1, softWrap = false) }
                    )
                }

                if (parsedTotal > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (extraOverpayment > 0.0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val statusText = when {
                            extraOverpayment > 0.0 ->
                                "Extra ${Formatters.currency(extraOverpayment)} → clears old pending balances first, leftover saved as Client Credit"
                            parsedPaid >= parsedTotal -> "Status: Paid in full"
                            parsedPaid > 0.0 -> "Status: Partial • Balance due ${Formatters.currency(remainingDue)}"
                            else -> "Status: Not Paid • Full ${Formatters.currency(parsedTotal)} due"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (extraOverpayment > 0.0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                DatePickerFieldButton(
                    selectedDateIso = dateIso,
                    placeholder = "Select date",
                    onDateSelected = { dateIso = it },
                    showDialog = showDatePicker,
                    onShowDialogChange = { showDatePicker = it },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = clients.isNotEmpty(),
                onClick = {
                    val amt = amountText.trim().toDoubleOrNull() ?: 0.0
                    val paid = paidAmountText.trim().toDoubleOrNull() ?: 0.0
                    when {
                        selectedClientId.isBlank() || selectedClientName.isBlank() -> {
                            validationError = "Please select a saved client."
                        }
                        quantity.isBlank() -> {
                            validationError = "Enter load or tonnage quantity."
                        }
                        amt <= 0.0 -> {
                            validationError = "Enter a valid bill amount greater than 0."
                        }
                        paid < 0.0 -> {
                            validationError = "Paid amount cannot be negative."
                        }
                        else -> {
                            onSave(
                                existing?.id,
                                selectedClientId,
                                selectedClientName,
                                quantity.trim(),
                                amt,
                                paid,
                                dateIso,
                                notes.trim()
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_transaction_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RecordPaymentDialog(
    txn: TransactionEntity,
    onRecordPayment: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var receivedText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val due = txn.balanceDue
    val parsedReceived = (receivedText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val extraAmount = (parsedReceived - due).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Record Payment",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = txn.clientName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Total Bill: ${Formatters.currency(txn.amount)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Already Paid: ${Formatters.currency(txn.effectivePaid)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Remaining Due: ${Formatters.currency(due)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                OutlinedTextField(
                    value = receivedText,
                    onValueChange = {
                        receivedText = it
                        errorText = null
                    },
                    label = { Text("Amount Received Now (₹)") },
                    placeholder = { Text("Partial, full, or extra amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("record_payment_amount_input")
                )

                if (extraAmount > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Extra ${Formatters.currency(extraAmount)} will clear older pending bills first, and any leftover will be saved as Client Credit.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { receivedText = formatCleanNumber(due) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Fill Full Due (${Formatters.currency(due)})")
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = receivedText.trim().toDoubleOrNull() ?: 0.0
                    when {
                        amt <= 0.0 -> errorText = "Enter an amount greater than 0."
                        else -> onRecordPayment(amt)
                    }
                },
                modifier = Modifier.testTag("confirm_record_payment_button")
            ) {
                Text("Save Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ExpenditureEditorDialog(
    existing: ExpenditureEntity?,
    onSave: (existingId: String?, dateIso: String, truckDriver: String, notes: String, amount: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var dateIso by remember { mutableStateOf(existing?.dateIso ?: SupplierRepository.todayIso()) }
    var truckDriver by remember { mutableStateOf(existing?.truckDriver.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.amount?.let(::formatCleanNumber).orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Log Truck Expenditure" else "Edit Expenditure",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DatePickerFieldButton(
                    selectedDateIso = dateIso,
                    placeholder = "Select date",
                    onDateSelected = { dateIso = it },
                    showDialog = showDatePicker,
                    onShowDialogChange = { showDatePicker = it },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = truckDriver,
                    onValueChange = { truckDriver = it },
                    label = { Text("Truck / Driver Details") },
                    placeholder = { Text("e.g., AP 04 XY 1234 — Ramesh") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exp_driver_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Load / Warehouse)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exp_notes_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payout Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exp_amount_input")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.trim().toDoubleOrNull() ?: 0.0
                    when {
                        truckDriver.isBlank() -> validationError = "Enter truck number or driver details."
                        amt <= 0.0 -> validationError = "Enter a valid payout amount greater than 0."
                        else -> onSave(existing?.id, dateIso, truckDriver.trim(), notes.trim(), amt)
                    }
                },
                modifier = Modifier.testTag("save_expenditure_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
