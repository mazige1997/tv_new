/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/App.kt + DashboardScreen.kt：
 * rememberNavController + NavHost(startDestination=Home) + 顶部 TabRow 导航。
 */
package com.newtv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.newtv.ui.component.TopBar
import com.newtv.ui.screen.DetailScreen
import com.newtv.ui.screen.HomeScreen
import com.newtv.ui.screen.LiveScreen
import com.newtv.ui.screen.SearchScreen
import com.newtv.ui.screen.SettingsScreen
import com.newtv.ui.screen.ShareScreen

@Composable
fun App(
    onActivityBackPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    var currentTab by remember { mutableStateOf(Screens.Home) }

    // 监听目的页变化，同步顶部 Tab 选中态（对齐 JetStreamCompose DashboardScreen.kt:107-117）。
    // 用 DisposableEffect 保证离开时移除监听器，避免重组/重建重复注册泄漏。
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            Screens.entries.firstOrNull { it.name == destination.route }?.let { currentTab = it }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }

    fun goTab(screen: Screens) {
        currentTab = screen
        navController.navigate(screen()) {
            popUpTo(Screens.Home()) { inclusive = screen == Screens.Home }
            launchSingleTop = true
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopBar(selected = currentTab, tabs = Screens.tabScreens, onSelect = { goTab(it) })
        NavHost(
            navController = navController,
            startDestination = Screens.Home(),
            modifier = Modifier.fillMaxSize().weight(1f),
        ) {
            composable(Screens.Home()) {
                HomeScreen(
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                    onOpenSearch = { goTab(Screens.Search) },
                    onGoLive = { goTab(Screens.Live) },
                )
            }
            composable(Screens.Live()) {
                LiveScreen(onActivityBackPressed = onActivityBackPressed)
            }
            composable(Screens.Share()) { ShareScreen() }
            composable(Screens.Settings()) { SettingsScreen() }
            composable(Screens.Search()) {
                SearchScreen(
                    onBack = { navController.navigateUp() },
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                )
            }
            composable(
                route = Screens.Detail(),
                arguments = listOf(navArgument("itemId") { type = NavType.StringType }),
            ) { entry ->
                DetailScreen(
                    itemId = entry.arguments?.getString("itemId").orEmpty(),
                    onBack = { navController.navigateUp() },
                )
            }
        }
    }
}
