/*
 * 手机形态：Material3 Scaffold + NavigationBar（底部 tab）+ NavHost。
 * 结构对齐 performance-samples/JankStatsScaffold 的 Scaffold+NavigationBar，
 * 触摸/鼠标点击友好（onClick），不依赖 tv-material 焦点。
 *
 * 数据层：创建共享 MainViewModel（对齐官方示例的 ViewModel 持有方式），注入各页面。
 */
package com.newtv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.newtv.viewmodel.MainViewModel

private data class TabItem(val screen: Screens, val label: String, val icon: ImageVector)
private val tabs = listOf(
    TabItem(Screens.Home, "首页", Icons.Default.Home),
    TabItem(Screens.Live, "直播", Icons.Default.List),
    TabItem(Screens.Share, "我的", Icons.Default.Person),
    TabItem(Screens.Settings, "设置", Icons.Default.Settings),
)

@Composable
fun App(
    modifier: Modifier = Modifier,
    vm: MainViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val config by vm.config.collectAsStateWithLifecycle()
    // 壁纸：6 套浅色背景（默认浅色主题，对齐主流视频 App）。索引来自设置，对齐重构前 wallpaper-0..5。
    val wallpaperColors = listOf(
        Color(0xFFF8FAFC), Color(0xFFEEF2FF), Color(0xFFF5F3FF),
        Color(0xFFF0FDF4), Color(0xFFFFF7ED), Color(0xFFFDF2F8),
    )
    val wpIndex = config.wallpaper.let { if (it < 0) 0 else it % wallpaperColors.size }
    val wallpaperColor = wallpaperColors[wpIndex]

    // 详情页/搜索页为子页，隐藏底部导航（主流 App 做法：子页全屏，返回条回退）
    val isSubPage = currentRoute == Screens.Detail() || currentRoute == Screens.Search()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = wallpaperColor,
        bottomBar = {
            if (!isSubPage) {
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
                    vm = vm,
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                    onOpenSearch = { navController.navigate(Screens.Search()) },
                    onGoSettings = { navController.navigate(Screens.Settings()) },
                )
            }
            composable(Screens.Live()) { LiveScreen(vm = vm) }
            composable(Screens.Share()) {
                ShareScreen(
                    vm = vm,
                    onOpenMedia = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                )
            }
            composable(Screens.Settings()) { SettingsScreen(vm = vm, onGoMine = { navController.navigate(Screens.Share()) }) }
            composable(Screens.Search()) {
                SearchScreen(
                    vm = vm,
                    onBack = { navController.navigateUp() },
                    onMediaClick = { navController.navigate(Screens.Detail.withArgs(it.id)) },
                )
            }
            composable(Screens.Detail(), arguments = listOf(navArgument("itemId") { type = NavType.StringType })) { entry ->
                DetailScreen(vm = vm, itemId = entry.arguments?.getString("itemId").orEmpty(), onBack = { navController.navigateUp() })
            }
        }
    }
}
