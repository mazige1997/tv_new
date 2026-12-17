import { useEffect, useRef, useState } from '@lynx-js/react';
import { useLynxGlobalEventListener } from '@lynx-js/react';
import './styles/app.css';

import { nativeCore } from './bridge/nativeCore.js';
import { handleDpadKey, setActiveScope, type DpadDir } from './focus/remoteFocus.js';
import { useAsyncGuard } from './hooks/useAsyncGuard.js';
import { MediaCard } from './components/MediaCard.js';
import { FocusScopeContext, TvFocusable } from './components/TvFocusable.js';
import { DetailPage } from './pages/DetailPage.js';
import { HistoryPage } from './pages/HistoryPage.js';
import { HomePage } from './pages/HomePage.js';
import { LivePage } from './pages/LivePage.js';
import { SearchPage } from './pages/SearchPage.js';
import { SettingsPage } from './pages/SettingsPage.js';
import { SharePage } from './pages/SharePage.js';
import { DEFAULT_LIVE_URL, defaultDeviceProfile, parseJson, parseVodList } from './types.js';
import type { AppConfig, DeviceProfile, MediaItem, SiteInfo } from './types.js';

/**
 * 导航分层(对齐优酷手机版):
 * - 底部常驻主 Tab 只有 4 个:首页 / 直播 / 分享 / 设置。
 * - 搜索、观看历史、我的收藏改为"子页":由首页搜索框、设置页入口进入,
 *   顶部带返回条,返回回到进入前的主 Tab。推送/传输并入"分享"页。
 * 这样底部不再挤 8 个入口,主导航一眼可辨,符合主流视频 App 习惯。
 */
type MainTab = 'home' | 'live' | 'share' | 'settings';
type Tab = MainTab | 'search' | 'history' | 'favorites';

const MAIN_TABS: Array<{ key: MainTab; label: string }> = [
  { key: 'home', label: '首页' },
  { key: 'live', label: '直播' },
  { key: 'share', label: '分享' },
  { key: 'settings', label: '设置' },
];

// 子页标题:顶部返回条显示。
const SUB_TITLES: Partial<Record<Tab, string>> = {
  search: '搜索',
  history: '观看历史',
  favorites: '我的收藏',
};

/** 子页返回目标:记录进入子页前所在的主 Tab。 */
function isMainTab(t: Tab): t is MainTab {
  return t === 'home' || t === 'live' || t === 'share' || t === 'settings';
}

/**
 * 首页站源解析:配置里持久化的 homeSite 优先；站点失效时退回当前会话站点，
 * 再退回第一站。LynxView 启动时不能假设任何页面状态，只能依赖原生持久化配置。
 */
function resolveSiteKey(cfg: AppConfig, sites: SiteInfo[], preferred?: string): string {
  if (cfg.homeSite && sites.some((s) => s.key === cfg.homeSite)) return cfg.homeSite;
  if (preferred && sites.some((s) => s.key === preferred)) return preferred;
  return sites[0]?.key ?? '';
}

