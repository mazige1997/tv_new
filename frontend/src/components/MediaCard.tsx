import type { MediaItem } from '../types.js';
import { TvFocusable } from './TvFocusable.js';

interface MediaCardProps {
  item: MediaItem;
  onTap: (item: MediaItem) => void;
  onFocus?: (item: MediaItem) => void;
}

export function MediaCard(props: MediaCardProps) {
  const { item } = props;
  return (
    <TvFocusable
      className="media-card"
      onTap={() => props.onTap(item)}
      onFocus={() => props.onFocus?.(item)}
    >
      <image src={item.poster} className="media-card__poster" mode="aspectFill" />
      <view className="media-card__meta">
        <text className="media-card__title">{item.title}</text>
        <text className="media-card__sub">
          {item.score ? `${item.score} 分` : item.year ?? ''}
        </text>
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
