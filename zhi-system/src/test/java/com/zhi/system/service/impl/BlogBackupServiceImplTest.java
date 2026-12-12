package com.zhi.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import com.zhi.common.config.RuoYiConfig;
import com.zhi.common.core.redis.RedisCache;
import com.zhi.common.exception.ServiceException;
import com.zhi.system.service.BlogMaintenanceState;
import com.zhi.system.domain.BlogBackupFile;
import com.zhi.system.domain.BlogBackupTask;

class BlogBackupServiceImplTest
{
    @TempDir
    Path tempDir;

    private BlogBackupServiceImpl service;
    private Path uploadDir;
    private Path backupDir;
    private Path mysqlLog;
    private String originalProfile;

    @BeforeEach
    void setUp() throws IOException
    {
        originalProfile = RuoYiConfig.getProfile();
        uploadDir = tempDir.resolve("uploads");
        backupDir = tempDir.resolve("backup");
        Files.createDirectories(uploadDir);
        Files.writeString(uploadDir.resolve("hello.txt"), "hello", StandardCharsets.UTF_8);
        ReflectionTestUtils.setField(RuoYiConfig.class, "profile", uploadDir.toString());

        Path dumpScript = tempDir.resolve("fake-mysqldump.sh");
        Files.writeString(dumpScript, "#!/bin/sh\necho 'CREATE TABLE demo (id int);'\n", StandardCharsets.UTF_8);
        dumpScript.toFile().setExecutable(true);

        mysqlLog = tempDir.resolve("mysql-input.sql");
        Path mysqlScript = tempDir.resolve("fake-mysql.sh");
        Files.writeString(mysqlScript, "#!/bin/sh\ncat > '" + mysqlLog.toString() + "'\n",
            StandardCharsets.UTF_8);
        mysqlScript.toFile().setExecutable(true);

        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("spring.datasource.druid.master.url", "jdbc:mysql://localhost:3306/zhiblog?useSSL=false");
        environment.setProperty("spring.datasource.druid.master.username", "tester");
        environment.setProperty("spring.datasource.druid.master.password", "secret");
        service = new BlogBackupServiceImpl(environment);
        ReflectionTestUtils.setField(service, "backupDir", backupDir.toString());
        ReflectionTestUtils.setField(service, "mysqldumpCommand", dumpScript.toString());
        ReflectionTestUtils.setField(service, "mysqlCommand", mysqlScript.toString());
    }

    @AfterEach
    void tearDown()
    {
        service.shutdown();
        ReflectionTestUtils.setField(RuoYiConfig.class, "profile", originalProfile);
    }

    @Test
    void createAndDeleteBackup() throws IOException
    {
        BlogBackupFile file = service.createBackup();

        assertTrue(file.getName().endsWith(".zip"));
        assertTrue(Files.isRegularFile(backupDir.resolve(file.getName())));
        try (ZipFile zip = new ZipFile(backupDir.resolve(file.getName()).toFile()))
        {
            assertTrue(zip.getEntry("database.sql") != null);
            assertTrue(zip.getEntry("manifest.properties") != null);
        }
        List<BlogBackupFile> backups = service.listBackups();
        assertEquals(1, backups.size());
        assertEquals(file.getName(), backups.get(0).getName());

        assertTrue(service.deleteBackup(file.getName()));
        assertFalse(Files.exists(backupDir.resolve(file.getName())));
    }

    @Test
    void restoreBackupRequiresConfirmation() throws IOException
    {
        Path zip = createZip("restore.zip", "CREATE TABLE demo (id int);\n", "restored.txt");

        assertThrows(ServiceException.class, () -> service.restoreBackup("restore.zip", "nope"));
        assertTrue(Files.exists(zip));
    }

    @Test
    void restoreBackupAsyncReportsProgressAndCompletes() throws Exception
    {
        createZip("restore.zip", "CREATE TABLE demo (id int);\n", "restored.txt");
        BlogMaintenanceState maintenanceState = new BlogMaintenanceState();
        ReflectionTestUtils.setField(service, "maintenanceState", maintenanceState);

        BlogBackupTask task = service.restoreBackupAsync("restore.zip", "RESTORE");
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
            && !BlogBackupTask.SUCCESS.equals(task.getStatus())
            && !BlogBackupTask.FAILED.equals(task.getStatus()))
        {
            Thread.sleep(50);
        }

