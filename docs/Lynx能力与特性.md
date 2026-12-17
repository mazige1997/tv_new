# Lynx 能力与特性（基于本地源码 E:/lynx-develop/lynx-develop）

> 本文是**源码级事实**，不是官方宣传文案。所有结论都标注了源码出处（文件:行号 或 文件名）。
> 源码版本：本仓库根目录 `E:/lynx-develop/lynx-develop`（含 agents/ AI 知识库）。
> 用途：本项目（tv_new）设计与编码的**能力边界依据**。凡是"Lynx 能不能做 X"的问题，先查本文，再查源码。

---

## 1. 总体架构

### 1.1 三大执行平面（core/AGENTS.md）

| 平面 | 目录 | 职责 |
|---|---|---|
| **Renderer** | `core/renderer/` | CSS 解析与应用、DOM/元素树、TASM 页面装配、布局管线(pipeline)、Starlight 布局引擎、信号(signal)、worklet |
| **Runtime** | `core/runtime/` | JS 运行时胶水、Lepus/LepusNG 执行栈、原生模块绑定、字节码 |
| **Shell** | `core/shell/` | 多线程 shell 编排、Actor 所有权、跨线程 mediator/proxy、平台桥 |

三层之间通过 `core/shared_data/`（白板式共享状态）握手。**"状态更新了但没人反应"类 bug 常发生在 shared_data 契约上**。

### 1.2 线程模型（core/base/threading/AGENTS.md + shell/AGENTS.md）

- 四类 TaskRunner：**UI、TASM、Layout、JS**，由 `TaskRunnerManufactor` 决定线程拓扑。
- 支持线程合并（`thread_merger.*`）与 VSync 对齐消息循环（`setEnableVSyncAlignedMessageLoop`）。
- Shell 采用 **Actor 所有权模型**：跨线程必须走 `Act()`（完整，含 BeforeInvoked/AfterInvoked 钩子，会 flush pending painting）或 `ActLite()`（轻量只读/纯 setter）。
- **对本项目的启示**：JS 的 setState 在 JS runner 执行，布局在 Layout runner，UI 建立在 UI 线程——JS 侧高频 setState 的代价是跨线程同步与管线调度，TV 上更要避免。

### 1.3 渲染路径

- 本项目使用 **TASM 路径**（LynxUI/LynxFlattenUI，Android 原生 View 渲染）。
- Lynx 还有 **Clay 自绘引擎**（`clay/`，含 shell/engine/view 层的 keyevent 处理）——本项目未使用。

---

## 2. 事件系统（core/event/AGENTS.md，源码证实）

### 2.1 传播语义

`EventDispatcher.DispatchEvent` 顺序：**冲突/参数处理 → global → capture（自根向目标）→ at-target → bubble（自目标向根）**。

- 监听器选项 bit：`capture / catch / global / once / passive`。
- `stopPropagation` / `stopImmediatePropagation` / `catch` 均使结果标记 `kCanceledByEventHandler` 并终止传播。
- event_path 用 `fml::WeakPtr`，派发中节点失效会被跳过。
- **注意**：`TouchEvent.long_press_consumed_` 是跨派发的静态状态。

### 2.2 事件类型

Core 事件子类：`touch_event`、`keyboard_event`、`custom_event`。`EventType` 含 Touch/Mouse/**Keyboard**/Wheel/Bubble/Custom（fiber_element.cc:129-142，Keyboard/BubbleEvent 走冒泡）。

### 2.3 前端可用 bind* 事件全集（js_libraries/types/types/common/events.d.ts，源码枚举）

```
bindtap bindlongpress bindlongtap
bindtouchstart bindtouchmove bindtouchend bindtouchcancel
bindmousedown/up/move/enter/leave/click/dblclick/longpress（鼠标全家）
bindpointerdown/up/move/enter/leave/over/out/cancel（指针全家）
bindblur bindfocus
bindkeydown bindkeyup          ← 存在（见 §7 TV 专项的触发限制）
bindlayoutchange               ← 布局变化（diff 后触发）
bindanimationstart/iteration/end/cancel
bindaccessibilityaction
```

另有 list 专属：`bindscroll / bindscrolltoupper / bindscrolltolower / bindscrollstatechange`（list.d.ts:939-980）。

