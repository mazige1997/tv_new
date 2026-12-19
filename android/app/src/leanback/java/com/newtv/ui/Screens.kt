/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/screens/Screens.kt：
 * enum class Screens(args, isTabItem, tabIcon) + invoke()/withArgs()。
 */
package com.newtv.ui

enum class Screens(
    private val args: List<String>? = null,
    val isTabItem: Boolean = false,
) {
    Home(isTabItem = true),
    Live(isTabItem = true),
    Share(isTabItem = true),
    Search(isTabItem = true),   // 对齐官方示例：Search 是顶部 tab，保证可达
    Settings(isTabItem = true),
    History,
    Detail(listOf("itemId"));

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
