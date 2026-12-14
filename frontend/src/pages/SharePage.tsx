import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';

interface TransferFile {
  name: string;
  size: number;
}

type Section = 'push' | 'transfer';

/**
 * 分享页:把原一级入口"推送"与"传输"合并到这里,用分段 Tab 切换。
 * - 推送:浏览器访问 {前缀}+视频URL,本地服务拉起播放。
 * - 传输:浏览器访问局域网地址上传文件,本机展示/删除。
 * 两者逻辑与原生调用保持不变,只是从两个 Tab 收拢为一页两个分段。
 */
export function SharePage(props: { active?: boolean }) {
  const [section, setSection] = useState<Section>('push');

  // 推送状态
  const [prefix, setPrefix] = useState('');
  // 传输状态
  const [address, setAddress] = useState('');
  const [running, setRunning] = useState(false);
  const [files, setFiles] = useState<TransferFile[]>([]);

  const refreshTransfer = () => {
    setAddress(nativeCore.getTransferAddress());
    setRunning(nativeCore.isTransferServerRunning());
    setFiles(nativeCore.getTransferFiles());
  };

  // 进入本页时刷新两端的动态地址(局域网 IP 可能变化)。
  useEffect(() => {
    if (props.active === false) return;
    setPrefix(nativeCore.getPushAddressPrefix());
    refreshTransfer();
  }, [props.active]);

  const remove = (name: string) => {
    if (nativeCore.deleteTransferFile(name)) {
      nativeCore.showToast('已删除');
      refreshTransfer();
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
    <view className="page share-page">
      {/* 分段切换:推送 / 传输 */}
      <view className="share-tabs">
        <TvFocusable
          className={`share-tab ${section === 'push' ? 'share-tab--active' : ''}`}
          onTap={() => setSection('push')}
        >
          <text className="share-tab__text">推送</text>
        </TvFocusable>
        <TvFocusable
          className={`share-tab ${section === 'transfer' ? 'share-tab--active' : ''}`}
          onTap={() => setSection('transfer')}
        >
          <text className="share-tab__text">传输</text>
        </TvFocusable>
      </view>

      {section === 'push' ? (
        <view className="share-panel">
          <text className="settings-subtitle">在手机浏览器打开下方地址并拼接视频链接，即可推送到本机播放</text>
          <view className="transfer-address">
            <text className="transfer-address__label">推送地址前缀</text>
            <text className="transfer-address__url">{prefix || '未获取到地址'}</text>
            <text className="search-hint">用法：{`${prefix}<视频URL>`}（视频URL需 urlencode）</text>
            <view className="address-actions">
              <TvFocusable className="pill" onTap={() => nativeCore.showPushQr()}>
                <text className="pill__text">扫码推送</text>
              </TvFocusable>
              <TvFocusable className="pill" onTap={() => {
                nativeCore.copyText(prefix);
                nativeCore.showToast('前缀已复制');
              }}>
                <text className="pill__text">复制前缀</text>
              </TvFocusable>
            </view>
          </view>
          {!running ? (
            <text className="empty-hint">本地服务未启动，推送功能不可用。</text>
          ) : (
            <text className="search-hint">推送成功后会自动打开播放器。</text>
          )}
        </view>
      ) : (
        <view className="share-panel">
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
            <TvFocusable className="pill" onTap={refreshTransfer}>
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
      )}
    </view>
  );
}
