/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/screens/Screens.kt：
 * enum class Screens(args, isTabItem, tabIcon) + invoke()/withArgs()。
 */
package com.newtv.ui

enum class Screens(
    private val args: List<String>? = null,
    val isTabItem: Boolean = false,
    val label: String = "",   // 中文显示名；invoke() 路由仍用 name（英文），互不影响
) {
    Home(isTabItem = true, label = "首页"),
    Live(isTabItem = true, label = "直播"),
    Share(isTabItem = true, label = "我的"),
    Search(isTabItem = true, label = "搜索"),   // 对齐官方示例：Search 是顶部 tab，保证可达
    Settings(isTabItem = true, label = "设置"),
    History(label = "历史"),
    Detail(listOf("itemId", "siteKey"), label = "详情");

    operator fun invoke(): String {
        val argList = StringBuilder()
        args?.let { nnArgs ->
            nnArgs.forEach { arg -> argList.append("/{$arg}") }
        }
        return name + argList
    }

    fun withArgs(vararg args: Any): String {
        val destination = StringBuilder()
        args.forEach { arg -> destination.append("/$arg") }
        return name + destination
    }

    companion object {
        val tabScreens: List<Screens> = entries.filter { it.isTabItem }
    }
}
