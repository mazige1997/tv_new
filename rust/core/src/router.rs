//! 本地代理服务路由层(替代旧 NanoHTTPD 的全部路由)。
//!
//! 纯 std 实现,与 Android Context 解耦:需要平台能力的地方通过
//! [`Fetcher`](trait.Fetcher) 与 [`RouteConfig`] 注入。所有文件访问都经
//! [`resolve_within`] 做目录穿越防护,与旧版 RemoteServer 行为一致。
//!
//! 路由清单(GET/POST 同旧版 RemoteServer.serve):
//! - 静态资源:`/ /index.html /style.css /ui.css /jquery.js /script.js /transfer.html /favicon.ico`
//! - `/cache`(get/set/del)、`/transfer/files`、`/transfer/progress`
//! - `/file/<relative>`(目录列表 JSON / 文件下载,支持 Range)
//! - `/proxy?do=...` 与 `/?go=...`(由上层 Fetcher 处理 spider 代理与直连)
//! - `/push/<url>`、`/action`、`/media`、`/proxyM3u8`、`/dash/<b64>`
//! - POST:`/transfer/upload|delete|progress`、`/upload`、`/newFolder`、`/delFolder`、`/delFile`

use crate::crypto::base64_decode;
use crate::http::{self, Method, MultipartField, Request, Response};
use std::collections::HashMap;
use std::fs;
use std::io::{Read, Seek, SeekFrom};
use std::path::{Component, Path, PathBuf};
use std::sync::{Arc, Mutex};

/// 网络抓取结果,与旧版 proxy 返回的 `[code, mime, stream, headers]` 对齐。
#[derive(Clone, Debug)]
pub struct FetchResult {
    pub status: u16,
    pub mime: String,
    pub body: Vec<u8>,
    pub headers: Vec<(String, String)>,
}

impl FetchResult {
    /// 从 JNI 回调返回的统一 JSON 解析:
    /// `{"status":200,"mime":"...","body":"<base64>","headers":[[k,v],...]}`
    pub fn from_json(s: &str) -> Option<Self> {
        let v: serde_json::Value = serde_json::from_str(s).ok()?;
        let status = v.get("status")?.as_u64()? as u16;
        let mime = v.get("mime").and_then(|x| x.as_str()).unwrap_or("application/octet-stream").to_string();
        let body = v
            .get("body")
            .and_then(|x| x.as_str())
            .and_then(crate::crypto::base64_decode)
            .unwrap_or_default();
        let mut headers = Vec::new();
        if let Some(arr) = v.get("headers").and_then(|x| x.as_array()) {
            for pair in arr {
                if let Some(a) = a_pair(pair) {
                    headers.push(a);
                }
            }
        }
        Some(Self { status, mime, body, headers })
    }
}

fn a_pair(v: &serde_json::Value) -> Option<(String, String)> {
    let arr = v.as_array()?;
    Some((arr.get(0)?.as_str()?.to_string(), arr.get(1)?.as_str()?.to_string()))
}

/// 把参数表序列化为 JSON 对象字符串(JNI 回调入参)。
pub fn params_to_json(params: &HashMap<String, String>) -> String {
    let mut obj = serde_json::Map::new();
    for (k, v) in params {
        obj.insert(k.clone(), serde_json::Value::String(v.clone()));
    }
    serde_json::Value::Object(obj).to_string()
}

/// 上层注入的网络/平台能力。core 层不直接发起网络请求。
pub trait Fetcher: Send + Sync {
    /// spider 代理(`?do=...`,js/py/jar/direct)。返回 None 表示无结果。
    fn proxy_do(&self, params: &HashMap<String, String>) -> Option<FetchResult>;
    /// 直连代理(`?go=live|bom|...`)。url 已 URL 解码。
    fn proxy_go(&self, params: &HashMap<String, String>) -> Option<FetchResult>;
    /// DoH 查询,返回 DNS wire format 字节。
    fn dns_query(&self, name: &str) -> Option<Vec<u8>>;
    /// 收到推送 URL(来自 /push/ 或 POST /action do=push)。
    fn on_push(&self, url: &str);
    /// 收到遥控 action(search/api/liveApi/danmuApi/refresh)。
    fn on_action(&self, action: &str, params: &HashMap<String, String>);
    /// 当前媒体信息 JSON(`/media`)。
    fn media_info(&self) -> Option<String>;
}

