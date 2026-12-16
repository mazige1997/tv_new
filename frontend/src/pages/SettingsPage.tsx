import { useEffect, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { DEFAULT_LIVE_URL } from '../types.js';
import type { AppConfig, MediaItem, SiteInfo } from '../types.js';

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
  | 'speed'
  | 'introSkip'
  | 'outroSkip'
  | 'wallpaper'
  | 'ijkCodec'
  | 'renderType'
  | 'doh'
  | 'subtitle'
  | 'epg'
  | 'danmuApi'
  | 'danmuView'
  | 'lineSelect'
  | 'logView'
  | 'backup'
  | 'about'
  | 'unmigrated'
  | null;

interface SettingsPageProps {
  config: AppConfig;
  sites: SiteInfo[];
  currentSite: string;
  onSwitchSite: (key: string) => void;
  onSaved: (config: AppConfig) => void;
  /** 是否为当前页。切走时关闭弹层:Lynx display:none 不清除 absolute text 绘制层,
   *  关掉 sheet 让节点卸载,根治左上角"配置历史"等弹层标题残影。 */
  active?: boolean;
  /** 收藏数量,显示在个人中心快捷入口上。 */
  favoritesCount?: number;
  /** 最近观看条目,用于"继续观看"横滑卡片。 */
  historyItems?: MediaItem[];
  /** 打开收藏/历史子页(由 App 统一导航)。 */
  onOpenSub?: (key: 'favorites' | 'history') => void;
  /** 打开影片详情(继续观看卡片点击)。 */
  onOpenDetail?: (item: MediaItem) => void;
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
const PLAYER_OPTIONS: Array<{ label: string; value: 1 | 2 | 3 | 4 }> = [
  { label: 'EXO播放器', value: 2 },
  { label: 'IJK播放器', value: 1 },
  { label: 'MDK播放器', value: 3 },
  { label: 'MPV播放器', value: 4 },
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
const IJK_CODEC_OPTIONS: Array<{ label: string; value: number }> = [
  { label: '软解码', value: 0 },
  { label: '硬解码', value: 1 },
  { label: '硬解优先', value: 2 },
];
const RENDER_OPTIONS: Array<{ label: string; value: number }> = [
  { label: 'TextureView', value: 0 },
  { label: 'SurfaceView', value: 1 },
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
      <text className="setting-label" text-maxline="1">{props.label}</text>
      <text className="setting-value" text-maxline="1">{props.value ?? ''}</text>
    </TvFocusable>
  );
}

/** Unicode 字形视觉尺寸差异极大(✕满格 / ≋矮 / ◷小),统一 font-size 会参差不齐。
 *  按字形把 glyph 分到大/中/小三档,配 CSS 各档字号 + 统一基线,让图标在圆里视觉等大。 */
const GLYPH_SIZE: Record<string, 'lg' | 'md' | 'sm'> = {
  // 满格/大字:接近 em 方框,需缩小
  '✕': 'lg', '✤': 'lg', '≣': 'lg', '▤': 'lg', '▦': 'lg', '▣': 'lg', '⊞': 'lg',
  '⛶': 'lg', '◫': 'lg', '▭': 'lg',
  // 中等:箭头/方块类
  '⇄': 'md', '⇥': 'md', '⇤': 'md', '⟳': 'md', '◈': 'md', '◷': 'md', '⚙': 'md',
  '▶': 'md', '⊕': 'md', '↥': 'md', '⇩': 'md',
  // 偏小/矮:细线符号,需放大
  '≋': 'sm', '⌕': 'sm', 'ⓘ': 'sm', '◎': 'sm',
};

/** 设置网格单元:彩色圆图标 + 名称 + 当前值,与顶部个人中心宫格同一视觉语言。
 *  用于把设置页所有项统一成网格,消除"上面网格、下面列表"两种排版混用。 */
function SettingGridCell(props: {
  glyph: string;
  color: string;
  label: string;
  value?: string;
  onTap: () => void;
}) {
  const size = GLYPH_SIZE[props.glyph] ?? 'md';
  return (
    <TvFocusable className="me-grid__cell" onTap={props.onTap}>
      <view className={`me-grid__icon me-grid__icon--${props.color}`}>
        <text className={`me-grid__glyph me-grid__glyph--${size}`}>{props.glyph}</text>
      </view>
      <text className="me-grid__label">{props.label}</text>
      <text className="me-grid__value">{props.value ?? ''}</text>
    </TvFocusable>
  );
}

/** 弹窗底部操作区:主操作 + 关闭等宽并排、同款按钮,消除"蓝通栏+灰行"的突兀落差。 */
function SheetActions(props: {
  primaryLabel?: string;
  onPrimary?: () => void;
  onClose: () => void;
}) {
  return (
    <view className="sheet-actions">
      {props.onPrimary ? (
        <TvFocusable className="sheet-action sheet-action--primary" onTap={props.onPrimary}>
          <text className="sheet-action__text sheet-action__text--primary">{props.primaryLabel ?? '保存'}</text>
        </TvFocusable>
      ) : null}
      <TvFocusable className="sheet-action sheet-action--close" onTap={props.onClose}>
        <text className="sheet-action__text sheet-action__text--close">关闭</text>
      </TvFocusable>
    </view>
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
  // 继续观看默认收起:只显示网格入口,点击才展开历史横滑。
  const [continueOpen, setContinueOpen] = useState(false);
  const [sheet, setSheet] = useState<Sheet>(null);
  const [sheetText, setSheetText] = useState('');
  const [importDraft, setImportDraft] = useState('');
  const [danmuApiDraft, setDanmuApiDraft] = useState(props.config.danmuApi ?? '');
  const [epgDraft, setEpgDraft] = useState(props.config.epgUrl ?? '');

  // 原生/遥控接口改了 homeSite 时同步草稿，避免下一次保存把旧站源写回去。
  useEffect(() => {
    setDraft((prev) => (
      prev.homeSite === props.config.homeSite ? prev : { ...prev, homeSite: props.config.homeSite }
    ));
  }, [props.config.homeSite]);

  // 切走设置页即关闭任何弹层。Lynx 4.2 的 display:none 只归零布局、不清 absolute text
  // 绘制层,弹层标题会残留在下一页左上角(实测"配置历史")。卸载节点最彻底。
  useEffect(() => {
    if (props.active === false) setSheet(null);
  }, [props.active]);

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
    // App 会落盘 homeSite；这里同步本地 draft，避免下一次设置保存覆盖它。
    setDraft((prev) => ({ ...prev, homeSite: key }));
    setSheet(null);
  };

  const playerLabel = PLAYER_OPTIONS.find((o) => o.value === draft.player)?.label ?? 'EXO播放器';
  const themeLabel = draft.theme === 'light' ? '浅色' : draft.theme === 'dark' ? '深色' : '跟随系统';
  const homeRecLabel = draft.homeRec === 'history' ? '观看历史' : '站点推荐';
  const scaleLabel = SCALE_LABELS[draft.scale ?? 0] ?? '默认';
  const refreshLabel = REFRESH_OPTIONS.find((o) => o.value === (draft.configRefreshMode ?? 2))?.label ?? '定时更新';
  const historyNumLabel = HISTORY_NUM_OPTIONS.find((o) => o.value === (draft.historyNum ?? 0))?.label ?? '不限制';
  const ijkCodecLabel = IJK_CODEC_OPTIONS.find((o) => o.value === (draft.ijkCodec ?? 1))?.label ?? '硬解码';
  const renderLabel = RENDER_OPTIONS.find((o) => o.value === (draft.renderType ?? 0))?.label ?? 'TextureView';
  // -1/未设置为默认壁纸(方案0),与 App.tsx 的 wallpaperClass 计算一致。
  const wallpaperLabel = (draft.wallpaper ?? 0) < 0 ? '默认' : `方案${draft.wallpaper! % 6}`;
  const dohProviders = nativeCore.getDohProviders();
  const dohLabel = dohProviders.find((p) => p.url === (draft.dohUrl ?? ''))?.name
    ?? (draft.dohUrl ? '自定义' : '系统DNS');

  return (
    <view className="page settings-page">
      {/* 弹出面板浮层:始终置于个人中心内容之前,打开时覆盖(absolute) */}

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
          <SheetActions primaryLabel="保存并重载" onPrimary={saveApi} onClose={() => setSheet(null)} />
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
          <SheetActions primaryLabel="保存" onPrimary={saveLive} onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'history' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">配置历史</text>
          {(draft.apiHistory ?? []).map((url) => (
            <SettingRow key={url} label={url} value="使用" onTap={() => chooseHistory(url)} />
          ))}
          {(draft.apiHistory ?? []).length === 0 ? <text className="empty-hint">暂无历史</text> : null}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'site' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">首页站源</text>
          {/* Lynx list: 动态站点可长可短，用稳定 item-key + 固定行高获得可回收滚动列表。 */}
          <list className="settings-sheet__list" scroll-y="true">
            {props.sites.map((site) => (
              <list-item
                key={site.key}
                item-key={site.key}
                className="settings-sheet__list-item"
              >
                <SettingRow
                  label={site.name}
                  value={site.key === props.currentSite ? '当前' : ''}
                  onTap={() => chooseSite(site.key)}
                />
              </list-item>
            ))}
          </list>
          {props.sites.length === 0 ? <text className="empty-hint">请先设置配置地址</text> : null}
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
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
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'searchView' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">搜索展示</text>
          <SettingRow label="文字列表" value={!draft.searchThumb ? '当前' : ''} onTap={() => { patch('searchThumb', false); setSheet(null); }} />
          <SettingRow label="缩略图" value={draft.searchThumb ? '当前' : ''} onTap={() => { patch('searchThumb', true); setSheet(null); }} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'speed' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">播放倍速</text>
          {[0.5, 0.75, 1, 1.25, 1.5, 2, 3].map((s) => (
            <SettingRow key={s} label={`${s.toFixed(2)}x`} value={(draft.speed ?? 1) === s ? '当前' : ''}
              onTap={() => { patch('speed', s); setSheet(null); }} />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'introSkip' || sheet === 'outroSkip' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">{sheet === 'introSkip' ? '片头跳过秒数' : '片尾跳过秒数'}</text>
          {[0, 10, 30, 60, 90].map((sec) => (
            <SettingRow key={sec} label={sec === 0 ? '关闭' : `${sec} 秒`}
              value={(sheet === 'introSkip' ? (draft.introSkip ?? 0) : (draft.outroSkip ?? 0)) === sec ? '当前' : ''}
              onTap={() => { patch(sheet === 'introSkip' ? 'introSkip' : 'outroSkip', sec); setSheet(null); }} />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'wallpaper' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">首页壁纸</text>
          <SettingRow label="恢复默认" value={wallpaperLabel === '默认' ? '当前' : ''}
            onTap={() => { patch('wallpaper', -1); setSheet(null); }} />
          {[0, 1, 2, 3, 4, 5].map((w) => (
            <SettingRow key={w} label={`方案 ${w}`} value={wallpaperLabel === `方案${w}` ? '当前' : ''}
              onTap={() => { patch('wallpaper', w); setSheet(null); }} />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'logView' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">诊断日志(末 16KB)</text>
          <text className="settings-sheet__log">{sheetText}</text>
          <SettingRow label="复制日志" value="" onTap={() => nativeCore.copyText(sheetText)} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'backup' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">数据备份 / 恢复</text>
          <text className="settings-sheet__text">备份文本(可复制保存):</text>
          <text className="settings-sheet__log">{sheetText}</text>
          <SettingRow label="复制备份" value="" onTap={() => nativeCore.copyText(sheetText)} />
          <text className="settings-sheet__text">粘贴备份文本后点"恢复":</text>
          <input
            className="setting-input"
            placeholder="在此粘贴备份 JSON"
            default-value={importDraft}
            bindinput={(e: any) => setImportDraft(e.detail?.value ?? '')}
          />
          <SettingRow label="恢复数据" value="" onTap={() => {
            const ok = nativeCore.importData(importDraft);
            nativeCore.showToast(ok ? '恢复成功' : '恢复失败');
            if (ok) setSheet(null);
          }} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'ijkCodec' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">IJK 解码方式(下次播放生效)</text>
          {IJK_CODEC_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={(draft.ijkCodec ?? 1) === option.value ? '当前' : ''}
              onTap={() => { patch('ijkCodec', option.value); setSheet(null); }}
            />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'renderType' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">渲染方式(下次播放生效)</text>
          {RENDER_OPTIONS.map((option) => (
            <SettingRow
              key={option.value}
              label={option.label}
              value={(draft.renderType ?? 0) === option.value ? '当前' : ''}
              onTap={() => { patch('renderType', option.value); setSheet(null); }}
            />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'doh' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">安全 DNS(DoH)</text>
          {dohProviders.map((provider) => (
            <SettingRow
              key={provider.name}
              label={provider.name}
              value={provider.url === (draft.dohUrl ?? '') ? '当前' : ''}
              onTap={() => {
                nativeCore.setDohUrl(provider.url);
                patch('dohUrl', provider.url);
                nativeCore.showToast(provider.url ? `已切换:${provider.name}` : '已恢复系统 DNS');
                setSheet(null);
              }}
            />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'lineSelect' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">线路选择(切换订阅配置)</text>
          {(draft.apiHistory ?? []).map((url) => (
            <SettingRow
              key={url}
              label={url}
              value={url === draft.apiUrl ? '当前' : '切换'}
              onTap={() => chooseHistory(url)}
            />
          ))}
          {(draft.apiHistory ?? []).length === 0 ? (
            <text className="empty-hint">请先在"配置地址"里保存多个订阅地址</text>
          ) : null}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'subtitle' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">内置字幕</text>
          <SettingRow label="开启" value={draft.subtitle !== false ? '当前' : ''} onTap={() => { patch('subtitle', true); setSheet(null); }} />
          <SettingRow label="关闭" value={draft.subtitle === false ? '当前' : ''} onTap={() => { patch('subtitle', false); setSheet(null); }} />
        </view>
      ) : null}

      {sheet === 'epg' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">EPG 节目单接口</text>
          <text className="settings-sheet__text">支持 {"{name}/{date}"} 占位、.xml 直链或 {"?ch=&date="} 拼接。</text>
          <input
            className="setting-input"
            placeholder="留空=不显示节目单"
            default-value={epgDraft}
            bindinput={(e: any) => setEpgDraft(e?.detail?.value ?? '')}
          />
          <SettingRow label="保存并关闭节目单" value={epgDraft ? '' : '当前'} onTap={() => {
            patch('epgUrl', ''); setEpgDraft(''); setSheet(null);
          }} />
          <SettingRow label="保存" value="" onTap={() => {
            patch('epgUrl', epgDraft.trim()); setSheet(null);
          }} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'danmuApi' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">弹幕接口地址</text>
          <text className="settings-sheet__text">留空使用内置弹幕搜索接口；支持 {"{name}/{episode}"} 占位或 /danmaku 搜索接口。</text>
          <input
            className="setting-input"
            placeholder="留空=内置接口"
            default-value={danmuApiDraft}
            bindinput={(e: any) => setDanmuApiDraft(e?.detail?.value ?? '')}
          />
          <SettingRow label="保存并使用内置接口" value={danmuApiDraft ? '' : '当前'} onTap={() => {
            patch('danmuApi', ''); setDanmuApiDraft(''); setSheet(null);
          }} />
          <SettingRow label="保存" value="" onTap={() => {
            patch('danmuApi', danmuApiDraft.trim()); setSheet(null);
          }} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'danmuView' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">弹幕外观</text>
          <text className="settings-sheet__text">透明度</text>
          {[60, 80, 100].map((v) => (
            <SettingRow key={`a${v}`} label={`${v}%`} value={(draft.danmuAlpha ?? 100) === v ? '当前' : ''}
              onTap={() => { patch('danmuAlpha', v); setSheet(null); }} />
          ))}
          <text className="settings-sheet__text">字号</text>
          {[80, 100, 130].map((v) => (
            <SettingRow key={`s${v}`} label={`${v}%`} value={(draft.danmuSize ?? 100) === v ? '当前' : ''}
              onTap={() => { patch('danmuSize', v); setSheet(null); }} />
          ))}
          <text className="settings-sheet__text">速度</text>
          {[80, 100, 130].map((v) => (
            <SettingRow key={`p${v}`} label={`${v}%`} value={(draft.danmuSpeed ?? 100) === v ? '当前' : ''}
              onTap={() => { patch('danmuSpeed', v); setSheet(null); }} />
          ))}
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'about' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">关于 New TV</text>
          <text className="settings-sheet__text">{`版本 ${nativeCore.getAppVersion() || '0.1.0-lynx'}`}</text>
          <text className="settings-sheet__text">UI: ReactLynx / 核心: Rust / 播放器: DKPlayer</text>
          <SettingRow label="未迁移功能清单" value="查看" onTap={() => setSheet('unmigrated')} />
          <SettingRow label="检查更新" value="GitHub Releases" onTap={() => nativeCore.openExternalUrl('https://github.com/mazige1997/tv_new/releases')} />
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}

      {sheet === 'unmigrated' ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">功能迁移状态</text>
          <text className="settings-sheet__text">原"未迁移"6 项现已全部落地(轻量实现,不引入重量级依赖):</text>
          <text className="settings-sheet__text">· 弹幕渲染/搜索:Rust 解析 + 自绘弹幕层(替代 DanmakuFlameMaster)</text>
          <text className="settings-sheet__text">· 视频嗅探:系统 WebView 拦截(替代 XWalk)</text>
          <text className="settings-sheet__text">· 直播 EPG:XMLTV/JSON 解析 + 直播页节目展示</text>
          <text className="settings-sheet__text">· 频道密码锁:分组 `名_密码` 校验</text>
          <text className="settings-sheet__text">· 外挂字幕:SRT/ASS/VTT 解析 + 自绘字幕层</text>
          <text className="settings-sheet__text">· 重置壁纸为默认方案</text>
          <text className="settings-sheet__text">更早已迁移:倍速/屏显/锁屏/片头片尾/去广告/日志落盘/数据备份恢复/历史合并/壁纸/搜索展示/首页多行/IJK解码/渲染方式/安全DNS/边下边播/内置字幕/线路选择。</text>
          <SheetActions onClose={() => setSheet(null)} />
        </view>
      ) : null}


      {/* ============ 个人中心(对齐优酷"我的"页) ============
          顶部四个圆形快捷入口 + 继续观看横滑 + 功能宫格,把零散设置项
          收拢为高频可见的入口;完整设置项仍在下方分组保留,功能不丢。 */}
      <view className="me-center">
        {/* 顶部四个圆形快捷入口 */}
        <view className="me-quick">
          <TvFocusable className="me-quick__item" onTap={() => props.onOpenSub?.('history')}>
            <view className="me-quick__icon me-quick__icon--history"><text className="me-quick__glyph">◷</text></view>
            <text className="me-quick__label">历史记录</text>
          </TvFocusable>
          <TvFocusable className="me-quick__item" onTap={() => props.onOpenSub?.('favorites')}>
            <view className="me-quick__icon me-quick__icon--fav"><text className="me-quick__glyph">☆</text></view>
            <text className="me-quick__label">我的收藏</text>
          </TvFocusable>
          <TvFocusable className="me-quick__item" onTap={() => setSheet('site')}>
            <view className="me-quick__icon me-quick__icon--site"><text className="me-quick__glyph">▤</text></view>
            <text className="me-quick__label">首页站源</text>
          </TvFocusable>
          <TvFocusable className="me-quick__item" onTap={() => setSheet('api')}>
            <view className="me-quick__icon me-quick__icon--api"><text className="me-quick__glyph">⚙</text></view>
            <text className="me-quick__label">配置地址</text>
          </TvFocusable>
        </view>

        {/* 继续观看:默认收起(宫格里一个入口),点击才展开横滑历史卡片 */}
        {continueOpen && (props.historyItems ?? []).length > 0 ? (
          <view className="me-continue">
            <view className="me-continue__head">
              <text className="me-continue__title">继续观看</text>
              <TvFocusable className="me-continue__more" onTap={() => setContinueOpen(false)}>
                <text className="me-continue__more-text">收起 ▴</text>
              </TvFocusable>
            </view>
            <scroll-view className="me-continue__list" scroll-x="true">
              {(props.historyItems ?? []).slice(0, 12).map((item, i) => (
                <TvFocusable key={`${item.siteKey}:${item.id}:${i}`} className="me-continue__card" onTap={() => props.onOpenDetail?.(item)}>
                  <image src={nativeCore.imageUrl(item.poster)} className="me-continue__poster" mode="aspectFill" />
                  <text className="me-continue__name" text-maxline="1">{item.title}</text>
                  <text className="me-continue__ep" text-maxline="1">{item.remarks ?? item.year ?? ''}</text>
                </TvFocusable>
              ))}
            </scroll-view>
            <TvFocusable className="me-continue__all" onTap={() => props.onOpenSub?.('history')}>
              <text className="me-continue__all-text">查看全部历史 ›</text>
            </TvFocusable>
          </view>
        ) : null}

        {/* 功能宫格:3 列高频入口,点击打开对应设置弹层或子页 */}
        <view className="me-grid">
          {/* 继续观看入口:收起态显示,点击展开;有历史才显示 */}
          {!continueOpen && (props.historyItems ?? []).length > 0 ? (
            <TvFocusable className="me-grid__cell" onTap={() => setContinueOpen(true)}>
              <view className="me-grid__icon me-grid__icon--history"><text className="me-grid__glyph">◉</text></view>
              <text className="me-grid__label">继续观看</text>
              <text className="me-grid__value">{props.historyItems!.length} 部</text>
            </TvFocusable>
          ) : null}
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('player')}>
            <view className="me-grid__icon me-grid__icon--player"><text className="me-grid__glyph">▶</text></view>
            <text className="me-grid__label">播放器</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('theme')}>
            <view className="me-grid__icon me-grid__icon--theme"><text className="me-grid__glyph">◐</text></view>
            <text className="me-grid__label">主题</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('wallpaper')}>
            <view className="me-grid__icon me-grid__icon--wallpaper"><text className="me-grid__glyph">▧</text></view>
            <text className="me-grid__label">壁纸</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('speed')}>
            <view className="me-grid__icon me-grid__icon--speed"><text className="me-grid__glyph">»</text></view>
            <text className="me-grid__label">倍速</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('danmuApi')}>
            <view className="me-grid__icon me-grid__icon--danmu"><text className="me-grid__glyph">≋</text></view>
            <text className="me-grid__label">弹幕</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('epg')}>
            <view className="me-grid__icon me-grid__icon--epg"><text className="me-grid__glyph">▤</text></view>
            <text className="me-grid__label">节目单</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => {
            setSheetText(nativeCore.exportData());
            setSheet('backup');
          }}>
            <view className="me-grid__icon me-grid__icon--backup"><text className="me-grid__glyph">⇄</text></view>
            <text className="me-grid__label">备份恢复</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => {
            setSheetText(nativeCore.getLogContent() || '（暂无日志内容）');
            setSheet('logView');
          }}>
            <view className="me-grid__icon me-grid__icon--log"><text className="me-grid__glyph">☰</text></view>
            <text className="me-grid__label">诊断日志</text>
          </TvFocusable>
          <TvFocusable className="me-grid__cell" onTap={() => setSheet('about')}>
            <view className="me-grid__icon me-grid__icon--about"><text className="me-grid__glyph">ⓘ</text></view>
            <text className="me-grid__label">关于</text>
          </TvFocusable>
        </view>
      </view>

      {/* ============ 普通设置:全部统一为网格,与个人中心宫格同一形态 ============
          每一项图标+名称+当前值,点击即改/进弹层;不再混用横排列表行。
          外面统一包一层容器,让所有分组网格连成一整块卡片、无组间缝隙。 */}
      <view className="settings-grids">
      <text className="settings-group-title">配置</text>
      <view className="me-grid">
        <SettingGridCell glyph="◷" color="history" label="配置历史"
          value={`${(draft.apiHistory ?? []).length} 条`} onTap={() => setSheet('history')} />
        <SettingGridCell glyph="≋" color="live" label="直播源"
          value={draft.liveUrl ? '已设置' : '默认'} onTap={() => setSheet('live')} />
      </view>

      <text className="settings-group-title">播放</text>
      <view className="me-grid">
        <SettingGridCell glyph="✕" color="ad" label="去广告"
          value={draft.purify === true ? '开启' : '关闭'} onTap={() => patch('purify', draft.purify !== true)} />
        <SettingGridCell glyph="⇄" color="line" label="自动换线"
          value={draft.autoSwitch !== false ? '开启' : '关闭'} onTap={() => persist({ ...draft, autoSwitch: draft.autoSwitch === false })} />
        <SettingGridCell glyph="▣" color="screen" label="屏显"
          value={draft.screenDisplay === true ? '开启' : '关闭'} onTap={() => patch('screenDisplay', draft.screenDisplay !== true)} />
        <SettingGridCell glyph="⇥" color="intro" label="片头跳过"
          value={draft.introSkip ? `${draft.introSkip}s` : '关闭'} onTap={() => setSheet('introSkip')} />
        <SettingGridCell glyph="⇤" color="outro" label="片尾跳过"
          value={draft.outroSkip ? `${draft.outroSkip}s` : '关闭'} onTap={() => setSheet('outroSkip')} />
      </view>

      <text className="settings-group-title">界面与弹幕</text>
      <view className="me-grid">
        <SettingGridCell glyph="◈" color="theme" label="首页推荐"
          value={homeRecLabel} onTap={() => setSheet('homeRec')} />
        <SettingGridCell glyph="▦" color="grid" label="首页多行"
          value={draft.homeMultiRow === true ? '开启' : '关闭'} onTap={() => patch('homeMultiRow', draft.homeMultiRow !== true)} />
        <SettingGridCell glyph="✤" color="danmu" label="弹幕开关"
          value={draft.danmuOpen === true ? '开启' : '关闭'} onTap={() => patch('danmuOpen', draft.danmuOpen !== true)} />
      </view>

      <text className="settings-group-title">更多</text>
      <view className="me-grid">
        <SettingGridCell glyph="⚙" color="api" label="进阶设置"
          value={advanced ? '收起' : '展开'} onTap={() => setAdvanced(!advanced)} />
      </view>

      {/* ============ 进阶设置:同样统一为网格 ============ */}
      {advanced ? (
        <view className="settings-advanced">
          <text className="settings-group-title">配置进阶</text>
          <view className="me-grid">
            <SettingGridCell glyph="⚙" color="api" label="调试模式"
              value={draft.debug ? '已打开' : '已关闭'} onTap={() => patch('debug', !draft.debug)} />
            <SettingGridCell glyph="⟳" color="refresh" label="配置刷新"
              value={refreshLabel} onTap={() => setSheet('refresh')} />
            {draft.configRefreshMode === 2 ? (
              <SettingGridCell glyph="◷" color="history" label="刷新间隔"
                value={`${draft.configRefreshHours ?? 12} 小时`} onTap={() => setSheet('refreshHours')} />
            ) : null}
            <SettingGridCell glyph="▶" color="live" label="进入直播"
              value={draft.defaultLive === true ? '开启' : '关闭'} onTap={() => patch('defaultLive', draft.defaultLive !== true)} />
            <SettingGridCell glyph="≣" color="line" label="线路选择"
              value={`${(draft.apiHistory ?? []).length} 条`} onTap={() => setSheet('lineSelect')} />
          </view>

          <text className="settings-group-title">播放进阶</text>
          <view className="me-grid">
            <SettingGridCell glyph="⛶" color="screen" label="画面缩放"
              value={scaleLabel} onTap={() => setSheet('scale')} />
            <SettingGridCell glyph="▣" color="ijk" label="IJK解码"
              value={ijkCodecLabel} onTap={() => setSheet('ijkCodec')} />
            <SettingGridCell glyph="◫" color="render" label="渲染方式"
              value={renderLabel} onTap={() => setSheet('renderType')} />
            <SettingGridCell glyph="◎" color="dns" label="安全DNS"
              value={dohLabel} onTap={() => setSheet('doh')} />
            <SettingGridCell glyph="▭" color="subtitle" label="内置字幕"
              value={draft.subtitle !== false ? '开启' : '关闭'} onTap={() => patch('subtitle', draft.subtitle === false)} />
          </view>

          <text className="settings-group-title">界面与搜索</text>
          <view className="me-grid">
            <SettingGridCell glyph="▤" color="screen" label="搜索展示"
              value={draft.searchThumb ? '缩略图' : '文字'} onTap={() => setSheet('searchView')} />
            <SettingGridCell glyph="⊕" color="api" label="聚合搜索"
              value={draft.fastSearch !== false ? '开启' : '关闭'} onTap={() => persist({ ...draft, fastSearch: draft.fastSearch === false })} />
            <SettingGridCell glyph="⊞" color="grid" label="历史合并"
              value={draft.historyMerge === true ? '开启' : '关闭'} onTap={() => patch('historyMerge', draft.historyMerge !== true)} />
            <SettingGridCell glyph="◷" color="history" label="历史记录"
              value={historyNumLabel} onTap={() => setSheet('historyNum')} />
            <SettingGridCell glyph="✤" color="danmu" label="弹幕地址"
              value={draft.danmuApi ? '自定义' : '内置'} onTap={() => setSheet('danmuApi')} />
            <SettingGridCell glyph="◈" color="danmu" label="弹幕外观"
              value={`${draft.danmuSize ?? 100}%`} onTap={() => setSheet('danmuView')} />
          </view>

          <text className="settings-group-title">缓存与工具</text>
          <view className="me-grid">
            <SettingGridCell glyph="⇩" color="backup" label="边下边播"
              value={draft.edgeCache === true ? '开启' : '关闭'} onTap={() => patch('edgeCache', draft.edgeCache !== true)} />
            <SettingGridCell glyph="▤" color="log" label="日志落盘"
              value={draft.logDisk !== false ? '开启' : '关闭'} onTap={() => {
                const next = draft.logDisk === false;
                nativeCore.setLogDisk(next);
                patch('logDisk', next);
              }} />
            <SettingGridCell glyph="✕" color="ad" label="清空缓存"
              value="缓存" onTap={() => {
                nativeCore.clearAppCache();
                nativeCore.showToast('缓存已清空');
              }} />
            <SettingGridCell glyph="✕" color="ad" label="清空历史"
              value={`${nativeCore.getHistory().length} 条`} onTap={() => {
                nativeCore.clearHistory();
                nativeCore.showToast('观看历史已清空');
              }} />
            <SettingGridCell glyph="⌕" color="epg" label="视频嗅探"
              value="网页" onTap={() => nativeCore.openSniffer('')} />
            <SettingGridCell glyph="↥" color="backup" label="检查更新"
              value="Releases" onTap={() => nativeCore.openExternalUrl('https://github.com/mazige1997/tv_new/releases')} />
            <SettingGridCell glyph="ⓘ" color="about" label="功能状态"
              value="查看" onTap={() => setSheet('unmigrated')} />
          </view>

          {draft.debug ? (
            <text className="settings-debug">{`配置:${JSON.stringify(draft)}`}</text>
          ) : null}
        </view>
      ) : null}
      </view>

      {savedHint ? <text className="save-hint">{savedHint}</text> : null}
    </view>
  );
}
