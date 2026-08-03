package com.autosphere.app.domain.repository

/**
 * Downloads generated media into the on-device cache while its URL is still valid.
 *
 * ### Why the queue pass needs this
 * Generated image URLs expire in roughly an hour (`GeneratedDraft.mediaExpiresAt`).
 * The queue processor runs unattended — it can create a draft at 3am that nobody
 * opens until 9am, by which point the URL is dead and the review screen shows a
 * broken image with no way to recover it. Pulling the bytes down at generation
 * time means the preview outlives the URL.
 *
 * This deliberately changes **nothing** about publishing. Meta fetches the image
 * from the public URL server-side, so a local copy cannot make an expired draft
 * publishable; `isPublishable` and the expiry check in the publish path stay
 * exactly as they are. This is about the preview, which is the part a user sees.
 *
 * Implementations are fire-and-forget: a failed prefetch is not a failed
 * generation, and must never fail the pass.
 */
interface MediaPrefetcher {

    /** Warms the cache for [url]. Returns immediately; errors are swallowed. */
    fun prefetch(url: String)
}
