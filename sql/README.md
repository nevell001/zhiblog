# SQL 脚本目录

## 文件说明

### `00_init_database.sql` （幂等版）
数据库初始化/迁移的**唯一入口**（日常升级只需重跑它），包含：
- 所有表结构（系统表 + 博客表）
- 所有索引（含 FULLTEXT 全文索引）
- 站内信通知表 `blog_notification`
- 触发器和存储过程
- 示例数据（管理员账号、菜单、字典等）
- v1.5.0 起会幂等清理已下线的代码生成 / Quartz 调度 / Swagger 菜单与角色授权
- v1.6.0 起会幂等清理已下线的留言管理、岗位管理、通知公告、Prometheus/Grafana 等菜单与授权；`prometheus_url` / `grafana_url` 设置同步删除
- v1.6.2 起 `DROP TABLE IF EXISTS` 清理已下线且零引用的 20 张表（`QRTZ_*` 11 张 + `sys_job` / `sys_job_log` / `gen_table` / `gen_table_column` / `sys_post` / `sys_user_post` / `sys_notice` / `blog_message` / `blog_bookmark`）并删除公告字典

### 特性

✅ **完全幂等**：可重复执行，不会破坏已有业务数据（例外：已下线功能的表会被 DROP，见上）
- `CREATE TABLE IF NOT EXISTS` - 表已存在时跳过
- `INSERT IGNORE INTO` - 数据已存在时跳过（依赖主键/唯一键）
- 索引通过 `sp_create_index_if_not_exists` 存储过程检查后创建
- 缺失的列通过 `information_schema.COLUMNS` 检查后 `ALTER TABLE … ADD COLUMN` 补齐

✅ **安全的反向兼容**：旧版数据库（v1.3.4 及更早）可直接重跑此脚本以补全缺失的表和索引
⚠️ 重跑 00 会 `DROP` 已下线功能的表（`QRTZ_*`、`sys_job*`、`gen_*`、`sys_post`、`sys_notice`、`blog_message`、`blog_bookmark`）。这些表已无代码引用，但**数据不可恢复**——在意的话先 `mysqldump` 再跑。

⚠️ **但"幂等"不等于"会修复已有行"**：`INSERT IGNORE` + 按标题判存在只会**跳过**已存在的数据。
需要改动既有数据行的一次性修复，放在 `99_fix_*.sql` 里，见下。

⚠️ **`CREATE TABLE IF NOT EXISTS` 也不等于"会补列"**：表已存在时整段建表语句被跳过，后来新增的列
不会凭空出现。因此**新增列必须同时写两处** —— ①`CREATE TABLE` 里给新装用；②文件后半段的
`SET @has_x := (SELECT COUNT(*) FROM information_schema.COLUMNS …)` + `PREPARE/EXECUTE` 补齐块里
给存量库用（照 `blog_friend_link.email` 的写法抄）。
这条规则由 `zhi-system` 的 `MapperColumnSchemaContractTest` 兜底：它比对 mapper 引用的列与脚本里的表结构。

### `99_fix_sample_articles_v1.4.2.sql` （v1.4.2 一次性补丁）
修 **已有安装** 的 6 篇示例文章：正文是 Markdown 却按 HTML 渲染（整页显示 `#` 与代码围栏）、
4 处分类挂错、标签关联错乱并残留幽灵 `tag_id=19`。

- **谁需要跑**：v1.4.2 之前就已初始化过数据库的实例。**新装不需要**（00 脚本里的种子已修正）。
- **为什么不能靠重跑 00**：00 的示例文章受「按标题判存在」保护，重跑直接跳过，坏数据原地留着。
- **安全性**：只按 6 个示例标题定位行；正文只在 `content LIKE '# %'`（仍是坏数据）时重写，
  作者自己编辑过的文章不会被覆盖；标签按标题 + 标签名重建，映射不到就不插；显式钉住 `update_time`。
  可重复执行，第二次跑 0 行受影响。
- **执行前请备份，脚本刻意不写 `CREATE DATABASE` / `USE`**，库名由命令行给出：

```bash
mysql -u root -p zhiblog < sql/99_fix_sample_articles_v1.4.2.sql
# Docker
docker exec -i mysql mysql -uroot -p"$DB_PASSWORD" zhiblog < sql/99_fix_sample_articles_v1.4.2.sql
```

脚本首尾各有一段只读 `SELECT`，跑完对照「正文形态应全为 HTML(正常)、标签数 3/3/4/3/2/1」。

