/*
 * 手机形态：Material3 Scaffold + 自定义底部导航（主流视频 App 样式）+ NavHost。
 * 结构对齐 performance-samples/JankStatsScaffold 的 Scaffold，底部栏改用自绘 Row：
 * 去除 Material3 默认大号胶囊指示器与紫灰底色，选中态为品牌蓝图标+文字。
 */
package com.newtv.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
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
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.LineGray
import com.newtv.viewmodel.MainViewModel

private data class TabItem(
    val screen: Screens,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector,
)

private val tabs = listOf(
    TabItem(Screens.Home, "首页", Icons.Filled.Home, Icons.Outlined.Home),
    TabItem(Screens.Live, "直播", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
    TabItem(Screens.Share, "我的", Icons.Filled.Person, Icons.Outlined.Person),
    TabItem(Screens.Settings, "设置", Icons.Filled.Settings, Icons.Outlined.Settings),
)

private fun selectTab(navController: NavHostController, screen: Screens) {
    navController.navigate(screen()) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun App(
    modifier: Modifier = Modifier,
    vm: MainViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val config by vm.config.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    // 详情路由必须带上影片来源站点；缺失时退回当前首页站源（_ 为占位符）。
    fun detailRoute(id: String, siteKey: String): String {
        val key = siteKey.ifBlank { config.homeSite }.ifBlank { sites.firstOrNull()?.key.orEmpty() }
        return Screens.Detail.withArgs(id, key.ifBlank { "_" })
    }
    // 壁纸：6 套浅色背景（默认浅色主题，对齐主流视频 App）。索引来自设置，对齐重构前 wallpaper-0..5。
    val wallpaperColors = listOf(
        Color(0xFFF8FAFC), Color(0xFFEEF2FF), Color(0xFFF5F3FF),
        Color(0xFFF0FDF4), Color(0xFFFFF7ED), Color(0xFFFDF2F8),
    )
    val wpIndex = config.wallpaper.let { if (it < 0) 0 else it % wallpaperColors.size }
    val wallpaperColor = wallpaperColors[wpIndex]

    // 详情页/搜索页为子页，隐藏底部导航（主流 App 做法：子页全屏，返回键回退）
    val isSubPage = currentRoute == Screens.Detail() || currentRoute == Screens.Search()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = wallpaperColor,
        bottomBar = {
            if (!isSubPage) {
                BottomNavBar(
                    currentRoute = currentRoute,
                    onSelect = { tab -> selectTab(navController, tab) },
                )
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
                    onMediaClick = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                    onOpenSearch = {
                        vm.resetSearch()
                        navController.navigate(Screens.Search())
                    },
                    onGoSettings = { selectTab(navController, Screens.Settings) },
                )
            }
            composable(Screens.Live()) { LiveScreen(vm = vm) }
            composable(Screens.Share()) {
                ShareScreen(
                    vm = vm,
                    onOpenMedia = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                    onGoSettings = { selectTab(navController, Screens.Settings) },
                )
            }
            composable(Screens.Settings()) {
                SettingsScreen(vm = vm, onGoMine = { selectTab(navController, Screens.Share) })
            }
            composable(Screens.Search()) {
                SearchScreen(
                    vm = vm,
                    onBack = { navController.navigateUp() },
                    onMediaClick = { navController.navigate(detailRoute(it.id, it.siteKey)) },
                )
            }
            composable(
                Screens.Detail(),
                arguments = listOf(
                    navArgument("itemId") { type = NavType.StringType },
                    navArgument("siteKey") { type = NavType.StringType },
                ),
            ) { entry ->
                val rawSiteKey = entry.arguments?.getString("siteKey").orEmpty()
                DetailScreen(
                    vm = vm,
                    itemId = entry.arguments?.getString("itemId").orEmpty(),
                    siteKey = if (rawSiteKey == "_") "" else rawSiteKey,
                    onBack = { navController.navigateUp() },
                )
            }
        }
    }
}

/** 主流视频 App 底部导航：白底 + 顶部细分割线，选中品牌蓝/未选灰。 */
@Composable
private fun BottomNavBar(currentRoute: String?, onSelect: (Screens) -> Unit) {
    Surface(color = Color.White, shadowElevation = 0.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = LineGray)
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.screen.name
                    val tint = if (selected) BrandBlue else Color(0xFF8A9099)
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(tab.screen) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = tab.label,
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
