package com.autosphere.app.data.remote.meta

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.flatMap
import com.autosphere.app.core.common.getOrNull
import com.autosphere.app.data.remote.apiCall
import com.autosphere.app.domain.model.MetaConnection
import com.autosphere.app.domain.repository.MetaPageOption
import com.autosphere.app.domain.repository.PublishResult
import com.autosphere.app.domain.repository.PublishingRepository
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MetaPublishingRepositoryImpl @Inject constructor(
    private val api: MetaGraphApi,
) : PublishingRepository {

    override suspend fun fetchAccountOptions(accessToken: String): AppResult<List<MetaPageOption>> =
        apiCall("fetch Meta pages") {
            api.pages(accessToken = accessToken)
        }.flatMap { response ->
            AppResult.Success(
                response.data.map { page ->
                    MetaPageOption(
                        pageId = page.id,
                        pageName = page.name,
                        instagramBusinessAccountId = page.instagramBusinessAccount?.id,
                        instagramUsername = page.instagramBusinessAccount?.username,
                        avatarUrl = page.instagramBusinessAccount?.profilePictureUrl
                            ?: page.picture?.data?.url,
                    )
                },
            )
        }

    override suspend fun fetchTokenOwner(accessToken: String): AppResult<MetaConnection> =
        apiCall("fetch Meta profile") {
            api.me(accessToken = accessToken)
        }.flatMap { me ->
            AppResult.Success(
                MetaConnection(
                    userId = me.id,
                    userName = me.name,
                    pageId = null,
                    pageName = null,
                    instagramBusinessAccountId = null,
                    instagramUsername = null,
                    expiresAt = null,
                ),
            )
        }

    /**
     * Full Instagram image publish.
     *
     * Three steps, and all three matter:
     *  1. Create the container from a public image URL.
     *  2. **Wait for Instagram to finish downloading that image.** Publishing a
     *     container still marked `IN_PROGRESS` fails — the single most common
     *     cause of "it worked in Postman but not from the app".
     *  3. Publish, then look up the permalink so the user can tap through.
     *
     * The permalink lookup is best-effort: if it fails the post is already live,
     * and reporting a failure at that point would be a lie that also causes a
     * duplicate retry.
     */
    override suspend fun publishInstagramImage(
        accessToken: String,
        igUserId: String,
        imageUrl: String,
        caption: String,
    ): AppResult<PublishResult> {
        val token = accessToken.takeIf { it.isNotBlank() } ?: return notConnected()

        return apiCall("create IG container") {
            api.createImageContainer(
                igUserId = igUserId,
                imageUrl = imageUrl,
                caption = caption,
                accessToken = token,
            )
        }.flatMap { container ->
            awaitContainerReady(container.id, token).flatMap {
                apiCall("publish IG container") {
                    api.publishContainer(
                        igUserId = igUserId,
                        creationId = container.id,
                        accessToken = token,
                    )
                }
            }
        }.flatMap { published ->
            val permalink = apiCall("fetch permalink") {
                api.mediaPermalink(mediaId = published.id, accessToken = token)
            }.getOrNull()?.permalink

            AppResult.Success(
                PublishResult(remotePostId = published.id, permalink = permalink),
            )
        }
    }

    override suspend fun publishFacebookText(
        accessToken: String,
        pageId: String,
        message: String,
    ): AppResult<PublishResult> {
        val token = accessToken.takeIf { it.isNotBlank() } ?: return notConnected()

        return apiCall("publish Page post") {
            api.publishPagePost(pageId = pageId, message = message, accessToken = token)
        }.flatMap { post ->
            AppResult.Success(PublishResult(remotePostId = post.id, permalink = null))
        }
    }

    /**
     * Polls the container until Instagram reports `FINISHED`.
     *
     * Backs off linearly rather than hammering: a 1024x1024 JPEG usually lands
     * within a couple of seconds, but a slow origin takes longer. Running out of
     * polls is reported as retryable, not fatal — the container stays valid for
     * 24 hours, so the next queue pass can pick it up.
     */
    private suspend fun awaitContainerReady(
        containerId: String,
        token: String,
    ): AppResult<Unit> {
        repeat(MAX_STATUS_POLLS) { attempt ->
            delay(POLL_DELAY_MS * (attempt + 1))

            when (
                val status = apiCall("check container status") {
                    api.containerStatus(containerId = containerId, accessToken = token)
                }
            ) {
                is AppResult.Failure -> return status
                is AppResult.Success -> {
                    if (status.data.isFinished) return AppResult.Success(Unit)
                    if (status.data.isError) {
                        return AppResult.Failure(
                            AppError.Remote(
                                status.data.status
                                    ?: "Instagram could not download the generated image.",
                            ),
                        )
                    }
                }
            }
        }
        return AppResult.Failure(
            AppError.Network(
                userMessage = "Instagram is still processing the image. AutoSphere will retry.",
            ),
        )
    }

    private fun <T> notConnected(): AppResult<T> = AppResult.Failure(
        AppError.Auth(userMessage = "Connect your Meta account before publishing."),
    )

    private companion object {
        const val MAX_STATUS_POLLS = 6
        const val POLL_DELAY_MS = 1_500L
    }
}