### `99_fix_blog_user_type_v1.4.3.sql` （v1.4.3 一次性补丁）
修 **已有安装**里注册用户的 `sys_user.user_type`：v1.4.2 及更早版本 `SysUserMapper.insertUser` 漏了 `user_type` 列，
注册接口设置的 `'01'`（博客用户）被静默丢弃、落库落到默认 `'00'`（系统用户），前台因此把注册用户当管理员：
显示「管理后台」入口、个人中心渲染出「写文章」，点击跳 `/admin/blog/article` 404。

- **谁需要跑**：v1.4.3 之前已有注册用户的实例。**新装不需要**（insertUser 已修复，新注册即写入 '01'）。
- **为什么不能靠重跑 00**：00 的幂等只跳过已有数据行，不会修正已写坏的 `user_type`。
- **安全性**：只改「持有且仅持有 `blog_user` 角色」的用户（注册流程必配该角色，系统侧账号不会命中）；
  已是 '01' 或角色集合里还有其它角色的一律跳过；可重复执行，第二次跑 0 行受影响。
- **执行前请备份，脚本刻意不写 `CREATE DATABASE` / `USE`**，库名由命令行给出：

```bash
mysql -u root -p zhiblog < sql/99_fix_blog_user_type_v1.4.3.sql
# Docker
docker exec -i mysql mysql -uroot -p"$DB_PASSWORD" zhiblog < sql/99_fix_blog_user_type_v1.4.3.sql
```

脚本首尾各有一段只读 `SELECT`，跑完对照第二段的「修复后类型」应全为 `01`。

### `99_fix_about_page_v1.4.5.sql` （v1.4.5 一次性迁移）
把旧「关于内容」设置搬进「页面管理」：v1.4.5 起关于页改由 `blog_page` 中 `slug='about'` 的页面行驱动
（`/blog/about` 仅渲染该行、导航「关于」入口由该行「导航显示」开关控制），
`blog_setting.about_content` 设置键全链路退役、不再被读写。

- **谁需要跑**：v1.4.5 之前产生过 `about_content` 设置行（旧版 00 种子或后台设置页写入）、
  且页面管理里还没有 `slug='about'` 页的存量实例。**新装不需要**（00 脚本自带演示版「关于」页种子，
  且已不再写 `about_content`）。
- **为什么不能靠重跑 00**：00 只 `INSERT IGNORE` 一条演示版「关于」页，站长自定义过的旧内容不会自动继承；
  而升级后既不跑本脚本也不重跑 00 的话，关于页会空白、导航入口消失。
- **安全性**：只做「插入缺失行」——仅当 `blog_page` 中不存在 `slug='about'`
  （含逻辑删除，删除即删除，与 00 的 INSERT IGNORE 语义一致）且旧内容非空白时才插入，
  不覆盖页面管理里的任何现有编辑；迁移行取 `show_in_nav='1'` 保持升级前导航入口的既有行为
  （00 种子的演示行默认 `'0'`，那是新装的选择）；旧内容为空或缺失时不插入任何行。
  只要存在未逻辑删除的 about 页，迁移后会删除已退役的 `blog_setting.about_content`
  （页面已是唯一数据源，即使内容被改写过也删除；没有可用 about 页时保留旧值）。
  可重复执行，第二次跑 0 行受影响。
- **执行前请备份，脚本刻意不写 `CREATE DATABASE` / `USE`**，库名由命令行给出：

```bash
mysqldump --single-transaction zhiblog blog_setting blog_page > about.before.sql
mysql -u root -p zhiblog < sql/99_fix_about_page_v1.4.5.sql
# Docker
docker exec -i mysql mysql -uroot -p"$DB_PASSWORD" zhiblog < sql/99_fix_about_page_v1.4.5.sql
```

脚本首尾各有一段只读 `SELECT`，跑完对照第二段的「内容长度」应与自检里旧内容的长度一致。

### `99_cleanup_dead_menus_v1.4.5.sql` （v1.4.5 一次性清理）
删 **已有安装** 里 9 条无实现的死菜单权限行（含各自 `sys_role_menu` 授权）：
`blog:articleTag:*` × 5（v1.4.5 已删除对应 Controller/Service，前端从未使用）、
`statistics:article:query|export` 与 `statistics:user:query|export` × 4
（统计页实际用的是 `statistics:article:list/trend/...` 等，这 4 个从未实现）。

