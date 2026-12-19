# 新写 UI 代码审查报告（对照 5 组官方示例）

> 日期：2026-12-19 ｜ 范围：leanback/mobile/main 三个 sourceSet 全部新写 Kotlin（29 文件）
> 方法：逐文件通读 + 编译期静态扫描 + 运行期逻辑推导；每条结论标注官方示例出处，不臆造。
> 背景：前三轮 bug 审查聚焦运行时逻辑，漏检了 4 处编译错误；本轮专门审查"自己新写的 UI"。

## 一、发现并修复的问题

| # | 类型 | 文件 | 问题 | 修复依据 |
|---|---|---|---|---|
| 1 | **运行期 Bug** | `mobile/Screens.kt:21` | `withArgs` 用 `joinToString("/")`，输出 `Detailc1`（无前导斜杠），与导航 route `Detail/{itemId}` 不匹配 → **手机端点任何影片都打不开详情** | 官方 `Screens.kt:51-55` 和 leanback 版均为 `append("/$arg")`；改为一致实现 |
| 2 | **运行期 Bug** | `leanback/Screens.kt` | `Search` 非 tab，且 HomeScreen 的 `onOpenSearch` 参数从未使用 → **TV 端搜索页完全不可达** | 官方 `Screens.kt:37` 为 `Search(isTabItem=true)`；把 Search 加入 tabScreens |
| 3 | **运行期 Bug** | `mobile/DetailScreen.kt` | 缺 `BackHandler`，系统返回键无法退出详情页（TV 版有） | 官方 `MovieDetailsScreen.kt:55`；补 `BackHandler(onBack=onBack)` |
| 4 | 死参数 | `leanback/App.kt` + `HomeScreen.kt` | `onOpenSearch`/`onGoLive` 传入但不用 | 已随 #2 删除 |
| 5 | 死参数 | 两个 `App.kt` + `MainActivity.kt` + `LiveScreen.kt` | `onActivityBackPressed` 全链路只传不用；Compose 返回键由 NavController + BackHandler 处理 | 删除整条死参数链 |
| 6 | 代码质量 | 2×MainActivity + mobile/HomeScreen | 5 个未使用 import | 清理 |

## 二、经核实撤销的怀疑（不臆造）

| 怀疑 | 核实结论 |
|---|---|
| `TopBar.onFocus → onSelect` 会导致焦点扫过就跳页 | 官方 `DashboardTopBar.kt:134` 正是 `onFocus = { onScreenSelection(screen) }`，`DashboardScreen.kt:178-185` 的 onScreenSelection 就是 navigate —— **行为一致，非 bug** |
| `drawWithContent` lambda 内调用 composable | 精确检查块内只有 `gradientColor` 局部变量（已在 composable 上下文取好），无 MaterialTheme 调用 —— **非 bug** |
| `KeyboardOptions(autoCorrectEnabled=)` API 不兼容 | 官方 `SearchScreen.kt:205` 同款 —— **非 bug** |
| `lightColorScheme(background=)` / `Card(onClick=)` / `HorizontalDivider` 不兼容 | performance/adaptive 多组示例同款 —— **非 bug** |
| `Modifier.fillMaxSize().weight(1f)` 上下文 | weight 在 ColumnScope 内调用，合法 |
| `LazyListScope.group` 全限定名 | 是扩展函数定义，合法 |
| `ContextCompat.checkSelfPermission` 等全限定名 | 是对象静态方法调用，合法 |

## 三、静态扫描结果

- 编译期符号 import 完整性：0 问题
- 括号平衡：10 个改动文件全部通过
- 全仓库源码零 Lynx 字样；rust 本轮零改动

## 四、第二轮交叉审查（CI 修完 leanback/mobile 编译错误后）

针对 CI 逐轮暴露的编译错误，做全 flavor 交叉审查，结论：**未发现新的确定性 bug**，以下逐条核实均与官方示例一致：

| 核对项 | 结论 |
|---|---|
| 导航闭环 `invoke()`/`withArgs()` | 两版均为 `invoke()` 生成 `Detail/{itemId}` 占位符、`withArgs()` 生成 `Detail/c1` 实际值，与官方 `Screens.kt:47-55` 完全一致 |
| `CarouselSaver` 属性名 | `activeItemIndex` 与官方 `FeaturedMoviesCarousel.kt:78-81` 一致 |
| Carousel 关键参数 | `itemCount`/`carouselState`/`carouselIndicator`/`contentTransform` 全部对齐示例（仅动画时长 300 vs 1000 的差异） |
| TopBar 选中态同步 | `DisposableEffect + OnDestinationChangedListener` 与官方 `DashboardScreen.kt:107-117` 一致；Detail 页 route 含 `{itemId}` 不匹配 name 是**正确行为**（保持来源 tab 选中） |
| 返回键链路 | Navigation Compose 自动处理系统返回键；Detail 页额外 `BackHandler` 与官方 `MovieDetailsScreen.kt:55` 一致 |
| 函数签名与调用点 | 全部 Composable 的参数签名与调用点匹配 |

### 关键避坑点：material3 与 tv-material 同名组件 API 差异

**这是 CI 报 `ListItem` 重载错误的根因，务必记住：**

| 组件 | tv-material（leanback） | material3（mobile） |
|---|---|---|
| `ListItem` | 有 `onClick`/`selected`/`scale`/`colors`/`shape` 参数 | `headlineContent` 重载**无 onClick**；点击用 `Modifier.clickable {}`（官方 `HelpAndSupportSection.kt:73-77`） |
| `Surface` | `ClickableSurfaceDefaults.colors(shape/border/scale)` | 无此 API，用 `Surface(color=, onClick=)` |
| `Card` | `Card(onClick=)` | `Card(onClick=)`（1.2+ 支持，示例同款） |
| `Typography` | `androidx.tv.material3.Typography` | `androidx.compose.material3.Typography` |

**规则**：改任一 flavor 的 UI 时，先看该 flavor 的 import 是 `androidx.tv.material3` 还是 `androidx.compose.material3`，同名组件 API 不可互抄。

## 五、验证边界

本机无 Android SDK/JDK21，**未本地编译**。本轮修复的运行期 bug（导航 route 不匹配、搜索页不可达、返回键失效）和 CI 暴露的编译错误（ListItem 重载等）均为对照官方示例的确定性修复，需 CI 编译 + 模拟器实测确认。

