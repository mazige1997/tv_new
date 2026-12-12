//! 极简 HTTP/1.1 服务端协议层(纯标准库,无第三方依赖)。
//!
//! 设计目标:替代旧工程的 NanoHTTPD,在 Android 上以单个 TcpListener + 线程池运行。
//! 只负责协议解析与响应序列化;业务路由由 [`serve`] 的调用方(上层)以闭包注入,
//! 保持 core crate 与 Android Context / OkHttp 解耦。
//!
//! 语义对齐 NanoHTTPD 常用行为:
//! - 请求行 `METHOD URI HTTP/1.1`,header 名小写归一;
//! - query 与 `application/x-www-form-urlencoded` body 合并为参数表(`+`→空格、`%XX` 解码);
//! - 支持 GET/POST/HEAD,按 Content-Length 读取 body;
//! - 响应支持固定长度与 chunked,带 Content-Type/自定义 header/Connection 控制。

use std::collections::HashMap;
use std::io::{Read, Write};
use std::net::TcpStream;

/// 请求方法。
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Method {
    Get,
    Post,
    Head,
    Other,
}

impl Method {
    pub fn as_str(&self) -> &'static str {
        match self {
            Method::Get => "GET",
            Method::Post => "POST",
            Method::Head => "HEAD",
            Method::Other => "OTHER",
        }
    }
}

/// 一个已解析的 HTTP 请求。
#[derive(Clone, Debug)]
pub struct Request {
    pub method: Method,
    /// 不含 query 的路径,例如 `/proxy`。
    pub path: String,
    /// query + form 合并后的参数表(已经 URL 解码)。
    pub params: HashMap<String, String>,
    /// 原始 header 名(小写)→值。
    pub headers: HashMap<String, String>,
    /// 原始请求体字节(表单参数已额外解析进 params)。
    pub body: Vec<u8>,
    /// 对端地址,形如 `127.0.0.1:54321`。
    pub remote_addr: String,
}

impl Request {
    pub fn param(&self, key: &str) -> Option<&str> {
        self.params.get(key).map(|s| s.as_str())
    }

    pub fn header(&self, key: &str) -> Option<&str> {
        self.headers.get(&key.to_ascii_lowercase()).map(|s| s.as_str())
    }
}

/// HTTP 响应。`body` 为最终字节;是否 chunked 由 write_to 决定。
#[derive(Clone, Debug)]
pub struct Response {
    pub status: u16,
    pub reason: String,
    pub mime: String,
    pub headers: Vec<(String, String)>,
    pub body: Vec<u8>,
    pub chunked: bool,
}

impl Response {
    pub fn new(status: u16, mime: impl Into<String>, body: impl Into<Vec<u8>>) -> Self {
        Self {
            status,
            reason: reason_phrase(status).to_string(),
            mime: mime.into(),
            headers: Vec::new(),
            body: body.into(),
            chunked: false,
        }
    }

    pub fn text(status: u16, mime: impl Into<String>, text: impl Into<String>) -> Self {
        Self::new(status, mime, text.into().into_bytes())
    }

    pub fn ok_text(text: impl Into<String>) -> Self {
        Self::text(200, "text/plain; charset=utf-8", text)
    }

    pub fn ok_json(text: impl Into<String>) -> Self {
        Self::text(200, "application/json; charset=utf-8", text)
    }

    pub fn error(status: u16, msg: impl Into<String>) -> Self {
        Self::text(status, "text/plain; charset=utf-8", msg)
    }

    pub fn add_header(mut self, key: impl Into<String>, value: impl Into<String>) -> Self {
        self.headers.push((key.into(), value.into()));
        self
    }

    pub fn chunked(mut self) -> Self {
        self.chunked = true;
        self
    }