        assertEquals(BlogBackupTask.SUCCESS, task.getStatus());
        assertEquals(100, task.getProgress());
        assertEquals("restore.zip", task.getFileName());
        assertFalse(maintenanceState.isRestoring());
        assertEquals("restored", Files.readString(uploadDir.resolve("restored.txt"), StandardCharsets.UTF_8));
    }

    @Test
    void restoreCanSkipSafetyBackup() throws IOException
    {
        createZip("restore.zip", "CREATE TABLE demo (id int);\n", "restored.txt");
        ReflectionTestUtils.setField(service, "restoreSafetyBackup", false);

        service.restoreBackup("restore.zip", "RESTORE");

        assertFalse(service.listBackups().stream()
            .anyMatch(file -> file.getName().startsWith("zhiblog-safety-")));
    }

    @Test
    void restoreRejectsChecksumMismatch() throws IOException
    {
        Path zip = backupDir.resolve("bad-checksum.zip");
        Files.createDirectories(zip.getParent());
        try (OutputStream output = Files.newOutputStream(zip);
             ZipOutputStream zos = new ZipOutputStream(output, StandardCharsets.UTF_8))
        {
            zos.putNextEntry(new ZipEntry("database.sql"));
            zos.write("CREATE TABLE demo (id int);\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("manifest.properties"));
            zos.write("databaseSqlSha256=deadbeef\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        assertThrows(ServiceException.class, () -> service.restoreBackup("bad-checksum.zip", "RESTORE"));
    }

    @Test
    void restoreBackupRunsMysqlAndCopiesUploads() throws IOException
    {
        createZip("restore.zip", "CREATE TABLE demo (id int);\n", "restored.txt");
        BlogMaintenanceState maintenanceState = new BlogMaintenanceState();
        ReflectionTestUtils.setField(service, "maintenanceState", maintenanceState);

        service.restoreBackup("restore.zip", "RESTORE");

        assertFalse(maintenanceState.isRestoring());

        assertEquals("CREATE TABLE demo (id int);", Files.readString(mysqlLog, StandardCharsets.UTF_8).trim());
        assertEquals("restored", Files.readString(uploadDir.resolve("restored.txt"), StandardCharsets.UTF_8));
        assertTrue(service.listBackups().stream()
            .anyMatch(file -> file.getName().startsWith("zhiblog-safety-")));
    }

    @Test
    void createBackupAsyncReportsProgress() throws Exception
    {
        BlogBackupTask task = service.createBackupAsync();
        assertTrue(task.getId() != null && !task.getId().isEmpty());

        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
            && !BlogBackupTask.SUCCESS.equals(task.getStatus())
            && !BlogBackupTask.FAILED.equals(task.getStatus()))
        {
            Thread.sleep(50);
        }

        assertEquals(BlogBackupTask.SUCCESS, task.getStatus());
        assertEquals(100, task.getProgress());
        assertTrue(task.getFileName().endsWith(".zip"));
        assertTrue(Files.isRegularFile(backupDir.resolve(task.getFileName())));
        assertEquals(task.getFileName(), service.getBackupTask(task.getId()).getFileName());
    }

    @Test
    void pruneAutoBackupsKeepsNewestAndLeavesManualBackups() throws IOException
    {
        Files.createDirectories(backupDir);
        for (int i = 0; i < 5; i++)
        {
            Path auto = backupDir.resolve("zhiblog-auto-2026120" + i + ".zip");
            Files.writeString(auto, "auto-" + i, StandardCharsets.UTF_8);
            auto.toFile().setLastModified(System.currentTimeMillis() + i * 1000L);
        }
        Path manual = backupDir.resolve("zhiblog-backup-manual.zip");
        Files.writeString(manual, "manual", StandardCharsets.UTF_8);

        assertEquals(3, service.pruneAutoBackups(2));
        assertEquals(2, Files.list(backupDir)
            .filter(path -> path.getFileName().toString().startsWith("zhiblog-auto-")).count());
        assertTrue(Files.exists(manual));
    }

    @Test
    void taskStateFallsBackToRedis()
    {
        BlogBackupTask persisted = new BlogBackupTask("t-redis", BlogBackupTask.SUCCESS, 100, "备份完成");
        RedisCache redisCache = mock(RedisCache.class);
        ReflectionTestUtils.setField(service, "redisCache", redisCache);
        when(redisCache.getCacheObject("blog:backup:task:t-redis")).thenReturn(persisted);

        BlogBackupTask task = service.getBackupTask("t-redis");

        assertEquals("t-redis", task.getId());
        assertEquals(BlogBackupTask.SUCCESS, task.getStatus());
    }

    @Test
    void encryptedBackupCanOnlyBeRestoredWithSameKey() throws IOException
    {
        ReflectionTestUtils.setField(service, "encryptionKey", "test-encryption-key");
        BlogBackupFile file = service.createBackup();

        assertTrue(file.getName().endsWith(".zip.enc"));
        byte[] header = Files.readAllBytes(backupDir.resolve(file.getName()));
        assertEquals('Z', header[0]);
        assertEquals('B', header[1]);
        assertEquals('E', header[2]);
        assertEquals('1', header[3]);

        service.restoreBackup(file.getName(), "RESTORE");
        assertEquals("hello", Files.readString(uploadDir.resolve("hello.txt"), StandardCharsets.UTF_8));

        ReflectionTestUtils.setField(service, "encryptionKey", "wrong-key");
        assertThrows(ServiceException.class, () -> service.restoreBackup(file.getName(), "RESTORE"));
    }

    @Test
    void pruneManualBackupsRespectsKeepAndDisabledMode() throws IOException
    {
        Files.createDirectories(backupDir);
        Path older = backupDir.resolve("zhiblog-backup-old.zip");
        Path newer = backupDir.resolve("zhiblog-backup-new.zip");
        Files.writeString(older, "old", StandardCharsets.UTF_8);
        Files.writeString(newer, "new", StandardCharsets.UTF_8);
        older.toFile().setLastModified(System.currentTimeMillis() - 10000L);
        newer.toFile().setLastModified(System.currentTimeMillis());

        assertEquals(0, service.pruneManualBackups(0));
        assertEquals(1, service.pruneManualBackups(1));
        assertFalse(Files.exists(older));
        assertTrue(Files.exists(newer));
    }

    @Test
    void backupDirectoryInsideUploadsIsRejected()
    {
        ReflectionTestUtils.setField(service, "backupDir", uploadDir.resolve("backup").toString());

        assertThrows(ServiceException.class, () -> service.listBackups());
    }

    private Path createZip(String name, String sql, String uploadName) throws IOException
    {
        Path zip = backupDir.resolve(name);
        Files.createDirectories(zip.getParent());
        try (OutputStream output = Files.newOutputStream(zip);
             ZipOutputStream zos = new ZipOutputStream(output, StandardCharsets.UTF_8))
        {
            zos.putNextEntry(new ZipEntry("database.sql"));
            zos.write(sql.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("uploads/" + uploadName));
            zos.write("restored".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return zip;
    }
}
