package com.autosphere.app.data.remote.meta

import android.net.Uri
import com.autosphere.app.BuildConfig
import com.autosphere.app.presentation.oauth.OAuthRedirectBus

/**
 * Meta OAuth configuration.
 *
 * ### Why the implicit flow
 * The authorization-code flow requires the app **secret** to exchange the code
 * for a token. Shipping a secret inside an APK is not a secret — anyone can
 * unzip and read it, and Meta treats a leaked secret as grounds for disabling
 * the app. With no backend to hold it, the code flow is simply unavailable to
 * us, so we request `response_type=token` and receive the access token directly
 * in the redirect fragment.
 *
 * The trade-off is token lifetime: implicit-flow tokens are short-lived (roughly
 * one to two hours), which is not enough for unattended background posting. Two
 * ways out, both of which the app supports:
 *
 *  1. **Facebook Login for Android SDK** — issues long-lived (~60 day) tokens on
 *     device without ever exposing the secret. This is the right answer for
 *     production, and is a drop-in replacement for [buildAuthorizationUrl] plus
 *     the redirect handling; nothing above the repository layer changes.
 *  2. **Paste a long-lived token** from Graph API Explorer / the Access Token
 *     Tool. This is how you test publishing today without App Review, and is
 *     wired up in Settings.
 */
object MetaOAuthConfig {

    /**
     * Meta App ID. Supplied at build time via `gradle.properties`
     * (`autosphere.metaAppId=...`) so it never has to be edited into source.
     * Empty means "not configured yet", which the connect screen surfaces
     * instead of opening a browser to a broken URL.
     */
    val appId: String get() = BuildConfig.META_APP_ID

    val isConfigured: Boolean get() = appId.isNotBlank()

    const val REDIRECT_URI = OAuthRedirectBus.META_REDIRECT_URI

    /**
     * Permissions requested at login.
     *
     * `instagram_content_publish` is the one that actually allows posting, and
     * it requires Meta App Review before anyone outside your app's test users
     * can grant it.
     */
    val scopes = listOf(
        "instagram_basic",
        "instagram_content_publish",
        "pages_show_list",
        "pages_read_engagement",
        "pages_manage_posts",
    )

    /** Builds the login dialog URL opened in a Custom Tab. */
    fun buildAuthorizationUrl(state: String): Uri =
        Uri.parse("https://www.facebook.com/${MetaGraphApi.API_VERSION}/dialog/oauth")
            .buildUpon()
            .appendQueryParameter("client_id", appId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("state", state)
            .appendQueryParameter("response_type", "token")
            .appendQueryParameter("scope", scopes.joinToString(","))
            .build()

    /**
     * Parses the redirect.
     *
     * The token arrives in the URL **fragment** (`#access_token=...`), which is
     * never sent to a server — that is the whole point of the implicit flow.
     * Errors, by contrast, come back as ordinary query parameters.
     */
    fun parseRedirect(uri: Uri): MetaRedirectResult {
        uri.getQueryParameter("error")?.let { error ->
            val description = uri.getQueryParameter("error_description")
                ?: uri.getQueryParameter("error_reason")
                ?: error
            return MetaRedirectResult.Error(
                if (error == "access_denied") "Login was cancelled." else description,
            )
        }

        val fragment = uri.fragment.orEmpty()
        if (fragment.isBlank()) {
            return MetaRedirectResult.Error("The login response was empty. Please try again.")
        }

        val params = fragment.split("&")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null else Uri.decode(part.substring(0, idx)) to Uri.decode(part.substring(idx + 1))
            }
            .toMap()

        val token = params["access_token"]
            ?: return MetaRedirectResult.Error("No access token in the login response.")

        return MetaRedirectResult.Success(
            accessToken = token,
            state = params["state"] ?: uri.getQueryParameter("state"),
            expiresInSeconds = params["expires_in"]?.toLongOrNull(),
        )
    }
}

sealed interface MetaRedirectResult {

    data class Success(
        val accessToken: String,
        val state: String?,
        val expiresInSeconds: Long?,
    ) : MetaRedirectResult

    data class Error(val message: String) : MetaRedirectResult
}
