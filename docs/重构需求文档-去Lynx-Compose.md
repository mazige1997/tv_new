# New TV 去 Lynx 重构 — 需求文档

> 版本：v2.2 ｜ 日期：2026-12-19 ｜ 状态：**已确认，代码重构进行中**
> 本文取代 `docs/需求文档.md`（v1.0，Lynx 架构）中已失效的技术选型部分。
> 撰写依据：5 组 Android 官方样例源码实测、`rust/` 与 `quickjs-rust/` 源码、本项目全量代码审查、本机环境实测。
> 硬约束：**`rust/`、`quickjs-rust/` 代码零改动**；UI 本地可预览；编译交 GitHub Actions，本地模拟器只做运行时调试。
>
> **v2.1 变更（用户 2026-12-19 拍板）**：
> 1. UI 基准由 AdaptiveJetStream 改为 **`tv-samples/JetStreamCompose`**（引入 `androidx.tv:tv-material`），严格照搬其 `Screens`/`NavHost`/`TabRow`/`StandardCardContainer`/`MoviesRow`/`MovieCard`/`@Preview` 写法，不自行臆造 API。
> 2. 去除 Lynx 采取**一次性彻底删除**（非分阶段并存）：删除 `frontend/`、全部 Lynx 依赖/bundle 任务/专属类/注释，重写 `TvCoreModule` 为无 Lynx 门面。
> 3. 所有 Lynx 相关**注释也一并清除**，源码层面零 "lynx" 字样。

---

## 0. 结论先行

| 项 | 决策（v2.2） |
|---|---|
| 构建形态 | **4 个 APK = 形态(leanback/mobile) × ABI(arm64/v7a)**。leanback(TV) 与 mobile(手机) 各自独立 APK，共用数据层，UI 按 sourceSet 分离 |
| leanback UI | **tv-material（照搬 JetStreamCompose）**：顶部 TabRow + Carousel + StandardCardContainer + 遥控焦点 |
| mobile UI | **Material3（触摸/鼠标友好）**：Scaffold + 底部 NavigationBar + 卡片信息流（对标主流 App） |
| UI 技术栈 | **Jetpack Compose**（两个形态分别用 tv-material / Material3），严格照搬官方示例 API，不臆造 |
| 遥控器焦点 | **Compose/tv-material 原生焦点**（Surface 的 focusedBorder/focusedScale + `FocusRequester`/`focusRestorer`），删除 Lynx 自研焦点管理器与 CSS `:focus` |
| 状态管理 | **ViewModels + sealed UiState + collectAsStateWithLifecycle**（对齐 JetStreamCompose 各页 ViewModel）；本轮先以 PreviewData 填充，P2 接真实数据 |
| 数据链路 | UI 经 `TvCoreModule` 门面调 `SiteRepository`/`NativeCore`，**整体删除 `@LynxMethod` 桥层与 Promise 异步壳** |
| rust 角色 | 保持不变，继续作为纯数据/IO 能力层（配置解码、直播解析、m3u8 净化、弹幕、QuickJS、本地代理）；JNI `external` 声明保留（符号绑定要求） |
| 本地预览 | `.workbuddy/sub.json`/`52home.json`/`52cat.json` 离线订阅数据驱动 `@Preview` + 浏览器静态原型 |
| 去除方式 | **一次性彻底删除**（含注释），非分阶段并存 |
| 编译/调试 | GitHub Actions 编译；MuMu 模拟器（已连通 `a55x`）运行时调试；`@Preview` 本地看 UI |

---

## 1. 背景与去 Lynx 动机

### 1.1 现状（源码可查）

本项目当前是 Lynx + Rust 架构：`frontend/` 是 ReactLynx（TSX + CSS，产出 `main.lynx.bundle`），Android 宿主用 `LynxView` 加载 bundle，`TvCoreModule` 通过 `@LynxMethod` 暴露 70+ 方法给 JS。

### 1.2 三类系统性问题（承接 v1.0 需求文档，均已在源码确认）

