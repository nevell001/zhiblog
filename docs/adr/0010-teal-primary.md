# 0010. 主色由靛蓝（Indigo）改为竹青（Teal）

- 状态：已接受（取代 0006 的「靛蓝」配色部分，石墨工作台结构不变）

## 背景

v1.6.0 起，博客前台 Mo-Blog 主题与后台 `body.admin-theme` 共用同一套 Indigo 主色：
`--mo-p600: #4f46e5`、`--mo-p500: #6366f1`，`--el-color-primary` 桥接 `--mo-p600`。
它是 Tailwind 的默认靛蓝色板，配上 stone 暖灰之后辨识度很低——在「首页 UI 是否太 AI」的讨论里，
「Indigo 600 + stone 是人人都有的一套 starter 配色」被点名。

## 被考虑的选项

1. **松墨绿 / 竹青 Teal（最终采纳）**：与暖石灰相邻的冷色，沉静、有书卷气；p600 用 `#0f766e`，白字 5.47:1（AA）。
2. 朱砂红：编辑感最强，但与已有的粉色强调色 `--mo-a*` 太近，容易混。
3. 藏蓝：比靛紫更冷，但本质还是蓝，辨识度提升有限。
4. 茶褐：最暖，但和 stone 中性色拉不开层级。
5. 不改，只改名字：换汤不换药。

## 决定

- `--mo-p50 ~ --mo-p900` 整条色阶换为 Teal：
  `p50 #f0fdfa` / `p100 #ccfbf1` / `p200 #99f6e4` / `p300 #5eead4` / `p400 #2dd4bf` /
  `p500 #0d9488` / `p600 #0f766e` / `p700 #115e59` / `p800 #134e4a` / `p900 #042f2e`。
- 深色映射跟着改：`--mo-p300: #5eead4`、`--mo-p500: #0d9488`、`--mo-p50: rgba(13,148,136,0.12)`。
- 所有硬编码的旧靛蓝 hex / rgba（ArticleTOC、TagCategorySelector、后台文章/设置/个人中心、登录注册重置密码、统计卡片等）机械替换为新色阶对应值。
- `body.admin-theme` 的 `--el-color-primary-light-*` 按 `#0f766e` 混白重算（否则「主色是竹青、浅色变体还是紫」）。
- `theme_color` 种子 `#4f46e5` → `#0f766e`（新装库）。
- 已知对比度：p600 on white 5.47:1、p700 on white 7.58:1、p500 on white 3.74:1（仅用于边框/背景，不做正文）；
  `readableOnPrimary('#0d9488')` 取深墨 `#06272e`。

## 后果

**正面**
- 去掉 Tailwind 默认 Indigo，首页在 stone 暖灰上有了自己的冷色锚点。
- 深色模式下 p300/p500 同样换成浅青，暗底对比度比旧靛蓝更高。

**负面**
- 全站 29 个文件、约 200 行颜色字面量改动，是纯视觉风险面。
- 已有库的 `blog_setting.theme_color` 仍是旧值（`INSERT IGNORE` 不会更新），但 Mo-Blog 的 `--mo-p*` 令牌已生效；
  想看新色就重存一次设置或手动改 `theme_color`。

**风险**
- 新主色与 `--mo-success` 绿色同属冷绿系，状态色和主题色的区分变弱；必要时靠语义图标区分。
- `--mo-p500` on white 从 4.47 降到 3.74，当前仅用于 border/background，若将来当文字色用会不达标。

## 推翻条件

- 若再次出现「主题色像默认模板」的反馈，应换整条色阶而不是单个 hex。

## 证据

- 本次改动 commit：`2dfb4003`
- `zhi-ui/src/assets/styles/themes/mo-blog.scss`（`--mo-p*` 色阶与深色 `html.dark.theme-mo-blog` 映射）
- `zhi-ui/src/assets/styles/variables.module.scss`（`body.admin-theme` 的 `--el-color-primary-light-*`）
- `zhi-ui/src/assets/styles/theme-dark.css`（深色 `--mo-p50/300/500`）
- `zhi-ui/src/utils/theme.test.ts`、`zhi-ui/src/views/blog/dark-mode-tokens.test.ts`、`zhi-ui/src/views/blog/design-layout.test.ts`（色值契约）

## 追加（2026-12-23）：theme_color 驱动 --mo-p* 色阶

后台「主题颜色」现在真正驱动博客前台的整套 `--mo-p*` 色阶：

- `theme_color` 唯一来源是 `blog_setting`（`/common/blog/setting` 公开带出，匿名可见）；
  `initBlogSettings()` 不再读 `sys_config.theme_color`，`00_init_database.sql` 清理那份遗留副本。
- `handleThemeStyle()` 调 `applyMoBlogPalette()`：选中色即 `--mo-p600`，混白/混黑派生 p50~p900；
  另出 `--mo-p50-dark` / `--mo-p300-dark` / `--mo-p500-dark` 三个深色覆写变量（theme-dark.css 的两个
  深色块用 `var(--mo-*-dark, 原值)` 回落）。
- 默认竹青 `#0f766e` 例外：`buildMoBlogPalette()` 返回 null，保留 mo-blog.scss 里手调的 Teal 色阶。
- 管理后台壳层仍是 0006 的固定石墨色板（`body.admin-theme`）；选色影响的是博客前台。
- 后续补充：`ensureReadablePrimary()` 会把过浅的选中色按比例压暗到白底 ≥4.5:1 再派生色阶；`updateByKey` 对 `theme_color` 跳过 sys_config 镜像（主题色只认 blog_setting）。
