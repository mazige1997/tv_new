import type { AppConfig, DeviceProfile, LiveChannel, MediaItem, PlayItem, SiteInfo } from '../types.js';
import { defaultDeviceProfile, parseJson } from '../types.js';

/** imageUrl 稳定缓存:原图 URL -> 本地代理 URL。保证重渲染时 src 不变。 */
const imageUrlCache = new Map<string, string>();

/**
 * JS -> Native -> Rust 的唯一入口。UI 层不直接碰 NativeModules,
 * 便于后续把实现换成 Web 预览的 mock。
 */
export const nativeCore = {
  rustAvailable(): boolean {
    try {
      return NativeModules.TvCoreModule.getRustAvailable();
    } catch {
      return false;
    }
  },

  /** 运行时设备形态(单 APK mobile/TV 自适应的依据)。 */
  getDeviceProfile(): DeviceProfile {
    const profile = parseJson<Partial<DeviceProfile>>(callString('getDeviceProfile'), {});
    const base = defaultDeviceProfile();
    const form = profile.form === 'tv' || profile.isTv === true ? 'tv' : 'mobile';
    return {
      form,
      isTv: form === 'tv',
      touchscreen: profile.touchscreen ?? base.touchscreen,
      widthDp: profile.widthDp ?? base.widthDp,
      heightDp: profile.heightDp ?? base.heightDp,
      longDp: profile.longDp ?? Math.max(
        profile.widthDp ?? base.widthDp,
        profile.heightDp ?? base.heightDp,
      ),
      shortDp: profile.shortDp ?? Math.min(
        profile.widthDp ?? base.widthDp,
        profile.heightDp ?? base.heightDp,
      ),
      density: profile.density ?? base.density,
    };
  },

  md5(input: string): string {
    return callString('md5Hex', input) ?? '';
  },

  joinUrl(parent: string, child: string): string {
    return callString('joinUrl', parent, child) ?? child;
  },

  parseLive(text: string): LiveChannel[] {
    return parseJson<LiveChannel[]>(callString('parseLive', text), []);
  },

  /** 从 URL 拉取并解析直播源,返回原始分组 JSON(由 parseLiveGroups 展平)。 */
  fetchLive(url: string): string {
    return callString('fetchLive', url) ?? '[]';
  },

  decodeConfig(body: string, key: string | null = null): string {
    return callString('decodeConfig', body, key) ?? '';
  },

  purifyM3u8(tsUrlPre: string, content: string, adsJson = ''): string {
    return callString('purifyM3u8', tsUrlPre, content, adsJson) ?? content;
  },

  getConfig(): AppConfig {
    return parseJson<AppConfig>(callString('getAppConfig'), {});
  },

  saveConfig(config: AppConfig): boolean {
    try {
      return NativeModules.TvCoreModule.saveAppConfig(JSON.stringify(config));
    } catch {
      return false;
    }
  },

  /** 首屏推荐:{demo, content}。content 在 demo 时为数组,真实时为 spider 首页 JSON。 */
  getRecommend(): { demo: boolean; content: unknown } {
    return parseJson<{ demo: boolean; content: unknown }>(callString('getRecommendList'), {
      demo: true,
      content: [],
    });
  },

  // ---- spider 站点数据 ----
  loadSites(apiUrl: string, configKey: string | null = null): number {
    try {
      return NativeModules.TvCoreModule.loadSites(apiUrl, configKey);
    } catch (e) {
      console.error('TvCoreModule.loadSites failed', e);
      return 0;
    }
  },

  /**
   * Promise 异步变体:原生在后台线程池执行网络/爬虫,JS 线程不阻塞。
   * 同步版本会卡住 JS(实测一次 categoryContent 阻塞 800ms+),新代码一律用这些。
   */
  loadSitesAsync(apiUrl: string, configKey: string | null = null): Promise<number> {
    return NativeModules.TvCoreModule.loadSitesAsync(apiUrl, configKey);
  },

  loadConfigTextAsync(configText: string, configKey: string | null = null): Promise<number> {
    return NativeModules.TvCoreModule.loadConfigTextAsync(configText, configKey);
  },

  homeContentAsync(key: string, filter = false): Promise<string> {
    return NativeModules.TvCoreModule.homeContentAsync(key, filter);
  },

  categoryContentAsync(
    key: string,
    tid: string,
    page: string,
    filter = false,
    extend = '{}'
  ): Promise<string> {
    return NativeModules.TvCoreModule.categoryContentAsync(key, tid, page, filter, extend);
  },

  detailContentAsync(key: string, ids: string[]): Promise<string> {
    return NativeModules.TvCoreModule.detailContentAsync(key, JSON.stringify(ids));
  },

  searchContentAsync(key: string, keyword: string, quick = false, page = '1'): Promise<string> {
    return NativeModules.TvCoreModule.searchContentAsync(key, keyword, quick, page);
  },

  playerContentAsync(key: string, flag: string, id: string, vipFlags: string[] = []): Promise<string> {
    return NativeModules.TvCoreModule.playerContentAsync(key, flag, id, JSON.stringify(vipFlags));
  },

  getRecommendAsync(): Promise<{ demo: boolean; content: unknown }> {
    return NativeModules.TvCoreModule.getRecommendListAsync().then((raw: string) =>
      parseJson<{ demo: boolean; content: unknown }>(raw, { demo: true, content: [] })
    );
  },

  fetchLiveAsync(url: string): Promise<string> {
    return NativeModules.TvCoreModule.fetchLiveAsync(url);
  },

  loadConfigText(configText: string, configKey: string | null = null): number {
    try {
      return NativeModules.TvCoreModule.loadConfigText(configText, configKey);
    } catch (e) {
      console.error('TvCoreModule.loadConfigText failed', e);
      return 0;
    }
  },

  hasSites(): boolean {
    try {
      return NativeModules.TvCoreModule.hasSites();
    } catch {
      return false;
    }
  },

  getSites(): SiteInfo[] {
    return parseJson<SiteInfo[]>(callString('getSites'), []);
  },

  homeContent(key: string, filter = false): string {
    return callString('homeContent', key, filter) ?? '';
  },

  homeVideoContent(key: string): string {
    return callString('homeVideoContent', key) ?? '';
  },

  categoryContent(
    key: string,
    tid: string,
    page: string,
    filter = false,
    extend = '{}'
  ): string {
    return callString('categoryContent', key, tid, page, filter, extend) ?? '';
  },

  detailContent(key: string, ids: string[]): string {
    return callString('detailContent', key, JSON.stringify(ids)) ?? '';
  },

  searchContent(key: string, keyword: string, quick = false, page = '1'): string {
    return callString('searchContent', key, keyword, quick, page) ?? '';
  },

  playerContent(key: string, flag: string, id: string, vipFlags: string[] = []): string {
    return callString('playerContent', key, flag, id, JSON.stringify(vipFlags)) ?? '';
  },

  openPlayer(
    url: string,
    title: string,
    headers = '',
    parse = '0',
    isLive = false,
    urls: string[] = [],
    items: PlayItem[] = [],
    index = 0,
    siteKey = '',
    flag = '',
    vipFlags: string[] = []
  ): void {
    callVoid(
      'openPlayerWithList',
      String(url ?? ''),
      String(title ?? ''),
      String(headers ?? ''),
      // 原生签名是 String,spider 的 parse 常是数字 0/1,这里统一强转,
      // 避免 Lynx 报 "expected String, but got Number" 让整个调用被拒绝。
      String(parse ?? '0'),
      isLive,
      JSON.stringify(urls),
      JSON.stringify(items),
      index,
      siteKey,
      flag,
      JSON.stringify(vipFlags)
    );
  },

  // ---- 详情页小窗播放 ----
  showMiniPlayer(
    url: string,
    headers: string,
    title: string,
    items: PlayItem[] = [],
    index = 0,
    siteKey = '',
    flag = '',
    vipFlags: string[] = []
  ): void {
    // 带完整剧集列表:小窗进全屏时原生用它填充选集弹窗(否则只有当前一集)。
    callVoid(
      'showMiniPlayerWithList',
      String(url ?? ''),
      String(headers ?? ''),
      String(title ?? ''),
      JSON.stringify(items),
      index,
      String(siteKey ?? ''),
      String(flag ?? ''),
      JSON.stringify(vipFlags)
    );
  },

  hideMiniPlayer(): void {
    callVoid('hideMiniPlayer');
  },

  /** 进全屏前收起小窗:暂停+隐藏但保留状态,全屏返回后续播(FR-5.4)。 */
  hideMiniForExpand(): void {
    callVoid('hideMiniForExpand');
  },

  isMiniPlayerVisible(): boolean {
    try {
      return Boolean(NativeModules.TvCoreModule.isMiniPlayerVisible());
    } catch {
      return false;
    }
  },

  /** 已消费系统返回键,阻止原生退出到桌面。 */
  consumeSystemBack(): void {
    callVoid('consumeSystemBack');
  },

  // ---- 设置页工具与历史 ----
  getHistory(): MediaItem[] {
    return parseJson<MediaItem[]>(callString('getHistory'), []);
  },

  addHistory(item: MediaItem): boolean {
    try {
      return NativeModules.TvCoreModule.addHistory(JSON.stringify(item));
    } catch {
      return false;
    }
  },

  clearHistory(): boolean {
    try {
      return NativeModules.TvCoreModule.clearHistory();
    } catch {
      return false;
    }
  },

  getTransferAddress(): string {
    return callString('getTransferAddress') ?? '';
  },

  getPushAddressPrefix(): string {
    return callString('getPushAddressPrefix') ?? '';
  },

  isTransferServerRunning(): boolean {
    try {
      return NativeModules.TvCoreModule.isTransferServerRunning();
    } catch {
      return false;
    }
  },

  getTransferFiles(): Array<{ name: string; size: number }> {
    return parseJson<Array<{ name: string; size: number }>>(callString('getTransferFiles'), []);
  },

  deleteTransferFile(name: string): boolean {
    try {
      return NativeModules.TvCoreModule.deleteTransferFile(name);
    } catch {
      return false;
    }
  },

  /** 弹出远程搜索二维码:扫码后在手机浏览器输入片名,推送到本 App 搜索。 */
  showRemoteSearchQr(): void {
    callVoid('showRemoteSearchQr');
  },

  /** 弹出传输页二维码:扫码直接用浏览器打开上传文件页面。 */
  showTransferQr(): void {
    callVoid('showTransferQr');
  },

  /** 弹出推送页二维码:扫码获取推送地址前缀(需再拼接视频URL)。 */
  showPushQr(): void {
    callVoid('showPushQr');
  },

  showToast(message: string): void {
    callVoid('showToast', message);
  },

  getAppVersion(): string {
    return callString('getAppVersion') ?? '';
  },

  openExternalUrl(url: string): void {
    callVoid('openExternalUrl', url);
  },

  clearAppCache(): boolean {
    try {
      return NativeModules.TvCoreModule.clearAppCache();
    } catch {
      return false;
    }
  },

  exitApp(): void {
    callVoid('exitApp');
  },

  /** 图片走本地代理(带浏览器 UA,规避防盗链);空 URL 原样返回。
   *  必须缓存:原生每次调用都随机选 UA,若每次渲染都生成新代理 URL,
   *  组件任意 state 变化(如简介展开/收起)都会让 <image> src 变化,
   *  Lynx 判定为换图重新下载,表现为封面闪一下+网络流量翻倍。 */
  imageUrl(url: string): string {
    if (!url) return url;
    const cached = imageUrlCache.get(url);
    if (cached) return cached;
    let proxied = url;
    try {
      proxied = NativeModules.TvCoreModule.imageUrl(url) || url;
    } catch {
      proxied = url;
    }
    // 简单上限防止超长会话内存增长(条目字符串很小,一般远达不到)。
    if (imageUrlCache.size >= 600) imageUrlCache.clear();
    imageUrlCache.set(url, proxied);
    return proxied;
  },

  copyText(text: string): void {
    callVoid('copyText', text);
  },

  getFavorites(): MediaItem[] {
    return parseJson<MediaItem[]>(callString('getFavorites'), []);
  },

  toggleFavorite(item: MediaItem): boolean {
    try {
      return NativeModules.TvCoreModule.toggleFavorite(JSON.stringify(item));
    } catch {
      return false;
    }
  },

  isFavorite(id: string): boolean {
    try {
      return NativeModules.TvCoreModule.isFavorite(id);
    } catch {
      return false;
    }
  },

  clearFavorites(): boolean {
    try {
      return NativeModules.TvCoreModule.clearFavorites();
    } catch {
      return false;
    }
  },

  getSearchWords(): string[] {
    return parseJson<string[]>(callString('getSearchWords'), []);
  },

  addSearchWord(word: string): void {
    callVoid('addSearchWord', word);
  },

  clearSearchWords(): void {
    callVoid('clearSearchWords');
  },

  // ---- 设置工具:日志 / 备份 / 配置导入 ----
  setLogDisk(enabled: boolean): void {
    callVoid('setLogDisk', enabled);
  },

  /** 注入安全 DNS(DoH)服务地址,空则系统 DNS */
  setDohUrl(url: string): void {
    callVoid('setDohUrl', url);
  },

  /** DoH 服务列表 [{name,url}] */
  getDohProviders(): Array<{ name: string; url: string }> {
    try {
      return JSON.parse(callString('getDohProviders') ?? '[]');
    } catch {
      return [];
    }
  },

  getLogPath(): string {
    return callString('getLogPath') ?? '';
  },

  getLogContent(): string {
    return callString('getLogContent') ?? '';
  },

  exportData(): string {
    return callString('exportData') ?? '';
  },

  importData(json: string): boolean {
    try {
      return NativeModules.TvCoreModule.importData(json);
    } catch {
      return false;
    }
  },

  importConfigFile(path: string): number {
    try {
      return NativeModules.TvCoreModule.importConfigFile(path);
    } catch {
      return 0;
    }
  },

  // ---- 弹幕 ----
  /** 解析 B 站 XML 弹幕 -> DanmuItem[]。 */
  parseDanmuXml(xml: string, startPosition = 0): Array<{ p: string; t: string }> {
    return parseJson<Array<{ p: string; t: string }>>(
      callString('parseDanmuXml', xml, startPosition),
      []
    );
  },

  /** QQ comment JSON -> B 站 XML。 */
  commentJsonToXml(body: string): string {
    return callString('commentJsonToXml', body) ?? '';
  },

  /** 弹幕搜索结果解析。 */
  parseDanmuSearchList(body: string): DanmuSearchItem[] {
    return parseJson<DanmuSearchItem[]>(callString('parseDanmuSearchList', body), []);
  },

  /** 内置弹幕搜索接口结果解析(baseUrl 补全相对地址)。 */
  parseBuiltinDanmuSearchList(body: string, baseUrl: string): DanmuSearchItem[] {
    return parseJson<DanmuSearchItem[]>(
      callString('parseBuiltinDanmuSearchList', body, baseUrl),
      []
    );
  },

  /** 从弹幕搜索响应提取直链。 */
  parseDanmuUrl(body: string): string {
    return callString('parseDanmuUrl', body) ?? '';
  },

  /** 通用文本 GET。 */
  httpGet(url: string, timeoutMs = 15000): string {
    return callString('httpGet', url, timeoutMs) ?? '';
  },

  /** 异步通用 GET(网络在原生后台线程,JS 不阻塞)。 */
  httpGetAsync(url: string, timeoutMs = 15000): Promise<string> {
    return NativeModules.TvCoreModule.httpGetAsync(url, timeoutMs);
  },

  httpGetWithHeadersAsync(
    url: string,
    headers: Record<string, string> = {},
    timeoutMs = 15000
  ): Promise<string> {
    return NativeModules.TvCoreModule.httpGetWithHeadersAsync(
      url,
      JSON.stringify(headers),
      timeoutMs
    );
  },

  httpGetWithHeaders(url: string, headers: Record<string, string> = {}, timeoutMs = 15000): string {
    return callString('httpGetWithHeaders', url, JSON.stringify(headers), timeoutMs) ?? '';
  },

  /** 直播 EPG 抓取解析。 */
  fetchEpg(address: string, channelName: string, date: string): EpgProgram[] {
    return parseJson<EpgProgram[]>(callString('fetchEpg', address, channelName, date), []);
  },

  /** 异步直播 EPG 抓取解析。 */
  fetchEpgAsync(address: string, channelName: string, date: string): Promise<EpgProgram[]> {
    return NativeModules.TvCoreModule.fetchEpgAsync(address, channelName, date)
      .then((raw: string) => parseJson<EpgProgram[]>(raw, []))
      .catch(() => [] as EpgProgram[]);
  },

  /** 打开系统 WebView 视频嗅探页。 */
  openSniffer(url = ''): void {
    callVoid('openSniffer', url);
  },
};

export interface DanmuSearchItem {
  name: string;
  url: string;
  builtIn?: boolean;
}

export interface EpgProgram {
  title: string;
  start: string;
  end: string;
  now?: number;
}

/** 旧项目内置弹幕搜索接口。 */
export const DANMU_BUILTIN_API = 'https://logvardanmu.konfan.cn/87654321';

function callString(method: keyof NativeModulesMap['TvCoreModule'], ...args: unknown[]): string | null {
  try {
    const fn = NativeModules.TvCoreModule[method] as (...params: unknown[]) => string | null;
    return fn(...args);
  } catch (e) {
    console.error(`TvCoreModule.${String(method)} failed`, e);
    return null;
  }
}

function callVoid(method: keyof NativeModulesMap['TvCoreModule'], ...args: unknown[]): void {
  try {
    const fn = NativeModules.TvCoreModule[method] as (...params: unknown[]) => void;
    fn(...args);
  } catch (e) {
    console.error(`TvCoreModule.${String(method)} failed`, e);
  }
}