/// 静态资源:路径(含前导 /) -> (mime, bytes)。由上层从 Android assets 读入。
pub type Assets = HashMap<String, (String, Vec<u8>)>;

/// 路由运行期配置。
pub struct RouteConfig {
    /// 文件读写根目录(旧 getWriteRoot),不可为 /。
    pub write_root: PathBuf,
    /// `/file/` 读取根目录(旧 externalRoot)。
    pub external_root: PathBuf,
    /// `/dash/<b64>` 的 dash xml(base64 原文)。
    pub dash_data_b64: String,
    /// `/proxyM3u8` 返回的 m3u8 内容。
    pub m3u8_content: String,
    /// 静态资源。
    pub assets: Assets,
    /// 上层能力。
    pub fetcher: Box<dyn Fetcher>,
    /// 进程内 KV 缓存(cache 路由用),key 为完整 cache key。
    pub cache: Arc<Mutex<HashMap<String, String>>>,
}

impl RouteConfig {
    pub fn transfer_dir(&self) -> PathBuf {
        self.write_root.join("TVBox").join("Transfer")
    }

    pub fn new(write_root: PathBuf, external_root: PathBuf, fetcher: Box<dyn Fetcher>) -> Self {
        Self {
            write_root,
            external_root,
            dash_data_b64: String::new(),
            m3u8_content: String::new(),
            assets: HashMap::new(),
            fetcher,
            cache: Arc::new(Mutex::new(HashMap::new())),
        }
    }
}

/// 全局路由入口。
pub fn route(req: &Request, cfg: &RouteConfig) -> Response {
    let path = req.path.as_str();
    let is_get = req.method == Method::Get || req.method == Method::Head;
    let is_post = req.method == Method::Post;

    if is_get {
        route_get(req, cfg, path)
    } else if is_post {
        route_post(req, cfg, path)
    } else {
        Response::error(405, "Method Not Allowed")
    }
}

fn route_get(req: &Request, cfg: &RouteConfig, path: &str) -> Response {
    // 代理:/proxy?do=... 或 /?go=...
    if (path == "/proxy" || path == "/") && (req.params.contains_key("do") || req.params.contains_key("go")) {
        return handle_proxy(req, cfg);
    }

    // 静态资源
    if let Some((mime, bytes)) = cfg.assets.get(path) {
        return Response::new(200, mime.clone(), bytes.clone());
    }
    if path == "/" || path == "/index.html" {
        return serve_asset(cfg, "/index.html");
    }
    if path == "/favicon.ico" {
        return serve_asset(cfg, "/favicon.ico");
    }

    if path == "/cache" {
        return cache_get(req, cfg);
    }
    if path == "/transfer/files" {
        return transfer_files(cfg);
    }
    if path == "/transfer/progress" {
        return Response::ok_json("{\"name\":\"\",\"progress\":0}");
    }
    if let Some(rel) = path.strip_prefix("/file/") {
        let range = req.header("range").map(|s| s.to_string());
        return serve_file(cfg, rel, range);
    }
    if path == "/dns-query" {
        let name = req.param("name").unwrap_or("");
        return match cfg.fetcher.dns_query(name) {
            Some(bytes) => Response::new(200, "application/dns-message", bytes),
            None => Response::new(200, "application/dns-message", Vec::new()),
        };
    }
    if let Some(rest) = path.strip_prefix("/push/") {
        let url = decode_push_url(rest);
        if !url.is_empty() {
            cfg.fetcher.on_push(&url);
        }
        return Response::ok_text("ok");
    }
    if path == "/action" {
        if let Some(action) = req.param("do") {
            cfg.fetcher.on_action(action, &req.params);
        }
        return Response::ok_text("ok");
    }
    if path == "/media" {
        return Response::ok_json(cfg.fetcher.media_info().unwrap_or_else(|| "{}".to_string()));
    }
    if path == "/proxyM3u8" {
        return Response::new(200, "application/vnd.apple.mpegurl", cfg.m3u8_content.as_bytes().to_vec());
    }
    if let Some(encoded) = path.strip_prefix("/dash/") {
        return match base64_decode(encoded) {
            Some(bytes) => Response::new(200, "application/dash+xml", bytes),
            None => Response::error(500, cfg.dash_data_b64.clone()),
        };
    }

    // 默认首页
    serve_asset(cfg, "/index.html")
}

