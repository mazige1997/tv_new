/*
 * 设置项元数据：把 40+ 配置项组织成分组 + 选项，供 UI 统一渲染。
 * 对齐历史前端 SettingsPage 的全部设置项与选项值。
 */
package com.newtv.ui.screen

import com.newtv.data.AppConfig

/** 一个可点击的设置项：显示当前值，点击可切换/弹选项。 */
data class SettingEntry(
    val key: String,
    val label: String,
    val valueLabel: (AppConfig) -> String,
    val options: List<Pair<String, Any>> = emptyList(),   // (显示名, 值)
    val toggle: Boolean = false,                          // true=布尔开关（点击直接翻转）
    val action: String = "",                              // 特殊动作 key
)

data class SettingGroup(val title: String, val entries: List<SettingEntry>)

object SettingsData {
    val PLAYER = listOf("EXO播放器" to 2, "IJK播放器" to 1, "MDK播放器" to 3, "MPV播放器" to 4)
    val SCALE = listOf("默认" to 0, "16:9" to 1, "4:3" to 2, "填充" to 3, "原始" to 4, "裁剪" to 5)
    val HOME_REC = listOf("站点推荐" to "site", "观看历史" to "history")
    val REFRESH = listOf("仅手动" to 0, "每次打开" to 1, "定时更新" to 2)
    val HISTORY_NUM = listOf("不限制" to 0, "100 条" to 1, "300 条" to 2)
    val IJK_CODEC = listOf("软解码" to 0, "硬解码" to 1, "硬解优先" to 2)
    val RENDER = listOf("TextureView" to 0, "SurfaceView" to 1)
    val SPEED = listOf("0.5x" to 0.5f, "0.75x" to 0.75f, "1.0x" to 1.0f,
        "1.25x" to 1.25f, "1.5x" to 1.5f, "2.0x" to 2.0f, "3.0x" to 3.0f)

    private fun labelOf(options: List<Pair<String, Any>>, current: Any): String =
        options.firstOrNull { it.second == current }?.first ?: current.toString()

