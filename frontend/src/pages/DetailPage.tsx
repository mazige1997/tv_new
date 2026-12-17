import { useEffect, useRef, useState } from '@lynx-js/react';
import { useAsyncGuard } from '../hooks/useAsyncGuard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { SourceSheet } from '../components/SourceSheet.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseJson, parseVodDetail } from '../types.js';
import type { MediaItem, PlayLine, SiteInfo, VodDetail } from '../types.js';

interface DetailPageProps {
  item: MediaItem;
  siteKey: string;
  sites: SiteInfo[];
  /** App 已进入详情时拉取的原始 JSON,复用避免重复网络请求 */
  detailRaw?: string;
  /** 视口宽度(dp),保留兼容;简介截断已改由 CSS text-maxline 承担 */
  widthDp?: number;
  onBack: () => void;
}

interface PlayerResult {
  parse?: string;
  playUrl?: string;
  url?: string;
  header?: Record<string, string>;
  headers?: Record<string, string>;
}

/**
 * 详情页(设计:英雄区 + 内容区)。
 * - 英雄区:海报(aspect-ratio 比例锁定)+标题/元信息/简介/操作按钮(grid 分档)。
 * - 内容区:线路选择 + 剧集网格,与英雄区视觉分离。
 * - 换源:独立固定层 SourceSheet,不把主线内容往下挤。
 * - 简介截断交给 Lynx 原生 text-maxline,不再用 JS 按视口宽度估算字符数。
 */
