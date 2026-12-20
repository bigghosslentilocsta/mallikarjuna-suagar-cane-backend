package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllSnapshot(): List<ClientEntity>

    @Query("SELECT * FROM clients WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ClientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ClientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ClientEntity)

    @Query("UPDATE clients SET creditBalance = :creditBalance WHERE id = :id")
    suspend fun updateCreditBalance(id: String, creditBalance: Double)

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM clients")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateIso DESC, createdAt DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateIso DESC, createdAt DESC")
    suspend fun getAllSnapshot(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE clientId = :clientId AND isPaid = 0 ORDER BY dateIso ASC, createdAt ASC")
    suspend fun getPendingByClientOldestFirst(clientId: String): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TransactionEntity)

    @Update
    suspend fun update(item: TransactionEntity)

    @Query("UPDATE transactions SET isPaid = :isPaid, paidAmount = :paidAmount WHERE id = :id")
    suspend fun updatePaymentProgress(id: String, isPaid: Boolean, paidAmount: Double)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface ExpenditureDao {
    @Query("SELECT * FROM expenditures ORDER BY dateIso DESC, createdAt DESC")
    fun observeAll(): Flow<List<ExpenditureEntity>>

    @Query("SELECT * FROM expenditures ORDER BY dateIso DESC, createdAt DESC")
    suspend fun getAllSnapshot(): List<ExpenditureEntity>

    @Query("SELECT * FROM expenditures WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExpenditureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ExpenditureEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ExpenditureEntity)

    @Query("DELETE FROM expenditures WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM expenditures")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history_logs ORDER BY timestamp DESC")
    suspend fun getAllSnapshot(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryEntity)

    @Query("DELETE FROM history_logs")
    suspend fun clearAll()
}

@Dao
interface OwnerAccountDao {
    @Query("SELECT * FROM owner_account WHERE id = 1 LIMIT 1")
    fun observeOwner(): Flow<OwnerAccountEntity?>

    @Query("SELECT * FROM owner_account WHERE id = 1 LIMIT 1")
    suspend fun getOwner(): OwnerAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(owner: OwnerAccountEntity)
}
