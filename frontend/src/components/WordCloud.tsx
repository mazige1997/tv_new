import { useState } from '@lynx-js/react';
import { TvFocusable } from './TvFocusable.js';

interface WordCloudProps {
  label: string;
  words: string[];
  /** 可折叠:点击标题行展开/收起词条区 */
  collapsible?: boolean;
  /** 初始展开态(仅 collapsible 时生效)。历史默认展开,猜词/分词默认收起 */
  defaultExpanded?: boolean;
  onWordTap: (word: string) => void;
  /** 提供则在词条末尾渲染"清空"按钮(历史词云用) */
  onClear?: () => void;
  variant?: 'history' | 'guess' | 'words';
  /** 最多展示的词条数,避免历史过长把控制面板撑爆 */
  limit?: number;
}

/**
 * 词云分组控件:把"历史 / 猜你想搜 / 分词"三类词拆成独立、语义清晰的一等组件。
 * - 折叠态由组件自身 useState 管理,只影响本组,不触发搜索页其它区域重渲染。
 * - 焦点视觉仍交给 CSS :focus(TvFocusable 不持有 focus state)。
 * - variant 决定 chip 底色(--history/--guess/--words),历史额外带清空入口。
 */
export function WordCloud(props: WordCloudProps) {
  const [expanded, setExpanded] = useState(props.defaultExpanded !== false);
  const variant = props.variant ?? 'words';
  const collapsible = props.collapsible === true;
  const words = props.limit && props.limit > 0 ? props.words.slice(0, props.limit) : props.words;

  // 空词组的"清空"按钮没有任何意义(历史上还会出现一个孤零零的红色按钮),
  // 无词时整组不渲染;有词时清空按钮仍在词条区末尾。
  if (words.length === 0) return null;

  const toggle = () => {
    if (collapsible) setExpanded(!expanded);
  };

  const header = (
    <view className="word-cloud__header">
      <text className={`word-cloud__label word-cloud__label--${variant}`}>{props.label}</text>
      <text className="word-cloud__count">{`${words.length}`}</text>
      {collapsible ? (
        <text className="word-cloud__arrow">{expanded ? '收起 ▴' : '展开 ▾'}</text>
      ) : null}
    </view>
  );

  return (
    <view className={`word-cloud word-cloud--${variant}`}>
      {collapsible ? (
        <TvFocusable className="word-cloud__toggle" onTap={toggle}>
          {header}
        </TvFocusable>
      ) : (
        header
      )}
      {!collapsible || expanded ? (
        <view className="word-cloud__items">
          {words.map((w, i) => (
            <TvFocusable
              key={`${variant}-${w}-${i}`}
              className={`word-chip word-chip--${variant}`}
              onTap={() => props.onWordTap(w)}
            >
              <text className="word-chip__text" text-maxline="1">{w}</text>
            </TvFocusable>
          ))}
          {props.onClear ? (
            <TvFocusable className="word-chip word-chip--clear" onTap={props.onClear}>
              <text className="word-chip__text">清空</text>
            </TvFocusable>
          ) : null}
        </view>
      ) : null}
    </view>
  );
}
