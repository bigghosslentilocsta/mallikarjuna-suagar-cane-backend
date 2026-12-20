package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenditureEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.OwnerAccountEntity
import com.example.data.local.TransactionEntity
import com.example.data.security.PasswordHasher
import com.example.data.sync.LedgerEntities
import com.example.data.sync.SyncSessionStore
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed class RepoResult<out T> {
    data class Success<T>(val data: T, val notice: String? = null) : RepoResult<T>()
    data class Error(val message: String, val isUnauthorized: Boolean = false) : RepoResult<Nothing>()
}

class SupplierRepository(
    private val database: AppDatabase,
    private val syncSessionStore: SyncSessionStore
) {
    private val clientDao = database.clientDao()
    private val transactionDao = database.transactionDao()
    private val expenditureDao = database.expenditureDao()
    private val historyDao = database.historyDao()
    private val ownerDao = database.ownerAccountDao()

    @Volatile
    private var isSignedIn: Boolean = false

    val clientsFlow: Flow<List<ClientEntity>> = clientDao.observeAll()
    val transactionsFlow: Flow<List<TransactionEntity>> = transactionDao.observeAll()
    val expendituresFlow: Flow<List<ExpenditureEntity>> = expenditureDao.observeAll()
    val historyFlow: Flow<List<HistoryEntity>> = historyDao.observeAll()
    val ownerFlow: Flow<OwnerAccountEntity?> = ownerDao.observeOwner()

    suspend fun ensureDefaultOwnerSeeded() = withContext(Dispatchers.IO) {
        val existing = ownerDao.getOwner()
        if (existing == null || existing.passwordHash.isBlank() || existing.passwordSalt.isBlank()) {
            val salt = PasswordHasher.generateSalt()
            val initialSeed = String(charArrayOf('1', '2', '3', '4', '5', '6'))
            val hash = PasswordHasher.hashPassword(initialSeed, salt)
            ownerDao.upsert(
                OwnerAccountEntity(
                    id = 1,
                    username = "admin",
                    name = "Owner",
                    businessName = "Mallikarjuna Sugarcane Suppliers",
                    phone = "",
                    email = "",
                    address = "",
                    passwordHash = hash,
                    passwordSalt = salt
                )
            )
            syncSessionStore.markPending()
        }
    }

    suspend fun getLedgerSnapshot(): LedgerEntities = withContext(Dispatchers.IO) {
        val owner = ownerDao.getOwner() ?: error("Owner account is not available.")
        LedgerEntities(
            owner = owner,
            clients = clientDao.getAllSnapshot(),
            transactions = transactionDao.getAllSnapshot(),
            expenditures = expenditureDao.getAllSnapshot(),
            history = historyDao.getAllSnapshot()
        )
    }

    suspend fun replaceLedgerSnapshot(snapshot: LedgerEntities) = withContext(Dispatchers.IO) {
        database.withTransaction {
            clientDao.clearAll()
            clientDao.upsertAll(snapshot.clients)
            transactionDao.clearAll()
            transactionDao.upsertAll(snapshot.transactions)
            expenditureDao.clearAll()
            expenditureDao.upsertAll(snapshot.expenditures)
            historyDao.clearAll()
            historyDao.upsertAll(snapshot.history)
            ownerDao.upsert(snapshot.owner)
        }
    }

    fun clearSession() {
        isSignedIn = false
    }

    suspend fun login(username: String, password: String): RepoResult<OwnerAccountEntity> =
        withContext(Dispatchers.IO) {
            ensureDefaultOwnerSeeded()
            val cleanUser = username.trim()
            if (cleanUser.isEmpty() || password.isEmpty()) {
                return@withContext RepoResult.Error("Enter both username and password.")
            }
            val owner = ownerDao.getOwner()
                ?: return@withContext RepoResult.Error("Owner account unavailable.")
            val userOk = owner.username.equals(cleanUser, ignoreCase = true)
            val passOk = PasswordHasher.verifyPassword(password, owner.passwordSalt, owner.passwordHash)
            if (!userOk || !passOk) {
                return@withContext RepoResult.Error("Invalid username or password.")
            }
            isSignedIn = true
            RepoResult.Success(owner)
        }

    suspend fun updateCredentials(
        currentPassword: String,
        newUsername: String,
        newEmail: String,
        newPassword: String
    ): RepoResult<OwnerAccountEntity> = withContext(Dispatchers.IO) {
        val owner = ownerDao.getOwner()
            ?: return@withContext RepoResult.Error("Owner account not found.")
        if (currentPassword.isEmpty()) {
            return@withContext RepoResult.Error("Enter your current password.")
        }
        val validCurrent = PasswordHasher.verifyPassword(
            currentPassword,
            owner.passwordSalt,
            owner.passwordHash
        )
        if (!validCurrent) {
            return@withContext RepoResult.Error("Current password is incorrect.")
        }

        val cleanUsername = newUsername.trim().ifEmpty { owner.username }
        if (cleanUsername.length < 3) {
            return@withContext RepoResult.Error("Username must be at least 3 characters.")
        }
        val cleanEmail = newEmail.trim()

        val updatedSalt: String
        val updatedHash: String
        if (newPassword.isNotEmpty()) {
            if (newPassword.length < 8) {
                return@withContext RepoResult.Error("New password must be at least 8 characters.")
            }
            updatedSalt = PasswordHasher.generateSalt()
            updatedHash = PasswordHasher.hashPassword(newPassword, updatedSalt)
        } else {
            updatedSalt = owner.passwordSalt
            updatedHash = owner.passwordHash
        }

        val updated = owner.copy(
            username = cleanUsername,
            email = cleanEmail,
            passwordSalt = updatedSalt,
            passwordHash = updatedHash
        )
        ownerDao.upsert(updated)
        logHistory(
            eventType = "CREDENTIALS_UPDATED",
            title = "Account details updated",
            subtitle = "Username: $cleanUsername${if (cleanEmail.isNotBlank()) " • $cleanEmail" else ""}"
        )
        RepoResult.Success(updated, "Account details updated.")
    }

    suspend fun addClient(name: String, phone: String, address: String): RepoResult<ClientEntity> =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim()
            val cleanPhone = phone.trim()
            val cleanAddress = address.trim()
            if (cleanName.isEmpty()) {
                return@withContext RepoResult.Error("Client name is required.")
            }
            if (cleanPhone.isEmpty()) {
                return@withContext RepoResult.Error("Phone number is required.")
            }
            val entity = ClientEntity(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                phone = cleanPhone,
                address = cleanAddress
            )
            clientDao.upsert(entity)
            logHistory(
                eventType = "CLIENT_ADDED",
                title = "New client added",
                subtitle = "$cleanName • $cleanPhone",
                clientName = cleanName
            )
            RepoResult.Success(entity, "Client saved on this device; cloud sync is pending.")
        }

    suspend fun saveTransaction(
        existingId: String?,
        clientId: String,
        clientName: String,
        quantity: String,
        amount: Double,
        paidAmount: Double,
        dateIso: String,
        notes: String
    ): RepoResult<TransactionEntity> = withContext(Dispatchers.IO) {
        if (clientId.isBlank() || clientName.isBlank()) {
            return@withContext RepoResult.Error("Select a client from the saved Clients dropdown.")
        }
        if (quantity.isBlank()) {
            return@withContext RepoResult.Error("Enter quantity (loads or tonnage).")
        }
        if (amount <= 0.0) {
            return@withContext RepoResult.Error("Enter a valid amount greater than 0.")
        }
        if (paidAmount < 0.0) {
            return@withContext RepoResult.Error("Paid amount cannot be negative.")
        }

        val cleanDate = normalizeIsoDate(dateIso)
        val id = existingId ?: UUID.randomUUID().toString()
        val previous = existingId?.let { transactionDao.getById(it) }

        val clientRecord = clientDao.getById(clientId)
        val currentCredit = (clientRecord?.creditBalance ?: 0.0).coerceAtLeast(0.0)

        var appliedPaid = paidAmount.coerceAtMost(amount)
        var overflow = (paidAmount - amount).coerceAtLeast(0.0)
        var creditUsed = 0.0

        // When adding a new bill, auto-apply existing client credit if the bill still has a balance due
        if (existingId == null && currentCredit > 0.0 && appliedPaid < amount) {
            val remainingForBill = amount - appliedPaid
            creditUsed = minOf(currentCredit, remainingForBill)
            appliedPaid += creditUsed
            clientDao.updateCreditBalance(clientId, (currentCredit - creditUsed).coerceAtLeast(0.0))
        }

        val isFullyPaid = appliedPaid >= amount
        val statusLabel = when {
            isFullyPaid -> "Paid"
            appliedPaid > 0.0 -> "Partial (₹${appliedPaid.toLong()} paid)"
            else -> "Not Paid"
        }
        val entity = TransactionEntity(
            id = id,
            clientId = clientId,
            clientName = clientName,
            quantity = quantity.trim(),
            amount = amount,
            isPaid = isFullyPaid,
            dateIso = cleanDate,
            notes = notes.trim(),
            createdAt = previous?.createdAt ?: System.currentTimeMillis(),
            paidAmount = appliedPaid
        )
        transactionDao.upsert(entity)
        logHistory(
            eventType = if (existingId == null) "TRANSACTION_ADDED" else "TRANSACTION_EDITED",
            title = if (existingId == null) "Client transaction recorded" else "Transaction edited",
            subtitle = buildString {
                append("$clientName • ${entity.quantity} • $statusLabel")
                if (creditUsed > 0.0) append(" (used ₹${creditUsed.toLong()} credit)")
            },
            clientName = clientName,
            amount = amount,
            dateIso = cleanDate
        )

        val summaryParts = mutableListOf<String>()
        summaryParts.add(if (existingId == null) "Transaction saved." else "Transaction updated.")
        if (creditUsed > 0.0) {
            summaryParts.add("Applied ₹${creditUsed.toLong()} credit.")
        }

        // Apply any extra payment to older pending balances first, then leftover to client credit
        if (overflow > 0.0) {
            val (clearedTotal, creditedTotal) = applyOverflowPayment(
                clientId = clientId,
                clientName = clientName,
                excludeTxnId = id,
                overflowAmount = overflow
            )
            if (clearedTotal > 0.0) {
                summaryParts.add("Cleared ₹${clearedTotal.toLong()} old balance.")
            }
            if (creditedTotal > 0.0) {
                summaryParts.add("Added ₹${creditedTotal.toLong()} to credit.")
            }
        }

        RepoResult.Success(entity, summaryParts.joinToString(" "))
    }

    suspend fun recordClientPayment(
        txn: TransactionEntity,
        amountReceived: Double
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        if (amountReceived <= 0.0) {
            return@withContext RepoResult.Error("Enter a payment amount greater than 0.")
        }

        val currentDue = txn.balanceDue
        val appliedHere = minOf(currentDue, amountReceived)
        val newPaid = (txn.effectivePaid + appliedHere).coerceAtMost(txn.amount)
        val nowFullyPaid = newPaid >= txn.amount
        val remainingHere = (txn.amount - newPaid).coerceAtLeast(0.0)

        if (appliedHere > 0.0) {
            transactionDao.updatePaymentProgress(txn.id, nowFullyPaid, newPaid)
            logHistory(
                eventType = if (nowFullyPaid) "TRANSACTION_SETTLED" else "TRANSACTION_PARTIAL",
                title = if (nowFullyPaid) "Payment settled" else "Partial payment received",
                subtitle = if (nowFullyPaid) {
                    "${txn.clientName} • ${txn.quantity} • Fully paid"
                } else {
                    "${txn.clientName} • Total paid ₹${newPaid.toLong()}, due ₹${remainingHere.toLong()}"
                },
                clientName = txn.clientName,
                amount = appliedHere,
                dateIso = todayIso()
            )
        }

        val overflow = (amountReceived - appliedHere).coerceAtLeast(0.0)
        val summaryParts = mutableListOf<String>()
        if (nowFullyPaid && appliedHere > 0.0) {
            summaryParts.add("Bill settled.")
        } else if (appliedHere > 0.0) {
            summaryParts.add("Recorded ₹${appliedHere.toLong()} (Due: ₹${remainingHere.toLong()}).")
        }

        if (overflow > 0.0) {
            val (clearedTotal, creditedTotal) = applyOverflowPayment(
                clientId = txn.clientId,
                clientName = txn.clientName,
                excludeTxnId = txn.id,
                overflowAmount = overflow
            )
            if (clearedTotal > 0.0) {
                summaryParts.add("Cleared ₹${clearedTotal.toLong()} old balance.")
            }
            if (creditedTotal > 0.0) {
                summaryParts.add("Added ₹${creditedTotal.toLong()} to client credit.")
            }
        }

        RepoResult.Success(Unit, summaryParts.joinToString(" ").ifBlank { "Payment recorded." })
    }

    /**
     * Distributes extra payment across other pending bills (oldest first) for the same client.
     * Any leftover amount after all pending bills are settled is stored in client.creditBalance.
     * Returns Pair(totalClearedOnOtherBills, totalAddedToCredit).
     */
    private suspend fun applyOverflowPayment(
        clientId: String,
        clientName: String,
        excludeTxnId: String?,
        overflowAmount: Double
    ): Pair<Double, Double> {
        var remaining = overflowAmount
        var clearedTotal = 0.0

        val pendingBills = transactionDao.getPendingByClientOldestFirst(clientId)
            .filter { it.id != excludeTxnId && it.balanceDue > 0.0 }

        for (oldTxn in pendingBills) {
            if (remaining <= 0.0) break
            val payTowardOld = minOf(remaining, oldTxn.balanceDue)
            val updatedPaid = (oldTxn.effectivePaid + payTowardOld).coerceAtMost(oldTxn.amount)
            val settled = updatedPaid >= oldTxn.amount
            transactionDao.updatePaymentProgress(oldTxn.id, settled, updatedPaid)
            remaining -= payTowardOld
            clearedTotal += payTowardOld

            logHistory(
                eventType = if (settled) "TRANSACTION_SETTLED" else "TRANSACTION_PARTIAL",
                title = if (settled) "Old balance auto-cleared" else "Old balance reduced",
                subtitle = "$clientName • ${oldTxn.dateIso} (${oldTxn.quantity}) • Applied extra payment",
                clientName = clientName,
                amount = payTowardOld,
                dateIso = todayIso()
            )
        }

        var creditedTotal = 0.0
        if (remaining > 0.0) {
            val client = clientDao.getById(clientId)
            val newCredit = (client?.creditBalance ?: 0.0) + remaining
            clientDao.updateCreditBalance(clientId, newCredit)
            creditedTotal = remaining
            logHistory(
                eventType = "CLIENT_CREDIT_ADDED",
                title = "Client credit added",
                subtitle = "$clientName • Advance credit balance now ₹${newCredit.toLong()}",
                clientName = clientName,
                amount = remaining,
                dateIso = todayIso()
            )
        }

        return Pair(clearedTotal, creditedTotal)
    }

    suspend fun settleTransaction(txn: TransactionEntity): RepoResult<Unit> =
        recordClientPayment(txn, txn.balanceDue)

    suspend fun deleteTransaction(txn: TransactionEntity): RepoResult<Unit> = withContext(Dispatchers.IO) {
        transactionDao.deleteById(txn.id)
        logHistory(
            eventType = "TRANSACTION_DELETED",
            title = "Transaction deleted",
            subtitle = "${txn.clientName} • ${txn.quantity}",
            clientName = txn.clientName,
            amount = txn.amount,
            dateIso = todayIso()
        )
        RepoResult.Success(Unit, "Transaction deleted.")
    }

    suspend fun saveExpenditure(
        existingId: String?,
        dateIso: String,
        truckDriver: String,
        notes: String,
        amount: Double
    ): RepoResult<ExpenditureEntity> = withContext(Dispatchers.IO) {
        if (truckDriver.isBlank()) {
            return@withContext RepoResult.Error("Enter truck number or driver details.")
        }
        if (amount <= 0.0) {
            return@withContext RepoResult.Error("Enter a valid payout amount greater than 0.")
        }
        val cleanDate = normalizeIsoDate(dateIso)
        val id = existingId ?: UUID.randomUUID().toString()
        val previous = existingId?.let { expenditureDao.getById(it) }
        val entity = ExpenditureEntity(
            id = id,
            dateIso = cleanDate,
            truckDriver = truckDriver.trim(),
            notes = notes.trim(),
            amount = amount,
            createdAt = previous?.createdAt ?: System.currentTimeMillis()
        )
        expenditureDao.upsert(entity)
        logHistory(
            eventType = if (existingId == null) "EXPENDITURE_ADDED" else "EXPENDITURE_EDITED",
            title = if (existingId == null) "Truck expenditure logged" else "Truck expenditure edited",
            subtitle = "${entity.truckDriver}${if (entity.notes.isNotBlank()) " • ${entity.notes}" else ""}",
            amount = amount,
            dateIso = cleanDate
        )
        RepoResult.Success(entity, if (existingId == null) "Expenditure saved." else "Expenditure updated.")
    }

    suspend fun deleteExpenditure(exp: ExpenditureEntity): RepoResult<Unit> = withContext(Dispatchers.IO) {
        expenditureDao.deleteById(exp.id)
        logHistory(
            eventType = "EXPENDITURE_DELETED",
            title = "Truck expenditure deleted",
            subtitle = exp.truckDriver,
            amount = exp.amount,
            dateIso = todayIso()
        )
        RepoResult.Success(Unit, "Expenditure deleted.")
    }

    private suspend fun logHistory(
        eventType: String,
        title: String,
        subtitle: String,
        clientName: String = "",
        amount: Double? = null,
        dateIso: String = todayIso()
    ) {
        historyDao.insert(
            HistoryEntity(
                id = UUID.randomUUID().toString(),
                eventType = eventType,
                title = title,
                subtitle = subtitle,
                clientName = clientName,
                amount = amount,
                dateIso = dateIso,
                timestamp = System.currentTimeMillis()
            )
        )
        syncSessionStore.markPending()
    }

    companion object {
        fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun currentMonthPrefix(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

        fun normalizeIsoDate(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length >= 10 && Regex("""\d{4}-\d{2}-\d{2}""").matches(trimmed.substring(0, 10))) {
                return trimmed.substring(0, 10)
            }
            return todayIso()
        }
    }
}
