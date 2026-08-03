package com.autosphere.app.domain.repository

import com.autosphere.app.domain.model.AutomationSettings
import kotlinx.coroutines.flow.Flow

/** Non-secret user preferences, backed by DataStore. */
interface SettingsRepository {

    fun observeSettings(): Flow<AutomationSettings>

    suspend fun getSettings(): AutomationSettings

    suspend fun updateSettings(settings: AutomationSettings)

    /** True once the built-in themes have been seeded (first-run guard). */
    suspend fun hasSeededThemes(): Boolean

    suspend fun setSeededThemes(seeded: Boolean)
}
