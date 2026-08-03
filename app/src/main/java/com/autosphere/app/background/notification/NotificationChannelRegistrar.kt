package com.autosphere.app.background.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.autosphere.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notification channel IDs.
 *
 * Three separate channels so the user can mute "post published" confirmations
 * while still receiving "approval required" and failure alerts — muting a single
 * catch-all channel would silence the alerts that actually need action.
 *
 * Channel *importance* is fixed at creation time; changing it later requires a
 * new channel ID, so these values are effectively part of the app's contract.
 */
object NotificationChannels {
    const val PUBLISH_SUCCESS = "autosphere.publish_success"
    const val APPROVAL_REQUIRED = "autosphere.approval_required"
    const val FAILURES = "autosphere.failures"
}

/**
 * Creates every notification channel on startup. Creating an existing channel is
 * a no-op, so calling this on each cold start is safe and keeps the channel set
 * correct after an app update.
 */
@Singleton
class NotificationChannelRegistrar @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun registerAll() {
        val manager = NotificationManagerCompat.from(context)

        manager.createNotificationChannel(
            NotificationChannel(
                NotificationChannels.PUBLISH_SUCCESS,
                context.getString(R.string.channel_publish_name),
                // Low: informational confirmation, should not interrupt.
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.channel_publish_description)
                setShowBadge(false)
            },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                NotificationChannels.APPROVAL_REQUIRED,
                context.getString(R.string.channel_approval_name),
                // Default: the queue is blocked until the user reviews the draft.
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_approval_description)
            },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                NotificationChannels.FAILURES,
                context.getString(R.string.channel_errors_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_errors_description)
            },
        )
    }
}
