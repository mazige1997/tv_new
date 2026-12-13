import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';

/**
 * 推送页:对齐旧工程 PushActivity。
 * 手机/电脑浏览器访问 {前缀}{编码后的视频URL},本地服务收到后拉起播放器播放。
 */
export function PushPage() {
  const [prefix, setPrefix] = useState('');
  const [running, setRunning] = useState(false);

  useEffect(() => {
    setPrefix(nativeCore.getPushAddressPrefix());
    setRunning(nativeCore.isTransferServerRunning());
  }, []);

  return (
    <view className="page push-page">
      <text className="page-title">推送</text>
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
  );
}