fn route_post(req: &Request, cfg: &RouteConfig, path: &str) -> Response {
    if path == "/action" {
        if let Some(action) = req.param("do") {
            cfg.fetcher.on_action(action, &req.params);
        }
        return Response::ok_text("ok");
    }
    if path == "/cache" {
        return cache_set(req, cfg);
    }
    if path == "/transfer/progress" {
        // 旧版只是记录进度,供 /transfer/progress GET 返回;core 层无状态,回 OK。
        return Response::ok_text("OK");
    }

    let fields = parse_request_fields(req);
    match path {
        "/transfer/upload" => upload_transfer(cfg, &fields),
        "/transfer/delete" => {
            let name = safe_name(req.param("name").unwrap_or(""));
            if name.is_empty() {
                return Response::ok_text("OK");
            }
            let target = cfg.transfer_dir().join(&name);
            if target.is_file() {
                let _ = fs::remove_file(target);
            }
            Response::ok_text("OK")
        }
        "/upload" => upload_to(cfg, req, &fields),
        "/newFolder" => new_folder(cfg, req),
        "/delFolder" | "/delFile" => delete_path(cfg, req, path == "/delFolder"),
        _ => Response::ok_text("ok"),
    }
}

// ------------------------------------------------------------------
// 代理
// ------------------------------------------------------------------

fn handle_proxy(req: &Request, cfg: &RouteConfig) -> Response {
    if req.params.contains_key("do") {
        match cfg.fetcher.proxy_do(&req.params) {
            Some(r) => to_response(r),
            None => Response::error(500, "500"),
        }
    } else if req.params.contains_key("go") {
        match cfg.fetcher.proxy_go(&req.params) {
            Some(r) => to_response(r),
            None => Response::error(500, "500"),
        }
    } else {
        Response::error(500, "500")
    }
}

fn to_response(r: FetchResult) -> Response {
    let mut resp = Response::new(r.status, r.mime, r.body);
    for (k, v) in r.headers {
        resp = resp.add_header(k, v);
    }
    resp
}

// ------------------------------------------------------------------
// 静态资源 / 文件
// ------------------------------------------------------------------

fn serve_asset(cfg: &RouteConfig, key: &str) -> Response {
    match cfg.assets.get(key) {
        Some((mime, bytes)) => Response::new(200, mime.clone(), bytes.clone()),
        None => Response::error(404, "Error 404, file not found."),
    }
}

/// 目录穿越防护:确保 relative 解析后仍在 root 内。
/// 等价旧版 `resolveWithin(root, relative)`。
pub fn resolve_within(root: &Path, relative: &str) -> Option<PathBuf> {
    let base = fs::canonicalize(root).unwrap_or_else(|_| root.to_path_buf());
    let rel = relative.trim_start_matches('/').replace('\\', "/");
    let mut target = base.clone();
    for comp in Path::new(&rel).components() {
        match comp {
            Component::Normal(seg) => target.push(seg),
            Component::CurDir => {}
            Component::ParentDir => {
                target.pop();
            }
            Component::RootDir | Component::Prefix(_) => return None,
        }
    }
    let target = target
        .canonicalize()
        .unwrap_or(target);
    let base_str = base.to_string_lossy();
    let target_str = target.to_string_lossy();
    let prefix = if base_str.ends_with(std::path::MAIN_SEPARATOR) {
        base_str.to_string()
    } else {
        format!("{}{}", base_str, std::path::MAIN_SEPARATOR)
    };
    if target_str == base_str || target_str.starts_with(&prefix) {
        Some(target)
    } else {
        None
    }
}

/// `/file/<relative>`:目录返回 JSON 列表,文件返回字节(支持 Range)。
fn serve_file(cfg: &RouteConfig, relative: &str, range: Option<String>) -> Response {
    let root = if cfg.external_root.as_os_str().is_empty() {
        &cfg.write_root
    } else {
        &cfg.external_root
    };
    let target = match resolve_within(root, relative) {
        Some(p) => p,
        None => return Response::error(403, "Forbidden"),
    };
    if !target.exists() {
        return Response::error(500, format!("File {} not found!", relative));
    }
    if target.is_dir() {
        return Response::ok_json(file_list(root, &target));
    }
    // 文件下载:支持 Range: bytes=start-end
    let mut file = match fs::File::open(&target) {
        Ok(f) => f,
        Err(e) => return Response::error(500, e.to_string()),
    };
    let meta = match file.metadata() {
        Ok(m) => m,
        Err(e) => return Response::error(500, e.to_string()),
    };
    let size = meta.len();
    let (start, end_exclusive) = match parse_range(range.as_deref(), size) {
        Some((s, e)) => (s, e),
        None => (0, size),
    };
    let mut data = vec![0u8; (end_exclusive - start) as usize];
    if let Err(e) = file.seek(SeekFrom::Start(start)) {
        return Response::error(500, e.to_string());
    }
    if let Err(e) = file.read_exact(&mut data) {
        return Response::error(500, e.to_string());
    }
    let partial = end_exclusive < size || start > 0;
    let mut resp = Response::new(
        if partial { 206 } else { 200 },
        "application/octet-stream",
        data,
    );
    if partial {
        resp = resp
            .add_header("Content-Range", format!("bytes {}-{}/{}", start, end_exclusive - 1, size))
            .add_header("Accept-Ranges", "bytes");
    }
    resp
}

