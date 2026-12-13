# New TV — Lynx + Rust 架构

TV 应用的新一代实现:UI 由 **ReactLynx**(`@lynx-js/react` + Rspeedy)编写,
原生业务核心沿用已验证的 **Rust** `tvbox-core`,Android 宿主仅负责 Lynx 引擎初始化、
Native Module 注入、播放器与平台能力,不再维护 Compose UI 层。

参考的 Lynx 引擎源码:`E:/lynx-develop/lynx-develop`(Apache-2.0)。

## 目录结构

```
E:/new_tv
├── frontend/                 # ReactLynx UI(TSX + CSS,产出 main.lynx.bundle)
│   ├── lynx.config.ts        # Rspeedy 官方模板配置
│   └── src/
│       ├── App.tsx           # 首页/直播/搜索/设置 导航壳
│       ├── pages/            # 各业务页
│       ├── components/       # TvFocusable / MediaCard
│       ├── bridge/nativeCore.ts  # JS -> NativeModules.TvCoreModule 唯一入口
│       └── styles/app.css    # TV 焦点(:focus)与版式
├── android/                  # Android 宿主(AGP 9 / Kotlin 2.5)
│   └── app/src/main/java/com/newtv/
│       ├── TvApplication.kt      # LynxEnv + Lynx Service 初始化,注册 TvCoreModule
│       ├── MainActivity.kt       # LynxView 加载 assets/main.lynx.bundle
│       ├── AssetsTemplateProvider.kt
│       ├── app/TvCoreModule.kt   # @LynxMethod -> NativeCore JNI -> Rust
│       └── core/NativeCore.kt    # JNI 声明(符号 Java_com_newtv_core_NativeCore_*)
├── rust/                     # 从 E:/tv 复制的 tvbox-core + JNI(catch_unwind 防线)
├── quickjs-rust/             # QuickJS 引擎(Rust 侧已导出 wrapper JNI 符号)
├── player/                   # 成熟播放器模块(已接入,PlayActivity 用 ExoMediaPlayer)
└── .github/workflows/build.yml

android/app/src/main/java/com/
├── catvod/crawler/           # Spider/SpiderApi/SpiderNull 抽象(保持 JVM ABI)
├── github/tvbox/kt/          # 复用的 spider 引擎:JsSpider/JarLoader/JsLoader +
│                             #   SourceBean/VodInfo/Movie 数据模型 + 薄适配层
├── whl/quickjs/wrapper/      # QuickJS Java 包装(配合 Rust so 的 JNI 实现)
└── newtv/app/
    ├── TvCoreModule.kt       # @LynxMethod 全量桥接(基础能力 + spider 数据 + 播放器)
    ├── SiteRepository.kt     # spider 门面:配置加载/解码 -> spider 工厂 -> home/category/detail/search/play
    └── PlayActivity.kt       # 用 player 模块 VideoView 播放(支持 headers/parse)
```

## 关于 Lynx 源码版本

本地 `E:/lynx-develop/lynx-develop` 是 Lynx **引擎源码**(GN/C++ + Android SDK 模块)。
从源码自行编译引擎需要 GN/Ninja/完整 NDK 与 100GB 磁盘,且官方说明 Windows 未验证;
因此本工程使用官方发布的 Lynx Android 构件 `4.2.0` 作为依赖,并以本地源码作为
API 核对依据(`LynxView`/`LynxLoadMeta`/`LynxModule`/`AbsTemplateProvider` 均逐一比对过签名)。
若你要求把引擎本身也改为本地源码编译,可在 `android/settings.gradle` 中照搬
`explorer/android/settings.gradle` 的模块列表,那是另一条重构建链路。

## 实时预览(改代码即时看效果,无需重编 APK)

前端 UI 改动可走 Rspeedy dev server + 本 App 宿主热重载,秒级看到效果,且
`TvCoreModule`(spider/Rust/播放器)全部在位——这是官方 Lynx Explorer 沙盒做不到的。

```bash
# 1) PC 上启动 dev server(监听 0.0.0.0:3000,会打印二维码与 bundle URL)
cd E:/new_tv/frontend
npm run dev                     # 例:http://192.168.6.164:3000/main.lynx.bundle
```

在 MuMu(或真机)里写一个外部配置文件指向该 URL,App 启动即进入开发模式,
每 1.5s 用 HEAD 比对 bundle 的 ETag,变化则自动 `loadTemplate` 重载整页:

```bash
# PC IP 换成 dev server 实际打印的地址;LinMu/真机需与 PC 同网段
adb shell "echo -n 'http://192.168.6.164:3000/main.lynx.bundle' > /sdcard/Android/data/com.newtv.app/files/dev_server.txt"
# 改任意 frontend/src 下的 TSX/CSS -> 保存 -> App 自动刷新(整页 reload,状态重置)
# 关闭开发模式(恢复读 APK 内置 bundle):
adb shell rm /sdcard/Android/data/com.newtv.app/files/dev_server.txt
```

