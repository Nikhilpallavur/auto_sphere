package com.autosphere.app.domain.usecase

import com.autosphere.app.background.scheduler.QueueScheduler
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.data.remote.meta.MetaAuthManager
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.CredentialsRepository
import javax.inject.Inject

/**
 * Removes a connected account — completely, from one place.
 *
 * Disconnecting touches five separate stores, and every screen that offers a
 * "disconnect" button must clear all five. Previously the connect screen and the
 * settings screen each cleared a different subset, so the app disagreed with
 * itself: disconnecting from one screen left the account visible in the
 * switcher, the queue and the background worker; disconnecting from the other
 * left the connect screen insisting it was still connected.
 *
 * Centralising it here is the fix. A new screen that needs to disconnect calls
 * this and cannot get it partly right.
 */
class DisconnectAccountUseCase @Inject constructor(
    private val accounts: AccountRepository,
    private val credentials: CredentialsRepository,
    private val activeAccountStore: ActiveAccountStore,
    private val authManager: MetaAuthManager,
    private val scheduler: QueueScheduler,
) {

    /**
     * @return failure only if the account row itself could not be deleted. The
     *         follow-up steps are best-effort cleanup of state that is
     *         meaningless without the row, so failing the whole call on those
     *         would strand the user with an account they cannot remove.
     */
    suspend operator fun invoke(accountId: String): AppResult<Unit> {
        // 1. The row and its token, together — `delete` owns that pairing, and
        //    the schema cascades the account's config override with it.
        when (val result = accounts.delete(accountId)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> Unit
        }

        // 2. The switcher's selection, so it cannot point at a deleted row.
        activeAccountStore.clearIfMatches(accountId)

        // 3. Leftover login staging. Safe to clear unconditionally: it only ever
        //    holds an in-flight login, never a connected account.
        credentials.clearMetaStaging()

        // 4. The SDK session. Without this the next login silently reuses the
        //    same Meta identity, which makes connecting a *different* account
        //    impossible. The session is staging too, so clearing it while other
        //    accounts remain connected costs nothing — their tokens are already
        //    in their own slots.
        authManager.logOut()

        // 5. Stop the periodic pass once there is nothing left to automate,
        //    rather than waking every interval to find no accounts.
        if (accounts.count() == 0) scheduler.cancel()

        return AppResult.Success(Unit)
    }
}