1. **样式失控**：`app.css` 虽已从 4668 行降到 3350 行，但同一选择器重复定义几十次，靠"追加更高特异性规则"覆盖，视觉结果不可预测。
2. **遥控器焦点是空壳**：Lynx core 不处理 D-pad，靠 `MainActivity.dispatchKeyEvent` 转发 + 前端 `remoteFocus.ts` 自研空间导航 + CSS `:focus`。这套是纯补丁，成本高、易错位。
3. **迭代链路过重**：改一行 UI 要 `npm build` → Gradle `prepareLynxBundle` → 云编译 APK → 安装，无法本地快速预览。用户的原始诉求即"不再 GitHub Action 云编译不断试错"。

### 1.3 去 Lynx 的直接收益

- 焦点、布局、动画全部回归 Compose 原生能力，删除自研焦点管理器和 CSS 特异性战争。
- 状态管理用 ViewModel/StateFlow，天然解决 v1.0 文档列出的并发/生命周期 bug（代际守卫 → `flatMapLatest` + `viewModelScope` 取消）。
- UI 与数据同处 Kotlin，`@LynxMethod` 桥层整体消失，调用链从 4 层降到 2 层。
- 编译链路只剩 Gradle 一条，本地可 `@Preview` + 模拟器调试。

---

## 2. 5 组官方样例研究结论

> 以下每条均标注样例源码路径，作为设计依据，非主观臆断。

### 2.1 tv-samples — JetStreamCompose / TvMaterialCatalog

| 观察 | 证据路径 |
|---|---|
| ComponentActivity + `setContent { MaterialTheme { App() } }` 作为宿主，无第三方 UI 引擎 | `JetStreamCompose/jetstream/src/main/java/com/google/jetstream/MainActivity.kt` |
| 导航栏 `NavHost` + `sealed` 路由，`BackPressHandledArea` 用 `onPreviewKeyEvent` 处理返回键 | `.../presentation/App.kt`、`.../screens/dashboard/DashboardScreen.kt` |
| 焦点用 `FocusRequester.createRefs()` + `focusRestorer { firstItem }` + `focusProperties { left = Cancel }` 原生实现 | `.../presentation/common/MoviesRow.kt` |
| 卡片焦点态用 `onFocusChanged` 驱动 `animateFloatAsState`，无 CSS | `.../MoviesRow.kt` 的 `MoviesRowItemText` |
| 轮播用 `Carousel` + `CarouselState`，长列表用 `LazyRow`/`LazyVerticalGrid` 原生复用 | `.../screens/home/FeaturedMoviesCarousel.kt`、`TvMaterialCatalog/.../HomeGrid.kt` |

**结论**：TV 焦点/导航/长列表是 Compose 原生能力，Lynx 那套自研焦点管理器没有存在必要。

### 2.2 compose-samples — Jetcaster/tv

| 观察 | 证据路径 |
|---|---|
| `ViewModel` + `StateFlow` + `combine` + `flatMapLatest` 组合多源异步状态，末尾 `stateIn(WhileSubscribed)` | `Jetcaster/tv/src/main/java/com/example/jetcaster/tv/ui/discover/DiscoverScreenViewModel.kt` |
| `sealed interface UiState { Loading, Ready }` 表达加载态 | 同上 |
| `AppState` 用 `sealed interface Screen` 集中管理路由与导航意图 | `.../ui/JetcasterAppState.kt` |
| 编译用 `composeCompiler { stabilityConfigurationFiles }` 管理稳定性 | `Jetcaster/tv/build.gradle.kts` |

**结论**：这正是本项目"多站点异步 spider 数据 + 多页面导航"的参考模型，替代前端 `useAsyncGuard` + 几十个 `useState`。

### 2.3 adaptive-apps-samples — 用户选定路线

| 观察 | 证据路径 |
|---|---|
| Adaptive JetStream：单二进制适配多形态，使用 Compose Material3，而非电视专用组件 | `adaptive-apps-samples/README.md`、`AdaptiveJetStream/` |
| `MediaQuery` 根据屏幕尺寸/折叠/指针精度实时调整布局 | `MediaQuery/app/src/main/java/com/example/mediaquerysample/MediaQuerySample.kt` |
| CanonicalLayouts 的 List-Detail 是大屏标准范式 | `CanonicalLayouts/list-detail-compose/.../ui/ListDetailSample.kt` |

