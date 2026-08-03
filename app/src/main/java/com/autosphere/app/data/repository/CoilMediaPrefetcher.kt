package com.autosphere.app.data.repository

import android.content.Context
import android.util.Log
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.autosphere.app.domain.repository.MediaPrefetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [MediaPrefetcher] backed by the shared Coil [ImageLoader], so a prefetched
 * image and the one the review screen later requests hit the same disk cache
 * entry — a separate downloader would cache under a different key and prefetch
 * nothing useful.
 */
@Singleton
class CoilMediaPrefetcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader,
) : MediaPrefetcher {

    override fun prefetch(url: String) {
        if (url.isBlank()) return

        val request = ImageRequest.Builder(context)
            .data(url)
            // Disk only. This runs inside a background queue pass with no UI
            // attached, so populating the memory cache would hold a full-size
            // bitmap that nothing is going to draw.
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .listener(
                onError = { _, result ->
                    // Never fails the pass: a missing preview is a cosmetic loss,
                    // and the draft itself is already persisted and publishable.
                    Log.w(TAG, "Media prefetch failed", result.throwable)
                },
            )
            .build()

        imageLoader.enqueue(request)
    }

    private companion object {
        const val TAG = "MediaPrefetcher"
    }
}
