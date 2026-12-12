package com.zhi.system.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import com.zhi.common.config.RuoYiConfig;
import com.zhi.common.core.redis.RedisCache;
import com.zhi.common.exception.ServiceException;
import com.zhi.system.domain.BlogBackupFile;
import com.zhi.system.domain.BlogBackupTask;
import com.zhi.system.service.BlogMaintenanceState;
import com.zhi.system.service.IBlogBackupService;

/**
 * 全站备份/恢复Service业务层处理
 *
 * <p>备份内容：MySQL 数据库 dump + uploadPath 上传文件，打包为 zip。
 * 依赖运行环境提供 mysqldump / mysql 客户端；可通过 blog.backup.* 配置路径。</p>
 *
 * @author nevell
 */
@Service
public class BlogBackupServiceImpl implements IBlogBackupService
{
    private static final Logger logger = LoggerFactory.getLogger(BlogBackupServiceImpl.class);
    private static final String PLAIN_BACKUP_SUFFIX = ".zip";
    private static final String ENCRYPTED_BACKUP_SUFFIX = ".zip.enc";
    private static final String DEFAULT_BACKUP_PREFIX = "zhiblog-backup-";
    private static final String AUTO_BACKUP_PREFIX = "zhiblog-auto-";
    private static final String SAFETY_BACKUP_PREFIX = "zhiblog-safety-";
    private static final String RESTORE_CONFIRM = "RESTORE";
    private static final byte[] ENCRYPT_MAGIC = {'Z', 'B', 'E', '1'};
    private static final int PBKDF2_ITERATIONS = 120_000;
    private static final int SALT_LENGTH = 16;
    private static final int IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String TASK_KEY_PREFIX = "blog:backup:task:";
    private static final int TASK_TTL_HOURS = 24;
    private static final long TASK_STALE_MILLIS = TimeUnit.HOURS.toMillis(6);

    @Value("${blog.backup.dir:./backup}")
    private String backupDir;

    @Value("${blog.backup.mysqldump:mysqldump}")
    private String mysqldumpCommand;

    @Value("${blog.backup.mysql:mysql}")
    private String mysqlCommand;

    @Value("${blog.backup.encryption-key:}")
    private String encryptionKey;

    /** 不进入备份的视图，避免恢复时因 DEFINER 需要 SYSTEM_USER 权限 */
    @Value("${blog.backup.exclude-tables:v_index_usage,v_slow_queries}")
    private String excludeTables;

    @Value("${blog.backup.restore-safety-backup:true}")
    private boolean restoreSafetyBackup = true;

    private final Environment environment;

    @Autowired(required = false)
    private RedisCache redisCache;

    @Autowired(required = false)
    private BlogMaintenanceState maintenanceState;

    /** 同一时间只跑一个备份，避免多个 dump/zip 争抢磁盘和数据库连接 */
    private final AtomicBoolean backupRunning = new AtomicBoolean(false);

    /** 同一时间只允许一个恢复任务，避免互相覆盖 */
    private final AtomicBoolean restoreRunning = new AtomicBoolean(false);