**结论**：本项目单 APK 手机/TV 自适应，采用 `WindowSizeClass` + Material3（**不引入 tv-material**），沿用现有 `DeviceProfileProvider` 的横竖屏判定思路，但改用 Compose `WindowSizeClass` 实现。

### 2.4 performance-samples

| 观察 | 证据路径 |
|---|---|
| `JankStats` 检测卡顿帧，可挂到 Scaffold 上做可观测性 | `JankStatsSample/app/src/main/java/com/example/jankstats/compose/JankStatsScaffold.kt` |
| `RecompositionTracing` 用 Perfetto + recomposition trace 定位重组热点 | `RecompositionTracing/record_recomposition_trace.py` |
| Macro/Microbenchmark 测启动与滚动 jank | `MacrobenchmarkSample/`、`MicrobenchmarkSample/` |

**结论**：长列表用 `LazyColumn/LazyGrid/LazyRow` 原生复用（替代 Lynx `<list>`）；本期先落地 Lazy 列表，JankStats/追踪脚本作为可选增强，不阻塞主重构。

### 2.5 kotlin-multiplatform-samples — Fruitties

| 观察 | 证据路径 |
|---|---|
| `shared/commonMain` 放 ViewModel/Repository/Model，`androidMain`/`iosMain` 放平台实现 | `Fruitties/shared/src/commonMain/kotlin/com/example/fruitties/` |
| Repository 层统一数据源，ViewModel 不直接碰平台 API | `.../DataRepository.kt`、`.../viewmodel/FruittieViewModel.kt` |

**结论**：本项目 rust 已是跨平台核心，但当前只有 Android 端，**本期不引入 KMP**（避免扩大范围）；借鉴其"Repository + ViewModel 分层、Activity 不直接编排业务"的结构。

---

## 3. rust 能力边界（源码实测）

### 3.1 `rust/core` 提供的能力

| 模块 | 关键 API | 用途 |
|---|---|---|
| `config` | `find_result` / `get_img_jar` | 订阅配置解码、jar 提取 |
| `crypto` | `md5_hex` / `base64_*` / `aes_*` / `is_json` | 加密解密、编码 |
| `live` | `parse_to_json` / `parse_simple` / `normalize_group_name` | 直播源文本解析、分组 |
| `m3u8` | `purify` / `purify_to_json` / `rewrite`/`resolve_uri` | 广告过滤、m3u8 净化 |
| `danmaku` | `parse_danmu_xml` / `parse_search_list` / `comment_json_to_xml` | 弹幕解析 |
| `http`/`router`/`server`/`proxy` | `parse_request` / `route` / `HttpServer` / `rewrite_proxy_content` | 本地 HTTP 代理服务 |
| `url` | `join_url` | URL 拼接 |

### 3.2 `rust/jni` 导出符号（JNI 绑定，包名固定）

`md5Hex` / `joinUrl` / `parseLive` / `parseLiveSimple` / `decodeConfig` / `extractJar` / `purifyM3u8` / `rewriteM3u8Proxy` / `parseDanmuXml` / `commentJsonToXml` / `parseDanmuSearchList` / `parseBuiltinDanmuSearchList` / `parseDanmuUrl` / `startServer` / `stopServer` / `isServerRunning` / `setServerM3u8` / `JNI_OnLoad`，以及 QuickJS 系列 JNI。

### 3.3 边界结论

- rust **不含 UI、不含 spider 站点编排**。spider 编排在 Kotlin `SiteRepository`（`JsLoader`/`JarLoader` + QuickJS），本次**保留**。
- `android/.../com/newtv/core/NativeCore.kt` 的 `external fun` 声明**必须保留**（JNI 符号名 `Java_com_newtv_core_NativeCore_*` 与包名绑定）。
- 去 Lynx 不改 rust，也不改 `SiteRepository` 的 spider 调用逻辑，只改"谁调用它"。

