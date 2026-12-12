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
  | 'refresh'
  | 'refreshHours'
  | 'historyNum'
  | 'searchView'
  | 'about'
  | 'unmigrated'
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
  { label: '跟随系统', value: 'system' },
  { label: '浅色', value: 'light' },
  { label: '深色', value: 'dark' },
];
const HOME_REC_OPTIONS: Array<{ label: string; value: HomeRec }> = [
  { label: '站点推荐', value: 'site' },
  { label: '观看历史', value: 'history' },
];
const PLAYER_OPTIONS: Array<{ label: string; value: 1 | 2 }> = [
  { label: 'EXO播放器', value: 2 },
  { label: 'IJK播放器', value: 1 },
];
const REFRESH_OPTIONS: Array<{ label: string; value: number }> = [
  { label: '仅手动', value: 0 },
  { label: '每次打开', value: 1 },
  { label: '定时更新', value: 2 },
];
const REFRESH_HOURS = [6, 12, 24];
const HISTORY_NUM_OPTIONS: Array<{ label: string; value: number }> = [
  { label: '不限制', value: 0 },
  { label: '100 条', value: 1 },
  { label: '300 条', value: 2 },
];

interface SettingRowProps {
  label: string;
  value?: string;
  onTap: () => void;
  /** 该设置项在当前架构未迁移,置灰并标注 */
  disabled?: boolean;
}

function SettingRow(props: SettingRowProps) {
  return (
    <TvFocusable
      className={props.disabled ? 'setting-row setting-row--disabled' : 'setting-row'}
      onTap={props.disabled ? () => {} : props.onTap}
    >
      <text className="setting-label">{props.label}</text>
      <text className="setting-value">{props.value ?? ''}</text>
    </TvFocusable>
  );
}

/** 布尔开关行:点击即切换并落盘。 */
function SwitchRow(props: {
  label: string;
  on: boolean;
  onTap: () => void;
  disabled?: boolean;
}) {
  return (
    <SettingRow
      label={props.label}
      value={props.disabled ? '未迁移' : props.on ? '开启' : '关闭'}
      onTap={props.onTap}
      disabled={props.disabled}
    />
  );
}

