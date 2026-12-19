# New TV 性能与 Bug 审查报告（第四轮·爬虫桥接层/数据模型/渲染控件）

> 日期：2026-12-19 ｜ 原则：每条结论给源码依据，证据不足的明确撤销

## 一、审查范围（前三轮未覆盖）

- 爬虫加载器：`JsLoader`、`JarLoader`、`ProtectedInitJar`
- js 桥接：`js/Global.kt` 等
- 数据模型：`VodInfo`、`AbsJson`、`SourceBean` 等 bean
- 渲染控件：`DanmakuView`、`SubtitleView`
- 服务：`ControlManager`、`NativeProxy`、`RemoteServer`、`ServerBridge` 的 M3U8 代理路径
- 工具类：`RegexUtils`、`OkHttp`

## 二、修复的问题

| # | 类型 | 位置 | 问题 | 依据/推导 | 修复 |
|---|---|---|---|---|---|
| 1 | **Bug** | `ServerBridge.kt:158`、`PlayActivity.kt:1196`、`ControlManager.kt:14`、`NativeProxy.kt:12/18`、`JarLoader.kt:456` | **硬编码端口常量 `serverPort`(9978)**，但 `RemoteServer.start()` 里 `boundPort = port`（rust 返回实际绑定端口）。当 9978 被占用时 rust 分配其他端口，这些 URL 全部指向错误端口 → **m3u8 代理分片 404、播放器黑屏、爬虫代理失效**。而 `getLoadAddress()`/`getServerAddress()` 特意用 boundPort，证明设计认可端口会变 | `RemoteServer.kt:74 boundPort = port`；`getLoadAddress()` 用 boundPort；5 处硬编码常量 | 新增 `RemoteServer.getBoundPort()`；活跃路径改 `getLoadAddress()` / `getBoundPort()`：`ServerBridge` m3u8 前缀、`PlayActivity` 去广告代理、`ControlManager.getAddress`、`NativeProxy` 初值/fallback、`JarLoader` fallback |

## 三、审查过但**撤销**的怀疑（不臆造）

| 怀疑 | 结论 | 依据 |
|---|---|---|
| `VodInfo.extractNumber` 对"第2季第10集"提取季数导致集序错乱 | **撤销** | `VodInfo` 全源码零调用点（grep 确认），死代码，不影响实际运行 |
| `RegexUtils` 用普通 HashMap 并发 put 不安全 | **撤销** | 当前唯一调用点 `VodInfo`（死代码）；无实际并发调用。且 `getPattern(regex,flag)` 的 flag 重载也无调用点 |
| `DanmakuView.onDraw` 的 `active.any` O(n) 嵌套循环每帧执行 | **不改（优化非 bug）** | 30fps × items(上千) × active(<30) 确实有开销，但属从旧工程移植的优化点，改动需重构状态管理，风险>收益；记录为后续 |
| `JsLoader.getSpider` 是 @Synchronized + 内含网络下载，聚合搜索时串行 | **不改（设计取舍）** | 锁是为缓存线程安全；改锁粒度（按 key 加锁）风险高，且 jar 有本地缓存，首次下载后才走快速路径 |
| `SubtitleEngine` 括号 depth=-1 | **撤销** | 正则字符串 `{}` 干扰，去字符串后 depth=0（第三轮已确认） |

## 四、验证

- 改动文件括号无中途负值；全仓库零 Lynx；本轮未碰 rust（git diff 只显示第三轮的 live.rs）
- **未本地编译**（无 Android SDK/JDK21 + 无 MSVC link.exe），需 CI 验证

## 五、结论

第四轮发现并修复了一个**系统性 bug**：本地 HTTP 服务端口在 5 处被硬编码为常量，与实际绑定端口不一致。这是前三轮都没覆盖到的跨文件问题，触发条件是"9978 端口被占用"——虽不常见但一旦发生会导致播放代理和爬虫代理全面失效，值得修。其余怀疑均查证后撤销或未改，没有臆造修复。

四轮累计修复 14 个问题。剩余的"功能缺失"（EPG 未接 UI、数据层仍用 PreviewData）属 P2 范围，非 bug。
