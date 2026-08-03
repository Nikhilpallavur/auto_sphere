package com.autosphere.app.di

import android.content.Context
import com.autosphere.app.BuildConfig
import com.autosphere.app.core.network.NetworkMonitor
import com.autosphere.app.data.remote.ai.GeminiApi
import com.autosphere.app.data.remote.ai.OpenAiApi
import com.autosphere.app.data.remote.ai.OpenAiCompatibleApi
import com.autosphere.app.data.remote.interceptor.CacheHeaderInterceptor
import com.autosphere.app.data.remote.interceptor.OfflineCacheInterceptor
import com.autosphere.app.data.remote.interceptor.RetryInterceptor
import com.autosphere.app.data.remote.meta.MetaGraphApi
import com.autosphere.app.domain.model.AiProviderType
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** Long-running generation calls: OpenAI, Gemini, Kimi, Ollama. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AiClient

/** Short, chatty Meta Graph calls — and the image pipeline that shares its pool. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MetaClient

/**
 * HTTP stack.
 *
 * ### Why two clients
 * One client served both surfaces, which meant Meta Graph calls inherited the
 * 120-second read timeout that exists purely because DALL·E takes 20-40s to draw
 * a picture. Fetching the account list on a dead network therefore hung the UI
 * for two full minutes before failing. The two workloads have genuinely opposite
 * requirements, so they get genuinely different clients — while still sharing one
 * [ConnectionPool] so this is two configurations, not two networking stacks.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    /**
     * Shared across both clients so a Graph call can reuse a socket the AI client
     * opened to the same host, and so idle connections are pooled once rather
     * than twice. Five minutes of keep-alive covers a whole queue pass, which is
     * the difference between one TLS handshake and a dozen.
     */
    @Provides
    @Singleton
    fun provideConnectionPool(): ConnectionPool =
        ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_MINUTES, TimeUnit.MINUTES)

    /**
     * Disk cache for Graph reads. Lives in `cacheDir`, which is app-private and
     * excluded from cloud backup by default — this matters because Graph URLs
     * carry the access token in their query string and therefore in the cache key.
     */
    @Provides
    @Singleton
    fun provideHttpCache(@ApplicationContext context: Context): Cache =
        Cache(File(context.cacheDir, HTTP_CACHE_DIR), HTTP_CACHE_BYTES)

    @Provides
    @Singleton
    @AiClient
    fun provideAiClient(pool: ConnectionPool): OkHttpClient = baseClient(pool)
        // Image generation is slow — DALL·E routinely takes 20-40s, and the
        // default 10s read timeout would abort every single request.
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        // Bounds the whole call including retries. Without it a stalled provider
        // could hold a queue slot indefinitely, since the read timeout only
        // covers the gap between two bytes, not total duration.
        .callTimeout(180, TimeUnit.SECONDS)
        // Repeating a generation request is safe: the worst case is a wasted API
        // credit. Nothing here posts to a public account.
        .addInterceptor(RetryInterceptor { true })
        .build()

    @Provides
    @Singleton
    @MetaClient
    fun provideMetaClient(
        pool: ConnectionPool,
        cache: Cache,
        networkMonitor: NetworkMonitor,
    ): OkHttpClient = baseClient(pool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .cache(cache)
        // Application interceptor: runs before the cache is consulted, so it can
        // redirect a read to disk when there is no network.
        .addInterceptor(OfflineCacheInterceptor(networkMonitor))
        // GET-only retry. `media_publish` and `{pageId}/feed` are not idempotent:
        // if the response is lost after the server processed it, retrying posts
        // twice to a real public account. RetryInterceptor still retries those on
        // ConnectException/UnknownHostException, where the socket never opened
        // and the request provably never arrived.
        .addInterceptor(RetryInterceptor { request -> request.method == "GET" })
        // Network interceptor: rewrites the response Meta actually sent, which is
        // where `no-store` has to be replaced for anything to cache at all.
        .addNetworkInterceptor(CacheHeaderInterceptor())
        .build()

    @Provides
    @Singleton
    fun provideOpenAiApi(@AiClient client: OkHttpClient, json: Json): OpenAiApi =
        Retrofit.Builder()
            .baseUrl(OpenAiApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenAiApi::class.java)

    /**
     * OpenAI-compatible client (OpenAI, Kimi, Ollama).
     *
     * Every call supplies an absolute `@Url`, so the base URL below is only the
     * placeholder Retrofit demands at build time and is never actually used.
     * That is what lets one client serve a base URL the user types at runtime.
     */
    @Provides
    @Singleton
    fun provideOpenAiCompatibleApi(
        @AiClient client: OkHttpClient,
        json: Json,
    ): OpenAiCompatibleApi =
        Retrofit.Builder()
            .baseUrl(OpenAiApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenAiCompatibleApi::class.java)

    @Provides
    @Singleton
    fun provideGeminiApi(@AiClient client: OkHttpClient, json: Json): GeminiApi =
        Retrofit.Builder()
            .baseUrl(AiProviderType.GEMINI.defaultBaseUrl!!)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiApi::class.java)

    @Provides
    @Singleton
    fun provideMetaGraphApi(@MetaClient client: OkHttpClient, json: Json): MetaGraphApi =
        Retrofit.Builder()
            .baseUrl(MetaGraphApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MetaGraphApi::class.java)

    /** Settings both clients share; each then applies its own timeouts. */
    private fun baseClient(pool: ConnectionPool): OkHttpClient.Builder =
        OkHttpClient.Builder()
            .connectionPool(pool)
            .retryOnConnectionFailure(true)
            .apply {
                if (BuildConfig.DEBUG) {
                    // HEADERS, never BODY: request bodies and query strings here
                    // carry the user's API key and Meta access token, and logcat is
                    // readable by anyone with adb.
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        },
                    )
                }
            }

    private const val MAX_IDLE_CONNECTIONS = 8
    private const val KEEP_ALIVE_MINUTES = 5L

    private const val HTTP_CACHE_DIR = "http_cache"
    private const val HTTP_CACHE_BYTES = 10L * 1024 * 1024
}