实现位置:`android/.../app/DevTemplateProvider.kt`(HTTP 拉取 + ETag 轮询)与
`MainActivity.kt`(轮询触发 reload)。`dev_server.txt` 不存在时行为与发布版完全一致,
不影响 CI / 正式包。注意:热重载是**整页刷新**(JS runtime 重建),不是组件级 HMR,
当前所在页面会回到首页;数据链路页面因走本 App 宿主,能拿到真实 spider 数据。

## 构建

```bash
# 1) 前端 bundle(Node >= 20.19)
cd E:/new_tv/frontend
npm install
npm run build          # 产出 dist/main.lynx.bundle

# 2) Rust 单测(可选,CI 必跑)
cd E:/new_tv/rust
cargo test -p tvbox-core --release --locked

# 3) Android APK(需 JDK21 / Android SDK 37.2 / NDK 25.2.9519653 / Rust Android targets)
cd E:/new_tv/android
./gradlew assembleRelease       # 一次产出 2 个 ABI APK
./gradlew assembleArm64Release  # 也可单独构建某一个
```

产出 2 个 ABI APK,位于 `app/build/outputs/apk/<variant>/release/`:

| 变体 | applicationId | ABI | 文件名 |
|---|---|---|---|
| arm64 | com.newtv.app | arm64-v8a(64位) | `NewTV_release-lynx-arm64-v8a.apk` |
| v7a | com.newtv.app | armeabi-v7a(32位) | `NewTV_release-lynx-armeabi-v7a.apk` |

- **mobile / TV 不拆包**:两个 APK 共用同一个 applicationId、同一份代码与 Lynx bundle。
  Manifest 同时保留 `LAUNCHER` 与 `LEANBACK_LAUNCHER`,且不锁屏幕方向;运行时由
  `TvCoreModule.getDeviceProfile()` 判定设备形态,前端给根元素加 `form-tv` /
  `form-mobile` class,配合 CSS media query 切换遥控器焦点布局与手机触控布局。
- **arm64 / v7a**:只按 ABI 区分,通过 `ndk.abiFilters` 每包只打一份 Rust so
  (不采用 `splits.abi`,因其只拆 `lib/<abi>` 而 assets 会双份共享)。
- **图标与签名**:图标沿用旧工程的 `app_icon.png`(tvbox 图标);Release 使用仓库内的
  `app/keystore/newtv-release.jks`,口令公开在 `build.gradle.kts`,便于覆盖安装与复现构建。

Gradle 的 `prepareLynxBundle` 任务会自动把 `frontend/dist/main.lynx.bundle` 拷进
`app/src/main/assets/`;`buildRustCore` 会用 NDK clang 交叉编译两个 ABI 并校验 JNI 导出符号。

### CI 与 Release 发布

CI 每次构建把 2 个 ABI APK 作为 workflow artifact(`newtv-release-apk`)上传,并同时发布到
**GitHub Releases**(`softprops/action-gh-release@v2`),规则与旧工程一致:

- 推送 `v*` 标签 → 创建正式 Release,标签名即 tag(如 `v0.2.0-lynx`);
- 推送分支 / 手动触发 → 用 `v<run number>` 发布为 **prerelease**;
- 手动触发时可在 `release_tag` 输入里指定标签;
- 同名 tag 重复发布时覆盖资产(`overwrite_files: true`)。

需要 `contents: write` 权限(workflow 已配置 `permissions: contents: write`,用仓库自带
`GITHUB_TOKEN`,无需额外 secret)。

## API 与数据流

```
ReactLynx 组件
   -> src/bridge/nativeCore.ts
   -> NativeModules.TvCoreModule.*  (@LynxMethod,com.lynx.jsbridge)
   -> com.newtv.core.NativeCore     (external,JNI)
   -> libtvbox_core.so              (rust/jni -> tvbox-core)
```

已打通的方法:
- 基础/Rust:`getRustAvailable / getDeviceProfile / md5Hex / joinUrl / parseLive / decodeConfig /
  purifyM3u8 / getAppConfig / saveAppConfig / exitApp`
- spider 站点数据:`loadSites / loadConfigText / hasSites / getSites /
  homeContent / homeVideoContent / categoryContent / detailContent / searchContent /
  playerContent / getRecommendList`
- 播放器:`openPlayer / openPlayerEx`(直播全屏与多线路参数)
- 直播:`fetchLive(url)`(原生 OkHttp 拉取 + Rust/Kotlin 解析,前端不能跨域直拉)
- 历史与工具:`getHistory / addHistory / clearHistory / showToast / getAppVersion /
  openExternalUrl / clearAppCache`

