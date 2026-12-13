# 0007. 归档页从「月份折叠卡片」改为「年历 + 月历 + 文章列表」

- 状态：已接受

## 背景

`f269b750`（v1.3.5）带来的归档页是**时间轴 + 月份折叠卡片**：`timeline-container` / `timeline-line` / `timeline-item` / `timeline-dot` 构成一条竖线，每个月份是一个 `.archive-card`，点头部 `toggleArchive(archive_date)` 展开，展开后按需 `getArticlesByArchive(year, month)` 拉当月文章，存进 `articlesByArchive[date]`，并有 `loadingArticles[date]` 逐月 loading 态。骨架大致是：

```
archiveList (年月 + article_count)
  └─ .timeline-item
       ├─ .archive-header  (年 / 月 / N 篇文章 / ▾)
       └─ .archive-articles (v-show=expanded, 异步加载)
```

这套结构有三个结构性问题：

1. **信息只在点击后出现**：首屏只有「2026-09 · 12 篇」这样的行，读者无法一眼看出「哪个月写得最多」「这个月哪天在写」。
2. **逐月懒加载带来 N 份状态**：`articlesByArchive` 与 `loadingArticles` 都是按 `archive_date` 键控的对象，展开/折叠/切换年份时容易残留。
3. **动画与装饰**：`animationDelay: ${index * 0.1}s`、`transition name="expand"` 配合 `onEnter/onAfterEnter/onLeave` 手写钩子，属于 `dea559a0` 后来整体清除的「模板化装饰」。

归档的数据接口一直只有按 `(year, month)` 取文章列表（`getArticlesByArchive`），**缺一个「把这篇文章按天汇总」的接口**——这正是年历/月历想做而当时做不到的。

## 被考虑的选项

1. **保留月份折叠卡片，只做视觉令牌化/去掉时间轴装饰**。
   - 优点：改动最小，接口不用动。
   - 否决原因：解决不了「信息只在点击后出现」的核心问题，读者仍然要一个月一个月点。
2. **改成扁平的年 → 月 → 文章三层全展开列表**。
   - 优点：一次请求即可，无需日历接口。
   - 否决原因：文章多的年份会变成超长滚动页；失去了「月份摘要」这种快速扫读的层级。
3. **年份切换 + 月历热力格 + 点击日期筛选文章列表**（最终采纳）。
   - 优点：首屏即可看到该年 12 个月的内在节奏（哪天有文章），点击某天只看那天；与「年历 + 月历」的阅读心智一致。
   - 缺点：必须新增一个按天聚合的接口；日历格需要处理「当月天数 / 首日星期 / 空占位」，前端复杂度上升。
4. **引入第三方日历组件（如 FullCalendar）**。
   - 否决原因：为了一个只读的归档月历引入体积可观的第三方库，与 `dea559a0` 同期正在做的「减少依赖、移除 Grafana/Prometheus」方向相反。

## 决定

- `dea559a0` 删除整条时间轴与月份折叠卡片（模板里的 `timeline-*`、`archive-card`、`toggleArchive`、`expandedArchives`、`articlesByArchive`、`loadingArticles`、`onEnter/onAfterEnter/onLeave` 全部移除）。
- 改为三段式结构：
  1. **年历**：顶部年份选择（`selectedYear`），显示该年文章总量。
  2. **月历**：`selectedMonth` 的日历网格，`calendarCells` 计算属性生成，空位用 `.day-blank`，有文章的格子 `has-articles` 可点击，`role="grid"` + 每格 `aria-label="M 月 D 日，N 篇文章"`。
  3. **文章列表**：点击日期后 `selectDay(cell)` 刷新下方列表。
- 后端新增按天聚合接口 `GET /blog/article/archive-calendar`；`getArticlesByArchive` 增加可选 `day` 参数。
- 前端 API 层新增 `getArticleCalendar`，类型 `ArticleCalendarRow`；`normalizeCalendar` 统一响应形态。

## 后果

**正面**
- 首屏即有「这一年的写作节奏」这一层信息，归档页从「导航工具」变成「可以读的页面」。
- 状态从「按 archive_date 键控的两个对象」收敛为「selectedYear / selectedMonth / selectedDay 三个标量」，折叠/展开的时序 bug 面消失。
- 月历格自带 `aria-label` 与 `aria-pressed`，可访问性优于原来的 div 点击。

**负面**
- 新增接口意味着 SQL 侧多一条按天聚合查询，且 `dea559a0` 同期还改了 `sql/00_init_database.sql`；归档日历的查询若依赖 `DATE_FORMAT`，在 H2 测试环境下需要函数别名——`e7a6b7ba`（`test(mapper): 用 H2 函数别名补上 DATE_FORMAT`）正是为此补的兼容层。
- 月历在移动端需要单独的断点样式（`.calendar-panel` 在小屏被重排），窄屏下热力格可读性下降。

**风险**
- 「点击某天 → 列表刷新」是**再查一次**的模式，不是前端从已加载的年数据里过滤；如果后续有人以为数据已在本地而去掉请求，会出现「点了没反应」。
- 年份切换、月份切换、日期筛选三个状态之间的同步（切年后选中日期是否重置）没有专门的回归测试守卫，属于容易复发的交互缺陷面。

## 推翻条件

- 出现「归档页性能问题」（按天聚合查询随文章量线性变慢）时，应改为按年一次性返回 `(date, count)` 列表由前端分桶，减少请求数。
- 若移动端归档页的点击热区被反馈为不可用，应改为「年 → 月」两级折叠 + 月内列表（即回到选项 1 的形态），而不是继续压榨日历格。
- 若博客引入「按标签/按分类的年历」，说明归档页承载了过多维度，需要拆页。

## 证据

| 提交 | 日期 | 内容 |
| --- | --- | --- |
| `f269b750` | 2026-07-26 | 归档页时间轴 + 月份折叠卡片（`toggleArchive` / `articlesByArchive`）随 v1.3.5 引入 |
| `dea559a0` | 2026-12-12 | 归档重做为「年历 + 月历 + 文章列表」，新增 `/blog/article/archive-calendar` 与可选 `day` 参数 |
| `e7a6b7ba` | 2026-12-12 | `test(mapper): 用 H2 函数别名补上 DATE_FORMAT，恢复归档 SQL 的真实覆盖` |

涉及文件：
- `zhi-ui/src/views/blog/archive/index.vue`（`calendarCells`、`selectDay`、`loadCalendar`、`.calendar-*` 样式）
- `zhi-ui/src/views/blog/archive/index.test.ts`
- `zhi-ui/src/api/blog/article.ts`（`getArticleCalendar`）、`zhi-ui/src/types/api.d.ts`（`ArticleCalendarRow`）
- `zhi-admin/src/main/java/com/zhi/web/controller/blog/BlogFrontController.java`（归档日历接口）
- `docs/releases/v1.6.0.md` L34