    private final ExecutorService backupExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "blog-backup");
        thread.setDaemon(true);
        return thread;
    });

    private final Map<String, BlogBackupTask> backupTasks = new ConcurrentHashMap<>();

    private final String instanceId = UUID.randomUUID().toString().replace("-", "");


    public BlogBackupServiceImpl(Environment environment)
    {
        this.environment = environment;
    }

    @Override
    public List<BlogBackupFile> listBackups()
    {
        Path dir = backupDir();
        try (Stream<Path> stream = Files.list(dir))
        {
            List<BlogBackupFile> files = new ArrayList<>();
            stream.filter(path -> Files.isRegularFile(path) && isBackupFile(path.getFileName().toString()))
                .forEach(path -> {
                    try
                    {
                        files.add(new BlogBackupFile(path.getFileName().toString(), Files.size(path),
                            Files.getLastModifiedTime(path).toMillis()));
                    }
                    catch (IOException e)
                    {
                        logger.warn("读取备份文件信息失败: {}", path, e);
                    }
                });
            files.sort(Comparator.comparing(BlogBackupFile::getLastModified).reversed());
            return files;
        }
        catch (IOException e)
        {
            throw new ServiceException("读取备份目录失败: " + e.getMessage());
        }
    }

    @Override
    public BlogBackupFile createBackup()
    {
        return createBackupInternal(null, DEFAULT_BACKUP_PREFIX);
    }

    @Override
    public BlogBackupTask createBackupAsync()
    {
        return createBackupAsync(DEFAULT_BACKUP_PREFIX);
    }

    @Override
    public BlogBackupTask createBackupAsync(String namePrefix)
    {
        if (restoreRunning.get())
        {
            throw new ServiceException("正在恢复备份，暂时不能创建新备份");
        }
        if (!backupRunning.compareAndSet(false, true))
        {
            throw new ServiceException("已有备份任务正在执行，请稍后再试");
        }
        String prefix = namePrefix != null && namePrefix.matches("[A-Za-z0-9-]{1,40}")
            ? namePrefix : DEFAULT_BACKUP_PREFIX;
        BlogBackupTask task = new BlogBackupTask(UUID.randomUUID().toString().replace("-", ""),
            BlogBackupTask.PENDING, 0, "等待执行");
        task.setInstanceId(instanceId);
        backupTasks.put(task.getId(), task);
        persistTask(task);
        pruneTasks();
        backupExecutor.execute(() -> {
            try
            {
                updateTask(task, BlogBackupTask.RUNNING, 5, "正在准备备份");
                createBackupInternal(task, prefix);
            }
            catch (Exception e)
            {
                logger.error("异步备份失败: taskId={}", task.getId(), e);
                updateTask(task, BlogBackupTask.FAILED, 100, "备份失败: " + e.getMessage());
            }
            finally
            {
                backupRunning.set(false);
            }
        });
        return task;
    }

    @Override
    public BlogBackupTask getBackupTask(String taskId)
    {
        if (taskId == null)
        {
            return null;
        }
        BlogBackupTask task = backupTasks.get(taskId);
        if (task == null && redisCache != null)
        {
            try
            {
                task = redisCache.getCacheObject(TASK_KEY_PREFIX + taskId);
            }
            catch (Exception e)
            {
                logger.warn("读取备份任务状态失败: taskId={}", taskId, e);
            }
            if (task != null)
            {
                backupTasks.put(taskId, task);
            }
        }
        if (task != null && isTaskStale(task))
        {
            task.setStatus(BlogBackupTask.FAILED);
            task.setProgress(100);
            task.setMessage("任务因服务重启或超时中断");
            task.setFinishTime(new Date());
            task.setLastUpdateTime(new Date());
            persistTask(task);
        }
        return task;
    }

    private boolean isTaskStale(BlogBackupTask task)
    {
        if (!BlogBackupTask.PENDING.equals(task.getStatus()) && !BlogBackupTask.RUNNING.equals(task.getStatus()))
        {
            return false;
        }
        if (task.getInstanceId() != null && !task.getInstanceId().equals(instanceId))
        {
            return true;
        }
        Date lastUpdate = task.getLastUpdateTime() != null ? task.getLastUpdateTime() : task.getCreateTime();
        return lastUpdate != null && System.currentTimeMillis() - lastUpdate.getTime() > TASK_STALE_MILLIS;
    }

    private void persistTask(BlogBackupTask task)
    {
        if (redisCache == null || task == null || task.getId() == null)
        {
            return;
        }
        try
        {
            task.setLastUpdateTime(new Date());
            redisCache.setCacheObject(TASK_KEY_PREFIX + task.getId(), task,
                TASK_TTL_HOURS, TimeUnit.HOURS);
        }
        catch (Exception e)
        {
            logger.warn("持久化备份任务状态失败: taskId={}", task.getId(), e);
        }
    }

    private BlogBackupFile createBackupInternal(BlogBackupTask task, String namePrefix)
    {
        updateTask(task, BlogBackupTask.RUNNING, 10, "正在导出数据库");
        Path dir = backupDir();
        String baseName = namePrefix + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date())
            + "-" + UUID.randomUUID().toString().substring(0, 6);
        String name = baseName + PLAIN_BACKUP_SUFFIX;
        Path zipFile = null;
        Path tempDir = null;
        try
        {
            tempDir = Files.createTempDirectory("zhiblog-backup-");
            Path databaseSql = tempDir.resolve("database.sql");
            dumpDatabase(databaseSql);
            if (Files.size(databaseSql) == 0)
            {
                throw new ServiceException("数据库导出结果为空");
            }

            Properties manifest = new Properties();
            manifest.setProperty("formatVersion", "1");
            manifest.setProperty("createdAt", Instant.now().toString());
            manifest.setProperty("appVersion", environment.getProperty("ruoyi.version", "unknown"));
            manifest.setProperty("database", dbConfig().database);
            manifest.setProperty("databaseSqlSha256", sha256(databaseSql));

            updateTask(task, BlogBackupTask.RUNNING, 45, "正在打包上传文件");
            Path tempZip = tempDir.resolve("backup.zip");
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tempZip),
                StandardCharsets.UTF_8))
            {
                addFile(zos, databaseSql, "database.sql");
                addProperties(zos, "manifest.properties", manifest);
                addDirectory(zos, Paths.get(RuoYiConfig.getProfile()).toAbsolutePath().normalize(), "uploads");
            }
            Path finalSource = tempZip;
            if (encryptionKey != null && !encryptionKey.isBlank())
            {
                updateTask(task, BlogBackupTask.RUNNING, 93, "正在加密备份");
                Path encryptedZip = tempDir.resolve("backup.zip.enc");
                encryptFile(tempZip, encryptedZip, encryptionKey);
                finalSource = encryptedZip;
                name = baseName + ENCRYPTED_BACKUP_SUFFIX;
            }
            updateTask(task, BlogBackupTask.RUNNING, 95, "正在写入备份文件");
            zipFile = dir.resolve(name);
            Files.move(finalSource, zipFile, StandardCopyOption.REPLACE_EXISTING);
            logger.info("全站备份完成: {}", zipFile);

            if (task != null)
            {
                task.setFileName(name);
            }
            updateTask(task, BlogBackupTask.SUCCESS, 100, "备份完成");
            return new BlogBackupFile(name, Files.size(zipFile), Files.getLastModifiedTime(zipFile).toMillis());
        }
        catch (IOException e)
        {
            if (zipFile != null)
            {
                deleteQuietly(zipFile);
            }
            throw new ServiceException("创建备份失败: " + e.getMessage());
        }
        finally
        {
            deleteRecursivelyQuietly(tempDir);
        }
    }

    private void updateTask(BlogBackupTask task, String status, int progress, String message)
    {
        if (task == null)
        {
            return;
        }
        task.setStatus(status);
        task.setProgress(progress);
        task.setMessage(message);
        if (BlogBackupTask.SUCCESS.equals(status) || BlogBackupTask.FAILED.equals(status))
        {
            task.setFinishTime(new Date());
        }
        persistTask(task);
    }

    private void pruneTasks()
    {
        long cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24);
        backupTasks.entrySet().removeIf(entry -> {
            Date finishTime = entry.getValue().getFinishTime();
            return finishTime != null && finishTime.getTime() < cutoff;
        });
        if (backupTasks.size() > 50)
        {
            backupTasks.entrySet().stream()
                .filter(entry -> entry.getValue().getFinishTime() != null)
                .sorted(Comparator.comparing(entry -> entry.getValue().getCreateTime()))
                .limit(backupTasks.size() - 50)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(backupTasks::remove);
        }
    }

    @Override
    public int pruneAutoBackups(int keep)
    {
        return pruneBackupsByPrefix(AUTO_BACKUP_PREFIX, keep < 1 ? 7 : keep);
    }

    @Override
    public int pruneManualBackups(int keep)
    {
        if (keep <= 0)
        {
            return 0;
        }
        return pruneBackupsByPrefix(DEFAULT_BACKUP_PREFIX, keep);
    }

    private int pruneBackupsByPrefix(String prefix, int retain)
    {
        Path dir = backupDir();
        try (Stream<Path> stream = Files.list(dir))
        {
            List<Path> backups = stream
                .filter(path -> Files.isRegularFile(path)
                    && path.getFileName().toString().startsWith(prefix)
                    && isBackupFile(path.getFileName().toString()))
                .sorted(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed())
                .toList();
            int deleted = 0;
            for (int i = retain; i < backups.size(); i++)
            {
                if (Files.deleteIfExists(backups.get(i)))
                {
                    deleted++;
                }
            }
            if (deleted > 0)
            {
                logger.info("清理旧备份完成: prefix={}, deleted={}, keep={}", prefix, deleted, retain);
            }
            return deleted;
        }
        catch (IOException e)
        {
            throw new ServiceException("清理备份失败: " + e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown()
    {
        backupExecutor.shutdownNow();
    }

    @Override
    public Resource loadBackup(String fileName)
    {
        Path file = resolveBackup(fileName);
        if (!Files.isRegularFile(file))
        {
            throw new ServiceException("备份文件不存在");
        }
        return new FileSystemResource(file);
    }

    @Override
    public boolean deleteBackup(String fileName)
    {
        Path file = resolveBackup(fileName);
        try
        {
            return Files.deleteIfExists(file);
        }
        catch (IOException e)
        {
            throw new ServiceException("删除备份失败: " + e.getMessage());
        }
    }

    @Override
    public void restoreBackup(String fileName, String confirm)
    {
        Path zipFile = validateRestoreRequest(fileName, confirm);
        if (!restoreRunning.compareAndSet(false, true))
        {
            throw new ServiceException("已有恢复任务正在执行");
        }
        try
        {
            restoreBackupInternal(fileName, zipFile, null);
        }
        finally
        {
            restoreRunning.set(false);
        }
    }

    @Override
    public BlogBackupTask restoreBackupAsync(String fileName, String confirm)
    {
        Path zipFile = validateRestoreRequest(fileName, confirm);
        if (!restoreRunning.compareAndSet(false, true))
        {
            throw new ServiceException("已有恢复任务正在执行");
        }
        BlogBackupTask task = new BlogBackupTask(UUID.randomUUID().toString().replace("-", ""),
            BlogBackupTask.PENDING, 0, "等待执行");
        task.setInstanceId(instanceId);
        task.setFileName(fileName);
        backupTasks.put(task.getId(), task);
        persistTask(task);
        pruneTasks();
        try
        {
            backupExecutor.execute(() -> {
                try
                {
                    updateTask(task, BlogBackupTask.RUNNING, 5, "正在准备恢复");
                    restoreBackupInternal(fileName, zipFile, task);
                    updateTask(task, BlogBackupTask.SUCCESS, 100, "恢复完成");
                }
                catch (Exception e)
                {
                    logger.error("异步恢复失败: taskId={}", task.getId(), e);
                    updateTask(task, BlogBackupTask.FAILED, 100, "恢复失败: " + e.getMessage());
                }
                finally
                {
                    restoreRunning.set(false);
                }
            });
        }
        catch (RuntimeException e)
        {
            restoreRunning.set(false);
            throw e;
        }
        return task;
    }

    private Path validateRestoreRequest(String fileName, String confirm)
    {
        if (!RESTORE_CONFIRM.equals(confirm))
        {
            throw new ServiceException("请输入 RESTORE 确认恢复操作");
        }
        Path zipFile = resolveBackup(fileName);
        if (!Files.isRegularFile(zipFile))
        {
            throw new ServiceException("备份文件不存在");
        }
        if (backupRunning.get())
        {
            throw new ServiceException("正在创建备份，请等备份完成后再恢复");
        }
        return zipFile;
    }

    private void restoreBackupInternal(String fileName, Path zipFile, BlogBackupTask task)
    {
        Path tempDir = null;
        try
        {
            if (maintenanceState != null)
            {
                maintenanceState.beginRestore();
            }
            // 恢复前先把当前站点完整备份一次，误恢复时还有回退点
            if (restoreSafetyBackup)
            {
                createBackupInternal(null, SAFETY_BACKUP_PREFIX);
                logger.warn("恢复前安全备份完成: {}", fileName);
                updateTask(task, BlogBackupTask.RUNNING, 30, "安全备份完成，正在解压");
            }
            else
            {
                logger.warn("已跳过恢复前安全备份: {}", fileName);
                updateTask(task, BlogBackupTask.RUNNING, 30, "已跳过安全备份，正在解压");
            }
            tempDir = Files.createTempDirectory("zhiblog-restore-");
            Path archive = zipFile;
            if (isEncryptedBackup(zipFile))
            {
                if (encryptionKey == null || encryptionKey.isBlank())
                {
                    throw new ServiceException("该备份已加密，但当前未配置 blog.backup.encryption-key");
                }
                updateTask(task, BlogBackupTask.RUNNING, 35, "正在解密备份");
                archive = tempDir.resolve("backup.zip");
                decryptFile(zipFile, archive, encryptionKey);
            }
            unzip(archive, tempDir);
            Path databaseSql = tempDir.resolve("database.sql");
            if (!Files.isRegularFile(databaseSql))
            {
                throw new ServiceException("备份文件缺少 database.sql");
            }
            verifyBackupIntegrity(tempDir, databaseSql);
            updateTask(task, BlogBackupTask.RUNNING, 45, "正在恢复数据库");
            restoreDatabase(databaseSql);
            updateTask(task, BlogBackupTask.RUNNING, 75, "正在恢复上传文件");
            Path uploads = tempDir.resolve("uploads");
            if (Files.isDirectory(uploads))
            {
                copyDirectory(uploads, Paths.get(RuoYiConfig.getProfile()).toAbsolutePath().normalize());
            }
            updateTask(task, BlogBackupTask.RUNNING, 90, "正在清理缓存");
            clearRuntimeCaches();
            logger.warn("全站备份恢复完成: {}", fileName);
        }
        catch (IOException e)
        {
            throw new ServiceException("恢复备份失败: " + e.getMessage());
        }
        finally
        {
            deleteRecursivelyQuietly(tempDir);
            if (maintenanceState != null)
            {
                maintenanceState.endRestore();
            }
        }
    }

    private void clearRuntimeCaches()
    {
        if (redisCache == null)
        {
            return;
        }
        for (String pattern : List.of("blog:*", "sys_config:*", "sys_dict:*"))
        {
            try
            {
                var keys = redisCache.keys(pattern);
                if (keys != null && !keys.isEmpty())
                {
                    redisCache.deleteObject(keys);
                }
            }
            catch (Exception e)
            {
                logger.warn("恢复后清理缓存失败: pattern={}", pattern, e);
            }
        }
    }

    private void dumpDatabase(Path output) throws IOException
    {
        DbConfig db = dbConfig();
        List<String> command = new ArrayList<>();
        command.add(mysqldumpCommand);
        command.add("--host=" + db.host);
        command.add("--port=" + db.port);
        command.add("--user=" + db.username);
        command.add("--single-transaction");
        command.add("--skip-triggers");
        command.add("--no-tablespaces");
        command.add("--set-gtid-purged=OFF");
        command.add("--default-character-set=utf8mb4");
        if (excludeTables != null && !excludeTables.isBlank())
        {
            for (String table : excludeTables.split(","))
            {
                if (!table.isBlank())
                {
                    command.add("--ignore-table=" + db.database + "." + table.trim());
                }
            }
        }
        command.add(db.database);
        runProcess(command, null, output, db);
    }

    private void restoreDatabase(Path sqlFile) throws IOException
    {
        DbConfig db = dbConfig();
        List<String> command = new ArrayList<>();
        command.add(mysqlCommand);
        command.add("--host=" + db.host);
        command.add("--port=" + db.port);
        command.add("--user=" + db.username);
        command.add("--default-character-set=utf8mb4");
        command.add(db.database);
        runProcess(command, sqlFile, null, db);
    }

    private void runProcess(List<String> command, Path input, Path output, DbConfig db) throws IOException
    {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(false);
        if (db.password != null && !db.password.isEmpty())
        {
            builder.environment().put("MYSQL_PWD", db.password);
        }
        if (input != null)
        {
            builder.redirectInput(input.toFile());
        }
        if (output != null)
        {
            builder.redirectOutput(output.toFile());
        }
        Path errorFile = Files.createTempFile("zhiblog-backup-process-", ".log");
        builder.redirectError(errorFile.toFile());
        Process process;
        try
        {
            process = builder.start();
        }
        catch (IOException e)
        {
            deleteQuietly(errorFile);
            throw new IOException("未找到 " + command.get(0) + "，请安装 mysql-client 或配置 blog.backup 路径", e);
        }
        try
        {
            if (input == null)
            {
                process.getOutputStream().close();
            }
            boolean finished = process.waitFor(10, TimeUnit.MINUTES);
            if (!finished)
            {
                process.destroyForcibly();
                throw new IOException("备份进程超时");
            }
            if (process.exitValue() != 0)
            {
                String error = Files.readString(errorFile, StandardCharsets.UTF_8);
                if (error.length() > 1000)
                {
                    error = error.substring(error.length() - 1000);
                }
                throw new IOException("备份进程失败: " + error.trim());
            }
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new IOException("备份进程被中断", e);
        }
        finally
        {
            deleteQuietly(errorFile);
        }
    }

    private DbConfig dbConfig()
    {
        String url = environment.getProperty("spring.datasource.druid.master.url");
        String username = environment.getProperty("spring.datasource.druid.master.username", "root");
        String password = environment.getProperty("spring.datasource.druid.master.password", "");
        if (url == null || !url.startsWith("jdbc:mysql://"))
        {
            throw new ServiceException("当前数据源不是 MySQL，无法使用 mysqldump 备份");
        }
        String rest = url.substring("jdbc:mysql://".length());
        int slash = rest.indexOf('/');
        if (slash <= 0)
        {
            throw new ServiceException("无法解析数据库连接地址");
        }
        String hostPort = rest.substring(0, slash);
        String database = rest.substring(slash + 1);
        int queryIndex = database.indexOf('?');
        if (queryIndex >= 0)
        {
            database = database.substring(0, queryIndex);
        }
        String host = hostPort;
        String port = "3306";
        int colon = hostPort.lastIndexOf(':');
        if (colon > 0 && hostPort.indexOf(']') < colon)
        {
            host = hostPort.substring(0, colon);
            port = hostPort.substring(colon + 1);
        }
        return new DbConfig(host, port, database, username, password);
    }

    private Path backupDir()
    {
        Path dir = Paths.get(backupDir).toAbsolutePath().normalize();
        try
        {
            Files.createDirectories(dir);
            String profilePath = RuoYiConfig.getProfile();
            if (profilePath != null && !profilePath.isEmpty())
            {
                Path profile = Paths.get(profilePath).toAbsolutePath().normalize();
                Path realDir = dir.toRealPath();
                Path realProfile = Files.exists(profile) ? profile.toRealPath() : profile;
                if (realDir.equals(realProfile) || realDir.startsWith(realProfile))
                {
                    throw new ServiceException("备份目录不能位于上传目录内，否则备份文件可能被公开访问");
                }
            }
            return dir;
        }
        catch (IOException e)
        {
            throw new ServiceException("创建备份目录失败: " + e.getMessage());
        }
    }

    private Path resolveBackup(String fileName)
    {
        if (fileName == null || !fileName.matches("[A-Za-z0-9._-]+\\.zip(?:\\.enc)?"))
        {
            throw new ServiceException("非法的备份文件名");
        }
        Path dir = backupDir();
        Path file = dir.resolve(fileName).normalize();
        if (!file.getParent().equals(dir))
        {
            throw new ServiceException("非法的备份文件路径");
        }
        return file;
    }

    private boolean isBackupFile(String fileName)
    {
        return fileName.endsWith(PLAIN_BACKUP_SUFFIX) || fileName.endsWith(ENCRYPTED_BACKUP_SUFFIX);
    }

    private boolean isEncryptedBackup(Path file)
    {
        return file.getFileName().toString().endsWith(ENCRYPTED_BACKUP_SUFFIX);
    }

    private void verifyBackupIntegrity(Path tempDir, Path databaseSql) throws IOException
    {
        if (Files.size(databaseSql) == 0)
        {
            throw new ServiceException("备份文件中的 database.sql 为空");
        }
        Path manifestFile = tempDir.resolve("manifest.properties");
        if (!Files.isRegularFile(manifestFile))
        {
            // 兼容早期没有 manifest 的备份
            return;
        }
        Properties manifest = new Properties();
        try (InputStream input = Files.newInputStream(manifestFile))
        {
            manifest.load(input);
        }
        String expected = manifest.getProperty("databaseSqlSha256");
        if (expected != null && !expected.equals(sha256(databaseSql)))
        {
            throw new ServiceException("备份文件校验失败：database.sql 的 SHA256 不匹配");
        }
    }

    private void addProperties(ZipOutputStream zos, String entryName, Properties data) throws IOException
    {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        data.store(zos, "ZhiBlog backup manifest");
        zos.closeEntry();
    }

    private void encryptFile(Path source, Path target, String passphrase) throws IOException
    {
        byte[] salt = new byte[SALT_LENGTH];
        byte[] iv = new byte[IV_LENGTH];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        try
        {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt),
                new GCMParameterSpec(GCM_TAG_BITS, iv));
            try (OutputStream output = Files.newOutputStream(target))
            {
                output.write(ENCRYPT_MAGIC);
                output.write(salt);
                output.write(iv);
                try (CipherOutputStream cipherOutput = new CipherOutputStream(output, cipher);
                     InputStream input = Files.newInputStream(source))
                {
                    input.transferTo(cipherOutput);
                }
            }
        }
        catch (GeneralSecurityException e)
        {
            throw new IOException("加密备份失败", e);
        }
    }

    private void decryptFile(Path source, Path target, String passphrase) throws IOException
    {
        try (InputStream input = Files.newInputStream(source))
        {
            byte[] magic = input.readNBytes(ENCRYPT_MAGIC.length);
            if (!Arrays.equals(ENCRYPT_MAGIC, magic))
            {
                throw new IOException("不是有效的加密备份文件");
            }
            byte[] salt = input.readNBytes(SALT_LENGTH);
            byte[] iv = input.readNBytes(IV_LENGTH);
            if (salt.length != SALT_LENGTH || iv.length != IV_LENGTH)
            {
                throw new IOException("加密备份文件头不完整");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt),
                new GCMParameterSpec(GCM_TAG_BITS, iv));
            try (CipherInputStream cipherInput = new CipherInputStream(input, cipher);
                 OutputStream output = Files.newOutputStream(target))
            {
                cipherInput.transferTo(output);
            }
        }
        catch (GeneralSecurityException e)
        {
            throw new IOException("解密备份失败", e);
        }
    }

    private SecretKeySpec deriveKey(String passphrase, byte[] salt) throws GeneralSecurityException
    {
        PBEKeySpec spec = new PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256);
        try
        {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded();
            return new SecretKeySpec(key, "AES");
        }
        finally
        {
            spec.clearPassword();
        }
    }

    private String sha256(Path file) throws IOException
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file))
            {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1)
                {
                    digest.update(buffer, 0, read);
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte value : digest.digest())
            {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IOException("SHA-256 不可用", e);
        }
    }

    private void addFile(ZipOutputStream zos, Path file, String entryName) throws IOException
    {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        Files.copy(file, zos);
        zos.closeEntry();
    }

    private void addDirectory(ZipOutputStream zos, Path directory, String prefix) throws IOException
    {
        if (!Files.isDirectory(directory))
        {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory))
        {
            walk.filter(Files::isRegularFile).forEach(path -> {
                try
                {
                    String relative = directory.relativize(path).toString().replace('\\', '/');
                    addFile(zos, path, prefix + "/" + relative);
                }
                catch (IOException e)
                {
                    throw new UncheckedIOException(e);
                }
            });
        }
        catch (UncheckedIOException e)
        {
            throw e.getCause();
        }
    }

    private void unzip(Path zipFile, Path targetDir) throws IOException
    {
        try (InputStream input = Files.newInputStream(zipFile);
             ZipInputStream zis = new ZipInputStream(input, StandardCharsets.UTF_8))
        {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null)
            {
                Path target = targetDir.resolve(entry.getName()).normalize();
                if (!target.startsWith(targetDir))
                {
                    throw new IOException("备份文件包含非法路径");
                }
                if (entry.isDirectory())
                {
                    Files.createDirectories(target);
                    continue;
                }
                Files.createDirectories(target.getParent());
                try (OutputStream output = Files.newOutputStream(target))
                {
                    zis.transferTo(output);
                }
            }
        }
    }

    private void copyDirectory(Path source, Path target) throws IOException
    {
        try (Stream<Path> walk = Files.walk(source))
        {
            walk.forEach(path -> {
                try
                {
                    Path destination = target.resolve(source.relativize(path).toString());
                    if (Files.isDirectory(path))
                    {
                        Files.createDirectories(destination);
                    }
                    else
                    {
                        Files.createDirectories(destination.getParent());
                        Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                catch (IOException e)
                {
                    throw new UncheckedIOException(e);
                }
            });
        }
        catch (UncheckedIOException e)
        {
            throw e.getCause();
        }
    }

    private void deleteRecursivelyQuietly(Path path)
    {
        if (path == null || !Files.exists(path))
        {
            return;
        }
        try (Stream<Path> walk = Files.walk(path))
        {
            walk.sorted(Comparator.reverseOrder()).forEach(this::deleteQuietly);
        }
        catch (IOException e)
        {
            logger.warn("清理备份临时目录失败: {}", path, e);
        }
    }

    private void deleteQuietly(Path path)
    {
        try
        {
            Files.deleteIfExists(path);
        }
        catch (IOException e)
        {
            logger.warn("删除文件失败: {}", path, e);
        }
    }

    private static class DbConfig
    {
        private final String host;
        private final String port;
        private final String database;
        private final String username;
        private final String password;

        private DbConfig(String host, String port, String database, String username, String password)
        {
            this.host = host;
            this.port = port;
            this.database = database;
            this.username = username;
            this.password = password;
        }
    }
}
