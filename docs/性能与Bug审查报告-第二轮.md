# New TV 性能与 Bug 审查报告（第二轮·深度）

> 日期：2026-12-19 ｜ 目的：覆盖第一轮未审查的文件与更深层的性能/正确性问题
> 原则：每条结论给出文件行号与推导依据；对怀疑但证据不足的点**明确撤销**，不臆造。

## 一、审查范围（第一轮未覆盖）

- 弹幕：`DanmakuLoader.kt`、`DanmakuView.kt`
- 字幕：`SubtitleEngine.kt`
- 二维码：`QRCodeGen.kt`
- 播放器：`PlayActivity.kt` 其余 1400 行、`MdkMediaPlayer.kt`、`MpvMediaPlayer.kt`
- 服务：`ServerBridge.kt` 全部、`RemoteServer.kt`、`OkGoHelper.kt`、`OkHttp.kt`
- 双形态入口：`leanback/MainActivity.kt`、`mobile/MainActivity.kt`
- UI 深层：`SearchScreen.kt`、`App.kt` 的焦点/导航逻辑

## 二、发现并修复的问题

| # | 类型 | 位置 | 问题 | 依据/推导 | 修复 |
|---|---|---|---|---|---|
| 1 | **Bug** | `leanback/MainActivity.kt:88-95`、`mobile/MainActivity.kt` | `addContentView(mini, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))` 覆盖了 `MiniPlayerView` 构造时设好的 16:9 宽度 + 顶部状态栏 margin + CENTER 定位。`addContentView` 会用传入 params 调 `addView(view, params)` 覆盖 view 自身 layoutParams → **小窗撑满全宽、失去顶部定位** | 构造处 lp 在 80-85 行设置；addContentView 覆盖语义 | 改为 `addContentView(mini, mini.layoutParams)`，保留构造参数 |
| 2 | **性能** | `SubtitleEngine.kt:85,101,105,32` | `parseClock` 每条 cue 调 2 次，每次 `Regex("...")` 重新编译；`stripTags`/`stripAssInline`/`split("\\s".toRegex())` 同理。一个字幕文件上千条 cue = 上千次正则编译 | Kotlin `Regex(pattern)` 每次构造都编译；方法在循环内 | 提为 object 级 `val CLOCK_RE/TAG_RE/ASS_INLINE_RE/SPACE_RE`，只编译一次 |
| 3 | 死代码 | `TvCoreModule.consumeSystemBack` + `MainActivity.backHandled/markBackHandled` | 返回键改由 Compose `BackHandler`/`onBackPressedDispatcher` 处理后，`consumeSystemBack` 已无任何调用点，`markBackHandled` 只写不读 | grep 全仓：仅定义处，无调用 | 删除 `consumeSystemBack`、`markBackHandled`、`backHandled` 字段 |

## 三、审查过但**撤销**的怀疑（不臆造）

| 怀疑 | 结论 | 依据 |
|---|---|---|
| `OkHttp.client(timeout)` 每次 `newBuilder().build()` 新建 client 导致连接不复用 | **撤销** | `OkGoHelper.getDefaultClient()` 是 `@Synchronized + @Volatile` 单例，`newBuilder()` 继承同一 `connectionPool`，连接可复用 |
| `DanmakuLoader.newCachedThreadPool` 无上限导致线程爆炸 | **暂不改** | 线程是 daemon + `cancel()` 用 seq 作废 + 网络超时 12s；切集速度远低于超时，实际不会失控。改固定池属过度改动 |
| `SearchScreen.onKeyEvent` 对所有键返回 true 吞掉删除键 | **撤销** | 官方示例 `SearchScreen.kt:180-197` 同样返回 true（TV 输入框焦点不逃逸设计），且配了 keyboardOptions 输入法，权威一致 |
| `SubtitleEngine` 括号 depth=-1 | **撤销（非 bug）** | 正则字符串里的 `{}` 干扰计数；去掉字符串后 depth=0，结构完整 |

## 四、验证

- 全仓库源码零 Lynx 字样；`rust/`、`quickjs-rust/` 零改动
- 改动文件括号无中途变负（结构完整）；两形态各 6 页保持
- **未本地编译**（无 SDK/JDK21，编译交 GitHub Action）：以上为静态可推导的正确性修复，需 CI 验证

## 五、说明

第二轮未发现第一轮级别的其他严重 bug——项目在弹幕/字幕/服务/播放器的核心逻辑上结构合理。剩余的"功能缺失"（如 EPG 已实现但 UI 未接、数据层仍用 PreviewData）属 P2 范围，不是 bug，本轮不改。
