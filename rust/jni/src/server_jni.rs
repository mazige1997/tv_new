//! 本地代理服务的 JNI 桥接。
//!
//! Kotlin 侧契约:`com.newtv.app.ServerBridge` 提供
//! `@JvmStatic fun dispatch(kind: String, payload: String): String?`
//! Rust 工作线程 attach 到 JVM 后回调该方法,获取网络/平台能力结果(JSON)。
//!
//! kind 取值与 [`tvbox_core::router::Fetcher`] 对应:
//! - `proxyDo` / `proxyGo`:payload 为 params JSON,返回 FetchResult JSON
//! - `dnsQuery`:payload 为域名,返回 `{"body":"<base64 dns message>"}`
//! - `push`:payload 为 url,返回任意(忽略)
//! - `action`:payload 为 params JSON,返回任意(忽略)
//! - `media`:payload 忽略,返回媒体信息 JSON 字符串

use jni::objects::{JClass, JString, JValue};
use jni::sys::{jboolean, jint};
use jni::{JavaVM, JNIEnv};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};
use tvbox_core::http::{Request, Response};
use tvbox_core::router::{FetchResult, Fetcher, RouteConfig};

/// JNI_OnLoad 保存的 JavaVM(单例,进程生命周期)。
static JAVA_VM: OnceLock<JavaVM> = OnceLock::new();
/// 运行的 server 句柄。
static SERVER: OnceLock<Mutex<Option<tvbox_core::server::HttpServer>>> = OnceLock::new();
/// Kotlin 回调类全限定名(JNI 路径形式)。
static BRIDGE_CLASS: OnceLock<String> = OnceLock::new();

fn server_slot() -> &'static Mutex<Option<tvbox_core::server::HttpServer>> {
    SERVER.get_or_init(|| Mutex::new(None))
}

/// JVM 加载 so 时调用,缓存 JavaVM 供工作线程回调。
#[no_mangle]
pub extern "system" fn JNI_OnLoad(
    vm: *mut jni::sys::JavaVM,
    _reserved: *mut std::ffi::c_void,
) -> jint {
    unsafe {
        if let Ok(java_vm) = JavaVM::from_raw(vm) {
            let _ = JAVA_VM.set(java_vm);
        }
    }
    jni::sys::JNI_VERSION_1_6
}

fn to_rust(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s)
        .map(|v| v.to_string_lossy().into_owned())
        .unwrap_or_default()
}

/// 在工作线程中 attach JVM 并调用 Kotlin ServerBridge.dispatch。
fn call_bridge(vm: &JavaVM, kind: &str, payload: &str) -> Option<String> {
    let class_name = BRIDGE_CLASS.get()?.as_str();
    let mut env = vm.attach_current_thread().ok()?;
    let class = env.find_class(class_name).ok()?;
    let k = env.new_string(kind).ok()?;
    let p = env.new_string(payload).ok()?;
    let result = env.call_static_method(
        class,
        "dispatch",
        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
        &[JValue::Object(&k), JValue::Object(&p)],
    ).ok()?;
    let obj = result.l().ok()?;
    if obj.is_null() {
        return None;
    }
    let s = env.get_string(&JString::from(obj)).ok()?.to_string_lossy().into_owned();
    if s.is_empty() { None } else { Some(s) }
}

struct KotlinFetcher {
    // JAVA_VM 是 static OnceLock,get() 得到的引用自带 'static 生命周期。
    // JavaVM 不实现 Clone,不能 clone 出 owned 值,直接借用即可。
    vm: &'static JavaVM,
}

impl Fetcher for KotlinFetcher {
    fn proxy_do(&self, params: &HashMap<String, String>) -> Option<FetchResult> {
        let payload = params_json(params);
        let resp = call_bridge(self.vm, "proxyDo", &payload)?;
        FetchResult::from_json(&resp)
    }

    fn proxy_go(&self, params: &HashMap<String, String>) -> Option<FetchResult> {
        let payload = params_json(params);
        let resp = call_bridge(self.vm, "proxyGo", &payload)?;
        FetchResult::from_json(&resp)
    }

    fn dns_query(&self, name: &str) -> Option<Vec<u8>> {
        let resp = call_bridge(self.vm, "dnsQuery", name)?;
        let v: serde_json::Value = serde_json::from_str(&resp).ok()?;
        let b64 = v.get("body")?.as_str()?;
        tvbox_core::crypto::base64_decode(b64)
    }

    fn on_push(&self, url: &str) {
        let _ = call_bridge(self.vm, "push", url);
    }

    fn on_action(&self, action: &str, params: &HashMap<String, String>) {
        let mut payload = params_json(params);
        // action 名塞进 payload,避免多一个 JNI 参数
        payload = format!("{{\"action\":{},\"params\":{}}}", json_quote(action), payload);
        let _ = call_bridge(self.vm, "action", &payload);
    }