---

## 4. 目标架构

```
┌─────────────────────────────────────────────────────┐
│  Compose UI（Material3 + WindowSizeClass 自适应）      │
│  Home / Live / Search / Detail / Settings / Share     │
│  ├─ ViewModel（StateFlow + sealed UiState）           │
│  └─ @Preview（离线订阅数据驱动，本地可看）              │
├─────────────────────────────────────────────────────┤
│  Kotlin Repository 层（保留 / 轻改）                    │
│  SiteRepository(spider) / AppPrefs / TvRepository(新)  │
├─────────────────────────────────────────────────────┤
│  原生能力（保留，与 Lynx 无关）                          │
│  NativeCore(rust JNI) / RemoteServer / 播放器 / 小窗    │
└─────────────────────────────────────────────────────┘
```

### 4.1 文件级变更清单

**删除（Lynx 专属）：**
- `frontend/` 整个目录（ReactLynx 源码、bundle、node_modules）
- `android/app/src/main/assets/main.lynx.bundle`
- `AssetsTemplateProvider.kt`、`DevTemplateProvider.kt`、`LynxEventBus.kt`
- `TvCoreModule.kt` 的 `@LynxMethod` 桥层（方法体迁入 Repository）
- `MainActivity.kt` 中的 `LynxView` 初始化与 bundle 热重载逻辑
- `build.gradle.kts` 中 Lynx 依赖、`prepareLynxBundle` 任务、`proguard-rules.pro` 的 `-keep com.lynx`

**保留（与 Lynx 无关）：**
- `rust/`、`quickjs-rust/`（硬约束，零改动）
- `SiteRepository.kt`、`AppPrefs.kt`、`NativeCore.kt`、`DeviceProfileProvider.kt`（后者改为 Compose WindowSizeClass 或保留只读能力）
- `PlayActivity.kt`、`SniffActivity.kt`、`MiniPlayerView.kt`、`Danmaku*`、`Subtitle*`、`QRCodeGen.kt`、`ServerBridge.kt`、`RemoteServer.kt`
- `player/` 模块、`assets/web/` 管理页

**新增（Compose 层）：**
- `ui/theme/`：Material3 主题、颜色、字体（浅色单主题，对齐旧 CSS token）
- `ui/navigation/`：sealed Screen 路由 + NavHost
- `ui/screen/`：Home / Live / Search / Detail / Settings / Share
- `ui/component/`：MediaCard / SectionRow / SourceSheet / 通用控件
- `repository/TvRepository.kt`：统一封装 `SiteRepository` + `NativeCore` + `AppPrefs`，暴露 `suspend` 函数与 `Flow`
- `ui/*ViewModel.kt`：各页面状态
- `ui/preview/`：`@Preview` 用的离线样本数据（从 `.workbuddy/*.json` 提取）

### 4.2 数据链路（去 Lynx 前后对照）

```
去 Lynx 前：TS nativeCore → @LynxMethod → Kotlin SiteRepository/NativeCore → rust
去 Lynx 后：Compose ViewModel → TvRepository(suspend/Flow) → SiteRepository/NativeCore → rust
```

- 现有 `xxxAsync(promise)` 改为 `suspend fun`（内部 `withContext(Dispatchers.IO)`），取消 JS Promise 回调。
- 全局事件（远程搜索 `remoteSearch`、配置变更 `remoteConfigChanged`）：`LynxEventBus` 改为 `MutableSharedFlow`，ViewModel 订阅。
- 返回键：`onBackPressedDispatcher` + `BackHandler` 替代 `LynxEventBus.emit("systemBack")`。

---

## 5. UI 本地预览方案（关键诉求）

### 5.1 离线数据（已存在，实测确认）

| 文件 | 内容 | 用途 |
|---|---|---|
| `.workbuddy/sub.json` | 订阅配置（约 20 个站点，含 api/名称/能力位） | 站点切换预览 |
| `.workbuddy/52home.json` | 站点首页（class 分类 + filters + list 列表） | 首页/分类预览 |
| `.workbuddy/52cat.json` | 分类内容 | 分类页预览 |

