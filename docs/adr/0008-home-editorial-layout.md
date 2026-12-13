# 0008. 首页从「渐变 Hero + 均质卡片流」改为「编辑式居中页头 + 头条 + 日期列表」

- 状态：已接受

## 背景

首页 `zhi-ui/src/views/blog/index.vue` 在 v1.6.0 之前经历了多轮调整（`bf1217d1` 封面裁剪与 3:1 比例、`03229d18` 作者主页分页与首页联系入口、多次深色模式与对比度修复），但**页面骨架一直没变**：

```
.home-hero        ← linear-gradient(135deg, var(--mo-p600), var(--mo-p800)) 深色渐变背景
  h1 + p + .search-box
.home-layout
  article.article-card × N   ← 每条都是「缩略图 + 标题 + 摘要 + 元信息」，同一模板
  .pagination
```

这个骨架的结构性问题：

1. **首屏面积被渐变 Hero 吃掉**：`padding: var(--mo-sp-10)` 的大色块 + 一句口号 + 搜索框，不承载任何内容。
2. **文章之间无主次**：所有文章用同一张卡片同一字号，读者无法快速判断「先读哪篇」。
3. **缩略图兜底是渐变色块**：`fallbackGradient(article.id)` 按 id 奇偶生成两种渐变，无封面时文章卡变成彩色方块——这是「视觉噪声」的直接来源。
4. **多轮补丁集中在配色而非结构**：`3f65e8b3`、`9845fa97`、`62be2e92`、`e91347a8`、`a7481d92`、`fc9182bd`、`aba5bd7c` 一连串提交都在修首页的深色模式/对比度/主色配字，说明骨架本身在不断制造样式债。

## 被考虑的选项

1. **保留渐变 Hero，只修复对比度**（这正是 v1.6.0 之前七次提交在做的事）。
   - 优点：零结构风险。
   - 否决原因：修复列表已经足够长，且问题根源是「大面积渐变 + 白字」这一形式本身，而不是某个具体色值。
2. **保留均质卡片流，通过「置顶/推荐」徽标区分主次**。
   - 优点：`bf1217d1` 已经实现了 `isTop` / `isRecommend` 徽标，改动小。
   - 否决原因：徽标是**元数据层面的强调**，不改变视觉层级；读者仍然要在等重量的卡片里找。
3. **瀑布流/双列卡片墙**。
   - 否决原因：博客文章标题长度差异大，瀑布流容易产生参差的视觉空洞；且与同期「去模板化装饰」的方向相悖。
4. **编辑式布局：居中页头（博客名 eyebrow + 大标题 + 简介 + 搜索）+ 首条头条（3:1 封面）+ 日期栏文章列表**（最终采纳）。
   - 优点：首屏面积交给内容；头条天然回答「先读哪篇」；日期栏把「发布时间」变成视觉节奏而不是卡片里的一粒小字。
   - 缺点：需要 `featuredArticle` / `feedArticles` 的切分逻辑，分页时第一页与后续页的内容结构不同。

## 决定

- Hero 改为**纯色面**：`background: var(--mo-n0)` + `border-bottom: 1px solid var(--mo-n200)`，去掉全部渐变；内容改为 `.hero-inner > .hero-copy`，新增 `.hero-eyebrow`（博客名）、`h1` 用 `--mo-font-reading` 与 `--mo-home-title-size`。
- 列表改为 `.home-feed`：
  - 第一页第一条渲染为 `.hero-feature` 头条（有封面时显示 3:1 封面，`feature-label` 固定为「最新文章」）；
  - 其余进入 `BlogContentCard` 的日期栏列表：左侧 `.row-date`（`.row-year` + `.row-day`），右侧为标题/摘要/元信息。
- 删除 `fallbackGradient`：无封面不再生成渐变方块。
- 删除 `scrollToAllArticles` 这类滚动锚点辅助函数。
- 删除卡片悬浮上移、扫光动画、装饰性英文标签（与同批 `dea559a0` 的全站设计语言统一）。

## 后果

**正面**
- 首屏从「大色块 + 口号」变成「博客名 + 标题 + 最新一篇」，信息密度显著提升。
- 头条/列表的层级差异让首页有了阅读引导；日期栏让时间线一眼可读。
- 去掉渐变后，深色模式与主色配字的回归面大幅缩小（不再需要为渐变上的白字做对比度特判）。

**负面**
- `featuredArticle` 只在 `currentPage === 1` 时存在，因此**第一页与第二页的内容结构不同**（第一页 N-1 条 + 1 头条，后续页 N 条）。翻页时每页条数不一致，分页计算容易出错。
- 首页不再展示封面缩略图（除头条外），纯文字列表在文章多时略显单调。
- `.hero-eyebrow` 用 `letter-spacing: 0.12em` + `--mo-fs-xs`，是其唯一的上游依赖；若调整字号刻度，这一处的视觉节奏会跟着变。

**风险**
- 首页与归档页、搜索页、作者页现在都基于 `BlogContentCard`，任何 `BlogContentCard` 的变更会同时影响 4 个页面；`dea559a0` 同期为此新增了 `BlogContentCard.test.ts` 与 `design-layout.test.ts` 的断言。
- 首页布局是「内容驱动」的：文章为 0 时只显示 `.feed-empty` 文案，没有骨架屏以外的兜底；`ArticleListSkeleton` 在该提交里也被调整。

## 推翻条件

- 若「每页条数不一致」导致分页 off-by-one 被发现（如总页数计算与列表长度不符），应先修 `featuredArticle` 的切分口径，而不是换回均质卡片流。
- 若出现「首页看不到封面图，观感变差」的持续反馈，应把封面下放到列表项左侧缩略图，而不是恢复渐变 Hero。
- 若首页需要承载「分类入口 / 标签热度」等新模块，应先决定首页的定位（纯最新流 / 门户），再决定是否重排骨架。

## 证据

| 提交 | 日期 | 内容 |
| --- | --- | --- |
| `f269b750` | 2026-07-26 | 首页骨架成形（Hero + 均质 `article-card` 流） |
| `3f65e8b3` `9845fa97` `62be2e92` `e91347a8` `a7481d92` `fc9182bd` `aba5bd7c` | 2026-07-28 ~ 2026-10-02 | 针对首页深色模式 / 对比度 / 主色配字的连续补丁（结构债的直接证据） |
| `bf1217d1` | 2026-10-04 | 封面裁剪上传、3:1 比例统一、置顶/推荐标识 —— Hero 与封面比例的前提 |
| `dea559a0` | 2026-12-12 | 首页改为居中编辑式布局与头条+日期列表，删除 `fallbackGradient` / 渐变 Hero |
| `608472f7` | 2026-12-12 | 同期把「无目录」布局收成两栏，与首页的「去装饰」方向一致 |

涉及文件：
- `zhi-ui/src/views/blog/index.vue`（`.home-hero` / `.hero-inner` / `.hero-feature` / `.row-date`、`featuredArticle` / `feedArticles`）
- `zhi-ui/src/components/BlogContentCard.vue`、`zhi-ui/src/components/ArticleCard.vue`、`zhi-ui/src/components/ArticleListSkeleton.vue`
- `zhi-ui/src/assets/styles/themes/mo-blog.scss`（`.blog-home-v2` 相关规则的渐变移除）
- `zhi-ui/src/views/blog/design-layout.test.ts`
- `docs/releases/v1.6.0.md` L32
