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
    </view>
  );
}
