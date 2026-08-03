package com.autosphere.app.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.autosphere.app.presentation.screens.connect.ConnectMetaScreen
import com.autosphere.app.presentation.screens.dashboard.DashboardScreen
import com.autosphere.app.presentation.screens.drafts.DraftDetailScreen
import com.autosphere.app.presentation.screens.drafts.DraftsScreen
import com.autosphere.app.presentation.screens.queue.PromptEditorScreen
import com.autosphere.app.presentation.screens.queue.QueueScreen
import com.autosphere.app.presentation.screens.settings.SettingsScreen
import com.autosphere.app.presentation.screens.themes.ThemeCatalogScreen

/**
 * Single navigation graph for the app.
 *
 * Screens receive plain lambdas for navigation rather than the [NavHostController]
 * itself — that keeps every screen previewable and testable without a nav host.
 */
@Composable
fun AutoSphereNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Destination.Dashboard,
        modifier = modifier,
    ) {
        composable<Destination.Dashboard> {
            DashboardScreen(
                onConnectMeta = { navController.navigate(Destination.ConnectMeta) },
                onBrowseThemes = { navController.navigate(Destination.ThemeCatalog) },
            )
        }

        composable<Destination.Queue> {
            QueueScreen(
                onAddPrompt = { navController.navigate(Destination.PromptEditor()) },
                onEditPrompt = { id -> navController.navigate(Destination.PromptEditor(id)) },
            )
        }

        composable<Destination.Drafts> {
            DraftsScreen(
                onOpenDraft = { id -> navController.navigate(Destination.DraftDetail(id)) },
            )
        }

        composable<Destination.Settings> {
            SettingsScreen(
                onConnectMeta = { navController.navigate(Destination.ConnectMeta) },
            )
        }

        composable<Destination.ConnectMeta> {
            ConnectMetaScreen(onDone = { navController.popBackStack() })
        }

        composable<Destination.ThemeCatalog> {
            ThemeCatalogScreen(onDone = { navController.popBackStack() })
        }

        composable<Destination.PromptEditor> { backStackEntry ->
            val args = backStackEntry.toRoute<Destination.PromptEditor>()
            PromptEditorScreen(
                promptId = args.promptId,
                onDone = { navController.popBackStack() },
            )
        }

        composable<Destination.DraftDetail> { backStackEntry ->
            val args = backStackEntry.toRoute<Destination.DraftDetail>()
            DraftDetailScreen(
                draftId = args.draftId,
                onDone = { navController.popBackStack() },
            )
        }
    }
}