    fn serialize(&self, include_body: bool) -> Vec<u8> {
        let mut out = Vec::with_capacity(self.body.len() + 256);
        out.extend_from_slice(format!("HTTP/1.1 {} {}\r\n", self.status, self.reason).as_bytes());
        out.extend_from_slice(format!("Content-Type: {}\r\n", self.mime).as_bytes());
        for (k, v) in &self.headers {
            out.extend_from_slice(format!("{}: {}\r\n", k, v).as_bytes());
        }
        if self.chunked {
            out.extend_from_slice(b"Transfer-Encoding: chunked\r\n");
        } else {
            out.extend_from_slice(format!("Content-Length: {}\r\n", self.body.len()).as_bytes());
        }
        out.extend_from_slice(b"Connection: close\r\n\r\n");
        if include_body {
            if self.chunked {
                if !self.body.is_empty() {
                    out.extend_from_slice(format!("{:X}\r\n", self.body.len()).as_bytes());
                    out.extend_from_slice(&self.body);
                    out.extend_from_slice(b"\r\n");
                }
                out.extend_from_slice(b"0\r\n\r\n");
            } else {
                out.extend_from_slice(&self.body);
            }
        }
        out
    }

    fn write_to(&self, stream: &mut TcpStream, is_head: bool) -> std::io::Result<()> {
        stream.write_all(&self.serialize(!is_head))?;
        stream.flush()
    }
}

pub fn reason_phrase(status: u16) -> &'static str {
    match status {
        200 => "OK",
        201 => "Created",
        204 => "No Content",
        206 => "Partial Content",
        301 => "Moved Permanently",
        302 => "Found",
        304 => "Not Modified",
        400 => "Bad Request",
        403 => "Forbidden",
        404 => "Not Found",
        405 => "Method Not Allowed",
        416 => "Range Not Satisfiable",
        500 => "Internal Server Error",
        501 => "Not Implemented",
        _ => "Unknown",
    }
}

/// 解析出错时的类型。
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum ParseError {
    /// 请求尚未读完。
    Incomplete,
    /// 格式非法。
    Malformed,
    /// body 超过上限。
    TooLarge,
}

/// 从字节缓冲解析一个请求。返回 `Ok(None)` 表示尚未收到完整请求(需继续读)。
pub fn parse_request(buf: &[u8], remote_addr: &str, max_body: usize) -> Result<Option<Request>, ParseError> {
    // header 尚未读完时与 body 分支保持一致返回 Ok(None),交给 serve_one 继续读。
    // 不能返回 Err(Incomplete):那会被 serve_one 当作 400 并关闭连接。
    let header_end = match find_subslice(buf, b"\r\n\r\n") {
        Some(p) => p,
        None => return Ok(None),
    };
    let head = std::str::from_utf8(&buf[..header_end]).map_err(|_| ParseError::Malformed)?;
    let mut lines = head.split("\r\n");
    let request_line = lines.next().ok_or(ParseError::Malformed)?;
    let mut parts = request_line.split_whitespace();
    let method_str = parts.next().ok_or(ParseError::Malformed)?;
    let raw_uri = parts.next().ok_or(ParseError::Malformed)?;
    let method = match method_str {
        "GET" => Method::Get,
        "POST" => Method::Post,
        "HEAD" => Method::Head,
        _ => Method::Other,
    };

    let mut headers = HashMap::new();
    for line in lines {
        let (k, v) = line.split_once(':').ok_or(ParseError::Malformed)?;
        headers.insert(k.trim().to_ascii_lowercase(), v.trim().to_string());
    }

    let content_length: usize = headers
        .get("content-length")
        .and_then(|v| v.parse().ok())
        .unwrap_or(0);
    if content_length > max_body {
        return Err(ParseError::TooLarge);
    }
    let body_start = header_end + 4;
    if buf.len() < body_start + content_length {
        return Ok(None);
    }
    let body = buf[body_start..body_start + content_length].to_vec();

    let (path, query) = split_uri(raw_uri);
    let mut params = HashMap::new();
    if !query.is_empty() {
        parse_query(&query, &mut params);
    }
    // NanoHTTPD 会把 urlencoded form body 合并进 parms。
    let is_form = headers
        .get("content-type")
        .map(|v| v.to_ascii_lowercase().contains("application/x-www-form-urlencoded"))
        .unwrap_or(false);
    if is_form {
        if let Ok(text) = std::str::from_utf8(&body) {
            parse_query(text, &mut params);
        }
    }

    Ok(Some(Request {
        method,
        path,
        params,
        headers,
        body,
        remote_addr: remote_addr.to_string(),
    }))
}

