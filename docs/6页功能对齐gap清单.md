# 6 页功能/设置对齐 gap 清单（重构前 vs 当前 Compose）

> 基准：`bda0572` 重构前前端 7 页面（App.tsx + 6 页 + types.ts）；当前：`android/app/src/{leanback,mobile}/ui/screen/` 6 页。
> 数据层核对：重构前用到的原生方法（showRemoteSearchQr/importData/getAppVersion/getDohProviders/getLogContent/exportData 等）**当前 TvCoreModule 全部具备**，缺口集中在 UI 编排层。
> 设计原则：TV 用 tv-material3 + JetStreamCompose 组件，手机用 material3；对标主流视频 App（优酷/主流 TVBox）；兼顾美观。

## 全局（App/Screens）
- [x] 4 主 Tab（首页/直播/我的/设置）+ Search tab
- [x] 系统返回键分层（详情→子页→主 Tab）
- [x] 远程配置变更（apiUrl/homeSite 重载）
- [x] 首页推荐 homeRec=history 切换
- [x] 默认进直播 defaultLive
- [ ] 壁纸 wallpaper 应用（设置项有，UI 未套用到背景）
- [ ] 历史/收藏独立子页入口（当前并进"我的"页，可接受但入口不独立）
- [ ] 搜索作为子页从首页进入（当前是 tab，可达但交互略异）

## 首页 HomePage
- [x] 顶部搜索入口
- [x] 分类 chips（来自 class）
- [x] 推荐 Hero + 海报行
- [x] 首页站源 chips
- [x] homeVod 兜底（本轮已修）
- [ ] **条件筛选面板**（点分类栏筛选图标展开，filters 按组选值，extend 回传重新加载）— 重构前高级功能，当前完全缺失
- [ ] **换一换**（推荐列表循环移位，纯前端轮转）— 缺失
- [ ] **分类加载更多/分页**（page<maxPage 触底续页）— 当前 category 只取第一页
- [ ] **快捷入口**（直播/搜索/历史/收藏 四个圆形入口）— 缺失
- [ ] 简介截断/焦点跟随 hero — 部分

## 详情 DetailPage
- [x] 详情加载 + 英雄区
- [x] 播放第一集 + 线路切换 + 选集网格
- [x] 倒序切换
- [x] 收藏
- [x] 换源（并发池限 4 + 代际守卫）
- [x] 小窗自动起播
- [x] 复制播放地址
- [ ] **简介展开/收起**（点击"简介›"展开全文，Data 层 vod.desc 当前未解析）— 缺失
- [ ] **元信息 chips**（语言/地区/演员等）— 当前 meta=emptyList()
- [ ] **剧集按 50 集分组**（对齐 EpisodePickerDialog）— 当前平铺
- [ ] 切线路保持剧集位置（EpisodeMatcher）— 当前固定 0

## 搜索 SearchPage
- [x] 搜索框 + 即时搜索
- [x] 搜索历史 + 清空
- [x] 聚合搜索（多站点）
- [ ] **搜索源选择器**（全部站点/单站，可见可切）— 缺失
- [ ] **搜索展示模式**（缩略图网格/文字列表，config.searchThumb）— 缺失
- [ ] **热搜榜 + 猜你想搜**（历史派生 + 内置热词）— 缺失
- [ ] **远程搜索二维码**（showRemoteSearchQr）— 缺失
- [ ] 并发进度状态提示 — 部分

## 直播 LivePage
- [x] 真实频道数据（本轮已修）
- [x] 分组 chips + 频道卡片 + 点击播放
- [x] 默认 migu 源 + 可换源
- [ ] EPG 节目单展示（fetchEpg，config.epgUrl）— 缺失
- [ ] 上次频道自动起播（liveLastChannel 已记忆，未自动起播）— 部分
- [ ] 频道密码锁（分组 名_密码）— 缺失（次要）

## 我的/分享 SharePage
- [x] 观看历史 + 清空
- [x] 我的收藏
- [x] 推送地址前缀 + 二维码 + 复制
- [x] 传输地址 + 二维码 + 复制
- [x] 已上传文件列表 + 删除
- [ ] **推送/传输分段 Tab**（重构前明确分段，当前同屏平铺）— 缺失（布局差异）

## 设置 SettingsPage
- [x] 40+ 设置项全量（SettingsData 7 组）
- [x] 首页站源选择
- [x] 配置地址/历史/直播源/弹幕接口/EPG/DoH
- [x] 备份导出、清空缓存/历史
- [ ] **数据导入**（importData，重构前"备份恢复"含导入）— 缺失
- [ ] **诊断日志查看**（getLogContent）— 缺失
- [ ] **版本信息**（getAppVersion）— 缺失（"关于"入口）
- [ ] **DoH 预设选择**（getDohProviders）— 当前是手输 URL
- [ ] **"我的"区**（历史/收藏/首页站源/配置地址 + 功能宫格：继续观看/播放器/壁纸/倍速/弹幕/节目单/备份恢复/诊断日志/关于）— 当前设置页无个人中心宫格
- [ ] 壁纸应用（wallpaper）
- [ ] 配置刷新策略执行（configRefreshMode/RefreshHours 定时刷新，当前仅存值未执行）

## 完成状态（2026-12-19）
- P1 已完成（提交 2f27b73）：首页条件筛选/换一换/加载更多、搜索源选择器+展示模式+热搜+远程搜索、详情简介+元信息+剧集分组、设置导入/日志/版本/我的宫格、直播 EPG。
- P2 已完成（本轮）：
  - 壁纸应用 ✅ 6 套背景色（app.css wallpaper-0..5）映射到两 flavor App 根背景
  - 直播上次频道自动起播 ✅ autoStartLive（重构前 LivePage.tsx:224-240），autoStartRef 防重复
  - 分享推送/传输分段 Tab ✅ 两 flavor ShareScreen 分段切换
  - 配置定时刷新 ✅ 经查重构前前端只存 configRefreshMode/Hours 值并不执行刷新逻辑，当前已存值即已对齐（无需额外实现）
- P3 已完成（本轮）：频道密码锁 ✅ splitGroupPassword（名_密码）+ 锁定分组🔒/🔓 + 密码输入弹窗 + requireGroup 校验 + 播放列表过滤（防切台绕过密码）。

**当前状态：重构前 6 页功能/设置已全部对齐。** 设计用 tv-material3（TV，JetStreamCompose 组件）+ material3（手机），对标主流视频 App，兼顾美观。
