package com.autosphere.app.data.remote.interceptor

import com.autosphere.app.core.network.NetworkMonitor
import com.autosphere.app.core.network.NetworkStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Opt-in HTTP caching.
 *
 * The two properties under test pull in opposite directions and both matter:
 * account metadata *must* cache so the app opens offline, and the publish-flow
 * polling endpoint *must not*, because a cached status freezes the poll.
 */
class CacheControlInterceptorsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val online = MutableStateFlow(NetworkStatus.Unknown)

    private val fakeMonitor = object : NetworkMonitor {
        override val status: StateFlow<NetworkStatus> get() = online
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        online.value = NetworkStatus.Unknown
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client() = OkHttpClient.Builder()
        .cache(Cache(tempFolder.newFolder(), 1024L * 1024))
        .addInterceptor(OfflineCacheInterceptor(fakeMonitor))
        .addNetworkInterceptor(CacheHeaderInterceptor())
        .build()

    private fun cacheableGet(path: String) = Request.Builder()
        .url(server.url(path))
        .header(CACHEABLE_HEADER, "300")
        .build()

    private fun plainGet(path: String) = Request.Builder().url(server.url(path)).build()

    @Test
    fun `an opted-in response is served from cache on the second call`() {
        // Graph sends no-store on everything; without the rewrite nothing caches.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("{}").setHeader("Cache-Control", "no-store"),
        )

        val http = client()
        http.newCall(cacheableGet("/me/accounts")).execute().close()
        val second = http.newCall(cacheableGet("/me/accounts")).execute()

        assertEquals(200, second.code)
        assertNotNull("second call should have been served from cache", second.cacheResponse)
        assertNull(second.networkResponse)
        assertEquals(1, server.requestCount)
        second.close()
    }

    @Test
    fun `the container-status poll is never cached`() {
        // The load-bearing negative case. containerStatus is polled in a loop
        // until Instagram reports the upload finished — a cached first answer
        // would leave that loop reading IN_PROGRESS forever and break publishing.
        repeat(2) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status_code":"IN_PROGRESS"}"""))
        }

        val http = client()
        http.newCall(plainGet("/17841/container")).execute().close()
        val second = http.newCall(plainGet("/17841/container")).execute()

        assertNull("polling endpoints must never be cached", second.cacheResponse)
        assertEquals(2, server.requestCount)
        second.close()
    }

    @Test
    fun `an opted-in response is served from cache while offline`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"data":[]}""")
                .setHeader("Cache-Control", "no-store"),
        )

        val http = client()
        http.newCall(cacheableGet("/me/accounts")).execute().close()

        online.value = NetworkStatus.Offline
        val offlineResponse = http.newCall(cacheableGet("/me/accounts")).execute()

        assertEquals(200, offlineResponse.code)
        assertEquals("""{"data":[]}""", offlineResponse.body?.string())
        assertEquals("no request should have left the device", 1, server.requestCount)
        offlineResponse.close()
    }

    @Test
    fun `the marker header never reaches the server`() {
        server.enqueue(MockResponse().setResponseCode(200))

        client().newCall(cacheableGet("/me")).execute().close()

        assertNull(server.takeRequest().getHeader(CACHEABLE_HEADER))
    }
}
