import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseJson } from '../types.js';
import type { MediaItem } from '../types.js';

interface DetailPageProps {
  item: MediaItem;
  siteKey: string;
  onBack: () => void;
}

interface PlayerResult {
  parse?: string;
  playUrl?: string;
  url?: string;
  header?: Record<string, string>;
  headers?: Record<string, string>;
}

export function DetailPage(props: DetailPageProps) {
  const { item, siteKey } = props;

  const play = () => {
    let url = item.playUrl ?? '';
    let headers = '';
    let parse = '0';

    // 有站点上下文时,先走 spider.playerContent 解析真实地址/请求头/parse 标记。
    if (siteKey) {
      const raw = nativeCore.playerContent(siteKey, item.playFrom ?? '', item.id, []);
      const result = parseJson<PlayerResult>(raw, {});
      const parsedUrl = result.playUrl || result.url || '';
      if (parsedUrl) url = parsedUrl;
      const hdr = result.header ?? result.headers;
      if (hdr) headers = JSON.stringify(hdr);
      parse = result.parse ?? '0';
    }

    if (url) nativeCore.openPlayer(url, item.title, headers, parse);
  };

  return (
    <view className="page detail-page">
      <view className="detail__banner">
        <image src={item.poster} className="detail__poster" mode="aspectFill" />
        <view className="detail__info">
          <text className="detail__title">{item.title}</text>
          <text className="detail__meta">
            {[item.year, item.category, item.score ? `${item.score} 分` : '']
              .filter(Boolean)
              .join(' · ')}
          </text>
          <text className="detail__desc">{item.desc ?? '暂无简介'}</text>
          <view className="detail__actions">
            <TvFocusable className="hero__play" onTap={play}>
              <text className="hero__play-text">播放</text>
            </TvFocusable>
            <TvFocusable className="pill" onTap={props.onBack}>
              <text className="pill__text">返回</text>
            </TvFocusable>
          </view>
        </view>
      </view>
    </view>
  );
}
