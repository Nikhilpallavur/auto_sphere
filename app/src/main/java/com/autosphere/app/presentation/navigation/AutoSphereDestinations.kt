package com.autosphere.app.presentation.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.autosphere.app.R
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

/**
 * Type-safe navigation routes (Navigation Compose 2.8+).
 *
 * Routes are `@Serializable` classes rather than strings, so arguments are
 * checked at compile time and there is no URL encoding to get wrong.
 */
sealed interface Destination {

    /** Post history, next scheduled item, connection health. */
    @Serializable
    data object Dashboard : Destination

    /** The imported prompt queue: browse, filter, reorder, delete. */
    @Serializable
    data object Queue : Destination

    /** Generated-but-unpublished content awaiting review. */
    @Serializable
    data object Drafts : Destination

    /** API keys, Meta connection, automation cadence, approval mode. */
    @Serializable
    data object Settings : Destination

    /** Meta OAuth connect flow (pushed from Settings or onboarding). */
    @Serializable
    data object ConnectMeta : Destination

    /** Built-in theme picker (Anime / Fitness / Tech News / ...). */
    @Serializable
    data object ThemeCatalog : Destination

    /**
     * Add or edit a single prompt.
     * @param promptId `null` creates a new prompt.
     */
    @Serializable
    data class PromptEditor(val promptId: String? = null) : Destination

    /** Review / edit one generated draft before it is published. */
    @Serializable
    data class DraftDetail(val draftId: String) : Destination
}

/**
 * The four bottom-bar destinations. Everything else is pushed on top of them.
 */
enum class TopLevelDestination(
    val route: KClass<*>,
    val destination: Destination,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    DASHBOARD(
        route = Destination.Dashboard::class,
        destination = Destination.Dashboard,
        labelRes = R.string.nav_dashboard,
        icon = Icons.Filled.Dashboard,
    ),
    QUEUE(
        route = Destination.Queue::class,
        destination = Destination.Queue,
        labelRes = R.string.nav_queue,
        icon = Icons.AutoMirrored.Filled.Article,
    ),
    DRAFTS(
        route = Destination.Drafts::class,
        destination = Destination.Drafts,
        labelRes = R.string.nav_drafts,
        icon = Icons.Filled.EditNote,
    ),
    SETTINGS(
        route = Destination.Settings::class,
        destination = Destination.Settings,
        labelRes = R.string.nav_settings,
        icon = Icons.Filled.Settings,
    ),
}