/// 拆分 URI 为路径与 query(均不解码)。
pub fn split_uri(uri: &str) -> (String, String) {
    if let Some(pos) = uri.find('?') {
        (uri[..pos].to_string(), uri[pos + 1..].to_string())
    } else {
        (uri.to_string(), String::new())
    }
}

/// 解析 `a=1&b=2` 形式的 query/form,`+`→空格,`%XX`→字节,按 UTF-8 解码。
pub fn parse_query(query: &str, out: &mut HashMap<String, String>) {
    if query.is_empty() {
        return;
    }
    for pair in query.split('&') {
        if pair.is_empty() {
            continue;
        }
        let (k, v) = match pair.split_once('=') {
            Some((k, v)) => (k, v),
            None => (pair, ""),
        };
        let key = url_decode(k);
        let value = url_decode(v);
        out.insert(key, value);
    }
}

/// URL 解码:`+`→空格,`%XX`→字节,无效转义原样保留,最终按 UTF-8 解释。
pub fn url_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        match bytes[i] {
            b'+' => {
                out.push(b' ');
                i += 1;
            }
            b'%' if i + 2 < bytes.len() => {
                let hi = hex_val(bytes[i + 1]);
                let lo = hex_val(bytes[i + 2]);
                if let (Some(hi), Some(lo)) = (hi, lo) {
                    out.push((hi << 4) | lo);
                    i += 3;
                } else {
                    out.push(bytes[i]);
                    i += 1;
                }
            }
            b => {
                out.push(b);
                i += 1;
            }
        }
    }
    String::from_utf8_lossy(&out).into_owned()
}

