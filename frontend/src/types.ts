export interface MediaItem {
  id: string;
  title: string;
  poster: string;
  desc?: string;
  score?: string;
  year?: string;
  category?: string;
  playUrl?: string;
  /** catvod 播放标识(vod_play_from 的第一段),供 detail/player 使用 */
  playFrom?: string;
}

export interface LiveChannel {
  name: string;
  group: string;
  urls: string[];
  epg?: string;
}

interface LiveGroup {
  group?: string;
  channels?: Array<{ name?: string; urls?: string[]; epg?: string }>;
}

/** 把 Rust/Kotlin 返回的分组结构 [{group, channels:[...]}] 展平为 LiveChannel[]。 */
export function parseLiveGroups(raw: string | null | undefined): LiveChannel[] {
  const groups = parseJson<LiveGroup[]>(raw, []);
  const out: LiveChannel[] = [];
  for (const g of groups) {
    const groupName = g.group || '直播';
    for (const ch of g.channels ?? []) {
      const name = (ch.name ?? '').trim();
      const urls = (ch.urls ?? []).filter((u) => /^https?:\/\//i.test(u));
      if (!name || name.startsWith('更新时间') || urls.length === 0) continue;
      out.push({ name, group: groupName, urls, epg: ch.epg });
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
    category: vod.vod_category ? String(vod.vod_category) : undefined,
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

function stripHtml(input: string): string {
  return input.replace(/<[^>]*>/g, '').trim();
}

/** vod_play_url 形如 "正片$url1#url2$$预告$url3",取第一个可用直链。 */
function extractFirstPlayUrl(playUrl: string): string | undefined {
  if (!playUrl) return undefined;
  const firstGroup = playUrl.split('$$')[0] ?? '';
  const firstUrl = firstGroup.split('#')[0] ?? '';
  const url = firstUrl.includes('$') ? firstUrl.split('$').pop() ?? '' : firstUrl;
  return url.startsWith('http') || url.startsWith('//') ? url : undefined;
}

export interface AppConfig {
  apiUrl?: string;
  liveUrl?: string;
  theme?: 'system' | 'light' | 'dark';
  player?: string;
}

/** 原生上报的运行时设备形态,用于单 APK 的 mobile/TV 自适应。 */
export interface DeviceProfile {
  form: 'tv' | 'mobile';
  isTv: boolean;
  touchscreen: boolean;
  widthDp: number;
  heightDp: number;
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
