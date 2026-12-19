# 搜索页与详情页布局优化设计

## Overview

本次重构针对 New TV 应用中用户交互最频繁的两个核心页面——搜索页和详情页，进行布局优化和性能提升。优化目标：

1. 提升搜索页在不同屏幕尺寸下的布局适应性和操作效率
2. 改善详情页信息展示层级和操作便捷性
3. 优化渲染性能，减少不必要的重渲染

### 关键决策

#### 搜索页布局重构

**现状问题：**
- 大屏双栏布局时，左栏搜索控件垂直堆叠过多，导致输入框被推到屏幕下半部分
- 词云区域视觉层级不清晰，历史词、猜词、分词混在一起
- 搜索状态提示分散在多个位置

**设计方案：**

采用「控制面板 + 结果区」分离的双栏布局：

```
┌─────────────────────────────────────────────────────────────┐
│  [搜索源选择 ▾]  快速搜索 · 全部 12 个站点                   │
├───────────────────┬─────────────────────────────────────────┤
│   控制面板(固定)   │           结果区(可滚动)                 │
│ ┌───────────────┐ │  ┌─────────────────────────────────────┐ │
│ │ 搜索输入框     │ │  │ 搜索状态: 正在搜索 3/12 ...         │ │
│ │ [搜索] 按钮    │ │  ├─────────────────────────────────────┤ │
│ └───────────────┘ │  │ ┌───┐ ┌───┐ ┌───┐ ┌───┐ ┌───┐      │ │
│                   │  │ │海报│ │海报│ │海报│ │海报│ │海报│      │ │
│ ┌───────────────┐ │  │ └───┘ └───┘ └───┘ └───┘ └───┘      │ │
│ │ 搜索历史      │ │  │                                     │ │
│ │ [词] [词] ... │ │  │ ┌───┐ ┌───┐ ┌───┐ ┌───┐ ┌───┐      │ │
│ │ [清空]        │ │  │ │海报│ │海报│ │海报│ │海报│ │海报│      │ │
│ └───────────────┘ │  │ └───┘ └───┘ └───┘ └───┘ └───┘      │ │
│                   │  │                                     │ │
│ ┌───────────────┐ │  │ [加载更多 (60/234)]                  │ │
│ │ 猜你想搜      │ │  └─────────────────────────────────────┘ │
│ │ [词] [词] ... │ │                                         │
│ └───────────────┘ │                                         │
└───────────────────┴─────────────────────────────────────────┘
```

**具体改动：**

1. 搜索源选择器提升到页面顶部，跨双栏显示
2. 控制面板固定宽度，内部使用 flex 布局垂直排列
3. 搜索输入框和按钮放在控制面板顶部，确保首屏可见
4. 词云分组（历史/猜词/分词）使用折叠面板，默认展开历史，收起其他
5. 搜索状态移到结果区顶部，与结果网格对齐

#### 详情页布局重构

**现状问题：**
- 海报和信息区在手机端垂直堆叠，海报高度固定 240px 不够灵活
- 操作按钮行使用 flex 布局，换行混乱
- 换源面板弹出后与主线内容混在一起
- 简介截断用 JS 计算，与 CSS 不协调

**设计方案：**

采用「英雄区 + 内容区」分离的布局：

```
┌─────────────────────────────────────────────────────────────┐
│                        英雄区                                │
│  ┌──────────┐  ┌────────────────────────────────────────┐   │
│  │          │  │ 影片标题                               │   │
│  │   海报    │  │ 年份 · 类型 · 地区 · 评分              │   │
│  │          │  │ 主演：xxx                              │   │
│  │          │  │ 导演：xxx                              │   │
│  │          │  │ ┌─────────────────────────────────────┐│   │
│  │          │  │ │ 简介文本...                    [展开] ││   │
│  │          │  │ └─────────────────────────────────────┘│   │
│  │          │  │ ┌─────┐┌─────┐┌─────┐┌─────┐┌─────┐    │   │
│  │          │  │ │播放 ││收藏 ││换源 ││倒序 ││返回 │    │   │
│  │          │  │ └─────┘└─────┘└─────┘└─────┘└─────┘    │   │
│  └──────────┘  └────────────────────────────────────────┘   │
├─────────────────────────────────────────────────────────────┤
│                        内容区                                │
│  线路: [线路1] [线路2] [线路3]                               │
│  ─────────────────────────────────────────────────────────  │
│  选集(24):                                                  │
│  ┌────┐┌────┐┌────┐┌────┐┌────┐┌────┐┌────┐┌────┐        │
│  │第1集││第2集││第3集││第4集││第5集││第6集││第7集││第8集│        │
│  └────┘└────┘└────┘└────┘└────┘└────┘└────┘└────┘        │
└─────────────────────────────────────────────────────────────┘
```

