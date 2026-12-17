import { useEffect, useRef, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { WordCloud } from '../components/WordCloud.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { useMeasuredHeader } from '../hooks/useMeasuredHeader.js';
import { parseVodList, sortSearchResults, splitWords } from '../types.js';
import type { MediaItem, SiteInfo } from '../types.js';

interface SearchPageProps {
  sites: SiteInfo[];
  currentSite: string;
  /** 聚合搜索:遍历所有可搜索站点 */
  fastSearch: boolean;
  /** 搜索展示:true 缩略图网格 / false 文字列表(对齐旧 SEARCH_VIEW) */
  searchThumb?: boolean;
  /** 远程搜索词(原生 Web 服务下发);seq 变化即触发一次搜索 */
  externalQuery?: string;
  externalQuerySeq?: number;
  /** 页面是否可见。隐藏时递增搜索代际,让在途响应失效(离开页面取消机制)。 */
  active?: boolean;
  /** <list list-type="flow"> 的列数,由 App 依屏幕短边计算(与 CSS cols-N 一致) */
  columns: number;
  /** App 预算的 list 高度(CSS px),已扣除底栏与页面 padding */
  listBudgetPx: number;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
}

/**
 * 搜索页(设计:控制面板 + 结果区双栏)。
 * - 顶部一条跨栏的搜索源选择器,一眼可见当前模式/站点。
 * - 左栏控制面板:搜索框置顶保证首屏可见;历史/猜词/分词用 WordCloud 折叠分组。
 * - 右栏结果区:状态提示与结果网格对齐,只在此处显示一次,不再分散两处。
 * - 性能:全并行异步搜索 + 400ms 节流刷新 + 60 条分批渲染 + 代际校验防串台。
 */
export function SearchPage(props: SearchPageProps) {
  const [keyword, setKeyword] = useState('');
  const [results, setResults] = useState<MediaItem[]>([]);
  const [searched, setSearched] = useState(false);
  const [words, setWords] = useState<string[]>([]);
  const [history, setHistory] = useState<string[]>([]);
  const [status, setStatus] = useState('');
  const [sourceOpen, setSourceOpen] = useState(false);
  // 搜索源模式:null=沿用 props.fastSearch 默认;'__all__'=快速搜索(聚合全部站点);
  // 其它=指定单站。让"快速搜索"成为搜索页内可见可切的一等功能(对齐旧 FastSearchActivity)。
  const [sourceMode, setSourceMode] = useState<string | null>(null);
  // 输入框打字只更新 ref,不触发整页 setState(搜索页词云/榜单节点多,
  // 每输入一个字符重渲染整页会明显卡顿);确认/点搜索时再取当前值。
  const keywordRef = useRef('');

  // 三态:null=不指定(跟随 App 的 currentSite/fastSearch 默认配置);
  // '__all__'=显式指定"全部站点"聚合搜索;其它 key=显式指定单站。
  const isDefault = sourceMode === null;
  const isFast = sourceMode === '__all__' || (isDefault && props.fastSearch);
  const siteKey = sourceMode && sourceMode !== '__all__'
    ? sourceMode
    : (props.currentSite || props.sites[0]?.key || '');
  const site = props.sites.find((s) => s.key === siteKey);
  const searchableCount = props.sites.filter((s) => s.searchable !== 0).length;
  // 紧凑标签:搜索源只是次要信息,一行内短文案即可,不抢占首屏。
  const sourceLabel = isDefault
    ? (props.fastSearch ? `快速 · 全部 ${searchableCount} 站` : (site?.name ?? '当前站点'))
    : isFast
      ? `全部 ${searchableCount} 站`
      : (site?.name ?? siteKey ?? '站点');

  useEffect(() => {
    setHistory(nativeCore.getSearchWords());
  }, []);

  // 猜你想搜:历史词派生(如"流浪地球"->"流浪地球2")+ 内置热词,去重取前 10。
  const guessWords = buildGuessWords(history);

  // 搜索代际:连续搜索(词A未完成又搜词B)时,A 的迟到响应会用旧闭包 merged
  // 覆盖 B 的结果。每次 searchWord 递增,响应回来先校验,过期即弃。
  // 离开页面(active=false)同样递增,让在途请求回调全部作废——页面保活不卸载,
  // 这是唯一可行的"离开即取消"(原生异步桥无法真正 abort,但丢弃响应等效)。
  const searchSeqRef = useRef(0);
  const activeRef = useRef(props.active !== false);
  useEffect(() => {
    const nowActive = props.active !== false;
    if (!nowActive && activeRef.current) {
      searchSeqRef.current += 1;
      setStatus('');
    }
    activeRef.current = nowActive;
  }, [props.active]);

  // A6:结果列表交给 Lynx <list> 原生回收复用,不再 JS 分批/点"加载更多"。
  // 快速搜索 12 站 × 多词可达数百条,list 只为视口内条目创建平台视图。

  const searchWord = (word: string) => {
    const w = word.trim();
    if (!w) return;
    const seq = ++searchSeqRef.current;
    keywordRef.current = w;
    setKeyword(w);
    nativeCore.addSearchWord(w);
    setHistory(nativeCore.getSearchWords());
    // 快速模式下按分词词云展开搜索词,普通模式直接搜整词。
    const terms = isFast ? splitWords(w) : [w];
    setWords(terms);

    const targets: SiteInfo[] = isFast
      ? props.sites.filter((s) => s.searchable !== 0)
      : site ? [site] : [];
    if (targets.length === 0) {
      setStatus('请先在设置中配置订阅地址');
      setSearched(true);
      return;
    }

    // 全并行异步搜索:词×站点所有组合同时在原生后台线程跑,JS 线程零阻塞。
    const pairs = terms.flatMap((term) => targets.map((target) => ({ term, target })));
    let done = 0;
    let lastFlush = 0;
    setSearched(true);
    setResults([]);
    setStatus(`正在搜索 0/${pairs.length} …`);
    const merged: MediaItem[] = [];
    // 刷新节流:每完成一个任务就全量排序+setResults会造成数十次全列表重渲染,
    // 节流到 400ms 一次;被新搜索取代(代际变化)时直接丢弃本次所有回调。
    const flush = (force: boolean) => {
      if (seq !== searchSeqRef.current) return;
      const now = Date.now();
      if (!force && now - lastFlush < 400) return;
      lastFlush = now;
      const sorted = sortSearchResults(merged, w);
      setResults(sorted);
      setStatus(
        done >= pairs.length
          ? `找到 ${sorted.length} 条结果 · ${targets.length} 个站点`
          : `正在搜索 ${done}/${pairs.length} …`
      );
    };
    // 并发池限流(代码审查P1-8):词数×站点可达数十个并发请求同时压原生线程,
    // 限制同时 6 个在途,完成后自动取下一个,总完成数与进度语义不变。
    const MAX_CONCURRENT = 6;
    let cursor = 0;
    const runNext = (): Promise<void> => {
      if (seq !== searchSeqRef.current || cursor >= pairs.length) return Promise.resolve();
      const { term, target } = pairs[cursor++];
      return nativeCore
        .searchContentAsync(target.key, term, isFast, '1')
        .catch(() => '')
        .then((raw) => {
          if (seq !== searchSeqRef.current) return;
          for (const item of parseVodList(raw)) {
            merged.push({ ...item, siteKey: target.key, siteName: target.name });
          }
        })
        .finally(() => {
          done += 1;
          flush(false);
          return runNext();
        });
    };
    Promise.all(Array.from({ length: Math.min(MAX_CONCURRENT, pairs.length) }, () => runNext())).then(() => {
      if (seq !== searchSeqRef.current) return;
      done = pairs.length;
      flush(true);
    });
  };

  // 远程搜索:externalQuerySeq 变化时自动执行一次搜索(原生 Web 服务下发的关键词)。
  const handledRemoteSeq = useRef<number>(-1);
  useEffect(() => {
    const seq = props.externalQuerySeq ?? 0;
    const word = props.externalQuery ?? '';
    if (seq > 0 && seq !== handledRemoteSeq.current && word) {
      handledRemoteSeq.current = seq;
      searchWord(word);
    }
  }, [props.externalQuerySeq]);

  const searchableSites = props.sites.filter((s) => s.searchable !== 0).slice(0, 12);

  // 头部(搜索框+搜索源+状态行)高度由 layoutchange 实测,预算减去它即 list 高度。
  const [headerHeight, onHeaderLayout] = useMeasuredHeader();
  const listHeight = Math.max(480, props.listBudgetPx - headerHeight);

  // 搜索框组件:首屏与结果页共用,始终置顶为第一优先级(对齐主流视频 App)。
  const searchBar = (
    <view className="search-bar">
      <input
        className="search-input"
        placeholder="输入片名、演员搜索"
        placeholder-color="#8B95A5"
        default-value={keyword}
        bindinput={(e: any) => { keywordRef.current = e.detail?.value ?? ''; }}
        bindconfirm={() => searchWord(keywordRef.current)}
      />
      <TvFocusable className="search-button" onTap={() => searchWord(keywordRef.current)}>
        <text className="search-button__text">搜索</text>
      </TvFocusable>
      <TvFocusable className="remote-search-button" onTap={() => nativeCore.showRemoteSearchQr()}>
        <text className="remote-search-button__text">远程搜索</text>
      </TvFocusable>
    </view>
  );

  // 搜索源选择器:收起为紧凑一行,放在搜索框下方,不再抢占首屏大块空间。
  const sourcePicker = (
    <view className="search-source">
      <TvFocusable className="search-source__toggle" onTap={() => setSourceOpen(!sourceOpen)}>
        <text className="search-source__label">范围</text>
        <text className="search-source__current" text-maxline="1">{sourceLabel}</text>
        <text className="search-source__arrow">{sourceOpen ? '▴' : '▾'}</text>
      </TvFocusable>
      {sourceOpen ? (
        <view className="search-source__list">
          {/* 不指定:回到默认态,跟随 App 的 currentSite/fastSearch 配置 */}
          <TvFocusable
            className={`site-chip ${isDefault ? 'site-chip--active' : ''}`}
            onTap={() => {
              setSourceMode(null);
              setSearched(false);
              setSourceOpen(false);
            }}
          >
            <text className="site-chip__text" text-maxline="1">不指定（跟随默认）</text>
          </TvFocusable>
          <TvFocusable
            className={`site-chip ${!isDefault && isFast ? 'site-chip--active' : ''}`}
            onTap={() => {
              setSourceMode('__all__');
              setSearched(false);
              setSourceOpen(false);
            }}
          >
            <text className="site-chip__text" text-maxline="1">快速搜索（全部站点）</text>
          </TvFocusable>
          {searchableSites.map((s) => (
            <TvFocusable
              key={s.key}
              className={`site-chip ${!isDefault && !isFast && siteKey === s.key ? 'site-chip--active' : ''}`}
              onTap={() => {
                setSourceMode(s.key);
                props.onSwitchSite(s.key);
                setSearched(false);
                setSourceOpen(false);
              }}
            >
              <text className="site-chip__text" text-maxline="1">{s.name}</text>
            </TvFocusable>
          ))}
        </view>
      ) : null}
    </view>
  );

  // 未搜索首屏的推荐区:热搜榜(优酷式带序号) + 历史/猜词/分词折叠组。
  const discoverPanel = (
    <view className="search-discover">
      {/* 优酷式热搜榜:带 01/02/03 序号 + 热度标记,点击即搜 */}
      <view className="hot-rank">
        <view className="hot-rank__head">
          <text className="hot-rank__title">热搜榜</text>
          <text className="hot-rank__more">实时热点 ›</text>
        </view>
        {DISCOVER_WORDS.slice(0, 6).map((w, i) => (
          <TvFocusable
            key={`hot-${w}`}
            className="hot-rank__row"
            onTap={() => searchWord(w)}
          >
            <text className={`hot-rank__no ${i < 3 ? 'hot-rank__no--top' : ''}`}>
              {String(i + 1).padStart(2, '0')}
            </text>
            <text className="hot-rank__word" text-maxline="1">{w}</text>
            {i < 2 ? <text className="hot-rank__tag">热</text> : null}
          </TvFocusable>
        ))}
      </view>
      <WordCloud
        label="搜索发现"
        words={DISCOVER_WORDS}
        variant="guess"
        onWordTap={searchWord}
      />
      <WordCloud
        label="搜索历史"
        words={history}
        variant="history"
        collapsible
        defaultExpanded
        limit={12}
        onWordTap={searchWord}
        onClear={() => {
          nativeCore.clearSearchWords();
          setHistory([]);
        }}
      />
      <WordCloud
        label="猜你想搜"
        words={guessWords.filter((w) => !DISCOVER_WORDS.includes(w))}
        variant="guess"
        collapsible
        defaultExpanded={false}
        onWordTap={searchWord}
      />
      <WordCloud
        label="分词"
        words={words}
        variant="words"
        collapsible
        defaultExpanded={false}
        onWordTap={searchWord}
      />
    </view>
  );

  // 搜索结果区:状态 + 网格,铺满可用空间。
  const resultPanel = (
    <view className="search-main">
      {props.externalQuerySeq && props.externalQuerySeq > 0 ? (
        <text className="remote-hint">{`远程搜索:${props.externalQuery ?? ''}`}</text>
      ) : null}
      <view bindlayoutchange={onHeaderLayout('hint')}>
        <text className="search-hint">{status}</text>
      </view>
      {/* A6:数百条结果交给 <list> 回收复用;缩略图走 flow 多列,文字模式走 single 单列。 */}
      {props.active !== false && results.length > 0 && listHeight > 0 ? (
        <list
          id="search-result-list"
          className="card-list"
          style={{ height: `${listHeight}px` }}
          scroll-y="true"
          list-type={props.searchThumb ? 'flow' : 'single'}
          span-count={props.searchThumb ? props.columns : 1}
          preload-buffer-count={4}
          {...({
            'list-main-axis-gap': props.searchThumb ? 14 : 0,
            'list-cross-axis-gap': props.searchThumb ? 14 : 0,
          } as any)}
        >
          {results.map((item) => (
            <list-item
              key={`${item.siteKey}:${item.id}`}
              item-key={`${item.siteKey}:${item.id}`}
              className="card-list-item"
            >
              {props.searchThumb ? (
                <MediaCard
                  item={item}
                  badge={item.siteName}
                  onTap={props.onOpenDetail}
                />
              ) : (
                <TvFocusable
                  className="search-list-row"
                  onTap={() => props.onOpenDetail(item)}
                >
                  <text className="search-list-row__title" text-maxline="1">{item.title}</text>
                  <text className="search-list-row__sub" text-maxline="1">{item.remarks || item.year || item.siteName || ''}</text>
                </TvFocusable>
              )}
            </list-item>
          ))}
        </list>
      ) : null}
      {searched && results.length === 0 ? (
        <text className="empty-hint">没有找到相关内容</text>
      ) : null}
    </view>
  );

  return (
    <view className="page search-page">
      {props.sites.length > 0 ? (
        <view className={searched ? 'search-layout search-layout--result' : 'search-layout'}>
          {/* 顶部:搜索框置顶(第一优先级)+ 紧凑搜索源,跨栏共用。 */}
          <view className="search-top" bindlayoutchange={onHeaderLayout('top')}>
            {searchBar}
            {sourcePicker}
          </view>

          {/* 未搜索:搜索发现/历史;已搜索:结果。二者互斥,不叠加空白面板。 */}
          {searched ? resultPanel : discoverPanel}
        </view>
      ) : (
        <text className="empty-hint">请先在设置中配置订阅地址</text>
      )}
    </view>
  );
}

/** 搜索发现:主流视频 App 首屏的推荐热词,无历史时也有内容可点。 */
const DISCOVER_WORDS = ['热播电影', '最新电视剧', '综艺', '动漫', '经典港片', '科幻大片'];

/** 猜你想搜:由历史词派生续集/全集候选,叠加内置热词,去重后取前 10。 */
function buildGuessWords(history: string[]): string[] {
  const out: string[] = [];
  const push = (w: string) => {
    const t = w.trim();
    if (t && t.length <= 20 && !out.includes(t) && !history.includes(t)) out.push(t);
  };
  for (const h of history.slice(0, 6)) {
    push(`${h}2`);
    push(`${h} 全集`);
  }
  DISCOVER_WORDS.forEach(push);
  return out.slice(0, 10);
}
