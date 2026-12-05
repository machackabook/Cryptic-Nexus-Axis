package com.hub.dependabot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.hub.dependabot.ui.screens.*
import com.hub.dependabot.ui.theme.DependabotHubTheme

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Dashboard : Screen("dashboard", "Dashboard", Icons.Default.Dashboard)
    object Groups : Screen("groups", "Groups", Icons.Default.Layers)
    object Config : Screen("config", "Config YAML", Icons.Default.Code)
    object PRs : Screen("prs", "Pull Requests", Icons.Default.CallMerge)
    object UseCases : Screen("usecases", "Use Cases", Icons.Default.Info)
    object NexusMining : Screen("nexus-mining", "NEXUS", Icons.Default.Security)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DependabotHubTheme {
                var currentScreen by remember { mutableStateOf<Screen>(Screen.NexusMining) }

                val items = listOf(
                    Screen.Dashboard,
                    Screen.Groups,
                    Screen.Config,
                    Screen.PRs,
                    Screen.UseCases,
                    Screen.NexusMining
                )

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            items.forEach { screen ->
                                NavigationBarItem(
                                    icon = { Icon(screen.icon, contentDescription = screen.title) },
                                    label = { Text(screen.title) },
                                    selected = currentScreen == screen,
                                    onClick = { currentScreen = screen }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        when (currentScreen) {
                            is Screen.Dashboard -> DashboardScreen(
                                onNavigateToGroups = { currentScreen = Screen.Groups },
                                onNavigateToPRs = { currentScreen = Screen.PRs },
                                onNavigateToConfig = { currentScreen = Screen.Config }
                            )
                            is Screen.Groups -> GroupsScreen()
                            is Screen.Config -> ConfigBuilderScreen()
                            is Screen.PRs -> PullRequestsScreen()
                            is Screen.UseCases -> UseCasesScreen()
                            is Screen.NexusMining -> NexusMiningScreen()
                        }
                    }
                }
            }
        }
    }
}
