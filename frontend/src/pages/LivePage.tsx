import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseLiveGroups } from '../types.js';
import type { LiveChannel } from '../types.js';

/** 默认直播源(真实,migu)。Rust 解析:解析失败时原生侧有 Kotlin 兜底。 */
const DEFAULT_LIVE_URL = 'http://migu.myiptv.us.ci/txt';

export function LivePage() {
  const [channels, setChannels] = useState<LiveChannel[]>([]);
  const [group, setGroup] = useState<string>('');
  const [active, setActive] = useState<LiveChannel | null>(null);
  const [sourceUrl, setSourceUrl] = useState<string>(DEFAULT_LIVE_URL);
  const [loading, setLoading] = useState(false);

  const loadSource = (url: string) => {
    if (!url.trim()) return;
    setLoading(true);
    const raw = nativeCore.fetchLive(url);
    const list = parseLiveGroups(raw);
    setChannels(list);
    setActive(null);
    setGroup('');
    setLoading(false);
  };

  // 进入页面自动加载真实源。
  useEffect(() => {
    loadSource(DEFAULT_LIVE_URL);
  }, []);

  const groups = Array.from(new Set(channels.map((c) => c.group || '直播')));
  const visible = group ? channels.filter((c) => (c.group || '直播') === group) : channels;

  return (
    <view className="page live-page">
      <text className="page-title">直播</text>
      <view className="live-actions">
        <TvFocusable className="pill" onTap={() => loadSource(sourceUrl)}>
          <text className="pill__text">{loading ? '加载中…' : '重新加载'}</text>
        </TvFocusable>
        <TvFocusable className="pill" onTap={() => setGroup('')}>
          <text className="pill__text">全部</text>
        </TvFocusable>
        {groups.map((g) => (
          <TvFocusable key={g} className="pill" onTap={() => setGroup(g)}>
            <text className="pill__text">{g}</text>
          </TvFocusable>
        ))}
      </view>

      <text className="live-source">{`源:${sourceUrl} · ${channels.length} 频道`}</text>

      {active ? (
        <view className="live-lines">
          <text className="live-lines__title">{`${active.name} · 选择线路`}</text>
          <view className="live-lines__list">
            {active.urls.map((u, i) => (
              <TvFocusable key={u} className="line-chip" onTap={() => nativeCore.openPlayer(u, active.name)}>
                <text className="line-chip__text">{`线路 ${i + 1}`}</text>
              </TvFocusable>
            ))}
          </view>
          <TvFocusable className="pill" onTap={() => setActive(null)}>
            <text className="pill__text">收起</text>
          </TvFocusable>
        </view>
      ) : null}

      <view className="channel-grid">
        {visible.map((ch) => (
          <TvFocusable
            key={`${ch.group}-${ch.name}`}
            className={`channel-card ${active?.name === ch.name ? 'is-active' : ''}`}
            onTap={() => setActive(ch)}
            onFocus={() => setActive(ch)}
          >
            <text className="channel-card__name">{ch.name}</text>
            <text className="channel-card__group">{`${ch.group} · ${ch.urls.length} 线路`}</text>
          </TvFocusable>
        ))}
      </view>
      {channels.length === 0 && !loading ? (
        <text className="empty-hint">加载失败或源为空,请检查网络后点“重新加载”。</text>
      ) : null}
    </view>
  );
}
