import { useEffect, useState } from '@lynx-js/react';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseJson, parseVodDetail } from '../types.js';
import type { MediaItem, PlayLine, SiteInfo, VodDetail } from '../types.js';

interface DetailPageProps {
  item: MediaItem;
  siteKey: string;
  sites: SiteInfo[];
  /** App 已进入详情时拉取的原始 JSON,复用避免重复网络请求 */
  detailRaw?: string;
  /** 视口宽度(dp),用于估算简介单行截断字数 */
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
 * 详情页:对齐旧工程 DetailActivity / DetailScreen。
 * - 线路(flag)切换:seriesFlags / seriesMap
 * - 剧集网格:seriesMap[flag] -> [{name,url}]
 * - 点击剧集:playerContent(flag, url) 解析真实地址 -> PlayActivity
 * - 换源:遍历其他 searchable+changeable 站点按片名搜索,选中后切换详情
 * - 收藏 / 正倒序 / 复制播放地址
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

  // 简介默认折叠为一行:Lynx 不支持 -webkit-line-clamp,按视口宽度估算字符数截断。
  const fullDesc = shown.desc ?? '暂无简介';
  const oneLineChars = Math.max(24, Math.floor((props.widthDp ?? 960) / 16));
  const descCollapsed = fullDesc.length > oneLineChars;
  const shownDesc =
    !descOpen && descCollapsed ? `${fullDesc.slice(0, oneLineChars)}…` : fullDesc;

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

  // 切线路:记住当前剧集位置,尽量对齐到新线路的同一集(旧工程 EpisodeMatcher)。
  const switchLine = (index: number) => {
    if (index === lineIndex) return;
    setLineIndex(index);
  };

