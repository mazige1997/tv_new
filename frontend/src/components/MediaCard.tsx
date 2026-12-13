import type { MediaItem } from '../types.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { TvFocusable } from './TvFocusable.js';

interface MediaCardProps {
  item: MediaItem;
  onTap: (item: MediaItem) => void;
  onFocus?: (item: MediaItem) => void;
  /** 聚合搜索/快搜结果角标(站点名) */
  badge?: string;
}

export function MediaCard(props: MediaCardProps) {
  const { item } = props;
  const sub = item.remarks || (item.score ? `${item.score} 分` : item.year ?? '');
  return (
    <TvFocusable
      className="media-card"
      onTap={() => props.onTap(item)}
      onFocus={() => props.onFocus?.(item)}
    >
      <image src={nativeCore.imageUrl(item.poster)} className="media-card__poster" mode="aspectFill" />
      {props.badge || item.siteName ? (
        <text className="media-card__badge">{props.badge ?? item.siteName}</text>
      ) : null}
      <view className="media-card__meta">
        <text className="media-card__title" text-maxline="1">{item.title}</text>
        <text className="media-card__sub" text-maxline="1">{sub}</text>
      </view>
    </TvFocusable>
  );
}

interface MediaRowProps {
  title: string;
  items: MediaItem[];
  onTap: (item: MediaItem) => void;
  onFocus?: (item: MediaItem) => void;
}

export function MediaRow(props: MediaRowProps) {
  return (
    <view className="media-row">
      <text className="section-title">{props.title}</text>
      <view className="media-row__list">
        {props.items.map((item) => (
          <MediaCard
            key={item.id}
            item={item}
            onTap={props.onTap}
            onFocus={props.onFocus}
          />
        ))}
      </view>
    </view>
  );
}