/// URL 编码(用于代理重写):保留 unreserved 字符,其余按 UTF-8 字节 `%XX`。
pub fn url_encode(input: &str) -> String {
    const UNRESERVED: &[u8] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~";
    let mut out = String::with_capacity(input.len());
    for &b in input.as_bytes() {
        if UNRESERVED.contains(&b) {
            out.push(b as char);
        } else {
            out.push_str(&format!("%{:02X}", b));
        }
    }
    out
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

/// multipart/form-data 的单个字段。
#[derive(Clone, Debug)]
pub struct MultipartField {
    pub name: String,
    /// 文件字段名带 filename;普通文本字段为 None。
    pub filename: Option<String>,
    pub content_type: Option<String>,
    pub data: Vec<u8>,
}

/// 从 `Content-Type: multipart/form-data; boundary=xxx` 提取 boundary。
pub fn multipart_boundary(content_type: &str) -> Option<String> {
    let lower = content_type.to_ascii_lowercase();
    if !lower.contains("multipart/form-data") {
        return None;
    }
    let pos = lower.find("boundary=")? + "boundary=".len();
    let rest = &content_type[pos..];
    let value = rest
        .split(';')
        .next()
        .unwrap_or("")
        .trim()
        .trim_matches('"');
    if value.is_empty() {
        None
    } else {
        Some(value.to_string())
    }
}

/// 解析 multipart/form-data body。返回按顺序排列的字段。
///
/// 依据 RFC 2046:边界为 `--boundary`,结束边界为 `--boundary--`。
/// 解析失败时返回已成功解析的字段(尽力而为),不 panic。
pub fn parse_multipart(body: &[u8], boundary: &str) -> Vec<MultipartField> {
    let mut fields = Vec::new();
    let delimiter = format!("--{}", boundary);
    let delim_bytes = delimiter.as_bytes();
    let mut pos = 0usize;

    // 跳到第一个 boundary
    while pos + delim_bytes.len() <= body.len() {
        if &body[pos..pos + delim_bytes.len()] == delim_bytes {
            pos += delim_bytes.len();
            // 结束边界 "--boundary--"
            if body.get(pos..pos + 2) == Some(b"--") {
                break;
            }
            // 跳过 CRLF
            if body.get(pos..pos + 2) == Some(b"\r\n") {
                pos += 2;
            } else if body.get(pos) == Some(&b'\n') {
                pos += 1;
            }
            // 读取 header 区直到空行
            let header_start = pos;
            // header_end 指向空行分隔符起点;分隔类型在查找时一并记住。
            // 旧写法在 [header_start..header_end] 里找 "\r\n\r\n"(该区间不含它),
            // 导致误判为 "\n",只跳过 2 字节,正文残留 "\r\n"。
            let (header_end, sep) = match find_subslice(&body[pos..], b"\r\n\r\n") {
                Some(p) => (pos + p, "\r\n"),
                None => match find_subslice(&body[pos..], b"\n\n") {
                    Some(p) => (pos + p, "\n"),
                    None => break,
                },
            };
            let header_text = String::from_utf8_lossy(&body[header_start..header_end]);
            // 数据起点(跳过完整空行分隔符)
            pos = header_end + sep.len() * 2;

            // 找下一个 boundary 作为数据终点
            let next_marker = format!("\r\n{}", delimiter);
            let data_end = match find_subslice(&body[pos..], next_marker.as_bytes()) {
                Some(p) => pos + p,
                None => match find_subslice(&body[pos..], format!("\n{}", delimiter).as_bytes()) {
                    Some(p) => pos + p,
                    None => body.len(),
                },
            };
            let data = body[pos..data_end].to_vec();
            pos = data_end;

            // 解析字段 header
            let mut name = String::new();
            let mut filename = None;
            let mut content_type = None;
            for line in header_text.split(sep) {
                let lower = line.to_ascii_lowercase();
                if lower.starts_with("content-disposition:") {
                    for part in line.split(';') {
                        let part = part.trim();
                        if let Some(v) = part.strip_prefix("name=") {
                            name = v.trim().trim_matches('"').to_string();
                        } else if let Some(v) = part.strip_prefix("filename=") {
                            let f = v.trim().trim_matches('"');
                            if !f.is_empty() {
                                filename = Some(f.to_string());
                            }
                        }
                    }
                } else if lower.starts_with("content-type:") {
                    content_type = line
                        .split_once(':')
                        .map(|(_, v)| v.trim().to_string());
                }
            }
            if !name.is_empty() {
                fields.push(MultipartField {
                    name,
                    filename,
                    content_type,
                    data,
                });
            }
        } else {
            pos += 1;
        }
    }
    fields
}

fn find_subslice(haystack: &[u8], needle: &[u8]) -> Option<usize> {
    if needle.is_empty() || haystack.len() < needle.len() {
        return None;
    }
    haystack
        .windows(needle.len())
        .position(|window| window == needle)
}

/// 服务单个连接:读取一个请求 → 交给 handler → 写回响应。
/// 返回 `true` 表示连接正常处理。
pub fn serve_one<F>(stream: &mut TcpStream, max_body: usize, handler: &F) -> bool
where
    F: Fn(&Request) -> Response + ?Sized,
{
    let remote = stream
        .peer_addr()
        .map(|a| a.to_string())
        .unwrap_or_default();
    let _ = stream.set_read_timeout(Some(std::time::Duration::from_secs(30)));

    let mut buf = Vec::with_capacity(4096);
    let mut chunk = [0u8; 4096];
    let request = loop {
        match parse_request(&buf, &remote, max_body) {
            Ok(Some(req)) => break req,
            Ok(None) => {}
            Err(_) => {
                let resp = Response::error(400, "Bad Request");
                let _ = resp.write_to(stream, false);
                return false;
            }
        }
        match stream.read(&mut chunk) {
            Ok(0) | Err(_) => return false,
            Ok(n) => {
                buf.extend_from_slice(&chunk[..n]);
                if buf.len() > max_body + 64 * 1024 {
                    let resp = Response::error(413, "Payload Too Large");
                    let _ = resp.write_to(stream, false);
                    return false;
                }
            }
        }
    };

    let is_head = request.method == Method::Head;
    let resp = handler(&request);
    let ok = resp.write_to(stream, is_head).is_ok();
    ok
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn decode_plus_and_percent() {
        let mut m = HashMap::new();
        parse_query("name=CCTV%201&url=http%3A%2F%2Fa.com%2Fx%3Fa%3D1%26b%3D2&empty=", &mut m);
        assert_eq!(m.get("name").map(String::as_str), Some("CCTV 1"));
        assert_eq!(
            m.get("url").map(String::as_str),
            Some("http://a.com/x?a=1&b=2")
        );
        assert_eq!(m.get("empty").map(String::as_str), Some(""));
    }

    #[test]
    fn encode_decode_roundtrip_utf8() {
        let s = "中文 a+b/c?d=e&f";
        let enc = url_encode(s);
        assert_eq!(url_decode(&enc), s);
    }

    #[test]
    fn parse_full_request() {
        let raw = b"GET /proxy?go=live&type=m3u8 HTTP/1.1\r\nHost: 127.0.0.1\r\nUser-Agent: tv\r\n\r\n";
        let req = parse_request(raw, "127.0.0.1:1", 1024).unwrap().unwrap();
        assert_eq!(req.method, Method::Get);
        assert_eq!(req.path, "/proxy");
        assert_eq!(req.param("go"), Some("live"));
        assert_eq!(req.param("type"), Some("m3u8"));
        assert_eq!(req.header("user-agent"), Some("tv"));
    }

    #[test]
    fn parse_post_form() {
        let body = b"do=search&word=%E4%B8%AD%E6%96%87";
        let raw = format!(
            "POST /action HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: {}\r\n\r\n",
            body.len()
        );
        let mut bytes = raw.into_bytes();
        bytes.extend_from_slice(body);
        let req = parse_request(&bytes, "127.0.0.1:1", 1024).unwrap().unwrap();
        assert_eq!(req.method, Method::Post);
        assert_eq!(req.param("do"), Some("search"));
        assert_eq!(req.param("word"), Some("中文"));
    }

    #[test]
    fn incomplete_request() {
        let raw = b"GET / HTTP/1.1\r\nHost: x\r\n";
        assert_eq!(parse_request(raw, "", 1024).unwrap().is_none(), true);
    }

    #[test]
    fn response_fixed_length() {
        let r = Response::ok_text("hello");
        let bytes = r.serialize(true);
        let text = String::from_utf8(bytes).unwrap();
        assert!(text.contains("HTTP/1.1 200 OK\r\n"));
        assert!(text.contains("Content-Length: 5\r\n"));
        assert!(text.ends_with("hello"));
    }

    #[test]
    fn response_chunked() {
        let r = Response::ok_text("hi").chunked();
        let bytes = r.serialize(true);
        let text = String::from_utf8(bytes).unwrap();
        assert!(text.contains("Transfer-Encoding: chunked\r\n"));
        assert!(text.contains("2\r\nhi\r\n"));
        assert!(text.ends_with("0\r\n\r\n"));
    }

    #[test]
    fn boundary_extraction() {
        assert_eq!(
            multipart_boundary("multipart/form-data; boundary=----WebKitFormBoundaryABC"),
            Some("----WebKitFormBoundaryABC".to_string())
        );
        assert_eq!(
            multipart_boundary("multipart/form-data; charset=utf-8; boundary=\"xYz\""),
            Some("xYz".to_string())
        );
        assert_eq!(multipart_boundary("application/json"), None);
    }

    #[test]
    fn multipart_parse_text_and_file() {
        let boundary = "BOUND";
        let body = concat!(
            "--BOUND\r\n",
            "Content-Disposition: form-data; name=\"path\"\r\n\r\n",
            "TVBox\r\n",
            "--BOUND\r\n",
            "Content-Disposition: form-data; name=\"files-0\"; filename=\"a.txt\"\r\n",
            "Content-Type: text/plain\r\n\r\n",
            "hello\r\n",
            "--BOUND--\r\n"
        );
        let fields = parse_multipart(body.as_bytes(), boundary);
        assert_eq!(fields.len(), 2);
        assert_eq!(fields[0].name, "path");
        assert_eq!(fields[0].filename, None);
        assert_eq!(fields[0].data, b"TVBox");
        assert_eq!(fields[1].name, "files-0");
        assert_eq!(fields[1].filename.as_deref(), Some("a.txt"));
        assert_eq!(fields[1].data, b"hello");
    }
}
