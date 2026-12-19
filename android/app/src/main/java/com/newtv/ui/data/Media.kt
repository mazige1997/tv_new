package com.newtv.ui.data

/** 影视条目，字段对应 catvod vod_* 订阅数据（两个形态共用）。 */
data class Media(
    val id: String,
    val posterUri: String,
    val name: String,
    val description: String = "",
    val remarks: String = "",
    val year: String = "",
    /** 来源站点 key；用于详情/播放时准确回到对应站点。 */
    val siteKey: String = "",
)

typealias MediaList = List<Media>