补充：`assets/movies.json` 一类样例数据仅作占位，真实预览以上述订阅样本为准。

### 5.2 预览手段

1. **Compose `@Preview`**：每个页面提供 `Preview` 函数，注入离线数据，Android Studio 预览面板即时看效果，无需编译 APK。
2. **浏览器静态原型**：先做一份 HTML 原型页（反映目标 UI 结构与离线数据），浏览器直接打开，确认视觉与信息架构后再写 Compose 代码——这就是"先预览、边改边看"。
3. **模拟器调试**：MuMu 已启动并连通（实测设备 `a55x`，`127.0.0.1:16384` / `:5555` / `:7555` 均可连接）。CI 产出的 APK 装到模拟器做运行时调试，验证焦点、导航、播放器与数据链路。

### 5.3 编译与调试分工（用户已确认 2026-12-19）

**决策：APK 编译交给 GitHub Actions，本地模拟器只做运行时调试。** 本机不追求 Gradle 编译环境，UI 迭代靠浏览器原型 + `@Preview` 先行验证，只有需要装到模拟器跑的里程碑才触发 CI 编译，避免"每改一笔就云编译试错"。

| 项 | 实测结果 | 在本方案中的角色 |
|---|---|---|
| APK 编译 | 本机 `ANDROID_HOME`/SDK_ROOT 为空、仅 JDK25（项目要 21）、无 Compose 缓存 | **不做本地编译**，统一走 GitHub Actions |
| 模拟器 | MuMu 已启动，`a55x` 设备经 `127.0.0.1:16384`/`5555`/`7555` 连通（实测） | CI APK 下载后 `adb install`，做运行时调试 |
| 本地 UI 预览 | 浏览器原型 + Compose `@Preview` + 离线订阅数据 | 主力迭代手段，不需要编译 APK |
| rust/quickjs | cargo 可用（`~/.cargo/bin/cargo.exe`） | 保持不动，CI 内交叉编译 |

> 结论：**本地预览（浏览器原型 + `@Preview`）负责快速视觉迭代；GitHub Actions 负责编译；MuMu 模拟器负责运行时调试**。三者分工明确，不再依赖本地 SDK/JDK21，也不把每次 UI 改动都丢给云编译。

---

## 6. 功能需求（FR）

- **FR-1 技术栈替换**：删除 Lynx 及其 bundle 链路，改用 Compose Material3 + WindowSizeClass。
- **FR-2 页面完整迁移**：首页、直播、搜索、详情、设置、分享、历史、收藏，功能对齐现有前端。
- **FR-3 数据链路**：`TvRepository` 统一封装，ViewModel 用 StateFlow 暴露 UiState，异步用 `suspend`/`Flow`。
- **FR-4 遥控器焦点**：Compose 原生焦点系统；边界停住不环绕（沿用 v1.0 用户决策）。
- **FR-5 播放器链路**：保留 PlayActivity/小窗，去 Lynx 后由 Compose 事件触发；小窗进全屏续播语义不变。
- **FR-6 设置与持久化**：设置项写入 `AppPrefs`（与播放器等原生页共用），保持键名不变。
- **FR-7 远程服务**：`ServerBridge`/`RemoteServer` 保留，事件下发从 `LynxEventBus` 改为 SharedFlow。
- **FR-8 本地预览**：每页提供 `@Preview` + 离线数据；先出浏览器原型确认视觉。
- **FR-9 rust 零改动**：`rust/` 与 `quickjs-rust/` 不出现任何 diff。

---

## 7. 非功能需求（NFR）

- **NFR-1 可验证性**：每个阶段可用 `@Preview`/浏览器原型看效果；不依赖云编译试错。
- **NFR-2 最小改动**：能复用的 Kotlin 类一律保留，只改调用方；不重写 rust 与 spider。
- **NFR-3 诚实边界**：本机无法编译/无真 TV 的项明确标注，需用户/CI 验证。
- **NFR-4 编译约束**：Compose Compiler 与 Kotlin 版本需匹配（样例用 Kotlin 2.1.0 + compose compiler plugin），本项目当前 Kotlin 2.5.0/AGP 9.4.1，落地时按实际可用版本仲裁，**先验证再定版**。