### 2.4 原生 → 前端事件通道

| API | 用途 | 备注 |
|---|---|---|
| `LynxView.sendGlobalEvent(name, JavaOnlyArray)` (LynxView.java:723) | 发全局事件给 JS | 项目内 `LynxEventBus` 即此用法 |
| `LynxView.sendGlobalEventToLepus(name, List)` (:742) | 发给 Lepus 侧 | |
| `LynxView.triggerEventBus(name, params)` (:2097) | 事件总线 | |
| `LynxContext.sendKeyEvent(keyCode, name)` (LynxContext.java:856) | 组装 GlobalEventEmitter 键事件 | **全仓无调用者（dead API）**，不可依赖 |

---

## 3. CSS 能力边界（源码实测级结论）

### 3.1 伪类/伪元素：解析器接受 ≠ 运行时匹配

**NG 选择器解析器**（`core/renderer/css/ng/selector/css_selector_parser.cc:193-201+`）接受大量伪类：`has/is/dir/lang/not/nth-child/nth-last-child/nth-of-type/first-child/last-child/only-child/empty/checked/default/enabled/disabled/root/first-letter/first-line/placeholder/selection/backdrop/before/after/link/odd/even/where/i/s`。

**但 matcher**（`ng/matcher/selector_matcher.cc:128-184`）只实现：

| 伪类 | 源码依据 | 结论 |
|---|---|---|
| `:hover` | `kPseudoHover → HasPseudoState(kPseudoStateHover)` | ✅ 生效 |
| `:active` | `kPseudoActive → kPseudoStateActive` | ✅ 生效 |
| `:focus` | `kPseudoFocus → kPseudoStateFocus` | ✅ 生效（触摸/输入焦点，**非 D-pad**） |
| `:root` | `kPseudoRoot` | ✅ 生效 |
| `:not()` | `kPseudoNot` 分支 | ✅ 生效 |
| placeholder/selection | 文本组件伪状态 | ✅（text 组件内） |
| **`:has()`** | **matcher 无分支** | ⚠️ **可解析、永不匹配**。与本项目 `.content:has(.detail-page)` 实测无效完全吻合 |
| nth-child/empty/checked 等 | matcher 无分支 | ⚠️ 同上，写不报错但不生效 |

legacy 路径（`css_sheet.cc:36-40`）也只认 active/focus/hover。

> **铁律**：官方文档说"支持 :active/:hover/:not()/:root"是准确的。写任何伪类前对照本表；`:has()` 在 Lynx 里是陷阱。

### 3.2 Adopted StyleSheets（运行时注入样式，css/AGENTS.md）

- `ElementManager.AdoptStyleSheet` 可在**运行时注入样式表**，级联优先级**最高**（高于打包内嵌）。
- 读写有 `std::shared_mutex` 保护；keyframes 查找按逆序（新优先）。
- **对本项目的价值**：主题切换/焦点样式可考虑运行时注入，不必全部塞进 4600 行静态 CSS。

### 3.3 其他

- CSS 变量、keyframes、transition、transform（`css/transforms/`）齐全。
- 新特性走 **NG 路径**（`css/ng/`），非 NG 是兼容面。

---

## 4. UI 元素全集（js_libraries/types/types/common/element/element.d.ts imports）

前端可用元素（官方类型声明的完整 import 列表）：

```
view  text  image  inline-image  list  list-item  page  scroll-view
input  textarea  frame  overlay  scroll-coordinator（header/slot/toolbar/slot-drag）
svg  title-bar-view  refresh  viewpager  blur-view  webview
transfer-view  markdown  map  map-marker  video
```

**Android 平台原生实现**（`platform/android/.../behavior/ui/`）：view、text（含 inline-text/p）、image、scroll、list、swiper、frame、shapes、accessibility、transfer、background、exposure。

各元素带 UIMethods 的：list / scroll-view / video / image / text / input / viewpager / refresh / scroll-coordinator / markdown / map / webview（元素直调 UI 方法经 SelectorQuery.invoke 触发，见 §5）。