Rust 不可用或 panic 时,JNI 层返回 null,由 Kotlin 侧兜底(明文 JSON/MD5/URL 拼接)。

### spider 数据流

```
订阅 URL / 配置文本
   -> NativeCore.decodeConfig (Rust,失败仅接受明文 JSON)
   -> Gson 解析 sites[] -> SourceBean
   -> JsLoader( .js ) / JarLoader( jar ) -> Spider 实例(内部缓存)
   -> spider.homeContent/categoryContent/detailContent/searchContent/playerContent
   -> JSON 字符串 -> JS parseVodList() -> MediaItem[]
```

前端 `types.ts` 的 `parseVodList()` 把 catvod 的 `vod_id/vod_name/vod_pic/vod_play_url`
映射为 UI 的 `MediaItem`;`DetailPage` 播放时先经 `playerContent` 解析真实地址/请求头/parse 标记,
再交给 `openPlayerEx` 启动原生播放器。

### 直播源

默认源 `http://migu.myiptv.us.ci/txt`(实测 789 行 ~48KB,txt 格式 `频道名,URL`)。
进入直播页自动加载:`fetchLive(url)` 用原生 OkHttp 拉取文本 -> Rust `live::parse_txt`
(同名频道多线路合并进 urls 数组) -> 分组 JSON -> 前端 `parseLiveGroups()` 展平为 `LiveChannel[]`。
首行 `更新时间:...,http://127.0.0.1/` 伪频道在原生解析前过滤。实测解析结果:
1 分组 / 313 频道 / 789 线路,CCTV1 合并 5 条线路。Rust 不可用时 Kotlin 兜底解析同结构。
Rust 与 Android 编译仍交 CI(本机无 MSVC link.exe / Android SDK)。

### 设置与播放行为

设置页按旧工程 `SettingScreen.kt` 的高频项重做,点击即保存并生效:

- 配置:配置地址、配置历史、首页站源、直播源(直播页会立即重载)
- 播放:EXO/IJK 播放器、自动换线、画面缩放
- 界面与搜索:主题模式、首页推荐(站点/历史/演示)、聚合搜索
- 工具:调试模式、清空应用内缓存、清空观看历史、检查更新、关于

`PlayActivity` 对齐旧工程 `LivePlayActivity.init()`:触屏设备播放直播时锁定
`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` 并隐藏系统栏;直播失败按设置自动切换线路。
旧工程依赖播放器控制面板的弹幕、壁纸、日志落盘、数据备份和配置定时刷新暂未迁移。

## 关键约束(实测/源码依据)

- Lynx Android 依赖版本取自 lynxjs.org 官方集成文档:`org.lynxsdk.lynx:lynx:4.2.0`
  及配套 `lynx-jssdk / lynx-trace / primjs:4.2.1 / lynx-service-*:4.2.0`。
- `LynxView` 使用非废弃入口 `loadTemplate(LynxLoadMeta)`,`LynxLoadMeta.Builder.setUrl()`
  指向 assets 中的 bundle 文件名;模板读取由 `AbsTemplateProvider.loadTemplate(url, Callback)` 提供。
- 原生模块通过 `LynxEnv.inst().registerModule(name, Class)` 注册,JS 侧用全局
  `NativeModules.<Name>.<method>()`,与 Lynx Explorer 的 `ExplorerModule` 用法一致。
- TV 焦点视觉统一走 CSS `:focus`(Lynx 引擎 `kCSSSelectorPseudoFocus` 已支持),
  组件层 `TvFocusable` 用 `bindfocus/bindblur` 同步业务焦点。

## 依赖版本决策(实测依据)

- **okhttp 统一为 4.9.0**(不使用 3.x)。用 `javap` 检查 okhttp 4.9.0 字节码确认:
  `RequestBody.create(MediaType, byte[])`、`HttpUrl.parse(String)` 等 3.x 静态 API
  以 `@Deprecated` 形式保留,故 `player/` 模块的 Java 代码与复用爬虫引擎在 4.9.0 下
  仍可编译运行;`app/build.gradle.kts` 用 `resolutionStrategy.force("...:4.9.0")` 统一传递版本。
  复用爬虫代码里的 3.x 静态调用已改为 4.x 扩展(`toRequestBody/toMediaType/toHttpUrl`)。
- Lynx 核心 POM 不依赖 okhttp(已查 `lynx`/`lynx-service-http` 的 POM),版本仲裁无冲突。

## 本地代理服务(Rust 替代 NanoHTTPD)

旧工程的 `fi.iki.elonen.NanoHTTPD` 已用 Rust 纯 std 实现替换,不再依赖任何 Java HTTP 库:

