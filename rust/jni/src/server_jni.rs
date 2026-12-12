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

use jni::objects::{GlobalRef, JClass, JString, JValue};
use jni::sys::{jboolean, jint};
use jni::{JNIEnv, JavaVM};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};
use tvbox_core::http::{Request, Response};
use tvbox_core::router::{FetchResult, Fetcher, RouteConfig};

/// JNI_OnLoad 保存的 JavaVM(单例,进程生命周期)。
static JAVA_VM: OnceLock<JavaVM> = OnceLock::new();
/// 运行的 server 句柄。
static SERVER: OnceLock<Mutex<Option<tvbox_core::server::HttpServer>>> = OnceLock::new();
/// Kotlin 回调类的全局引用。
/// 注意:Rust 工作线程 attach 后 FindClass 用的是 system ClassLoader,
/// 找不到 App 类并抛 ClassNotFoundException(未捕获会导致进程 FATAL)。
/// 必须在 Java 调用的 startServer 中查一次类并缓存 GlobalRef,工作线程只用该引用。
static BRIDGE_CLASS: OnceLock<GlobalRef> = OnceLock::new();

fn server_slot() -> &'static Mutex<Option<tvbox_core::server::HttpServer>> {
    SERVER.get_or_init(|| Mutex::new(None))
}

/// 任何 JNI 失败都可能留下 pending exception;不清理会让后续 JNI 调用直接 FATAL。
fn clear_pending_exception(env: &JNIEnv) {
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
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
/// class 使用 startServer 阶段缓存的 GlobalRef,不在工作线程 FindClass。
fn call_bridge(vm: &JavaVM, kind: &str, payload: &str) -> Option<String> {
    let class = BRIDGE_CLASS.get()?;
    let mut env = vm.attach_current_thread().ok()?;

    let k = match env.new_string(kind) {
        Ok(v) => v,
        Err(_) => {
            clear_pending_exception(&env);
            return None;
        }
    };
    let p = match env.new_string(payload) {
        Ok(v) => v,
        Err(_) => {
            clear_pending_exception(&env);
            return None;
        }
    };

    let result = env.call_static_method(
        class,
        "dispatch",
        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
        &[JValue::Object(&k), JValue::Object(&p)],
    );
    let value = match result {
        Ok(v) => v,
        Err(_) => {
            clear_pending_exception(&env);
            return None;
        }
    };
    let obj = match value.l() {
        Ok(v) => v,
        Err(_) => {
            clear_pending_exception(&env);
            return None;
        }
    };
    if obj.is_null() {
        return None;
    }

    match env.get_string(&JString::from(obj)) {
        Ok(s) => {
            let out = s.to_string_lossy().into_owned();
            if out.is_empty() {
                None
            } else {
                Some(out)
            }
        }
        Err(_) => {
            clear_pending_exception(&env);
            None
        }
    }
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
        payload = format!(
            "{{\"action\":{},\"params\":{}}}",
            json_quote(action),
            payload
        );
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
        let Some(arr) = entry.as_array() else {
            continue;
        };
        let mime = arr
            .first()
            .and_then(|x| x.as_str())
            .unwrap_or("text/plain; charset=utf-8");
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

    // 关键:在 Java 调用线程把 App 类缓存成 GlobalRef。
    // Rust 工作线程 attach 后 FindClass 走 system ClassLoader,找不到 App 类,
    // 会抛 ClassNotFoundException;该异常在 native 线程未捕获 -> 进程 SIG 9。
    if BRIDGE_CLASS.get().is_none() {
        let class_name = bridge_class.replace('.', "/");
        let cls = match env.find_class(class_name.as_str()) {
            Ok(v) => v,
            Err(_) => {
                clear_pending_exception(&env);
                return 0;
            }
        };
        let global = match env.new_global_ref(&cls) {
            Ok(v) => v,
            Err(_) => {
                clear_pending_exception(&env);
                return 0;
            }
        };
        let _ = BRIDGE_CLASS.set(global);
    }

    let result = std::panic::catch_unwind(|| {
        let vm = JAVA_VM.get()?;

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
pub extern "system" fn Java_com_newtv_core_NativeCore_stopServer(_env: JNIEnv, _class: JClass) {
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
    })
    .unwrap_or(false);
    if running {
        1
    } else {
        0
    }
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
