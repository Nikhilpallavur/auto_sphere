package com.autosphere.app

import android.app.Application
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.autosphere.app.background.notification.NotificationChannelRegistrar
import com.autosphere.app.core.startup.AppInitializer
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import javax.inject.Provider

/**
 * Application entry point.
 *
 * Three responsibilities:
 *  1. Bootstraps Hilt for the whole process.
 *  2. Supplies WorkManager's [Configuration] so our Workers can be
 *     constructor-injected. The manifest removes WorkManager's own
 *     `androidx.startup` initializer, which makes WorkManager initialize
 *     on-demand using the factory provided here.
 *  3. Supplies Coil's singleton [ImageLoader], so every `AsyncImage` in the app
 *     shares one memory/disk cache and the connection pool — see [ImageModule]
 *     for why the defaults are unusable here.
 */
@HiltAndroidApp
class AutoSphereApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    /** Creates Workers annotated with `@HiltWorker` and injects their dependencies. */
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationChannelRegistrar: NotificationChannelRegistrar

    @Inject
    lateinit var appInitializer: AppInitializer

    /**
     * A [Provider] rather than a direct injection: Coil resolves this lazily on
     * the first image request, and going through a Provider means constructing
     * the loader (and opening its disk cache) never lands on the startup path.
     */
    @Inject
    lateinit var imageLoaderProvider: Provider<ImageLoader>

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.INFO)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoaderProvider.get()

    override fun onCreate() {
        // Installed before anything else so it can see the framework's own
        // startup work. Debug-only: the penalties are diagnostic, never fatal.
        if (BuildConfig.DEBUG) enableStrictMode()

        super.onCreate()
        // Channels must exist before the first notification is posted; registering
        // them here is cheap and idempotent.
        notificationChannelRegistrar.registerAll()

        // Theme seeding and WorkManager registration — dispatched to a background
        // scope so cold start is not blocked on disk I/O.
        appInitializer.initialize()
    }

    /**
     * Surfaces main-thread disk I/O and leaked cursors/streams in logcat.
     *
     * `penaltyLog` only — never `penaltyDeath`. This app touches EncryptedSharedPreferences
     * and the Room database on paths the Android framework itself sometimes runs
     * on the main thread, and crashing a developer build over a third-party
     * violation trains people to switch StrictMode off, which defeats the point.
     */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedSqlLiteObjects()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }
}
