# 0006. 后台视觉从「霓虹科技蓝」改为「石墨 + 靛蓝」工作台

- 状态：已接受

## 背景

后台壳层长期使用一套独立的色板，命名为 **Tech Blue**，从 `1484f0a5`（2026-07-06，RuoYi 模板化残留清理）一直沿用到 v1.6.0 之前：

- `--tech-primary: #00d4ff`（霓虹青）
- `--tech-bg: #0a192f` / `--tech-bg-light: #112240`（深海军蓝）
- `--tech-text: #ccd6f6` / `--tech-text-dark: #8892b0`

这套色板的**可访问性问题是先被测量出来的**，而不是后来才被「审美」否决。`a7481d92`（2026-09-11）用 headless Chrome 实测计算样式，记录：默认主题深色 `--el-color-primary = #00d4ff` 配白字对比度仅 **1.77:1**；为此专门新增 `--mo-on-primary` 令牌，在主色填充控件上按主色对比度在白色与深墨 `#06272e` 之间二选一。也就是说，霓虹青从很早就被迫「必须有专属前景色才能用」。

同期前后台还发生了另一件事：`dea559a0` 给博客前台引入了靛蓝主色（`--mo-p600 = #4f46e5`），并新增一段「博客前台 Element 主色桥接」，让公共页面的 `--el-color-primary` 统一走靛蓝。结果是**后台是霓虹青、前台是靛蓝**，同一个产品两套品牌色。

`acc2b393`（2026-12-12）一次性收口。

## 被考虑的选项

1. **保留 Tech Blue，靠 `--mo-on-primary` 修补对比度**。
   - 优点：零视觉迁移成本，`a7481d92` 已经把对比度问题解决了。
   - 否决原因：修补只能解决「主色填充控件上的文字」，无法解决「霓虹青作为大面积强调色在深海军蓝上刺眼」以及「前后台品牌色分裂」这两个根本问题。
2. **后台直接沿用前台的 `--mo-p*`（靛蓝）色板**。
   - 优点：一套色板，零分叉。
   - 否决原因：前台的 `--mo-*` 是**明暗双用的语义色阶**（`--mo-n0/n50` 在深色模式被重映射为背景色），后台没有这套重映射（`AGENTS.md` 明确记录「后台区域没有 `--mo-*` 重映射」）。直接复用会把前台的深色映射陷阱搬进后台。
3. **石墨侧边栏 + 靛蓝强调，作为后台专属的一套 `--el-*` 覆盖**（最终采纳）。
   - 优点：与前台靛蓝同色系但范围独立；用 `--el-*` 令牌而不是 `--mo-*`，天然避开重映射陷阱；石墨中性色（`#1c1917` / `#292524`）比深海军蓝更暖、与博客主题的灰棕中性色系同族。
   - 缺点：`--tech-*` 变量名被保留（提交注释写明「变量名保留 `tech-*` 以兼容旧样式」），名字与语义已经不符。
4. **引入独立的「后台主题」供用户切换**。
   - 否决原因：单人维护的博客系统，多一套主题就多一套对比度回归面；`b178deb3`（2026-10-01）已经把博客设置收成「功能卡片分组 + 主题明暗切换」，再拆后台主题属于过度设计。

## 决定

- 后台壳层色板改为石墨 + 靛蓝（变量名保留 `--tech-*`）：
  - `--tech-primary: #4f46e5`（`#4338ca` dark-2），`--light-blue: #818cf8`
  - `--tech-bg: #1c1917`、`--tech-bg-light: #292524`（暖石墨，对齐 `--mo-n900/n800`）
  - `--tech-text: #e7e5e4`、`--tech-text-dark: #a8a29e`
