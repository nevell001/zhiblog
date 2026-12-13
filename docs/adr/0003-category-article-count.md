# 0003. 分类文章数口径：父栏目展示子树聚合数，落库列保留直属数

- 状态：部分定论（前端口径已定，落库列 `blog_category.article_count` 仍是直属数，两者并存）

## 背景

`blog_category` 表有一个物化的 `article_count` 列，由 `BlogCategoryMapper.xml` 的 `updateArticleCount` / `updateAllArticleCount` 维护，SQL 是 `where a.category_id = #{id}`——**只统计直属文章**。这是最初的、也是唯一的口径。

`2b3a7188`（2026-09-05）新增 `/blog/category` 分类总览页，直接读这个直属数。于是出现典型症状：父栏目显示 0（因为作者习惯把文章挂在子栏目上），点进去却一片文章也没有——`845ff47c` 修的就是「分类总览页始终显示『暂无分类』」。

`72068751`（2026-12-12）把口径整体改为「父栏目 = 自身 + 全部子孙」：

- 前端 `zhi-ui/src/views/blog/category/list.vue` 新增 `countSubtree()`，递归求和；`categoryGroups` 按 `parentId` 建树，并把「父分类不存在」的孤儿提升为根（防御脏数据）。
- 后端 `BlogFrontController.getArticlesByCategory` 新增 `includeChildren` 参数（默认 `false`），打开时由 `collectCategoryIds()` 广度收集子树 ID。
- Mapper 增加 `categoryIds` 的 `IN (...)` 分支，并保留 `categoryId = #{}` 作为无 `categoryIds` 时的回退。

关键点是**这次改动没有动数据库里的落库列**。`updateArticleCount` / `updateAllArticleCount` 至今仍是直属口径，`BlogCategoryWithArticleCount` 查询仍返回直属数，聚合发生在读侧的 Java 与 Vue 两处。

## 被考虑的选项

1. **保持直属口径，只在页面上解释「父栏目不含子栏目文章」**。
   - 优点：零代码改动，口径与 DDL 一致。
   - 否决原因：父栏目天然是「容器」概念，用户点父栏目的心智预期就是看到全部子栏目文章；`845ff47c` 显示这种口径会在读者侧直接表现为 bug。
2. **改落库列 `article_count` 为子树聚合数**（写时重算整棵子树）。
   - 优点：读侧零成本，列表/导出/后台全部自动一致。
   - 否决原因：写时聚合要求文章增删改时向上追溯所有祖先并逐个重算；现有实现是「按 article 的 category_id 定位一个分类」再更新，改成子树语义要做递归 CTE 或多次 UPDATE，而博客的分类层级通常只有两层，收益不抵复杂度。**该方案未被采纳，也未被明确否决记录**，属于历史中的空白。
3. **读时聚合：前端建树求和 + 后端 `includeChildren` 收集子树 ID 查文章**（最终采纳）。
   - 优点：不改 schema、不改写入路径，改动面局限在分类总览页与一个可选参数。
   - 缺点：口径分裂为两套——`blog_category.article_count` 是直属数，页面显示的是子树数；任何新读 `article_count` 的地方都会**默认拿到错的（直属）口径**。
4. **后端单一口径：新增 `/blog/category/tree` 接口一次性返回带 `totalCount` 的树**。
   - 优点：口径只有一处，前端不再自己算，其他地方复用不会错。
   - 否决原因（历史事实层面）：`72068751` 选择了在前端 `countSubtree` 计算，后端只提供 `includeChildren` 的文章列表参数。这留下了一个已知缺口，见下。

## 决定

- **读者可见口径 = 子树聚合**：分类总览页的父栏目显示「自身 + 全部子孙」的文章数；进入父栏目列表时使用 `includeChildren=true` 聚合子栏目文章。
- **落库列口径 = 直属**：`blog_category.article_count` 维持 `a.category_id = c.id` 的语义不变，作为「该分类直挂了多少篇」这一独立事实保留。
- 聚合逻辑在 `category/list.vue` 的 `countSubtree()` 与 `BlogFrontController.collectCategoryIds()` 中各实现一次。

## 后果

**正面**
- 读者侧的心智预期被满足：父栏目点进去能看到子栏目的文章。
- 不改 schema、不改写入路径，升级风险最低；`includeChildren` 默认 `false` 保证旧调用方行为不变。
- 孤儿分类（`parentId` 指向不存在的分类）被提升为根，避免整组从总览页消失。

**负面**
- **同一概念两套数字**：页面上父栏目显示 N（子树），后台分类管理页显示的却是 `article_count`（直属）。这是当前最大的口径债。
- 聚合算法存在**两份实现**（Java `collectCategoryIds` 的 while 循环 + Vue `countSubtree` 递归），树变形规则（如多层嵌套、脏 parentId）必须两边同步修改，否则数字与列表会不一致。
- `collectCategoryIds()` 每次请求都 `selectCategoryListForFront()` 全量拉分类再在内存里做闭包，分类数量增长后是 O(n·层数) 的重复查询；个人博客规模下可接受，但不是一个可扩展形状。

**风险**
- 若未来有人给分类总览页加导出，或从 `article_count` 直接列父栏目，将静默回到旧口径。
- `selectCategoryListForFront` 的 `<where>` 支持 `parentId` 过滤，而 `collectCategoryIds` 传入空对象取全量；如果有人为了性能给它加了过滤条件，子树收集会漏分类。

## 推翻条件

- 出现「后台分类管理页数字与前台总览页不一致」的用户反馈时，应把口径收敛为后端单一下发（选项 4），并让 `article_count` 承担子树语义或在 API 层改名。
- 分类层级超过两层，或分类数量 > 数百导致 `collectCategoryIds` 的全量拉取成为瓶颈时，改用 MySQL 8 递归 CTE。
- 任何读 `article_count` 的新调用方出现时，必须先在本 ADR 追加一段说明它读的是哪个口径。

## 证据

| 提交 | 日期 | 内容 |
| --- | --- | --- |
| `2b3a7188` | 2026-09-05 | 新增 `/blog/category` 分类总览页，读直属 `article_count` |
| `845ff47c` | 2026-09-10 | `fix(blog): 修复分类总览页始终显示「暂无分类」` |
| `72068751` | 2026-12-12 | 父栏目文章数及列表递归聚合；`countSubtree` + `collectCategoryIds` + `categoryIds` IN 查询 |

涉及文件：
- `zhi-system/src/main/resources/mapper/system/BlogCategoryMapper.xml`（`updateArticleCount` / `updateAllArticleCount` 仍是直属口径）
- `zhi-system/src/main/resources/mapper/system/BlogArticleMapper.xml`（`categoryIds` IN 分支）
- `zhi-admin/src/main/java/com/zhi/web/controller/blog/BlogFrontController.java`（`getArticlesByCategory` / `collectCategoryIds`）
- `zhi-system/src/main/java/com/zhi/system/domain/BlogArticle.java`（`categoryIds` 字段）
- `zhi-ui/src/views/blog/category/list.vue`（`countSubtree` / `categoryGroups`）
- `zhi-ui/src/views/blog/category/list.test.ts`（「按父子关系渲染栏目地图，子分类不重复出现在根级」）
