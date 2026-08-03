package com.autosphere.app.domain.model

import java.time.Duration
import java.time.Instant

/**
 * The user's linked Meta account.
 *
 * Only publicly-safe metadata belongs here — the access token itself never
 * leaves [com.autosphere.app.domain.repository.CredentialsRepository], so a
 * token can never be accidentally logged by a `toString()` on a UI state object.
 *
 * @property instagramBusinessAccountId the IG user id used for publishing. Only
 *   Instagram **Business/Creator** accounts linked to a Facebook Page have one;
 *   personal accounts cannot publish through the API at all.
 * @property expiresAt long-lived Meta tokens last ~60 days. Because there is no
 *   backend to refresh them, the app must warn the user before this passes or
 *   automation silently stops.
 */
data class MetaConnection(
    val userId: String,
    val userName: String?,
    val pageId: String?,
    val pageName: String?,
    val instagramBusinessAccountId: String?,
    val instagramUsername: String?,
    val expiresAt: Instant?,
    val connectedAt: Instant = Instant.now(),
) {
    val canPublishToInstagram: Boolean get() = !instagramBusinessAccountId.isNullOrBlank()

    fun isExpired(now: Instant): Boolean = expiresAt?.isBefore(now) == true

    /** Drives the "reconnect soon" nudge on the dashboard. */
    fun expiresWithin(now: Instant, window: Duration): Boolean =
        expiresAt?.isBefore(now.plus(window)) == true

    companion object {
        /** How far ahead of expiry we start nagging the user to reconnect. */
        val RENEWAL_WARNING_WINDOW: Duration = Duration.ofDays(7)
    }
}