export function SettingsPage(props: SettingsPageProps) {
  const [draft, setDraft] = useState<AppConfig>(props.config);
  const [apiDraft, setApiDraft] = useState<string>(props.config.apiUrl ?? '');
  const [liveDraft, setLiveDraft] = useState<string>(props.config.liveUrl ?? DEFAULT_LIVE_URL);
  const [savedHint, setSavedHint] = useState('');
  const [advanced, setAdvanced] = useState(false);
  const [sheet, setSheet] = useState<Sheet>(null);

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
  const homeRecLabel = draft.homeRec === 'history' ? '观看历史' : '站点推荐';
  const scaleLabel = SCALE_LABELS[draft.scale ?? 0] ?? '默认';
  const refreshLabel = REFRESH_OPTIONS.find((o) => o.value === (draft.configRefreshMode ?? 2))?.label ?? '定时更新';
  const historyNumLabel = HISTORY_NUM_OPTIONS.find((o) => o.value === (draft.historyNum ?? 0))?.label ?? '不限制';

  return (
    <view className="page settings-page">
      <text className="page-title">设置</text>
      <text className="settings-subtitle">点击任意项即可修改,修改后自动保存</text>

      {/* ============ 普通设置 ============ */}
      <text className="settings-group-title">配置</text>
      <SettingRow label="配置地址" value={draft.apiUrl || '未设置'} onTap={() => setSheet('api')} />
      <SettingRow label="配置历史" value={`${(draft.apiHistory ?? []).length} 条`} onTap={() => setSheet('history')} />
      <SettingRow label="首页站源" value={props.sites.find((s) => s.key === props.currentSite)?.name || '未选择'} onTap={() => setSheet('site')} />
      <SettingRow label="直播源" value={draft.liveUrl || DEFAULT_LIVE_URL} onTap={() => setSheet('live')} />

      <text className="settings-group-title">播放</text>
      <SettingRow label="播放器" value={playerLabel} onTap={() => setSheet('player')} />
      <SwitchRow
        label="去广告"
        on={draft.purify === true}
        onTap={() => patch('purify', draft.purify !== true)}
        disabled
      />
      <SwitchRow
        label="自动换线"
        on={draft.autoSwitch !== false}
        onTap={() => persist({ ...draft, autoSwitch: draft.autoSwitch === false })}
      />

      <text className="settings-group-title">界面与弹幕</text>
      <SettingRow label="主题模式" value={themeLabel} onTap={() => setSheet('theme')} />
      <SettingRow label="首页推荐" value={homeRecLabel} onTap={() => setSheet('homeRec')} />
      <SwitchRow
        label="首页多行"
        on={draft.homeMultiRow === true}
        onTap={() => patch('homeMultiRow', draft.homeMultiRow !== true)}
      />
      <SwitchRow
        label="弹幕"
        on={false}
        onTap={() => {}}
        disabled
      />

      <text className="settings-group-title">更多</text>
      <SettingRow label="进阶设置" value="更多选项" onTap={() => setAdvanced(!advanced)} />

      {/* ============ 进阶设置 ============ */}
      {advanced ? (
        <view className="settings-advanced">
          <text className="settings-group-title">配置进阶</text>
          <SettingRow label="调试模式" value={draft.debug ? '已打开' : '已关闭'} onTap={() => patch('debug', !draft.debug)} />
          <SettingRow label="配置刷新" value={refreshLabel} onTap={() => setSheet('refresh')} />
          {draft.configRefreshMode === 2 ? (
            <SettingRow label="刷新间隔" value={`${draft.configRefreshHours ?? 12} 小时`} onTap={() => setSheet('refreshHours')} />
          ) : null}
          <SwitchRow
            label="下次进入直播"
            on={draft.defaultLive === true}
            onTap={() => patch('defaultLive', draft.defaultLive !== true)}
          />
          <SettingRow label="线路选择" value="未迁移" onTap={() => {}} disabled />

          <text className="settings-group-title">播放进阶</text>
          <SettingRow label="画面缩放" value={scaleLabel} onTap={() => setSheet('scale')} />
          <SettingRow label="IJK解码" value="未迁移" onTap={() => {}} disabled />
          <SettingRow label="渲染方式" value="未迁移" onTap={() => {}} disabled />
          <SettingRow label="安全DNS" value="未迁移" onTap={() => {}} disabled />

          <text className="settings-group-title">界面进阶</text>
          <SettingRow label="搜索展示" value={draft.searchThumb ? '缩略图' : '文字列表'} onTap={() => setSheet('searchView')} />
          <SwitchRow
            label="聚合搜索"
            on={draft.fastSearch !== false}
            onTap={() => persist({ ...draft, fastSearch: draft.fastSearch === false })}
          />
          <SwitchRow
            label="历史合并"
            on={draft.historyMerge === true}
            onTap={() => patch('historyMerge', draft.historyMerge !== true)}
            disabled
          />
          <SettingRow label="历史记录" value={historyNumLabel} onTap={() => setSheet('historyNum')} />
          <SettingRow label="换张壁纸" value="未迁移" onTap={() => {}} disabled />

          <text className="settings-group-title">弹幕设置</text>
          <SettingRow label="弹幕地址" value="未迁移" onTap={() => {}} disabled />

          <text className="settings-group-title">缓存与工具</text>
          <SwitchRow label="边下边播" on={false} onTap={() => {}} disabled />
          <SwitchRow label="日志落盘" on={false} onTap={() => {}} disabled />
          <SettingRow label="清空缓存" value="应用内缓存" onTap={() => {
            nativeCore.clearAppCache();
            nativeCore.showToast('缓存已清空');
          }} />
          <SettingRow label="清空观看历史" value={`${nativeCore.getHistory().length} 条`} onTap={() => {
            nativeCore.clearHistory();
            nativeCore.showToast('观看历史已清空');
          }} />
          <SettingRow label="数据备份" value="未迁移" onTap={() => {}} disabled />
          <SettingRow label="检查更新" value="GitHub Releases" onTap={() => {
            nativeCore.openExternalUrl('https://github.com/mazige1997/tv_new/releases');
          }} />
          <SettingRow label="关于" value="New TV Lynx + Rust" onTap={() => setSheet('about')} />
          <SettingRow label="未迁移功能说明" value="查看" onTap={() => setSheet('unmigrated')} />
          {draft.debug ? (
            <text className="settings-debug">{`配置:${JSON.stringify(draft)}`}</text>
          ) : null}
        </view>
      ) : null}

      {savedHint ? <text className="save-hint">{savedHint}</text> : null}

      {/* ============ 弹出面板 ============ */}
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

      {sheet === 'refresh' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">配置刷新策略</text>
          {REFRESH_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={(draft.configRefreshMode ?? 2) === option.value ? '当前' : ''}
              onTap={() => { patch('configRefreshMode', option.value); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'refreshHours' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">定时刷新间隔</text>
          {REFRESH_HOURS.map((h) => (
            <SettingRow
              key={h}
              label={`${h} 小时`}
              value={(draft.configRefreshHours ?? 12) === h ? '当前' : ''}
              onTap={() => { patch('configRefreshHours', h); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'historyNum' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">保留历史记录数量</text>
          {HISTORY_NUM_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={(draft.historyNum ?? 0) === option.value ? '当前' : ''}
              onTap={() => { patch('historyNum', option.value); setSheet(null); }}
            />
          ))}
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'searchView' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">搜索展示</text>
          <SettingRow label="文字列表" value={!draft.searchThumb ? '当前' : ''} onTap={() => { patch('searchThumb', false); setSheet(null); }} />
          <SettingRow label="缩略图" value={draft.searchThumb ? '当前' : ''} onTap={() => { patch('searchThumb', true); setSheet(null); }} />
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'about' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">关于 New TV</text>
          <text className="settings-sheet__text">{`版本 ${nativeCore.getAppVersion() || '0.1.0-lynx'}`}</text>
          <text className="settings-sheet__text">UI: ReactLynx / 核心: Rust / 播放器: DKPlayer</text>
          <SettingRow label="未迁移功能清单" value="查看" onTap={() => setSheet('unmigrated')} />
          <SettingRow label="检查更新" value="GitHub Releases" onTap={() => nativeCore.openExternalUrl('https://github.com/mazige1997/tv_new/releases')} />
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'unmigrated' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">旧项目未迁移功能</text>
          <text className="settings-sheet__text">以下功能新架构暂无底层实现,未放置假开关,避免点击无效:</text>
          <text className="settings-sheet__text">· 弹幕(服务/渲染)、弹幕地址</text>
          <text className="settings-sheet__text">· IJK 解码选择、渲染方式、安全 DNS(DoH)</text>
          <text className="settings-sheet__text">· 线路选择(多线路配置)、配置本地导入</text>
          <text className="settings-sheet__text">· 换张壁纸、重置壁纸</text>
          <text className="settings-sheet__text">· 边下边播(IJK/EXO 缓存)、嗅探 Webview</text>
          <text className="settings-sheet__text">· 日志落盘、数据备份/恢复</text>
          <text className="settings-sheet__text">· 直播 EPG、频道密码、网速/分辨率/时间显示</text>
          <text className="settings-sheet__text">· 字幕、倍速、锁屏、片头片尾、剧集分组</text>
          <SettingRow label="关闭" value="" onTap={() => setSheet(null)} />
        </view>
      ) : null}

      {savedHint ? <text className="save-hint">{savedHint}</text> : null}
    </view>
  );
}
