/**
 * 用 Lynx 官方 layoutchange 事件测量头部高度之和(CSS px)。
 *
 * 不用 SelectorQuery.boundingClientRect:本项目 runtime 的 NodesRef 只有
 * invoke/fields/animate/setNativeProps,UI 方法回调在后台平面不稳定;
 * layoutchange 是元素布局完成后由 LynxBaseUI.sendLayoutChangeEvent()
 * 主动派发的普通事件,detail.height 由 getPositionInfo() 除以
 * ScreenMetrics.density 得到,与 CSS px 同单位(见 docs/Lynx能力与特性.md §5)。
 *
 * 一个页面可能有多个不相邻的头部块(如搜索框 + 状态行),用 key 分别测量后求和。
 */
import { useState } from '@lynx-js/react';

export function useMeasuredHeader(): [number, (key: string) => (event: any) => void] {
  const [heights, setHeights] = useState<Record<string, number>>({});

  const onLayout = (key: string) => (event: any) => {
    const detail = event?.detail ?? event?.params;
    const next = Number(detail?.height);
    if (!Number.isFinite(next) || next <= 0) return;
    setHeights((prev) => {
      if (Math.abs((prev[key] ?? 0) - next) < 1) return prev;
      return { ...prev, [key]: next };
    });
  };

  const total = Object.keys(heights).reduce((sum, key) => sum + heights[key], 0);
  return [total, onLayout];
}