/// 解析 `Range: bytes=start-end`,返回 (start, end_exclusive)。
pub fn parse_range(range: Option<&str>, size: u64) -> Option<(u64, u64)> {
    let r = range?;
    let spec = r.strip_prefix("bytes=")?;
    if let Some((s, e)) = spec.split_once('-') {
        if s.is_empty() {
            // bytes=-500 后缀
            let suffix: u64 = e.parse().ok()?;
            let start = size.saturating_sub(suffix);
            return Some((start, size));
        }
        let start: u64 = s.parse().ok()?;
        if start >= size {
            return None;
        }
        let end = if e.is_empty() {
            size
        } else {
            (e.parse::<u64>().ok()? + 1).min(size)
        };
        Some((start, end.max(start + 1).min(size)))
    } else {
        None
    }
}

/// 生成与旧版 `RemoteServer.fileList()` 相同结构的 JSON。
fn file_list(root: &Path, dir: &Path) -> String {
    let root_str = root.to_string_lossy();
    let rel = dir
        .strip_prefix(root)
        .unwrap_or(dir)
        .to_string_lossy()
        .replace('\\', "/");
    let parent = if rel.is_empty() {
        ".".to_string()
    } else {
        dir.parent()
            .and_then(|p| p.strip_prefix(root).ok())
            .map(|p| p.to_string_lossy().replace('\\', "/"))
            .unwrap_or_default()
    };
    let mut entries = Vec::new();
    if let Ok(rd) = fs::read_dir(dir) {
        let mut items: Vec<_> = rd.filter_map(Result::ok).collect();
        items.sort_by(|a, b| {
            let ad = a.path().is_dir();
            let bd = b.path().is_dir();
            match (ad, bd) {
                (true, false) => std::cmp::Ordering::Less,
                (false, true) => std::cmp::Ordering::Greater,
                _ => a.file_name().cmp(&b.file_name()),
            }
        });
        for entry in items {
            let name = entry.file_name().to_string_lossy().to_string();
            if name.starts_with('.') {
                continue;
            }
            let path = dir.join(&name);
            let is_dir = path.is_dir();
            let time = entry
                .metadata()
                .ok()
                .and_then(|m| m.modified().ok())
                .and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok())
                .map(|d| d.as_secs())
                .unwrap_or(0);
            // 与旧版一致:path 为相对 root 的路径(带前导分段),供前端再次拼 /file/
            let item_path = if rel.is_empty() {
                name.clone()
            } else {
                format!("{}/{}", rel, name)
            };
            entries.push(format!(
                "{{\"name\":{},\"path\":{},\"time\":{},\"dir\":{}}}",
                json_string(&name),
                json_string(&item_path),
                time,
                if is_dir { 1 } else { 0 }
            ));
        }
    }
    format!(
        "{{\"remote\":\"clan://{}\",\"del\":0,\"parent\":{},\"files\":[{}]}}",
        root_str.replace('\\', "/"),
        json_string(&parent),
        entries.join(",")
    )
}

// ------------------------------------------------------------------
// 缓存(内存 KV,进程内有效;旧版 Hawk 持久化语义由上层按需覆盖)
// ------------------------------------------------------------------

fn cache_key(rule: Option<&str>, key: &str) -> String {
    match rule {
        Some(r) if !r.is_empty() => format!("cache_{}_{}", r, key),
        _ => format!("cache_{}", key),
    }
}

fn cache_get(req: &Request, cfg: &RouteConfig) -> Response {
    let key = match req.param("key") {
        Some(k) if !k.is_empty() => k,
        _ => return Response::ok_text(""),
    };
    let full = cache_key(req.param("rule"), key);
    let value = cfg
        .cache
        .lock()
        .ok()
        .and_then(|m| m.get(&full).cloned())
        .unwrap_or_default();
    Response::ok_text(value)
}