**List 组件关键能力**（core/list/AGENTS.md + list.d.ts）：
- 布局管理器：linear / grid / staggered-grid（`decoupled_*layout_manager*`）
- 关键 props：`span-count`、`scroll-orientation`、`preload-buffer-count`、`lower-threshold`、`preloaded`
- 事件：bindscroll / bindscrolltoupper / bindscrolltolower / bindscrollstatechange
- 锚点管理（`decoupled_list_anchor_manager`）保证滚动位置稳定
- **本项目用途**：首页/搜索大列表应迁到 `<list>`（原生回收复用），替代 scroll-view 全量渲染。

---

## 5. SelectorQuery / NodesRef —— 精确能力与坑（js_libraries/lynx-core/src/modules/selectorQuery/）

### 5.1 查询入口（SelectorQuery.ts:57-207）

```
select(selector)            → INodesRef（单节点）
selectAll(selector)         → MultiNodesRef（多节点）
selectUniqueID(uid)         → INodesRef
selectReactRef(refString)   → INodesRef
selectRoot()                → select('') 整树根
in(component)               → 组件作用域
exec()                      → 提交执行
```

### 5.2 INodesRef（单节点）可用操作

- **`invoke(options)`**（nodeRef.ts:52）：调用元素 UI 方法（UI 方法名注册在 behavior，如 scroll-view 的 scrollTo、list 的 scrollToPosition 等）。
- **`boundingClientRect` / `scrollIntoView` 是元素 UI 方法，不是 NodesRef 自有方法**。
  本地新源码 `nodeRef.ts:179` 虽给 NodesRef 加了 `scrollIntoView` 语法糖，且 `types/skills/view.md` 示例写 `select('#box').boundingClientRect(cb)`，
  但**本项目实际运行的 `@lynx-js/react 0.130.0` 中 NodesRef 原型只有
  `invoke / fields / animate / setNativeProps`**（真机实测原型枚举），直接调用
  `.boundingClientRect(...)` 抛 `TypeError: ... is not a function`。
  跨版本可用的唯一写法是 `invoke({ method: 'boundingClientRect', params, success, fail })`；
  Android 实现见 `LynxBaseUI.boundingClientRect`（platform/android/.../behavior/ui/LynxBaseUI.java:944），
  返回 `left/top/right/bottom/width/height`，单位为 CSS px（原生 rect / ScreenMetrics.density）。
- `fields({id/dataset/tag/query/unique_id})`：只回元数据，**不含位置/尺寸**（nodes-ref.d.ts:24-30）。

### 5.3 MultiNodesRef（多节点）的硬限制 ⚠️

- `fields` / `path` 可用；
- **`invoke` 直接不支持**——源码原话 `data: 'selectAll not supported for invoke method'`（SelectorQuery.ts:248）。
- **没有 boundingClientRect**。

> **对本项目的直接修正**：遥控焦点管理器 v2 用了 `selectAll('.tv-focusable').invoke({method:'boundingClientRect'})` —— 源码证明**必然报错失败**，几何导航从未生效（静默退化为线性）。正确做法见 §7.3。

### 5.4 批量查询的正确姿势

SelectorQuery 内部是 **task 累积 + 一次 exec 提交**（`addQueryObject/commitTask`，SelectorQuery.ts:93/262/288）。即：

```ts
const q = lynx.createSelectorQuery();
for (const id of scopeIds) {
  q.select('#' + id).invoke({
    method: 'boundingClientRect',
    success: (res) => { /* res.left/top/width/height */ },
    fail: () => {},
  });
}
q.exec();   // 提交查询(Invoke 立即下发,exec 提交 fields/path 等任务)
```

一次 `exec()` 提交 N 个单节点查询，**这就是批量测量的官方机制**（不需要、也不能用 selectAll.invoke）。

### 5.5 bindlayoutchange（events.d.ts）

布局变化（diff 后）触发。可用于位置缓存，但 TV 焦点管理器优先用"按键时批量 exec 查询"，避免 150+ 元素常驻监听。

---

## 6. Android 平台 API（platform/android/lynx_android）

### 6.1 LynxView 公开方法分类（LynxView.java 实测枚举）

