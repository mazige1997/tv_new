//! 轻量多线程 HTTP 服务器,基于 std::net::TcpListener。
//!
//! 替代旧工程的 NanoHTTPD。只依赖标准库,Android 交叉编译无需额外 native 库。
//! 业务路由通过 `Handler` 闭包注入,保持 core 与 Android Context 解耦。

use crate::http::{serve_one, Response};
use std::io::ErrorKind;
use std::net::{TcpListener, ToSocketAddrs};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::thread::{self, JoinHandle};
use std::time::Duration;

/// 业务处理器:输入请求,输出响应。`Fn + Send + Sync` 允许多线程并发调用。
pub type Handler = dyn Fn(&crate::http::Request) -> Response + Send + Sync + 'static;

/// 服务器句柄。drop 时自动 stop,避免线程泄漏。
pub struct HttpServer {
    listener: Arc<TcpListener>,
    running: Arc<AtomicBool>,
    worker: Option<JoinHandle<()>>,
}

impl HttpServer {
    /// 绑定并启动服务。`addr` 形如 `0.0.0.0:9978`,端口 0 表示系统分配。
    pub fn start<A: ToSocketAddrs>(addr: A, handler: Arc<Handler>) -> std::io::Result<Self> {
        let listener = Arc::new(TcpListener::bind(addr)?);
        listener.set_nonblocking(true)?;
        let running = Arc::new(AtomicBool::new(true));
        let flag = running.clone();
        let l = listener.clone();
        let worker = thread::Builder::new()
            .name("newtv-httpd".to_string())
            .spawn(move || accept_loop(l, handler, flag))?;
        Ok(Self {
            listener,
            running,
            worker: Some(worker),
        })
    }

    pub fn port(&self) -> u16 {
        self.listener.local_addr().map(|a| a.port()).unwrap_or(0)
    }

    pub fn is_running(&self) -> bool {
        self.running.load(Ordering::Acquire)
    }

    pub fn stop(&self) {
        self.running.store(false, Ordering::Release);
    }
}

impl Drop for HttpServer {
    fn drop(&mut self) {
        self.stop();
        if let Some(h) = self.worker.take() {
            let _ = h.join();
        }
    }
}

fn accept_loop(listener: Arc<TcpListener>, handler: Arc<Handler>, running: Arc<AtomicBool>) {
    while running.load(Ordering::Acquire) {
        match listener.accept() {
            Ok((mut stream, _addr)) => {
                let h = handler.clone();
                let flag = running.clone();
                let _ = thread::Builder::new()
                    .name("newtv-httpd-worker".to_string())
                    .spawn(move || {
                        if flag.load(Ordering::Acquire) {
                            let _ = serve_one(&mut stream, 16 * 1024 * 1024, h.as_ref());
                        }
                    });
            }
            Err(e) if e.kind() == ErrorKind::WouldBlock => {
                thread::sleep(Duration::from_millis(20));
            }
            Err(_) => break,
        }
    }
}