- **谁需要跑**：v1.4.4 及更早版本初始化过数据库的实例。**新装不需要**（00 种子已删除这些行）。
- **为什么不能靠重跑 00**：00 的 `INSERT IGNORE` 只跳过已有行、不删除存量数据，旧权限行会原地留着。
- **安全性**：按 `perms` 字符串定位（不硬编码 menu_id），先删授权、再删菜单，不留悬挂引用；
  可重复执行，第二次跑 0 行受影响。
- **执行前请备份，脚本刻意不写 `CREATE DATABASE` / `USE`**，库名由命令行给出：

```bash
mysqldump --single-transaction zhiblog sys_menu sys_role_menu > menus.before.sql
mysql -u root -p zhiblog < sql/99_cleanup_dead_menus_v1.4.5.sql
# Docker
docker exec -i mysql mysql -uroot -p"$DB_PASSWORD" zhiblog < sql/99_cleanup_dead_menus_v1.4.5.sql
```

脚本首尾各有一段只读 `SELECT`，跑完对照复核段的两个计数都应为 0。

## 使用方法

### 新部署（首次安装）

```bash
# 1. 创建数据库
mysql -u root -p -e "CREATE DATABASE zhiblog CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2. 导入初始化脚本
mysql -u root -p zhiblog < sql/00_init_database.sql
```

> `00_init_database.sql` 不再写 `CREATE DATABASE` / `USE`：库名由导入命令或 Docker 的
> `MYSQL_DATABASE`（即 `.env` 的 `DB_NAME`）决定，所以 `DB_NAME` 可以自定义——建库、连接、导入用同一个名字即可。

### 手动安装（非 Docker）的应用账号

`00_init_database.sql` 不再创建带写死密码的应用账号。首次初始化后，由 DBA 单独建号（最小权限）：

```sql
CREATE USER 'zhiblog_app'@'%' IDENTIFIED BY '<至少32位强密码>';
GRANT SELECT, INSERT, UPDATE, DELETE ON zhiblog.* TO 'zhiblog_app'@'%';
```

- 用 root/管理员账号执行 00 初始化脚本（脚本需要 DDL 权限）；应用运行时账号只需 DML。
- `.env` 的 `DB_USERNAME` / `DB_PASSWORD` 与这里保持一致。
- Docker Compose 的 mysql 镜像会按 `MYSQL_USER` / `MYSQL_PASSWORD`（即 `.env` 的 `DB_USERNAME` / `DB_PASSWORD`）
  自动建号并授予该库全部权限，沿用即可。

### 已有部署（升级补丁）

如果是从 v1.3.4 或更早版本升级，**直接重跑 00 脚本即可**：

```bash
# 在 Docker 环境
docker exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" zhiblog < /docker-entrypoint-initdb.d/00_init_database.sql'

# 或本地环境
mysql -u root -p zhiblog < sql/00_init_database.sql
```

这会自动：
- 补建缺失的 `blog_notification` 表（评论通知功能依赖）
- 补建 `ft_article_title_content` 等 FULLTEXT 索引（首页搜索功能依赖）
- 补建其他缺失的表/索引/触发器
- 删除已下线功能的表与公告字典（见上「已下线且零引用的表」）
- 除已下线功能的表以外，**不会**删除或覆盖任何已有数据

但也因为「不会覆盖已有数据」，涉及既有数据行的修复要另外跑 `99_*.sql`：
v1.4.2 的示例文章正文/分类/标签就是这种情况，见上面的
`99_fix_sample_articles_v1.4.2.sql`；v1.4.3 的注册用户 `user_type` 同理，见
`99_fix_blog_user_type_v1.4.3.sql`；v1.4.5 的「关于内容 → 页面管理」迁移同理，见
`99_fix_about_page_v1.4.5.sql`；v1.4.5 的死菜单权限清理见
`99_cleanup_dead_menus_v1.4.5.sql`。

### 在 Docker 中执行

`docker-compose.*.yml` 默认挂载 `./sql:/docker-entrypoint-initdb.d:ro`，**注意**：
- MySQL 容器只在**首次初始化**（数据卷为空）时执行 `docker-entrypoint-initdb.d` 中的脚本
- 已有数据的容器需要手动执行上述命令

## 历史迁移文件（已废弃）

以下文件的功能已合并到 `00_init_database.sql`，**不再需要**：
- ~~`01_fix_fulltext_index.sql`~~（已删除）
- ~~`02_fix_notifications_and_search.sql`~~（已删除）
- ~~`03_add_blog_user_menu_permissions.sql`~~（已删除，博客用户菜单权限已并入 00 脚本）

如果你在 git 历史中看到这些文件，它们是被合并到主初始化脚本中的迁移文件。
