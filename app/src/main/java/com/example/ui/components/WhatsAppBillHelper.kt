package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.local.ClientEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.SupplierRepository

object WhatsAppBillHelper {

    /**
     * Returns only pending (unpaid or partially paid) transactions for the given client.
     */
    fun getPendingTransactions(
        clientId: String,
        allTransactions: List<TransactionEntity>
    ): List<TransactionEntity> {
        return allTransactions
            .filter { it.clientId == clientId && it.balanceDue > 0.0 }
            .sortedBy { it.dateIso }
    }

    fun getTotalBalanceDue(
        clientId: String,
        allTransactions: List<TransactionEntity>
    ): Double {
        return getPendingTransactions(clientId, allTransactions).sumOf { it.balanceDue }
    }

    /**
     * Builds the WhatsApp balance-only bill message containing Date, Quantity, Amount,
     * Amount Paid, Balance for each pending item, and the Total Due.
     */
    fun buildBalanceBillText(
        client: ClientEntity,
        pendingTransactions: List<TransactionEntity>
    ): String {
        val totalDue = pendingTransactions.sumOf { it.balanceDue }
        val today = Formatters.displayDate(SupplierRepository.todayIso())
        return buildString {
            appendLine("*Mallikarjuna Sugarcane Suppliers*")
            appendLine("Balance Bill - ${client.name}")
            appendLine("Generated: $today")
            appendLine("------------------------")
            pendingTransactions.forEachIndexed { index, txn ->
                appendLine("${index + 1}. Date: ${Formatters.displayDate(txn.dateIso)}")
                appendLine("   Quantity: ${txn.quantity}")
                appendLine("   Amount: ${Formatters.currency(txn.amount)}")
                appendLine("   Amount Paid: ${Formatters.currency(txn.effectivePaid)}")
                appendLine("   Balance: ${Formatters.currency(txn.balanceDue)}")
                if (index < pendingTransactions.lastIndex) {
                    appendLine()
                }
            }
            appendLine("------------------------")
            append("*Total Due: ${Formatters.currency(totalDue)}*")
        }
    }

    /**
     * Normalizes phone number digits for wa.me links.
     * Assumes Indian country code (91) for 10-digit mobile numbers.
     */
    private fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val digits = rawPhone.replace(Regex("[^0-9]"), "")
        return when {
            digits.length == 10 -> "91$digits"
            digits.length == 11 && digits.startsWith("0") -> "91${digits.substring(1)}"
            else -> digits
        }
    }

    /**
     * Opens WhatsApp chat directly with the pre-filled balance bill text.
     * Returns an error message if there is no balance due or no compatible app is found.
     */
    fun openWhatsAppBill(
        context: Context,
        client: ClientEntity,
        allTransactions: List<TransactionEntity>
    ): String? {
        val pending = getPendingTransactions(client.id, allTransactions)
        if (pending.isEmpty()) {
            return "${client.name} has no pending balance due."
        }

        val message = buildBalanceBillText(client, pending)
        val encodedMessage = Uri.encode(message)
        val normalizedPhone = normalizePhoneForWhatsApp(client.phone)

        // Open direct WhatsApp chat using wa.me deep link when phone number is present
        if (normalizedPhone.length >= 10) {
            val waUri = Uri.parse("https://wa.me/$normalizedPhone?text=$encodedMessage")
            val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(waIntent)
                return null
            } catch (_: ActivityNotFoundException) {
                // Fall through to generic share chooser below
            }
        }

        // Fallback: share sheet with pre-filled bill text
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(shareIntent, "Send Balance Bill").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            null
        } catch (_: ActivityNotFoundException) {
            "WhatsApp is not installed on this device."
        }
    }
}
