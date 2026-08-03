package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.MetaConnection

/** A publish that succeeded. */
data class PublishResult(
    val remotePostId: String,
    val permalink: String?,
)

/** A Facebook Page the user administers, with its linked IG Business account. */
data class MetaPageOption(
    val pageId: String,
    val pageName: String,
    val instagramBusinessAccountId: String?,
    val instagramUsername: String?,
    /** Instagram profile picture, falling back to the Page's picture. */
    val avatarUrl: String? = null,
)

/**
 * Publishing to Meta.
 *
 * Instagram publishing is a deliberate two-step server-side flow:
 *   1. `POST /{ig-user-id}/media` creates a *container* from a public image URL.
 *   2. `POST /{ig-user-id}/media_publish` publishes that container.
 *
 * Implementations must treat those as one atomic operation from the caller's
 * point of view — a created-but-unpublished container is invisible to the user
 * and expires on its own after 24 hours.
 */
interface PublishingRepository {

    /**
     * Exchanges an access token for the account metadata we need: the user, the
     * Pages they administer, and each Page's linked IG Business account.
     */
    suspend fun fetchAccountOptions(accessToken: String): AppResult<List<MetaPageOption>>

    /** Resolves the token owner's id/name — used right after OAuth. */
    suspend fun fetchTokenOwner(accessToken: String): AppResult<MetaConnection>

    /**
     * Publishes an image post to Instagram.
     *
     * @param accessToken the **owning account's** token, passed explicitly.
     *   Reading it from a single shared slot instead would make every account
     *   publish with whichever one logged in most recently — silently posting to
     *   the wrong feed once a second account exists.
     * @param imageUrl must be a publicly reachable HTTPS JPEG. Instagram fetches
     *   it itself; there is no byte-upload path for photos.
     */
    suspend fun publishInstagramImage(
        accessToken: String,
        igUserId: String,
        imageUrl: String,
        caption: String,
    ): AppResult<PublishResult>

    /** Publishes a text post to a Facebook Page (Instagram has no text-only posts). */
    suspend fun publishFacebookText(
        accessToken: String,
        pageId: String,
        message: String,
    ): AppResult<PublishResult>
}
