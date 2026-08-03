package com.autosphere.app.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.autosphere.app.presentation.components.AutoSphereTopBar
import com.autosphere.app.presentation.components.ConnectivityBanner
import com.autosphere.app.presentation.navigation.AutoSphereNavHost
import com.autosphere.app.presentation.navigation.Destination
import com.autosphere.app.presentation.navigation.TopLevelDestination

/**
 * App shell: global top bar (account switcher) + bottom navigation + nav host.
 *
 * Both bars are owned here rather than by each screen. That is what makes the
 * account switcher genuinely global — every tab is guaranteed to render the same
 * context, and a screen cannot forget to show it. Pushed detail screens
 * (Connect, Themes, Prompt editor, Draft review) supply their own top bar with a
 * back arrow, so the shell hides its own when one is open.
 */
@Composable
fun AutoSphereApp(
    navController: NavHostController = rememberNavController(),
    shellViewModel: AppShellViewModel = hiltViewModel(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTopLevel = TopLevelDestination.entries.any { currentDestination.matches(it) }

    val shellState by shellViewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            // A Column, not just the top bar: the connectivity banner sits
            // *outside* the isTopLevel guard so it is also visible on pushed
            // detail screens — Connect and Draft review are precisely where a
            // dead connection matters most, and they supply their own top bar.
            Column {
                if (isTopLevel) {
                    AutoSphereTopBar(
                        accounts = shellState.accounts,
                        activeAccount = shellState.activeAccount,
                        onSelectAccount = shellViewModel::selectAccount,
                        onAddAccount = { navController.navigate(Destination.ConnectMeta) },
                    )
                }
                ConnectivityBanner(status = shellState.network)
            }
        },
        bottomBar = {
            if (isTopLevel) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = currentDestination.matches(item),
                            onClick = { navController.navigateToTopLevel(item) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(item.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        AutoSphereNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/** True when [destination] (or one of its parents) is [item]'s route. */
private fun NavDestination?.matches(item: TopLevelDestination): Boolean =
    this?.hasRoute(item.route) == true

/**
 * Standard bottom-bar behaviour: single instance per tab, state preserved per
 * tab, and back always returns to the start destination rather than unwinding
 * every tab the user visited.
 */
private fun NavHostController.navigateToTopLevel(item: TopLevelDestination) {
    navigate(item.destination) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
