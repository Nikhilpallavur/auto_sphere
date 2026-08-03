package com.autosphere.app.domain.model

import java.time.Instant

/** Which network an account publishes to. */
enum class SocialPlatform(val displayName: String) {
    INSTAGRAM("Instagram"),
    FACEBOOK_PAGE("Facebook Page"),
    ;

    companion object {
        fun fromName(name: String?): SocialPlatform =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: INSTAGRAM
    }
}

/**
 * One connected publishing destination.
 *
 * ### The token is not here
 * [oauthTokenKey] is a *lookup key* into
 * [com.autosphere.app.data.local.prefs.SecureStorage], never the token itself.
 * Room rows end up in exports, debug dumps and `toString()` output; access
 * tokens must not. Holding a key here means the database can describe an account
 * completely without ever containing a credential.
 */
data class SocialAccount(
    val id: String,
    val platform: SocialPlatform,
    val profileName: String,
    val avatarUrl: String? = null,
    val oauthTokenKey: String,
    val usesCustomConfig: Boolean = false,
    /** Instagram Business account id or Page id used when publishing. */
    val remoteUserId: String? = null,
    val pageId: String? = null,
    val tokenExpiresAt: Instant? = null,
    val isActive: Boolean = true,
    val createdAt: Instant = Instant.now(),
) {
    /** "@handle" for Instagram, plain name otherwise. */
    val displayHandle: String
        get() = when (platform) {
            SocialPlatform.INSTAGRAM -> if (profileName.startsWith("@")) profileName else "@$profileName"
            SocialPlatform.FACEBOOK_PAGE -> profileName
        }

    fun isTokenExpired(now: Instant): Boolean = tokenExpiresAt?.isBefore(now) == true

    val canPublish: Boolean get() = isActive && !remoteUserId.isNullOrBlank()

    companion object {
        /** Builds the SecureStorage key that holds this account's access token. */
        fun tokenKeyFor(accountId: String): String = "meta_access_token_$accountId"

        /** Builds the SecureStorage key that holds an AI API key for a scope. */
        fun apiKeyAliasFor(scope: String, provider: AiProviderType): String =
            "ai_api_key_${scope}_${provider.name.lowercase()}"

        /** Scope name used for global (non-account-specific) configuration. */
        const val GLOBAL_SCOPE = "global"
    }
}
