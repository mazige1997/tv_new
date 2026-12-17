/**
 * TV 遥控器 D-pad 焦点管理器 v2 (2026-12-17, 设计文档 §3.3)
 *
 * v1 缺陷(代码审查 P0-1): focusPos 既是注册数组下标又是位置下标,两者顺序
 * 依赖 DOM 挂载顺序一致;App 页面保活(display:none)使隐藏页控件仍注册、
 * selectAll 仍命中 → 焦点错位、OK 触发隐藏页元素;register/unregister 全量广播
 * 150+ 订阅者 → 挂载 2.2 万次回调,按键延迟。
 *
 * v2 设计:
 * - token 身份:注册返回唯一 object,组件比较 token 不比较下标,增删不错位
 * - FocusScope:页面级作用域(App 按当前 tab/详情 设置活跃 scope),隐藏页
 *   控件不参与导航 —— 不依赖 uiappear(其语义是视口曝光,滚动出屏也触发,不可用)
 * - 增量通知:只在焦点变化时调用旧/新两个 token 的监听器,每次按键 2 次 setState
 * - 边界停住(用户决策 2026-12-17):方向无候选时焦点不动
 * - 位置查询:按键时 selectAll('.tv-focusable') + boundingClientRect 一次拿全部,
 *   顺序与注册顺序一致(均随 DOM 挂载顺序);查询失败退化线性导航保证有反应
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
  onTap?: () => void;
  onFocusChange?: (focused: boolean) => void;
}

const registrations: Registration[] = [];
let activeScope = 'default';
let focusPos = -1; // 指向 registrations 下标(仅在该 scope 的可见注册序列中语义有效)
type ScopedListener = (focused: boolean) => void;

/**
 * 注册一个可聚焦项。onTap 由 OK 键触发;onFocusChange 是该控件的焦点变化回调
 * (仅在它获得/失去焦点时被调用,增量通知)。返回注销函数。
 */
export function registerFocusable(
  scope: string,
  onTap?: () => void,
  onFocusChange?: ScopedListener
): { token: object; unregister: () => void } {
  const token = {};
  registrations.push({ token, scope, onTap, onFocusChange });
  return {
    token,
    unregister: () => {
      const i = registrations.findIndex((r) => r.token === token);
      if (i < 0) return;
      const wasFocused = i === focusPos;
      registrations.splice(i, 1);
      if (wasFocused) {
        focusPos = -1;
        onFocusChangeRef?.(false);
      } else if (i < focusPos) {
        focusPos--;
      }
    },
  };
}

let onFocusChangeRef: ((focused: boolean) => void) | null = null;
/** 供原生/外部查询当前焦点是否生效。 */
export function setFocusChangeHook(fn: (focused: boolean) => void) {
  onFocusChangeRef = fn;
}

/** 设置活跃 scope(App 切 tab/进详情时调用);切 scope 清焦点。 */
export function setActiveScope(scope: string) {
  if (activeScope === scope) return;
  activeScope = scope;
  focusPos = -1;
}

export function subscribeScope(fn: (scope: string) => void): () => void {
  scopeListeners.add(fn);
  return () => scopeListeners.delete(fn);
}
const scopeListeners = new Set<(scope: string) => void>();

function scopedIndices(): number[] {
  const out: number[] = [];
  registrations.forEach((r, i) => {
    if (r.scope === activeScope) out.push(i);
  });
  return out;
}

function focusRegistration(i: number): Registration | null {
  const idx = scopedIndices();
  if (i < 0 || i >= idx.length) return null;
  return registrations[idx[i]];
}

function setFocus(i: number) {
  const prev = focusPos >= 0 ? registrations[focusPos] : null;
  const next = focusRegistration(i);
  focusPos = i;
  prev?.onFocusChange?.(false);
  next?.onFocusChange?.(true);
}

export async function handleDpadKey(dir: DpadDir): Promise<void> {
  const idx = scopedIndices();
  if (idx.length === 0) return;

  if (dir === 'center') {
    if (focusPos < 0) {
      setFocus(0);
    } else {
      registrations[idx[Math.min(focusPos, idx.length - 1)]]?.onTap?.();
    }
    return;
  }

  const rects = await queryRects();
  if (rects.length === 0 || rects.length !== registrations.length) {
    // 查询失败/数量不符:退化为 scope 内线性导航,保证遥控"有反应"
    const n = idx.length;
    focusPos = focusPos < 0
      ? 0
      : dir === 'up' || dir === 'left'
        ? Math.max(0, focusPos - 1)       // 边界停住(用户决策)
        : Math.min(n - 1, focusPos + 1);
    const prev = focusPos >= 0 ? registrations[idx[focusPos]] : null;
    setFocusFrom(prev);
    return;
  }

  if (focusPos < 0) {
    setFocus(dir === 'up' || dir === 'left' ? 0 : idx.length - 1);
    return;
  }
  const next = pickNext(rects, focusPos, dir, idx);
  if (next >= 0) setFocus(next); // 边界停住:无候选不动
  notifyScope();
}

function setFocusFrom(r: Registration | null) {
  r?.onFocusChange?.(true);
}

function notifyScope() { /* scope 变化订阅保留给未来 UI 联动 */ }

/** 空间导航:按方向选最近的对齐候选;找不到返回 -1(焦点停住)。 */
function pickNext(rects: Rect[], curPos: number, dir: DpadDir, idx: number[]): number {
  const curGlobal = idx[Math.min(curPos, idx.length - 1)];
  const c = rects[curGlobal];
  if (!c) return -1;
  const cx = c.x + c.width / 2;
  const cy = c.y + c.height / 2;
  let best = -1;
  let bestScore = Infinity;

  idx.forEach((globalI, scopedI) => {
    if (globalI === curGlobal || scopedI === curPos) return;
    const r = rects[globalI];
    if (!r) return;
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
    if (score < bestScore) { bestScore = score; best = scopedI; }
  });
  return best;
}

export function resetFocus() {
  focusPos = -1;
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