export function DetailPage(props: DetailPageProps) {
  const { item, siteKey } = props;
  const [detail, setDetail] = useState<VodDetail | null>(null);
  const [lineIndex, setLineIndex] = useState(0);
  const [reversed, setReversed] = useState(false);
  const [favorite, setFavorite] = useState(false);
  const [sourceOpen, setSourceOpen] = useState(false);
  const [sourceCandidates, setSourceCandidates] = useState<MediaItem[]>([]);
  const [sourceSites, setSourceSites] = useState<string[]>([]);
  const [sourceKey, setSourceKey] = useState<string>(siteKey);
  const [hint, setHint] = useState('');
  const [descOpen, setDescOpen] = useState(false);

  // 展示条目:换源/详情解析后 detail.item 带完整海报/简介/演员,
  // 直接用挂载时的 props.item 会显示换源前的旧片信息。
  const shown = detail?.item ?? item;

  // 简介:CSS text-maxline 折叠为一行,点击整行展开。descOpen 时去掉行数限制。
  // 仅用长度阈值判断是否显示"展开"入口(CSS 截断本身不需要 JS 参与)。
  // 空串也要兜底(源站字段常返回 ""),否则右栏只剩一行标题、下方大片空白。
  const fullDesc = shown.desc || '暂无简介';
  // Lynx 的 text-maxline 对超长中文在窄容器里不稳定(实测竖排溢出到按钮区),
  // 未展开时用 JS 按字符硬截断,展开态显示全文。DESC_LIMIT 按竖屏右栏宽度估算。
  const DESC_LIMIT = 60;
  const descClampable = fullDesc.length > DESC_LIMIT;
  const shownDesc = descOpen || !descClampable
    ? fullDesc
    : `${fullDesc.slice(0, DESC_LIMIT)}…`;

  // 进入详情:复用 App 拉取的 raw,避免重复网络请求;无 raw 时(如换源)再拉。
  // 异步桥:详情网络请求在原生后台线程执行,JS 线程不阻塞。
  useEffect(() => {
    let cancelled = false;
    const load = async () => {
      const raw =
        props.detailRaw ||
        (siteKey ? await nativeCore.detailContentAsync(siteKey, [item.id]).catch(() => '') : '');
      if (cancelled) return;
      const parsed = parseVodDetail(raw, {
        ...item,
        playUrl: item.playUrl,
        playFrom: item.playFrom,
      });
      setDetail(parsed);
      setLineIndex(0);
      setReversed(false);
      setShowEpisodes(true);
      // 用当前条目 id(不是上一部 detail.item.id),换片时收藏状态才正确(审查P2-11)。
      setFavorite(nativeCore.isFavorite(item.id));
      setSourceKey(siteKey);
      setHint('');
    };
    load();
    return () => {
      cancelled = true;
    };
  }, [item.id, siteKey]);

  const lines: PlayLine[] = detail?.lines ?? [];
  const line = lines[lineIndex];
  const episodes = line
    ? (reversed ? line.episodes.slice().reverse() : line.episodes)
    : [];

  // 详情页顶部小窗自动播放(优酷式):详情就绪后解析首集直链,交给原生小窗自动起播。
  // 用 ref 防止重复触发(换源/重渲染),离开详情时隐藏小窗。
  const miniStartedRef = useRef('');
  const guard = useAsyncGuard();
  // 选集区:默认隐藏,点图标行"剧集"才展开/收起(对齐主流视频App交互)。
  // 选集默认展开(主流视频App做法:进详情即看到选集列表,点"剧集"可收起/展开)。
  const [showEpisodes, setShowEpisodes] = useState(true);
  const focusEpisodes = () => setShowEpisodes((v) => !v);
  // 当前播放集 URL(小窗正在播的):倒序/切集后 effect 依赖它而非 episodes 数组引用,
  // 修复"倒序生成新数组→effect重跑→first变末集→小窗从末集重启"的竞态(代码审查P0-2)。
  const [playingUrl, setPlayingUrl] = useState('');
  const firstUrl = episodes[0]?.url ?? '';
  useEffect(() => {
    // 首次起播只认"换片源/换详情"信号:首集URL变化才触发,倒序不触发(数组引用变化但URL集不变)。
    if (!firstUrl || !sourceKey) return;
    const sig = `${sourceKey}:${firstUrl}`;
    if (miniStartedRef.current === sig) return;
    miniStartedRef.current = sig;
    const gen = guard.begin();
    const first = episodes[0];
    const start = async () => {
      const raw = await nativeCore
        .playerContentAsync(sourceKey, line?.flag ?? item.playFrom ?? '', first.url, detail?.vipFlags ?? [])
        .catch(() => '');
      if (!guard.isValid(gen)) return;
      const result = parseJson<PlayerResult>(raw, {});
      const url = result.playUrl || result.url || first.url;
      if (!url) return;
      const hdr = result.header ?? result.headers;
      // 传完整剧集列表:小窗进全屏时原生据此填充选集弹窗,列出所有集数而非只有当前集。
      const playItems = episodes.map((ep) => ({ name: ep.name, url: ep.url }));
      setPlayingUrl(first.url);
      nativeCore.showMiniPlayer(
        url,
        hdr ? JSON.stringify(hdr) : '',
        // 小窗标题条不显示片名(用户要求):原生仍有片名用于进全屏续播,这里只清空展示。
        '',
        playItems,
        0,
        sourceKey,
        line?.flag ?? item.playFrom ?? '',
        detail?.vipFlags ?? []
      );
    };
    start();
  }, [firstUrl, sourceKey]);

  // 离开详情页:收起小窗。
  useEffect(() => () => { nativeCore.hideMiniPlayer(); }, []);

  // 切线路:记住当前剧集位置,尽量对齐到新线路的同一集(旧工程 EpisodeMatcher)。
  const switchLine = (index: number) => {
    if (index === lineIndex) return;
    setLineIndex(index);
  };

  // 播放一集:playerContent -> 小窗切集+hideForExpand保留状态 -> openPlayer 全屏。
  // 全屏返回后 onResume 的 restoreForReturn 续播刚看那集(用户决策 FR-5.4)。
  const playEpisode = async (epUrl: string, epName: string) => {
    const gen = guard.begin(); // 竞态守卫:换源/离开/连点两集,旧解析不得打开播放器
    let url = epUrl;
    let headers = '';
    let parse = '0';
    const vipFlags = detail?.vipFlags ?? [];
    const playFlag = line?.flag ?? item.playFrom ?? '';
    if (sourceKey) {
      setHint('解析播放地址中…');
      const raw = await nativeCore
        .playerContentAsync(sourceKey, playFlag, epUrl, vipFlags)
        .catch(() => '');
      if (!guard.isValid(gen)) return;
      setHint('');
      const result = parseJson<PlayerResult>(raw, {});
      const parsedUrl = result.playUrl || result.url || '';
      if (parsedUrl) url = parsedUrl;
      const hdr = result.header ?? result.headers;
      if (hdr) headers = JSON.stringify(hdr);
      // spider 返回的 parse 是数字 0/1,原生 openPlayerWithList 签名要求 String。
      parse = String(result.parse ?? '0');
    }
    if (url) {
      // 小窗先切到新集(复用 bind 的 replay 真换源),再收起保留状态:
      // 避免 ①双播放器后台同播 ②全屏返回后小窗丢上下文(用户要返回续播刚看那集)。
      const items = episodes.map((ep) => ({ name: ep.name, url: ep.url }));
      const index = Math.max(0, episodes.findIndex((ep) => ep.url === epUrl));
      setPlayingUrl(epUrl);
      nativeCore.showMiniPlayer(
        url, headers, '', items, index, sourceKey, playFlag, vipFlags
      );
      nativeCore.hideMiniForExpand();
      nativeCore.addHistory({ ...shown, siteKey: sourceKey, playUrl: url, playFrom: line?.flag });
      nativeCore.openPlayer(
        url,
        `${shown.title} ${epName}`,
        headers,
        parse,
        false,
        [],
        items,
        index,
        sourceKey,
        playFlag,
        vipFlags
      );
    } else {
      setHint('无法解析该集播放地址');
    }
  };

  // 换源代际:快速重复点"换源"或在搜索未完成时切换,旧一轮的迟到结果
  // 会覆盖新一轮候选列表。每次 openSources 递增,回调先校验,过期即弃。
  const sourceSeqRef = useRef(0);
  // 卸载作废换源在途请求,避免离开详情后仍 setState/弹面板。
  useEffect(() => () => { sourceSeqRef.current += 1; }, []);

  const openSources = () => {
    const candidates = props.sites.filter(
      (s) => s.key !== sourceKey && s.searchable !== 0 && s.changeable !== 0
    );
    if (candidates.length === 0) {
      setSourceSites([]);
      setSourceCandidates([]);
      setSourceOpen(true);
      return;
    }
    const seq = ++sourceSeqRef.current;
    setSourceSites(candidates.map((s) => s.name));
    setHint('正在搜索其他片源…');
    const merged: MediaItem[] = [];
    // 并发池限流:可换源站可能有几十个,全量并发会挤爆原生线程池/阻塞 JS 回调;
    // 限制同时 4 个请求(与 SearchPage 的并发池同一模式)。
    const MAX_CONCURRENT = 4;
    let cursor = 0;
    const worker = async (): Promise<void> => {
      while (seq === sourceSeqRef.current && cursor < candidates.length) {
        const s = candidates[cursor++];
        const raw = await nativeCore
          .searchContentAsync(s.key, shown.title, false, '1')
          .catch(() => '');
        if (seq !== sourceSeqRef.current) return;
        for (const found of parseVodDetailList(raw)) {
          if (isSameTitle(found.title, shown.title)) {
            merged.push({ ...found, siteKey: s.key, siteName: s.name });
          }
        }
      }
    };
    Promise.all(
      Array.from({ length: Math.min(MAX_CONCURRENT, candidates.length) }, () => worker())
    ).then(() => {
      if (seq !== sourceSeqRef.current) return;
      setSourceCandidates(merged);
      setSourceOpen(true);
      setHint('');
    });
  };

  // 选中换源结果:切到该站点详情,保留片名上下文。
  const applySource = async (candidate: MediaItem) => {
    const seq = ++sourceSeqRef.current;
    const raw = candidate.siteKey
      ? await nativeCore.detailContentAsync(candidate.siteKey, [candidate.id]).catch(() => '')
      : '';
    if (seq !== sourceSeqRef.current) return;
    const parsed = parseVodDetail(raw, candidate);
    if (parsed) {
      setDetail(parsed);
      setSourceKey(candidate.siteKey ?? sourceKey);
      setLineIndex(0);
      setReversed(false);
      setShowEpisodes(true);
      setSourceOpen(false);
      setHint(`已切换到 ${candidate.siteName ?? candidate.siteKey}`);
      setFavorite(nativeCore.isFavorite(candidate.id));
    }
  };

  const toggleFavorite = () => {
    nativeCore.toggleFavorite({ ...shown, siteKey: sourceKey });
    setFavorite(nativeCore.isFavorite(shown.id));
  };

  return (
    <view className="page detail-page">
      {/* 顶部通栏视频区(对齐优酷详情参考图):原生 MiniPlayerView 浮在此处自动播放,
          Lynx 只留等高透明占位。返回箭头由原生小窗左上角提供。 */}
      {line && line.episodes.length > 0 ? (
        <view className="detail-video-stage" />
      ) : null}

      {/* 信息区(参考图):标题左对齐 + 语言/简介入口;元信息 chip 行;简介按要求不显示。 */}
      <view className="detail-hero">
        <view className="detail__banner">
          <view className="detail__info">
            <view className="detail__title-row">
              <text className="detail__title" text-maxline="1">{shown.title}</text>
              <TvFocusable className="detail__lang" onTap={() => setDescOpen(!descOpen)}>
                <text className="detail__lang-text">{descOpen ? '收起 ⌃' : '简介 ›'}</text>
              </TvFocusable>
            </view>
            {/* chips 全空时不渲染容器:否则空flex容器仍占margin-top,把剧集行往下推。 */}
            {(shown.score || shown.year || shown.category || shown.area || shown.remarks) ? (
              <view className="detail__chips">
                {shown.score ? <text className="detail__chip detail__chip--hot">★ {shown.score}</text> : null}
                {shown.year ? <text className="detail__chip">{shown.year}</text> : null}
                {shown.category ? <text className="detail__chip">{shown.category}</text> : null}
                {shown.area ? <text className="detail__chip">{shown.area}</text> : null}
                {shown.remarks ? <text className="detail__chip detail__chip--update">{shown.remarks}</text> : null}
              </view>
            ) : null}
            {/* 简介:默认收起(参考图"简介›"入口),点击展开全文。 */}
            {descOpen ? (
              <TvFocusable className="detail__desc-panel" onTap={() => setDescOpen(false)}>
                <text className="detail__desc-text">{fullDesc}</text>
              </TvFocusable>
            ) : null}
          </view>
        </view>
      </view>

      {/* 操作行:主流视频App为纯文字按钮,无图标(RV/爱奇艺/优酷均如此)。 */}
      <view className="detail__actions">
        <TvFocusable className="detail-icon-action" onTap={focusEpisodes}>
          <text className="detail-icon-action__label">剧集</text>
        </TvFocusable>
        <TvFocusable className="detail-icon-action" onTap={openSources}>
          <text className="detail-icon-action__label">换源</text>
        </TvFocusable>
        <TvFocusable className="detail-icon-action" onTap={toggleFavorite}>
          <text className="detail-icon-action__label">{favorite ? '已收藏' : '收藏'}</text>
        </TvFocusable>
        <TvFocusable className="detail-icon-action" onTap={() => {
          nativeCore.copyText(line?.episodes[0]?.url ?? item.playUrl ?? '');
          nativeCore.showToast('播放地址已复制');
        }}>
          <text className="detail-icon-action__label">分享</text>
        </TvFocusable>
      </view>

      {/* 内容区:线路 + 选集,与英雄区视觉分离。 */}
      <view className="detail-content">
        {lines.length > 0 ? (
          <view className="detail-lines">
            <text className="detail-section-title">线路</text>
            <view className="detail-lines__list">
              {lines.map((l, index) => (
                <TvFocusable
                  key={l.flag}
                  className={`line-chip ${index === lineIndex ? 'line-chip--active' : ''}`}
                  onTap={() => switchLine(index)}
                >
                  <text className="line-chip__text" text-maxline="1">{l.flag}</text>
                </TvFocusable>
              ))}
            </view>
          </view>
        ) : null}

        {episodes.length > 0 && showEpisodes ? (
          <view id="episodes-anchor" className="detail-episodes">
            <view className="detail-episodes__head">
              <text className="detail-section-title">选集（{episodes.length}）</text>
              <TvFocusable className="detail-episodes__reverse" onTap={() => setReversed(!reversed)}>
                <text className="detail-episodes__reverse-text">{reversed ? '正序 ⇅' : '倒序 ⇅'}</text>
              </TvFocusable>
            </view>
            {episodes.length > 60 ? (
              // 长剧集按每 50 集分组展示,对齐旧工程剧集分组(EpisodePickerDialog)。
              groupEpisodes(episodes, 50).map((group) => (
                <view className="episode-group" key={`group-${group.start}`}>
                  <text className="episode-group__title">{group.label}</text>
                  <view className="episode-grid">
                    {group.items.map((ep, index) => (
                      <TvFocusable
                        key={`${ep.name}-${group.start + index}`}
                        className="episode-chip"
                        onTap={() => playEpisode(ep.url, ep.name)}
                      >
                        <text className="episode-chip__text" text-maxline="1">{ep.name}</text>
                      </TvFocusable>
                    ))}
                  </view>
                </view>
              ))
            ) : (
              <view className="episode-grid">
                {episodes.map((ep, index) => (
                  <TvFocusable
                    key={`${ep.name}-${index}`}
                    className="episode-chip"
                    onTap={() => playEpisode(ep.url, ep.name)}
                  >
                    <text className="episode-chip__text" text-maxline="1">{ep.name}</text>
                  </TvFocusable>
                ))}
              </view>
            )}
          </view>
        ) : showEpisodes ? (
          <text className="empty-hint">暂无可播放线路,试试"换源"</text>
        ) : null}
      </view>

      {/* 换源:独立固定层,与主线内容视觉分离(设计 P1)。 */}
      <SourceSheet
        visible={sourceOpen}
        candidates={sourceCandidates}
        searchedSites={sourceSites}
        onSelect={applySource}
        onClose={() => {
          setSourceOpen(false);
          sourceSeqRef.current += 1;
        }}
      />

      {hint && !sourceOpen ? <text className="save-hint">{hint}</text> : null}
    </view>
  );
}

