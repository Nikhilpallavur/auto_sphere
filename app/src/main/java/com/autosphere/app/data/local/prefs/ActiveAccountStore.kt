package com.autosphere.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.activeAccountDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "autosphere_active_account",
)

/**
 * Which account the UI is currently scoped to.
 *
 * `null` means **Global / Default** — every tab shows all accounts and Settings
 * edits the global config.
 *
 * This is a view-state concern, not automation state: the background worker
 * always processes *every* active account regardless of what is selected here.
 * Mixing the two would mean closing the app on one account silently stopped the
 * others.
 *
 * Kept in its own DataStore file so a corrupt preferences write can never take
 * the user's automation settings down with it.
 */
@Singleton
class ActiveAccountStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    val activeAccountId: Flow<String?> =
        context.activeAccountDataStore.data.map { it[KEY_ACTIVE_ACCOUNT_ID] }

    suspend fun get(): String? = activeAccountId.first()

    suspend fun setActiveAccount(accountId: String?) {
        context.activeAccountDataStore.edit { prefs ->
            if (accountId == null) {
                prefs.remove(KEY_ACTIVE_ACCOUNT_ID)
            } else {
                prefs[KEY_ACTIVE_ACCOUNT_ID] = accountId
            }
        }
    }

    /**
     * Clears the selection when the selected account is gone, so the switcher
     * cannot end up pointing at a deleted row and showing an empty queue with
     * no explanation.
     */
    suspend fun clearIfMatches(accountId: String) {
        if (get() == accountId) setActiveAccount(null)
    }

    private companion object {
        val KEY_ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
    }
}
