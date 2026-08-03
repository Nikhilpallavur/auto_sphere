package com.autosphere.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A content theme. Built-in themes are re-seeded on every cold start (upsert, so
 * edits to a *copy* survive) while user-created themes are only ever written by
 * the user.
 */
@Entity(tableName = "themes")
data class ThemeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,

    /** Appended to every media prompt tagged with this theme. */
    val styleSuffix: String,

    /** Prepended to every caption instruction — fixes the account's voice. */
    val captionTone: String,

    /** JSON-encoded `List<String>`. */
    val defaultHashtags: String,

    val isBuiltIn: Boolean,
)
