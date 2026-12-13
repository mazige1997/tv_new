import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';

interface TransferFile {
  name: string;
  size: number;
}

/**
 * 传输页:对齐旧工程 TransferActivity。
 * 后端(NanoHTTPD 的 Rust 替代)已内置 /transfer.html、/transfer/upload、/transfer/files,
 * 这里展示局域网访问地址与已上传文件,用户用手机/电脑浏览器扫码或输入地址即可传文件。
 */
export function TransferPage() {
  const [address, setAddress] = useState('');
  const [running, setRunning] = useState(false);
  const [files, setFiles] = useState<TransferFile[]>([]);

  const refresh = () => {
    setAddress(nativeCore.getTransferAddress());
    setRunning(nativeCore.isTransferServerRunning());
    setFiles(nativeCore.getTransferFiles());
  };

  useEffect(() => {
    refresh();
  }, []);

  const remove = (name: string) => {
    if (nativeCore.deleteTransferFile(name)) {
      nativeCore.showToast('已删除');
      refresh();
    } else {
      nativeCore.showToast('删除失败');
    }
  };

  const fmtSize = (size: number) => {
    if (size < 1024) return `${size} B`;
    if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
    return `${(size / 1024 / 1024).toFixed(1)} MB`;
  };

  return (
    <view className="page transfer-page">
      <text className="page-title">传输</text>
      <text className="settings-subtitle">用手机或电脑浏览器访问下方地址，上传文件到本机</text>

      <view className="transfer-address">
        <text className="transfer-address__label">访问地址</text>
        <text className="transfer-address__url">{address || '未获取到地址'}</text>
        <view className="address-actions">
          <TvFocusable className="pill" onTap={() => nativeCore.showTransferQr()}>
            <text className="pill__text">扫码传输</text>
          </TvFocusable>
          <TvFocusable className="pill" onTap={() => {
            nativeCore.copyText(address);
            nativeCore.showToast('地址已复制');
          }}>
            <text className="pill__text">复制地址</text>
          </TvFocusable>
        </view>
      </view>

      {!running ? (
        <text className="empty-hint">本地服务未启动，传输功能不可用。请检查应用是否具有网络权限。</text>
      ) : null}

      <view className="transfer-head">
        <text className="detail-section-title">已上传文件（{files.length}）</text>
        <TvFocusable className="pill" onTap={refresh}>
          <text className="pill__text">刷新</text>
        </TvFocusable>
      </view>

      <view className="transfer-files">
        {files.map((f) => (
          <view className="transfer-file" key={f.name}>
            <text className="transfer-file__name">{f.name}</text>
            <text className="transfer-file__size">{fmtSize(f.size)}</text>
            <TvFocusable className="pill" onTap={() => remove(f.name)}>
              <text className="pill__text">删除</text>
            </TvFocusable>
          </view>
        ))}
        {files.length === 0 ? (
          <text className="empty-hint">暂无文件。浏览器打开上面的地址即可上传。</text>
        ) : null}
      </view>
    </view>
  );
}
