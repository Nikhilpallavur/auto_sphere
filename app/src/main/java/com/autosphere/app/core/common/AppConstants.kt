package com.autosphere.app.core.common

/**
 * Cross-cutting constants. Anything provider-specific (base URLs, scopes) lives
 * next to its own data source; only genuinely app-wide values belong here.
 */
object AppConstants {

    /** Room database file name. */
    const val DATABASE_NAME = "autosphere.db"

    /** EncryptedSharedPreferences file name — mirrored in the backup rules XML. */
    const val SECURE_PREFS_FILE = "autosphere_secure_prefs"

    /** Plain (non-secret) preferences: theme mode, onboarding flags, etc. */
    const val USER_PREFS_FILE = "autosphere_user_prefs"

    /**
     * Instagram's Content Publishing API allows 50 published posts per rolling
     * 24 hours per account. The scheduler must respect this or the API starts
     * rejecting containers.
     */
    const val INSTAGRAM_DAILY_PUBLISH_LIMIT = 50

    /** Unique name for the periodic queue-processing work. */
    const val WORK_NAME_QUEUE_PROCESSOR = "autosphere_queue_processor"
}
