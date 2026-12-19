# New TV 性能与 Bug 审查报告

> 日期：2026-12-19 ｜ 依据：5 组官方示例逐行源码 + 本项目全量 Kotlin/Compose/Gradle 代码审查
> 原则：每条结论给出文件行号与推导依据；不臆测、不把症状当根因。

## 一、发现的问题（均有源码依据）

| # | 类型 | 位置 | 问题 | 依据/推导 |
|---|---|---|---|---|
| 1 | **Bug** | `AppEventBus.kt:22` | `MutableSharedFlow.tryEmit` 在无订阅者或缓冲满(16)时**静默丢弃**事件。远程搜索/配置变更是关键事件，App 重建间隙发出的会丢失 | `tryEmit` 返回 false 即丢弃；buffer 固定 16 无溢出策略 |
| 2 | **Bug** | `PlayActivity.kt:1413-1417` | `onResume` 未重新 post `statusRunnable`。`statusRunnable` 在 `onCreate:321` 启动、`onPause:1408` 移除，返回播放页后**每秒状态刷新/弹幕同步/片头跳过永久停止** | grep 全部 3 处引用：139/321/1408/1422，onResume 无 post |
| 3 | **Bug** | `SiteRepository.kt:43-68` | `loadConfig` 先 `sources.clear()`(44) 再解析；解析失败(47/48/65 行 return 0)时**旧的有效站点被清空且不可恢复** | 清空在前、验证在后，失败路径无回滚 |
| 4 | **Bug** | `leanback/App.kt:38-42` | `addOnDestinationChangedListener` 用 `LaunchedEffect(Unit)` 注册但**未移除**。NavController 监听器不受 coroutine 取消影响，重组/重建会重复注册 | 官方示例 `DashboardScreen.kt:107-117` 用 `DisposableEffect` + `removeOnDestinationChangedListener` |
| 5 | **性能** | `TvCoreModule.kt:412,424` | `addHistory` 中 `AppPrefs.read(mContext)` 调用两次，每次解析 SharedPreferences JSON 字符串 | 412 行 `cfg`、424 行再次 `AppPrefs.read(...)` |
| 6 | **性能** | `TvCoreModule.kt:187-190` | 二维码 `QRCodeGen.generateBitmap` 在 `runOnUiThread` 主线程执行，阻塞 UI | 187 `runOnUiThread` + 190 `generateBitmap` |
| 7 | 质量 | `TvCoreModule.kt:490+` | 剥离 Lynx 异步方法后遗留 12 行空注释块 | grep 空注释行确认 |
| 8 | 质量 | `TvCoreModule.kt`/`PlayActivity.kt`/`ServerBridge.kt` | 注释仍称"前端"，现 UI 为 Compose，措辞误导 | grep "前端" 18 处 |

## 二、修复方案（逐条对照示例依据）

1. **AppEventBus**：`tryEmit` → 保证投递。改为 `extraBufferCapacity` 提升 + `onBufferOverflow = DROP_OLDEST`，并对配置变更这类"状态型"事件补充"当前值"读取接口（UI 订阅时先读当前值）。依据：事件总线语义配置型事件不应丢最新值。
2. **PlayActivity**：`onResume` 补 `handler.postDelayed(statusRunnable, 1000L)`。依据：与 onCreate:321 对称，官方示例强调定时器生命周期成对。
3. **SiteRepository**：`loadConfig` 改为解析到临时 map，成功后原子替换 `sources`。依据：示例 Repository 层从不先破坏性清空（Jetcaster `CategoryStore`/JetStream `MovieRepositoryImpl`）。
4. **leanback/App.kt**：`LaunchedEffect` → `DisposableEffect`，onDispose 里 `removeOnDestinationChangedListener`。依据：`DashboardScreen.kt:107-117`。
5. **TvCoreModule.addHistory**：复用已读的 `cfg`，去掉第二次 `AppPrefs.read`。
6. **TvCoreModule.showQrDialog**：bitmap 生成移到后台线程（`Executors`），`runOnUiThread` 只做 View 构建与 setImageBitmap。依据：性能示例"重活放后台"+ 项目自身注释"网络/爬虫全在后台"。
7. **清理空注释块**。
8. **"前端"→"UI/调用方"**。

## 三、性能优化（有示例依据）

- **滚动状态上报**：官方 `MessageListScreen.kt:51-59` 用 `LaunchedEffect + snapshotFlow` 上报滚动态（side effect 不触发重组）。本项目 UI 暂无此需求（列表简单），列为 P3 精选项，不强行加。
- **稳定性配置**：Jetcaster `stability_config.conf` 把 `java.time.*`/`kotlin.collections.*` 标为稳定。本项目数据模型简单（Media 为 data class），风险低，暂不引入。
- **Baseline Profile**：JetStreamCompose 有 baseline-profiles.md。属发布优化，CI 尚未编译，列为后续。

## 三点五、修复状态

| # | 问题 | 修复 | 状态 |
|---|---|---|---|
| 1 | AppEventBus 事件丢失 | 拆 SharedFlow(搜索, buffer 64 + DROP_OLDEST) + StateFlow(配置变更, 保留最新值) | ✅ |
| 2 | PlayActivity 定时器不恢复 | onResume 补 removeCallbacks + postDelayed(statusRunnable) | ✅ |
| 3 | SiteRepository 坏配置清空站点 | 解析到临时 map，成功后原子替换 | ✅ |
| 4 | leanback 监听器泄漏 | LaunchedEffect → DisposableEffect + removeOnDestinationChangedListener | ✅ |
| 5 | addHistory 重复读配置 | 复用已读 cfg | ✅ |
| 6 | 二维码主线程生成 | 后台 thread 生成 bitmap，runOnUiThread 只构建 Dialog + isFinishing 保护 | ✅ |
| 7 | 空注释块 | 清理悬空注释 | ✅ |
| 8 | "前端"措辞 | 统一为"UI 层" | ✅ |

## 四、验证边界

- 本机无 Android SDK/JDK21，未本地编译；所有修复为静态可推导的正确性改动，需 CI 编译验证。
- `rust/`、`quickjs-rust/` 零改动（硬约束）。
