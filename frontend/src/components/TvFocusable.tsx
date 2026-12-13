import { useState } from '@lynx-js/react';

interface TvFocusableProps {
  className?: string;
  children?: any;
  onTap?: () => void;
  onFocus?: () => void;
}

/**
 * TV 可聚焦控件统一封装:焦点视觉走 CSS :focus(由 Lynx focus engine 驱动),
 * bindfocus 回调供页面同步业务焦点状态(例如直播行高亮)。
 */
export function TvFocusable(props: TvFocusableProps) {
  const [focused, setFocused] = useState(false);

  const handleFocus = () => {
    setFocused(true);
    props.onFocus?.();
  };

  const handleBlur = () => setFocused(false);

  const cls = [
    'tv-focusable',
    props.className ?? '',
    focused ? 'is-focused' : '',
  ]
    .filter(Boolean)
    .join(' ');

  return (
    <view
      className={cls}
      bindtap={props.onTap}
      bindfocus={handleFocus}
      bindblur={handleBlur}
    >
      {props.children}
      {/* 命中层:Lynx Android 上点在 text/image 子元素不会冒泡到父级 bindtap,
          顶部透明覆盖层把触点先收进 view(而 view 的 tap 会冒泡到外壳),
          保证卡片/芯片任意位置(含海报图、文字)都可点。
          注意:命中层不能绑 bindtap——view 的 tap 会冒泡到外壳,
          若两层都绑,一次点击会触发两次回调(实测 selectCategory 双请求卡顿)。 */}
      {props.onTap ? <view className="tv-focusable__hit" /> : null}
    </view>
  );
}