**具体改动：**

1. 海报使用 `aspect-ratio: 0.6667` 锁定比例，宽度按屏幕分档
2. 操作按钮行改用 `display: grid`，按屏幕分档使用 2-6 列
3. 换源面板使用固定定位或独立层，与主线内容视觉分离
4. 简介截断改用 CSS `text-maxline` 属性（Lynx 原生支持）

#### 性能优化

**现状问题：**
- 搜索结果大批量渲染（200+ 条）时可能阻塞 UI
- 换源时并行搜索所有站点，没有取消机制
- 状态更新可能触发不必要的重渲染

**设计方案：**

1. **搜索结果虚拟化**：使用分批渲染，首屏渲染 60 条，滚动时追加
2. **搜索取消机制**：切换搜索词或离开页面时，取消未完成的搜索请求
3. **状态更新优化**：使用 `useRef` 管理搜索代际，避免过期响应覆盖新结果
4. **CSS 焦点管理**：TvFocusable 组件不持有 focus state，完全由 CSS `:focus` 驱动

## Architecture

```mermaid
graph TB
    subgraph SearchPage
        SSB[SearchSourceBar] --> SL[SearchLayout]
        SL --> SCP[SearchControlPanel]
        SL --> SR[SearchResults]
        SCP --> SI[SearchInput]
        SCP --> HC[HistoryCloud]
        SCP --> GC[GuessCloud]
        SCP --> WC[WordCloud]
        SR --> SS[SearchStatus]
        SR --> RG[ResultsGrid]
    end
    
    subgraph DetailPage
        DH[DetailHero] --> DP[DetailPoster]
        DH --> DI[DetailInfo]
        DI --> DT[DetailTitle]
        DI --> DM[DetailMeta]
        DI --> DD[DetailDesc]
        DI --> DA[DetailActions]
        DC[DetailContent] --> LS[LineSelector]
        DC --> EG[EpisodeGrid]
        SS2[SourceSheet]
    end
```

### 数据流

```mermaid
sequenceDiagram
    participant User
    participant SearchPage
    participant NativeCore
    participant Rust
    
    User->>SearchPage: 输入搜索词
    SearchPage->>SearchPage: searchWord()
    SearchPage->>NativeCore: searchContentAsync()
    NativeCore->>Rust: 后台线程搜索
    Rust-->>NativeCore: 搜索结果
    NativeCore-->>SearchPage: 结果回调
    SearchPage->>SearchPage: parseVodList()
    SearchPage->>SearchPage: sortSearchResults()
    SearchPage->>SearchPage: setResults()
    SearchPage->>User: 分批渲染结果
```

## Components and Interfaces

### SearchPage 组件

```typescript
interface SearchPageProps {
  sites: SiteInfo[];
  currentSite: string;
  fastSearch: boolean;
  searchThumb?: boolean;
  externalQuery?: string;
  externalQuerySeq?: number;
  onSwitchSite: (key: string) => void;
  onOpenDetail: (item: MediaItem) => void;
}
```

### WordCloud 组件（新增）

```typescript
interface WordCloudProps {
  label: string;
  words: string[];
  collapsible?: boolean;
  defaultExpanded?: boolean;
  onWordTap: (word: string) => void;
  onClear?: () => void;
  variant?: 'history' | 'guess' | 'words';
}
```

### DetailPage 组件