| 类别 | 方法 |
|---|---|
| 渲染 | renderTemplate(Bundle/Url/SSR)、loadTemplate(LynxLoadMeta)、loadLynxML、reloadTemplate、processLayout*、syncFlush、processRender、setEnableUIFlush、startLynxRuntime |
| 数据 | updateData(json/Map/TemplateData, processorName?)、resetData、updateGlobalProps、setGlobalProps、getCurrentData、updateMetaData |
| 生命周期 | onEnterForeground/Background、pause/resume、destroy、attachEngineToUIThread/detachEngineFromUIThread |
| 动态组件 | registerLazyBundle、registerDynamicComponent、preloadDynamicComponents(urls) |
| 输入 | **dispatchKeyEvent(KeyEvent)**、dispatchTouchEvent、onInterceptTouchEvent、onTouchEvent |
| 查询/元素 | getLynxElementRoot、updateViewport、updateInsets(LynxViewInsets)、updateFontScale、updateColorScheme(LynxColorScheme)、setTheme(LynxTheme) |
| 事件 | sendGlobalEvent、sendGlobalEventToLepus、triggerEventBus |
| 性能/调试 | setExtraTiming、setLongTaskMonitorEnabled、setFluencyTracerEnabled、takeHeapSnapshot、pageOutJSRuntimeMemory、setEnableUserCodeCache、setEnableUserBytecode |
| 其他 | setSessionStorageItem/getSessionStorageItem、addRuntimeLifecycleListener、getMeaningfulPaintingAreas、bindDrawChildHook、setImageInterceptor |

### 6.2 LynxViewBuilder 关键配置（LynxViewBuilder.java 枚举）

- **线程/调度**：`setThreadStrategyForRendering`、`setEnableVSyncAlignedMessageLoop`、`setEnableMultiAsyncThread`、`setEnableSyncFlush`、`setEnableLayoutSafepoint`
- **性能**：`setEnableLayoutOnly`、`setEnableCreateViewAsync`、`setEnableAutoConcurrency`、`setEnablePreUpdateData`、`setEnableUserCodeCache/setCodeCacheSourceUrl`、`setEnableUserBytecode/setBytecodeSourceUrl`、`setEnablePendingJsTask`、`setEnableNativeLifecycleOptimization`
- **注入**：`addBehavior(s)`（Behavior 链）、`setLynxModuleExtraData`、`setLynxBackgroundRuntime`、`setResourceProvider/Fetcher`、`setImageFetcher`
- **外观/适配**：`setColorScheme(LIGHT/DARK)`、`setTheme`、`setFontScale`、`setScreenSize`、`setInsets(LynxViewInsets)`、`setPresetMeasuredSpec`
- **模式**：`enableAutoExpose`（曝光）、`setEnableRadonCompatible`、`setEnableAirStrictMode`、`setUIRunningMode`

### 6.3 主题与外观

- `LynxColorScheme`：`LIGHT(0) / DARK(1)`（LynxColorScheme.java）——引擎级明暗方案。
- `LynxTheme`：`setTheme(ByteBuffer)` 可注入编译好的主题 token。
- `LynxViewInsets`：`updateInsets` 可向引擎同步系统栏/手势区 insets——**TV 上状态栏/安全区的正确入口**（比前端猜 px 可靠）。

---

## 7. TV / 遥控专项（对本项目最关键，全部源码证实）

### 7.1 LynxView.dispatchKeyEvent 是"预留扩展点"

```java
// LynxView.java:1554
public boolean dispatchKeyEvent(KeyEvent event) {
  if ((lynxUIRenderer() == null) || (!lynxUIRenderer().needHandleDispatchKeyEvent()))
    return super.dispatchKeyEvent(event);          // 默认：交给 Android 常规分发
  boolean consumed = lynxUIRenderer().dispatchKeyEvent(event);
  if (consumed && mLynxTemplateRender != null)
    mLynxTemplateRender.onDispatchInputEvent(event); // 仅进 DevTool 调试
  return consumed;
}
```

默认 `LynxUIRenderer.needHandleDispatchKeyEvent() == false`、`dispatchKeyEvent() == false`（LynxUIRenderer.java:556-563）。**全仓没有任何生产实现覆写它**（grep 证实只有接口/默认实现/.api 记录）。

### 7.2 硬件按键 → 前端的桥：不存在

