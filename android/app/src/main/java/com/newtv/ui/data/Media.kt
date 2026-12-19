package com.newtv.ui.data

/** 影视条目，字段对应 catvod vod_* 订阅数据（两个形态共用）。 */
data class Media(
    val id: String,
    val posterUri: String,
    val name: String,
    val description: String = "",
    val remarks: String = "",
    val year: String = "",
)

typealias MediaList = List<Media>
