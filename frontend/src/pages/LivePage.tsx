import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { DEFAULT_LIVE_URL, parseLiveGroups } from '../types.js';
import type { LiveChannel } from '../types.js';

interface LivePageProps {
  /** 来自设置项“直播源”;未配置时用 migu 实测源。 */
  sourceUrl?: string;
}

export function LivePage(props: LivePageProps) {
  const [channels, setChannels] = useState<LiveChannel[]>([]);
  const [group, setGroup] = useState<string>('');
  const [active, setActive] = useState<LiveChannel | null>(null);
  const [sourceUrl, setSourceUrl] = useState<string>(props.sourceUrl || DEFAULT_LIVE_URL);
  const [loading, setLoading] = useState(false);

  const loadSource = (url: string) => {
    if (!url.trim()) return;
    setSourceUrl(url);
    setLoading(true);
    const raw = nativeCore.fetchLive(url);
    const list = parseLiveGroups(raw);
    setChannels(list);
    setActive(null);
    setGroup('');
    setLoading(false);
  };

  // 设置页改动直播源后立即重新加载;未配置时用 migu 实测源。
  useEffect(() => {
    const url = props.sourceUrl || DEFAULT_LIVE_URL;
    loadSource(url);
  }, [props.sourceUrl]);

  const groups = Array.from(new Set(channels.map((c) => c.group || '直播')));
  const visible = group ? channels.filter((c) => (c.group || '直播') === group) : channels;

  /**
   * 打开直播播放器:传入完整频道列表,播放器内
   * 上/下键切到下一台(不同名),左/右键切同台线路。
   */
  const playChannel = (ch: LiveChannel, lineIndex = 0) => {
    const url = ch.urls[lineIndex] ?? ch.urls[0];
    if (!url) return;
    const items = channels.map((c) => ({ name: c.name, urls: c.urls }));
    const index = Math.max(0, channels.findIndex((c) => c.name === ch.name && c.group === ch.group));
    nativeCore.openPlayer(
      url,
      ch.name,
      '',
      '0',
      true,
      ch.urls,
      items,
      index
    );
  };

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
      <text className="search-hint">点击频道直接播放；播放中遥控上/下键切台、左/右键切线路。</text>

      {active ? (
        <view className="live-lines">
          <text className="live-lines__title">{`${active.name} · 选择线路`}</text>
          <view className="live-lines__list">
            {active.urls.map((u, i) => (
              <TvFocusable
                key={u}
                className="line-chip"
                onTap={() => playChannel(active, i)}
              >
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
            onTap={() => playChannel(ch)}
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
