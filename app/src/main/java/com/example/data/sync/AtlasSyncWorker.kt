package com.example.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

class AtlasSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sessionStore = SyncSessionStore.get(applicationContext)
        val api = try {
            MongoSyncApi.create()
        } catch (e: IllegalArgumentException) {
            sessionStore.setError(e.message ?: "Invalid Atlas API URL.")
            return Result.failure()
        }
        if (api == null) {
            sessionStore.setError("Cloud sync is not configured in this app build.")
            return Result.failure()
        }

        val token = try {
            sessionStore.getToken()
        } catch (e: Exception) {
            sessionStore.clearToken()
            sessionStore.setError("Saved cloud session is invalid. Sign in again to sync.")
            return Result.failure()
        }
        if (token.isNullOrBlank()) {
            sessionStore.setError("Sign in while the cloud server is available to authorize synchronization.")
            return Result.failure()
        }

        val database = AppDatabase.getInstance(applicationContext)
        val repository = com.example.data.repository.SupplierRepository(database, sessionStore)
        val state = sessionStore.status.value
        val authorization = "Bearer $token"

        return try {
            val local = repository.getLedgerSnapshot()
            if (!state.initialSyncComplete) {
                val remoteResponse = api.getSnapshot(authorization)
                if (sessionStore.status.value.changeVersion != state.changeVersion) {
                    return Result.retry()
                }

                if (!local.hasLedgerRecords() && remoteResponse.snapshot.hasLedgerRecords()) {
                    repository.replaceLedgerSnapshot(remoteResponse.snapshot.toEntities())
                    if (!sessionStore.markSynced(state.changeVersion, remoteResponse.syncedAt)) {
                        return Result.retry()
                    }
                } else {
                    val response = api.putSnapshot(
                        authorization,
                        SyncWriteRequest(LedgerSnapshotDto.fromEntities(local))
                    )
                    if (!sessionStore.markSynced(state.changeVersion, response.syncedAt)) {
                        return Result.retry()
                    }
                }
            } else if (state.pending) {
                val response = api.putSnapshot(
                    authorization,
                    SyncWriteRequest(LedgerSnapshotDto.fromEntities(local))
                )
                if (!sessionStore.markSynced(state.changeVersion, response.syncedAt)) {
                    return Result.retry()
                }
            } else if (!local.hasLedgerRecords()) {
                val remoteResponse = api.getSnapshot(authorization)
                if (remoteResponse.snapshot.hasLedgerRecords()) {
                    if (sessionStore.status.value.changeVersion != state.changeVersion) {
                        return Result.retry()
                    }
                    repository.replaceLedgerSnapshot(remoteResponse.snapshot.toEntities())
                }
                sessionStore.markSynced(state.changeVersion, remoteResponse.syncedAt)
            }
            Result.success()
        } catch (e: HttpException) {
            val message = if (e.code() == 401) {
                sessionStore.clearToken()
                "Cloud session expired. Sign in again to resume syncing."
            } else {
                "Atlas sync failed (HTTP ${e.code()}); local data is safe and will retry."
            }
            sessionStore.setError(message)
            if (e.code() == 401 || e.code() in 400..499) Result.failure() else Result.retry()
        } catch (e: IOException) {
            sessionStore.setError("Atlas server is unavailable; local data is safe and sync will retry.")
            Result.retry()
        } catch (e: Exception) {
            sessionStore.setError(e.message ?: "Atlas sync failed; local data is safe and will retry.")
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "mallikarjuna_atlas_sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<AtlasSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
