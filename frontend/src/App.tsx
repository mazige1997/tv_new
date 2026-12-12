import { useEffect, useState } from '@lynx-js/react';
import './styles/app.css';

import { nativeCore } from './bridge/nativeCore.js';
import { TvFocusable } from './components/TvFocusable.js';
import { DetailPage } from './pages/DetailPage.js';
import { HomePage } from './pages/HomePage.js';
import { LivePage } from './pages/LivePage.js';
import { SearchPage } from './pages/SearchPage.js';
import { SettingsPage } from './pages/SettingsPage.js';
import { defaultDeviceProfile, parseVodList } from './types.js';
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
    if (loaded.length > 0) setCurrentSite(loaded[0].key);

    // 首屏推荐:demo 时 content 为数组;真实时为 spider 首页 JSON。
    const recommend = nativeCore.getRecommend();
    if (recommend.demo) {
      setItems(recommend.content as MediaItem[]);
    } else {
      setItems(parseVodList(JSON.stringify(recommend.content)));
    }
  }, []);

  // 切换站点:重新拉取该站首页数据。
  const switchSite = (key: string) => {
    setCurrentSite(key);
    if (key) setItems(parseVodList(nativeCore.homeContent(key, false)));
  };

  // 设置页保存后,按新 apiUrl 重新加载站点。
  const onConfigSaved = (next: AppConfig) => {
    setConfig(next);
    if (!next.apiUrl) return;
    nativeCore.loadSites(next.apiUrl, null);
    const fresh = nativeCore.getSites();
    setSites(fresh);
    if (fresh.length > 0) {
      setCurrentSite(fresh[0].key);
      setItems(parseVodList(nativeCore.homeContent(fresh[0].key, false)));
    }
  };

  // 打开详情:有站点上下文时拉取真实详情补齐播放链接。
  const openDetail = (item: MediaItem) => {
    if (currentSite && item.id) {
      const raw = nativeCore.detailContent(currentSite, [item.id]);
      const arr = parseVodList(raw);
      setDetail(arr[0] ?? item);
    } else {
      setDetail(item);
    }
  };

  return (
    <page className={`app-root form-${profile.form}`}>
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
              }}
            >
              <text className="nav-item__text">{t.label}</text>
            </TvFocusable>
          ))}
          <text className="nav-rail__footer">Lynx · Rust</text>
        </view>

        <view className="content">
          {detail ? (
            <DetailPage item={detail} siteKey={currentSite} onBack={() => setDetail(null)} />
          ) : tab === 'home' ? (
            <HomePage
              items={items}
              sites={sites}
              currentSite={currentSite}
              onSwitchSite={switchSite}
              onOpenDetail={openDetail}
            />
          ) : tab === 'live' ? (
            <LivePage />
          ) : tab === 'search' ? (
            <SearchPage
              sites={sites}
              currentSite={currentSite}
              onSwitchSite={switchSite}
              onOpenDetail={openDetail}
            />
          ) : (
            <SettingsPage config={config} onSaved={onConfigSaved} />
          )}
        </view>
      </view>
    </page>
  );
}
