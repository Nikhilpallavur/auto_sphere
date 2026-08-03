package com.autosphere.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

/**
 * An account together with its override row, if any.
 *
 * Room builds this in one query pass rather than the N+1 the worker would
 * otherwise do (fetch accounts, then a config lookup per account). [config] is
 * null whenever the account is on the global setup.
 */
data class AccountWithConfig(
    @Embedded val account: AccountEntity,

    @Relation(
        parentColumn = "id",
        entityColumn = "accountId",
    )
    val config: AccountConfigEntity?,
)
