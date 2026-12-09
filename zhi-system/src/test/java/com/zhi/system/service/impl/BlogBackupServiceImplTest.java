package com.zhi.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import com.zhi.common.config.RuoYiConfig;
import com.zhi.common.exception.ServiceException;
import com.zhi.system.domain.BlogBackupFile;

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
        ReflectionTestUtils.setField(RuoYiConfig.class, "profile", originalProfile);
    }

    @Test
    void createAndDeleteBackup() throws IOException
    {
        BlogBackupFile file = service.createBackup();

        assertTrue(file.getName().endsWith(".zip"));
        assertTrue(Files.isRegularFile(backupDir.resolve(file.getName())));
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
    void restoreBackupRunsMysqlAndCopiesUploads() throws IOException
    {
        createZip("restore.zip", "CREATE TABLE demo (id int);\n", "restored.txt");

        service.restoreBackup("restore.zip", "RESTORE");

        assertEquals("CREATE TABLE demo (id int);", Files.readString(mysqlLog, StandardCharsets.UTF_8).trim());
        assertEquals("restored", Files.readString(uploadDir.resolve("restored.txt"), StandardCharsets.UTF_8));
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
