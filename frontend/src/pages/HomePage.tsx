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
  // 站点列表默认折叠,首行让给影视分类(对齐旧项目:顶部只显示当前站点名)。
  const [siteOpen, setSiteOpen] = useState(false);

  const currentSiteName = props.sites.find((s) => s.key === props.currentSite)?.name
    ?? props.currentSite ?? '站点';

  // 站点或配置变化:重建分类 tab。解析 homeRaw 的 class,空则只有"推荐"。
  // App.applyHome 已带重试,homeRaw 从空变为有效时会再次触发本 effect。
  useEffect(() => {
    const cats = parseVodClasses(props.homeRaw);
    setCategories(cats);
    setActiveCat('__rec__');
    setCatItems([]);
    setPage(1);
    setMaxPage(1);
    setSiteOpen(false);
  }, [props.currentSite, props.homeRaw]);

  const isRecommend = activeCat === '__rec__';
  // 推荐区优先用 props.items;薄壳站无 home list 时回退到首个分类内容(catItems)。
  const recItems = props.items.length > 0 ? props.items : catItems;
  const hero = isRecommend ? (focused ?? recItems[0]) : (focused ?? catItems[0]);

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

  // 薄壳 spider 的 home 常不返回 list(服务端只有 class),推荐区会空。
  // 分类就绪且推荐为空时,延迟拉取首个分类内容填充推荐,让首页有影视海报。
  useEffect(() => {
    if (categories.length > 0 && props.items.length === 0 && props.currentSite) {
      const timer = setTimeout(() => {
        const raw = nativeCore.categoryContent(props.currentSite, categories[0].id, '1', false, '{}');
        const parsed = parseVodList(raw);
        if (parsed.length > 0) setCatItems(parsed);
      }, 300);
      return () => clearTimeout(timer);
    }
    return undefined;
  }, [categories, props.items.length, props.currentSite]);

  const selectCategory = (cat: HomeCategory) => {
    setFocused(null);
    setActiveCat(cat.id);
    setCatItems([]);
    if (cat.id) loadCategory(cat.id, 1, false);
  };

  const gridItems = isRecommend ? recItems : catItems;

  return (
    <view className="page home-page">
      {/* 顶部站点条:只显示当前站点名,点击展开站点列表切换(对齐旧项目状态栏)。
          不再平铺全部订阅站点,首行主体让给影视分类。 */}
      {props.sites.length > 0 ? (
        <view className="site-bar">
          <TvFocusable className="site-bar__current" onTap={() => setSiteOpen(!siteOpen)}>
            <text className="site-bar__current-name">{currentSiteName}</text>
            <text className="site-bar__current-arrow">{siteOpen ? '▴' : '▾'}</text>
          </TvFocusable>
          {siteOpen ? (
            <view className="site-bar__list">
              {props.sites.map((site) => (
                <TvFocusable
                  key={site.key}
                  className={`site-chip ${props.currentSite === site.key ? 'site-chip--active' : ''}`}
                  onTap={() => { props.onSwitchSite(site.key); setSiteOpen(false); }}
                >
                  <text className="site-chip__text">{site.name}</text>
                </TvFocusable>
              ))}
            </view>
          ) : null}
        </view>
      ) : null}

      {/* 直播/搜索/历史/收藏/推送/传输/设置 已做在 App 顶部常驻导航栏,
          这里不再重复一组快捷入口,避免同屏出现两套完全相同的 tab。 */}

      {/* 影视分类 tab:来自 homeContent 的 class,每站数量不等(4/5/6)。
          flex 均分铺满整行,消除最后一项右侧留白(借鉴设置页导航解法)。 */}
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
            ? '为你推荐'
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
