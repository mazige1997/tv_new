package com.newtv.ui.preview

import com.newtv.ui.data.Media

/**
 * 本地预览数据：取自 .workbuddy/52home.json / 52cat.json 的离线订阅真实返回。
 * 供 @Preview 使用，无网络依赖。P2 接 TvCore 后由真实数据替换。
 */
object PreviewData {
    val home = listOf(
        Media("1", "", "The CEO's Contract Wife Rules Silicon Valley", "离线预览样本", "暂无评分", "2026"),
        Media("2", "", "SSS-rank trash, the last Dragonborn Contractor", "离线预览样本", "暂无评分", "2026"),
        Media("3", "", "The Stranger I Married Is My Boss", "离线预览样本", "暂无评分", "2026"),
        Media("4", "", "My Mafia Tormentor Is My Secret Savior", "离线预览样本", "暂无评分", "2026"),
        Media("5", "", "Saving My Husband in 1934", "离线预览样本", "暂无评分", "2026"),
        Media("6", "", "Too Nearsighted for Horror", "离线预览样本", "暂无评分", "2026"),
        Media("7", "", "重生之都市修仙", "离线预览样本", "暂无评分", "2026"),
        Media("8", "", "长安的荔枝", "离线预览样本", "暂无评分", "2026"),
        Media("9", "", "庆余年 第二季", "离线预览样本", "暂无评分", "2026"),
        Media("10", "", "疯狂元素城", "离线预览样本", "暂无评分", "2026"),
    )

    val category = listOf(
        Media("c1", "", "生化危机：爆发夜", "离线预览样本", "暂无评分", "2026"),
        Media("c2", "", "欢迎来龙餐馆", "离线预览样本", "暂无评分", "2026"),
        Media("c3", "", "奥德赛", "离线预览样本", "暂无评分", "2026"),
        Media("c4", "", "飞驰人生3", "离线预览样本", "暂无评分", "2026"),
        Media("c5", "", "哪吒之魔童闹海", "离线预览样本", "暂无评分", "2026"),
        Media("c6", "", "唐探1900", "离线预览样本", "暂无评分", "2026"),
    )

    val sites = listOf("播剧影视", "追影", "壹秀影视", "神马影院", "看客", "52sofa")
    val classes = listOf("今日最新", "电影", "连续剧", "动漫", "综艺", "短剧", "纪录片")
}
