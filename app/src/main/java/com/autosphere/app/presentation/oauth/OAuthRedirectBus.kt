package com.autosphere.app.presentation.oauth

import android.net.Uri
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-way channel from [com.autosphere.app.MainActivity]'s deep-link intents to
 * whichever ViewModel is running the Meta connect flow.
 *
 * `replay = 1` matters: when the browser redirects back, the Activity may
 * receive the intent *before* the connect screen re-subscribes (or even before
 * it is recomposed after process death). Replaying the last redirect means the
 * code is never dropped on the floor.
 *
 * The consumer is responsible for calling [consume] once it has exchanged the
 * code, so a stale authorization code is not re-processed on the next collect.
 */
@Singleton
class OAuthRedirectBus @Inject constructor() {

    private val _redirects = MutableSharedFlow<Uri>(replay = 1, extraBufferCapacity = 1)

    /** Emits every `autosphere://oauth/...` URI the Activity receives. */
    val redirects: SharedFlow<Uri> = _redirects.asSharedFlow()

    fun publish(uri: Uri) {
        _redirects.tryEmit(uri)
    }

    /** Drops the replayed value after it has been handled. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun consume() {
        _redirects.resetReplayCache()
    }

    companion object {
        /** Must match `metaRedirectScheme` in app/build.gradle.kts. */
        const val REDIRECT_SCHEME = "autosphere"

        /** Full redirect URI registered in the Meta App Dashboard. */
        const val META_REDIRECT_URI = "autosphere://oauth/meta"
    }
}
