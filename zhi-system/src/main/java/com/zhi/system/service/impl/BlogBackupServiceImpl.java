package com.zhi.system.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.zhi.common.config.RuoYiConfig;
import com.zhi.common.core.redis.RedisCache;
import com.zhi.common.exception.ServiceException;
import com.zhi.system.domain.BlogBackupFile;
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
    private static final String BACKUP_SUFFIX = ".zip";
    private static final String RESTORE_CONFIRM = "RESTORE";

    @Value("${blog.backup.dir:./backup}")
    private String backupDir;

    @Value("${blog.backup.mysqldump:mysqldump}")
    private String mysqldumpCommand;

    @Value("${blog.backup.mysql:mysql}")
    private String mysqlCommand;

    private final Environment environment;

    @Autowired(required = false)
    private RedisCache redisCache;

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
            stream.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(BACKUP_SUFFIX))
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
        Path dir = backupDir();
        String name = "zhiblog-backup-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date())
            + "-" + UUID.randomUUID().toString().substring(0, 6) + BACKUP_SUFFIX;
        Path zipFile = dir.resolve(name);
        Path tempDir = null;
        try
        {
            tempDir = Files.createTempDirectory("zhiblog-backup-");
            Path databaseSql = tempDir.resolve("database.sql");
            dumpDatabase(databaseSql);

            Path tempZip = tempDir.resolve("backup.zip");
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tempZip),
                StandardCharsets.UTF_8))
            {
                addFile(zos, databaseSql, "database.sql");
                addDirectory(zos, Paths.get(RuoYiConfig.getProfile()).toAbsolutePath().normalize(), "uploads");
            }
            Files.move(tempZip, zipFile, StandardCopyOption.REPLACE_EXISTING);
            logger.info("全站备份完成: {}", zipFile);
            return new BlogBackupFile(name, Files.size(zipFile), Files.getLastModifiedTime(zipFile).toMillis());
        }
        catch (IOException e)
        {
            deleteQuietly(zipFile);
            throw new ServiceException("创建备份失败: " + e.getMessage());
        }
        finally
        {
            deleteRecursivelyQuietly(tempDir);
        }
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
        if (!RESTORE_CONFIRM.equals(confirm))
        {
            throw new ServiceException("请输入 RESTORE 确认恢复操作");
        }
        Path zipFile = resolveBackup(fileName);
        if (!Files.isRegularFile(zipFile))
        {
            throw new ServiceException("备份文件不存在");
        }
        Path tempDir = null;
        try
        {
            tempDir = Files.createTempDirectory("zhiblog-restore-");
            unzip(zipFile, tempDir);
            Path databaseSql = tempDir.resolve("database.sql");
            if (!Files.isRegularFile(databaseSql))
            {
                throw new ServiceException("备份文件缺少 database.sql");
            }
            restoreDatabase(databaseSql);
            Path uploads = tempDir.resolve("uploads");
            if (Files.isDirectory(uploads))
            {
                copyDirectory(uploads, Paths.get(RuoYiConfig.getProfile()).toAbsolutePath().normalize());
            }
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
            return dir;
        }
        catch (IOException e)
        {
            throw new ServiceException("创建备份目录失败: " + e.getMessage());
        }
    }

    private Path resolveBackup(String fileName)
    {
        if (fileName == null || !fileName.matches("[A-Za-z0-9._-]+\\.zip"))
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
