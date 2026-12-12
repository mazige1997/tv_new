import { useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import type { AppConfig } from '../types.js';

interface SettingsPageProps {
  config: AppConfig;
  onSaved: (config: AppConfig) => void;
}

export function SettingsPage(props: SettingsPageProps) {
  const [draft, setDraft] = useState<AppConfig>(props.config);
  const [saved, setSaved] = useState(false);

  const patch = (key: keyof AppConfig, value: string) => {
    setSaved(false);
    setDraft((prev) => ({ ...prev, [key]: value }));
  };

  const save = () => {
    setSaved(nativeCore.saveConfig(draft));
    props.onSaved(draft);
  };

  return (
    <view className="page settings-page">
      <text className="page-title">设置</text>

      <view className="setting-row">
        <text className="setting-label">API 地址</text>
        <input
          className="setting-input"
          default-value={draft.apiUrl ?? ''}
          placeholder="http://..."
          bindinput={(e: any) => patch('apiUrl', e.detail?.value ?? '')}
        />
      </view>
      <view className="setting-row">
        <text className="setting-label">直播源</text>
        <input
          className="setting-input"
          default-value={draft.liveUrl ?? ''}
          placeholder="http://.../live.txt"
          bindinput={(e: any) => patch('liveUrl', e.detail?.value ?? '')}
        />
      </view>
      <view className="setting-row">
        <text className="setting-label">主题</text>
        <TvFocusable className="pill" onTap={() => patch('theme', 'system')}>
          <text className="pill__text">跟随系统</text>
        </TvFocusable>
        <TvFocusable className="pill" onTap={() => patch('theme', 'light')}>
          <text className="pill__text">浅色</text>
        </TvFocusable>
        <TvFocusable className="pill" onTap={() => patch('theme', 'dark')}>
          <text className="pill__text">深色</text>
        </TvFocusable>
        <text className="setting-value">{draft.theme ?? 'system'}</text>
      </view>

      <TvFocusable className="save-button" onTap={save}>
        <text className="save-button__text">保存配置</text>
      </TvFocusable>
      {saved ? <text className="save-hint">已保存</text> : null}
      <text className="rust-hint">
        Rust 核心:{nativeCore.rustAvailable() ? '已加载' : '未加载(使用 Java 兜底)'}
      </text>
    </view>
  );
}
