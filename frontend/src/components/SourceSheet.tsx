import { TvFocusable } from './TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import type { MediaItem } from '../types.js';

interface SourceSheetProps {
  visible: boolean;
  candidates: MediaItem[];
  onSelect: (item: MediaItem) => void;
  onClose: () => void;
  /** 已搜索的站点名(可选,仅用于结果为空时的提示) */
  searchedSites?: string[];
}

/**
 * 换源面板:独立固定层,与主线详情内容视觉分离(设计 P1)。
 * - 蒙层 + 面板都在文档流之外(固定定位),打开时不把线路/选集往下挤。
 * - 站内结果用 grid 网格,列数由 App 的 cols-N class 统一控制。
 * - 只在 visible 时挂载,关闭即销毁,不留隐藏焦点节点干扰遥控器导航。
 */
export function SourceSheet(props: SourceSheetProps) {
  if (!props.visible) return null;

  return (
    <view className="source-sheet-layer">
      {/* 蒙层:点击空白处关闭;用 bindtap,与面板内的卡片点击互不干扰。 */}
      <view className="source-sheet__mask" bindtap={props.onClose} />
      <view className="source-sheet__panel">
        <view className="source-sheet__head">
          <text className="source-sheet__title">{`换源结果（${props.candidates.length}）`}</text>
          <TvFocusable className="source-sheet__close" onTap={props.onClose}>
            <text className="source-sheet__close-text">关闭 ✕</text>
          </TvFocusable>
        </view>
        {/* Lynx 无 CSS overflow 滚动,结果区用原生 scroll-view 承载。 */}
        <scroll-view className="source-sheet__scroll" scroll-y="true">
          {props.candidates.length > 0 ? (
            <view className="source-grid">
              {props.candidates.map((c, index) => (
                <TvFocusable
                  key={`${c.siteKey}:${c.id}:${index}`}
                  className="source-card"
                  onTap={() => props.onSelect(c)}
                >
                  <image src={nativeCore.imageUrl(c.poster)} className="source-card__poster" mode="aspectFill" />
                  <text className="source-card__title" text-maxline="1">{c.title}</text>
                  <text className="source-card__site" text-maxline="1">{c.siteName ?? ''}</text>
                </TvFocusable>
              ))}
            </view>
          ) : (
            <text className="empty-hint">
              {props.searchedSites && props.searchedSites.length > 0
                ? `其他站点（${props.searchedSites.join('、')}）未找到同名影片`
                : '暂无可切换的片源'}
            </text>
          )}
        </scroll-view>
      </view>
    </view>
  );
}
