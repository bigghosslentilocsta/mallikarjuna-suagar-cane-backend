package com.example.data.sync

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

class SyncSessionStore private constructor(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(loadStatus())
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()
    private val statusListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != KEY_TOKEN) _status.value = loadStatus()
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(statusListener)
    }

    @Synchronized
    fun saveToken(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val packed = ByteBuffer.allocate(cipher.iv.size + encrypted.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()
        preferences.edit().putString(KEY_TOKEN, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    @Synchronized
    fun getToken(): String? {
        val encoded = preferences.getString(KEY_TOKEN, null) ?: return null
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > GCM_IV_BYTES) { "Saved cloud session is invalid." }
        val buffer = ByteBuffer.wrap(packed)
        val iv = ByteArray(GCM_IV_BYTES)
        buffer.get(iv)
        val encrypted = ByteArray(buffer.remaining())
        buffer.get(encrypted)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    @Synchronized
    fun clearToken() {
        preferences.edit().remove(KEY_TOKEN).apply()
    }

    @Synchronized
    fun markPending() {
        updateStatus {
            it.copy(pending = true, lastError = null, changeVersion = it.changeVersion + 1)
        }
    }

    @Synchronized
    fun setError(message: String?) {
        updateStatus { it.copy(lastError = message) }
    }

    @Synchronized
    fun markSynced(expectedVersion: Long, timestamp: Long): Boolean {
        val current = _status.value
        if (current.changeVersion != expectedVersion) return false
        updateStatus {
            it.copy(
                pending = false,
                initialSyncComplete = true,
                lastSyncedAt = timestamp,
                lastError = null
            )
        }
        return true
    }

    private fun updateStatus(transform: (CloudSyncStatus) -> CloudSyncStatus) {
        val updated = transform(_status.value)
        preferences.edit()
            .putBoolean(KEY_PENDING, updated.pending)
            .putBoolean(KEY_INITIAL_SYNCED, updated.initialSyncComplete)
            .putLong(KEY_LAST_SYNCED, updated.lastSyncedAt)
            .putString(KEY_LAST_ERROR, updated.lastError)
            .putLong(KEY_CHANGE_VERSION, updated.changeVersion)
            .apply()
        _status.value = updated
    }

    private fun loadStatus() = CloudSyncStatus(
        pending = preferences.getBoolean(KEY_PENDING, false),
        initialSyncComplete = preferences.getBoolean(KEY_INITIAL_SYNCED, false),
        lastSyncedAt = preferences.getLong(KEY_LAST_SYNCED, 0L),
        lastError = preferences.getString(KEY_LAST_ERROR, null),
        changeVersion = preferences.getLong(KEY_CHANGE_VERSION, 0L)
    )

    private fun getOrCreateKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        @Volatile
        private var instance: SyncSessionStore? = null

        fun get(context: Context): SyncSessionStore = instance ?: synchronized(this) {
            instance ?: SyncSessionStore(context.applicationContext).also { instance = it }
        }

        private const val PREFS_NAME = "mallikarjuna_cloud_sync"
        private const val KEY_TOKEN = "encrypted_access_token"
        private const val KEY_PENDING = "pending"
        private const val KEY_INITIAL_SYNCED = "initial_sync_complete"
        private const val KEY_LAST_SYNCED = "last_synced_at"
        private const val KEY_LAST_ERROR = "last_error"
        private const val KEY_CHANGE_VERSION = "change_version"
        private const val KEY_ALIAS = "mallikarjuna_sync_token"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}
