import { useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { DEFAULT_LIVE_URL } from '../types.js';
import type { AppConfig, SiteInfo } from '../types.js';

type Theme = NonNullable<AppConfig['theme']>;
type HomeRec = NonNullable<AppConfig['homeRec']>;
type Sheet =
  | 'api'
  | 'history'
  | 'site'
  | 'live'
  | 'player'
  | 'theme'
  | 'homeRec'
  | 'scale'
  | 'about'
  | null;

interface SettingsPageProps {
  config: AppConfig;
  sites: SiteInfo[];
  currentSite: string;
  onSwitchSite: (key: string) => void;
  onSaved: (config: AppConfig) => void;
}

const SCALE_LABELS = ['默认', '16:9', '4:3', '填充', '原始', '裁剪'];
const THEME_OPTIONS: Array<{ label: string; value: Theme }> = [
  { label: '跟随系统(深色)', value: 'system' },
  { label: '浅色', value: 'light' },
  { label: '深色', value: 'dark' },
];
const HOME_REC_OPTIONS: Array<{ label: string; value: HomeRec }> = [
  { label: '站点推荐', value: 'site' },
  { label: '观看历史', value: 'history' },
  { label: '演示内容', value: 'demo' },
];
const PLAYER_OPTIONS: Array<{ label: string; value: 1 | 2 }> = [
  { label: 'EXO播放器', value: 2 },
  { label: 'IJK播放器', value: 1 },
];

interface SettingRowProps {
  label: string;
  value?: string;
  onTap: () => void;
}

function SettingRow(props: SettingRowProps) {
  return (
    <TvFocusable className="setting-row" onTap={props.onTap}>
      <text className="setting-label">{props.label}</text>
      <text className="setting-value">{props.value ?? ''}</text>
    </TvFocusable>
  );
}

export function SettingsPage(props: SettingsPageProps) {
  const [draft, setDraft] = useState<AppConfig>(props.config);
  const [apiDraft, setApiDraft] = useState<string>(props.config.apiUrl ?? '');
  const [liveDraft, setLiveDraft] = useState<string>(props.config.liveUrl ?? DEFAULT_LIVE_URL);
  const [savedHint, setSavedHint] = useState('');
  const [advanced, setAdvanced] = useState(false);
  const [sheet, setSheet] = useState<string | null>(null);

  const persist = (next: AppConfig) => {
    const ok = nativeCore.saveConfig(next);
    setDraft(next);
    setSavedHint(ok ? '已保存' : '保存失败');
    props.onSaved(next);
  };

  const patch = (key: keyof AppConfig, value: unknown) => {
    persist({ ...draft, [key]: value } as AppConfig);
  };

  const saveApi = () => {
    const url = apiDraft.trim();
    const history = draft.apiHistory ?? [];
    const nextHistory = url && !history.includes(url) ? [url, ...history].slice(0, 12) : history;
    persist({ ...draft, apiUrl: url, apiHistory: nextHistory });
    setSheet(null);
  };

  const saveLive = () => {
    persist({ ...draft, liveUrl: liveDraft.trim() });
    setSheet(null);
  };

  const chooseHistory = (url: string) => {
    setApiDraft(url);
    persist({ ...draft, apiUrl: url });
    setSheet(null);
  };

  const chooseSite = (key: string) => {
    props.onSwitchSite(key);
    setSheet(null);
  };

  const playerLabel = draft.player === 1 ? 'IJK播放器' : 'EXO播放器';
  const themeLabel = draft.theme === 'light' ? '浅色' : draft.theme === 'dark' ? '深色' : '跟随系统';
  const homeRecLabel =
    draft.homeRec === 'history' ? '观看历史' : draft.homeRec === 'demo' ? '演示内容' : '站点推荐';
  const scaleLabel = SCALE_LABELS[draft.scale ?? 0] ?? '默认';

  return (
    <view className="page settings-page">
      <text className="page-title">设置</text>
      <text className="settings-subtitle">点击任意项即可修改,修改后自动保存</text>

      <text className="settings-group-title">配置</text>
      <SettingRow label="配置地址" value={draft.apiUrl || '未设置'} onTap={() => setSheet('api')} />
      <SettingRow label="配置历史" value={`${(draft.apiHistory ?? []).length} 条`} onTap={() => setSheet('history')} />
      <SettingRow label="首页站源" value={props.sites.find((s) => s.key === props.currentSite)?.name || '未选择'} onTap={() => setSheet('site')} />
      <SettingRow label="直播源" value={draft.liveUrl || DEFAULT_LIVE_URL} onTap={() => setSheet('live')} />

      <text className="settings-group-title">播放</text>
      <SettingRow label="播放器" value={playerLabel} onTap={() => setSheet('player')} />
      <SettingRow
        label="自动换线"
        value={draft.autoSwitch === false ? '关闭' : '开启'}
        onTap={() => persist({ ...draft, autoSwitch: draft.autoSwitch === false })}
      />
      <SettingRow label="画面缩放" value={scaleLabel} onTap={() => setSheet('scale')} />

      <text className="settings-group-title">界面与搜索</text>
      <SettingRow label="主题模式" value={themeLabel} onTap={() => setSheet('theme')} />
      <SettingRow label="首页推荐" value={homeRecLabel} onTap={() => setSheet('homeRec')} />
      <SettingRow
        label="聚合搜索"
        value={draft.fastSearch ? '开启' : '关闭'}
        onTap={() => persist({ ...draft, fastSearch: !draft.fastSearch })}
      />

      <text className="settings-group-title">工具</text>
      <SettingRow label="进阶设置" value={advanced ? '收起' : '展开'} onTap={() => setAdvanced(!advanced)} />
      {advanced ? (
        <view className="settings-advanced">
          <SettingRow
            label="调试模式"
            value={draft.debug ? '已打开' : '已关闭'}
            onTap={() => persist({ ...draft, debug: !draft.debug })}
          />
          <SettingRow label="清空缓存" value="应用内缓存" onTap={() => {
            nativeCore.clearAppCache();
            nativeCore.showToast('缓存已清空');
          }} />
          <SettingRow label="清空观看历史" value={`${nativeCore.getHistory().length} 条`} onTap={() => {
            nativeCore.clearHistory();
            nativeCore.showToast('观看历史已清空');
          }} />
          <SettingRow label="检查更新" value="GitHub Releases" onTap={() => {
            nativeCore.openExternalUrl('https://github.com/mazige1997/tv_new/releases');
          }} />
          <SettingRow label="关于" value="New TV Lynx + Rust" onTap={() => setSheet('about')} />
          {draft.debug ? (
            <text className="settings-debug">{`配置:${JSON.stringify(draft)}`}</text>
          ) : null}
        </view>
      ) : null}

      {savedHint ? <text className="save-hint">{savedHint}</text> : null}

      {sheet === 'api' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">配置地址</text>
          <input
            className="setting-input"
            placeholder="http://.../config.json"
            default-value={apiDraft}
            bindinput={(e: any) => setApiDraft(e.detail?.value ?? '')}
          />
          <TvFocusable className="save-button" onTap={saveApi}>
            <text className="save-button__text">保存并重载</text>
          </TvFocusable>
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'live' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">直播源</text>
          <input
            className="setting-input"
            placeholder={DEFAULT_LIVE_URL}
            default-value={liveDraft}
            bindinput={(e: any) => setLiveDraft(e.detail?.value ?? '')}
          />
          <TvFocusable className="save-button" onTap={saveLive}>
            <text className="save-button__text">保存</text>
          </TvFocusable>
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'history' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">配置历史</text>
          {(draft.apiHistory ?? []).map((url) => (
            <SettingRow key={url} label={url} value="使用" onTap={() => chooseHistory(url)} />
          ))}
          {(draft.apiHistory ?? []).length === 0 ? <text className="empty-hint">暂无历史</text> : null}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'site' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">首页站源</text>
          {props.sites.map((site) => (
            <SettingRow
              key={site.key}
              label={site.name}
              value={site.key === props.currentSite ? '当前' : ''}
              onTap={() => chooseSite(site.key)}
            />
          ))}
          {props.sites.length === 0 ? <text className="empty-hint">请先设置配置地址</text> : null}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'player' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">播放器(下次播放生效)</text>
          {PLAYER_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={draft.player === option.value ? '当前' : ''}
              onTap={() => { patch('player', option.value); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'theme' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">主题模式</text>
          {THEME_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={draft.theme === option.value ? '当前' : ''}
              onTap={() => { patch('theme', option.value); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'homeRec' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">首页推荐</text>
          {HOME_REC_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={draft.homeRec === option.value ? '当前' : ''}
              onTap={() => { patch('homeRec', option.value); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'scale' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">画面缩放(下次播放生效)</text>
          {SCALE_LABELS.map((label, index) => (
            <SettingRow
              key={label}
              label={label}
              value={(draft.scale ?? 0) === index ? '当前' : ''}
              onTap={() => { patch('scale', index); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'about' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">关于 New TV</text>
          <text className="settings-sheet__text">{`版本 ${nativeCore.getAppVersion() || '0.1.0-lynx'}`}</text>
          <text className="settings-sheet__text">UI: ReactLynx / 核心: Rust / 播放器: DKPlayer</text>
          <text className="settings-sheet__text">旧版弹幕、壁纸、日志落盘、数据备份、配置定时刷新暂未迁移。</text>
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}
    </view>
  );
}
