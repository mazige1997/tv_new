interface TvFocusableProps {
  className?: string;
  children?: any;
  onTap?: () => void;
  onFocus?: () => void;
}

/**
 * TV 可聚焦控件统一封装。
 * 性能关键:焦点视觉完全由 Lynx focus engine + CSS :focus 驱动(app.css 内
 * .tv-focusable:focus 系列规则),组件自身不持有 focus state——否则遥控器
 * 每移动一格都会触发一次 setState 重渲染(整页 MediaCard 列表滚动时开销显著)。
 * bindfocus 回调仅用于页面业务联动(如直播频道 EPG 拉取、首页 hero 预览)。
 */
export function TvFocusable(props: TvFocusableProps) {
  return (
    <view
      className={props.className ? `tv-focusable ${props.className}` : 'tv-focusable'}
      bindtap={props.onTap}
      bindfocus={props.onFocus}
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
