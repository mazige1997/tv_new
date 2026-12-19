package com.newtv.ui

/** 手机形态路由：底部 4 主 tab + 搜索/详情子页。 */
enum class Screens(
    private val args: List<String>? = null,
    val isTabItem: Boolean = false,
) {
    Home(isTabItem = true),
    Live(isTabItem = true),
    Share(isTabItem = true),
    Settings(isTabItem = true),
    Search,
    Detail(listOf("itemId", "siteKey"));

    operator fun invoke(): String {
        val b = StringBuilder(name)
        args?.forEach { b.append("/{$it}") }
        return b.toString()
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
