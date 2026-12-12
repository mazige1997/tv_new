import { useEffect, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseVodClasses, parseVodList } from '../types.js';
import type { MediaItem, SiteInfo } from '../types.js';

interface HomeCategory {
  id: string;
  name: string;
}

interface HomePageProps {
  /** 首页推荐数据(站点推荐/历史/演示,由 App 按设置决定) */
  items: MediaItem[];
  sites: SiteInfo[];
  currentSite: string;
  /** 当前站点的原始 homeContent(供解析分类) */
  homeRaw: string;
  /** 首页多行紧凑布局(对齐旧 HOME_REC_STYLE) */
  multiRow?: boolean;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
  onNavigate: (tab: 'live' | 'search' | 'history' | 'favorites' | 'push' | 'transfer' | 'settings') => void;
}

/**
 * 首页:对齐旧工程 HomeScreen。
 * - 顶部状态栏(站点切换)+ 快捷入口(直播/搜索/历史/收藏)
 * - 分类 tab:来自 spider.homeContent 的 class,首个"推荐"用首页数据
 * - 分类内容:categoryContent 分页 Grid,支持"加载更多"
 * - 手机/TV 同一份 UI,靠根 class 做响应式。
 */
export function HomePage(props: HomePageProps) {
  const [focused, setFocused] = useState<MediaItem | null>(null);
  const [categories, setCategories] = useState<HomeCategory[]>([]);
  const [activeCat, setActiveCat] = useState<string>('__rec__');
  const [catItems, setCatItems] = useState<MediaItem[]>([]);
  const [page, setPage] = useState(1);
  const [maxPage, setMaxPage] = useState(1);
  const [loading, setLoading] = useState(false);

  // 站点或配置变化:重建分类 tab。解析 homeRaw 的 class,空则只有"推荐"。
  useEffect(() => {
    const cats = parseVodClasses(props.homeRaw);
    setCategories(cats);
    setActiveCat('__rec__');
    setCatItems([]);
    setPage(1);
    setMaxPage(1);
  }, [props.currentSite, props.homeRaw]);

  const isRecommend = activeCat === '__rec__';
  const hero = isRecommend ? (focused ?? props.items[0]) : (focused ?? catItems[0]);

  const loadCategory = (tid: string, targetPage: number, append: boolean) => {
    if (!props.currentSite || !tid) return;
    setLoading(true);
    const raw = nativeCore.categoryContent(props.currentSite, tid, String(targetPage), false, '{}');
    const parsed = parseVodList(raw);
    const count = readPageCount(raw);
    setCatItems((prev) => (append ? prev.concat(parsed) : parsed));
    setPage(targetPage);
    setMaxPage(count > 0 ? count : targetPage);
    setLoading(false);
  };

  const selectCategory = (cat: HomeCategory) => {
    setFocused(null);
    setActiveCat(cat.id);
    setCatItems([]);
    if (cat.id) loadCategory(cat.id, 1, false);
  };

  const gridItems = isRecommend ? props.items : catItems;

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

      {/* 对齐旧工程首页 my0 的 7 个快捷入口 */}
      <view className="quick-actions">
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('live')}>
          <text className="quick-action__text">直播</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('search')}>
          <text className="quick-action__text">搜索</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('history')}>
          <text className="quick-action__text">历史</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('favorites')}>
          <text className="quick-action__text">收藏</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('push')}>
          <text className="quick-action__text">推送</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('transfer')}>
          <text className="quick-action__text">传输</text>
        </TvFocusable>
        <TvFocusable className="quick-action" onTap={() => props.onNavigate('settings')}>
          <text className="quick-action__text">设置</text>
        </TvFocusable>
      </view>

      {categories.length > 0 ? (
        <view className="category-bar">
          <TvFocusable
            className={`category-chip ${isRecommend ? 'category-chip--active' : ''}`}
            onTap={() => {
              setActiveCat('__rec__');
              setFocused(null);
            }}
          >
            <text className="category-chip__text">推荐</text>
          </TvFocusable>
          {categories.map((cat) => (
            <TvFocusable
              key={cat.id}
              className={`category-chip ${activeCat === cat.id ? 'category-chip--active' : ''}`}
              onTap={() => selectCategory(cat)}
            >
              <text className="category-chip__text">{cat.name}</text>
            </TvFocusable>
          ))}
        </view>
      ) : null}

      {isRecommend && hero ? (
        <view className="hero">
          <image src={nativeCore.imageUrl(hero.poster)} className="hero__bg" mode="aspectFill" />
          <view className="hero__scrim" />
          <view className="hero__content">
            <text className="hero__title">{hero.title}</text>
            <text className="hero__desc">{hero.desc ?? hero.remarks ?? ''}</text>
            <TvFocusable className="hero__play" onTap={() => props.onOpenDetail(hero)}>
              <text className="hero__play-text">查看详情</text>
            </TvFocusable>
          </view>
        </view>
      ) : null}

      <view className={props.multiRow ? 'media-row media-row--multi' : 'media-row'}>
        <text className="section-title">
          {isRecommend
            ? props.sites.length > 0 ? '为你推荐' : '暂无内容'
            : categories.find((c) => c.id === activeCat)?.name ?? '分类'}
        </text>
        <view className="media-row__list">
          {gridItems.map((item) => (
            <MediaCard
              key={`${activeCat}:${item.id}`}
              item={item}
              onTap={props.onOpenDetail}
              onFocus={setFocused}
            />
          ))}
        </view>
        {isRecommend && gridItems.length === 0 ? (
          <view className="home-empty">
            <text className="empty-hint">还没有影视数据,请先在设置中配置订阅地址</text>
            <TvFocusable className="pill" onTap={() => props.onNavigate('settings')}>
              <text className="pill__text">去设置配置</text>
            </TvFocusable>
          </view>
        ) : null}
        {!isRecommend && gridItems.length > 0 && page < maxPage ? (
          <TvFocusable className="load-more" onTap={() => loadCategory(activeCat, page + 1, true)}>
            <text className="load-more__text">{loading ? '加载中…' : '加载更多'}</text>
          </TvFocusable>
        ) : null}
        {!isRecommend && gridItems.length === 0 ? (
          <text className="empty-hint">{loading ? '加载中…' : '该分类暂无内容'}</text>
        ) : null}
      </view>
    </view>
  );
}

/** 从 categoryContent 原始 JSON 读取 pagecount(VodInfo 的分页字段)。 */
function readPageCount(raw: string | null | undefined): number {
  if (!raw) return 0;
  try {
    const obj = JSON.parse(raw);
    const n = Number(obj?.pagecount ?? obj?.pageCount ?? 0);
    return Number.isFinite(n) && n > 0 ? n : 0;
  } catch {
    return 0;
  }
}
