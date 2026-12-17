/**
 * ReactLynx 全局类型:宿主通过 LynxEnv.registerModule("TvCoreModule", ...) 注入。
 * 所有方法最终落到 Rust core (libnewtv_core.so) 的 JNI 入口,详见 android/.../TvCoreModule.kt。
 */
declare global {
  interface NativeModulesMap {
    TvCoreModule: {
      /** Rust 是否成功加载;false 时 Kotlin 侧提供纯 Java 兜底实现 */
      getRustAvailable(): boolean;
      /** 运行时设备形态 JSON:{form,isTv,touchscreen,widthDp,heightDp,density} */
      getDeviceProfile(): string | null;
      md5Hex(input: string): string | null;
      joinUrl(parent: string, child: string): string | null;
      /** 直播源解析,返回 JSON 数组字符串 */
      parseLive(text: string): string | null;
      /** 从 URL 拉取直播源并解析,返回分组 JSON 数组字符串 */
      fetchLive(url: string): string | null;
      /** 异步拉取直播源(Promise,后台线程执行不阻塞 JS) */
      fetchLiveAsync(url: string): Promise<string>;
      // ---- Promise 异步变体:网络/爬虫在原生后台线程池执行,JS 线程零阻塞 ----
      loadSitesAsync(apiUrl: string, configKey: string | null): Promise<number>;
      loadConfigTextAsync(configText: string, configKey: string | null): Promise<number>;
      homeContentAsync(key: string, filter: boolean): Promise<string>;
      categoryContentAsync(
        key: string,
        tid: string,
        page: string,
        filter: boolean,
        extend: string
      ): Promise<string>;
      detailContentAsync(key: string, ids: string): Promise<string>;
      searchContentAsync(key: string, keyword: string, quick: boolean, page: string): Promise<string>;
      playerContentAsync(key: string, flag: string, id: string, vipFlags: string): Promise<string>;
      getRecommendListAsync(): Promise<string>;
      /** 配置解码(AES/2423),返回明文配置 JSON */
      decodeConfig(body: string, key: string | null): string | null;
      /** M3U8 去广告,返回 {content, removedAds} */
      purifyM3u8(tsUrlPre: string, content: string, adsJson: string): string | null;
      /** 应用配置(JSON 字符串),未配置时返回 "{}" */
      getAppConfig(): string;
      saveAppConfig(json: string): boolean;
      /** 首屏推荐数据(JSON 字符串):{demo:boolean, content:...} */
      getRecommendList(): string;
      // ---- spider 站点数据 ----
      /** 从订阅 URL 拉取配置并返回站点数 */
      loadSites(apiUrl: string, configKey: string | null): number;
      /** 直接加载配置文本并返回站点数 */
      loadConfigText(configText: string, configKey: string | null): number;
      hasSites(): boolean;
      /** 站点列表 JSON 数组字符串 */
      getSites(): string;
      homeContent(key: string, filter: boolean): string;
      homeVideoContent(key: string): string;
      categoryContent(key: string, tid: string, page: string, filter: boolean, extend: string): string;
      detailContent(key: string, ids: string): string;
      searchContent(key: string, keyword: string, quick: boolean, page: string): string;
      playerContent(key: string, flag: string, id: string, vipFlags: string): string;
      /** 打开原生播放器(复用 player 模块) */
      openPlayer(url: string, title: string): void;
      /** 打开原生播放器(带请求头、parse 标记、直播全屏与多线路) */
      openPlayerEx(
        url: string,
        title: string,
        headers: string,
        parse: string,
        isLive: boolean,
        urlsJson: string
      ): void;
      /** 带播放列表的播放器:点播上/下集、直播上/下台与左右切线路 */
      openPlayerWithList(
        url: string,
        title: string,
        headers: string,
        parse: string,
        isLive: boolean,
        urlsJson: string,
        itemsJson: string,
        index: number,
        siteKey: string,
        flag: string,
        vipFlagsJson: string
      ): void;
      /** 详情页小窗播放:显示/隐藏/是否可见 */
      showMiniPlayer(url: string, headers: string, title: string): void;
      /** 带完整剧集列表的小窗播放(进全屏选集用) */
      showMiniPlayerWithList(
        url: string,
        headers: string,
        title: string,
        itemsJson: string,
        index: number,
        siteKey: string,
        flag: string,
        vipFlagsJson: string
      ): void;
      hideMiniPlayer(): void;
      hideMiniForExpand(): void;
      isMiniPlayerVisible(): boolean;
      consumeSystemBack(): void;
      /** 观看历史(JSON 数组字符串) */
      getHistory(): string | null;
      addHistory(itemJson: string): boolean;
      clearHistory(): boolean;
      /** 传输:本地服务地址、状态与已上传文件 */
      getTransferAddress(): string;
      getPushAddressPrefix(): string;
      isTransferServerRunning(): boolean;
      getTransferFiles(): string;
      deleteTransferFile(name: string): boolean;
      /** 弹出远程搜索二维码(手机扫码打开本机 Web 管理页推送搜索词) */
      showRemoteSearchQr(): void;
      /** 弹出传输页二维码(扫码打开浏览器上传文件) */
      showTransferQr(): void;
      /** 弹出推送页二维码(扫码获取推送地址前缀) */
      showPushQr(): void;
      /** 轻量工具 */
      showToast(message: string): void;
      getAppVersion(): string | null;
      openExternalUrl(url: string): void;
      clearAppCache(): boolean;
      /** 退出应用/返回桌面,供 TV 遥控器返回键使用 */
      exitApp(): void;
      /** 图片代理:把可能被防盗链的图片 URL 转成本地代理地址 */
      imageUrl(url: string): string | null;
      /** 复制文本到剪贴板(复制播放地址) */
      copyText(text: string): void;
      /** 收藏列表(JSON 数组字符串) */
      getFavorites(): string | null;
      toggleFavorite(itemJson: string): boolean;
      isFavorite(id: string): boolean;
      clearFavorites(): boolean;
      /** 快速搜索历史词(JSON 数组字符串) */
      getSearchWords(): string | null;
      addSearchWord(word: string): void;
      clearSearchWords(): void;
      /** 日志落盘开关与查看(对齐旧 LOG_DISK) */
      setLogDisk(enabled: boolean): void;
      getLogPath(): string | null;
      getLogContent(): string | null;
      /** 安全 DNS(DoH) */
      setDohUrl(url: string): void;
      getDohProviders(): string | null;
      /** 数据备份/恢复:导出全部配置为 JSON,导入并合并 */
      exportData(): string | null;
      importData(json: string): boolean;
      /** 配置本地导入:读取本地配置文件文本并加载站点 */
      importConfigFile(path: string): number;
      // ---- 弹幕(数据解析走 Rust core) ----
      parseDanmuXml(xml: string, startPosition: number): string | null;
      commentJsonToXml(body: string): string | null;
      parseDanmuSearchList(body: string): string | null;
      parseBuiltinDanmuSearchList(body: string, baseUrl: string): string | null;
      parseDanmuUrl(body: string): string | null;
      /** 通用文本 GET(弹幕/EPG 接口) */
      httpGet(url: string, timeoutMs: number): string | null;
      httpGetWithHeaders(url: string, headersJson: string, timeoutMs: number): string | null;
      /** 异步 GET/EPG(Promise,后台线程) */
      httpGetAsync(url: string, timeoutMs: number): Promise<string>;
      httpGetWithHeadersAsync(url: string, headersJson: string, timeoutMs: number): Promise<string>;
      fetchEpgAsync(address: string, channelName: string, date: string): Promise<string>;
      /** 直播 EPG:返回 [{title,start,end,now}] */
      fetchEpg(address: string, channelName: string, date: string): string | null;
      /** 打开视频网页嗅探页 */
      openSniffer(url: string): void;
    };
  }

  const NativeModules: NativeModulesMap;
}

export {};
