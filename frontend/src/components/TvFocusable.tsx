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
          顶部透明覆盖层保证卡片/芯片任意位置(含海报图、文字)都可点。
          背景用 2% 透明度而非全透明,确保参与命中测试。 */}
      {props.onTap ? (
        <view className="tv-focusable__hit" bindtap={props.onTap} />
      ) : null}
    </view>
  );
}
