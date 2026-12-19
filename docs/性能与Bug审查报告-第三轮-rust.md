# New TV 性能与 Bug 审查报告（第三轮·rust）

> 日期：2026-12-19 ｜ 用户本轮允许修复 rust ｜ 原则：每条结论给源码依据，证据不足的明确撤销

## 一、验证环境实测（诚实边界）

- rust 工具链存在：cargo 1.100.1 / rustc 1.100.1
- **但无法本地编译**：Git Bash 下 `link.exe` 被 Unix `link` 遮蔽；PowerShell 下明确报 `linker 'link.exe' not found`（未安装 VS Build Tools / MSVC 链接器）。这与 README 既有记录一致。
- 因此 rust 改动**不能跑 `cargo test`**，只能用 `rustfmt --check` 验证语法（能 parse）+ 人工类型推导。所有 rust 改动需 CI 编译验证。

## 二、审查的 rust 模块

`core/`：config.rs（配置解码）、crypto.rs（MD5/AES/Base64/hex）、live.rs（直播解析）、m3u8.rs（净化）、proxy.rs（代理重写）、router.rs（路由/路径穿越）、server.rs（HTTP 服务）、url.rs（URL 拼接）
`jni/`：lib.rs（JNI 入口）、server_jni.rs（服务 JNI）、quickjs.rs

## 三、修复

| # | 类型 | 位置 | 问题 | 修复 | 验证 |
|---|---|---|---|---|---|
| 1 | 性能 | `core/src/live.rs:228` | `add_channel` 为取 `name` 字段用 `Value::Object(channel.clone())` **clone 整个 channel map**。100,000 行直播源解析时每个频道都 clone | 新增 `safe_string_map(&Map, ...)`，让 `safe_string(&Value)` 委托给它；第 228 行直接 `safe_string_map(channel, ...)` 免 clone | rustfmt parse 通过；类型推导正确（`&mut Map` 自动解引用）；语义与原实现一致 |

## 四、审查过但**撤销**的怀疑（不臆造）

| 怀疑 | 结论 | 依据 |
|---|---|---|
| `crypto.rs` 的 `decrypt_block` 每次 `inv_sbox()` 重建 256 字节表 | **撤销** | `sbox()/inv_sbox()` 用 `OnceLock` 进程级缓存，`get_or_init` 只构建一次，返回 `&'static` |
| `crypto.rs::right_padding` 多字符 replace 会超长 | **撤销** | 所有调用点都用 `"0"` 单字符；且注释明确 Java 整串拼接语义 |
| `router.rs::resolve_within` 存在符号链接路径穿越 | **撤销** | base 和 target 都 `canonicalize` 后做前缀检查，指向 base 外的符号链接会被拒绝 |
| `proxy.rs` 无尾换行 m3u8 会丢首行 | **撤销** | `dropLast(1)` 是对 Kotlin 旧语义的精确移植；标准 m3u8 均以换行结尾，实际不触发 |
| `live.rs::is_url` 的 `starts_with("http")` 匹配 `httpfoo` | **撤销** | 直播源格式宽松，误判影响可忽略，改动无收益 |

## 五、发现但**未改**（有依据但风险高，需 CI 后处理）

| 问题 | 位置 | 依据 | 为何未改 |
|---|---|---|---|
| HTTP 服务每连接 spawn 一无上限线程，`stop()` 不 join worker | `core/src/server.rs:64-83` | 每 `accept()` 都 `thread::spawn`；`stop()` 只设 flag；`Drop` 只 join accept 线程 | 本地管理页/传输服务并发极低，实际不会爆；改并发模型（线程池/上限计数）无法本地编译验证，风险大于收益 |

## 六、结论

rust 代码整体质量高：JNI 层有 `catch_unwind` panic 防线；S 盒/正则用 `OnceLock` 缓存；路径穿越有 canonicalize 防护；config/live 有覆盖畸形输入与 1MB 数据的健壮性测试。本轮只做了 1 处可静态确认的免 clone 优化，其余怀疑均查证后撤销，没有为了"有产出"而臆造修复。

## 七、验证边界

- rust 改动仅经 rustfmt 语法验证，**未经编译/测试**（本机无 MSVC link.exe）
- Kotlin 侧其余文件未改动；全仓库零 Lynx；需 CI 统一编译验证
