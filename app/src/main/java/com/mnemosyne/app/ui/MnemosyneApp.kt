package com.mnemosyne.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mnemosyne.app.LockState
import com.mnemosyne.app.MainViewModel
import com.mnemosyne.core.designsystem.theme.MnemosyneTheme
import com.mnemosyne.feature.auth.LockScreen
import com.mnemosyne.feature.capture.CaptureScreen
import com.mnemosyne.feature.chat.ChatScreen
import com.mnemosyne.feature.dashboard.DashboardScreen
import com.mnemosyne.feature.entry.EntryDetailScreen
import com.mnemosyne.feature.graph.GraphScreen
import com.mnemosyne.feature.insights.InsightsScreen
import com.mnemosyne.feature.search.SearchScreen
import com.mnemosyne.feature.settings.SettingsScreen
import com.mnemosyne.feature.timeline.TimelineScreen
import com.mnemosyne.navigation.MnemosyneDestination

@Composable
fun MnemosyneApp(
    viewModel: MainViewModel = hiltViewModel(),
    deepLinkRoute: String? = null,
) {
    MnemosyneTheme {
        val lockState by viewModel.lockState.collectAsStateWithLifecycle()
        when (lockState) {
            LockState.LOADING -> Surface(modifier = Modifier.fillMaxSize()) {}
            LockState.LOCKED -> LockScreen(onUnlocked = viewModel::unlock)
            LockState.UNLOCKED -> MainScaffold(deepLinkRoute = deepLinkRoute)
        }
    }
}

@Composable
private fun MainScaffold(deepLinkRoute: String? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = MnemosyneDestination.topLevel.any { it.route == currentRoute }

    // Notification deep-link: jump to the requested top-level destination once unlocked.
    LaunchedEffect(deepLinkRoute) {
        val target = MnemosyneDestination.topLevel.firstOrNull { it.route == deepLinkRoute } ?: return@LaunchedEffect
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            if (isTopLevel) {
                NavigationBar {
                    MnemosyneDestination.topLevel.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(destination.icon(selected), contentDescription = destination.label())
                            },
                            label = { Text(destination.label()) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = MnemosyneDestination.Timeline.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable(MnemosyneDestination.Timeline.route) {
                TimelineScreen(
                    onEntryClick = { entryId ->
                        navController.navigate(MnemosyneDestination.EntryDetail.routeFor(entryId))
                    },
                    onSearchClick = { navController.navigate(MnemosyneDestination.Search.route) },
                    onSettingsClick = { navController.navigate(MnemosyneDestination.Settings.route) },
                )
            }
            composable(MnemosyneDestination.Dashboard.route) {
                DashboardScreen()
            }
            composable(MnemosyneDestination.Capture.route) {
                CaptureScreen()
            }
            composable(MnemosyneDestination.Graph.route) {
                GraphScreen()
            }
            composable(MnemosyneDestination.Insights.route) {
                InsightsScreen()
            }
            composable(MnemosyneDestination.Chat.route) {
                ChatScreen(
                    onEntryClick = { entryId ->
                        navController.navigate(MnemosyneDestination.EntryDetail.routeFor(entryId))
                    },
                )
            }
            composable(
                route = MnemosyneDestination.EntryDetail.route,
                arguments = listOf(
                    navArgument(MnemosyneDestination.EntryDetail.ARG_ENTRY_ID) {
                        type = NavType.StringType
                    },
                ),
            ) {
                EntryDetailScreen(onBack = { navController.popBackStack() })
            }
            composable(MnemosyneDestination.Search.route) {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onEntryClick = { entryId ->
                        navController.navigate(MnemosyneDestination.EntryDetail.routeFor(entryId))
                    },
                )
            }
            composable(MnemosyneDestination.Settings.route) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun MnemosyneDestination.TopLevel.icon(selected: Boolean): ImageVector = when (this) {
    MnemosyneDestination.Timeline -> if (selected) Icons.Filled.History else Icons.Outlined.History
    MnemosyneDestination.Dashboard -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
    MnemosyneDestination.Capture -> if (selected) Icons.Filled.Mic else Icons.Outlined.Mic
    MnemosyneDestination.Graph -> if (selected) Icons.Filled.Hub else Icons.Outlined.Hub
    MnemosyneDestination.Insights -> if (selected) Icons.Filled.Lightbulb else Icons.Outlined.Lightbulb
    MnemosyneDestination.Chat -> if (selected) Icons.Filled.Forum else Icons.Outlined.Forum
}

private fun MnemosyneDestination.TopLevel.label(): String = when (this) {
    MnemosyneDestination.Timeline -> "Timeline"
    MnemosyneDestination.Dashboard -> "Panel"
    MnemosyneDestination.Capture -> "Capturar"
    MnemosyneDestination.Graph -> "Grafo"
    MnemosyneDestination.Insights -> "Insights"
    MnemosyneDestination.Chat -> "Chat"
}