- core 事件系统有 `KeyboardEvent` 类型、前端有 `bindkeydown/bindkeyup` —— **但 Android TASM 平台层没有任何代码把硬件 KeyEvent 转成元素 keydown 事件**（grep 全平台层无构造点；`LynxContext.sendKeyEvent` 无调用者；`onDispatchInputEvent` 只送 DevTool）。
- Clay 自绘引擎的 shell/view 有 keyevent 处理，但本项目用 TASM 路径，不适用。
- 官方 Explorer 示例 App 无任何 TV/DPAD 处理。

**结论**：本项目"原生 MainActivity.dispatchKeyEvent 捕获 → LynxEventBus 转发 → 前端 JS 焦点管理器"是**唯一可行架构**，与官方预留钩子方向一致（未来可自定义 UIRenderer 接管 dispatchKeyEvent 获得更深的集成）。

### 7.3 焦点管理器的 API 修正（源码发现，v3 已落地，commit a066ff9）

v2 实现 `selectAll('.tv-focusable').invoke({method:'boundingClientRect'})` **必失败**（§5.3）。修正：

```ts
// 一次 exec 批量查当前 scope 全部候选 rect。
// 注意:boundingClientRect 是元素 UI 方法,必须 invoke 调用(见 §5.2);
// 本项目 runtime 的 NodesRef 没有 .boundingClientRect 直接方法。
const q = lynx.createSelectorQuery();
scope.tokens.forEach(t => {
  q.select('#' + t.domId).invoke({
    method: 'boundingClientRect',
    success: (res) => { positions[t.token] = res; },
    fail: () => {},
  });
});
q.exec();
```

候选范围由 FocusScope 过滤（隐藏页不注册/不查询），数量可控（≤ 当前页可见可聚焦数）。

### 7.4 无障碍

- 元素级：`accessibility-elements`（自定义子节点焦点顺序）、`requestAccessibilityFocus` UI 方法。
- `bindaccessibilityaction` 事件可绑。
- LynxView 有 `isAccessibilityDisabled()`、`LynxAccessibilityNodeProvider`（behavior/ui/accessibility/）。
- 现状评估：Lynx 的 a11y 面向读屏，**TV D-pad 空间导航仍需自研**（§7.2 已证平台层无桥）。

---

## 8. 性能机制（源码落点）

| 机制 | 源码落点 | 说明/对本项目 |
|---|---|---|
| **Catalyzer** | `core/renderer/ui_wrapper/painting/catalyzer.cc` | 建树/绘制加速器（异步创建 View 的调度器，配合 setEnableCreateViewAsync） |
| **Code Cache** | setEnableUserCodeCache / setEnableUserBytecode | 用户字节码缓存，二次启动提速；配套 CodeCacheSourceUrl/BytecodeSourceUrl |
| **Lazy Bundle** | core/resource/lazy_bundle/ + registerLazyBundle/registerDynamicComponent | 动态组件按需加载；preloadDynamicComponents 预热 |
| **Layout Only** | setEnableLayoutOnly | 纯布局计算（不建 UI）——离屏预计算场景 |
| **PreUpdateData** | setEnablePreUpdateData | 数据先行、视图后建 |
| **AutoConcurrency** | setEnableAutoConcurrency | 建树并发自动调优 |
| **VSync 对齐** | setEnableVSyncAlignedMessageLoop | 消息循环对帧节拍，动画流畅度关键 |
| **Layout Safepoint** | setEnableLayoutSafepoint | 布局安全点检查 |
| **长列表** | `<list>` 元素（§4） | 原生回收复用 + preload-buffer-count 预加载窗 |
| **双线程** | §1.2 | JS 侧避免高频 setState；批量数据一次性下发 |

---

## 9. 对本项目的映射（行动项摘要）

