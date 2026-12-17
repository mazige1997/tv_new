/** 实测可用的 migu 直播源,设置页未配置时的默认值。 */
export const DEFAULT_LIVE_URL = 'http://migu.myiptv.us.ci/txt';

export interface MediaItem {
  id: string;
  title: string;
  poster: string;
  desc?: string;
  score?: string;
  year?: string;
  category?: string;
  /** 备注/字幕(旧工程 vod_remarks,如"更新至24集") */
  remarks?: string;
  /** 演员/导演简介补充 */
  actor?: string;
  director?: string;
  area?: string;
  lang?: string;
  playUrl?: string;
  /** catvod 播放标识(vod_play_from 的第一段),供 detail/player 使用 */
  playFrom?: string;
  /** 聚合搜索时记住来源站点,详情播放要回该站点解析 */
  siteKey?: string;
  /** 站点显示名(聚合结果角标) */
  siteName?: string;
}

/** 一条播放线路:VodInfo.seriesMap 的 flag -> [{name,url}]。 */
export interface PlayLine {
  /** 线路名(如"线路1"/"腾讯云") */
  flag: string;
  episodes: Array<{ name: string; url: string }>;
}

/** 影视分类筛选:TVBox spider category 返回的 filters(对齐原版 MovieSort.SortFilter)。
 *  形如 { "类型": {"key":"类型","name":"类型","values":{"电影":"电影","电视剧":"电视剧"}} } */
export interface CategoryFilter {
  key: string;
  name: string;
  /** 可选项:显示名 -> 回传给 extend 的值 */
  values: Record<string, string>;
}

/** 从 home 接口 raw 解析某分类 tid 的筛选(站点自定义格式,如52sofa):
 *  home.filters = { "<tid>": [ {key,name,value:[{n,v}]} ] } */
export function parseHomeFilters(raw: string | null | undefined, tid: string): CategoryFilter[] {
  const root = parseJson<{ filters?: Record<string, any> }>(raw, {});
  const groups = root?.filters?.[tid];
  if (!Array.isArray(groups)) return [];
  return groups.map((g: any) => {
    const values: Record<string, string> = {};
    const arr = Array.isArray(g?.value) ? g.value : [];
    arr.forEach((it: any) => {
      const n = String(it?.n ?? it?.name ?? '');
      const v = String(it?.v ?? it?.value ?? n);
      if (n) values[n] = v;
    });
    return { key: String(g?.key ?? ''), name: String(g?.name ?? g?.key ?? ''), values };
  }).filter((g) => g.key && Object.keys(g.values).length > 0);
}

/** 从 categoryContent 原始 JSON 解析 filters;无筛选返回空数组。 */
export function parseFilters(raw: string | null | undefined): CategoryFilter[] {
  const root = parseJson<{ filters?: Record<string, any> }>(raw, {});
  const f = root?.filters;
  if (!f || typeof f !== 'object') return [];
  return Object.keys(f).map((k) => {
    const item = f[k] ?? {};
    const values: Record<string, string> = {};
    const src = item.values ?? {};
    if (typeof src === 'object') {
      Object.keys(src).forEach((name) => { values[name] = String(src[name] ?? name); });
    }
    return {
      key: String(item.key ?? k),
      name: String(item.name ?? k),
      values,
    };
  }).filter((g) => Object.keys(g.values).length > 0);
}

/** 传给原生播放器的播放列表项:点播 url=原始 epUrl;直播 urls=该台多线路。 */
export interface PlayItem {
  name: string;
  url?: string;
  urls?: string[];
}

/** 详情页解析结果,对齐旧工程 VodInfo(seriesFlags + seriesMap)。 */
export interface VodDetail {
  item: MediaItem;
  lines: PlayLine[];
  /** 需第三方解析的 VIP 标记线路 */
  vipFlags: string[];
}

export interface LiveChannel {
  name: string;
  group: string;
  urls: string[];
  epg?: string;
  /** 分组密码(旧格式:分组名以 `_密码` 结尾时为受保护分组) */
  groupPassword?: string;
}

