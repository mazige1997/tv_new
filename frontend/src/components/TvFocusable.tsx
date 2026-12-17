import { useEffect, useRef, useState } from '@lynx-js/react';
import { registerFocusable, subscribeFocus } from '../focus/remoteFocus.js';

interface TvFocusableProps {
  className?: string;
  children?: any;
  onTap?: () => void;
  onFocus?: () => void;
}

/**
 * TV 可聚焦控件统一封装。
 *
 * 焦点双来源:
 * 1) 触摸: Lynx focus engine + CSS :focus(触屏设备,保留原行为)
 * 2) 遥控器: 全局焦点管理器 remoteFocus 分配稳定 index,方向键切换时
 *    用 .rf-focused class 高亮(Lynx 不支持 JS 设 :focus 伪类),OK 键触发注册 tap。
 *
 * 性能:订阅回调里用函数式 setState,值未变时 React bail out——
 * 方向键移动只让"旧焦点/新焦点"两个组件真正重渲染,不是全部 150+ 组件。
 */
export function TvFocusable(props: TvFocusableProps) {
  const [remoteFocused, setRemoteFocused] = useState(false);
  const onTapRef = useRef(props.onTap);
  onTapRef.current = props.onTap;

  useEffect(() => {
    // 注册可聚焦项:OK 键触发时调 onTap(用 ref 避免闭包捕获旧 props)。
    const reg = registerFocusable(() => onTapRef.current?.());
    const unsub = subscribeFocus((token) => {
      const next = token !== null && token === reg.token;
      setRemoteFocused((prev) => (prev === next ? prev : next));
    });
    return () => {
      unsub();
      reg.unregister();
    };
  }, []);

  const classes = [
    'tv-focusable',
    props.className || '',
    remoteFocused ? 'rf-focused' : '',
  ].filter(Boolean).join(' ');

  return (
    <view
      className={classes}
      bindtap={props.onTap}
      bindfocus={props.onFocus}
    >
      {props.children}
      {/* 命中层:Lynx Android 上点在 text/image 子元素不会冒泡到父级 bindtap,
          顶部透明覆盖层把触点先收进 view。不绑 bindtap 避免双重触发。 */}
      {props.onTap ? <view className="tv-focusable__hit" /> : null}
    </view>
  );
}