| 编号 | 源码事实 | 项目行动 |
|---|---|---|
| A1 | `:has()` 永不匹配（matcher 无分支） | 永久禁用；已用 class 方案替代 |
| A2 | `selectAll().invoke` 不支持；runtime 无 NodesRef.boundingClientRect | **已落地**：焦点管理器 v3 改批量 `select('#id').invoke({method:'boundingClientRect'}) + 一次 exec`，修 token 身份/作用域/下标错位；几何查询失败仍退化线性导航 |
| A3 | `dispatchKeyEvent` 是预留钩子 | 保持"MainActivity 捕获→LynxEventBus"方案；未来可自定义 UIRenderer 深度接管 |
| A4 | `LynxViewInsets`/`updateInsets` | 当前顶部间距用 `rootWindowInsets` 修正(已真机验证)；后续可迁 `updateInsets` 走引擎同步 |
| A5 | `LynxColorScheme`/`setTheme` | 已按用户决策固定浅色单主题(`theme-light`)；暗色 CSS 已清理 |
| A6 | `<list>` + preload-buffer-count | **已落地**：首页推荐/分类、搜索结果(网格/文字双模式)、直播频道全部迁 `<list>`；用 `layoutchange` 实测头部 + 设备 profile 预算算确定高度，`span-count` 与 cols-N 同源，`preload-buffer-count=4`，首页分类触底自动续页；隐藏页不挂载 list 避免零高度报错 |
| A7 | Catalyzer/code cache | 已核对源码：`setEnableCreateViewAsync` 为 deprecated 空实现；`setEnableVSyncAlignedMessageLoop` 默认 false(实验性)未开；前端已用隐藏页懒挂载 + 减少二次渲染替代 |
| A8 | `bindlayoutchange` 存在但 diff 触发 | **已落地**：方向键时批量查询几何(UI 方法必须 invoke)；按键队列串行防并发乱序，80ms timer 必清理；`bindlayoutchange` 另用于给 `<list>` 实测头部高度 |

---

## 10. 研究方法备忘（供后续维护）

1. **agents/ 目录是官方 AI 知识库**，每读一个模块先读其 `AGENTS.md`（core、core/event、core/renderer、core/renderer/css、core/list、core/base/threading、core/shell、core/renderer/worklet 均有）。
2. **官方文档 vs 源码差异要实测**：本文档已发现两处（:has 文档没提"不支持"、bindkeydown 文档在而平台桥不在）。
3. 验证类问题（"某 API 是否生效"）优先看 **matcher/handler 的 switch 分支**，而不是解析器是否认识该 token。
4. 单测目标速查：event_unittests_exec / css_test_exec / dom_unittest_exec / starlight_unittest_exec / list_container_testset_exec / worklet_unittests_exec。

---

## 11. 落地记录

### 2026-12-17（commit a066ff9）

- **焦点系统（A2/A8）**：`focus/remoteFocus.ts` 重写 v3——token 身份替代下标、修复 scope 下标与 rect 下标错位、按键串行队列、query timer 清理、注销/切 scope 双向通知；`App.tsx` 补齐 `FocusScopeContext.Provider`（此前从未注入，导致活跃 scope 永远查不到控件）；`TvFocusable` 稳定 `domId` 首次渲染即确定，省掉每个控件挂载后一次 setState。
- **并发守护**：`useAsyncGuard.begin()` 改为真正递增代际（原实现不递增，并发请求会互相覆盖）；DetailPage 连点切集/换源解析、小窗起播共用守卫；LivePage EPG 防抖 timer 卸载/切源清理；HomePage 切站点清空旧筛选/展开态/loading，预取 effect 增加 cancelled 守卫。
- **性能**：App 页面保活改为"首次进入才挂载"（启动只建首页）；App repaint timer 先清后设、配置重载加代际；DetailPage 换源搜索改并发池 4（原全量并发）；SearchPage 输入框打字只更新 ref 不再整页 setState；SettingsPage 移除 render 期 `getHistory()/getDohProviders()/getAppVersion()` 跨桥调用。
- **死代码/CSS**：删除 `PushPage/TransferPage`（已并入分享页）、`MediaRow`、`buildExtend`、`AppConfig.theme`、`nativeCore` 未用桥接（`rustAvailable/md5/getRecommend/getRecommendAsync`）与 `DANMU_BUILTIN_API`、SettingsPage `theme` sheet 与 `GLYPH_SIZE`/`glyph`/`color`；按引用关系清理死 CSS 类规则 347 条并合并超阈值重复选择器，`app.css` 4668 → 3343 行，`scripts/check-css.js` 通过。
- **验证**：`typecheck`、`rspeedy build`（bundle 429.7 kB）、`check-css` 均通过；dev server 热重载在 MuMu 模拟器截图回归首页/设置页/详情页无报错。原生未改动，无需重装 APK；真 TV 焦点导航逻辑待真机复验。