    val groups = listOf(
        SettingGroup("点播配置", listOf(
            SettingEntry("apiUrl", "配置地址", { if (it.apiUrl.isBlank()) "未设置" else "已设置" }, action = "api"),
            SettingEntry("apiHistory", "配置历史", { "${it.apiHistory.size} 条" }, action = "apiHistory"),
            SettingEntry("homeSite", "首页站源", { it.homeSite.ifBlank { "默认" } }, action = "homeSite"),
            SettingEntry("configRefreshMode", "配置刷新", { labelOf(REFRESH, it.configRefreshMode) }, REFRESH),
            SettingEntry("configRefreshHours", "刷新间隔", { "${it.configRefreshHours} 小时" },
                listOf("6 小时" to 6, "12 小时" to 12, "24 小时" to 24)),
        )),
        SettingGroup("播放设置", listOf(
            SettingEntry("player", "播放器", { labelOf(PLAYER, it.player) }, PLAYER),
            SettingEntry("scale", "画面缩放", { labelOf(SCALE, it.scale) }, SCALE),
            SettingEntry("ijkCodec", "IJK解码", { labelOf(IJK_CODEC, it.ijkCodec) }, IJK_CODEC),
            SettingEntry("renderType", "渲染方式", { labelOf(RENDER, it.renderType) }, RENDER),
            SettingEntry("speed", "播放倍速", { labelOf(SPEED, it.speed) }, SPEED),
            SettingEntry("autoSwitch", "自动换线", { if (it.autoSwitch) "开启" else "关闭" }, toggle = true),
            SettingEntry("purify", "去广告", { if (it.purify) "开启" else "关闭" }, toggle = true),
            SettingEntry("edgeCache", "边下边播", { if (it.edgeCache) "开启" else "关闭" }, toggle = true),
            SettingEntry("screenDisplay", "屏显", { if (it.screenDisplay) "开启" else "关闭" }, toggle = true),
            SettingEntry("introSkip", "片头跳过", { "${it.introSkip} 秒" },
                listOf("关闭" to 0, "30 秒" to 30, "60 秒" to 60, "90 秒" to 90)),
            SettingEntry("outroSkip", "片尾跳过", { "${it.outroSkip} 秒" },
                listOf("关闭" to 0, "30 秒" to 30, "60 秒" to 60, "90 秒" to 90)),
        )),
        SettingGroup("直播设置", listOf(
            SettingEntry("liveUrl", "直播源", { if (it.liveUrl.isBlank()) "默认 migu" else "已设置" }, action = "liveUrl"),
            SettingEntry("defaultLive", "进入直播", { if (it.defaultLive) "直播" else "点播首页" }, toggle = true),
            SettingEntry("liveShowFlags", "直播显示", { "${it.liveShowFlags}" },
                listOf("网速" to 1, "分辨率" to 2, "时间" to 4, "全部" to 7)),
            SettingEntry("epgUrl", "节目单接口", { if (it.epgUrl.isBlank()) "未设置" else "已设置" }, action = "epgUrl"),
        )),
        SettingGroup("弹幕与字幕", listOf(
            SettingEntry("danmuOpen", "弹幕开关", { if (it.danmuOpen) "开启" else "关闭" }, toggle = true),
            SettingEntry("danmuApi", "弹幕地址", { if (it.danmuApi.isBlank()) "内置接口" else "已设置" }, action = "danmuApi"),
            SettingEntry("danmuAlpha", "弹幕透明度", { "${it.danmuAlpha}%" },
                listOf("60%" to 60, "80%" to 80, "100%" to 100)),
            SettingEntry("danmuSize", "弹幕字号", { "${it.danmuSize}%" },
                listOf("80%" to 80, "100%" to 100, "120%" to 120)),
            SettingEntry("danmuSpeed", "弹幕速度", { "${it.danmuSpeed}%" },
                listOf("80%" to 80, "100%" to 100, "120%" to 120)),
            SettingEntry("subtitle", "内置字幕", { if (it.subtitle) "开启" else "关闭" }, toggle = true),
        )),
        SettingGroup("界面与搜索", listOf(
            SettingEntry("homeRec", "首页推荐", { labelOf(HOME_REC, it.homeRec) }, HOME_REC),
            SettingEntry("homeMultiRow", "首页多行", { if (it.homeMultiRow) "开启" else "关闭" }, toggle = true),
            SettingEntry("searchThumb", "搜索展示", { if (it.searchThumb) "缩略图" else "文字列表" }, toggle = true),
            SettingEntry("fastSearch", "聚合搜索", { if (it.fastSearch) "开启" else "关闭" }, toggle = true),
            SettingEntry("wallpaper", "换张壁纸", { if (it.wallpaper < 0) "默认" else "第${it.wallpaper}张" },
                listOf("默认" to -1, "壁纸1" to 0, "壁纸2" to 1, "壁纸3" to 2)),
        )),
        SettingGroup("历史与数据", listOf(
            SettingEntry("historyNum", "历史记录", { labelOf(HISTORY_NUM, it.historyNum) }, HISTORY_NUM),
            SettingEntry("historyMerge", "历史合并", { if (it.historyMerge) "开启" else "关闭" }, toggle = true),
            SettingEntry("logDisk", "日志落盘", { if (it.logDisk) "开启" else "关闭" }, toggle = true),
            SettingEntry("debug", "调试模式", { if (it.debug) "开启" else "关闭" }, toggle = true),
            SettingEntry("dohUrl", "安全DNS", { if (it.dohUrl.isBlank()) "系统DNS" else "已设置" }, action = "dohUrl"),
            SettingEntry("", "清空缓存", { "" }, action = "clearCache"),
            SettingEntry("", "清空历史", { "确认后清空" }, action = "clearHistory"),
            SettingEntry("", "导出备份", { "复制JSON" }, action = "export"),
        )),
        SettingGroup("其他", listOf(
            SettingEntry("", "历史记录", { "查看" }, action = "history"),
            SettingEntry("", "我的收藏", { "查看" }, action = "favorites"),
            SettingEntry("", "继续观看", { "查看" }, action = "continue"),
            SettingEntry("", "备份恢复", { "导入 JSON" }, action = "import"),
            SettingEntry("", "诊断日志", { "查看" }, action = "log"),
            SettingEntry("", "版本信息", { "关于" }, action = "about"),
            SettingEntry("", "视频嗅探", { "打开" }, action = "sniff"),
            SettingEntry("", "检查更新", { "GitHub Releases" }, action = "update"),
        )),
    )