  // 播放一集:playerContent -> openPlayer,带上整条线路的剧集供播放器内上/下集切换。
  // 异步桥:解析请求不阻塞 JS 线程,期间提示"解析中"避免按钮无响应感。
  const playEpisode = async (epUrl: string, epName: string) => {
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
      setHint('');
      const result = parseJson<PlayerResult>(raw, {});
      const parsedUrl = result.playUrl || result.url || '';
      if (parsedUrl) url = parsedUrl;
      const hdr = result.header ?? result.headers;
      if (hdr) headers = JSON.stringify(hdr);
      // spider 返回的 parse 是数字 0/1,原生 openPlayerWithList 签名要求 String,
      // 必须转成字符串,否则 Lynx 报 "expected String, but got Number" 直接拒绝调用。
      parse = String(result.parse ?? '0');
    }
    if (url) {
      nativeCore.addHistory({ ...shown, siteKey: sourceKey, playUrl: url, playFrom: line?.flag });
      // 列表用当前(可能已倒序)的剧集顺序;播放器内上/下集按此顺序切换。
      const items = episodes.map((ep) => ({ name: ep.name, url: ep.url }));
      const index = Math.max(0, episodes.findIndex((ep) => ep.url === epUrl));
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

  // 换源:只取 searchable && changeable 且排除当前站点;按片名搜索。
  // 全站点并行搜索(Promise.all):旧实现逐站同步阻塞,站点多时一次点击卡几秒。
  const openSources = () => {
    const candidates = props.sites.filter(
      (s) => s.key !== sourceKey && s.searchable !== 0 && s.changeable !== 0
    );
    const names = candidates.map((s) => s.name);
    setSourceSites(names);
    if (candidates.length === 0) {
      setHint('暂无可切换的片源');
      return;
    }
    setHint('正在搜索其他片源…');
    const merged: MediaItem[] = [];
    const searches = candidates.map(async (s) => {
      const raw = await nativeCore
        .searchContentAsync(s.key, shown.title, false, '1')
        .catch(() => '');
      for (const found of parseVodDetailList(raw)) {
        if (isSameTitle(found.title, shown.title)) {
          merged.push({ ...found, siteKey: s.key, siteName: s.name });
        }
      }
    });
    Promise.all(searches)
      .then(() => {
        setSourceCandidates(merged);
        setSourceOpen(true);
        setHint(merged.length === 0 ? '其他站点未找到同名影片' : '');
      });
  };

  // 选中换源结果:切到该站点详情,保留片名上下文。异步桥拉详情。
  const applySource = async (candidate: MediaItem) => {
    const raw = candidate.siteKey
      ? await nativeCore.detailContentAsync(candidate.siteKey, [candidate.id]).catch(() => '')
      : '';
    const parsed = parseVodDetail(raw, candidate);
    if (parsed) {
      setDetail(parsed);
      setSourceKey(candidate.siteKey ?? sourceKey);
      setLineIndex(0);
      setReversed(false);
      setSourceOpen(false);
      setHint(`已切换到 ${candidate.siteName ?? candidate.siteKey}`);
      // 收藏状态跟随新片(换源后旧片的收藏标记对新片无效)。
      setFavorite(nativeCore.isFavorite(candidate.id));
    }
  };

  const toggleFavorite = () => {
    nativeCore.toggleFavorite({ ...shown, siteKey: sourceKey });
    setFavorite(nativeCore.isFavorite(item.id));
  };

  return (
    <view className="page detail-page">
      <view className="detail__banner">
        <image src={nativeCore.imageUrl(shown.poster)} className="detail__poster" mode="aspectFill" />
        <view className="detail__info">
          <text className="detail__title">{shown.title}</text>
          <text className="detail__meta">
            {[shown.year, shown.category, shown.area, shown.score ? `${shown.score} 分` : '', shown.remarks]
              .filter(Boolean)
              .join(' · ')}
          </text>
          {shown.actor ? <text className="detail__meta">主演：{shown.actor}</text> : null}
          {shown.director ? <text className="detail__meta">导演：{shown.director}</text> : null}
          <TvFocusable className="detail__desc-row" onTap={() => setDescOpen(!descOpen)}>
            <text className="detail__desc">{shownDesc}</text>
            {descCollapsed ? (
              <text className="detail__desc-toggle">{descOpen ? '收起' : '展开'}</text>
            ) : null}
          </TvFocusable>
          <view className="detail__actions">
            {line && line.episodes.length > 0 ? (
              <TvFocusable className="hero__play detail-action--primary" onTap={() => playEpisode(line.episodes[0].url, line.episodes[0].name)}>
                <text className="hero__play-text" text-maxline="1">播放{line.episodes[0].name}</text>
              </TvFocusable>
            ) : null}
            <TvFocusable className="pill" onTap={toggleFavorite}>
              <text className="pill__text" text-maxline="1">{favorite ? '取消收藏' : '加入收藏'}</text>
            </TvFocusable>
            <TvFocusable className="pill" onTap={openSources}>
              <text className="pill__text" text-maxline="1">换源</text>
            </TvFocusable>
            <TvFocusable className="pill" onTap={() => setReversed(!reversed)}>
              <text className="pill__text" text-maxline="1">{reversed ? '正序' : '倒序'}</text>
            </TvFocusable>
            <TvFocusable className="pill" onTap={() => nativeCore.copyText(line?.episodes[0]?.url ?? item.playUrl ?? '')}>
              <text className="pill__text" text-maxline="1">复制地址</text>
            </TvFocusable>
            <TvFocusable className="pill" onTap={props.onBack}>
              <text className="pill__text" text-maxline="1">返回</text>
            </TvFocusable>
          </view>
        </view>
      </view>

      {lines.length > 1 ? (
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

      {episodes.length > 0 ? (
        <view className="detail-episodes">
          <text className="detail-section-title">选集（{episodes.length}）</text>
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
      ) : (
        <text className="empty-hint">暂无可播放线路,试试"换源"</text>
      )}

      {sourceOpen ? (
        <view className="source-sheet">
          <text className="settings-sheet__title">换源结果（{sourceCandidates.length}）</text>
          <view className="source-grid">
            {sourceCandidates.map((c, index) => (
              <TvFocusable
                key={`${c.siteKey}:${c.id}:${index}`}
                className="source-card"
                onTap={() => applySource(c)}
              >
                <image src={nativeCore.imageUrl(c.poster)} className="source-card__poster" mode="aspectFill" />
                <text className="source-card__title" text-maxline="1">{c.title}</text>
                <text className="source-card__site" text-maxline="1">{c.siteName ?? ''}</text>
              </TvFocusable>
            ))}
          </view>
          {sourceCandidates.length === 0 ? (
            <text className="empty-hint">其他站点未找到同名影片</text>
          ) : null}
          <TvFocusable className="pill" onTap={() => setSourceOpen(false)}>
            <text className="pill__text">关闭</text>
          </TvFocusable>
        </view>
      ) : null}

      {hint ? <text className="save-hint">{hint}</text> : null}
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

/** 搜索结果是 {list:[...]},只需标题/图片/id,复用 parseVodList。 */
function parseVodDetailList(raw: string | null | undefined): MediaItem[] {
  if (!raw) return [];
  try {
    // 动态引入会破坏 Lynx 打包,直接内联最小解析:借 parseJson + 手工 map。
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
