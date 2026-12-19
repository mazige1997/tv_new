/*
 * 手机形态：Material3 Scaffold + NavigationBar（底部 tab）+ NavHost。
 * 结构对齐 performance-samples/JankStatsScaffold 的 Scaffold+NavigationBar，
 * 触摸/鼠标点击友好（onClick），不依赖 tv-material 焦点。
 */
package com.newtv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.newtv.ui.screen.DetailScreen
import com.newtv.ui.screen.HomeScreen
import com.newtv.ui.screen.LiveScreen
import com.newtv.ui.screen.SearchScreen
import com.newtv.ui.screen.SettingsScreen
import com.newtv.ui.screen.ShareScreen

private data class TabItem(val screen: Screens, val label: String, val icon: ImageVector)
private val tabs = listOf(
    TabItem(Screens.Home, "首页", Icons.Default.Home),
    TabItem(Screens.Live, "直播", Icons.Default.List),
    TabItem(Screens.Share, "我的", Icons.Default.Person),
    TabItem(Screens.Settings, "设置", Icons.Default.Settings),
)

@Composable
fun App(
    onActivityBackPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.screen.name,
                        onClick = {
                            navController.navigate(tab.screen()) {
                                popUpTo(Screens.Home()) { inclusive = tab.screen == Screens.Home }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screens.Home(),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            composable(Screens.Home()) {
                HomeScreen(
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                    onOpenSearch = { navController.navigate(Screens.Search()) },
                )
            }
            composable(Screens.Live()) { LiveScreen() }
            composable(Screens.Share()) { ShareScreen() }
            composable(Screens.Settings()) { SettingsScreen() }
            composable(Screens.Search()) {
                SearchScreen(
                    onBack = { navController.navigateUp() },
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                )
            }
            composable(Screens.Detail(), arguments = listOf(navArgument("itemId") { type = NavType.StringType })) { entry ->
                DetailScreen(itemId = entry.arguments?.getString("itemId").orEmpty(), onBack = { navController.navigateUp() })
            }
        }
    }
}
