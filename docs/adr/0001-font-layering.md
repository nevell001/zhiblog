# 0001. 字体按阅读层级分层：界面无衬线 / 正文衬线 / 代码等宽

- 状态：已被取代（部分条款被 0002 取代）

## 背景

仓库长期只有一个「字体栈」概念。2026-10-02 的 `83ad8046` 明确记录了当时的写法：`--mo-font-sans` / `--mo-font-serif` / `--mo-font-mono` 三个令牌并存，但**全站只读 sans**——`body`、`.blog-layout`、`body.blog-theme`、`html.dark`、登录/注册页无一例外都 `font-family: var(--mo-font-sans)`。也就是说衬线令牌存在，却没有任何消费者。

2026-12-12 的 `dea559a0` 把令牌改名并**首次赋予语义**：`--mo-font-sans` → `--mo-font-ui`，`--mo-font-serif` → `--mo-font-reading`，并保留 `--mo-font-sans/--mo-font-serif` 作为兼容别名。这一步同时把 `.content-body h2, .content-body h3` 改成 `--mo-font-reading`，并在 `body` 上确立 `--mo-font-ui`。

紧接着的同一天，`755f15d2` 把逻辑收口成一句可执行的分工：「界面无衬线、正文衬线、代码等宽」——文章页头 `h1` 单独改为衬线，同时把 `--el-font-family` 显式绑到 `--mo-font-ui`，并给 `button/input/select/textarea` 加 `font-family: inherit`（表单控件不继承 body 字体，这是浏览器默认行为导致的历史坑）。

**关于线索的更正**：任务描述里的「曾把正文去衬线 → 全站改衬线 → 期间还出现过『项目中去掉无衬线』的中间态」在 git 历史中**只对了一半**。真实顺序是「衬线令牌存在但全站未用」→「令牌改名并首次给正文配衬线」→「页头 h1 补衬线 + 控件钉死无衬线」。「项目中去掉无衬线」这一说法没有独立提交支撑：唯一删掉 `--mo-font-sans` 这个**名字**的提交就是 `755f15d2`（删的是兼容别名，不是无衬线字体本身，同一条提交里还新增了 `--el-font-family: var(--mo-font-ui)`，把无衬线范围**扩大**到 Element 控件）。另有一次相关的清理 `83ad8046`（清掉从未加载的 `Inter` / `Noto Serif SC` / `JetBrains Mono` / `Open Sans` 字体名），那是删 Web Font 名而不是删无衬线。

## 被考虑的选项

1. **全站单一无衬线**（`83ad8046`、`dea559a0` 之前的实际状态）。
   - 优点：零歧义，后台高密度表格/表单最清晰，中文字体回退链最短。
   - 否决原因：正文长文阅读没有层级变化，标题与正文同族，视觉上「一片灰」；衬线令牌形同虚设。
2. **全站单一衬线**（`--mo-font-reading` 铺满）。
   - 优点：统一的「杂志感」，实现最简单。
   - 否决原因：后台表格、分页、按钮在衬线中文字体下字宽不稳、密度难看；git 历史中**不存在**这一状态，属于被明确排除的方向。
3. **按场景三档分层：UI 无衬线 / 正文衬线 / 代码等宽**（最终采纳）。
   - 优点：阅读层与操作层各自最优；令牌语义直接可读（`--mo-font-ui` / `--mo-font-reading` / `--mo-font-mono`）。
4. **引入 Web Font（Inter / Noto Serif SC / JetBrains Mono）做真正的字体分层**。
   - 否决原因：`83ad8046` 明确指出这些字体「全库既无 `@font-face` 也无外链」，写进栈只会白白回退；引入 Web Font 对单机自托管博客是额外体积与 FOUT 风险。

## 决定

- 界面层（导航、后台、表格、表单、Element Plus 控件、分页）：`--mo-font-ui`，系统中文字体栈（PingFang SC / Microsoft YaHei / Noto Sans CJK SC / Source Han Sans SC / system-ui）。
- 阅读层（文章正文 `content-body`、正文内 `h2/h3`、文章页头 `h1`）：`--mo-font-reading`（Georgia / Noto Serif CJK SC / Source Han Serif SC / Songti SC / STSong / SimSun）。
- 代码层（代码块、编辑器）：`--mo-font-mono`（Fira Code / Consolas / monospace）。
- 表单控件显式 `font-family: inherit`；`--el-font-family` 显式绑定 `--mo-font-ui`，不依赖 Element Plus 默认值。
- 不引入任何 Web Font，全部走本地字体回退。

## 后果

**正面**
- 令牌名称自带规则，新页面不需要再判断「这里该用 sans 还是 serif」。
- 表单控件字体归属被显式钉死，消除了「输入框是浏览器默认字体」这一长期隐性不一致。
- `--el-font-family` 绑定后，Element Plus 的自定义 `el-*` 组件（弹层、下拉、日期面板）自动跟随 UI 字体，此前它们会漏掉。

**负面**
- 中文字体回退链变长，不同 OS 上「衬线」的实际落点不同（macOS 多为 Songti/Noto Serif，Windows 落到 SimSun），观感不统一。
- `--mo-font-sans` / `--mo-font-serif` 兼容别名与 `--mo-font-ui` / `--mo-font-reading` 长期并存，存在同一个概念两个名字的漂移风险（`c527a85f` 已经因为「令牌两处副本可能漂移」删过一次重复定义）。

**风险**
- 上述分层在提交 7 分钟后就发生了内部反复：`755f15d2` 把页头 `h1` 从 `--mo-font-reading` 改成 `--mo-font-ui`，又单独给 `h1` 追加 `--mo-font-reading` 规则——详见 [0002](0002-reading-layer-scope.md)。本 ADR 描述的分层**方向**保留，但「哪些元素算阅读层」的边界已被改写。

## 推翻条件

- 出现**正文阅读时长/完成率**证据表明衬线正文反而降低可读性（例如真实读者反馈或阅读进度埋点），应整体退回无衬线。
- 接入 Web Font 后（例如自托管 Noto Serif SC 子集）回退链不稳定，应改为显式 `@font-face` 并在本 ADR 追加新决定。
- `--mo-font-sans` / `--mo-font-serif` 兼容别名在静态扫描中已无消费者，应删除并归档本 ADR 的那一部分。

## 证据

| 提交 | 日期 | 内容 |
| --- | --- | --- |
| `83ad8046` | 2026-10-02 | `style(ui): 清掉从未加载的字体名`；确立「`--mo-font-sans` / `--mo-font-serif` / `--mo-font-mono` 并存但只用 sans」 |
| `c527a85f` | 2026-10-02 | 字体令牌重复副本收敛到 `:root` 一处 |
| `dea559a0` | 2026-12-12 | 令牌改名 `--mo-font-ui` / `--mo-font-reading`，`content-body h2/h3` 首次改用衬线 |
| `755f15d2` | 2026-12-12 | `style: 字体分层为界面无衬线、正文衬线`；`--el-font-family` 绑定、表单控件 `inherit`、页头 `h1` 衬线 |

涉及文件：
- `zhi-ui/src/assets/styles/themes/mo-blog.scss`（令牌定义，当前 L58-67）
- `zhi-ui/src/assets/styles/index.scss`（`body` 字体、表单控件继承）
- `zhi-ui/index.html`（启动遮罩字体）
- `zhi-ui/src/components/BlogLayout.vue`、`zhi-ui/src/views/blog/article/detail.vue`
- `docs/releases/v1.6.0.md` L30、`docs/design/design-spec.html`
