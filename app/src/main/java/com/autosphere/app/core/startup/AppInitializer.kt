package com.autosphere.app.core.startup

import android.util.Log
import com.autosphere.app.background.scheduler.QueueScheduler
import com.autosphere.app.core.common.ApplicationScope
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.SettingsRepository
import com.autosphere.app.domain.repository.ThemeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cold-start work that must happen off the main thread.
 *
 * Runs on the application scope rather than in `Application.onCreate` directly,
 * so a slow disk never delays the first frame.
 */
@Singleton
class AppInitializer @Inject constructor(
    private val themes: ThemeRepository,
    private val settings: SettingsRepository,
    private val config: ConfigRepository,
    private val scheduler: QueueScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {

    fun initialize() {
        scope.launch {
            // Each step is guarded independently, and the order runs from least
            // to most important.
            //
            // These used to share one `runCatching`. Because the steps are
            // sequential, a failure in the *first* — seeding themes, which is
            // cosmetic — skipped the two that matter: the global config row was
            // never created and the queue worker was never registered. The app
            // then looked fine but never automated anything, and the only trace
            // was a single log line. Any step failing here must not be able to
            // silently disable automation.
            step("seed themes") {
                themes.seedBuiltInThemes()
                settings.setSeededThemes(true)
            }

            // The "Global / Default" row must exist before Settings or the
            // worker can resolve anything against it.
            step("ensure global config") {
                config.ensureGlobalConfig()
            }

            // WorkManager persists its own schedule across reboots, but
            // re-registering here is what repairs the schedule after the user
            // clears app data or a "force stop" cancels pending work.
            step("register queue worker") {
                scheduler.schedule(config.getGlobalConfig())
            }
        }
    }

    /** Runs one startup step, logging and swallowing its failure. */
    private inline fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            Log.e(TAG, "Startup step '$name' failed; continuing", e)
        }
    }

    private companion object {
        const val TAG = "AppInitializer"
    }
}
