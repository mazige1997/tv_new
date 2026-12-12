import { useState } from '@lynx-js/react';
import { MediaRow } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import type { MediaItem, SiteInfo } from '../types.js';

interface HomePageProps {
  items: MediaItem[];
  sites: SiteInfo[];
  currentSite: string;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
}

export function HomePage(props: HomePageProps) {
  const [focused, setFocused] = useState<MediaItem | null>(null);
  const hero = focused ?? props.items[0];

  return (
    <view className="page home-page">
      {props.sites.length > 0 ? (
        <view className="site-bar">
          <text className="site-bar__label">站点</text>
          <view className="site-bar__list">
            {props.sites.slice(0, 12).map((site) => (
              <TvFocusable
                key={site.key}
                className={`site-chip ${props.currentSite === site.key ? 'site-chip--active' : ''}`}
                onTap={() => props.onSwitchSite(site.key)}
              >
                <text className="site-chip__text">{site.name}</text>
              </TvFocusable>
            ))}
          </view>
        </view>
      ) : null}

      <view className="hero">
        {hero ? <image src={hero.poster} className="hero__bg" mode="aspectFill" /> : null}
        <view className="hero__scrim" />
        <view className="hero__content">
          <text className="hero__title">{hero?.title ?? '欢迎使用 New TV'}</text>
          <text className="hero__desc">
            {hero?.desc ?? 'Lynx + Rust 架构 · 遥控器上下左右选择'}
          </text>
          {hero ? (
            <TvFocusable
              className="hero__play"
              onTap={() => nativeCore.openPlayer(hero.playUrl ?? '', hero.title)}
            >
              <text className="hero__play-text">立即播放</text>
            </TvFocusable>
          ) : null}
        </view>
      </view>

      <MediaRow
        title={props.sites.length > 0 ? '为你推荐' : '演示内容 · 请在设置中配置订阅地址'}
        items={props.items}
        onTap={props.onOpenDetail}
        onFocus={setFocused}
      />
    </view>
  );
}
