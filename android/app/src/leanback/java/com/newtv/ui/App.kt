/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/App.kt + DashboardScreen.kt：
 * rememberNavController + NavHost(startDestination=Home) + 顶部 TabRow 导航。
 * 数据层：创建共享 MainViewModel（对齐官方示例的 ViewModel 持有方式），注入各页面。
 */
package com.newtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.newtv.viewmodel.MainViewModel

@Composable
fun App(
    modifier: Modifier = Modifier,
    vm: MainViewModel = viewModel(),
) {
    val navController = rememberNavController()
    var currentTab by remember { mutableStateOf(Screens.Home) }
    val config by vm.config.collectAsStateWithLifecycle()
    // 详情路由带上影片来源站点；缺失时退回当前首页站源（_ 为占位符）。
    fun detailRoute(id: String, siteKey: String): String =
        Screens.Detail.withArgs(id, siteKey.ifBlank { config.homeSite }.ifBlank { "_" })
    // 壁纸：6 套背景色，索引来自设置（对齐重构前 app.css wallpaper-0..5）
    val wallpaperColors = listOf(
        Color(0xFF0D1117), Color(0xFF141D2B), Color(0xFF1B1526),
        Color(0xFF0F201C), Color(0xFF241A12), Color(0xFF1A1A2E),
    )
    val wpIndex = config.wallpaper.let { if (it < 0) 0 else it % wallpaperColors.size }
    val wallpaperColor = wallpaperColors[wpIndex]

    // 监听目的页变化，同步顶部 Tab 选中态（对齐 JetStreamCompose DashboardScreen.kt:107-117）。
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

    Column(modifier = modifier.fillMaxSize().background(wallpaperColor)) {
        TopBar(selected = currentTab, tabs = Screens.tabScreens, onSelect = { goTab(it) })
        NavHost(
            navController = navController,
            startDestination = Screens.Home(),
            modifier = Modifier.fillMaxSize().weight(1f),
        ) {
            composable(Screens.Home()) {
                HomeScreen(
                    vm = vm,
                    onMediaClick = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                    onGoSettings = { goTab(Screens.Settings) },
                    onOpenSearch = { goTab(Screens.Search) },
                )
            }
            composable(Screens.Live()) {
                LiveScreen(vm = vm)
            }
            composable(Screens.Share()) {
                ShareScreen(
                    vm = vm,
                    onOpenMedia = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                )
            }
            composable(Screens.Settings()) { SettingsScreen(vm = vm, onGoMine = { navController.navigate(Screens.Share()) }) }
            composable(Screens.Search()) {
                SearchScreen(
                    vm = vm,
                    onBack = { navController.navigateUp() },
                    onMediaClick = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                )
            }
            composable(
                route = Screens.Detail(),
                arguments = listOf(
                    navArgument("itemId") { type = NavType.StringType },
                    navArgument("siteKey") { type = NavType.StringType },
                ),
            ) { entry ->
                val rawSiteKey = entry.arguments?.getString("siteKey").orEmpty()
                DetailScreen(
                    vm = vm,
                    itemId = entry.arguments?.getString("itemId").orEmpty(),
                    onBack = { navController.navigateUp() },
                    siteKey = if (rawSiteKey == "_") "" else rawSiteKey,
                )
            }
        }
    }
}
