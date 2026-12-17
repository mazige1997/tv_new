/**
 * TV 遥控器 D-pad 焦点管理器 v3 (2026-12-17, 依据 docs/Lynx能力与特性.md)
 *
 * v2 遗留缺陷(源码/代码审查):
 * 1. App 从未提供 FocusScopeContext,所有控件注册在 'default',而活跃 scope 是
 *    tab 名 → scopedIndices 永远为空,遥控器方向键完全无反应。
 * 2. focusPos 同时当"全局 registrations 下标"和"scope 内下标"使用:
 *    setFocus/注销按全局下标比较,导航按 scope 下标计算,增删/多页时焦点错位。
 * 3. pickNext 里 rects 按 scope 顺序返回,却用 globalI 取值,几何导航结果错误。
 * 4. 线性退化/注销/切 scope 只对新焦点调 true,旧焦点从不收到 false(高亮残留)。
 * 5. 每次按键 queryRects 的 80ms 兜底 timer 不清理;并发按键响应互相覆盖。
 *
 * v3 设计:
 * - 焦点身份用 token(object),不使用数组下标;注销/增删不错位。
 * - rect 查询按 scope 注册顺序对齐;任一缺失退化线性;边界停住(用户决策)。
 * - 焦点变化只通知旧/新两个控件(增量),O(1) 通知。
 * - 按键请求串行队列,避免并发查询乱序;query timer 必定清理。
 */

export type DpadDir = 'up' | 'down' | 'left' | 'right' | 'center';

interface Rect {
  x: number;
  y: number;
  width: number;
  height: number;
}

interface Registration {
  token: object;
  scope: string;
  domId: string;
  onTap?: () => void;
  onFocusChange?: (focused: boolean) => void;
}

/** Lynx runtime 把 lynx 注入为词法全局,不一定是 globalThis 的属性(实测)。 */
function getLynxApi(): any {
  try {
    // @ts-ignore lynx 由 Lynx runtime 注入
    if (typeof lynx !== 'undefined') return lynx;
  } catch {
    // 部分执行平面没有该全局,继续走 globalThis。
  }
  return (globalThis as any).lynx;
}

const registrations = new Map<object, Registration>();
let activeScope = 'default';
let focusedToken: object | null = null;
let domIdSeq = 0;

/** 分配稳定 domId:组件渲染期一次分配,供 select('#id').boundingClientRect 测量。 */
export function allocDomId(): string {
  return `rf-${++domIdSeq}`;
}

/**
 * 注册一个可聚焦项。onTap 由 OK 键触发;onFocusChange 仅在它获得/失去焦点时
 * 被调用一次(增量通知)。返回注销函数与 domId。
 */
export function registerFocusable(
  scope: string,
  domId: string,
  onTap?: () => void,
  onFocusChange?: (focused: boolean) => void
): { token: object; domId: string; unregister: () => void } {
  const token = {};
  registrations.set(token, { token, scope, domId, onTap, onFocusChange });
  return {
    token,
    domId,
    unregister: () => {
      if (!registrations.delete(token)) return;
      if (focusedToken === token) {
        focusedToken = null;
        onFocusChange?.(false);
      }
    },
  };
}

/** 设置活跃 scope(App 切 tab/进详情时调用);切 scope 时清焦点并通知旧焦点失焦。 */
export function setActiveScope(scope: string) {
  if (activeScope === scope) return;
  clearFocus();
  activeScope = scope;
}

function scopedRegistrations(): Registration[] {
  const out: Registration[] = [];
  registrations.forEach((r) => {
    if (r.scope === activeScope) out.push(r);
  });
  return out;
}

function clearFocus() {
  const prev = focusedToken ? registrations.get(focusedToken) : undefined;
  focusedToken = null;
  prev?.onFocusChange?.(false);
}

function setFocused(token: object) {
  if (focusedToken === token) return;
  const prev = focusedToken ? registrations.get(focusedToken) : undefined;
  const next = registrations.get(token);
  focusedToken = token;
  prev?.onFocusChange?.(false);
  next?.onFocusChange?.(true);
}

/** 串行化按键处理:上一键的位置查询完成后才处理下一键,避免并发乱序。 */
let keyQueue: Promise<void> = Promise.resolve();
export function handleDpadKey(dir: DpadDir): Promise<void> {
  keyQueue = keyQueue.then(() => processDpadKey(dir)).catch(() => {});
  return keyQueue;
}

