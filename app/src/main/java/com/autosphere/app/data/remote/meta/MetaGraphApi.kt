package com.autosphere.app.data.remote.meta

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// ---- Account discovery -----------------------------------------------------

@Serializable
data class MeDto(
    val id: String,
    val name: String? = null,
)

@Serializable
data class InstagramAccountDto(
    val id: String,
    val username: String? = null,
    @SerialName("profile_picture_url")
    val profilePictureUrl: String? = null,
)

/** Graph returns pictures wrapped in a `data` envelope. */
@Serializable
data class PictureDataDto(val url: String? = null)

@Serializable
data class PictureDto(val data: PictureDataDto? = null)

@Serializable
data class PageDto(
    val id: String,
    val name: String,
    val picture: PictureDto? = null,
    @SerialName("instagram_business_account")
    val instagramBusinessAccount: InstagramAccountDto? = null,
)

@Serializable
data class PagesResponseDto(
    val data: List<PageDto> = emptyList(),
)

// ---- Publishing ------------------------------------------------------------

/** Response of `POST /{ig-user-id}/media` — the container id, not a post yet. */
@Serializable
data class ContainerDto(val id: String)

/** Response of `POST /{ig-user-id}/media_publish` — the real media id. */
@Serializable
data class PublishedMediaDto(val id: String)

/**
 * Container readiness. Instagram downloads the image asynchronously, so a
 * container is not publishable the instant it is created.
 */
@Serializable
data class ContainerStatusDto(
    val id: String? = null,
    @SerialName("status_code")
    val statusCode: String? = null,
    @SerialName("status")
    val status: String? = null,
) {
    val isFinished: Boolean get() = statusCode == "FINISHED"
    val isError: Boolean get() = statusCode == "ERROR" || statusCode == "EXPIRED"
}

@Serializable
data class PermalinkDto(
    val id: String? = null,
    val permalink: String? = null,
)

@Serializable
data class PagePostDto(
    val id: String,
)

/**
 * Meta Graph API.
 *
 * Instagram publishing is intentionally two-phase — create a container, then
 * publish it — because Meta fetches the media from a URL we supply rather than
 * accepting an upload. There is no single-shot "post this photo" endpoint.
 */
interface MetaGraphApi {

    /**
     * The `X-AutoSphere-Cache` marker (`CACHEABLE_HEADER`) opts this response
     * into the HTTP disk cache for five minutes — see `CacheHeaderInterceptor`.
     * Token identity barely changes, and the cached copy is what lets the app
     * open usefully with no network.
     *
     * The header is spelled out rather than interpolated because Retrofit reads
     * these values by annotation reflection at proxy-creation time.
     */
    @Headers("X-AutoSphere-Cache: 300")
    @GET("me")
    suspend fun me(
        @Query("fields") fields: String = "id,name",
        @Query("access_token") accessToken: String,
    ): MeDto

    /**
     * The Pages this user administers, each with its linked Instagram Business
     * account. An IG account only appears here if it is a Business/Creator
     * account *and* linked to the Page — personal accounts never show up.
     */
    @Headers("X-AutoSphere-Cache: 300")
    @GET("me/accounts")
    suspend fun pages(
        // Avatars are pulled in the same call so the account switcher has an
        // image the moment an account is added, with no second round-trip.
        @Query("fields") fields: String =
            "id,name,picture{url},instagram_business_account{id,username,profile_picture_url}",
        @Query("access_token") accessToken: String,
    ): PagesResponseDto

    @FormUrlEncoded
    @POST("{igUserId}/media")
    suspend fun createImageContainer(
        @Path("igUserId") igUserId: String,
        @Field("image_url") imageUrl: String,
        @Field("caption") caption: String,
        @Field("access_token") accessToken: String,
    ): ContainerDto

    @GET("{containerId}")
    suspend fun containerStatus(
        @Path("containerId") containerId: String,
        @Query("fields") fields: String = "status_code,status",
        @Query("access_token") accessToken: String,
    ): ContainerStatusDto

    @FormUrlEncoded
    @POST("{igUserId}/media_publish")
    suspend fun publishContainer(
        @Path("igUserId") igUserId: String,
        @Field("creation_id") creationId: String,
        @Field("access_token") accessToken: String,
    ): PublishedMediaDto

    @GET("{mediaId}")
    suspend fun mediaPermalink(
        @Path("mediaId") mediaId: String,
        @Query("fields") fields: String = "permalink",
        @Query("access_token") accessToken: String,
    ): PermalinkDto

    @FormUrlEncoded
    @POST("{pageId}/feed")
    suspend fun publishPagePost(
        @Path("pageId") pageId: String,
        @Field("message") message: String,
        @Field("access_token") accessToken: String,
    ): PagePostDto

    companion object {
        /** Pinned Graph API version — Meta deprecates versions on a schedule. */
        const val API_VERSION = "v21.0"
        const val BASE_URL = "https://graph.facebook.com/$API_VERSION/"
    }
}