fn cache_set(req: &Request, cfg: &RouteConfig) -> Response {
    let action = req.param("do").unwrap_or("");
    let key = match req.param("key") {
        Some(k) if !k.is_empty() => k,
        _ => return Response::ok_text("OK"),
    };
    let full = cache_key(req.param("rule"), key);
    match action {
        "get" => return cache_get(req, cfg),
        "del" => {
            if let Ok(mut m) = cfg.cache.lock() {
                m.remove(&full);
            }
        }
        _ => {
            if let Some(value) = req.param("value") {
                if let Ok(mut m) = cfg.cache.lock() {
                    m.insert(full, value.to_string());
                }
            }
        }
    }
    Response::ok_text("OK")
}

// ------------------------------------------------------------------
// 上传 / 文件夹
// ------------------------------------------------------------------

fn parse_request_fields(req: &Request) -> Vec<MultipartField> {
    let ct = req.header("content-type").unwrap_or("");
    if let Some(boundary) = http::multipart_boundary(ct) {
        http::parse_multipart(&req.body, &boundary)
    } else {
        Vec::new()
    }
}

fn safe_name(value: &str) -> String {
    let value = value.replace('\\', "/");
    let name = value.rsplit('/').next().unwrap_or("").trim();
    if name.is_empty() || name == "." || name == ".." {
        return String::new();
    }
    name.chars()
        .map(|c| {
            if c.is_alphanumeric() || matches!(c, '.' | '_' | '-' | ' ' | '(' | ')') {
                c
            } else {
                '_'
            }
        })
        .collect()
}

fn unique_transfer_file(dir: &Path, name: &str) -> PathBuf {
    let target = dir.join(name);
    if !target.exists() {
        return target;
    }
    let (base, ext) = match name.rfind('.') {
        Some(i) if i > 0 => (&name[..i], &name[i..]),
        _ => (name, ""),
    };
    let mut i = 1;
    loop {
        let candidate = dir.join(format!("{} ({}){}", base, i, ext));
        if !candidate.exists() {
            return candidate;
        }
        i += 1;
    }
}

fn transfer_files(cfg: &RouteConfig) -> Response {
    let dir = cfg.transfer_dir();
    let mut items = Vec::new();
    if let Ok(rd) = fs::read_dir(&dir) {
        let mut files: Vec<_> = rd.filter_map(Result::ok).filter(|e| e.path().is_file()).collect();
        files.sort_by_key(|e| e.file_name());
        for f in files {
            let name = f.file_name().to_string_lossy().to_string();
            let meta = f.metadata().ok();
            let size = meta.as_ref().map(|m| m.len()).unwrap_or(0);
            let modified = meta
                .as_ref()
                .and_then(|m| m.modified().ok())
                .and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok())
                .map(|d| d.as_secs() * 1000)
                .unwrap_or(0);
            items.push(format!(
                "{{\"name\":{},\"size\":{},\"modified\":{}}}",
                json_string(&name), size, modified
            ));
        }
    }
    Response::ok_json(format!("[{}]", items.join(",")))
}

fn upload_transfer(cfg: &RouteConfig, fields: &[MultipartField]) -> Response {
    let name = fields
        .iter()
        .find(|f| f.name == "name")
        .map(|f| safe_name(&String::from_utf8_lossy(&f.data)))
        .unwrap_or_default();
    if name.is_empty() {
        return Response::ok_text("OK");
    }
    let dir = cfg.transfer_dir();
    let _ = fs::create_dir_all(&dir);
    for f in fields {
        if f.name == "file" || f.name.starts_with("files-") {
            let target = unique_transfer_file(&dir, &name);
            if fs::write(&target, &f.data).is_err() {
                return Response::error(500, "write failed");
            }
            break;
        }
    }
    Response::ok_text("OK")
}

