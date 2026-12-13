import { useEffect, useRef, useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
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
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
}

/**
 * 搜索页:对齐旧工程 SearchActivity + FastSearchActivity。
 * - 搜索历史词(点击即搜)、快捷分词词云(片名 -> 分词 -> 逐词搜)
 * - 相关性排序(SearchHelper.sortSearchResults)
 * - 站点选择 + 聚合搜索(遍历所有可搜索站点)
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

  const isFast = sourceMode === '__all__' || (sourceMode === null && props.fastSearch);
  const siteKey = sourceMode && sourceMode !== '__all__'
    ? sourceMode
    : (props.currentSite || props.sites[0]?.key || '');
  const site = props.sites.find((s) => s.key === siteKey);
  const sourceLabel = isFast
    ? `快速搜索 · 全部 ${props.sites.filter((s) => s.searchable !== 0).length} 个站点`
    : (site?.name ?? siteKey ?? '选择站点');

  useEffect(() => {
    setHistory(nativeCore.getSearchWords());
  }, []);

  // 猜你想搜:历史词派生(如"流浪地球"->"流浪地球2")+ 内置热词,去重取前 10。
  const guessWords = buildGuessWords(history);

  // 搜索代际:连续搜索(词A未完成又搜词B)时,A 的迟到响应会用旧闭包 merged
  // 覆盖 B 的结果。每次 searchWord 递增,响应回来先校验,过期即弃。
  const searchSeqRef = useRef(0);
  // 分批渲染:快速搜索 12 站 × 多词可达数百条,一次性渲染数百张海报卡
  // (image+text+命中层)会让 Lynx 布局线程长时间阻塞。先渲首批,其余点"加载更多"。
  const RENDER_BATCH = 60;
  const [shownCount, setShownCount] = useState(RENDER_BATCH);

  const searchWord = (word: string) => {
    const w = word.trim();
    if (!w) return;
    const seq = ++searchSeqRef.current;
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
    // 旧实现串行同步阻塞,12 站 × 多词一次点击能卡住界面十几秒。
    const pairs = terms.flatMap((term) => targets.map((target) => ({ term, target })));
    let done = 0;
    let lastFlush = 0;
    setSearched(true);
    setResults([]);
    setStatus(`正在搜索 0/${pairs.length} …`);
    setShownCount(RENDER_BATCH);
    const merged: MediaItem[] = [];
    // 刷新节流:旧实现每完成一个任务就全量排序+setResults,
    // 数百条结果 × 数十个任务 = 数十次全列表重渲染。节流到 400ms 一次。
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
    const jobs = pairs.map(({ term, target }) =>
      nativeCore
        .searchContentAsync(target.key, term, isFast, '1')
        .catch(() => '')
        .then((raw) => {
          for (const item of parseVodList(raw)) {
            merged.push({ ...item, siteKey: target.key, siteName: target.name });
          }
        })
        .finally(() => {
          done += 1;
          flush(false);
        })
    );
    Promise.all(jobs).then(() => {
      done = pairs.length;
      // 相关性排序:完全匹配/前缀优先,全部结果保留;终态强制刷新一次。
      flush(true);
    });
  };

  // 远程搜索:externalQuerySeq 变化时自动执行一次搜索(原生 Web 服务下发的关键词)。
  // 用 ref 记录已处理的 seq,避免同一次下发被重复执行。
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

  return (
    <view className="page search-page">
      {props.sites.length > 0 ? (
        <view className="search-layout">
          {/* 搜索控制区:大屏左栏,小屏全宽;状态/结果区始终在右/下方 */}
          <view className="search-side">
            <view className="search-source">
              <TvFocusable className="search-source__toggle" onTap={() => setSourceOpen(!sourceOpen)}>
                <text className="search-source__label">{isFast ? '模式' : '搜索源'}</text>
                <text className="search-source__current" text-maxline="1">{sourceLabel}</text>
                <text className="search-source__arrow">{sourceOpen ? '▴' : '▾'}</text>
              </TvFocusable>
              {sourceOpen ? (
                <view className="search-source__list">
                  <TvFocusable
                    className={`site-chip ${isFast ? 'site-chip--active' : ''}`}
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
                      className={`site-chip ${!isFast && siteKey === s.key ? 'site-chip--active' : ''}`}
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

            {/* 远程搜索反馈:原生 /action do=search 下发词后,状态就地可见,
                不再需要滚动到下方结果区才知道是否触发(实测痛点)。 */}
            {props.externalQuerySeq && props.externalQuerySeq > 0 ? (
              <text className="remote-hint">{`远程搜索:${props.externalQuery ?? ''}`}</text>
            ) : null}
            {searched ? <text className="search-hint">{status}</text> : null}
            <view className="search-bar">
              <input
                className="search-input"
                placeholder="输入片名搜索"
                placeholder-color="#8B95A5"
                default-value={keyword}
                bindinput={(e: any) => setKeyword(e.detail?.value ?? '')}
                bindconfirm={() => searchWord(keyword)}
              />
              <TvFocusable className="search-button" onTap={() => searchWord(keyword)}>
                <text className="search-button__text">搜索</text>
              </TvFocusable>
            </view>

            {history.length > 0 ? (
              <view className="word-cloud">
                <text className="word-cloud__label">历史</text>
                <view className="word-cloud__items">
                  {history.slice(0, 12).map((h, i) => (
                    <TvFocusable key={`${h}-${i}`} className="word-chip" onTap={() => searchWord(h)}>
                      <text className="word-chip__text" text-maxline="1">{h}</text>
                    </TvFocusable>
                  ))}
                  <TvFocusable className="word-chip word-chip--clear" onTap={() => {
                    nativeCore.clearSearchWords();
                    setHistory([]);
                  }}>
                    <text className="word-chip__text">清空</text>
                  </TvFocusable>
                </view>
              </view>
            ) : null}

            {guessWords.length > 0 ? (
              <view className="word-cloud">
                <text className="word-cloud__label">猜你想搜</text>
                <view className="word-cloud__items">
                  {guessWords.map((g, i) => (
                    <TvFocusable key={`guess-${g}-${i}`} className="word-chip word-chip--guess" onTap={() => searchWord(g)}>
                      <text className="word-chip__text" text-maxline="1">{g}</text>
                    </TvFocusable>
                  ))}
                </view>
              </view>
            ) : null}

            {words.length > 0 ? (
              <view className="word-cloud">
                <text className="word-cloud__label">分词</text>
                <view className="word-cloud__items">
                  {words.map((w, i) => (
                    <TvFocusable key={`${w}-${i}`} className="word-chip" onTap={() => searchWord(w)}>
                      <text className="word-chip__text" text-maxline="1">{w}</text>
                    </TvFocusable>
                  ))}
                </view>
              </view>
            ) : null}
          </view>

          <view className="search-main">
            {searched ? <text className="search-hint">{status}</text> : null}
            {!searched && results.length === 0 ? (
              <view className="search-empty">
                <text className="search-empty__title">输入片名开始搜索</text>
                <text className="search-empty__sub">默认快速搜索全部站点；点历史词或“猜你想搜”可直接搜索</text>
              </view>
            ) : null}
            <view className={props.searchThumb ? 'search-results' : 'search-results search-results--list'}>
              {results.slice(0, shownCount).map((item) => (
                props.searchThumb ? (
                  <MediaCard
                    key={`${item.siteKey}:${item.id}`}
                    item={item}
                    badge={item.siteName}
                    onTap={props.onOpenDetail}
                  />
                ) : (
                  <TvFocusable
                    key={`${item.siteKey}:${item.id}`}
                    className="search-list-row"
                    onTap={() => props.onOpenDetail(item)}
                  >
                    <text className="search-list-row__title" text-maxline="1">{item.title}</text>
                    <text className="search-list-row__sub" text-maxline="1">{item.remarks || item.year || item.siteName || ''}</text>
                  </TvFocusable>
                )
              ))}
            </view>
            {results.length > shownCount ? (
              <TvFocusable
                className="load-more"
                onTap={() => setShownCount((n) => n + RENDER_BATCH)}
              >
                <text className="load-more__text">{`加载更多（${shownCount}/${results.length}）`}</text>
              </TvFocusable>
            ) : null}
            {searched && results.length === 0 ? (
              <text className="empty-hint">没有找到相关内容</text>
            ) : null}
          </view>
        </view>
      ) : (
        <text className="empty-hint">请先在设置中配置订阅地址</text>
      )}
    </view>
  );
}

/** 猜你想搜:由历史词派生续集/全集候选,叠加内置热词,去重后取前 10。 */
function buildGuessWords(history: string[]): string[] {
  const HOT = ['热门电影', '最新电视剧', '动漫', '综艺'];
  const out: string[] = [];
  const push = (w: string) => {
    const t = w.trim();
    if (t && t.length <= 20 && !out.includes(t) && !history.includes(t)) out.push(t);
  };
  for (const h of history.slice(0, 6)) {
    push(`${h}2`);
    push(`${h} 全集`);
  }
  HOT.forEach(push);
  return out.slice(0, 10);
}
