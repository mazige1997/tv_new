import { useEffect, useRef, useState, createContext, useContext } from '@lynx-js/react';
import { registerFocusable } from '../focus/remoteFocus.js';

/** 页面级焦点作用域:App 按 tab/详情切 setActiveScope,隐藏页控件不参与导航。 */
export const FocusScopeContext = createContext<string>('default');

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
 * 2) 遥控器: 全局焦点管理器 remoteFocus v2 —— token 身份 + FocusScope 过滤 +
 *    增量通知(只在获得/失去焦点时回调一次,每次按键全页仅 2 个组件 setState)。
 *    OK 键触发注册的 onTap。高亮用 .rf-focused class(Lynx 不支持 JS 设 :focus)。
 */
export function TvFocusable(props: TvFocusableProps) {
  const [remoteFocused, setRemoteFocused] = useState(false);
  const scope = useContext(FocusScopeContext);
  const onTapRef = useRef(props.onTap);
  onTapRef.current = props.onTap;
  const [domId, setDomId] = useState('');
  const regRef = useRef<{ unregister: () => void } | null>(null);

  useEffect(() => {
    const reg = registerFocusable(
      scope,
      () => onTapRef.current?.(),
      (focused) => setRemoteFocused((prev) => (prev === focused ? prev : focused))
    );
    regRef.current = reg;
    setDomId(reg.domId); // 元素 id = 注册 domId,遥控测量 select('#domId') 依赖它
    return () => {
      reg.unregister();
      regRef.current = null;
    };
  }, [scope]);

  const classes = [
    'tv-focusable',
    props.className || '',
    remoteFocused ? 'rf-focused' : '',
  ].filter(Boolean).join(' ');

  return (
    <view
      id={domId || undefined}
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
