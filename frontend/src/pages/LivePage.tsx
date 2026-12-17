import { useEffect, useRef, useState } from '@lynx-js/react';
import { useAsyncGuard } from '../hooks/useAsyncGuard.js';
import { useMeasuredHeader } from '../hooks/useMeasuredHeader.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import type { EpgProgram } from '../bridge/nativeCore.js';
import { DEFAULT_LIVE_URL, parseLiveGroups } from '../types.js';
import type { LiveChannel } from '../types.js';

interface LivePageProps {
  /** 来自设置项“直播源”;未配置时用 migu 实测源。 */
  sourceUrl?: string;
  /** 来自设置项“EPG节目单接口”,空则不展示节目单。 */
  epgUrl?: string;
  /** 页面是否处于活动状态(保活挂载,App 传 !detail && tab==='live')。 */
  active?: boolean;
  /** 上次播放的频道名(持久化),进直播自动起播它,无则第一个频道。 */
  lastChannel?: string;
  /** <list list-type="flow"> 的列数,由 App 依屏幕短边计算(与 CSS cols-N 一致) */
  columns: number;
  /** App 预算的 list 高度(CSS px),已扣除底栏与页面 padding */
  listBudgetPx: number;
}

/** 本地日期 yyyy-MM-dd(EPG 接口 date 参数)。 */
function todayString(): string {
  const d = new Date();
  const p = (n: number) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** 节目单当前正在播出的节目:优先 now 标记,否则按 start/end 时间比较。 */
function currentProgram(list: EpgProgram[]): EpgProgram | null {
  if (!list || list.length === 0) return null;
  const marked = list.find((p) => p.now === 1);
  if (marked) return marked;
  const now = Date.now();
  const parse = (s: string): number => {
    if (!s) return NaN;
    // 兼容 "2026-12-12 21:00:00" 与 XMLTV "20261212210000 +0800"。
    // 带时区的按其时区换算成本地时间(代码审查P2-14:之前忽略时区,跨区源节目单错位)。
    const tz = s.match(/([+-])(\d{2})(\d{2})\s*$/);
    const m = s.match(/(\d{4})-?(\d{2})-?(\d{2})[ T](\d{2}):?(\d{2})/);
    if (!m) return NaN;
    const local = new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]);
    if (tz) {
      // 源时区偏移(+0800 → +480min);换算:源视作UTC再减源偏移,加用户本地偏移。
      const srcOffsetMin = (tz[1] === '+' ? 1 : -1) * (+tz[2] * 60 + +tz[3]);
      const asUtc = Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]);
      return asUtc - srcOffsetMin * 60000 - local.getTimezoneOffset() * 60000;
    }
    return local.getTime();
  };
  for (const p of list) {
    const start = parse(p.start);
    const end = parse(p.end);
    if (!Number.isNaN(start) && !Number.isNaN(end) && now >= start && now < end) return p;
  }
  return null;
}

