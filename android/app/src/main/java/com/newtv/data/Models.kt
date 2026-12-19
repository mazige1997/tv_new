/*
 * 数据模型：解析订阅站点/spider 返回的 JSON，替代演示数据。
 * 字段对齐 .workbuddy/sub.json（站点）与 52home.json（vod_* 列表）的真实结构。
 */
package com.newtv.data

/** 订阅站点（配置 sites[] 中的一项）。 */
data class Site(
    val key: String,
    val name: String,
    val type: Int = 3,
    val searchable: Boolean = true,
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): Site = Site(
            key = json.optString("key", ""),
            name = json.optString("name", json.optString("key", "")),
            type = json.optInt("type", 3),
            searchable = json.optInt("searchable", 1) == 1,
        )
    }
}

/** 影片条目（vod_* 系列字段）。 */
data class Vod(
    val id: String,
    val name: String,
    val pic: String,
    val remarks: String = "",
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): Vod = Vod(
            id = json.optString("vod_id", ""),
            name = json.optString("vod_name", "未命名"),
            pic = json.optString("vod_pic", ""),
            remarks = json.optString("vod_remarks", ""),
        )
    }
}

/** 分类（class[] 中的一项）。 */
data class Category(val id: String, val name: String)

/** 首页聚合结果：分类 + 影片列表。 */
data class HomeResult(val categories: List<Category>, val videos: List<Vod>)

/** 把数据层 Vod 转成 UI 层 Media（UI 组件沿用既有 Media 类型，避免大改）。 */
fun Vod.toMedia(): com.newtv.ui.data.Media = com.newtv.ui.data.Media(
    id = id,
    posterUri = pic,
    name = name,
    remarks = remarks,
)

/** 数据加载状态（对齐官方 sealed UiState 模式）。 */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
    /** 未配置订阅地址：空态引导去设置。 */
    data object NeedConfig : LoadState<Nothing>
}
