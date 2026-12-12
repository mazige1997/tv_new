import { useEffect, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import type { MediaItem } from '../types.js';

/** 观看历史页:对齐旧工程 HistoryActivity。 */
export function HistoryPage(props: { onOpenDetail: (item: MediaItem) => void }) {
  const [items, setItems] = useState<MediaItem[]>([]);

  const refresh = () => setItems(nativeCore.getHistory());

  useEffect(() => {
    refresh();
  }, []);

  return (
    <view className="page history-page">
      <text className="page-title">观看历史</text>
      <view className="transfer-head">
        <text className="detail-section-title">共 {items.length} 条</text>
        {items.length > 0 ? (
          <TvFocusable className="pill" onTap={() => {
            nativeCore.clearHistory();
            setItems([]);
            nativeCore.showToast('历史已清空');
          }}>
            <text className="pill__text">清空历史</text>
          </TvFocusable>
        ) : null}
      </view>
      <view className="search-results">
        {items.map((item, index) => (
          <MediaCard
            key={`${item.siteKey}:${item.id}:${index}`}
            item={item}
            badge={item.siteName}
            onTap={props.onOpenDetail}
          />
        ))}
      </view>
      {items.length === 0 ? (
        <text className="empty-hint">暂无观看历史，打开影片详情后会自动记录。</text>
      ) : null}
    </view>
  );
}
