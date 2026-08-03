package com.autosphere.app.data.remote.meta

import android.content.Context
import com.autosphere.app.BuildConfig
import com.facebook.FacebookSdk
import com.facebook.login.LoginBehavior
import com.facebook.login.LoginManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the Facebook Login SDK lifecycle.
 *
 * ### Why the SDK rather than a hand-rolled Custom Tab
 * The web OAuth dialog (`facebook.com/vXX.X/dialog/oauth`) cannot redirect back
 * to a custom scheme: Meta's App Dashboard only accepts HTTPS in its Valid OAuth
 * Redirect URIs list, so `autosphere://oauth/meta` is rejected with
 * *"URL Blocked"*. Exchanging the resulting `code` for a token additionally
 * requires the **app secret**, which cannot live in an APK — anyone can unzip
 * it, and a leaked secret lets a third party mint tokens against the app.
 *
 * The Login SDK sidesteps both problems: it uses its own `fb<APP_ID>://`
 * redirect, performs the exchange inside Meta's infrastructure, and hands back a
 * **long-lived (~60 day) user access token** with no secret involved. When the
 * Facebook app is not installed it falls back to a Chrome Custom Tab, so the
 * user-facing flow is the intended one either way.
 *
 * ### Why initialization is lazy
 * The SDK's auto-init ContentProvider throws at process start when no App ID is
 * configured, which would make a fresh clone of this repo crash on launch.
 * Auto-init is disabled in the manifest and this class initializes on first use,
 * only once [isConfigured] holds.
 */
@Singleton
class MetaAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    val hasAppId: Boolean get() = BuildConfig.META_APP_ID.isNotBlank()

    /**
     * Mandatory since Login SDK v13 — initialization throws without it. It is
     * *not* the app secret; it only identifies the app and cannot mint tokens.
     */
    val hasClientToken: Boolean get() = BuildConfig.META_CLIENT_TOKEN.isNotBlank()

    /** True when the build carries both an App ID and a Client Token. */
    val isConfigured: Boolean get() = hasAppId && hasClientToken

    /**
     * Exactly what is missing, so the connect screen can say so instead of
     * showing a generic "not configured" that leaves the user guessing.
     */
    val configurationHint: String?
        get() = when {
            !hasAppId ->
                "No Meta App ID in this build. Add autosphere.metaAppId to gradle.properties."

            !hasClientToken ->
                "App ID ${BuildConfig.META_APP_ID} is set, but the Client Token is missing. " +
                    "Copy it from developers.facebook.com → your app → Settings → Advanced → " +
                    "Client Token, then add autosphere.metaClientToken to gradle.properties."

            else -> null
        }

    /**
     * Permissions requested at login.
     *
     * `instagram_content_publish` is the one that actually allows posting and
     * requires Meta App Review before users outside the app's test accounts can
     * grant it. The rest are needed just to discover which Page and Instagram
     * account the token can reach.
     */
    val permissions: List<String> = listOf(
        "public_profile",
        "instagram_basic",
        "instagram_content_publish",
        "pages_show_list",
        "pages_read_engagement",
    )

    /** Instagram publishing needs the Page permissions too, so the sets match. */
    val instagramPermissions: List<String> = permissions

    @Volatile
    private var initialized = false

    /**
     * Initializes the SDK on demand. Returns false when the build is not
     * configured, so callers can show a helpful message instead of launching a
     * login that would fail with an opaque SDK error.
     */
    @Synchronized
    fun ensureInitialized(): Boolean {
        if (!isConfigured) return false
        if (initialized) return true

        FacebookSdk.setApplicationId(BuildConfig.META_APP_ID)
        FacebookSdk.setClientToken(BuildConfig.META_CLIENT_TOKEN)
        // Off by default: AutoSphere has no reason to send analytics to Meta,
        // and enabling it silently would be a privacy decision made for the user.
        FacebookSdk.setAutoLogAppEventsEnabled(false)
        // fullyInitialize() rather than the deprecated sdkInitialize(Context):
        // the SDK already has the context from its ContentProvider, and this
        // overload is the one that completes deferred initialization.
        FacebookSdk.fullyInitialize()

        // The property has a private setter; the builder-style method is the
        // public entry point.
        LoginManager.getInstance().setLoginBehavior(LOGIN_BEHAVIOUR)
        initialized = true
        return true
    }

    /**
     * Clears the SDK's cached session. Called on disconnect so the next login
     * shows the account chooser instead of silently reusing the old identity —
     * essential when the user is adding a *second* account.
     */
    fun logOut() {
        if (initialized) {
            runCatching { LoginManager.getInstance().logOut() }
        }
    }

    private companion object {
        /**
         * Hand off to the installed Facebook app, falling back to a Chrome
         * Custom Tab when it is absent.
         *
         * ### This REQUIRES a registered key hash
         * App-to-app login sends the APK's signing key hash to Meta, which
         * rejects the request outright unless that exact hash is registered in
         * the App Dashboard — failing with *"This app has no Android key hashes
         * configured"*. Note that the fallback does **not** rescue this: a
         * rejected hash is a definitive answer from Meta, not an "app missing"
         * condition, so the SDK stops rather than retrying over the web.
         *
         * A hash is needed per signing key: the debug keystore, the release
         * keystore, and — if the app ships through Play App Signing — a third
         * one taken from the Play Console, since Google re-signs the upload with
         * a key that exists on no developer machine.
         *
         * Switch to [LoginBehavior.WEB_ONLY] to bypass all of that; the Custom
         * Tab flow authenticates against Meta's web dialog and needs no hash.
         */
        val LOGIN_BEHAVIOUR = LoginBehavior.NATIVE_WITH_FALLBACK
    }
}
