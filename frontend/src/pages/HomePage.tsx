import { useEffect, useRef, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseVodClasses, parseVodList, parseFilters, parseHomeFilters } from '../types.js';
import { useAsyncGuard } from '../hooks/useAsyncGuard.js';
import { useMeasuredHeader } from '../hooks/useMeasuredHeader.js';
import type { MediaItem, SiteInfo, CategoryFilter } from '../types.js';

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
  /** homeRaw 的归属站点:与 currentSite 不一致时不得据此解析分类(切站点时序保护) */
  homeRawSite?: string;
  /** 首页多行紧凑布局(对齐旧 HOME_REC_STYLE) */
  multiRow?: boolean;
  /** 是否 TV 大屏:大屏分类栏用普通 view(flex 均分铺满),手机用 scroll-view(横向滚动) */
  isTv?: boolean;
  /** <list list-type="flow"> 的列数,由 App 依屏幕短边计算(与 CSS cols-N 一致) */
  columns: number;
  /** App 预算的 list 高度(CSS px),已扣除底栏与页面 padding */
  listBudgetPx: number;
  /** 页面是否可见。隐藏页不挂载 list,避免零高度 list 触发 Lynx 报错。 */
  active?: boolean;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
  onNavigate: (tab: 'live' | 'search' | 'settings') => void;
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
  const [activeCat, setActiveCat] = useState<string>('');
  const [catItems, setCatItems] = useState<MediaItem[]>([]);
  // 影视分类条件筛选:站点返回 filters 才显示(对齐原版TVBox),选择存 extend 回传。
  const [filters, setFilters] = useState<CategoryFilter[]>([]);
  const [filterSel, setFilterSel] = useState<Record<string, string>>({});
  const filterSelRef = useRef<Record<string, string>>({});
  // 筛选面板默认收起,点分类栏右侧筛选图标才展开(主流视频App交互)。
  const [filterOpen, setFilterOpen] = useState(false);
  const [page, setPage] = useState(1);
  const [maxPage, setMaxPage] = useState(1);
  const [loading, setLoading] = useState(false);
  // "换一换":把推荐列表循环移位,让不同片子上到首屏(对齐优酷首页"换一换")。
  // 不改数据源、不发网络请求,纯前端轮转,热重载即时可见。
  const [recOffset, setRecOffset] = useState(0);
  // A6:分批渲染改为 Lynx <list> 原生回收复用。上千卡片只创建视口内平台视图,
  // 不再由 JS 维护 shownCount。scrolltolower 自动续页,loadingRef 防重复触发。
  const loadingRef = useRef(false);

  // 站点切换:才重置选中分类与内容(这是用户主动切换,应回到推荐)。
  // 注意不要把 homeRaw 放进依赖:App.applyHome 的重试会多次写 homeRaw,
  // 若每次都重置,用户刚点开的分类会被弹回推荐并清空 → 表现为"分类加载不出来"。
  // 分类请求代际:selectCategory/站点切换时递增。重试链(6 次 × 700ms)期间
  // 用户再切分类/站点,旧请求迟到会用旧 tid 的数据覆盖当前视图——回来先校验。
  const guard = useAsyncGuard();
  const catGenRef = useRef(0);
  const prevSiteRef = useRef<string>('');
  const catSigRef = useRef<string>('');
  useEffect(() => {
    if (prevSiteRef.current === props.currentSite) return;
    prevSiteRef.current = props.currentSite;
    // 切站点立即清空分类:旧站点分类(如 boju 的推荐/连续剧)绝不能用在新站点,
    // 否则 tid 不匹配导致 categoryContent 返回空。等新站点的 homeRaw 到位再重建。
    // 递增分类代际:作废进行中的旧站点分类/推荐请求(迟到响应覆盖新站点数据)。
    ++catGenRef.current;
    setActiveCat('');
    setCategories([]);
    catSigRef.current = '';
    setCatItems([]);
    setFocused(null);
    setPage(1);
    setMaxPage(1);
    // 旧站点筛选条件/展开态/换一换偏移/loading 必须一并复位:
    // 否则新站点会沿用旧筛选 extend(返回空)或 loading 卡在 true。
    setFilters([]);
    setFilterSel({});
    filterSelRef.current = {};
    setFilterOpen(false);
    setRecOffset(0);
    loadingRef.current = false;
    setLoading(false);
  }, [props.currentSite]);

  // homeRaw 变化:只更新分类 tab 列表,不动选中状态。
  // 两个保护:① 归属站点必须与当前站点一致(切站点时序窗口内 homeRaw 还是旧站点的,
  // 绝不能用旧分类 tid 查新站点);② 分类签名相同则跳过,避免重试期间反复 setCategories。
  useEffect(() => {
    if (props.homeRawSite && props.homeRawSite !== props.currentSite) return;
    const cats = parseVodClasses(props.homeRaw);
    const sig = cats.map((c) => `${c.id}:${c.name}`).join('|');
    if (sig === catSigRef.current) return;
    catSigRef.current = sig;
    setCategories(cats);
  }, [props.homeRaw, props.homeRawSite, props.currentSite]);

  // 去掉"精选"tab 后:activeCat 为空即代表"推荐视图"(首页 banner 用 props.items),
  // 分类栏默认无选中项,用户点某个真实分类才切换(主流视频App做法)。
  const isRecommend = activeCat === '';
  // 推荐区优先用 props.items;薄壳站无 home list 时回退到首个分类内容(catItems)。
  const rawRec = props.items.length > 0 ? props.items : catItems;
  // 换一换:每次前进 3 部,循环轮转;focus 优先(用户选中卡片时 hero 跟随焦点)。
  const shift = rawRec.length > 0 ? recOffset % rawRec.length : 0;
  const recItems = shift > 0 ? rawRec.slice(shift).concat(rawRec.slice(0, shift)) : rawRec;
  const hero = isRecommend ? (focused ?? recItems[0]) : (focused ?? catItems[0]);

  // 分类加载:与 App.applyHome 一致带懒加载重试。切换站点后 spider 可能尚未就绪,
  // 首次 categoryContent 返回空,这里延迟重试直到拿到数据(最多 6 次约 4.2s)。
  // 异步 Promise 桥:网络在原生后台线程执行,JS 线程不阻塞,界面保持流畅。
  // 分类加载:与 App.applyHome 一致带懒加载重试。切换站点后 spider 可能尚未就绪,
  // 首次 categoryContent 返回空,这里延迟重试直到拿到数据(最多 6 次约 4.2s)。
  // 异步 Promise 桥:网络在原生后台线程执行,JS 线程不阻塞,界面保持流畅。
  const loadCategory = (tid: string, targetPage: number, append: boolean) => {
    if (!props.currentSite || !tid) return;
    const siteAtCall = props.currentSite;
    const gen = ++catGenRef.current;
    loadingRef.current = true;
    setLoading(true);
    const fetch = async (attempt: number) => {
      // 期间用户又切了站点/分类:放弃本次重试,避免旧结果覆盖新视图。
      if (gen !== catGenRef.current) { loadingRef.current = false; return; }
      const raw = await nativeCore
        .categoryContentAsync(siteAtCall, tid, String(targetPage), true, JSON.stringify(filterSelRef.current))
        .catch(() => '');
      if (gen !== catGenRef.current) return;
      // 筛选数据两个源头:①category返回的filters(标准TVBox) ②home.filters[tid](如52sofa自定义格式)。
      // 52sofa把筛选放在home里,category不返回,所以这里合并解析,按当前tid取。
      if (targetPage === 1) {
        const fromCat = parseFilters(raw);
        const fromHome = parseHomeFilters(props.homeRaw, tid);
        setFilters(fromCat.length > 0 ? fromCat : fromHome);
      } else {
        setFilters([]);
      }
      const parsed = parseVodList(raw);
      const count = readPageCount(raw);
      if (parsed.length > 0 || attempt >= 6) {
        setCatItems((prev) => (append ? prev.concat(parsed) : parsed));
        setPage(targetPage);
        setMaxPage(count > 0 ? count : targetPage);
        loadingRef.current = false;
        setLoading(false);
        return;
      }
      // 受管 timer + gen 校验:切分类/卸载后不再调度,loading 也不会卡住(P1-9)。
      const scheduled = guard.setTimeout(() => fetch(attempt + 1), 700);
      if (!guard.isValid(scheduled.gen)) guard.clearTimeout(scheduled.timer);
    };
    fetch(0);
  };

  // 薄壳 spider 的 home 常不返回 list(服务端只有 class),推荐区会空。
  // 分类就绪且推荐为空时,延迟拉取首个分类内容填充推荐,让首页有影视海报。
  // 防重复:catItems 已有内容就不再拉(旧实现每次 categories 变化都重复请求)。
  const prefetchedRef = useRef('');
  useEffect(() => {
    if (
      categories.length > 0 &&
      props.items.length === 0 &&
      props.currentSite &&
      catItems.length === 0 &&
      prefetchedRef.current !== `${props.currentSite}:${categories[0]?.id}`
    ) {
      const genAtStart = catGenRef.current;
      prefetchedRef.current = `${props.currentSite}:${categories[0]?.id}`;
      let cancelled = false;
      const timer = setTimeout(async () => {
        // 期间切了站点/分类/卸载:旧站点的推荐数据不得写入新视图。
        if (genAtStart !== catGenRef.current) return;
        const raw = await nativeCore
          .categoryContentAsync(props.currentSite, categories[0].id, '1', false, '{}')
          .catch(() => '');
        if (cancelled || genAtStart !== catGenRef.current) return;
        const parsed = parseVodList(raw);
        if (parsed.length > 0) setCatItems(parsed);
      }, 300);
      return () => {
        cancelled = true;
        clearTimeout(timer);
      };
    }
    return undefined;
  }, [categories, props.items.length, props.currentSite, catItems.length]);

  const selectCategory = (cat: HomeCategory) => {
    setFocused(null);
    setActiveCat(cat.id);
    setCatItems([]);
    // 切分类:清空旧筛选;立即从 home.filters[tid] 解析该分类筛选(如52sofa),不等category返回。
    setFilterSel({});
    filterSelRef.current = {};
    setFilterOpen(false);
    setFilters(parseHomeFilters(props.homeRaw, cat.id));
    if (cat.id) loadCategory(cat.id, 1, false);
  };

  // 点筛选项:更新选中值(同组单选,再点已选可取消),并用新 extend 重新加载分类。
  const chooseFilter = (group: CategoryFilter, value: string) => {
    const next = { ...filterSelRef.current };
    const current = next[group.key];
    if (current === value) delete next[group.key];
    else next[group.key] = value;
    filterSelRef.current = next;
    setFilterSel(next);
    setCatItems([]);
    if (activeCat) loadCategory(activeCat, 1, false);
  };

  const gridItems = isRecommend ? recItems : catItems;

  // <list> 触底自动续页:只有真实分类(page<maxPage)才发请求;
  // loadingRef 同步置位,避免 scrolltolower 在同一帧多次触发重复拉页。
  const loadMore = () => {
    if (isRecommend || loadingRef.current || page >= maxPage || !activeCat) return;
    loadCategory(activeCat, page + 1, true);
  };

  // 头部高度由 layoutchange 实测,与 App 传入的预算相减得 list 确定高度。
  const [headerHeight, onHeaderLayout] = useMeasuredHeader();
  const listHeight = Math.max(480, props.listBudgetPx - headerHeight);

  return (
    <view className="page home-page">
      <view bindlayoutchange={onHeaderLayout('header')}>
      {/* 顶部搜索入口(优酷式):点击进搜索子页,替代原底部"搜索"Tab。 */}
      <TvFocusable className="home-search" onTap={() => props.onNavigate('search')}>
        <text className="home-search__icon">🔍</text>
        <text className="home-search__ph">搜索片名、演员、导演</text>
        <text className="home-search__go">搜索 ›</text>
      </TvFocusable>

      {/* 影视分类 tab:来自 homeContent 的 class,每站数量不等(4/5/6)。
          flex 均分铺满整行,消除最后一项右侧留白(借鉴设置页导航解法)。 */}
      {categories.length > 0 ? (
        props.isTv ? (
          /* 大屏:普通 view 下 flex:1 均分生效,分类铺满整行、无右侧留白 */
          <view className="category-bar">
            {categories.map((cat) => (
              <TvFocusable
                key={cat.id}
                className={`category-chip ${activeCat === cat.id ? 'category-chip--active' : ''}`}
                onTap={() => selectCategory(cat)}
              >
                <text className="category-chip__text">{cat.name}</text>
              </TvFocusable>
            ))}
            {!isRecommend && filters.length > 0 ? (
              <TvFocusable className={`category-chip filter-toggle ${filterOpen ? 'filter-toggle--active' : ''}`} onTap={() => setFilterOpen((v) => !v)}>
                <view className="filter-toggle__icon">
                  <view className="filter-toggle__line filter-toggle__line--1" />
                  <view className="filter-toggle__line filter-toggle__line--2" />
                  <view className="filter-toggle__line filter-toggle__line--3" />
                </view>
              </TvFocusable>
            ) : null}
          </view>
        ) : (
          /* 手机:分类横滑,筛选图标绝对定位固定在右端紧挨可见区 */
          <view className="category-row">
            <scroll-view className="category-bar" scroll-x="true">
              {categories.map((cat) => (
                <TvFocusable
                  key={cat.id}
                  className={`category-chip ${activeCat === cat.id ? 'category-chip--active' : ''}`}
                  onTap={() => selectCategory(cat)}
                >
                  <text className="category-chip__text">{cat.name}</text>
                </TvFocusable>
              ))}
              {/* 占位:给右端筛选图标留出空间,最后分类不被遮挡 */}
              {!isRecommend && filters.length > 0 ? <view className="category-filter-spacer" /> : null}
            </scroll-view>
            {!isRecommend && filters.length > 0 ? (
              <TvFocusable className={`filter-toggle ${filterOpen ? 'filter-toggle--active' : ''}`} onTap={() => setFilterOpen((v) => !v)}>
                <view className="filter-toggle__icon">
                  <view className="filter-toggle__line filter-toggle__line--1" />
                  <view className="filter-toggle__line filter-toggle__line--2" />
                  <view className="filter-toggle__line filter-toggle__line--3" />
                </view>
              </TvFocusable>
            ) : null}
          </view>
        )
      ) : null}

      {/* 影视分类条件筛选:点分类栏筛选图标才展开(默认收起) */}
      {!isRecommend && filterOpen && filters.length > 0 ? (
        <view className="filter-bar">
          {filters.map((g) => (
            <view className="filter-group" key={g.key}>
              <text className="filter-group__name">{g.name}</text>
              <scroll-view className="filter-group__values" scroll-x="true">
                {Object.keys(g.values).map((name) => (
                  <TvFocusable
                    key={name}
                    className={`filter-chip ${filterSel[g.key] === g.values[name] ? 'filter-chip--active' : ''}`}
                    onTap={() => chooseFilter(g, g.values[name])}
                  >
                    <text className="filter-chip__text">{name}</text>
                  </TvFocusable>
                ))}
              </scroll-view>
            </view>
          ))}
        </view>
      ) : null}

      {isRecommend && hero ? (
        <view className="hero">
          <image src={nativeCore.imageUrl(hero.poster)} className="hero__bg" mode="aspectFill" />
          <view className="hero__scrim" />
          <view className="hero__content">
            <text className="hero__title" text-maxline="1">{hero.title}</text>
            <text className="hero__desc" text-maxline="2">{hero.desc ?? hero.remarks ?? ''}</text>
            <TvFocusable className="hero__play" onTap={() => props.onOpenDetail(hero)}>
              <text className="hero__play-text">查看详情</text>
            </TvFocusable>
          </view>
        </view>
      ) : null}

      </view>

      <view className={props.multiRow ? 'media-row media-row--multi' : 'media-row'}>
        <view className="section-head">
          <text className="section-title">
            {isRecommend
              ? '今日给您的专属推荐'
              : categories.find((c) => c.id === activeCat)?.name ?? '分类'}
          </text>
          {isRecommend && rawRec.length > 3 ? (
            <TvFocusable className="section-refresh" onTap={() => setRecOffset((n) => n + 3)}>
              <text className="section-refresh__text">换一换 ↻</text>
            </TvFocusable>
          ) : null}
        </view>
        {/* A6:Lynx <list> 原生回收复用。全部数据交给 list,视口外平台视图自动回收;
            span-count 与 App 的 cols-N 同源,触底自动拉下一页。 */}
        {props.active !== false && gridItems.length > 0 && listHeight > 0 ? (
          <list
            id="home-card-list"
            className="card-list"
            style={{ height: `${listHeight}px` }}
            scroll-y="true"
            list-type="flow"
            span-count={props.columns}
            preload-buffer-count={4}
            lower-threshold-item-count={props.columns * 2}
            bindscrolltolower={loadMore}
            {...({ 'list-main-axis-gap': 16, 'list-cross-axis-gap': 16 } as any)}
          >
            {gridItems.map((item) => (
              <list-item
                key={`${activeCat}:${item.id}`}
                item-key={`${activeCat}:${item.id}`}
                className="card-list-item"
              >
                <MediaCard
                  item={item}
                  onTap={props.onOpenDetail}
                  onFocus={setFocused}
                />
              </list-item>
            ))}
          </list>
        ) : null}
        {isRecommend && gridItems.length === 0 ? (
          <view className="home-empty">
            <text className="empty-hint">还没有影视数据,请先在设置中配置订阅地址</text>
            <TvFocusable className="pill" onTap={() => props.onNavigate('settings')}>
              <text className="pill__text">去设置配置</text>
            </TvFocusable>
          </view>
        ) : null}
        {!isRecommend && gridItems.length > 0 && page < maxPage ? (
          <TvFocusable className="load-more" onTap={loadMore}>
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