export function LivePage(props: LivePageProps) {
  const [channels, setChannels] = useState<LiveChannel[]>([]);
  const [group, setGroup] = useState<string>('');
  const [active, setActive] = useState<LiveChannel | null>(null);
  const [sourceUrl, setSourceUrl] = useState<string>(props.sourceUrl || DEFAULT_LIVE_URL);
  const [loading, setLoading] = useState(false);
  // 频道分组密码:已解锁的分组名集合 + 待验证分组 + 输入缓冲。
  const [unlocked, setUnlocked] = useState<string[]>([]);
  const [pendingGroup, setPendingGroup] = useState<string>('');
  const [passwordDraft, setPasswordDraft] = useState<string>('');
  const [passwordError, setPasswordError] = useState<string>('');
  // 当前聚焦频道的 EPG 节目单。
  const [epgList, setEpgList] = useState<EpgProgram[]>([]);
  // A6:频道列表交给 Lynx <list> 原生回收复用,migu 等数百频道不再 JS 分批。

  // 代际守卫:快速切源/卸载后,迟到的旧响应不得覆盖新状态(代码审查 P0-4)。
  const guard = useAsyncGuard();
  const loadSource = (url: string) => {
    if (!url.trim()) return;
    guard.invalidate();
    const gen = guard.begin();
    // 切源作废在途 EPG 请求与防抖 timer,避免旧频道节目单写回新源。
    epgSeqRef.current += 1;
    if (epgTimerRef.current) {
      clearTimeout(epgTimerRef.current);
      epgTimerRef.current = null;
    }
    setEpgList([]);
    setSourceUrl(url);
    setLoading(true);
    // 异步桥:直播源下载+解析在原生后台线程,JS 不阻塞(此前整页冻结直到完成)。
    nativeCore
      .fetchLiveAsync(url)
      .catch(() => '[]')
      .then((raw) => {
        if (!guard.isValid(gen)) return; // 过期响应丢弃
        const list = parseLiveGroups(raw);
        setChannels(list);
        setActive(null);
        setGroup('');
        setUnlocked([]);
        setLoading(false);
      });
  };

  // 设置页改动直播源后立即重新加载;未配置时用 migu 实测源。
  useEffect(() => {
    const url = props.sourceUrl || DEFAULT_LIVE_URL;
    loadSource(url);
  }, [props.sourceUrl]);

  // 分组筛选按钮:不展示名为"直播"的默认分组(用户要求去掉"全部/直播/重新加载"三个入口),
  // 该分组频道仍在默认"全部"视图中可见、可直接点击播放。
  const groups = Array.from(new Set(channels.map((c) => c.group || '直播')))
    .filter((g) => g !== '直播');
  const visible = group ? channels.filter((c) => (c.group || '直播') === group) : channels;

  // EPG 展示计算:当前节目 + 下一节目。
  const nowProgram = currentProgram(epgList);
  const nowIndex = nowProgram ? epgList.indexOf(nowProgram) : -1;
  const nextProgram = nowIndex >= 0 ? epgList[nowIndex + 1] ?? null : epgList[0] ?? null;
  const showEpg = Boolean(props.epgUrl && active && epgList.length > 0);

  /** 查询某分组的密码(取该组首个频道的 groupPassword)。 */
  const passwordOf = (groupName: string): string =>
    channels.find((c) => (c.group || '直播') === groupName)?.groupPassword ?? '';

  const isUnlocked = (groupName: string): boolean => unlocked.includes(groupName);

  /** 聚焦频道时按 EPG 接口拉取节目单(对齐旧 LivePlayActivity EPG 请求)。异步桥。
   *  防抖 300ms + 代际守卫:遥控器快速扫过频道列表时,每个频道都发一次 EPG
   *  网络请求既浪费也乱序(旧响应覆盖新频道),防抖后只请求停留的最终频道。 */
  const epgTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const epgSeqRef = useRef(0);
  const loadEpg = (ch: LiveChannel): void => {
    const epgBase = props.epgUrl;
    if (!epgBase) { setEpgList([]); return; }
    if (epgTimerRef.current) clearTimeout(epgTimerRef.current);
    const seq = ++epgSeqRef.current;
    const epgTag = ch.epg || ch.name;
    epgTimerRef.current = setTimeout(() => {
      epgTimerRef.current = null;
      nativeCore
        .fetchEpgAsync(epgBase, epgTag, todayString())
        .then((list) => {
          if (seq === epgSeqRef.current) setEpgList(list);
        })
        .catch(() => {});
    }, 300);
  };

  // 卸载清理 EPG 防抖 timer 并作废在途请求。
  useEffect(() => () => {
    epgSeqRef.current += 1;
    if (epgTimerRef.current) {
      clearTimeout(epgTimerRef.current);
      epgTimerRef.current = null;
    }
  }, []);

  /** 进入分组/播放频道前校验分组密码,与旧项目 isNeedInputPassword 一致。 */
  const requireGroup = (groupName: string, then: () => void): void => {
    const pwd = passwordOf(groupName);
    if (pwd && !isUnlocked(groupName)) {
      setPendingGroup(groupName);
      setPasswordDraft('');
      setPasswordError('');
      return;
    }
    then();
  };

  const submitPassword = () => {
    const pwd = passwordOf(pendingGroup);
    if (passwordDraft === pwd) {
      setUnlocked((prev) => (prev.includes(pendingGroup) ? prev : [...prev, pendingGroup]));
      setGroup(pendingGroup);
      setPendingGroup('');
      setPasswordDraft('');
      setPasswordError('');
      nativeCore.showToast('密码正确');
    } else {
      setPasswordError('密码错误');
    }
  };

  /**
   * 打开直播播放器:传入完整频道列表,播放器内
   * 上/下键切到下一台(不同名),左/右键切同台线路。
   */
  const playChannel = (ch: LiveChannel, lineIndex = 0) => {
    const groupName = ch.group || '直播';
    requireGroup(groupName, () => {
      const url = ch.urls[lineIndex] ?? ch.urls[0];
      if (!url) return;
      // 播放列表只含「无密码分组 + 已解锁分组 + 当前组」,
      // 避免播放中上/下切台绕过密码进入受保护分组。
      const playable = channels.filter((c) => {
        const g = c.group || '直播';
        const pwd = passwordOf(g);
        return !pwd || isUnlocked(g) || g === groupName;
      });
      const items = playable.map((c) => ({ name: c.name, urls: c.urls }));
      const index = Math.max(0, playable.findIndex((c) => c.name === ch.name && c.group === ch.group));
      // 记忆上次频道:下次进直播自动起播(持久化到 AppConfig,重启保持)。
      const cfg = nativeCore.getConfig();
      if (cfg.liveLastChannel !== ch.name) {
        nativeCore.saveConfig({ ...cfg, liveLastChannel: ch.name });
      }
      nativeCore.openPlayer(
        url,
        ch.name,
        '',
        '0',
        true,
        ch.urls,
        items,
        index
      );
    });
  };

  // 进直播直接播放(用户要求:不先展示频道列表):
  // 页面由隐藏变可见(active false->true)时,自动起播上次频道(持久化)
  // 或第一个可用频道;播放器按返回回到列表(active 未变)不会重复自动起播,
  // 由用户手动选台;再次切走切回直播 tab 时重新自动起播。
  const autoStartRef = useRef(false);
  useEffect(() => {
    if (!props.active) {
      autoStartRef.current = false;
      return;
    }
    if (autoStartRef.current || channels.length === 0) return;
    autoStartRef.current = true;
    const target =
      (props.lastChannel ? channels.find((c) => c.name === props.lastChannel) : null) ??
      channels[0];
    playChannel(target);
  }, [props.active, channels.length]);

  // 头部(分组/线路/EPG)高度由 layoutchange 实测,预算减去它即 list 高度。
  const [headerHeight, onHeaderLayout] = useMeasuredHeader();
  const listHeight = Math.max(480, props.listBudgetPx - headerHeight);

  return (
    <view className="page live-page">
      <view bindlayoutchange={onHeaderLayout('head')}>
      {/* 不显示"直播"标题:顶部常驻导航已标明当前页;
          分组筛选点已选分组可取消回到全部视图。 */}
      {groups.length > 0 ? (
        <view className="live-actions">
          {groups.map((g) => (
            <TvFocusable
              key={g}
              className="pill"
              onTap={() => requireGroup(g, () => setGroup(group === g ? '' : g))}
            >
              <text className="pill__text" text-maxline="1">{`${g}${passwordOf(g) ? (isUnlocked(g) ? ' 🔓' : ' 🔒') : ''}`}</text>
            </TvFocusable>
          ))}
        </view>
      ) : null}


      {active ? (
        <view className="live-lines">
          <text className="live-lines__title">{`${active.name} · 选择线路`}</text>
          <view className="live-lines__list">
            {active.urls.map((u, i) => (
              <TvFocusable
                key={`${u}-${i}`}
                className="line-chip"
                onTap={() => playChannel(active, i)}
              >
                <text className="line-chip__text" text-maxline="1">{`线路 ${i + 1}`}</text>
              </TvFocusable>
            ))}
          </view>
          <TvFocusable className="pill" onTap={() => setActive(null)}>
            <text className="pill__text">收起</text>
          </TvFocusable>
        </view>
      ) : null}
      </view>

      {/* A6:频道列表走 <list> 网格回收;焦点进入频道时拉 EPG,行为不变。 */}
      {props.active !== false && visible.length > 0 && listHeight > 0 ? (
        <list
          id="live-channel-list"
          className="card-list"
          style={{ height: `${listHeight}px` }}
          scroll-y="true"
          list-type="flow"
          span-count={props.columns}
          preload-buffer-count={4}
          {...({ 'list-main-axis-gap': 14, 'list-cross-axis-gap': 14 } as any)}
        >
          {visible.map((ch) => (
            <list-item
              key={`${ch.group}-${ch.name}`}
              item-key={`${ch.group}-${ch.name}`}
              className="card-list-item"
            >
              <TvFocusable
                className={`channel-card ${active?.name === ch.name ? 'is-active' : ''}`}
                onTap={() => playChannel(ch)}
                onFocus={() => { setActive(ch); loadEpg(ch); }}
              >
                <text className="channel-card__name" text-maxline="1">{ch.name}</text>
                <text className="channel-card__group" text-maxline="1">{`${ch.group} · ${ch.urls.length} 线路`}</text>
              </TvFocusable>
            </list-item>
          ))}
        </list>
      ) : null}
      {channels.length === 0 && !loading ? (
        <text className="empty-hint">加载失败或源为空,请检查直播源设置或重启应用。</text>
      ) : null}

      {/* EPG 节目单(对齐旧项目底部节目条):当前频道正在播出/下一节目 */}
      {showEpg ? (
        <view className="epg-panel">
          <text className="epg-panel__title">{`${active!.name} · 节目单`}</text>
          {nowProgram ? (
            <text className="epg-panel__now" text-maxline="1">{`正在播出: ${nowProgram.title}`}</text>
          ) : null}
          {nextProgram ? (
            <text className="epg-panel__next" text-maxline="1">{`接下来: ${nextProgram.title}`}</text>
          ) : null}
        </view>
      ) : null}

      {/* 分组密码弹窗(对齐旧项目 LivePasswordComposeDialog) */}
      {pendingGroup ? (
        <view className="settings-sheet">
          <text className="settings-sheet__title">{`${pendingGroup} 需要密码`}</text>
          <input
            className="setting-input"
            placeholder="输入频道分组密码"
            bindinput={(e: any) => setPasswordDraft(e?.detail?.value ?? '')}
          />
          {passwordError ? <text className="settings-sheet__text" text-maxline="1">{passwordError}</text> : null}
          <TvFocusable className="pill" onTap={submitPassword}>
            <text className="pill__text">确定</text>
          </TvFocusable>
          <TvFocusable className="pill" onTap={() => { setPendingGroup(''); setPasswordError(''); }}>
            <text className="pill__text">取消</text>
          </TvFocusable>
        </view>
      ) : null}
    </view>
  );
}
