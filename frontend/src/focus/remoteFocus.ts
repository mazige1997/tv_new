/**
 * TV 遥控器 D-pad 焦点管理器 (2026-12-17)
 *
 * 背景:真 TV 上方向键/OK键无反应——MainActivity 从未实现 D-pad 导航,
 * Lynx 无内置空间导航引擎(:focus 只是触摸/输入框焦点,方向键触发不了)。
 * 方案:原生捕获方向键经 LynxEventBus 发 "dpadKey" 事件,本管理器用 Lynx
 * createSelectorQuery selectAll('.tv-focusable') + boundingClientRect 拿节点位置,
 * 按几何方向选最近元素,通过订阅通知 TvFocusable 切 .rf-focused class,OK 触发注册 tap。
 *
 * 稳定关联:每个注册项有唯一 token(object 身份),组件比较 token 而非数字下标,
 * 条件渲染/切页导致注册项增删时不会错位。位置数组与 registrations 顺序一致
 * (都随 DOM 挂载顺序),focusPos 是位置下标,焦点 token = registrations[focusPos].token。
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
  onTap?: () => void;
}

const registrations: Registration[] = [];
let focusPos = -1; // 位置下标,-1=无焦点
type FocusListener = (token: object | null) => void;
const focusListeners = new Set<FocusListener>();

/** 注册一个可聚焦项。返回 token(唯一身份)与注销函数。 */
export function registerFocusable(onTap?: () => void): { token: object; unregister: () => void } {
  const token = {};
  const reg: Registration = { token, onTap };
  registrations.push(reg);
  return {
    token,
    unregister: () => {
      const i = registrations.findIndex((r) => r.token === token);
      if (i >= 0) registrations.splice(i, 1);
      if (focusPos >= registrations.length) focusPos = registrations.length - 1;
      notifyFocus();
    },
  };
}

export function subscribeFocus(fn: FocusListener): () => void {
  focusListeners.add(fn);
  return () => focusListeners.delete(fn);
}

function currentToken(): object | null {
  return focusPos >= 0 && focusPos < registrations.length
    ? registrations[focusPos].token
    : null;
}

function notifyFocus() {
  const token = currentToken();
  focusListeners.forEach((fn) => fn(token));
}

/** 查询所有 .tv-focusable 节点位置(相对 LynxView)。 */
function queryRects(): Promise<Rect[]> {
  return new Promise((resolve) => {
    try {
      (globalThis as any).lynx
        .createSelectorQuery()
        .selectAll('.tv-focusable')
        .invoke({
          method: 'boundingClientRect',
          params: { relativeTo: null },
          success: (res: any) => {
            const arr = Array.isArray(res) ? res : res?.data || [];
            resolve(arr.map((r: any) => ({
              x: Number(r.left ?? r.x ?? 0),
              y: Number(r.top ?? r.y ?? 0),
              width: Number(r.width ?? (r.right ?? 0) - (r.left ?? 0)),
              height: Number(r.height ?? (r.bottom ?? 0) - (r.top ?? 0)),
            })));
          },
          fail: () => resolve([]),
        })
        .exec();
    } catch {
      resolve([]);
    }
  });
}

/** 空间导航:按方向选最近的对齐候选(对齐优先,再取主轴距离)。 */
function pickNext(rects: Rect[], cur: number, dir: DpadDir): number {
  if (rects.length === 0) return 0;
  const c = rects[Math.min(cur, rects.length - 1)];
  const cx = c.x + c.width / 2;
  const cy = c.y + c.height / 2;
  let best = -1;
  let bestScore = Infinity;

  rects.forEach((r, i) => {
    if (i === cur) return;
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
    if (primary <= 0) return;
    const score = primary + secondary * (aligned ? 0.3 : 2.5) - (aligned ? 10000 : 0);
    if (score < bestScore) { bestScore = score; best = i; }
  });

  if (best < 0) {
    return dir === 'up' || dir === 'left'
      ? (cur - 1 + rects.length) % rects.length
      : (cur + 1) % rects.length;
  }
  return best;
}

export async function handleDpadKey(dir: DpadDir): Promise<void> {
  if (registrations.length === 0) return;

  if (dir === 'center') {
    if (focusPos < 0) {
      focusPos = 0;
      notifyFocus();
    } else {
      registrations[focusPos]?.onTap?.();
    }
    return;
  }

  const rects = await queryRects();
  if (rects.length === 0) {
    // 查询失败退化线性导航,保证遥控"有反应"
    focusPos = focusPos < 0
      ? 0
      : dir === 'up' || dir === 'left'
        ? (focusPos - 1 + registrations.length) % registrations.length
        : (focusPos + 1) % registrations.length;
    notifyFocus();
    return;
  }

  if (focusPos < 0) {
    focusPos = dir === 'up' || dir === 'left' ? 0 : rects.length - 1;
  } else {
    focusPos = pickNext(rects, focusPos, dir);
  }
  notifyFocus();
}

export function resetFocus() {
  focusPos = -1;
  notifyFocus();
}
