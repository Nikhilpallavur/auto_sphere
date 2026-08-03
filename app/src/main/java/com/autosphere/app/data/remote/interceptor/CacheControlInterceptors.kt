package com.autosphere.app.data.remote.interceptor

import com.autosphere.app.core.network.NetworkMonitor
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * Header a Retrofit method sets to opt **in** to response caching, with its
 * lifetime in seconds: `@Headers("$CACHEABLE_HEADER: 300")`.
 *
 * Opt-in rather than a blanket rule, because blanket caching would silently
 * break publishing: `MetaGraphApi.containerStatus` is polled in a loop until
 * Instagram reports the upload finished, and a cached first answer would leave
 * that loop reading "IN_PROGRESS" forever.
 */
const val CACHEABLE_HEADER = "X-AutoSphere-Cache"

/**
 * Turns the [CACHEABLE_HEADER] marker into real cache headers on the response.
 *
 * Must be installed as a **network** interceptor: it rewrites what OkHttp's cache
 * sees on the way in. The Graph API sends `no-store` on essentially everything,
 * so without this rewrite the cache stays permanently empty and the offline
 * fallback below has nothing to serve.
 */
class CacheHeaderInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val maxAgeSeconds = request.header(CACHEABLE_HEADER)?.toIntOrNull()

        // Marker is ours; it must never reach Meta's servers.
        val forwarded = request.newBuilder().removeHeader(CACHEABLE_HEADER).build()
        val response = chain.proceed(forwarded)

        if (maxAgeSeconds == null || !response.isSuccessful) return response

        return response.newBuilder()
            .removeHeader("Pragma")
            .removeHeader("Expires")
            // `private`: these bodies describe one user's account and must never be
            // treated as shareable, even though our cache is app-private anyway.
            .header("Cache-Control", "private, max-age=$maxAgeSeconds")
            .build()
    }
}

/**
 * Serves opted-in GETs from disk when there is no network.
 *
 * An **application** interceptor, so it runs before OkHttp decides whether it can
 * satisfy the request from cache. The effect is that opening the app in a tunnel
 * still shows your connected pages instead of an error card.
 *
 * Stale data is acceptable here and nowhere else: the endpoints that opt in
 * ([CACHEABLE_HEADER]) are account metadata that changes rarely, and a
 * week-old page list beats a blank screen. Anything whose staleness could cause
 * a wrong *write* — publish, container status — never opts in.
 */
class OfflineCacheInterceptor(
    private val networkMonitor: NetworkMonitor,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        val cacheable = request.header(CACHEABLE_HEADER) != null && request.method == "GET"
        if (!cacheable || networkMonitor.isOnline) return chain.proceed(request)

        val offlineRequest = request.newBuilder()
            .cacheControl(
                CacheControl.Builder()
                    .onlyIfCached()
                    .maxStale(MAX_STALE_DAYS, TimeUnit.DAYS)
                    .build(),
            )
            .build()

        val response = chain.proceed(offlineRequest)

        // OkHttp answers an unsatisfiable onlyIfCached request with a synthetic
        // 504. Replaying the original request turns that into the honest network
        // error the caller's AppError mapping already knows how to describe.
        return if (response.code == HTTP_GATEWAY_TIMEOUT) {
            response.close()
            chain.proceed(request)
        } else {
            response
        }
    }

    private companion object {
        const val MAX_STALE_DAYS = 7
        const val HTTP_GATEWAY_TIMEOUT = 504
    }
}