---

## 8. 验收标准（AC）

| 编号 | 验收项 | 方法 |
|---|---|---|
| AC-1 | 全仓库无 Lynx 依赖 | `grep -ri lynx` 在源码/gradle/package.json 为零（文档与 git 历史除外） |
| AC-2 | rust 与 quickjs-rust 零改动 | `git diff -- rust quickjs-rust` 为空 |
| AC-3 | 前端目录删除 | `frontend/` 不存在，Gradle 无 bundle 拷贝任务 |
| AC-4 | Compose 页面齐全 | 首页/直播/搜索/详情/设置/分享/历史/收藏均有 Composable + Preview |
| AC-5 | 焦点原生化 | 无 `remoteFocus.ts`、无 `TvFocusable`，方向键由 Compose 焦点系统驱动 |
| AC-6 | 数据链路通 | 离线数据下首页/分类/详情/搜索可展示（`@Preview` 验证） |
| AC-7 | 编译通过 | GitHub Actions 流水线产出 Compose 版 APK（里程碑触发） |
| AC-8 | 回归清单 | 首页→分类→详情→小窗→全屏→返回→换源→搜索→设置→直播 |
| AC-9 | 本地预览可用 | 浏览器原型 + `@Preview` 均可在无云编译情况下查看 |

---

## 9. 分期计划

| 阶段 | 内容 | 验证 |
|---|---|---|
| **P0** | 本需求文档确认 | 用户确认 |
| **P1 骨架** | Gradle 去 Lynx 加 Compose；MainActivity 改 ComponentActivity；主题与 Material3 | `@Preview` 空壳 |
| **P2 数据层** | TvRepository + ViewModel + SharedFlow 事件总线；异步改 suspend | 离线数据单元测试/`@Preview` |
| **P3 UI 页面** | 首页→搜索→详情→直播→设置→分享/历史（按依赖顺序，每页配 `@Preview`） | 浏览器原型 + `@Preview` 逐页对比 |
| **P4 播放器/服务** | PlayActivity/小窗/远程服务去 Lynx 事件依赖 | CI APK 装 MuMu 模拟器调试 |
| **P5 清理与验证** | 删 `frontend/`；文档更新；跑 AC 全表 | 编译 + 回归清单 |

> 每阶段完成先验证再进入下一阶段；禁止跳步回到"报一个修一个"。

---

## 10. 风险与回滚

| 风险 | 缓解 |
|---|---|
| Compose Compiler 与 Kotlin 2.5/AGP 9 版本冲突 | P1 先做最小骨架验证版本仲裁，成功后再铺开 |
| 本机无 SDK/JDK21 无法编译 | 用浏览器原型 + `@Preview` 做本地预览；编译统一交 GitHub Actions，里程碑 APK 装 MuMu 调试 |
| 页面功能迁移遗漏 | 以现有前端 8 个页面为清单逐页对齐，AC-4 核验 |
| 遥控器在 TV 上表现差异 | Compose 焦点系统在模拟器用方向键验证；真 TV 交用户 |
| 误改 rust 导致 JNI 符号变化 | AC-2 用 git diff 卡死；`NativeCore.kt` external 声明列入保护清单 |

---

## 11. 确认状态

| 项 | 状态 |
|---|---|
| 技术栈 = Compose Material3 + WindowSizeClass（不引入 tv-material） | ✅ 用户已确认 2026-12-19 |
| 推进方式 = 文档→确认→分阶段重构（P1→P5） | ✅ 用户已确认 2026-12-19 |
| 编译 = GitHub Actions；本地模拟器（MuMu 已连通）只做运行时调试 | ✅ 用户已确认 2026-12-19 |
| 离线预览数据 = `.workbuddy/sub.json` / `52home.json` / `52cat.json` | 默认采用，如有异议请指出 |

> 以上核心决策均已确认。**文档确认完成，可进入 P1 骨架重构。** 如无进一步修改意见，我将按文档开始 P1。
