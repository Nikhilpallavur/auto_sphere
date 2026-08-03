package com.autosphere.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.domain.model.AiProvider
import com.autosphere.app.domain.model.AutomationSettings
import com.autosphere.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = AppConstants.USER_PREFS_FILE,
)

/**
 * Non-secret preferences.
 *
 * DataStore rather than SharedPreferences because every read here happens on a
 * Flow the UI collects, and DataStore gives that natively without a change
 * listener bridge.
 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    override fun observeSettings(): Flow<AutomationSettings> =
        context.dataStore.data.map { it.toSettings() }

    override suspend fun getSettings(): AutomationSettings =
        context.dataStore.data.first().toSettings()

    override suspend fun updateSettings(settings: AutomationSettings) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = settings.enabled
            prefs[KEY_REQUIRE_APPROVAL] = settings.requireApproval
            prefs[KEY_INTERVAL_MINUTES] = settings.checkIntervalMinutes
            prefs[KEY_DAILY_LIMIT] = settings.dailyPostLimit
            prefs[KEY_AI_PROVIDER] = settings.aiProvider.name
            prefs[KEY_TEXT_MODEL] = settings.textModel
            prefs[KEY_IMAGE_MODEL] = settings.imageModel
        }
    }

    override suspend fun hasSeededThemes(): Boolean =
        context.dataStore.data.first()[KEY_SEEDED_THEMES] ?: false

    override suspend fun setSeededThemes(seeded: Boolean) {
        context.dataStore.edit { it[KEY_SEEDED_THEMES] = seeded }
    }

    private fun Preferences.toSettings(): AutomationSettings {
        val defaults = AutomationSettings()
        return AutomationSettings(
            enabled = this[KEY_ENABLED] ?: defaults.enabled,
            requireApproval = this[KEY_REQUIRE_APPROVAL] ?: defaults.requireApproval,
            checkIntervalMinutes = this[KEY_INTERVAL_MINUTES] ?: defaults.checkIntervalMinutes,
            dailyPostLimit = this[KEY_DAILY_LIMIT] ?: defaults.dailyPostLimit,
            aiProvider = this[KEY_AI_PROVIDER]
                ?.let { name -> runCatching { AiProvider.valueOf(name) }.getOrNull() }
                ?: defaults.aiProvider,
            textModel = this[KEY_TEXT_MODEL] ?: defaults.textModel,
            imageModel = this[KEY_IMAGE_MODEL] ?: defaults.imageModel,
        )
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("automation_enabled")
        val KEY_REQUIRE_APPROVAL = booleanPreferencesKey("require_approval")
        val KEY_INTERVAL_MINUTES = longPreferencesKey("check_interval_minutes")
        val KEY_DAILY_LIMIT = intPreferencesKey("daily_post_limit")
        val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        val KEY_TEXT_MODEL = stringPreferencesKey("text_model")
        val KEY_IMAGE_MODEL = stringPreferencesKey("image_model")
        val KEY_SEEDED_THEMES = booleanPreferencesKey("seeded_themes")
    }
}