- 新增 `body.admin-theme` 作用域，集中覆盖 `--el-color-primary` 全派生色、`--mo-on-primary: #ffffff`、`--menu-active-text: #a5b4fc`，并补充 `html.dark body.admin-theme` 的深色版本（主色提亮为 `#818cf8`，`--mo-on-primary: #1c1917`）。
- 深色下 `--mo-on-primary` 从 `#06272e`（为霓虹青准备的深墨）改为 `#ffffff`——靛蓝 `#4f46e5` 配白字 6.3:1，不再需要专属前景色。
- 视觉细节同步收敛：后台卡片去阴影、表头暖灰、侧栏去悬浮位移、统计卡压缩为紧凑指标条、图表改用主题令牌。
- `html:not(.dark)` 增加 `--el-bg-color-page: #fafaf9`（暖白纸面，替代 Element 默认冷灰）。

## 后果

**正面**
- 前后台统一靛蓝，去除「霓虹青 / 靛蓝」双品牌色。
- 主色配白字 6.3:1，`--mo-on-primary` 的「按主色二选一」计算在后台恒定落到白色，可访问性不再依赖运行时计算。
- 后台颜色收口到 `body.admin-theme` 一个作用域，新增后台页面不需要再逐页挑颜色。

**负面**
- 所有后台截图、文档、`docs/design/prototypes` 里的旧视觉全部过时。
- 注释与命名残留：`variables.module.scss` 保留 `$--tech-*` 前缀，`mo-blog.scss` 文件头注释仍写「默认主题：映射 `--el-*` 变量到 Tech Blue 深蓝色系」。名字与实际不符，是后续维护的认知成本。
- `--light-blue: #818cf8`、`$blue: $--tech-primary` 这类兼容别名让「改主题」看起来只需改变量，实际还要检查每一个手写的靛蓝色值。

**风险**
- 后台主色不再跟随 `settings.theme`（`body.admin-theme` 固定靛蓝），若用户改了博客主色，后台不会跟着变——这是刻意的（后台品牌固定），但需要在设置页说明，否则会被当作 bug 反馈。

## 推翻条件

- 出现「后台主色与博客主色不一致」被反复反馈为问题时，应把 `body.admin-theme` 的 `--el-color-primary` 改为读取博客设置的派生值（并同步重算 `--mo-on-primary`）。
- 若 `--tech-*` 前缀在实际代码评审中持续造成误读（有人以为它还是青色），应一次性重命名为 `--admin-*` 并加静态守卫。
- 若新增的深色模式后台页面出现对比度回归，应把 `body.admin-theme` 纳入类似 `dark-mode-tokens.test.ts` 的源码层守卫，而不是继续逐页修。

## 证据

| 提交 | 日期 | 内容 |
| --- | --- | --- |
| `1484f0a5` | 2026-07-06 | Tech Blue 色板随 RuoYi 残留清理成形（`#00d4ff` / `#0a192f`） |
| `a7481d92` | 2026-09-11 | 实测霓虹青 `#00d4ff` 白字仅 1.77:1，引入 `--mo-on-primary` 按对比度选前景色 |
| `522d1e88` | 2026-09-11 | 文档补充深色色阶陷阱与主色配对前景色约定 |
| `dea559a0` | 2026-12-12 | 前台引入靛蓝主色桥接，与后台霓虹青形成分裂 |
| `acc2b393` | 2026-12-12 | 后台壳层改为石墨侧边栏 + 靛蓝主色，新增 `body.admin-theme` |

涉及文件：
- `zhi-ui/src/assets/styles/variables.module.scss`（`$--tech-*` 色板、`body.admin-theme` / `html.dark body.admin-theme`、`--mo-on-primary`）
- `zhi-ui/src/assets/styles/sidebar.scss`
- `zhi-ui/src/assets/styles/zhi.scss`
- `zhi-ui/src/layout/components/Sidebar/{index,SidebarItem,Logo}.vue`、`zhi-ui/src/layout/index.vue`
- `zhi-ui/src/components/StatCard.vue`、`zhi-ui/src/utils/echarts.ts`
- `zhi-ui/src/views/admin/statistics/{article,user,overview}/index.vue`
- `docs/releases/v1.6.0.md`