async function processDpadKey(dir: DpadDir): Promise<void> {
  const regs = scopedRegistrations();
  if (regs.length === 0) return;

  const curIdx = focusedToken ? regs.findIndex((r) => r.token === focusedToken) : -1;

  if (dir === 'center') {
    if (curIdx < 0) {
      setFocused(regs[0].token);
    } else {
      regs[curIdx].onTap?.();
    }
    return;
  }

  if (curIdx < 0) {
    setFocused((dir === 'up' || dir === 'left' ? regs[0] : regs[regs.length - 1]).token);
    return;
  }

  const scopeAtStart = activeScope;
  const rects = await queryRects(regs);
  // 查询期间切了页面(scope 变化)或焦点已被注销:丢弃本次方向键。
  if (activeScope !== scopeAtStart) return;
  const freshIdx = regs.findIndex((r) => r.token === focusedToken);
  if (freshIdx < 0) return;

  const current = rects[freshIdx];
  if (!current || rects.some((r) => !r)) {
    // 查询失败/部分缺失:退化为 scope 内线性导航,保证遥控"有反应";边界停住。
    const next = dir === 'up' || dir === 'left' ? freshIdx - 1 : freshIdx + 1;
    if (next >= 0 && next < regs.length) setFocused(regs[next].token);
    return;
  }

  const nextIdx = pickNext(rects as Rect[], freshIdx, dir);
  if (nextIdx >= 0) setFocused(regs[nextIdx].token);
}

/** 空间导航:按方向选最近的对齐候选;找不到返回 -1(边界停住,不环绕)。 */
function pickNext(rects: Rect[], curIdx: number, dir: DpadDir): number {
  const c = rects[curIdx];
  if (!c) return -1;
  const cx = c.x + c.width / 2;
  const cy = c.y + c.height / 2;
  let best = -1;
  let bestScore = Infinity;

  for (let i = 0; i < rects.length; i++) {
    if (i === curIdx) continue;
    const r = rects[i];
    if (!r) continue;
    const dx = r.x + r.width / 2 - cx;
    const dy = r.y + r.height / 2 - cy;
    let primary = 0;
    let secondary = 0;
    let aligned = false;
    if (dir === 'up' || dir === 'down') {
      primary = dir === 'up' ? -dy : dy;
      secondary = Math.abs(dx);
      aligned = secondary <= Math.max(c.width, r.width) / 2 + 8;
    } else {
      primary = dir === 'left' ? -dx : dx;
      secondary = Math.abs(dy);
      aligned = secondary <= Math.max(c.height, r.height) / 2 + 8;
    }
    if (primary <= 0) continue;
    const score = primary + secondary * (aligned ? 0.3 : 2.5) - (aligned ? 10000 : 0);
    if (score < bestScore) {
      bestScore = score;
      best = i;
    }
  }
  return best;
}

/**
 * 批量查询当前 scope 全部可聚焦项的位置(相对 LynxView)。
 *
 * Lynx 源码事实(docs/Lynx能力与特性.md §5):
 *  - selectAll() 不支持 invoke/任何测量(SelectorQuery.ts:248 直接报错);
 *  - boundingClientRect 只在单节点 INodesRef 上;
 *  - SelectorQuery 是 task 累积 + 一次 exec 提交,把 scope 内所有单节点查询
 *    放进同一个 query,一次 exec 原生往返全回。
 * 返回数组与 regs 一一对应;缺失项为 null(调用方退化线性导航)。
 */
function queryRects(regs: Registration[]): Promise<Array<Rect | null>> {
  return new Promise((resolve) => {
    const empty = (): null[] => regs.map(() => null);
    try {
      const lynxApi = getLynxApi();
      if (!lynxApi?.createSelectorQuery) return resolve(empty());
      const byId = new Map<string, Rect>();
      let received = 0;
      let settled = false;
      let timer: ReturnType<typeof setTimeout> | null = null;
      const finish = () => {
        if (settled) return;
        settled = true;
        if (timer) clearTimeout(timer);
        resolve(regs.map((r) => byId.get(r.domId) ?? null));
      };
      const q = lynxApi.createSelectorQuery();
      for (const reg of regs) {
        // boundingClientRect 是元素 UI 方法:本项目 runtime 的 NodesRef 原型
        // 没有直接方法,必须 invoke(见 docs/Lynx能力与特性.md §5.2)。
        const onRect = (rect: any) => {
          if (rect) {
            byId.set(reg.domId, {
              x: Number(rect.left ?? rect.x ?? 0),
              y: Number(rect.top ?? rect.y ?? 0),
              width: Number(rect.width ?? (rect.right ?? 0) - (rect.left ?? 0)),
              height: Number(rect.height ?? (rect.bottom ?? 0) - (rect.top ?? 0)),
            });
          }
          received += 1;
          if (received >= regs.length) finish();
        };
        q.select(`#${reg.domId}`).invoke({
          method: 'boundingClientRect',
          success: onRect,
          fail: () => onRect(null),
        });
      }
      q.exec();
      // 兜底:个别回调丢失时不阻塞按键队列(缺失项走线性导航)。
      timer = setTimeout(finish, 80);
    } catch {
      resolve(empty());
    }
  });
}
