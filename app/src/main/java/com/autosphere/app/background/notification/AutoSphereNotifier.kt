package com.autosphere.app.background.notification

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.autosphere.app.MainActivity
import com.autosphere.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue

/**
 * Posts the user-facing alerts for background activity.
 *
 * Every method is a no-op when notifications are blocked, rather than throwing —
 * these are called from a Worker, and a `SecurityException` there would fail the
 * whole queue pass over a cosmetic concern.
 */
@Singleton
class AutoSphereNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val manager = NotificationManagerCompat.from(context)

    fun notifyPublished(promptId: String, caption: String, permalink: String?) {
        post(
            id = notificationId(promptId, OFFSET_PUBLISHED),
            channelId = NotificationChannels.PUBLISH_SUCCESS,
            title = "Posted to Instagram",
            body = caption.singleLinePreview(),
            // Tapping goes to the live post when we know its URL, and to the app
            // otherwise.
            intent = permalink?.let { Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it)) }
                ?: launchIntent(),
        )
    }

    fun notifyApprovalRequired(promptId: String, caption: String) {
        post(
            id = notificationId(promptId, OFFSET_APPROVAL),
            channelId = NotificationChannels.APPROVAL_REQUIRED,
            title = "A post is ready for review",
            body = caption.singleLinePreview(),
            intent = launchIntent(),
        )
    }

    fun notifyFailure(promptId: String, message: String) {
        post(
            id = notificationId(promptId, OFFSET_FAILURE),
            channelId = NotificationChannels.FAILURES,
            title = "AutoSphere couldn't post",
            body = message,
            intent = launchIntent(),
        )
    }

    fun notifyTokenExpiring(daysLeft: Long) {
        post(
            id = ID_TOKEN_EXPIRY,
            channelId = NotificationChannels.FAILURES,
            title = "Reconnect Meta soon",
            body = "Your Meta connection expires in $daysLeft day(s). " +
                "Automation stops until you reconnect.",
            intent = launchIntent(),
        )
    }

    private fun post(
        id: Int,
        channelId: String,
        title: String,
        body: String,
        intent: Intent,
    ) {
        if (!canPost()) return

        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching { manager.notify(id, notification) }
    }

    private fun canPost(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        // POST_NOTIFICATIONS only exists on API 33+; ContextCompat returns
        // GRANTED on older releases, so no version branch is needed.
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun launchIntent(): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    /**
     * Stable per-prompt id so a retry replaces its previous notification instead
     * of stacking a new one for every attempt.
     */
    private fun notificationId(promptId: String, offset: Int): Int =
        (promptId.hashCode().absoluteValue % 100_000) + offset

    private fun String.singleLinePreview(limit: Int = 120): String =
        replace('\n', ' ').trim().let { if (it.length <= limit) it else it.take(limit - 1) + "…" }

    private companion object {
        const val OFFSET_PUBLISHED = 100_000
        const val OFFSET_APPROVAL = 200_000
        const val OFFSET_FAILURE = 300_000
        const val ID_TOKEN_EXPIRY = 9_001
    }
}
