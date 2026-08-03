package com.autosphere.app.background.scheduler

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.autosphere.app.background.worker.QueueProcessorWorker
import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.AutomationSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import java.time.Duration
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the WorkManager registration for the queue processor.
 *
 * Nothing else in the app enqueues work, so "is automation running?" has exactly
 * one answer and one place to change it.
 */
@Singleton
class QueueScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /**
     * Registers (or updates) the periodic pass.
     *
     * The interval comes from the **global** config even when accounts override
     * other settings: WorkManager supports one periodic registration per unique
     * name, and the pass itself iterates every account. Each account's posting
     * window is applied inside the pass instead.
     *
     * - `NetworkType.CONNECTED` — every pass makes AI and Graph API calls, so
     *   running offline would only burn attempts.
     * - `setRequiresBatteryNotLow` — image generation plus uploads is expensive;
     *   it is not worth the last 15% of someone's battery.
     * - `UPDATE` keeps the existing schedule's elapsed time when only the
     *   interval changed, instead of restarting the period from zero.
     */
    fun schedule(config: AutomationConfig) {
        val intervalMinutes = config.checkIntervalMinutes
            .coerceAtLeast(AutomationSettings.MIN_INTERVAL_MINUTES)

        val request = PeriodicWorkRequestBuilder<QueueProcessorWorker>(
            Duration.ofMinutes(intervalMinutes),
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            AppConstants.WORK_NAME_QUEUE_PROCESSOR,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel() {
        workManager.cancelUniqueWork(AppConstants.WORK_NAME_QUEUE_PROCESSOR)
    }

    /**
     * Immediate one-off pass for the "Run now" button.
     *
     * Enqueued as separate unique work with `KEEP`, so hammering the button
     * cannot stack up concurrent passes racing over the same rows. The
     * [QueueProcessorWorker.KEY_MANUAL] flag is what tells the pass to ignore
     * each account's posting window; without it the button did nothing whenever
     * the user happened to press it outside their own schedule.
     */
    fun runNow() {
        val request = OneTimeWorkRequestBuilder<QueueProcessorWorker>()
            .setInputData(workDataOf(QueueProcessorWorker.KEY_MANUAL to true))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()

        workManager.enqueueUniqueWork(
            WORK_NAME_RUN_NOW,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** True while a manual pass is queued or executing — drives the spinner. */
    fun observeRunNowInProgress(): Flow<Boolean> =
        workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME_RUN_NOW)
            .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }

    /**
     * Emits the outcome of each manual pass that finishes after [since].
     *
     * WorkManager replays the last result to every new subscriber, so a screen
     * opening tomorrow would otherwise be told about a run from today. Callers
     * pass the moment they started caring — normally ViewModel construction —
     * and anything older is ignored.
     */
    fun observeRunNowResults(since: Long): Flow<String> =
        workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME_RUN_NOW)
            .mapNotNull { infos ->
                val info = infos.lastOrNull() ?: return@mapNotNull null
                if (!info.state.isFinished) return@mapNotNull null

                val finishedAt = info.outputData.getLong(QueueProcessorWorker.KEY_FINISHED_AT, 0L)
                val message = info.outputData.getString(QueueProcessorWorker.KEY_RESULT_MESSAGE)

                when {
                    message == null -> null
                    // A failed pass carries no timestamp, so fall back to showing
                    // it — losing a failure message is worse than repeating one.
                    info.state == WorkInfo.State.FAILED -> message
                    finishedAt > since -> message
                    else -> null
                }
            }
            .distinctUntilChanged()

    private companion object {
        const val WORK_NAME_RUN_NOW = "autosphere_queue_run_now"
    }
}