    /** 布尔项翻转（两个 flavor 共用）。 */
    fun toggle(key: String, config: AppConfig, vm: com.newtv.viewmodel.MainViewModel) {
        when (key) {
            "autoSwitch" -> vm.patchConfig { autoSwitch = !config.autoSwitch }
            "purify" -> vm.patchConfig { purify = !config.purify }
            "edgeCache" -> vm.patchConfig { edgeCache = !config.edgeCache }
            "screenDisplay" -> vm.patchConfig { screenDisplay = !config.screenDisplay }
            "defaultLive" -> vm.patchConfig { defaultLive = !config.defaultLive }
            "danmuOpen" -> vm.patchConfig { danmuOpen = !config.danmuOpen }
            "subtitle" -> vm.patchConfig { subtitle = !config.subtitle }
            "homeMultiRow" -> vm.patchConfig { homeMultiRow = !config.homeMultiRow }
            "searchThumb" -> vm.patchConfig { searchThumb = !config.searchThumb }
            "fastSearch" -> vm.patchConfig { fastSearch = !config.fastSearch }
            "historyMerge" -> vm.patchConfig { historyMerge = !config.historyMerge }
            "logDisk" -> { vm.patchConfig { logDisk = !config.logDisk }; vm.setLogDisk(!config.logDisk) }
            "debug" -> vm.patchConfig { debug = !config.debug }
        }
    }

    /** 选项项应用（两个 flavor 共用）。 */
    fun applyOption(key: String, value: Any, vm: com.newtv.viewmodel.MainViewModel) {
        when (key) {
            "player" -> vm.patchConfig { player = value as Int }
            "scale" -> vm.patchConfig { scale = value as Int }
            "ijkCodec" -> vm.patchConfig { ijkCodec = value as Int }
            "renderType" -> vm.patchConfig { renderType = value as Int }
            "speed" -> vm.patchConfig { speed = value as Float }
            "configRefreshMode" -> vm.patchConfig { configRefreshMode = value as Int }
            "configRefreshHours" -> vm.patchConfig { configRefreshHours = value as Int }
            "historyNum" -> vm.patchConfig { historyNum = value as Int }
            "introSkip" -> vm.patchConfig { introSkip = value as Int }
            "outroSkip" -> vm.patchConfig { outroSkip = value as Int }
            "liveShowFlags" -> vm.patchConfig { liveShowFlags = value as Int }
            "danmuAlpha" -> vm.patchConfig { danmuAlpha = value as Int }
            "danmuSize" -> vm.patchConfig { danmuSize = value as Int }
            "danmuSpeed" -> vm.patchConfig { danmuSpeed = value as Int }
            "homeRec" -> vm.patchConfig { homeRec = value as String }
            "wallpaper" -> vm.patchConfig { wallpaper = value as Int }
        }
    }

    /** 文本项保存（两个 flavor 共用）。 */
    fun saveText(key: String, input: String, vm: com.newtv.viewmodel.MainViewModel) {
        when (key) {
            "apiUrl" -> vm.saveApiWithHistory(input)
            "liveUrl" -> vm.patchConfig { liveUrl = input.trim() }
            "danmuApi" -> vm.patchConfig { danmuApi = input.trim() }
            "dohUrl" -> { vm.patchConfig { dohUrl = input.trim() }; vm.setDoh(input.trim()) }
            "epgUrl" -> vm.patchConfig { epgUrl = input.trim() }
            "importData" -> vm.showToast(if (vm.importData(input.trim())) "导入成功" else "导入失败，请检查 JSON")
        }
    }

    /** 动作项分派（两个 flavor 共用）。 */
    fun handleAction(
        entry: SettingEntry,
        vm: com.newtv.viewmodel.MainViewModel,
        onSelectSite: () -> Unit,
        onTextInput: (SettingEntry) -> Unit,
        onInfo: (String, String) -> Unit,
        onNavigate: (String) -> Unit,
    ) {
        when (entry.action) {
            "api", "liveUrl", "danmuApi", "dohUrl", "epgUrl" -> onTextInput(entry)
            "apiHistory" -> onTextInput(entry.copy(key = "apiUrl"))
            "homeSite" -> onSelectSite()
            "clearCache" -> vm.clearCache()
            "clearHistory" -> vm.clearHistory()
            "export" -> vm.exportData()
            "sniff" -> vm.openSniffer()
            "update" -> vm.openReleasePage()
            "history" -> onNavigate("history")
            "favorites" -> onNavigate("favorites")
            "continue" -> onNavigate("history")
            "import" -> onTextInput(entry.copy(key = "importData", label = "导入备份 JSON"))
            "log" -> onInfo("诊断日志", vm.getLogContent().ifBlank { "暂无日志内容" })
            "about" -> onInfo("版本信息", "NewTV ${vm.getAppVersion()}\n基于 TVBox + Compose 重构")
        }
    }
}
