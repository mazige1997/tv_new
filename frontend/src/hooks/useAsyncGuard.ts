import { useEffect, useRef } from '@lynx-js/react';

/**
 * 统一异步代际守卫 (设计文档 §2.1, 2026-12-17)
 *
 * 解决的 bug 类别(代码审查 P0/P1):
 * - 切站点/换源/卸载后迟到的响应覆盖新状态(LivePage 切源竞态、DetailPage playEpisode)
 * - 卸载后 setState(ReactLynx 同样有此问题)
 * - 定时器未清理(App.applyHome / nudgeRepaint / HomePage.loadCategory 重试链)
 *
 * 用法(所有 async 数据加载统一):
 *   const guard = useAsyncGuard();
 *   const gen = guard.begin();
 *   const data = await fetch(...);
 *   if (!guard.isValid(gen)) return;   // 过期/卸载 → 丢弃
 *   setState(data);
 *
 *   // 切换上下文(切站点/换源)时: guard.invalidate();
 *   // 定时器: const t = guard.setTimeout(fn, ms) —— 自动登记,卸载时统一清理。
 */
export function useAsyncGuard() {
  const genRef = useRef(0);
  const mountedRef = useRef(true);
  const timersRef = useRef(new Set<ReturnType<typeof setTimeout>>());

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      genRef.current++; // 卸载即作废所有在途代际
      timersRef.current.forEach((t) => clearTimeout(t));
      timersRef.current.clear();
    };
  }, []);

  return {
    /**
     * 请求前开启新一代:每次调用递增,旧代际的在途请求自动作废(后发先至)。
     * 之前这里直接返回当前值不递增,两个并发请求拿到同一 gen,旧响应仍能
     * 通过校验覆盖新状态(DetailPage 连点两集/换源解析共用问题)。
     */
    begin: () => ++genRef.current,
    /** 响应回来时校验:组件仍挂载且代际未过期 */
    isValid: (gen: number) => mountedRef.current && gen === genRef.current,
    /** 切换上下文(切站点/换源/切分类)时手动作废在途请求 */
    invalidate: () => {
      genRef.current++;
    },
    /** 受管 setTimeout:自动登记,卸载时统一清理;返回代际供回调校验 */
    setTimeout: (fn: () => void, ms: number): { timer: ReturnType<typeof setTimeout>; gen: number } => {
      const gen = genRef.current;
      const t = setTimeout(() => {
        timersRef.current.delete(t);
        if (mountedRef.current && gen === genRef.current) fn();
      }, ms);
      timersRef.current.add(t);
      return { timer: t, gen };
    },
    /** 清理指定 timer(重试链重新调度前调用) */
    clearTimeout: (t: ReturnType<typeof setTimeout>) => {
      clearTimeout(t);
      timersRef.current.delete(t);
    },
  };
}
