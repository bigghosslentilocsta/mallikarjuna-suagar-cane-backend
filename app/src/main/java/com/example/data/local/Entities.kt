package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "clients",
    indices = [Index(value = ["name"])]
)
data class ClientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val createdAt: Long = System.currentTimeMillis(),
    val creditBalance: Double = 0.0
)

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["clientId"]), Index(value = ["dateIso"])]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val clientId: String,
    val clientName: String,
    val quantity: String,
    val amount: Double,
    val isPaid: Boolean,
    val dateIso: String, // YYYY-MM-DD
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val paidAmount: Double = if (isPaid) amount else 0.0
) {
    val effectivePaid: Double get() = when {
        paidAmount > 0.0 -> paidAmount.coerceAtMost(amount)
        isPaid -> amount
        else -> 0.0
    }
    val balanceDue: Double get() = (amount - effectivePaid).coerceAtLeast(0.0)
    val isFullyPaid: Boolean get() = effectivePaid >= amount && amount > 0.0
    val isPartiallyPaid: Boolean get() = effectivePaid > 0.0 && effectivePaid < amount
}

@Entity(
    tableName = "expenditures",
    indices = [Index(value = ["dateIso"])]
)
data class ExpenditureEntity(
    @PrimaryKey val id: String,
    val dateIso: String, // YYYY-MM-DD
    val truckDriver: String,
    val notes: String,
    val amount: Double,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "history_logs",
    indices = [Index(value = ["timestamp"]), Index(value = ["dateIso"])]
)
data class HistoryEntity(
    @PrimaryKey val id: String,
    val eventType: String, // TRANSACTION_ADDED, TRANSACTION_EDITED, TRANSACTION_SETTLED, TRANSACTION_DELETED, EXPENDITURE_ADDED, EXPENDITURE_EDITED, EXPENDITURE_DELETED, CLIENT_ADDED
    val title: String,
    val subtitle: String,
    val clientName: String = "",
    val amount: Double? = null,
    val dateIso: String, // YYYY-MM-DD
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "owner_account")
data class OwnerAccountEntity(
    @PrimaryKey val id: Int = 1,
    val username: String,
    val name: String,
    val businessName: String,
    val phone: String,
    val email: String,
    val address: String,
    val passwordHash: String = "",
    val passwordSalt: String = ""
)
