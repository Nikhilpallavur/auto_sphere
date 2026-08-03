package com.autosphere.app.core.common

import javax.inject.Qualifier

/**
 * Dispatcher qualifiers.
 *
 * Injecting dispatchers (rather than referencing [kotlinx.coroutines.Dispatchers]
 * directly) is what makes repositories and use cases unit-testable with
 * `StandardTestDispatcher` — no Robolectric, no idling resources.
 */
@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class IoDispatcher

@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class DefaultDispatcher

@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class MainDispatcher

/** Marks the process-lifetime coroutine scope (see `CoroutinesModule`). */
@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class ApplicationScope
