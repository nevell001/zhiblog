# 全站备份与恢复

后台入口：**博客设置 → 备份恢复**。仅拥有 `blog:setting:list` / `blog:setting:edit` 权限的管理员可见。

## 备份包含什么

创建备份是异步任务：接口立即返回任务 ID，后台执行 `mysqldump` 和 zip 打包，前端轮询进度。任务状态同时写入 Redis（24 小时 TTL），应用重启后仍可查询；重启时未完成的任务会被标记为中断失败。备份目录不能配置在 `uploadPath` 内，否则会拒绝执行，避免 zip 被 `/profile/**` 匿名访问。

每次备份生成一个 zip，保存在服务器 `backup/` 目录：

- `database.sql`：`mysqldump` 导出的当前数据库（表结构与数据）
- `manifest.properties`：备份格式版本、创建时间、应用版本、数据库名和 `database.sql` 的 SHA256
- `uploads/`：`ruoyi.profile`（默认 `./uploadPath`）下的全部上传文件

恢复时会校验 manifest 中的 SHA256；早期没有 manifest 的备份仍可恢复，但不会做完整性校验。

Docker 部署时 `backup/` 已挂载到宿主机，容器重建不会丢失备份。首次部署请确保宿主机 `backup/` 对容器运行用户可写（与 `uploadPath/` 的要求相同），否则创建备份会报目录不可写。

## 自动备份

默认关闭。确认容器内可执行 `mysqldump/mysql` 后启用：

```yaml
blog:
  backup:
    enabled: true
    cron: 0 30 3 * * ?        # 每天 03:30 创建
    cleanup-cron: 0 0 4 * * ? # 每天 04:00 清理
    auto-keep: 7              # 保留最近 7 份自动备份
    manual-keep: 0            # 手动备份保留数量；0 表示不自动清理
```

自动备份文件名以 `zhiblog-auto-` 开头，手动备份以 `zhiblog-backup-` 开头，恢复前安全备份以 `zhiblog-safety-` 开头。`manual-keep` 默认为 0，避免误删手动备份。

## 视图与 SYSTEM_USER 权限

数据库里的 `v_index_usage`、`v_slow_queries` 是监控/诊断视图，通常由 root 初始化，DEFINER 为 root。应用账号 `zhiblog_app` 恢复这类视图时，MySQL 会要求 `SYSTEM_USER` 权限，导致：

```text
ERROR 1227 (42000): Access denied; you need (at least one of) the SYSTEM_USER privilege(s)
```

处理方式：

- 新备份默认不包含这两个视图：`blog.backup.exclude-tables`
- 已经包含视图的旧备份请重新创建备份后再恢复；旧备份不会自动改写
- 如果站点还有其它视图，把它们加入 `exclude-tables`（逗号分隔，不带库名）
- 视图需要时由数据库管理员按 `00_init_database.sql` 中的定义手动重建

```yaml
blog:
  backup:
    exclude-tables: v_index_usage,v_slow_queries
```

安全备份可以关闭：

```yaml
blog:
  backup:
    restore-safety-backup: false
```

关闭后恢复会直接覆盖当前数据，没有自动回退点，只建议在已手工备份时使用。

安全备份不计入 `manual-keep` 轮转，不会被自动清理，需要时请手动删除。

## 备份加密

设置非空 `blog.backup.encryption-key` 后，新备份使用 **AES-256-GCM** 加密，文件名为 `*.zip.enc`：

```yaml
blog:
  backup:
    encryption-key: "请使用足够长的随机密钥，例如 openssl rand -base64 32"
```

- 密钥通过 PBKDF2-HMAC-SHA256（随机盐、12 万次迭代）派生
- 文件包含随机盐和 IV，GCM 自带完整性校验
- 恢复加密备份时必须配置相同密钥；密钥丢失则无法恢复
- 未配置密钥时仍生成普通 `.zip`，旧备份保持兼容
- 修改密钥只影响新备份，旧加密备份仍需旧密钥恢复

## 权限

备份接口使用独立权限，不再复用博客设置权限：

- `blog:backup:list`：查看列表/进度、下载
- `blog:backup:create`：创建备份
- `blog:backup:restore`：恢复
- `blog:backup:remove`：删除

已有安装重跑 `sql/00_init_database.sql` 会补齐菜单和按钮权限；普通内容管理员默认不获得备份权限。

## 运行依赖

应用需要能调用 `mysqldump` 与 `mysql` 客户端：

- `Dockerfile-admin` 构建的开发/生产镜像已安装 `default-mysql-client`
- 直接运行 jar 或使用 `docker-compose.release.yml` 的 JRE 镜像时，需要自行安装 mysql-client
- 如客户端不在 PATH，可通过配置指定绝对路径：

```yaml
blog:
  backup:
    dir: ./backup
    mysqldump: /usr/bin/mysqldump
    mysql: /usr/bin/mysql
```

数据库连接信息复用 `spring.datasource.druid.master.*`，密码通过 `MYSQL_PWD` 环境变量传给子进程，不出现在命令行参数中。

## 恢复行为

恢复前必须在弹窗中输入 `RESTORE`，后端再次校验。恢复同样是异步任务，页面通过任务 ID 轮询进度，不会因 10 秒请求超时中断。

1. 先对当前站点自动创建一份恢复前安全备份（`zhiblog-safety-*`，加密时为 `.zip.enc`）；安全备份失败则中止恢复
2. 解压备份到临时目录并校验 `database.sql`
3. 通过 `mysql` 执行 SQL——**会覆盖当前数据库的表结构与数据**
4. 把备份中的 `uploads/` 覆盖复制到当前上传目录；备份里没有的现有文件不会被删除

恢复期间会自动进入维护模式：

- 拦截非 `GET/HEAD/OPTIONS` 的 HTTP 写请求，返回 503「系统正在恢复备份」
- 定时发布、浏览量同步、PV/UV 汇总、回收站清理任务会跳过执行
- 恢复结束（成功或失败）自动解除

注意：

- 维护状态优先写入 Redis（`blog:maintenance:restore`，6 小时 TTL），多实例共享；Redis 不可用时回退到进程内状态
- 恢复期间应停止外部写入，避免恢复过程中产生的新数据丢失
- 恢复不是跨表事务，SQL 成功但文件复制失败时仍会处于部分恢复状态
- 恢复会还原备份时刻的**表结构**；用旧版本备份恢复会回退 schema，恢复后请重跑当前版本的 `sql/00_init_database.sql` 补齐新增表/列
- 恢复会还原备份时刻的管理员账号、密码与登录态相关数据；恢复后建议重启后端服务，再刷新页面或重新登录
- 后端会尽力清理 `blog:*`、`sys_config:*`、`sys_dict:*` 缓存；重启可确保连接池与缓存完全回到干净状态
- 备份文件含数据库内容，下载与删除均要求管理员权限，请勿放到公开目录

## 手动验证

```bash
# 备份目录
ls -lh backup/

# 查看 zip 内容
unzip -l backup/zhiblog-backup-*.zip | head

# 仅校验 SQL 可读性（不会执行）
unzip -p backup/zhiblog-backup-*.zip database.sql | head
```