interface LiveGroup {
  group?: string;
  channels?: Array<{ name?: string; urls?: string[]; epg?: string }>;
}

/**
 * 解析分组名里的密码后缀(对齐旧项目 LiveChannelGroup:`groupName_password`)。
 * 仅最后一个 `_` 之后非空才视为密码,避免误伤含下划线的普通分组名。
 */
export function splitGroupPassword(rawGroup: string): { name: string; password: string } {
  const name = (rawGroup ?? '').trim();
  const idx = name.lastIndexOf('_');
  if (idx > 0 && idx < name.length - 1) {
    return { name: name.slice(0, idx), password: name.slice(idx + 1) };
  }
  return { name, password: '' };
}

/** 把 Rust/Kotlin 返回的分组结构 [{group, channels:[...]}] 展平为 LiveChannel[]。 */
export function parseLiveGroups(raw: string | null | undefined): LiveChannel[] {
  const groups = parseJson<LiveGroup[]>(raw, []);
  const out: LiveChannel[] = [];
  for (const g of groups) {
    const { name: groupName, password: groupPassword } = splitGroupPassword(g.group || '直播');
    for (const ch of g.channels ?? []) {
      const name = (ch.name ?? '').trim();
      const urls = (ch.urls ?? []).filter((u) => /^https?:\/\//i.test(u));
      if (!name || name.startsWith('更新时间') || urls.length === 0) continue;
      out.push({ name, group: groupName, urls, epg: ch.epg, groupPassword });
    }
  }
  return out;
}

/** 站点源信息(来自 getSites) */
export interface SiteInfo {
  key: string;
  name: string;
  type: number;
  searchable: number;
  filterable: number;
  changeable: number;
  categories?: string[];
}

interface RawVod {
  vod_id?: string | number;
  vod_name?: string;
  vod_pic?: string;
  vod_remarks?: string;
  vod_year?: string;
  vod_score?: string;
  vod_content?: string;
  vod_category?: string;
  vod_class?: string;
  vod_actor?: string;
  vod_director?: string;
  vod_area?: string;
  vod_lang?: string;
  vod_play_url?: string;
  vod_play_from?: string;
  [key: string]: unknown;
}

/**
 * 把 catvod 的 Vod JSON({list:[...]}) 转成前端 MediaItem[]。
 * 兼容首页/分类/搜索结果,字段缺失时给出安全默认值。
 */
export function parseVodList(raw: string | null | undefined): MediaItem[] {
  const root = parseJson<{ list?: RawVod[] }>(raw, {});
  const list = Array.isArray(root?.list) ? root.list : [];
  return list.map((vod, index) => ({
    id: String(vod.vod_id ?? `vod-${index}`),
    title: String(vod.vod_name ?? '未命名'),
    poster: String(vod.vod_pic ?? ''),
    desc: stripHtml(vod.vod_content ?? ''),
    score: vod.vod_score ? String(vod.vod_score) : undefined,
    year: vod.vod_year ? String(vod.vod_year) : undefined,
    category: vod.vod_category
      ? String(vod.vod_category)
      : vod.vod_class ? String(vod.vod_class).split(/[,，\s]+/)[0] : undefined,
    remarks: vod.vod_remarks ? String(vod.vod_remarks) : undefined,
    actor: vod.vod_actor ? stripHtml(String(vod.vod_actor)) : undefined,
    director: vod.vod_director ? stripHtml(String(vod.vod_director)) : undefined,
    area: vod.vod_area ? String(vod.vod_area) : undefined,
    lang: vod.vod_lang ? String(vod.vod_lang) : undefined,
    playUrl: extractFirstPlayUrl(vod.vod_play_url ?? ''),
    playFrom: (() => {
      const from = String(vod.vod_play_from ?? '');
      if (!from) return undefined;
      const first = from.split('$$')[0] ?? '';
      return first.split('#')[0] || undefined;
    })(),
  }));
}

/** 解析分类数据: [{type_id, type_name}] -> {id,name} */
export function parseVodClasses(raw: string | null | undefined): Array<{ id: string; name: string }> {
  const root = parseJson<{ class?: Array<{ type_id?: string | number; type_name?: string }> }>(raw, {});
  const list = Array.isArray(root?.class) ? root.class : [];
  return list.map((c) => ({ id: String(c.type_id ?? ''), name: String(c.type_name ?? '未分类') }));
}

/**
 * 解析详情页:对齐旧工程 VodInfo 的 seriesFlags + seriesMap 构造。
 * catvod 约定:vod_play_from 用 "$$" 分线路,vod_play_url 用 "$$" 分线路、
 * 线路内用 "#" 分集、每集 "标题$url"(也可能只有 url)。
 */
export function parseVodDetail(raw: string | null | undefined, fallback?: MediaItem): VodDetail | null {
  const root = parseJson<{ list?: RawVod[] }>(raw, {});
  const vod = Array.isArray(root?.list) ? root.list[0] : undefined;
  if (!vod) return null;

  const base = parseVodList(JSON.stringify({ list: [vod] }))[0] ?? fallback;
  if (!base) return null;

  const flags = String(vod.vod_play_from ?? '').split('$$').map((s) => s.trim()).filter(Boolean);
  const groups = String(vod.vod_play_url ?? '').split('$$');
  const lines: PlayLine[] = [];
  const vipFlags: string[] = [];

  for (let i = 0; i < groups.length; i++) {
    const flag = flags[i] ?? `线路${i + 1}`;
    const episodes: Array<{ name: string; url: string }> = [];
    for (const cell of groups[i].split('#')) {
      const part = cell.trim();
      if (!part) continue;
      const sep = part.indexOf('$');
      const name = sep >= 0 ? part.slice(0, sep).trim() : `第${episodes.length + 1}集`;
      const url = (sep >= 0 ? part.slice(sep + 1) : part).trim();
      if (!/^https?:\/\//i.test(url) && !url.startsWith('//')) continue;
      episodes.push({ name: name || `第${episodes.length + 1}集`, url });
    }
    if (episodes.length === 0) continue;
    // 以 "VIP"/"VIP专用" 命名的线路走第三方解析(对齐旧工程 playerContent vipFlags)。
    if (/vip/i.test(flag)) vipFlags.push(flag);
    lines.push({ flag, episodes });
  }

  return {
    item: { ...base, playFrom: lines[0]?.flag ?? base.playFrom },
    lines,
    vipFlags,
  };
}

/**
 * 搜索结果相关性排序:与旧工程 SearchHelper.sortSearchResults 一致。
 * 完全相等=3,前缀=2,包含=1,否则=0;稳定排序保留全部结果。
 */
export function sortSearchResults<T extends { title: string }>(items: T[], keyword: string): T[] {
  const key = normalizeSearchText(keyword);
  if (!key || items.length < 2) return items;
  return items
    .map((item, index) => ({ item, index, score: scoreMatch(normalizeSearchText(item.title), key) }))
    .sort((a, b) => b.score - a.score || a.index - b.index)
    .map((entry) => entry.item);
}

function scoreMatch(name: string, key: string): number {
  if (name === key) return 3;
  if (name.startsWith(key)) return 2;
  if (name.includes(key)) return 1;
  return 0;
}

function normalizeSearchText(text: string | null | undefined): string {
  return (text ?? '').replace(/\s+/g, '').toLowerCase();
}

/**
 * 快速搜索分词:对齐旧工程 SearchHelper.splitWords。
 * 原词 + 按非单词字符切分 + 季后缀去/加(第N季 -> 第N+1季)。
 */
export function splitWords(text: string | null | undefined): string[] {
  const value = (text ?? '').trim();
  if (!value) return [];
  const result: string[] = [value];
  const parts = value.split(/\W+/).filter((p) => p.length > 0);
  if (parts.length > 1) result.push(...parts);
  const season = value.match(/^(.*?)[\s._-]*(第\s*)?([0-9]{1,2}|[零一二三四五六七八九十百千万两]+)(\s*季)$/);
  if (season) {
    const base = season[1].trim();
    if (base && !result.includes(base)) result.push(base);
    const next = nextSeason(season[3]);
    if (next && base) {
      const candidate = `${base}${season[2] ?? ''}${next}${season[4] ?? ''}`;
      if (!result.includes(candidate)) result.push(candidate);
    }
  }
  return Array.from(new Set(result));
}

const CN_NUMBERS = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九', '十'];

function nextSeason(season: string): string | null {
  const n = Number(season);
  if (!Number.isNaN(n) && season.length <= 2) return String(n + 1);
  if (season === '两') return '三';
  const idx = CN_NUMBERS.indexOf(season);
  if (idx >= 0 && idx < CN_NUMBERS.length - 1) return CN_NUMBERS[idx + 1];
  return null;
}

/** 分类扩展名:把筛选选项拼成 spider.categoryContent 的 extend JSON。 */
export function buildExtend(selected: Record<string, string>): string {
  const keys = Object.keys(selected).filter((k) => selected[k] !== '');
  if (keys.length === 0) return '{}';
  const body = keys.map((k) => `"${k}":"${selected[k]}"`).join(',');
  return `{${body}}`;
}

function stripHtml(input: string): string {
  return input
    .replace(/<[^>]*>/g, '')
    // 详情接口常见 HTML 实体:Lynx text 不做浏览器实体解码,这里显式还原。
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
    .replace(/\s+/g, ' ')
    .trim();
}

/** vod_play_url 形如 "正片$url1#url2$$预告$url3",取第一个可用直链。 */
function extractFirstPlayUrl(playUrl: string): string | undefined {
  if (!playUrl) return undefined;
  const firstGroup = playUrl.split('$$')[0] ?? '';
  const firstUrl = firstGroup.split('#')[0] ?? '';
  const url = firstUrl.includes('$') ? firstUrl.split('$').pop() ?? '' : firstUrl;
  return url.startsWith('http') || url.startsWith('//') ? url : undefined;
}

/**
 * 设置项。键名尽量沿用旧工程 HawkConfig 语义(api_url / live_api_url /
 * play_type / play_scale / auto_switch_line / home_rec / fast_search_mode)。
 */
export interface AppConfig {
  /** 配置订阅地址 */
  apiUrl?: string;
  /** 直播源地址 */
  liveUrl?: string;
  /** 上次播放的直播频道名:进直播页自动起播上次频道(重启保持) */
  liveLastChannel?: string;
  /** 主题模式:跟随系统 / 浅色 / 深色 */
  theme?: 'system' | 'light' | 'dark';
  /** 播放器:1=IJK,2=EXO,3=MDK,4=MPV(对齐旧项目 4 个内置内核) */
  player?: 1 | 2 | 3 | 4;
  /** DKPlayer 画面缩放:0默认 1=16:9 2=4:3 3=填充 4=原始 5=裁剪 */
  scale?: number;
  /** 直播播放失败时自动切换线路 */
  autoSwitch?: boolean;
  /** 首页数据:站点推荐 / 观看历史(对齐旧工程 HOME_REC 的站点/历史) */
  homeRec?: 'site' | 'history';
  /** 首页站源站点 key:通过原生配置桥持久化,启动/重载时优先使用。 */
  homeSite?: string;
  /** 聚合搜索:遍历所有可搜索站点 */
  fastSearch?: boolean;
  /** 配置地址历史 */
  apiHistory?: string[];
  /** 调试模式:显示更多设置页诊断信息 */
  debug?: boolean;
  /** 配置刷新策略:0 仅手动 1 每次打开 2 定时(对齐旧 CONFIG_REFRESH_MODE) */
  configRefreshMode?: number;
  /** 定时刷新间隔小时:6/12/24 */
  configRefreshHours?: number;
  /** 下次进入默认页:点播首页 / 直播(对齐旧 DEFAULT_LOAD_LIVE) */
  defaultLive?: boolean;
  /** 首页多行布局(对齐旧 HOME_REC_STYLE) */
  homeMultiRow?: boolean;
  /** 搜索展示:false 文字列表 / true 缩略图(对齐旧 SEARCH_VIEW) */
  searchThumb?: boolean;
  /** 观看历史上限:0 不限 1=100 2=300(对齐旧 HISTORY_NUM) */
  historyNum?: number;
  /** 历史合并:按剧集名合并(对齐旧 HISTORY_MERGE) */
  historyMerge?: boolean;
  /** 去广告:m3u8 广告过滤(对齐旧 M3U8_PURIFY) */
  purify?: boolean;
  /** 播放倍速:0.5/0.75/1.0/1.25/1.5/2.0/3.0(旧 VodController 倍速) */
  speed?: number;
  /** 屏显:播放时显示网速/分辨率/时间(对齐旧 SCREEN_DISPLAY) */
  screenDisplay?: boolean;
  /** 片头跳过秒数:0 不跳过(旧 mPlayerTimeStartEndText) */
  introSkip?: number;
  /** 片尾跳过秒数:0 不跳过(旧 mPlayerTimeSkipBtn) */
  outroSkip?: number;
  /** 诊断日志落盘:默认开(对齐旧 LOG_DISK) */
  logDisk?: boolean;
  /** 首页壁纸索引:-1 默认,>=0 使用内置壁纸(对齐旧"换张壁纸") */
  wallpaper?: number;
  /** 直播显示:网速 位标志 1=网速 2=分辨率 4=时间(对齐旧 LIVE_SHOW_*) */
  liveShowFlags?: number;
  /** 弹幕开关(旧 DANMU_OPEN):播放页叠加轻量自绘弹幕层 */
  danmuOpen?: boolean;
  /** 弹幕搜索/加载接口地址(旧 DANMU_API),空则用内置接口 */
  danmuApi?: string;
  /** 弹幕显示设置:透明度 0-100(旧 danmu alpha) */
  danmuAlpha?: number;
  /** 弹幕显示设置:字号缩放百分比(旧 danmu size) */
  danmuSize?: number;
  /** 弹幕显示设置:速度倍率(旧 danmu speed) */
  danmuSpeed?: number;
  /** IJK 解码方式:0 软解 1 硬解 2 硬解优先(对齐旧 IJK_CODEC) */
  ijkCodec?: number;
  /** 渲染方式:0 TextureView 1 SurfaceView(对齐旧 PLAY_RENDER) */
  renderType?: number;
  /** 边下边播(IJK 缓存):对齐旧 IJK_CACHE_PLAY */
  edgeCache?: boolean;
  /** 内置字幕开关(对齐旧 subtitle option) */
  subtitle?: boolean;
  /** 安全 DNS(DoH)服务 URL,空则系统 DNS(对齐旧 DOH_URL) */
  dohUrl?: string;
  /** 直播 EPG 节目单接口地址(对齐旧 EPG_URL),留空则不展示节目单 */
  epgUrl?: string;
}

/** 原生上报的运行时设备形态,用于单 APK 的 mobile/TV 自适应。 */
export interface DeviceProfile {
  form: 'tv' | 'mobile';
  isTv: boolean;
  touchscreen: boolean;
  widthDp: number;
  heightDp: number;
  /** 屏幕长边(dp)，用于大屏形态判定，不受初始化瞬间方向影响。 */
  longDp: number;
  /** 屏幕短边(dp)，用于网格列数，横竖屏切换时列数不跳变。 */
  shortDp: number;
  density: number;
}

export function defaultDeviceProfile(): DeviceProfile {
  return {
    // 取不到原生信息时按手机处理,窄屏布局在两种设备上都可用。
    form: 'mobile',
    isTv: false,
    touchscreen: true,
    widthDp: 0,
    heightDp: 0,
    longDp: 0,
    shortDp: 0,
    density: 1,
  };
}

export function parseJson<T>(raw: string | null | undefined, fallback: T): T {
  if (!raw) return fallback;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}
