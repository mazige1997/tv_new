import { useEffect, useState } from '@lynx-js/react';
import './styles/app.css';

import { nativeCore } from './bridge/nativeCore.js';
import { TvFocusable } from './components/TvFocusable.js';
import { DetailPage } from './pages/DetailPage.js';
import { HomePage } from './pages/HomePage.js';
import { LivePage } from './pages/LivePage.js';
import { SearchPage } from './pages/SearchPage.js';
import { SettingsPage } from './pages/SettingsPage.js';
import { DEFAULT_LIVE_URL, defaultDeviceProfile, parseVodList } from './types.js';
import type { AppConfig, DeviceProfile, MediaItem, SiteInfo } from './types.js';

type Tab = 'home' | 'live' | 'search' | 'settings';

const TABS: Array<{ key: Tab; label: string }> = [
  { key: 'home', label: '首页' },
  { key: 'live', label: '直播' },
  { key: 'search', label: '搜索' },
  { key: 'settings', label: '设置' },
];

export function App() {
  const [tab, setTab] = useState<Tab>('home');
  const [detail, setDetail] = useState<MediaItem | null>(null);
  const [items, setItems] = useState<MediaItem[]>([]);
  const [config, setConfig] = useState<AppConfig>({});
  const [sites, setSites] = useState<SiteInfo[]>([]);
  const [currentSite, setCurrentSite] = useState<string>('');
  const [profile, setProfile] = useState<DeviceProfile>(defaultDeviceProfile());

  // 首页数据按旧工程“首页推荐”设置切换:站点推荐 / 观看历史 / 演示内容。
  const applyHome = (cfg: AppConfig, siteKey: string) => {
    if (cfg.homeRec === 'history') {
      setItems(nativeCore.getHistory());
      return;
    }
    if (cfg.homeRec === 'demo') {
      const recommend = nativeCore.getRecommend();
      setItems(recommend.demo ? (recommend.content as MediaItem[]) : []);
      return;
    }
    if (siteKey) {
      setItems(parseVodList(nativeCore.homeContent(siteKey, false)));
      return;
    }
    const recommend = nativeCore.getRecommend();
    setItems(recommend.demo ? (recommend.content as MediaItem[]) : parseVodList(JSON.stringify(recommend.content)));
  };

  useEffect(() => {
    // 同一 APK 运行时判断形态:TV 保留遥控器焦点布局,手机切换紧凑触控布局。
    setProfile(nativeCore.getDeviceProfile());

    const cfg = nativeCore.getConfig();
    setConfig(cfg);

    // 已加载站点则直接用;否则按配置里的 apiUrl 拉取。
    let loaded = nativeCore.getSites();
    if (loaded.length === 0 && cfg.apiUrl) {
      nativeCore.loadSites(cfg.apiUrl, null);
      loaded = nativeCore.getSites();
    }
    setSites(loaded);
    const firstKey = loaded[0]?.key ?? '';
    setCurrentSite(firstKey);
    applyHome(cfg, firstKey);
  }, []);

  // 切换站点:首页推荐按设置决定是否跟随站点。
  const switchSite = (key: string) => {
    setCurrentSite(key);
    if (config.homeRec !== 'history') applyHome(config, key);
  };

  // 设置页每次修改都会落盘并回调这里;apiUrl 变更时重新加载站点。
  const onConfigSaved = (next: AppConfig) => {
    setConfig(next);
    let loaded = nativeCore.getSites();
    // 只有配置地址变化才重新拉站点,改主题/缩放等设置不应触发网络重载。
    if (next.apiUrl && next.apiUrl !== config.apiUrl) {
      nativeCore.loadSites(next.apiUrl, null);
      loaded = nativeCore.getSites();
    }
    setSites(loaded);
    const firstKey = loaded[0]?.key ?? currentSite;
    if (firstKey) setCurrentSite(firstKey);
    applyHome(next, firstKey);
  };

  // 打开详情:聚合搜索结果用 item.siteKey,普通情况用当前站点。
  const openDetail = (item: MediaItem) => {
    const siteKey = item.siteKey || currentSite;
    let resolved = item;
    if (siteKey && item.id) {
      const raw = nativeCore.detailContent(siteKey, [item.id]);
      resolved = parseVodList(raw)[0] ?? item;
    }
    nativeCore.addHistory(resolved);
    setDetail({ ...resolved, siteKey });
  };

  return (
    <page className={`app-root form-${profile.form} theme-${config.theme ?? 'system'}`}>
      <view className="shell">
        <view className="nav-rail">
          <text className="brand">NEW TV</text>
          {TABS.map((t) => (
            <TvFocusable
              key={t.key}
              className={`nav-item ${tab === t.key ? 'is-active' : ''}`}
              onTap={() => {
                setDetail(null);
                setTab(t.key);
                // 观看历史作为首页数据源时,返回首页要刷新最新记录。
                if (t.key === 'home' && config.homeRec === 'history') {
                  setItems(nativeCore.getHistory());
                }
              }}
            >
              <text className="nav-item__text">{t.label}</text>
            </TvFocusable>
          ))}
          <text className="nav-rail__footer">Lynx · Rust</text>
        </view>

        <view className="content">
          {detail ? (
            <DetailPage item={detail} siteKey={detail.siteKey ?? currentSite} onBack={() => setDetail(null)} />
          ) : tab === 'home' ? (
            <HomePage
              items={items}
              sites={sites}
              currentSite={currentSite}
              onSwitchSite={switchSite}
              onOpenDetail={openDetail}
            />
          ) : tab === 'live' ? (
            <LivePage sourceUrl={config.liveUrl || DEFAULT_LIVE_URL} />
          ) : tab === 'search' ? (
            <SearchPage
              sites={sites}
              currentSite={currentSite}
              fastSearch={config.fastSearch ?? false}
              onSwitchSite={switchSite}
              onOpenDetail={openDetail}
            />
          ) : (
            <SettingsPage
              config={config}
              sites={sites}
              currentSite={currentSite}
              onSwitchSite={switchSite}
              onSaved={onConfigSaved}
            />
          )}
        </view>
      </view>
    </page>
  );
}