```typescript
interface DetailPageProps {
  item: MediaItem;
  siteKey: string;
  sites: SiteInfo[];
  detailRaw?: string;
  widthDp?: number;
  onBack: () => void;
}
```

### SourceSheet 组件（新增）

```typescript
interface SourceSheetProps {
  visible: boolean;
  candidates: MediaItem[];
  onSelect: (item: MediaItem) => void;
  onClose: () => void;
}
```

## Data Models

无新增数据模型，沿用现有类型：

```typescript
// 现有类型
interface MediaItem {
  id: string;
  title: string;
  poster: string;
  desc?: string;
  score?: string;
  year?: string;
  category?: string;
  remarks?: string;
  actor?: string;
  director?: string;
  area?: string;
  lang?: string;
  playUrl?: string;
  playFrom?: string;
  siteKey?: string;
  siteName?: string;
}

interface VodDetail {
  item: MediaItem;
  lines: PlayLine[];
  vipFlags: string[];
}

interface SiteInfo {
  key: string;
  name: string;
  type: number;
  searchable: number;
  filterable: number;
  changeable: number;
  categories?: string[];
}
```

## Error Handling

### 搜索错误处理

1. 搜索失败时显示错误提示，保留已加载的结果
2. 网络错误时显示"网络异常，请重试"
3. 空结果时显示"没有找到相关内容"

### 详情错误处理

1. 详情加载失败时显示占位信息，提供重试按钮
2. 换源搜索失败时显示"未找到同名影片"提示
3. 播放解析失败时显示"无法解析该集播放地址"

## Testing Strategy

### 单元测试

1. 搜索结果分批渲染逻辑
2. 搜索取消机制
3. 详情页剧集分组逻辑
4. 词云折叠/展开状态管理

### 集成测试

1. 搜索流程：输入 → 搜索 → 显示结果 → 点击详情
2. 详情流程：加载详情 → 切换线路 → 播放剧集 → 换源

### 视觉测试

在不同屏幕尺寸下验证布局：
- 手机竖屏 (360dp - 480dp)
- 手机横屏/小平板 (600dp - 800dp)
- 大平板/TV (900dp+)

### 焦点测试

在 TV 模式下验证：
- 遥控器方向键导航
- 焦点视觉反馈 (`:focus` 样式)
- 焦点记忆（切页后恢复上次焦点位置）

## CSS 布局决策

### Lynx CSS 支持情况

根据 Lynx 官方文档和源码分析：

1. **Grid 布局**：支持 `grid-template-columns`、`grid-template-rows`、`gap` 等，不支持 `grid-area` 和 `[line-names]`
2. **Flex 布局**：完全支持
3. **伪类选择器**：支持 `:active`、`:not()`、`:root`
4. **文本截断**：支持 `text-maxline` 属性（Lynx 特有）

### 响应式策略

由于 Lynx 不支持 `@media` 查询，采用以下策略：

1. **动态 class**：由 `App.tsx` 根据原生 `DeviceProfile` 动态添加 class
   - `size-compact` / `size-small` / `size-medium` / `size-large` / `size-xlarge` / `size-xxlarge`
   - `form-mobile` / `form-tv`
   - `input-touch` / `input-remote`

2. **Grid 列数控制**：
   ```css
   .search-results { grid-template-columns: repeat(6, 1fr); }
   .app-root.size-large .search-results { grid-template-columns: repeat(3, 1fr); }
   .app-root.size-xlarge .search-results { grid-template-columns: repeat(4, 1fr); }
   ```

3. **焦点样式**：
   ```css
   .tv-focusable:focus {
     border-color: #60a5fa;
     background-color: #1e3a5f;
   }
   ```

## 实施优先级

### P0 - 必须完成

1. 搜索页控制面板布局重构
2. 详情页操作按钮行改为 grid 布局
3. 搜索结果分批渲染优化

### P1 - 重要

1. 词云折叠面板
2. 换源面板独立层
3. 搜索取消机制

### P2 - 优化

1. 简介截断改用 CSS `text-maxline`
2. 大屏海报宽度分档
3. 焦点视觉优化