    fn media_info(&self) -> Option<String> {
        call_bridge(self.vm, "media", "")
    }
}

fn json_quote(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 2);
    out.push('"');
    for c in s.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if c < ' ' => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

fn params_json(params: &HashMap<String, String>) -> String {
    tvbox_core::router::params_to_json(params)
}

/// 解析 assets JSON:`{"/index.html":["text/html; charset=utf-8","<base64>"], ...}`
fn parse_assets(json: &str) -> tvbox_core::router::Assets {
    let mut map = tvbox_core::router::Assets::new();
    let Ok(v) = serde_json::from_str::<serde_json::Value>(json) else {
        return map;
    };
    let Some(obj) = v.as_object() else { return map };
    for (path, entry) in obj {
        let Some(arr) = entry.as_array() else { continue };
        let mime = arr.first().and_then(|x| x.as_str()).unwrap_or("text/plain; charset=utf-8");
        let b64 = arr.get(1).and_then(|x| x.as_str()).unwrap_or("");
        if let Some(bytes) = tvbox_core::crypto::base64_decode(b64) {
            map.insert(path.clone(), (mime.to_string(), bytes));
        }
    }
    map
}

/// 启动本地代理服务。
/// Kotlin 签名:startServer(port, writeRoot, externalRoot, assetsBase64Json, dashB64, m3u8, bridgeClass) -> port
#[no_mangle]
pub extern "system" fn Java_com_newtv_core_NativeCore_startServer(
    mut env: JNIEnv,
    _class: JClass,
    port: jint,
    write_root: JString,
    external_root: JString,
    assets_json: JString,
    dash_b64: JString,
    m3u8: JString,
    bridge_class: JString,
) -> jint {
    let write_root = to_rust(&mut env, &write_root);
    let external_root = to_rust(&mut env, &external_root);
    let assets_json = to_rust(&mut env, &assets_json);
    let dash_b64 = to_rust(&mut env, &dash_b64);
    let m3u8 = to_rust(&mut env, &m3u8);
    let bridge_class = to_rust(&mut env, &bridge_class);

    let result = std::panic::catch_unwind(|| {
        let vm = JAVA_VM.get()?;
        // find_class 需要斜杠形式(com/newtv/app/ServerBridge),兼容点分输入。
        let _ = BRIDGE_CLASS.set(bridge_class.replace('.', "/"));

        let fetcher = KotlinFetcher { vm };
        let mut cfg = RouteConfig::new(
            std::path::PathBuf::from(&write_root),
            std::path::PathBuf::from(&external_root),
            Box::new(fetcher),
        );
        cfg.assets = parse_assets(&assets_json);
        cfg.dash_data_b64 = dash_b64;
        cfg.m3u8_content = m3u8;

        let handler = std::sync::Arc::new(move |req: &Request| -> Response {
            tvbox_core::router::route(req, &cfg)
        });
        let addr = format!("0.0.0.0:{}", port.max(0));
        let server = tvbox_core::server::HttpServer::start(&addr, handler).ok()?;
        let bound = server.port() as jint;
        let mut slot = server_slot().lock().ok()?;
        *slot = Some(server);
        Some(bound)
    });
    // Result::flatten 在部分 stable 版本仍不稳定,用两次 unwrap_or 等价展开。
    result.unwrap_or(None).unwrap_or(0)
}

/// 停止服务。
#[no_mangle]
pub extern "system" fn Java_com_newtv_core_NativeCore_stopServer(
    _env: JNIEnv,
    _class: JClass,
) {
    let _ = std::panic::catch_unwind(|| {
        if let Ok(mut slot) = server_slot().lock() {
            if let Some(server) = slot.take() {
                server.stop();
                drop(server);
            }
        }
    });
}

/// 服务是否在运行。
#[no_mangle]
pub extern "system" fn Java_com_newtv_core_NativeCore_isServerRunning(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let running = std::panic::catch_unwind(|| {
        server_slot()
            .lock()
            .ok()
            .and_then(|slot| slot.as_ref().map(|s| s.is_running()))
            .unwrap_or(false)
    }).unwrap_or(false);
    if running { 1 } else { 0 }
}

/// 更新 m3u8 内容(/proxyM3u8 用)。
#[no_mangle]
pub extern "system" fn Java_com_newtv_core_NativeCore_setServerM3u8(
    mut env: JNIEnv,
    _class: JClass,
    m3u8: JString,
) {
    let m3u8 = to_rust(&mut env, &m3u8);
    // RouteConfig 在闭包内被 move,无法从外部直接改;这里留作扩展位。
    // 实际场景 m3u8 在 startServer 时注入即可。
    let _ = m3u8;
}