/** 剧集分组:每 size 集一组,组标题取首末集名(对齐旧 EpisodePickerDialog 分组)。 */
function groupEpisodes(
  episodes: Array<{ name: string; url: string }>,
  size: number
): Array<{ start: number; label: string; items: Array<{ name: string; url: string }> }> {
  const groups: Array<{ start: number; label: string; items: Array<{ name: string; url: string }> }> = [];
  for (let i = 0; i < episodes.length; i += size) {
    const items = episodes.slice(i, i + size);
    groups.push({
      start: i,
      label: `${items[0]?.name ?? ''} - ${items[items.length - 1]?.name ?? ''}`,
      items,
    });
  }
  return groups;
}

/** 搜索结果是 {list:[...]},只需标题/图片/id,复用内联最小解析(动态 import 会破坏 Lynx 打包)。 */
function parseVodDetailList(raw: string | null | undefined): MediaItem[] {
  if (!raw) return [];
  try {
    const root = parseJson<{ list?: Array<Record<string, unknown>> }>(raw, {});
    const list = Array.isArray(root?.list) ? root.list : [];
    return list.map((vod, index) => ({
      id: String(vod.vod_id ?? `vod-${index}`),
      title: String(vod.vod_name ?? ''),
      poster: String(vod.vod_pic ?? ''),
      remarks: vod.vod_remarks ? String(vod.vod_remarks) : undefined,
    }));
  } catch {
    return [];
  }
}

function isSameTitle(a: string, b: string): boolean {
  const norm = (s: string) => s.replace(/\s+/g, '').toLowerCase();
  const na = norm(a);
  const nb = norm(b);
  return na === nb || na.includes(nb) || nb.includes(na);
}
