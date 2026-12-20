package com.example.data.sync

import com.squareup.moshi.JsonClass
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenditureEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.OwnerAccountEntity
import com.example.data.local.TransactionEntity

@JsonClass(generateAdapter = true)
data class ClientSyncDto(
    val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val createdAt: Long,
    val creditBalance: Double
) {
    fun toEntity() = ClientEntity(id, name, phone, address, createdAt, creditBalance)
}

@JsonClass(generateAdapter = true)
data class TransactionSyncDto(
    val id: String,
    val clientId: String,
    val clientName: String,
    val quantity: String,
    val amount: Double,
    val isPaid: Boolean,
    val dateIso: String,
    val notes: String,
    val createdAt: Long,
    val paidAmount: Double
) {
    fun toEntity() = TransactionEntity(
        id, clientId, clientName, quantity, amount, isPaid, dateIso, notes, createdAt, paidAmount
    )
}

@JsonClass(generateAdapter = true)
data class ExpenditureSyncDto(
    val id: String,
    val dateIso: String,
    val truckDriver: String,
    val notes: String,
    val amount: Double,
    val createdAt: Long
) {
    fun toEntity() = ExpenditureEntity(id, dateIso, truckDriver, notes, amount, createdAt)
}

@JsonClass(generateAdapter = true)
data class HistorySyncDto(
    val id: String,
    val eventType: String,
    val title: String,
    val subtitle: String,
    val clientName: String,
    val amount: Double?,
    val dateIso: String,
    val timestamp: Long
) {
    fun toEntity() = HistoryEntity(id, eventType, title, subtitle, clientName, amount, dateIso, timestamp)
}

@JsonClass(generateAdapter = true)
data class OwnerSyncDto(
    val id: Int,
    val username: String,
    val name: String,
    val businessName: String,
    val phone: String,
    val email: String,
    val address: String,
    val passwordHash: String,
    val passwordSalt: String
) {
    fun toEntity() = OwnerAccountEntity(
        id, username, name, businessName, phone, email, address, passwordHash, passwordSalt
    )
}

@JsonClass(generateAdapter = true)
data class LedgerSnapshotDto(
    val owner: OwnerSyncDto,
    val clients: List<ClientSyncDto>,
    val transactions: List<TransactionSyncDto>,
    val expenditures: List<ExpenditureSyncDto>,
    val history: List<HistorySyncDto>
) {
    fun hasLedgerRecords() = clients.isNotEmpty() || transactions.isNotEmpty() ||
        expenditures.isNotEmpty() || history.isNotEmpty()

    fun toEntities() = LedgerEntities(
        owner = owner.toEntity(),
        clients = clients.map(ClientSyncDto::toEntity),
        transactions = transactions.map(TransactionSyncDto::toEntity),
        expenditures = expenditures.map(ExpenditureSyncDto::toEntity),
        history = history.map(HistorySyncDto::toEntity)
    )

    companion object {
        fun fromEntities(entities: LedgerEntities) = LedgerSnapshotDto(
            owner = OwnerSyncDto(
                entities.owner.id,
                entities.owner.username,
                entities.owner.name,
                entities.owner.businessName,
                entities.owner.phone,
                entities.owner.email,
                entities.owner.address,
                entities.owner.passwordHash,
                entities.owner.passwordSalt
            ),
            clients = entities.clients.map {
                ClientSyncDto(it.id, it.name, it.phone, it.address, it.createdAt, it.creditBalance)
            },
            transactions = entities.transactions.map {
                TransactionSyncDto(
                    it.id, it.clientId, it.clientName, it.quantity, it.amount,
                    it.isFullyPaid, it.dateIso, it.notes, it.createdAt, it.effectivePaid
                )
            },
            expenditures = entities.expenditures.map {
                ExpenditureSyncDto(it.id, it.dateIso, it.truckDriver, it.notes, it.amount, it.createdAt)
            },
            history = entities.history.map {
                HistorySyncDto(
                    it.id, it.eventType, it.title, it.subtitle,
                    it.clientName, it.amount, it.dateIso, it.timestamp
                )
            }
        )
    }
}

data class LedgerEntities(
    val owner: OwnerAccountEntity,
    val clients: List<ClientEntity>,
    val transactions: List<TransactionEntity>,
    val expenditures: List<ExpenditureEntity>,
    val history: List<HistoryEntity>
) {
    fun hasLedgerRecords() = clients.isNotEmpty() || transactions.isNotEmpty() ||
        expenditures.isNotEmpty() || history.isNotEmpty()
}

@JsonClass(generateAdapter = true)
data class LoginRequest(val username: String, val password: String)

@JsonClass(generateAdapter = true)
data class LoginResponse(val token: String)

@JsonClass(generateAdapter = true)
data class SnapshotResponse(val snapshot: LedgerSnapshotDto, val syncedAt: Long)

@JsonClass(generateAdapter = true)
data class SyncWriteRequest(val snapshot: LedgerSnapshotDto)

@JsonClass(generateAdapter = true)
data class SyncWriteResponse(val syncedAt: Long)

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(val error: String)

data class CloudSyncStatus(
    val pending: Boolean = false,
    val initialSyncComplete: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null,
    val changeVersion: Long = 0L
)
