package com.example.data.sync

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import java.util.concurrent.TimeUnit

interface MongoSyncApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api/sync/snapshot")
    suspend fun getSnapshot(@Header("Authorization") authorization: String): SnapshotResponse

    @PUT("api/sync/snapshot")
    suspend fun putSnapshot(
        @Header("Authorization") authorization: String,
        @Body request: SyncWriteRequest
    ): SyncWriteResponse

    companion object {
        fun create(): MongoSyncApi? {
            val baseUrl = BuildConfig.API_BASE_URL.trim()
            if (baseUrl.isBlank()) return null
            require(baseUrl.startsWith("https://", ignoreCase = true)) {
                "The Atlas API base URL must use HTTPS."
            }
            val normalizedUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS)
                .callTimeout(120, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl(normalizedUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(MongoSyncApi::class.java)
        }
    }
}