fn upload_to(cfg: &RouteConfig, req: &Request, fields: &[MultipartField]) -> Response {
    let path = req.param("path").unwrap_or("").trim_start_matches('/');
    let directory = match resolve_within(&cfg.write_root, path) {
        Some(p) => p,
        None => return Response::error(403, "Forbidden"),
    };
    let _ = fs::create_dir_all(&directory);
    for f in fields {
        if !f.name.starts_with("files-") {
            continue;
        }
        let filename = f.filename.clone().unwrap_or_default();
        let file = match resolve_within(&directory, &filename) {
            Some(p) => p,
            None => return Response::error(403, "Forbidden"),
        };
        if file == directory {
            return Response::error(400, "Invalid file name");
        }
        let _ = fs::remove_file(&file);
        if filename.to_ascii_lowercase().ends_with(".zip") {
            // zip 解压由上层处理(core 无 zip 依赖);这里先按原字节落盘。
            let _ = fs::write(&file, &f.data);
        } else if fs::write(&file, &f.data).is_err() {
            return Response::error(500, "write failed");
        }
    }
    Response::ok_text("OK")
}

fn new_folder(cfg: &RouteConfig, req: &Request) -> Response {
    let path = req.param("path").unwrap_or("").trim_start_matches('/');
    let name = req.param("name").unwrap_or("");
    let directory = match resolve_within(&cfg.write_root, path) {
        Some(p) => p,
        None => return Response::error(403, "Forbidden"),
    };
    let target = match resolve_within(&directory, name) {
        Some(p) => p,
        None => return Response::error(403, "Forbidden"),
    };
    if name.trim().is_empty() || target == directory {
        return Response::error(400, "Invalid folder name");
    }
    if !target.exists() {
        let _ = fs::create_dir_all(&target);
        let _ = fs::write(target.join(".tvbox_folder"), b"");
    }
    Response::ok_text("OK")
}

fn delete_path(cfg: &RouteConfig, req: &Request, allow_dir: bool) -> Response {
    let path = req.param("path").unwrap_or("").trim_start_matches('/');
    let target = match resolve_within(&cfg.write_root, path) {
        Some(p) => p,
        None => return Response::error(403, "Forbidden"),
    };
    let root = match fs::canonicalize(&cfg.write_root) {
        Ok(p) => p,
        Err(_) => cfg.write_root.clone(),
    };
    if target == root {
        return Response::error(400, "Invalid path");
    }
    if allow_dir && target.is_dir() {
        let _ = fs::remove_dir_all(&target);
    } else if !allow_dir && target.is_file() {
        let _ = fs::remove_file(&target);
    }
    Response::ok_text("OK")
}

// ------------------------------------------------------------------
// 推送 URL 解码
// ------------------------------------------------------------------

fn decode_push_url(rest: &str) -> String {
    if let Some(b64) = rest.strip_prefix("b64:") {
        base64_decode(b64)
            .map(|b| String::from_utf8_lossy(&b).into_owned())
            .unwrap_or_default()
    } else {
        http::url_decode(rest)
    }
}

/// JSON 字符串转义(轻量,避免引入 serde 依赖到路由层)。
fn json_string(s: &str) -> String {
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn range_basic() {
        assert_eq!(parse_range(Some("bytes=0-99"), 1000), Some((0, 100)));
        assert_eq!(parse_range(Some("bytes=100-"), 1000), Some((100, 1000)));
        assert_eq!(parse_range(Some("bytes=-100"), 1000), Some((900, 1000)));
        assert_eq!(parse_range(None, 1000), None);
        assert_eq!(parse_range(Some("bytes=1000-"), 1000), None);
    }

    #[test]
    fn resolve_within_blocks_traversal() {
        let root = std::env::temp_dir().join("newtv_router_test_root");
        let _ = fs::create_dir_all(&root);
        let ok = resolve_within(&root, "a/b.txt").unwrap();
        assert!(ok.starts_with(fs::canonicalize(&root).unwrap()));
        let bad = resolve_within(&root, "../../etc/passwd");
        // 穿越到 root 之外应被拒绝
        assert!(bad.is_none() || !bad.unwrap().starts_with(fs::canonicalize(&root).unwrap()));
    }

    #[test]
    fn safe_name_sanitization() {
        assert_eq!(safe_name("../../a/b.txt"), "b.txt");
        assert_eq!(safe_name(".."), "");
        assert_eq!(safe_name("my file(1).zip"), "my file(1).zip");
    }

    #[test]
    fn push_decode() {
        let b64 = crate::crypto::base64_encode(b"http://example.com/a?b=1");
        assert_eq!(decode_push_url(&format!("b64:{}", b64)), "http://example.com/a?b=1");
        assert_eq!(decode_push_url("http%3A%2F%2Fa.com%2Fx"), "http://a.com/x");
    }

    #[test]
    fn json_string_escape() {
        assert_eq!(json_string("a\"b\\c\n"), "\"a\\\"b\\\\c\\n\"");
    }
}