export function App() {
  const [tab, setTab] = useState<Tab>('home');
  // 保活页懒挂载:首次进入才挂载,之后保持挂载保活。启动时只建首页,
  // 避免 6 个页面(设置页 890 行)首帧全量建树阻塞布局线程。
  const [visited, setVisited] = useState<Record<string, boolean>>({ home: true });
  // 子页返回目标:进入 search/history/favorites 前所在的主 Tab。
  const [backTab, setBackTab] = useState<MainTab>('home');
  const [detail, setDetail] = useState<MediaItem | null>(null);
  const [detailRaw, setDetailRaw] = useState('');
  const [items, setItems] = useState<MediaItem[]>([]);
  const [historyItems, setHistoryItems] = useState<MediaItem[]>(() => nativeCore.getHistory());
  const [homeRaw, setHomeRaw] = useState('');
  // homeRaw 归属站点:与 homeRaw 一起原子更新,供 HomePage 校验分类来源,
  // 避免切站点瞬间用旧站点的分类 tid 去查新站点(会返回空)。
  const [homeRawSite, setHomeRawSite] = useState('');
  const [favorites, setFavorites] = useState<MediaItem[]>([]);
  const [config, setConfig] = useState<AppConfig>({});
  const [sites, setSites] = useState<SiteInfo[]>([]);
  const [currentSite, setCurrentSite] = useState<string>('');
  const [profile, setProfile] = useState<DeviceProfile>(defaultDeviceProfile());
  // 远程搜索:本地 Web 服务 /action do=search 经原生 sendGlobalEvent 下发。
  // seq 保证同一个词重复下发也能触发(仅靠字符串相等不会更新 state)。
  const [remoteQuery, setRemoteQuery] = useState('');
  const [remoteQuerySeq, setRemoteQuerySeq] = useState(0);

  // 手机/平板旋转、分屏尺寸变化时,原生 onConfigurationChanged 推送最新 profile。
  useLynxGlobalEventListener('deviceProfileChanged', (profileJson: string) => {
    const next = parseJson<Partial<DeviceProfile>>(profileJson, {});
    if (!next.widthDp && !next.heightDp) return;
    const base = defaultDeviceProfile();
    const form = next.form === 'tv' || next.isTv === true ? 'tv' : 'mobile';
    setProfile({
      form,
      isTv: form === 'tv',
      touchscreen: next.touchscreen ?? base.touchscreen,
      widthDp: next.widthDp ?? base.widthDp,
      heightDp: next.heightDp ?? base.heightDp,
      longDp: next.longDp ?? Math.max(next.widthDp ?? base.widthDp, next.heightDp ?? base.heightDp),
      shortDp: next.shortDp ?? Math.min(next.widthDp ?? base.widthDp, next.heightDp ?? base.heightDp),
      density: next.density ?? base.density,
    });
  });

  useLynxGlobalEventListener('remoteSearch', (word: string) => {
    if (!word || !word.trim()) return;
    setRemoteQuery(word.trim());
    setRemoteQuerySeq((n) => n + 1);
    setDetail(null);
    setBackTab(isMainTab(tab) ? tab : backTab);
    setTab('search');
    nudgeRepaint();
  });

  // 安卓系统返回键:原生发 systemBack 事件,前端按层级处理(详情→子页→主Tab→退出)。
  // 只要消费了就通知原生 consumeSystemBack,阻止原生兜底 moveTaskToBack 回桌面。
  useLynxGlobalEventListener('systemBack', () => {
    nativeCore.consumeSystemBack();
    if (detail) {
      nativeCore.hideMiniPlayer();
      setDetail(null);
      nudgeRepaint();
    } else if (!isMainTab(tab)) {
      goBack();
    } else if (tab !== 'home') {
      goMain('home');
    } else {
      nativeCore.exitApp();
    }
  });

  // TV 遥控器 D-pad:原生 MainActivity 捕获方向键/OK键,转发到这里。
  // Lynx 无内置空间导航,由 focus/remoteFocus 管理器按节点位置选焦点,OK 触发点击。
  useLynxGlobalEventListener('dpadKey', (dir: string) => {
    if (dir === 'up' || dir === 'down' || dir === 'left' || dir === 'right' || dir === 'center') {
      handleDpadKey(dir as DpadDir);
    }
  });

  // 切 tab/进详情时切换焦点作用域:隐藏页(display:none 保活)控件不参与遥控导航,
  // 避免 v1 的"焦点落到隐藏页"缺陷(设计文档 §3.3)。scope 命名与页面一一对应。
  const activeScope = detail ? 'detail' : tab;
  useEffect(() => { setActiveScope(activeScope); }, [activeScope]);
  useEffect(() => {
    setVisited((prev) => (prev[tab] ? prev : { ...prev, [tab]: true }));
  }, [tab]);

  // 卸载清理 repaint 防抖 timer(代码审查P1-10)。
  useEffect(() => () => {
    if (repaintTimerRef.current) {
      clearTimeout(repaintTimerRef.current);
      repaintTimerRef.current = null;
    }
  }, []);

  // 应用配置远程变更:apiUrl/homeSite 重载站点,代际守卫丢弃旧一轮迟到结果。
  const configReloadSeqRef = useRef(0);
  useLynxGlobalEventListener('remoteConfigChanged', (key: string, value: string) => {
    if (!key) return;
    const next = nativeCore.getConfig();
    setConfig(next);
    // apiUrl/homeSite 远程变更都要重新解析当前站点。
    // 这里走 Lynx 全局事件，和原生 /action 遥控接口共用一条配置刷新链路。
    if (key === 'apiUrl' || key === 'homeSite') {
      const seq = ++configReloadSeqRef.current;
      const reload = async () => {
        let loaded = nativeCore.getSites();
        if (next.apiUrl && (key === 'apiUrl' || loaded.length === 0)) {
          await nativeCore.loadSitesAsync(next.apiUrl, null).catch(() => 0);
          if (seq !== configReloadSeqRef.current) return;
          loaded = nativeCore.getSites();
        }
        if (seq !== configReloadSeqRef.current) return;
        setSites(loaded);
        const siteKey = resolveSiteKey(next, loaded, currentSite);
        setCurrentSite(siteKey);
        if (siteKey && (key === 'apiUrl' || key === 'homeSite')) applyHome(next, siteKey);
      };
      reload();
    }
  });

  // 首页数据按旧工程"首页推荐"设置切换:站点推荐 / 观看历史。
  // 关键:spider 是懒加载(每个约 1s),首次调 homeContent 时 JS 引擎尚未
  // 装载该站点,会返回空。这里带重试拉取,直到拿到含 class/list 的有效数据。
  // 全程走 Promise 异步桥:网络在原生后台线程执行,JS 线程不阻塞。
  // 首页代际计数:applyHome 每次调用递增。重试链(最多 8 次 × 700ms)期间用户
  // 再切站点时,旧链的迟到响应会覆盖新站点数据——每次回来先校验代际,过期即弃。
  const repaintTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const guard = useAsyncGuard();
  const homeGenRef = useRef(0);
  const applyHome = (cfg: AppConfig, siteKey: string) => {
    const gen = ++homeGenRef.current;
    // 切站点/重载时立即清空旧站点数据,杜绝旧分类残留被拿去查新站点。
    setHomeRaw('');
    setHomeRawSite('');
    setItems([]);
    if (cfg.homeRec === 'history') {
      const hist = nativeCore.getHistory();
      setItems(hist);
      setHistoryItems(hist);
      return;
    }
    if (!siteKey) return;
    const fetch = async (attempt: number) => {
      if (gen !== homeGenRef.current) return;
      const raw = await nativeCore
        .homeContentAsync(siteKey, false)
        .catch(() => '');
      if (gen !== homeGenRef.current) return;
      const parsed = parseVodList(raw);
      const hasClass = /"class"\s*:/.test(raw) && !/"class"\s*:\s*\[\s*\]/.test(raw);
      if ((hasClass || parsed.length > 0) && attempt > 0) {
        setHomeRaw(raw);
        setHomeRawSite(siteKey);
        setItems(parsed);
        return;
      }
      // attempt 0 总是先渲染一次(避免长时间空白),随后用有效数据覆盖。
      if (attempt === 0) {
        setHomeRaw(raw);
        setHomeRawSite(siteKey);
        setItems(parsed);
      }
      if (attempt < 8 && gen === homeGenRef.current) {
        // 受管 timer:卸载/代际失效自动清理,不再裸 setTimeout 泄漏(代码审查P1-5)。
        guard.setTimeout(() => fetch(attempt + 1), 700);
      }
    };
    fetch(0);
  };

  useEffect(() => {
    // 同一 APK 运行时判断形态:TV 保留遥控器焦点布局,手机切换紧凑触控布局。
    setProfile(nativeCore.getDeviceProfile());

    const cfg = nativeCore.getConfig();
    setConfig(cfg);
    // 应用日志落盘开关(默认开),与旧 LOG_DISK 一致。
    nativeCore.setLogDisk(cfg.logDisk !== false);
    // 应用安全 DNS(DoH)配置,空则系统 DNS。
    nativeCore.setDohUrl(cfg.dohUrl ?? '');
    // 对齐旧工程 DEFAULT_LOAD_LIVE:"下次进入直播"开启时默认进直播页。
    if (cfg.defaultLive === true) setTab('live');

    // 启动加载:订阅下载/爬虫初始化走 Promise 异步桥,不阻塞 JS 线程。
    const boot = async () => {
      let loaded = nativeCore.getSites();
      if (loaded.length === 0 && cfg.apiUrl) {
        await nativeCore.loadSitesAsync(cfg.apiUrl, null).catch(() => 0);
        loaded = nativeCore.getSites();
      }
      setSites(loaded);
      // 首页站源来自持久化配置，不再固定第一站；站点从订阅中消失时自动回退第一站。
      const siteKey = resolveSiteKey(cfg, loaded);
      setCurrentSite(siteKey);
      applyHome(cfg, siteKey);
    };
    boot();
    setFavorites(nativeCore.getFavorites());
  }, []);

  // 切换站点:首页推荐按设置决定是否跟随站点。
  // 首页/搜索/设置三个页面都统一走这里,不能只 setCurrentSite:
  // HomePage 的切站点 effect 会清空分类,必须由 applyHome 重新拉 homeContent 回填,
  // 否则从设置页切站点后首页影视分类永久消失。
  const switchSite = (key: string) => {
    // 首页/搜索/设置三处切换都在这里落盘，重启后才能保持用户选择。
    const next = { ...config, homeSite: key };
    nativeCore.saveConfig(next);
    setConfig(next);
    setCurrentSite(key);
    if (config.homeRec !== 'history') applyHome(next, key);
  };

  // 设置页每次修改都会落盘并回调这里;apiUrl 变更时重新加载站点。
  const onConfigSaved = (next: AppConfig) => {
    setConfig(next);
    // 只有配置地址变化才重新拉站点,改播放器/主题/缩放等设置不应触发网络重载。
    const apiChanged = Boolean(next.apiUrl && next.apiUrl !== config.apiUrl);
    if (!apiChanged) {
      // 非网络设置:立即同步站点列表并返回,界面零等待。
      setSites(nativeCore.getSites());
      return;
    }
    // 订阅地址变化:异步重载(下载配置+装载爬虫),期间 UI 立即响应不冻结。
    const seq = ++configReloadSeqRef.current;
    const reload = async () => {
      if (!next.apiUrl) return;
      await nativeCore.loadSitesAsync(next.apiUrl, null).catch(() => 0);
      if (seq !== configReloadSeqRef.current) return;
      const loaded = nativeCore.getSites();
      setSites(loaded);
      // 关键:保持用户当前站点。只有配置地址变化(站点列表重建)或当前站点已不在新列表
      // 时才回退到第一站。否则改播放器等任意设置都会把站点静默重置成 boju(第一站),
      // 而 boju 当前首页/分类数据源为空,表现为"换播放器后首页分类无数据"。
      // homeSite 是持久化的用户选择；apiChanged 后站点列表重建，仍优先恢复它。
      let siteKey = resolveSiteKey(next, loaded, currentSite);
      if (apiChanged && !siteKey) {
        siteKey = loaded[0]?.key ?? '';
      }
      if (siteKey) setCurrentSite(siteKey);
      // 站点真变了或配置地址变了才重拉首页;单纯改播放器不动首页,避免无谓清空+重试。
      if (siteKey && (apiChanged || siteKey !== currentSite)) applyHome(next, siteKey);
    };
    reload();
  };

  // 打开详情:立即切页(用条目自带海报/标题渲染占位),详情数据由 DetailPage
  // 挂载后经 detailContentAsync 后台线程拉取。此前这里同步调 detailContent
  // 阻塞 JS 线程,spider 网络返回前整个界面无响应(实测点海报卡顿数秒)。
  const openDetail = (item: MediaItem) => {
    const siteKey = item.siteKey || currentSite;
    nativeCore.addHistory(item);
    setDetailRaw('');
    setDetail({ ...item, siteKey, siteName: item.siteName });
    nudgeRepaint();
  };

  // ---- 分层导航 ----
  // 切换底部主 Tab:关闭详情、清掉子页态;进入收藏/历史时顺带补数据。
  const goMain = (key: MainTab) => {
    setDetail(null);
    setTab(key);
    nudgeRepaint();
    const hist = nativeCore.getHistory();
    setHistoryItems(hist);
    if (key === 'home' && config.homeRec === 'history') setItems(hist);
  };

  // 打开子页(搜索/历史/收藏):记录来源主 Tab,供返回条返回。
  const openSub = (key: 'search' | 'history' | 'favorites') => {
    setDetail(null);
    setBackTab(isMainTab(tab) ? tab : backTab);
    setTab(key);
    nudgeRepaint();
    if (key === 'favorites') setFavorites(nativeCore.getFavorites());
    if (key === 'history') setHistoryItems(nativeCore.getHistory());
  };

  // 子页返回:回到进入前的主 Tab。
  const goBack = () => {
    setDetail(null);
    setTab(backTab);
    nudgeRepaint();
  };

  // Lynx 不支持 @media,窄屏(手机竖屏等)由 JS 依据视口宽度动态加 class。
  // widthDp 来自原生 getDeviceProfile(),比 CSS 媒体查询可靠。
  const layoutDp = profile.shortDp || Math.min(profile.widthDp, profile.heightDp);
  const isNarrow = layoutDp > 0 && layoutDp < 600;
  const screenClass = isNarrow ? 'screen-narrow' : 'screen-wide';

  // 全尺寸分档:同一个 APK 覆盖手机、10/13寸平板、21~100寸电视。
  // Lynx 没有 @media,这里由原生 profile 生成稳定 class;
  // TV/大屏用长边(初始化瞬间可能仍是竖屏),手机用当前宽度保证横竖屏都合理。
  const sizeDp = profile.form === 'tv'
    ? profile.longDp || Math.max(profile.widthDp, profile.heightDp)
    : profile.widthDp || profile.longDp;
  const sizeClass = sizeDp >= 1600 ? 'size-xxlarge'
    : sizeDp >= 1200 ? 'size-xlarge'
    : sizeDp >= 900 ? 'size-large'
    : sizeDp >= 640 ? 'size-medium'
    : sizeDp >= 440 ? 'size-small'
    : 'size-compact';
  // 遥控器焦点引擎始终可用;触摸屏另加 input-touch 提供更大的点击目标。
  const inputClass = profile.touchscreen ? 'input-touch input-remote' : 'input-remote';

  // Lynx 不支持 @media，网格列数按原生给出的屏幕短边动态分档：
  // 用短边而非 widthDp，横竖屏切换时列数不跳变；小屏少列、大屏 5 列以上。
  // 继续用 display:grid，不用 flex-wrap。首页推荐/分类/频道/搜索/换源共用档位。
  const gridCols = layoutDp >= 1100 ? 8 : layoutDp >= 800 ? 6 : layoutDp >= 600 ? 5 :
    layoutDp >= 480 ? 4 : layoutDp >= 360 ? 3 : 2;
  const colsClass = `cols-${gridCols}`;

  // A6:长列表交给原生 <list> 回收。list 必须给确定高度(CSS px)。
  // Lynx 的 layoutchange.detail.height 与 CSS px 同单位(原生 rect / density),
  // 而 profile.heightDp 也是 CSS px,二者可直接相减得到 list 高度。
  // 先扣掉底栏与内容 padding,各页再减去自己头部实测高度。
  const listBudgetPx = Math.max(
    320,
    Math.round(profile.heightDp - (profile.form === 'tv' ? 84 : 56) - 48)
  );

  // 壁纸:内置几套渐变背景,索引来自设置(对齐旧"换张壁纸")。-1/未设置为默认(方案0)。
  const wallpaperIndex = config.wallpaper ?? 0;
  const wallpaperClass = `wallpaper-${wallpaperIndex < 0 ? 0 : wallpaperIndex % 6}`;

  // 残影根治:实测(Lynx 4.2.0)切页时旧页面文本会残留在 surface 上,滚动一次
  // 才被擦掉(脏区未失效)。切页后对内容 scroll-view 做 1px 往返滚动,强制整块
  // 重绘;配合 page-slot 不透明背景双保险。视觉上 1px 无感。
  const contentRef = useRef<any>(null);
  const nudgeRepaint = () => {
    const el = contentRef.current;
    if (!el?.invoke) return;
    // 连续导航先清上一次未执行的回弹,避免 60ms timer 叠加。
    if (repaintTimerRef.current) {
      clearTimeout(repaintTimerRef.current);
      repaintTimerRef.current = null;
    }
    try {
      el.invoke({ method: 'scrollBy', params: { offset: 1 } });
      repaintTimerRef.current = setTimeout(() => {
        repaintTimerRef.current = null;
        try {
          el.invoke({ method: 'scrollBy', params: { offset: -1 } });
        } catch {
          // scrollBy 不可用时静默:page-slot 不透明背景仍可覆盖大部分残影。
        }
      }, 60);
    } catch {
      // scrollBy 不可用时静默:page-slot 不透明背景仍可覆盖大部分残影。
    }
  };

  return (
    <page className={`app-root form-${profile.form} ${screenClass} ${sizeClass} ${inputClass} ${colsClass} theme-light ${wallpaperClass}`}>
      <FocusScopeContext.Provider value={activeScope}>
      <view className="shell">
        <scroll-view className={`content ${detail ? 'content--detail' : ''}`} scroll-y="true" ref={contentRef}>
          {/* 子页顶部返回条:搜索/历史/收藏由主 Tab 进入,左上角返回回主 Tab。
              外层 Provider = activeScope,故返回条/底部导航参与当前页的遥控焦点导航。 */}
          {!detail && !isMainTab(tab) ? (
            <view className="sub-header">
              <TvFocusable className="sub-header__back" onTap={goBack}>
                <text className="sub-header__back-text">‹ 返回</text>
              </TvFocusable>
              <text className="sub-header__title">{SUB_TITLES[tab] ?? ''}</text>
            </view>
          ) : null}

          {/* 页面保活 + 懒挂载:首次进入才挂载,之后 display:none 保活(Lynx 原生支持)。
              启动只建首页,避免全部 tab 首帧同时建树;真正隐藏页的控件用各自
              FocusScope 隔离,不参与当前页遥控导航。 */}
          {visited.home ? (
            <view className={`page-slot${!detail && tab === 'home' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="home">
                <HomePage
                  items={items}
                  sites={sites}
                  currentSite={currentSite}
                  homeRaw={homeRaw}
                  homeRawSite={homeRawSite}
                  multiRow={config.homeMultiRow === true}
                  columns={gridCols + (config.homeMultiRow === true ? 2 : 0)}
                  listBudgetPx={listBudgetPx}
                  active={!detail && tab === 'home'}
                  isTv={profile.form === 'tv'}
                  // 统一走 switchSite:落盘 homeSite + setConfig + applyHome。
                  // 此前这里内联了一个不落盘的轻量版本,首页切站点重启即丢。
                  onSwitchSite={switchSite}
                  onOpenDetail={openDetail}
                  onNavigate={(t) => (t === 'search' ? openSub('search') : goMain(t))}
                />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {visited.live ? (
            <view className={`page-slot${!detail && tab === 'live' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="live">
                <LivePage
                  sourceUrl={config.liveUrl || DEFAULT_LIVE_URL}
                  epgUrl={config.epgUrl || ''}
                  active={!detail && tab === 'live'}
                  columns={gridCols}
                  listBudgetPx={listBudgetPx}
                  lastChannel={config.liveLastChannel}
                />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {/* 分享页:推送 + 传输合并为一个主 Tab,内部用分段切换。 */}
          {visited.share ? (
            <view className={`page-slot${!detail && tab === 'share' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="share">
                <SharePage active={!detail && tab === 'share'} />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {visited.search ? (
            <view className={`page-slot${!detail && tab === 'search' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="search">
                <SearchPage
                  sites={sites}
                  currentSite={currentSite}
                  fastSearch={config.fastSearch !== false}
                  searchThumb={config.searchThumb ?? true}
                  columns={gridCols}
                  listBudgetPx={listBudgetPx}
                  externalQuery={remoteQuery}
                  externalQuerySeq={remoteQuerySeq}
                  active={!detail && tab === 'search'}
                  onSwitchSite={switchSite}
                  onOpenDetail={openDetail}
                />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {visited.history ? (
            <view className={`page-slot${!detail && tab === 'history' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="history">
                <HistoryPage active={!detail && tab === 'history'} onOpenDetail={openDetail} />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {visited.favorites ? (
            <view className={`page-slot${!detail && tab === 'favorites' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="favorites">
                <view className="page favorites-page">
                  <view className="transfer-head">
                    <text className="detail-section-title">共 {favorites.length} 部</text>
                    {favorites.length > 0 ? (
                      <TvFocusable className="pill" onTap={() => {
                        nativeCore.clearFavorites();
                        setFavorites([]);
                      }}>
                        <text className="pill__text">清空收藏</text>
                      </TvFocusable>
                    ) : null}
                  </view>
                  <view className="search-results">
                    {favorites.map((item) => (
                      <MediaCard key={`${item.siteKey}:${item.id}`} item={item} badge={item.siteName} onTap={openDetail} />
                    ))}
                  </view>
                  {favorites.length === 0 ? <text className="empty-hint">暂无收藏,在详情页点"加入收藏"</text> : null}
                </view>
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {visited.settings ? (
            <view className={`page-slot${!detail && tab === 'settings' ? '' : ' page-slot--hidden'}`}>
              <FocusScopeContext.Provider value="settings">
                <SettingsPage
                  config={config}
                  sites={sites}
                  currentSite={currentSite}
                  onSwitchSite={switchSite}
                  onSaved={onConfigSaved}
                  active={!detail && tab === 'settings'}
                  favoritesCount={favorites.length}
                  historyItems={historyItems}
                  onHistoryCleared={() => setHistoryItems([])}
                  onOpenSub={openSub}
                  onOpenDetail={openDetail}
                />
              </FocusScopeContext.Provider>
            </view>
          ) : null}
          {detail ? (
            <FocusScopeContext.Provider value="detail">
              <DetailPage
                key={`${detail.siteKey ?? currentSite}:${detail.id}`}
                item={detail}
                siteKey={detail.siteKey ?? currentSite}
                sites={sites}
                detailRaw={detailRaw}
                widthDp={profile.widthDp}
                onBack={() => {
                  setDetail(null);
                  nudgeRepaint();
                }}
              />
            </FocusScopeContext.Provider>
          ) : null}
        </scroll-view>

        {/* 底部主导航:首页/直播/分享/设置,4 个常驻入口。放 content 之后即视觉底部。 */}
        <view className="bottom-nav">
          {MAIN_TABS.map((t) => (
            <TvFocusable
              key={t.key}
              className={`bottom-nav__item ${isMainTab(tab) && tab === t.key ? 'bottom-nav__item--active' : ''}`}
              onTap={() => goMain(t.key)}
            >
              <text className="bottom-nav__text">{t.label}</text>
            </TvFocusable>
          ))}
        </view>
      </view>
      </FocusScopeContext.Provider>
    </page>
  );
}
