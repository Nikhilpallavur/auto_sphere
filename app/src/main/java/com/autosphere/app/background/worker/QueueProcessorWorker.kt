package com.autosphere.app.background.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.autosphere.app.domain.usecase.ProcessQueueUseCase
import com.autosphere.app.domain.usecase.QueuePassSummary
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic background pass over the prompt queue.
 *
 * A [CoroutineWorker] rather than a foreground Service: WorkManager survives
 * process death and reboots, respects Doze, and is the only sanctioned way to do
 * unattended network work on modern Android.
 *
 * The Worker itself holds no logic — it exists to translate a
 * [com.autosphere.app.domain.usecase.QueuePassSummary] into a WorkManager
 * [Result], which keeps the pipeline testable without a WorkManager harness.
 */
@HiltWorker
class QueueProcessorWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val processQueue: ProcessQueueUseCase,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manual = inputData.getBoolean(KEY_MANUAL, false)

        return try {
            val summary = processQueue(manual = manual)

            Log.i(
                TAG,
                "Queue pass (manual=$manual): considered=${summary.considered} " +
                    "generated=${summary.generated} published=${summary.published} " +
                    "awaiting=${summary.awaitingApproval} failed=${summary.failed} " +
                    "skipped=${summary.skipReasons}",
            )

            when {
                // A manual pass reports its outcome instead of retrying. Retrying
                // would leave the unique work ENQUEUED through backoff, and
                // `ExistingWorkPolicy.KEEP` would then swallow every subsequent
                // press of the button while it sat there — the button would look
                // permanently stuck on "Running…".
                manual -> Result.success(summary.toOutputData())

                // Transient trouble (offline mid-pass, provider throttling). Ask
                // WorkManager to retry with its exponential backoff rather than
                // waiting a full period.
                summary.shouldRetry && runAttemptCount < MAX_RUN_ATTEMPTS -> Result.retry()

                else -> Result.success(summary.toOutputData())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Queue pass crashed", e)

            // A manual run surfaces the failure so the user is not left watching
            // a spinner resolve into nothing.
            if (manual) {
                return Result.failure(
                    workDataOf(KEY_RESULT_MESSAGE to "The queue pass failed. Please try again."),
                )
            }

            // failure() would stop this periodic work permanently; retry keeps
            // automation alive through a transient bug or a bad row.
            if (runAttemptCount < MAX_RUN_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    /**
     * The summary the UI needs, flattened into WorkManager's `Data`.
     *
     * [KEY_FINISHED_AT] lets an observer tell a pass that just completed from
     * the stale result WorkManager replays when a screen re-subscribes — without
     * it, opening the dashboard would show the outcome of a run from yesterday.
     */
    private fun QueuePassSummary.toOutputData() = workDataOf(
        KEY_RESULT_MESSAGE to describe(),
        KEY_PUBLISHED to published,
        KEY_AWAITING to awaitingApproval,
        KEY_FAILED to failed,
        KEY_FINISHED_AT to System.currentTimeMillis(),
    )

    companion object {
        /** Input flag: true when the user pressed "Run now". */
        const val KEY_MANUAL = "manual"

        /** Output: one line describing what the pass did, fit to show a user. */
        const val KEY_RESULT_MESSAGE = "result_message"

        const val KEY_PUBLISHED = "published"
        const val KEY_AWAITING = "awaiting"
        const val KEY_FAILED = "failed"

        /** Output: epoch millis the pass finished. */
        const val KEY_FINISHED_AT = "finished_at"

        private const val TAG = "QueueWorker"

        /** Beyond this, back off to the next scheduled period instead. */
        private const val MAX_RUN_ATTEMPTS = 3
    }
}
