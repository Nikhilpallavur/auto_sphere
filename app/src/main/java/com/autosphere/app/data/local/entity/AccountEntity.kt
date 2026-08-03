package com.autosphere.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A connected publishing account.
 *
 * [oauthTokenKey] holds the *name of the SecureStorage entry* that contains the
 * access token — not the token. Keeping credentials out of Room is what lets the
 * database be backed up, exported and inspected without leaking anything: the
 * encrypted prefs file is explicitly excluded from cloud backup, the database is
 * not.
 */
@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["platformName"]),
        Index(value = ["isActive"]),
    ],
)
data class AccountEntity(
    @PrimaryKey val id: String,

    /** [com.autosphere.app.domain.model.SocialPlatform] name. */
    val platformName: String,

    /** Handle shown in the account switcher, e.g. "anime_feed". */
    val profileName: String,

    val avatarUrl: String?,

    /** SecureStorage key, never the token itself. */
    val oauthTokenKey: String,

    /**
     * When true the automation/AI settings come from this account's
     * [AccountConfigEntity]; when false they come from [GlobalConfigEntity].
     */
    @ColumnInfo(defaultValue = "0")
    val usesCustomConfig: Boolean,

    /** Instagram Business account id (IG) or Page id (Facebook). */
    val remoteUserId: String?,

    val pageId: String?,

    /** Epoch millis; Meta long-lived tokens last about 60 days. */
    val tokenExpiresAt: Long?,

    /** Soft-disable, so an account can be paused without losing its queue. */
    @ColumnInfo(defaultValue = "1")
    val isActive: Boolean,

    val createdAt: Long,
)