```
Rust core(crate tvbox-core)
├── http.rs      HTTP/1.1 解析(GET/POST/HEAD、query/form 合并、multipart、Range、chunked)
├── server.rs    TcpListener + 线程池(每连接一线程,非阻塞 accept 20ms 轮询)
└── router.rs    全路由分发 + 目录穿越防护(resolve_within) + 文件浏览/上传/删除/缓存
        │ 需要网络/平台能力的路由通过 Fetcher trait 回调 ↓
JNI(jni/src/server_jni.rs)  JavaVM attach + 调用 Kotlin ServerBridge.dispatch(kind,payload)
        ↓
Kotlin ServerBridge.kt      OkHttp 4.9.0 + SiteRepository.proxy + Rust rewriteM3u8Proxy
```

- 启动:`TvApplication.onCreate()` → `RemoteServer.start()` → `NativeCore.startServer(...)`,
  从 `assets/web/` 读取静态管理页 base64 注入 Rust,监听 `0.0.0.0:9978`(与旧版同端口)。
- 路由覆盖:`/proxy?do=`(spider js/jar 代理)、`/?go=live|bom`(M3U8 重写/去 BOM)、
  `/file/<path>`(列表/下载/Range)、静态页、`/cache`、`/transfer/*`、`/upload`、
  `/newFolder`、`/delFolder`、`/delFile`、`/push`、`/action`、`/media`、
  `/proxyM3u8`、`/dash/<b64>`、`/dns-query`。
- Fetcher 的 `proxyDo/proxyGo` 在 Kotlin 侧重用已验证的 OkHttp,避免向 Android 交叉编译链
  引入 rustls/ring 等 native 依赖;M3U8 内链重写仍由 Rust `proxy::rewrite_proxy_content` 承担。
- 已用 `rustc --emit=metadata` 对 http/server/router 做本地类型检查(含 stub serde_json),通过。

### 管理页与远程搜索(PC 浏览器 → 模拟器/真机)

服务监听在**设备内部** `0.0.0.0:9978`,PC 浏览器不能直接访问设备 IP:9978
(MuMu 是 NAT,PC 侧 9978 常被其它进程占用,实测返回 502)。用 adb 端口转发打通:

```bash
adb -s emulator-5554 forward tcp:19978 tcp:9978
# 浏览器打开 http://127.0.0.1:19978/ 即设备管理页,搜索框输入片名点"搜索"
# 等价于:curl -X POST -d "do=search&word=片名" http://127.0.0.1:19978/action
```

链路(已实测):管理页 `POST /action do=search&word=…` → Rust router → JNI →
`ServerBridge.onAction` → `LynxEventBus.emit("remoteSearch", word)` →
前端 `App.tsx` 切到搜索页并自动搜索 → 结果区顶部显示"远程搜索:片名"。
模拟器重启后 adb forward 会失效,需重新执行上面的 forward 命令。

## 当前状态 / 下一步

spider 站点数据、播放器、本地代理服务已接入;以下为待办/待真机验证项:

1. **Python 爬虫(.py)未接入**:`SiteRepository.getSpider()` 对 `.py` 站点返回 `SpiderNull`;
   用户决定暂不使用 RustPython,后续按需再接。
2. 直播页示例源用于验证 Rust 解析桥接;真实直播源、EPG、回看尚未迁移。
3. 遥控器 D-Pad 焦点导航需在真机验证 `:focus` 的引擎行为,必要时由原生 `onKeyEvent`
   回调驱动业务焦点状态。
4. 第三方 spider jar 依赖的 `Spider` 静态成员已按原 JVM ABI(`@JvmField/@JvmStatic`)暴露,
   需在真机用真实订阅验证 jar 加载与分类/详情/播放。
5. `ServerBridge` 的 DoH 查询暂返回空 DNS 消息、`onPush` 暂为日志占位,
   真机需要推送/DoH 时可基于 OkHttp DoH 补齐。
6. 旧 app(`E:/tv`)保持不动,作为功能与行为对照基线。

## 已验证 / 待验证

- 已验证:`frontend` 执行 `npm install && npm run build` 成功,产出
  `dist/main.lynx.bundle`(146.3 kB),TypeScript 类型检查通过(spider 数据链路已接入)。
- 已验证:okhttp 4.9.0 字节码保留 3.x 废弃静态 API(`javap`,见上);爬虫引擎 47 个源码文件
  内部符号依赖闭环,TvCoreModule 22 个 `@LynxMethod` 无重名;`Boolean/Integer/String`
  参数类型均在 Lynx `LynxMethodWrapper` 白名单内。
- 未在本地验证:Rust 测试与 Android APK。本机 PATH 中 Git Bash 的 `/usr/bin/link`
  覆盖了 MSVC `link.exe`,且未安装 Visual Studio Build Tools,`cargo test/check` 在链接
  构建脚本阶段失败(非代码错误);Android SDK/NDK 也未配置。CI(Ubuntu + JDK21 +
  NDK25)承担这两项验证。
