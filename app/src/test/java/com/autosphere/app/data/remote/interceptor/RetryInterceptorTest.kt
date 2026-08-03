package com.autosphere.app.data.remote.interceptor

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Behaviour of the transport-level retry.
 *
 * These run against a real socket rather than a mocked `Chain`, because the
 * property that matters most is **how many requests actually reached the
 * server** — and only a real server can count that.
 */
class RetryInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(allowResponseRetry: (Request) -> Boolean) = OkHttpClient.Builder()
        // Off, so the only retries observed are the interceptor's own.
        .retryOnConnectionFailure(false)
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .addInterceptor(RetryInterceptor(maxAttempts = 3, allowResponseRetry = allowResponseRetry))
        .build()

    private fun get(path: String = "/") = Request.Builder().url(server.url(path)).build()

    private fun post(path: String) = Request.Builder()
        .url(server.url(path))
        .post("creation_id=1".toRequestBody())
        .build()

    // ---- Retryable cases ---------------------------------------------------

    @Test
    fun `retries a GET through transient 503s and returns the eventual success`() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = client { true }.newCall(get()).execute()

        assertEquals(200, response.code)
        assertEquals("ok", response.body?.string())
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `retries 429 and honours a short Retry-After`() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "1"))
        server.enqueue(MockResponse().setResponseCode(200))

        val startedAt = System.currentTimeMillis()
        val response = client { true }.newCall(get()).execute()
        val elapsed = System.currentTimeMillis() - startedAt

        assertEquals(200, response.code)
        assertEquals(2, server.requestCount)
        // Proves the header drove the wait rather than our own sub-second backoff.
        assertTrue("waited ${elapsed}ms, expected >= 1000ms", elapsed >= 1_000)
    }

    @Test
    fun `gives up after maxAttempts and returns the last failure`() {
        repeat(4) { server.enqueue(MockResponse().setResponseCode(503)) }

        val response = client { true }.newCall(get()).execute()

        assertEquals(503, response.code)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `does not retry a 4xx that will fail identically`() {
        server.enqueue(MockResponse().setResponseCode(400))

        val response = client { true }.newCall(get()).execute()

        assertEquals(400, response.code)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `ignores an implausibly long Retry-After and hands the response back`() {
        // Beyond the interceptor's ceiling: waiting minutes inside a call is
        // WorkManager's job, not an interceptor's.
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "600"))

        val response = client { true }.newCall(get()).execute()

        assertEquals(429, response.code)
        assertEquals(1, server.requestCount)
    }

    // ---- The double-post guard --------------------------------------------

    @Test
    fun `a publish POST returning 503 is dispatched exactly once`() {
        // The whole reason the policy is a parameter. Meta's media_publish is
        // not idempotent: retrying after a lost response posts twice to a real
        // public account. The Meta client passes GET-only, so this POST must
        // never be repeated no matter how retryable the status code looks.
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200))

        val metaPolicy = client { request -> request.method == "GET" }
        val response = metaPolicy.newCall(post("/v21.0/17841/media_publish")).execute()

        assertEquals(503, response.code)
        assertEquals("the publish POST was retried — this double-posts", 1, server.requestCount)
    }

    @Test
    fun `a GET is still retried under the same GET-only policy`() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200))

        val response = client { request -> request.method == "GET" }.newCall(get()).execute()

        assertEquals(200, response.code)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `a POST is retried when the connection never opened`() {
        // Nothing was ever delivered, so repeating it cannot double-post. This
        // is the one case where retrying a publish POST is provably safe.
        //
        // A throwing interceptor rather than a dead socket: it pins the exception
        // type the policy actually keys on, and does not depend on how the OS
        // reports a refused connection.
        var attempts = 0
        val http = OkHttpClient.Builder()
            // Order matters: the retry interceptor must be *outside* the thrower,
            // so every attempt it makes passes through and is counted.
            .addInterceptor(
                RetryInterceptor(maxAttempts = 3, allowResponseRetry = { it.method == "GET" }),
            )
            .addInterceptor { _ ->
                attempts++
                throw ConnectException("connection refused")
            }
            .build()

        try {
            http.newCall(post("/v21.0/17841/media_publish")).execute()
        } catch (_: IOException) {
            // Expected: every attempt fails.
        }

        assertEquals("connect failures must still be retried for POSTs", 3, attempts)
    }

    @Test
    fun `a POST is not retried after an ambiguous timeout`() {
        // The dangerous middle ground: the request may well have been delivered
        // and processed, and only the response was lost. Repeating it here is
        // exactly how a draft gets posted twice.
        var attempts = 0
        val http = OkHttpClient.Builder()
            .addInterceptor(
                RetryInterceptor(maxAttempts = 3, allowResponseRetry = { it.method == "GET" }),
            )
            .addInterceptor { _ ->
                attempts++
                throw SocketTimeoutException("timeout")
            }
            .build()

        try {
            http.newCall(post("/v21.0/17841/media_publish")).execute()
        } catch (_: IOException) {
            // Expected.
        }

        assertEquals("an ambiguous timeout must not repeat a publish", 1, attempts)
    }

    @Test
    fun `a GET is retried after a timeout`() {
        var attempts = 0
        val http = OkHttpClient.Builder()
            .addInterceptor(
                RetryInterceptor(maxAttempts = 3, allowResponseRetry = { it.method == "GET" }),
            )
            .addInterceptor { _ ->
                attempts++
                throw SocketTimeoutException("timeout")
            }
            .build()

        try {
            http.newCall(get()).execute()
        } catch (_: IOException) {
            // Expected.
        }

        assertEquals(3, attempts)
    }
}
