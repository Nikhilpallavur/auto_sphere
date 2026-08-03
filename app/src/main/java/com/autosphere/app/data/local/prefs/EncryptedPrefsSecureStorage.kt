package com.autosphere.app.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [SecureStorage] backed by Jetpack Security's [EncryptedSharedPreferences].
 *
 * Values are encrypted with AES-256-GCM under a master key held in the Android
 * Keystore — hardware-backed on devices with a TEE/StrongBox. The key never
 * leaves the Keystore and is not extractable, so the on-disk file is useless on
 * any other device (which is exactly why it is excluded from cloud backup in
 * `data_extraction_rules.xml`).
 *
 * ### Why creation is lazy and guarded
 * Building the prefs does Keystore I/O and must not run on the main thread. It
 * can also *fail permanently*: if the master key is invalidated — device restore,
 * lock-screen credential reset, or an OEM Keystore bug — every read throws and
 * stays throwing. Rather than crash the app on launch (or worse, inside a
 * background Worker), we detect that once, delete the unreadable file, and start
 * clean. The cost is that the user re-authenticates; the alternative is an app
 * that cannot be opened at all.
 */
@Singleton
class EncryptedPrefsSecureStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : SecureStorage {

    private val initMutex = Mutex()

    /**
     * Broadcast of mutated keys. Replay is unnecessary because [observeHasKey]
     * reads the current value on subscribe; the buffer just prevents a slow
     * collector from blocking a write.
     */
    private val changes = MutableSharedFlow<String>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile
    private var cached: SharedPreferences? = null

    private suspend fun prefs(): SharedPreferences =
        cached ?: initMutex.withLock {
            cached ?: withContext(io) { createPrefs() }.also { cached = it }
        }

    private fun createPrefs(): SharedPreferences = try {
        buildEncryptedPrefs()
    } catch (e: Throwable) {
        // Unrecoverable key state. Wipe and rebuild rather than bricking the app.
        Log.e(TAG, "Encrypted prefs unreadable; resetting secure storage", e)
        deletePrefsFile()
        buildEncryptedPrefs()
    }

    private fun buildEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            AppConstants.SECURE_PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private fun deletePrefsFile() {
        runCatching {
            context.deleteSharedPreferences(AppConstants.SECURE_PREFS_FILE)
            // deleteSharedPreferences does not always remove the backing file on
            // older OEM builds; remove it directly as a fallback.
            File(context.applicationInfo.dataDir, "shared_prefs/${AppConstants.SECURE_PREFS_FILE}.xml")
                .takeIf { it.exists() }
                ?.delete()
        }
    }

    override suspend fun getString(key: String): String? = withContext(io) {
        runCatching { prefs().getString(key, null) }.getOrNull()
    }

    override suspend fun putString(key: String, value: String) = withContext(io) {
        // commit(), not apply(): a background Worker may be killed the instant
        // after it stores a refreshed token, and apply()'s async write would
        // lose it.
        prefs().edit().putString(key, value).commit()
        changes.tryEmit(key)
        Unit
    }

    override suspend fun remove(key: String) = withContext(io) {
        prefs().edit().remove(key).commit()
        changes.tryEmit(key)
        Unit
    }

    override suspend fun contains(key: String): Boolean = withContext(io) {
        runCatching { prefs().contains(key) }.getOrDefault(false)
    }

    override suspend fun clear() = withContext(io) {
        prefs().edit().clear().commit()
        changes.tryEmit(ALL_KEYS)
        Unit
    }

    /**
     * Emits presence for [key], re-checking on every write.
     *
     * ### Why not a SharedPreferences change listener
     * [EncryptedSharedPreferences] hands the **encrypted** key name to
     * `OnSharedPreferenceChangeListener`, so comparing it against the plaintext
     * key never matches. A listener-based implementation therefore emits once at
     * subscribe time and then goes silent forever — which looked exactly like
     * "the key saved but the UI never noticed".
     *
     * Every mutation goes through this class, so an in-process signal is both
     * sufficient and reliable.
     */
    override fun observeHasKey(key: String): Flow<Boolean> = flow {
        emit(contains(key))
        changes
            .filter { changed -> changed == key || changed == ALL_KEYS }
            .collect { emit(contains(key)) }
    }.flowOn(io).distinctUntilChanged()

    private companion object {
        const val TAG = "SecureStorage"

        /** Sentinel meaning "everything changed" — emitted by [clear]. */
        const val ALL_KEYS = "__all__"
    }
}
