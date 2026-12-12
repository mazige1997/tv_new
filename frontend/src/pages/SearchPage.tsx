import { useState } from '@lynx-js/react';
import { MediaCard } from '../components/MediaCard.js';
import { TvFocusable } from '../components/TvFocusable.js';
import { nativeCore } from '../bridge/nativeCore.js';
import { parseVodList } from '../types.js';
import type { MediaItem, SiteInfo } from '../types.js';

interface SearchPageProps {
  sites: SiteInfo[];
  currentSite: string;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
}

export function SearchPage(props: SearchPageProps) {
  const [keyword, setKeyword] = useState('');
  const [results, setResults] = useState<MediaItem[]>([]);
  const [searched, setSearched] = useState(false);

  const siteKey = props.currentSite || props.sites[0]?.key || '';
  const site = props.sites.find((s) => s.key === siteKey);

  const doSearch = () => {
    if (!siteKey || keyword.trim() === '') return;
    const raw = nativeCore.searchContent(siteKey, keyword.trim(), false, '1');
    setResults(parseVodList(raw));
    setSearched(true);
  };

  return (
    <view className="page search-page">
      {props.sites.length > 0 ? (
        <view className="site-bar">
          <text className="site-bar__label">搜索源</text>
          <view className="site-bar__list">
            {props.sites
              .filter((s) => s.searchable !== 0)
              .slice(0, 12)
              .map((s) => (
                <TvFocusable
                  key={s.key}
                  className={`site-chip ${siteKey === s.key ? 'site-chip--active' : ''}`}
                  onTap={() => {
                    props.onSwitchSite(s.key);
                    setSearched(false);
                  }}
                >
                  <text className="site-chip__text">{s.name}</text>
                </TvFocusable>
              ))}
          </view>
        </view>
      ) : (
        <text className="empty-hint">请先在设置中配置订阅地址</text>
      )}

      <view className="search-bar">
        <input
          className="search-input"
          placeholder="输入片名搜索"
          default-value={keyword}
          bindinput={(e: any) => setKeyword(e.detail?.value ?? '')}
          bindconfirm={doSearch}
        />
        <TvFocusable className="search-button" onTap={doSearch}>
          <text className="search-button__text">搜索</text>
        </TvFocusable>
      </view>

      <view className="search-results">
        {results.map((item) => (
          <MediaCard key={item.id} item={item} onTap={props.onOpenDetail} />
        ))}
      </view>
      {searched && results.length === 0 ? (
        <text className="empty-hint">没有找到相关内容</text>
      ) : null}
      {site ? (
        <text className="search-hint">当前搜索源：{site.name}</text>
      ) : null}
    </view>
  );
}
